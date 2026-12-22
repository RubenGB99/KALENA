package com.rubengb.kalena.ui.material

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.components.CollectionRef
import com.rubengb.kalena.ui.components.LocalCollectionMenu
import com.rubengb.kalena.ui.components.holdToRepeat
import com.rubengb.kalena.ui.components.rememberCollectionMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.8.10 (Rubén, 21-dic): the gestures he asked for, as gestures (not only drawings). */
class GestureTest : MaterialShots() {
    /** Held, ⏭ goes through the song (ticks) and does not change it (no tap); a tap is still a tap. */
    @Test fun holdRepeatsAndSwallowsTheTap() {
        var taps = 0
        val ticks = ArrayList<Long>()
        setMaterial(0xFF3F51B5.toInt()) {
            Box(Modifier.size(80.dp).semantics { contentDescription = "Siguiente" }.holdToRepeat { ticks += it }.clickable { taps++ })
        }
        compose.onNodeWithContentDescription("Siguiente").performTouchInput { down(center); advanceEventTime(1_600); up() }
        compose.waitForIdle()
        assertEquals("held: no tap", 0, taps)
        assertTrue("held: it went through the song ($ticks)", ticks.size >= 3)
        val held = ticks.size
        compose.onNodeWithContentDescription("Siguiente").performTouchInput { down(center); advanceEventTime(80); up() }
        compose.waitForIdle()
        assertEquals("a tap is a tap", 1, taps)
        assertEquals("a tap does not go through the song", held, ticks.size)
    }

    /** A resting finger keeps sending small moves (real screens): held, it still goes through the song. */
    @Test fun holdWithAShakyFingerStillRepeats() {
        var taps = 0
        val ticks = ArrayList<Long>()
        setMaterial(0xFF3F51B5.toInt()) {
            Box(Modifier.size(80.dp).semantics { contentDescription = "Siguiente" }.holdToRepeat { ticks += it }.clickable { taps++ })
        }
        compose.onNodeWithContentDescription("Siguiente").performTouchInput {
            down(center)
            repeat(100) { k -> advanceEventTime(16); moveTo(center + androidx.compose.ui.geometry.Offset(if (k % 2 == 0) 1f else -1f, 0f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals("held: no tap", 0, taps)
        assertTrue("held with small moves: it went through the song ($ticks)", ticks.size >= 3)
    }

    /** A drag that starts on the button and moves away is not a hold (nor a tap). */
    @Test fun aDragIsNotAHold() {
        val ticks = ArrayList<Long>()
        setMaterial(0xFF3F51B5.toInt()) {
            Box(Modifier.size(200.dp).semantics { contentDescription = "Siguiente" }.holdToRepeat { ticks += it })
        }
        compose.onNodeWithContentDescription("Siguiente").performTouchInput {
            down(center)
            repeat(10) { k -> advanceEventTime(16); moveTo(center + androidx.compose.ui.geometry.Offset(0f, (k + 1) * 12f)) }
            advanceEventTime(1_200); up()
        }
        compose.waitForIdle()
        assertTrue("dragged away: no going through the song ($ticks)", ticks.isEmpty())
    }

    /** Held, an album card opens its menu (Material's card), with play, shuffle, next, queue, download, artist. */
    @Test fun albumHeldOpensItsMenu() {
        setMaterial(0xFF3F51B5.toInt()) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            val menu = androidx.compose.runtime.remember { com.rubengb.kalena.ui.components.CollectionMenuState() }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator, LocalCollectionMenu provides menu.open) {
                com.rubengb.kalena.ui.components.CollectionMenuSheet(menu)
                MaterialAlbumCard("Fine Line", "Harry Styles", null, CollectionRef(CollectionRef.Kind.ALBUM, "al1", "Fine Line", "Harry Styles", null, "a1")) {}
            }
        }
        compose.onNodeWithText("Fine Line").performTouchInput { longClick() }
        compose.waitForIdle()
        for (t in listOf("Reproducir", "Aleatorio", "Reproducir a continuación", "Añadir a la cola", "Ir al artista")) compose.onNodeWithText(t).assertIsDisplayed()
        if (System.getProperty("shots") != null) shot("gesto_menu_album")
    }

    /** The same in Galaxy (Jorge's rule of 18-nov: functions in both styles). */
    @Test fun albumHeldOpensItsMenuGalaxy() {
        val album = com.rubengb.kalena.domain.model.Album("al1", "Fine Line", listOf(com.rubengb.kalena.domain.model.ArtistRef("a1", "Harry Styles")), 2019, 12, null, null, false, null)
        setGalaxy {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            val menu = androidx.compose.runtime.remember { com.rubengb.kalena.ui.components.CollectionMenuState() }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator, LocalCollectionMenu provides menu.open) {
                com.rubengb.kalena.ui.components.CollectionMenuSheet(menu)
                com.rubengb.kalena.ui.components.AlbumCard(album, onClick = {})
            }
        }
        compose.onNodeWithText("Fine Line").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Aleatorio").assertIsDisplayed()
        if (System.getProperty("shots") != null) shot("gesto_menu_album_galaxy")
    }
}
