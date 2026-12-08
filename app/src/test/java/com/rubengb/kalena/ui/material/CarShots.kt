package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.car.CarListPage
import com.rubengb.kalena.ui.car.CarNowPlayingScreen
import com.rubengb.kalena.ui.car.CarPill
import com.rubengb.kalena.ui.car.CarRow
import com.rubengb.kalena.ui.car.CarShell
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.CarHomeRoute
import com.rubengb.kalena.ui.navigation.CarNowPlayingRoute
import com.rubengb.kalena.ui.navigation.CarRecentRoute
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 3.6.30, for Jorge (Coche with Galaxy's look): Android Auto's layout — the side bar, «Sonando»
 * with big buttons, the lists as big rows — on a phone across and on a tablet. The lists are
 * filled by hand (there is no server here): the same rows the real screens draw.
 */
@org.robolectric.annotation.Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
open class CarShots : MaterialShots() {
    private fun show(name: String, tab: Any, nowPlaying: Boolean = false, connect: Boolean = true, content: @Composable (PaddingValues) -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        kotlinx.coroutines.runBlocking { container.settings.update { it.copy(carConnect = connect) } }
        val playingSong = song("Espresso", "Sabrina Carpenter").copy(artwork = art("car-espresso", 200f), album = "Short n' Sweet", durationMs = 175_000)
        playing(playingSong, durationMs = 175_000)
        compose.mainClock.autoAdvance = false
        setGalaxy {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                CarShell(
                    navigator = navigator,
                    onNowPlaying = nowPlaying,
                    onProfile = false,
                    tabRoute = tab,
                    miniVisible = true,
                    offlineChip = {},
                    content = content,
                )
            }
        }
        repeat(30) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot(name)
    }

    private val playlists = listOf(
        Triple("Para el coche", 24, 20f), Triple("Verano 2026", 57, 330f), Triple("Favoritas de Jorge", 112, 210f),
        Triple("Rock de siempre", 38, 0f), Triple("Para dormir", 19, 260f),
    )

    @Test fun nowPlaying() = show("coche_sonando", CarNowPlayingRoute, nowPlaying = true) { CarNowPlayingScreen(it) }

    @Test fun playlistsList() = show("coche_playlists", CarHomeRoute) { padding ->
        CarListPage("Playlists", padding, actions = { CarPill(null, "Orden: Personalizado") {} }) {
            items(playlists, key = { it.first }) { (name, count, hue) ->
                CarRow(art("car-pl-$name", hue), name, "$count canciones", Icons.AutoMirrored.Rounded.QueueMusic) {}
            }
        }
    }

    @Test fun recent() = show("coche_recientes", CarRecentRoute) { padding ->
        CarListPage("Recientes", padding) {
            items(listOf("Short n' Sweet" to "Sabrina Carpenter", "GNX" to "Kendrick Lamar", "Romance" to "Camila Cabello", "Hit Me Hard and Soft" to "Billie Eilish"), key = { it.first }) { (album, artist) ->
                CarRow(art("car-al-$album", album.length * 23f), album, artist, Icons.Rounded.Album) {}
            }
        }
    }

    @Test fun connectOff() = show("coche_connect_apagado", CarHomeRoute, connect = false) { padding ->
        CarListPage("Playlists", padding) {
            items(playlists.take(3), key = { it.first }) { (name, count, hue) ->
                CarRow(art("car-pl-$name", hue), name, "$count canciones", Icons.AutoMirrored.Rounded.QueueMusic) {}
            }
        }
    }

    // 3.6.50 (Jorge, 8-dic): Playlists as big covers, the new Radio and Biblioteca, the queue pill.
    @Test fun playlistsGrid() = show("coche_playlists_cuadricula", CarHomeRoute) { padding ->
        CarListPage("Playlists", padding) {
            items(playlists.chunked(3), key = { it.first().first }) { row ->
                androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(22.dp)) {
                    row.forEach { (name, count, hue) ->
                        com.rubengb.kalena.ui.car.CarPlaylistTile(
                            com.rubengb.kalena.domain.model.Playlist(id = "car-pl-$name", name = name, songCount = count, durationMs = null, artwork = art("car-pl-$name", hue)),
                            androidx.compose.ui.Modifier.weight(1f),
                        ) {}
                    }
                    repeat(3 - row.size) { androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.weight(1f)) }
                }
            }
        }
    }

    @Test fun radio() {
        listOf("LOS40" to 0xFFB1002A.toInt(), "Cadena 100" to 0xFFE5007E.toInt(), "Europa FM" to 0xFF0A3D91.toInt(), "Rock FM" to 0xFF1D1D1F.toInt(), "Kiss FM" to 0xFF7B1FA2.toInt())
            .forEach { (n, c) -> container.radio.add(com.rubengb.kalena.data.radio.RadioStation("u$n", n, "http://x", customLogo = logo(n, c))) }
        show("coche_radio", com.rubengb.kalena.ui.navigation.RadioRoute) { com.rubengb.kalena.ui.car.CarRadioScreen(it) }
    }

    @Test fun library() = show("coche_biblioteca", com.rubengb.kalena.ui.navigation.CarLibraryRoute) { com.rubengb.kalena.ui.car.CarLibraryScreen(it) }

    private fun logo(name: String, color: Int): String {
        val f = java.io.File(out, "covers/logo_${name.hashCode()}.png").also { it.parentFile!!.mkdirs() }
        val b = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); c.drawColor(color)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE; textSize = 40f; isFakeBoldText = true; textAlign = android.graphics.Paint.Align.CENTER }
        c.drawText(name, 120f, 134f, p)
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f.absolutePath
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CarTabletShots : CarShots() {
    override val tablet = true
}
