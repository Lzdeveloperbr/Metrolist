package com.metrolist.shared.api

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeLocale
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.network.createHttpClient
import com.metrolist.shared.settings.Settings
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Temporary: finds out whether a calm pace of searches is ever refused. Never merged. */
class SearchPaceProbe {
    private val out = File(System.getenv("PROBE_OUT"))

    private fun say(text: String) = synchronized(out) { out.appendText(text + "\n") }

    @Test
    fun probe() =
        runBlocking {
            val rows = File(System.getenv("PROBE_TRACKS")).readLines().map { it.split("\t") }
            val burst = System.getenv("PROBE_BURST").toInt()
            val gap = System.getenv("PROBE_GAP_MS").toLong()
            val until = System.getenv("PROBE_SECONDS").toLong() * 1000
            Settings.replaceSharedForTest(Settings(MapSettings()))
            val client = createHttpClient()
            val tube = InnerTube(client)
            tube.locale = YouTubeLocale(gl = "BR", hl = "pt")
            val repository = YouTubeRepository(tube)
            val begin = System.currentTimeMillis()

            fun clock() = "%6.1fs".format((System.currentTimeMillis() - begin) / 1000.0)
            val answered = AtomicInteger()
            val failed = AtomicInteger()
            try {
                var index = 0
                var row = 0
                while (System.currentTimeMillis() - begin < until && failed.get() < 6) {
                    val track = rows[index++ % rows.size]
                    launch(Dispatchers.IO) {
                        try {
                            repository.searchFiltered("${track[0]} ${track[1]}", SearchFilter.SONG, allowOfflineFallback = false)
                            answered.incrementAndGet()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            failed.incrementAndGet()
                            say("${clock()} FAIL after ${answered.get()} answers: ${error.message}")
                        }
                    }
                    if (index >= burst) delay(gap) else delay(120)
                    if (index / 50 > row) {
                        row = index / 50
                        say("${clock()} sent=$index answered=${answered.get()} failed=${failed.get()}")
                    }
                }
                say("${clock()} END sent=$index answered=${answered.get()} failed=${failed.get()}")
            } finally {
                Settings.replaceSharedForTest(null)
                tube.close()
                client.close()
            }
        }
}
