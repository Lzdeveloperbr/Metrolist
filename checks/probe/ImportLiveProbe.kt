package com.metrolist.shared.api

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeLocale
import com.metrolist.shared.db.getDatabaseBuilder
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.network.createHttpClient
import com.metrolist.shared.playlistimport.ImportSourceType
import com.metrolist.shared.playlistimport.PlaylistImportManager
import com.metrolist.shared.playlistimport.UnifiedPlaylistImporter
import com.metrolist.shared.settings.Settings
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.nio.file.Files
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
            val client = createHttpClient()
            val tube = InnerTube(client)
            tube.locale = YouTubeLocale(gl = "BR", hl = "pt")
            val repository = YouTubeRepository(tube)
            try {
                val failed = AtomicInteger()
                val next = AtomicInteger()
                coroutineScope {
                    repeat(4) {
                        launch(Dispatchers.IO) {
                            while (true) {
                                val index = next.getAndIncrement()
                                val row = rows.getOrNull(index) ?: break
                                try {
                                    repository.searchFiltered("${row[0]} ${row[1]}", SearchFilter.SONG, allowOfflineFallback = false)
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    val count = failed.incrementAndGet()
                                    say("FAIL $index ${row[0]}: ${error::class.simpleName}: ${error.message}")
                                    if (count <= 3) say(error.stackTraceToString().lines().take(45).joinToString("\n"))
                                }
                            }
                        }
                    }
                }
                say("RAW ${rows.size} searches, ${failed.get()} failed")
                val manager = PlaylistImportManager(database, repository)
                var total = 0
                var found = 0
                rows.groupBy { it[4] }.forEach { (playlist, songs) ->
                    val tracks = songs.map { PlaylistImportManager.CsvTrack(it[0], it[1], null, album = it[2], durationSeconds = it[3].toLong()) }
                    val started = System.currentTimeMillis()
                    val matches = manager.resolveImportTracks(tracks, null, ImportSourceType.SPOTIFY)
                    total += tracks.size
                    found += matches.size
                    say("$playlist: ${matches.size}/${tracks.size} in ${(System.currentTimeMillis() - started) / 1000}s")
                    UnifiedPlaylistImporter.unresolvedTracks(tracks, matches).forEach { say("   missing ${it.title} | ${it.artist}") }
                    matches.filter { (track, song) -> track.title != song.title }.forEach { (track, song) ->
                        say("   ${track.title} => ${song.title} | ${song.artists.joinToString { it.name }} | ${track.durationSeconds} ${song.duration}")
                    }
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
