package com.metrolist.shared.api

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeLocale
import com.metrolist.shared.db.getDatabaseBuilder
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.network.HttpFailureLog
import com.metrolist.shared.network.apiOkHttpClient
import com.metrolist.shared.playlistimport.ImportSourceType
import com.metrolist.shared.playlistimport.PlaylistImportManager
import com.metrolist.shared.playlistimport.UnifiedPlaylistImporter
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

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
            val answers = ConcurrentHashMap<String, AtomicInteger>()
            val sent = AtomicInteger()
            val engine =
                OkHttp.create {
                    preconfigured =
                        apiOkHttpClient()
                            .newBuilder()
                            .addNetworkInterceptor { chain ->
                                val number = sent.incrementAndGet()
                                val response = chain.proceed(chain.request())
                                val headers = listOf("Content-Length", "Content-Encoding", "Transfer-Encoding", "Retry-After", "Content-Type")
                                val shape = "${response.code} ${headers.map { "$it=${response.header(it)?.let { v -> if (it == "Content-Length") "yes" else v }}" }}"
                                if (answers.computeIfAbsent(shape) { AtomicInteger() }.incrementAndGet() <= 4 || response.code >= 400) {
                                    say("HTTP #$number ${chain.request().url.encodedPath} request=${chain.request().body?.contentLength()}B -> ${response.code} ${headers.map { "$it=${response.header(it)}" }}")
                                }
                                response
                            }.build()
                }
            val client =
                HttpClient(engine) {
                    install(HttpFailureLog) { transportHandledByEngine = true }
                    install(ExtractionHttpCooldown)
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
                val failed = AtomicInteger()
                val next = AtomicInteger()
                val queries = rows.map { "${it[0]} ${it[1]} ${it[2]}" } + rows.map { "${it[0]} ${it[1]}" } + rows.map { it[0] }
                coroutineScope {
                    repeat(4) {
                        launch(Dispatchers.IO) {
                            while (true) {
                                val index = next.getAndIncrement()
                                val query = queries.getOrNull(index) ?: break
                                try {
                                    val page = repository.searchFiltered(query, SearchFilter.SONG, allowOfflineFallback = false)
                                    if (page.items.isEmpty()) say("EMPTY $index (${query.length}) $query")
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    val count = failed.incrementAndGet()
                                    say("FAIL $index (${query.length}) $query: ${error::class.qualifiedName}: ${error.message}")
                                    if (count <= 2) say(error.stackTraceToString().lines().take(60).joinToString("\n"))
                                }
                            }
                        }
                    }
                }
                say("QUERIES ${queries.size} searches, ${failed.get()} failed, longest ${queries.maxOf { it.length }}")
                answers.forEach { (shape, count) -> say("SHAPE $count x $shape") }
                val manager = PlaylistImportManager(database, repository)
                var total = 0
                var found = 0
                rows.groupBy { it[4] }.forEach { (playlist, songs) ->
                    val tracks = songs.map { PlaylistImportManager.CsvTrack(it[0], it[1], null, album = it[2], durationSeconds = it[3].toLong()) }
                    val started = System.currentTimeMillis()
                    val matches =
                        try {
                            manager.resolveImportTracks(tracks, null, ImportSourceType.SPOTIFY)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            say("$playlist STOPPED after ${sent.get()} requests: ${error.cause}")
                            return@forEach
                        }
                    total += tracks.size
                    found += matches.size
                    say("$playlist: ${matches.size}/${tracks.size} in ${(System.currentTimeMillis() - started) / 1000}s")
                    UnifiedPlaylistImporter.unresolvedTracks(tracks, matches).forEach { say("   missing ${it.title} | ${it.artist}") }
                }
                say("TOTAL $found/$total")
            } finally {
                Settings.replaceSharedForTest(null)
                tube.close()
                client.close()
                database.close()
            }
        }
}
