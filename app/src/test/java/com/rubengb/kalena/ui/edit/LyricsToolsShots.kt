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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Rubén, 17-dic («esas también habrá que cambiarlas»): «Sincronizar letra» and «Sincronizar» (tapping «Ahora»). */
open class LyricsToolsShots : com.rubengb.kalena.ui.material.MaterialShots() {
    internal fun show(name: String, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("tools_$name")
    }
    internal val track = song("LA GRACIOSA", "Quevedo")
    internal val lines = listOf("En ese corazón cabe poquita gente", "como en La Graciosa", "Y yo quiero ser de ahí", "Donde el mar se queda quieto", "y las casas son de arena")
        .mapIndexed { i, t -> com.rubengb.kalena.domain.model.LyricLine(t, 4_000L * i, emptyList()) }

    @Test fun sync() {
        container.lyricsOffsets.set(track.id, -500L)
        show("sync") { com.rubengb.kalena.ui.player.LyricsSyncSheet(track, onDismiss = {}) }
    }
    @Test fun tapSync() = show("tap_sync") { TapSyncDialog(track, lines, onDismiss = {}, onDone = {}, play = false) }

    /** A window's inside on its card (a text field inside an AlertDialog never lets Robolectric go idle). */
    @Composable
    private fun Window(title: String, buttons: @Composable () -> Unit, body: @Composable () -> Unit) {
        val scheme = androidx.compose.material3.MaterialTheme.colorScheme
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(scheme.surfaceContainerHigh).padding(24.dp),
        ) {
            androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.padding(top = 16.dp))
            body()
            androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) { buttons() }
        }
    }

    @Test fun paste() = show("paste") {
        Window("Pegar la letra", { androidx.compose.material3.TextButton({}) { androidx.compose.material3.Text("Cancelar") }; androidx.compose.material3.Button({}) { androidx.compose.material3.Text("Usar") } }) {
            MaterialLyricsTextBody("[00:04.34]En ese corazón cabe poquita gente\n[00:08.10]como en La Graciosa\n[00:12.00]Y yo quiero ser de ahí\n[00:15.80](Ser de ahí)", null) {}
        }
    }
    @Test fun search() = show("search") {
        val found = listOf(
            com.rubengb.kalena.data.repository.LyricsCandidate("lrc.red", "LA GRACIOSA", "Quevedo", 201_000, true, "1"),
            com.rubengb.kalena.data.repository.LyricsCandidate("LRCLIB", "La Graciosa", "Quevedo", 200_000, true, "2"),
            com.rubengb.kalena.data.repository.LyricsCandidate("LRCLIB", "La Graciosa (En directo)", "Quevedo", 214_000, false, "3"),
        )
        Window("Buscar la letra", { androidx.compose.material3.TextButton({}) { androidx.compose.material3.Text("Cancelar") } }) {
            MaterialLyricsSearchBody("Quevedo LA GRACIOSA", {}, {}, busy = false, problem = null, results = found, onPick = {})
        }
    }
}

/** 3.8.0: the same windows on a tablet held sideways. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LyricsToolsShotsTablet : LyricsToolsShots() {
    override val tablet = true
}
