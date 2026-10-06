package com.rubengb.kalena

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.Mood
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.ui.home.MoodCard
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.SonoraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The eight mood cards with their covers, drawn and captured (the test library has no genres). */
@RunWith(AndroidJUnit4::class)
class MoodCardsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun allMoodCardsRender() {
        val mixes = Mood.entries.map { m ->
            SmartMix(key = "mood_${m.name}", title = m.title, subtitle = "", source = MixSource.Genres(emptyList()), mood = m)
        }
        compose.setContent {
            SonoraTheme {
                Column(
                    Modifier.fillMaxSize().background(Sonora.colors.background).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    mixes.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { pair.forEach { MoodCard(it, onClick = {}) } }
                    }
                }
            }
        }
        compose.waitForIdle()
        Mood.entries.forEach { m -> assertEquals(1, compose.onAllNodesWithText(m.title).fetchSemanticsNodes().size) }
        // The test owns the Compose clock: push it so the frame with the cards is drawn on screen.
        compose.mainClock.advanceTimeBy(1_500)
        // The colour behind the name and logo comes from each illustration, worked out in the
        // background: give it time, then let the clock draw the new colours.
        Thread.sleep(3_000)
        compose.mainClock.advanceTimeBy(1_500)
        Thread.sleep(1_500)
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/sonora_mood_cards.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        Log.i("SonoraE2E", "mood cards captured")
    }
}
