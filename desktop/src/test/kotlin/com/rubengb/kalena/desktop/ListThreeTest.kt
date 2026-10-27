package com.rubengb.kalena.desktop

import androidx.compose.ui.geometry.Rect
import com.rubengb.kalena.desktop.data.Store
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Jorge's «Kalena para Windows · Lista 3». */
class ListThreeTest {
    /** Point 2: four places; whoever had three gets «Canciones» in the fourth. */
    @Test
    fun theBarGetsAFourthPlace() {
        val dir = Files.createTempDirectory("kalena-prefs").toFile()
        File(dir, "prefs.json").writeText("""{"navPositions":["PLAYLISTS","ARTISTAS","ALBUMES"]}""")
        assertEquals(listOf("PLAYLISTS", "ARTISTAS", "ALBUMES", "CANCIONES"), Store(dir).prefs().navPositions)
        // «Canciones» already in one of the three: the fourth stays empty.
        File(dir, "prefs.json").writeText("""{"navPositions":["CANCIONES","ARTISTAS","ALBUMES"]}""")
        assertEquals(listOf("CANCIONES", "ARTISTAS", "ALBUMES", "NADA"), Store(dir).prefs().navPositions)
        // Four already: as they are.
        File(dir, "prefs.json").writeText("""{"navPositions":["ALBUMES","NADA","PLAYLISTS","ARTISTAS"]}""")
        assertEquals(listOf("ALBUMES", "NADA", "PLAYLISTS", "ARTISTAS"), Store(dir).prefs().navPositions)
        dir.deleteRecursively()
    }

    /** Point 12: what Windows is told each part of the bar is. */
    @Test
    fun theBarIsTheWindowsCaption() {
        WindowChrome.barHeightPx = 58f
        WindowChrome.interactive.clear()
        WindowChrome.interactive["back"] = Rect(8f, 7f, 52f, 51f)
        WindowChrome.maximizeButton = Rect(1800f, 0f, 1846f, 58f)
        // The top edge resizes (not maximised).
        assertEquals(WindowChrome.HTTOP, WindowChrome.hitTest(500f, 3f, resizeBand = 8))
        // Kalena's buttons are Kalena's; the empty parts and the logo move the window.
        assertEquals(WindowChrome.HTCLIENT, WindowChrome.hitTest(20f, 30f, resizeBand = 8))
        assertEquals(WindowChrome.HTCAPTION, WindowChrome.hitTest(960f, 30f, resizeBand = 8))
        assertEquals(WindowChrome.HTMAXBUTTON, WindowChrome.hitTest(1820f, 30f, resizeBand = 8))
        // Below the bar, the page.
        assertEquals(WindowChrome.HTCLIENT, WindowChrome.hitTest(960f, 300f, resizeBand = 8))
        // Maximised there is no top edge to resize.
        assertEquals(WindowChrome.HTCAPTION, WindowChrome.hitTest(960f, 3f, resizeBand = 0))
        WindowChrome.interactive.clear()
        WindowChrome.maximizeButton = null
    }

    /** Point 4: the playlist's name over its cover, bigger (16 % of the width, from 14 up to 48). */
    @Test
    fun playlistNamesAreBigger() {
        assertEquals(45.6f, com.rubengb.kalena.desktop.ui.nameSize(androidx.compose.ui.unit.Dp(285f)), 0.01f)
        assertEquals(48f, com.rubengb.kalena.desktop.ui.nameSize(androidx.compose.ui.unit.Dp(400f)), 0.01f)
        assertEquals(14f, com.rubengb.kalena.desktop.ui.nameSize(androidx.compose.ui.unit.Dp(60f)), 0.01f)
    }

    /** Point 10: the order of the playlists, kept in Jellyfin as the phone keeps it. */
    @Test
    fun thePlaylistOrderIsThePhones() {
        val order = com.rubengb.kalena.desktop.data.PlaylistOrder(
            sort = com.rubengb.kalena.desktop.data.PlaylistSort.CUSTOM,
            custom = listOf("b", "a"),
            lastPlayed = mapOf("a" to 5L),
            modified = 10L,
        )
        // Jellyfin's display preferences with other things in them: those stay.
        val prefs = kotlinx.serialization.json.JsonObject(mapOf(
            "Id" to kotlinx.serialization.json.JsonPrimitive("kalena-playlist-order"),
            "CustomPrefs" to kotlinx.serialization.json.JsonObject(mapOf("otra" to kotlinx.serialization.json.JsonPrimitive("cosa"))),
        ))
        val written = com.rubengb.kalena.desktop.data.PlaylistOrder.write(prefs, order)
        assertEquals(order, com.rubengb.kalena.desktop.data.PlaylistOrder.read(written))
        assertEquals("cosa", ((written["CustomPrefs"] as kotlinx.serialization.json.JsonObject)["otra"] as kotlinx.serialization.json.JsonPrimitive).content)
        // The phone's newer choice wins; «Última escuchada» keeps the latest of each.
        val phone = order.copy(custom = listOf("a", "b"), lastPlayed = mapOf("a" to 3L, "c" to 7L), modified = 20L)
        val merged = com.rubengb.kalena.desktop.data.PlaylistOrder.merge(order, phone)
        assertEquals(listOf("a", "b"), merged.custom)
        assertEquals(mapOf("a" to 5L, "c" to 7L), merged.lastPlayed)
        // Placed by hand: the new ones at the end.
        val p = { id: String -> com.rubengb.kalena.desktop.data.Playlist(id, id, 1, null) }
        assertEquals(listOf("b", "a", "z"), order.apply(listOf(p("a"), p("z"), p("b"))).map { it.id })
    }
}
