package com.rubengb.kalena.ui.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Rubén, 17-dic: the last windows of 3.8.0, the ones that already existed (before and after). */
open class LastWindowsShots : com.rubengb.kalena.ui.material.MaterialShots() {
    internal fun show(name: String, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("last_$name")
    }

    @Test fun view() = show("view") {
        com.rubengb.kalena.ui.library.ViewOptionsSheet(
            com.rubengb.kalena.data.settings.ViewSection.ALBUMS,
            com.rubengb.kalena.data.settings.ViewConfig(com.rubengb.kalena.data.settings.ViewMode.GRID, 2),
            onChange = {}, onDismiss = {},
        )
    }
    @Test fun mixed() = show("mixed") {
        fun f(depth: Int?, rate: Int?, codec: String = "flac") = com.rubengb.kalena.domain.model.FileAudioInfo(codec, codec, null, 900_000, depth, rate, 2, "stereo", com.rubengb.kalena.domain.model.SpatialFormat.NONE, null)
        val songs = listOf(song("Golden", "Harry Styles"), song("Watermelon Sugar", "Harry Styles"), song("Adore You", "Harry Styles"))
            .map { it.copy(artwork = com.rubengb.kalena.domain.model.ArtworkRef("zz_green", "t")) }
        com.rubengb.kalena.ui.components.MixedQualitySheet(songs, mapOf(songs[0].id to f(24, 48_000), songs[1].id to f(16, 44_100), songs[2].id to f(null, 44_100, "mp3")), onDismiss = {})
    }
    @Test fun modes() = show("modes") { com.rubengb.kalena.ui.components.PlaylistModesDialog("p1", "Verano 2026", onDismiss = {}) }
    @Test fun confirm() = show("confirm") {
        com.rubengb.kalena.ui.material.MaterialDialog(
            icon = "delete", title = "¿Borrar la playlist?", text = "Se borra «Verano 2026» de Jellyfin y de todas tus apps. Las canciones no se tocan.",
            confirm = "Borrar", onConfirm = {}, onDismiss = {}, danger = true,
        )
    }

    // New in 3.8.0 (no «before» to compare: they were inside Ajustes).
    @Test fun motionCovers() = show("motion_covers") { com.rubengb.kalena.ui.settings.MotionCoversDialog({}, {}, {}) }
    @Test fun playsReset() = show("plays_reset") { com.rubengb.kalena.ui.settings.PlaysResetDialog({}, {}) }

    @Composable
    private fun Window(title: String, symbol: String, body: @Composable () -> Unit) {
        val scheme = androidx.compose.material3.MaterialTheme.colorScheme
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(scheme.surfaceContainerHigh).padding(24.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            com.rubengb.kalena.ui.material.MaterialDialogIcon(symbol)
            androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = scheme.onSurface, modifier = androidx.compose.ui.Modifier.padding(vertical = 16.dp))
            body()
        }
    }
    @Test fun lyricsFont() = show("lyrics_font") {
        Window("Tipografía de las letras", "text_fields") { com.rubengb.kalena.ui.settings.MaterialLyricsFontBody({ s -> if (s == com.rubengb.kalena.data.fonts.LyricsFontSlot.BIG) "SF Pro Display Bold.otf" else null }, {}, {}) }
    }
    @Test fun endpoints() = show("endpoints") {
        Window("Direcciones del servidor", "dns") { com.rubengb.kalena.ui.settings.MaterialEndpointsBody("http://192.168.1.100:8096", {}, "https://musica.example/jellyfin", {}) }
    }
}

/** 3.8.0: the same windows on a tablet held sideways. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LastWindowsShotsTablet : LastWindowsShots() {
    override val tablet = true
}
