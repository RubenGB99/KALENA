package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.components.LineProgress
import com.rubengb.kalena.ui.components.RingProgress
import com.rubengb.kalena.ui.components.Spinner
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Material 3 Expressive's pieces in style Material (Rubén, 16-dic: «quiero los elementos Material
 * nuevos y que sustituyan a los antiguos»): what loads, the bars, the button groups, the player's
 * toggles and the ⋮ menu's groups, on one sheet; and Galaxy, which keeps its own.
 */
class ExpressivePiecesShots : MaterialShots() {
    private fun settle(ms: Int = 1200) { repeat(ms / 16) { compose.mainClock.advanceTimeBy(16) }; compose.waitForIdle() }

    @androidx.compose.runtime.Composable private fun Label(t: String) = Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

    @androidx.compose.runtime.Composable
    private fun Sheet() {
        val scheme = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Label("Cargando")
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Spinner(Modifier.size(48.dp))
                Spinner(Modifier.size(24.dp))
                RingProgress({ 0.62f }, Modifier.size(64.dp), color = scheme.primary, trackColor = scheme.surfaceContainerHighest)
            }
            Label("Barras")
            LineProgress({ 0.55f }, Modifier.width(260.dp))
            LineProgress(null, Modifier.width(260.dp))
            Label("Botones")
            ActionGroup(
                listOf(
                    GroupButton("Reproducir", "play_arrow", {}) { s, m -> MaterialButton("Reproducir", "play_arrow", filled = true, onClick = {}, iconFill = true, modifier = m, interactionSource = s) },
                    GroupButton("Aleatorio", "shuffle", {}) { s, m -> MaterialButton("Aleatorio", "shuffle", filled = false, onClick = {}, modifier = m, interactionSource = s) },
                ),
                Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ExtraButton("shuffle", "Aleatorio", on = false) {}
                ExtraButton("shuffle", "Aleatorio", on = true) {}
                ExtraButton("repeat", "Repetir", on = false) {}
                ExtraButton("repeat_one", "Repetir una", on = true) {}
            }
        }
    }

    @Test fun pieces() {
        setMaterial(0xFF3D7F7E.toInt()) { Sheet() }
        settle()
        if (System.getProperty("shots") != null) shot("expresivo_piezas")
    }

    @Test fun menu() {
        setMaterial(0xFF3D7F7E.toInt()) {
            Box(Modifier.fillMaxWidth().padding(top = 40.dp, end = 16.dp), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.size(48.dp))
                MaterialMenu(true, {}, listOf(
                    MenuEntry("playlist_play", "Reproducir a continuación") {},
                    MenuEntry("queue_music", "Añadir a la cola") {},
                    MenuEntry("playlist_add", "Añadir a una playlist") {},
                    MenuEntry("favorite", "Me gusta") {},
                    MenuEntry("download", "Descargar") {},
                    MenuEntry("album", "Ir al álbum") {},
                    MenuEntry("person", "Ir al artista") {},
                    MenuEntry("lyrics", "Editar letra") {},
                    MenuEntry("info", "Información") {},
                ), look = MenuLook.GROUPED)
            }
        }
        settle(600)
        if (System.getProperty("shots") != null) shot("expresivo_menu")
    }

    @Test fun sortMenu() {
        setMaterial(0xFF3D7F7E.toInt()) {
            Box(Modifier.fillMaxWidth().padding(top = 40.dp, end = 16.dp), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.size(48.dp))
                MaterialMenu(true, {}, listOf(
                    MenuEntry("sort_by_alpha", "Nombre") {},
                    MenuEntry("schedule", "Añadido recientemente", checked = true) {},
                    MenuEntry("calendar_month", "Año") {},
                ), look = MenuLook.CHOICE)
            }
        }
        settle(600)
        if (System.getProperty("shots") != null) shot("expresivo_orden")
    }

    /** Pressing «Reproducir» in the group: it widens and «Aleatorio» makes room; let go, back. */
    @Test fun groupPress() {
        setMaterial(0xFF3D7F7E.toInt()) { Sheet() }
        settle()
        compose.mainClock.autoAdvance = false
        val node = compose.onNodeWithText("Reproducir")
        val shots = System.getProperty("shots") != null
        node.performTouchInput { down(center) }
        for (k in 0..14) { compose.mainClock.advanceTimeBy(16); if (shots) shot("expresivo_pulsar_%02d".format(k)) }
        node.performTouchInput { up() }
        for (k in 15..34) { compose.mainClock.advanceTimeBy(16); if (shots) shot("expresivo_pulsar_%02d".format(k)) }
    }

    /** Groups: same order, a new group where the kind changes; an order to choose is one group. */
    @Test fun groups() {
        val e = listOf(
            MenuEntry("playlist_play", "a") {}, MenuEntry("queue_music", "b") {}, MenuEntry("favorite", "c") {},
            MenuEntry("delete", "Quitar descarga") {}, MenuEntry("album", "d") {}, MenuEntry("edit", "e") {}, MenuEntry("info", "f") {},
        )
        val g = menuGroups(e)
        assertTrue("groups: ${g.map { it.map { x -> x.label } }}", g.map { it.map { x -> x.label } } == listOf(listOf("a", "b"), listOf("c", "Quitar descarga"), listOf("d"), listOf("e", "f")))
        // An order: one group. The player's menu with the timer on: the timer apart, the rest as ever.
        val sort = menuGroups(listOf(MenuEntry("sort_by_alpha", "1") {}, MenuEntry("schedule", "2", checked = true) {}, MenuEntry("calendar_month", "3") {}))
        assertTrue(sort.size == 1)
        val timer = menuGroups(listOf(MenuEntry("bedtime", "t", checked = true) {}, MenuEntry("playlist_play", "a") {}, MenuEntry("favorite", "c") {}))
        assertTrue("timer: ${timer.map { it.size }}", timer.map { it.size } == listOf(1, 1, 1))
        assertTrue(g.flatten() == e)
        // An album's ⋮ as built (pin, download, playlist, favourite, queue, next, edit): to listen, to keep, to change.
        val album = menuOrder(listOf(
            MenuEntry("push_pin", "Fijar") {}, MenuEntry("download", "Descargar") {}, MenuEntry("playlist_add", "Playlist") {},
            MenuEntry("favorite", "Favoritos") {}, MenuEntry("queue_music", "Cola") {}, MenuEntry("playlist_play", "A continuación") {},
            MenuEntry("edit", "Editar") {},
        ))
        assertTrue("album: ${album.map { it.label }}", menuGroups(album).map { it.map { x -> x.label } } == listOf(listOf("A continuación", "Cola", "Playlist"), listOf("Favoritos", "Descargar", "Fijar"), listOf("Editar")))
        // The player's: the timer last, on its own.
        val player = menuOrder(listOf(MenuEntry("bedtime", "Temporizador") {}, MenuEntry("playlist_play", "a") {}, MenuEntry("info", "i") {}))
        assertTrue(player.last().label == "Temporizador")
    }
}


