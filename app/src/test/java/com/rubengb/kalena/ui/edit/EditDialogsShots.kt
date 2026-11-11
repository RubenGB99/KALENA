package com.rubengb.kalena.ui.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onAllNodesWithText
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
class EditDialogsShots : com.rubengb.kalena.ui.material.MaterialShots() {
    private fun show(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        assertTrue("Guardar", compose.onAllNodesWithText("Guardar").fetchSemanticsNodes().isNotEmpty())
        if (System.getProperty("shots") != null) shot(name)
    }
    private val lyrics = com.rubengb.kalena.data.repository.LrcParser.parse(
        "[00:04.34]En ese corazón cabe poquita gente\n[00:08.10]como en La Graciosa\n[00:12.00]Y yo quiero ser de ahí", "lrc.red",
    )!!

    @Test fun lyricsEditor() = show("m_edit_lyrics") { LyricsEditDialog(song("LA GRACIOSA", "Quevedo"), onDismiss = {}, shown = lyrics) }
    @Test fun songEditor() = show("m_edit_song") {
        SongEditDialog(song("LA GRACIOSA", "Quevedo"), onDismiss = {}, shown = SongInfo("LA GRACIOSA", listOf("Quevedo", "Elvis Crespo"), "Quevedo", "EL BAIFO", 2026, 12, 1))
    }
    @Test fun albumEditor() = show("m_edit_album") {
        val album = com.rubengb.kalena.domain.model.Album("al1", "EL BAIFO", listOf(com.rubengb.kalena.domain.model.ArtistRef("q", "Quevedo")), 2026, 12, null, null, false, null)
        AlbumEditDialog(album, listOf(song("LA GRACIOSA", "Quevedo")), onDismiss = {}, shown = AlbumInfo("EL BAIFO", "Quevedo", 2026))
    }
}
