package com.rubengb.kalena.ui.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.edit.AlbumInfo
import com.rubengb.kalena.data.edit.SongInfo
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The editors in Material (Rubén, 11-nov, 11:16: «todo lo que no esté en Material pasarlo a
 * Material»): Material's page bar (the arrow alone, no circle) and «Guardar».
 */
open class EditDialogsShots : com.rubengb.kalena.ui.material.MaterialShots() {
    private fun show(name: String, save: Boolean = true, then: () -> Unit = {}, content: @androidx.compose.runtime.Composable () -> Unit) {
        fakeServerCovers()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        if (save) assertTrue("Guardar", compose.onAllNodesWithText("Guardar").fetchSemanticsNodes().isNotEmpty())
        then()
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        if (System.getProperty("shots") != null) shot(name)
    }
    /** The real cover of -Pphoto (see fakeServerCovers). */
    private val photo = com.rubengb.kalena.domain.model.ArtworkRef("zz_green", "t")
    private val lyrics = com.rubengb.kalena.data.repository.LrcParser.parse(
        "[00:04.34]En ese corazón cabe poquita gente\n[00:08.10]como en La Graciosa\n[00:12.00]Y yo quiero ser de ahí\n[00:15.80](Ser de ahí)\n" +
            "[00:19.20]Donde el mar se queda quieto\n[00:23.00]y las casas son de arena\n[00:26.70]Si me das la mano\n[00:30.10]te enseño la isla entera\n[00:33.90]La Graciosa, La Graciosa", "lrc.red",
    )!!

    // Material's editor (17-dic): «Guardar» appears when something changed.
    @Test fun lyricsEditor() = show("m_edit_lyrics", save = false) { LyricsEditDialog(song("LA GRACIOSA", "Quevedo"), onDismiss = {}, shown = lyrics) }
    @Test fun lyricsEditorLineOpen() = show("m_edit_lyrics_linea", save = false, then = {
        compose.onNodeWithTag("lyrics_line_2").performClick()
    }) { LyricsEditDialog(song("LA GRACIOSA", "Quevedo"), onDismiss = {}, shown = lyrics) }
    @Test fun lyricsEditorChanged() = show("m_edit_lyrics_cambiada", save = false, then = {
        compose.onNodeWithTag("lyrics_line_1").performClick()
        repeat(5) { compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithText("Borrar").performClick()
    }) { LyricsEditDialog(song("LA GRACIOSA", "Quevedo"), onDismiss = {}, shown = lyrics) }
    @Test fun songEditor() = show("m_edit_song", save = false) {
        SongEditDialog(song("LA GRACIOSA", "Quevedo").copy(artwork = photo), onDismiss = {}, shown = SongInfo("LA GRACIOSA", listOf("Quevedo", "Elvis Crespo"), "Quevedo", "EL BAIFO", 2026, 12, 1))
    }
    @Test fun songEditorChanged() = show("m_edit_song_cambiada", save = false, then = {
        compose.onNodeWithTag("edit_title").performTextReplacement("LA GRACIOSA (Remix)")
    }) {
        SongEditDialog(song("LA GRACIOSA", "Quevedo").copy(artwork = photo), onDismiss = {}, shown = SongInfo("LA GRACIOSA", listOf("Quevedo", "Elvis Crespo"), "Quevedo", "EL BAIFO", 2026, 12, 1))
    }
    @Test fun albumEditor() = show("m_edit_album", save = false) {
        val album = com.rubengb.kalena.domain.model.Album("al1", "EL BAIFO", listOf(com.rubengb.kalena.domain.model.ArtistRef("q", "Quevedo")), 2026, 12, null, null, false, null).copy(artwork = photo)
        AlbumEditDialog(album, listOf(song("LA GRACIOSA", "Quevedo")), onDismiss = {}, shown = AlbumInfo("EL BAIFO", "Quevedo", 2026))
    }
}

/** Review of 3.8.0: the lyrics editor's tools and «Guardar» on a 360 dp phone (many Samsungs). */
@org.robolectric.annotation.Config(qualifiers = "w360dp-h780dp-xxhdpi")
class EditDialogsNarrowShots : EditDialogsShots()
