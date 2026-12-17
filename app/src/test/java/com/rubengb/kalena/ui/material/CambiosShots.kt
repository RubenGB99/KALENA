package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.components.LineProgress
import com.rubengb.kalena.ui.components.Spinner
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Rubén, 16-dic: «quiero imágenes de lo que has cambiado»: each piece as it was (left) and as it is (right). */
class CambiosShots : MaterialShots() {
    private fun settle() { repeat(40) { compose.mainClock.advanceTimeBy(16) }; compose.waitForIdle() }

    /** What loads: the spinner and the bar of before, the new ones of Material 3 Expressive. */
    @Test fun carga() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val scheme = MaterialTheme.colorScheme
            Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(40.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(56.dp), color = scheme.primary, strokeWidth = 5.dp) }
                    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) { Spinner(Modifier.size(72.dp)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(progress = { 0.6f }, modifier = Modifier.width(150.dp), color = scheme.primary, trackColor = scheme.secondaryContainer)
                    LineProgress({ 0.6f }, Modifier.width(150.dp))
                }
            }
        }
        settle()
        shot("cambio_carga")
    }

    /** A whole screen loading. */
    @Test fun cargaPantalla() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) { com.rubengb.kalena.ui.components.LoadingState() }
        settle()
        shot("retoque_carga")
    }

    /** The ⋮ of a song, as one list before and in blocks now (the same entries). */
    @Test fun menu() {
        assumeTrue(System.getProperty("shots") != null)
        val e = listOf(
            MenuEntry("playlist_play", "Reproducir a continuación") {}, MenuEntry("queue_music", "Añadir a la cola") {},
            MenuEntry("playlist_add", "Añadir a una playlist") {}, MenuEntry("favorite", "Me gusta") {}, MenuEntry("download", "Descargar") {},
            MenuEntry("album", "Ir al álbum") {}, MenuEntry("person", "Ir al artista") {}, MenuEntry("sync", "Sincronizar letra") {},
            MenuEntry("info", "Información") {},
        )
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            Box(Modifier.fillMaxWidth().padding(top = 40.dp, end = 16.dp), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.size(48.dp))
                MaterialMenu(true, {}, e, look = MenuLook.GROUPED)
            }
        }
        settle()
        shot("cambio_menu_ahora")
    }
}
