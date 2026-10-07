package com.rubengb.kalena

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.data.recap.RecapStats
import com.rubengb.kalena.ui.recap.Recap2026
import com.rubengb.kalena.ui.theme.SonoraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Kalena Recap 2026 with a few invented months of listening: every story, captured. */
@RunWith(AndroidJUnit4::class)
class RecapStoriesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun plays(): List<ListeningLog.Play> {
        val songs = listOf(
            Triple("Mi verano", "Aitana", 2025), Triple("Fiesta del sábado", "Farruko", 2019), Triple("Volver", "Vicco", 2024),
            Triple("Noches de verano", "Lola Índigo", 2023), Triple("Lejos de ti", "Rels B", 2016), Triple("Otra vez", "Zahara", 2009),
        )
        val genres = listOf("Pop", "Urbano latino", "Indie español", "Reguetón", "Electrónica", "Pop")
        val out = mutableListOf<ListeningLog.Play>()
        var day = LocalDateTime.of(2026, 8, 3, 18, 0)
        for (d in 0 until 80) {
            // More of the first songs, and Aitana every day for a fortnight.
            songs.forEachIndexed { i, (title, artist, year) ->
                val times = (6 - i).coerceAtLeast(1) - (d % 2)
                repeat(times.coerceAtLeast(0)) { k ->
                    out += ListeningLog.Play(
                        t = day.plusMinutes((i * 10 + k * 4).toLong()).toInstant(ZoneOffset.UTC).toEpochMilli(),
                        id = "s$i", title = title, artists = listOf(artist), artistId = "a$i", album = "Álbum $i", albumId = "al$i",
                        genres = listOf(genres[i]), year = year, ms = 200_000, dur = 210_000,
                    )
                }
            }
            day = day.plusDays(1)
        }
        return out
    }

    @Test
    fun everyStory() {
        val stats = RecapStats.compute(2026, plays(), ZoneOffset.UTC)
        compose.mainClock.autoAdvance = false
        compose.setContent { SonoraTheme { Recap2026(stats, "RubenGB", onClose = {}, onShare = {}, onCreatePlaylist = { true }) } }
        // When to capture each story (its own time line restarts at each one).
        val shots = listOf(
            "intro" to 2_500L, "minutes" to 3_600L, "genres" to 3_200L, "age" to 2_500L, "quiz" to 9_000L,
            "top" to 25_000L, "song" to 3_000L, "artists" to 4_500L, "months" to 4_000L, "streak" to 4_800L, "outro" to 3_000L,
        )
        // The start screen: «Rebobinar» has to be pressed to begin.
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        Thread.sleep(700)
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/sonora_recap_00_start.png")
            .let { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { s -> s.readBytes() } }
        Log.i("SonoraE2E", "recap start captured")
        compose.onNodeWithContentDescription("Rebobinar").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        Thread.sleep(500)
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/sonora_recap_00b_rewinding.png")
            .let { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { s -> s.readBytes() } }
        compose.mainClock.advanceTimeBy(1_000)
        shots.forEachIndexed { i, (name, at) ->
            var left = at
            while (left > 0) {
                val step = minOf(left, 500L)
                compose.mainClock.advanceTimeBy(step)
                left -= step
            }
            compose.waitForIdle()
            Thread.sleep(700)
            val file = "sonora_recap_%02d_%s.png".format(i + 1, name)
            val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/$file")
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
            Log.i("SonoraE2E", "recap story $name captured")
            // Next story: a tap on the right, low (away from the quiz answers).
            if (i < shots.lastIndex) compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.92f, height * 0.97f)) }
            compose.mainClock.advanceTimeBy(100)
        }
        // After the last story, the summary card.
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.92f, height * 0.6f)) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        Thread.sleep(700)
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/sonora_recap_12_summary.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        Log.i("SonoraE2E", "recap summary captured")
        assertEquals(11, shots.size)
    }
}
