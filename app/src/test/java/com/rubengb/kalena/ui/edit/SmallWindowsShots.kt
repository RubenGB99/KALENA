package com.rubengb.kalena.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.library.CollaborationSplitter
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Rubén, 17-dic («esas también habrá que cambiarlas»): the small windows of the second batch. */
open class SmallWindowsShots : com.rubengb.kalena.ui.material.MaterialShots() {
    private fun show(name: String, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("small_$name")
    }
    private val ready = CollaborationSplitter.State.Ready(
        listOf(
            CollaborationSplitter.Candidate("1", "Quevedo, Elvis Crespo", false),
            CollaborationSplitter.Candidate("2", "Tyler, The Creator", true),
            CollaborationSplitter.Candidate("3", "Bad Bunny & Jhayco", false),
            CollaborationSplitter.Candidate("4", "Aitana, Sebastián Yatra", false),
        ),
        listOf(",", "&"), emptyList(),
    )

    @Test fun collaborations() = show("collaborations") { com.rubengb.kalena.ui.settings.CollaborationsDialog(ready, { _, _ -> }, {}) }
    @Test fun collaborationsReading() = show("collaborations_reading") { com.rubengb.kalena.ui.settings.CollaborationsDialog(CollaborationSplitter.State.Reading, { _, _ -> }, {}) }

    @Test fun removeApple() = show("remove_apple") { com.rubengb.kalena.ui.edit.RemoveApplePicturesDialog("Justice", {}, {}) }
    @Test fun changeCover() = show("change_cover") {
        val photo = System.getProperty("photo")?.let { java.io.File(it) }
        ChangeCoverDialog(uri = photo ?: "", artist = false, big = null, checked = true, onDismiss = {}, onConfirm = {})
    }

    /** A window's inside on its card (a text field inside an AlertDialog never lets Robolectric go idle). */
    @Composable
    private fun Window(title: String, symbol: String?, button: String, body: @Composable () -> Unit) {
        val scheme = androidx.compose.material3.MaterialTheme.colorScheme
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(scheme.surfaceContainerHigh).padding(24.dp),
            horizontalAlignment = if (symbol != null) androidx.compose.ui.Alignment.CenterHorizontally else androidx.compose.ui.Alignment.Start,
        ) {
            if (symbol != null) { com.rubengb.kalena.ui.material.MaterialDialogIcon(symbol); androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.padding(top = 16.dp)) }
            androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.padding(top = 16.dp))
            body()
            androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                androidx.compose.material3.TextButton({}) { androidx.compose.material3.Text("Cancelar") }
                com.rubengb.kalena.ui.material.MaterialDialogButton(button, {})
            }
        }
    }
    @Test fun editStation() = show("edit_station") {
        val st = com.rubengb.kalena.data.radio.RadioStation("kalena.x", "LOS40", "https://x")
        Window("Editar emisora", null, "Guardar") {
            com.rubengb.kalena.ui.radio.MaterialEditStationBody(st, "LOS40 Classic", {}, "LOS40", working = false, canReset = true, onPick = {}, onReset = {})
        }
    }
    @Test fun addStation() = show("add_station") {
        Window("Añadir con dirección", "radio", "Probar y añadir") {
            com.rubengb.kalena.ui.radio.MaterialAddStationBody("Cadena 100", {}, "https://", {}, null, trying = false)
        }
    }
    @Test fun displayName() = show("display_name") {
        Window("Nombre visible", "person", "Guardar") { com.rubengb.kalena.ui.profile.MaterialDisplayNameBody("Rubén") {} }
    }
}

/** 3.8.0: the same windows on a tablet held sideways. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SmallWindowsShotsTablet : SmallWindowsShots() {
    override val tablet = true
}
