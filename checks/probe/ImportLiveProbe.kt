package com.metrolist.shared.api

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeLocale
import com.metrolist.shared.db.getDatabaseBuilder
import com.metrolist.shared.network.ErrorResponseLength
import com.metrolist.shared.network.HttpFailureLog
import com.metrolist.shared.network.apiOkHttpClient
import com.metrolist.shared.playlistimport.ImportSourceType
import com.metrolist.shared.playlistimport.PlaylistImportManager
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.youtube.playback.ExtractionHttpCooldown
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPInputStream

/** Temporary: runs the import rule against YouTube Music. Copied into the checkout by the workflow, never merged. */
class ImportLiveProbe {
    private val out = File(System.getenv("PROBE_OUT"))

    private fun say(text: String) = synchronized(out) { out.appendText(text + "\n") }

    @Test
    fun probe() =
        runBlocking {
            val rows = File(System.getenv("PROBE_TRACKS")).readLines().map { it.split("\t") }
            val path = Files.createTempFile("probe", ".db")
            Files.deleteIfExists(path)
            val database = getDatabaseBuilder(path.toFile()).build()
            Settings.replaceSharedForTest(Settings(MapSettings()))
            val begin = System.currentTimeMillis()

            fun clock() = "%6.1fs".format((System.currentTimeMillis() - begin) / 1000.0)
            val answers = ConcurrentHashMap<String, AtomicInteger>()
            val sent = AtomicInteger()
            val bad = AtomicInteger()
            val spent = AtomicLong()
            val engine =
                OkHttp.create {
                    preconfigured =
                        apiOkHttpClient()
                            .newBuilder()
                            .addNetworkInterceptor { chain ->
                                val number = sent.incrementAndGet()
                                val start = System.nanoTime()
                                try {
                                    val response = chain.proceed(chain.request())
                                    spent.addAndGet((System.nanoTime() - start) / 1_000_000)
                                    answers.computeIfAbsent("${response.code}") { AtomicInteger() }.incrementAndGet()
                                    if (response.code >= 400 && bad.incrementAndGet() <= 25) {
                                        val raw = response.peekBody(4096).bytes()
                                        val body =
                                            runCatching {
                                                if (response.header("Content-Encoding") == "gzip") GZIPInputStream(raw.inputStream()).readBytes() else raw
                                            }.getOrDefault(raw)
                                        say("${clock()} HTTP #$number -> ${response.code} ${response.headers.filter { it.first.lowercase() !in setOf("set-cookie", "permissions-policy", "accept-ch", "p3p") }.joinToString { "${it.first}=${it.second.take(60)}" }} | ${String(body).replace(Regex("\\s+"), " ").take(500)}")
                                    }
                                    response
                                } catch (error: Exception) {
                                    answers.computeIfAbsent(error::class.simpleName.orEmpty()) { AtomicInteger() }.incrementAndGet()
                                    if (bad.incrementAndGet() <= 25) say("${clock()} HTTP #$number -> $error after ${(System.nanoTime() - start) / 1_000_000}ms")
                                    throw error
                                }
                            }.build()
                }
            val client =
                HttpClient(engine) {
                    install(HttpFailureLog) { transportHandledByEngine = true }
                    install(ExtractionHttpCooldown)
                    install(ErrorResponseLength)
                    install(ContentNegotiation) {
                        json(
                            Json {
                                ignoreUnknownKeys = true
                                explicitNulls = false
                            },
                        )
                    }
                    install(ContentEncoding) {
                        gzip(0.9F)
                        deflate(0.8F)
                    }
                    install(WebSockets)
                    install(HttpTimeout) {
                        requestTimeoutMillis = 30_000
                        connectTimeoutMillis = 15_000
                        socketTimeoutMillis = 30_000
                    }
                }
            val tube = InnerTube(client)
            tube.locale = YouTubeLocale(gl = "BR", hl = "pt")
            val repository = YouTubeRepository(tube)
            try {
                val ticker =
                    launch(Dispatchers.IO) {
                        while (true) {
                            delay(10_000)
                            val count = sent.get()
                            say("${clock()} sent=$count average=${if (count == 0) 0 else spent.get() / count}ms $answers")
                        }
                    }
                val manager = PlaylistImportManager(database, repository)
                repeat(3) { round ->
                    var total = 0
                    var found = 0
                    rows.groupBy { it[4] }.forEach { (playlist, songs) ->
                        val tracks = songs.map { PlaylistImportManager.CsvTrack(it[0], it[1], null, album = it[2], durationSeconds = it[3].toLong()) }
                        val started = System.currentTimeMillis()
                        val matches =
                            try {
                                manager.resolveImportTracks(tracks, null, ImportSourceType.SPOTIFY) { resolved, count, _, waiting ->
                                    if (waiting) say("${clock()} waiting at $resolved of $count")
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                say("${clock()} round $round $playlist STOPPED after ${sent.get()} requests: ${error.cause}")
                                if (round == 0) say(error.stackTraceToString().lines().take(80).joinToString("\n"))
                                return@forEach
                            }
                        total += tracks.size
                        found += matches.size
                        say("${clock()} round $round $playlist: ${matches.size}/${tracks.size} in ${(System.currentTimeMillis() - started) / 1000}s, ${sent.get()} requests so far")
                    }
                    say("${clock()} round $round TOTAL $found/$total $answers")
                }
                ticker.cancel()
            } finally {
                Settings.replaceSharedForTest(null)
                tube.close()
                client.close()
                database.close()
            }
        }
}
