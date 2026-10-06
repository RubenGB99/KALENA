package com.rubengb.kalena

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rubengb.kalena.data.settings.PlaylistNameStyle
import com.rubengb.kalena.data.settings.ViewMode
import com.rubengb.kalena.ui.components.CoverMark
import com.rubengb.kalena.ui.library.LibItem
import com.rubengb.kalena.ui.library.LibItemView
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Every playlist view mode with each «Nombre de las playlists» option, checked and captured. */
@RunWith(AndroidJUnit4::class)
class PlaylistNamesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val title = "Mi verano 2026"
    private val count = "24 canciones"

    @Test
    fun eachViewModeFollowsTheSetting() {
        var style by mutableStateOf(PlaylistNameStyle.COVER_AND_BELOW)
        val item = LibItem(
            title = title, subtitle = count, artwork = null, placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
            onClick = {}, mark = CoverMark(title, outline = true),
        )
        compose.setContent {
            SonoraTheme(visual = VisualPrefs(playlistNames = style)) {
                Column(
                    Modifier.fillMaxSize().background(Sonora.colors.background).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(style.label, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ViewMode.GRID, ViewMode.GRID_CARDS, ViewMode.GRID_IMAGES).forEach { mode ->
                            LibItemView(item, mode, Modifier.width(120.dp))
                        }
                    }
                    LibItemView(item, ViewMode.OVERLAY_WIDE, Modifier.width(300.dp))
                    listOf(ViewMode.GRID_WIDE, ViewMode.LIST, ViewMode.COMPACT_LIST, ViewMode.TEXT).forEach { mode ->
                        LibItemView(item, mode, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        PlaylistNameStyle.entries.forEach { s ->
            style = s
            compose.waitForIdle()
            // Lists, «Solo texto», wide grid and the overlay always have the name in text; the
            // grids with text under the cover follow the setting.
            val titles = compose.onAllNodesWithText(title, useUnmergedTree = true).fetchSemanticsNodes().size
            assertEquals("${s.name}: names", 5 + if (s.nameBelow) 2 else 0, titles)
            val counts = compose.onAllNodesWithText(count, useUnmergedTree = true).fetchSemanticsNodes().size
            assertEquals("${s.name}: song counts", 4 + if (s.countBelow) 3 else 0, counts)
            // Not written under the cover: TalkBack still gets the name.
            if (!s.nameBelow) {
                assertTrue(compose.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty())
            }
            compose.mainClock.advanceTimeBy(1_500)
            Thread.sleep(1_500)
            compose.mainClock.advanceTimeBy(1_500)
            Thread.sleep(1_000)
            val file = "sonora_playlist_names_${s.name.lowercase()}.png"
            val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/$file")
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
            Log.i("SonoraE2E", "playlist names ${s.name} captured")
        }
    }
}
