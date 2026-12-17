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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

/** Rubén, 11-nov, 11:16: «todo lo que no esté en Material pasarlo a Material». What each window looks like in Material. */
class MaterialAuditShots : com.rubengb.kalena.ui.material.MaterialShots() {
    private fun show(name: String, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        // (A text field's cursor never lets Compose go idle.)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("audit_$name")
    }
    private val album = com.rubengb.kalena.domain.model.Album("al1", "EL BAIFO", listOf(com.rubengb.kalena.domain.model.ArtistRef("q", "Quevedo")), 2026, 12, null, null, false, null)
    private val station = com.rubengb.kalena.data.radio.RadioStation("kalena.x", "LOS40", "https://x")

    @Test fun albumEdit() = show("album_edit") { AlbumEditDialog(album, listOf(song("LA GRACIOSA", "Quevedo")), onDismiss = {}) }
    // 3.8.0: a text field inside an AlertDialog never lets Robolectric go idle (it lays itself out
    // forever in the dialog's window), so these three show the window's inside, the real code.
    @Test fun stationEdit() = show("station_edit") { com.rubengb.kalena.ui.radio.MaterialEditStationBody(station, "LOS40", {}, "LOS40", working = false, canReset = false, onPick = {}, onReset = {}) }
    @Test fun stationAdd() = show("station_add") { com.rubengb.kalena.ui.radio.MaterialAddStationBody("", {}, "", {}, null, trying = false) }
    @Test fun displayName() = show("display_name") { com.rubengb.kalena.ui.profile.MaterialDisplayNameBody("Rubén") {} }
    @Test fun sleep() = show("sleep") { com.rubengb.kalena.ui.player.SleepTimerDialog(onDismiss = {}) }
    @Test fun credits() = show("credits") { com.rubengb.kalena.ui.settings.CreditsSheet(onDismiss = {}) }
    @Test fun goTo() = show("goto") { com.rubengb.kalena.ui.player.GoToSheet(song("LA GRACIOSA", "Quevedo"), onDismiss = {}) }
    @Test fun quality() = show("quality") { com.rubengb.kalena.ui.player.QualitySheet(song("LA GRACIOSA", "Quevedo"), onDismiss = {}) }
    // Rubén, 17-dic: with the data of a real FLAC (24 bits, 96 kHz, Dolby Atmos too).
    @Test fun qualityFull() = show("quality_full") {
        com.rubengb.kalena.ui.player.QualitySheet(song("LA GRACIOSA", "Quevedo"), onDismiss = {}, shown = com.rubengb.kalena.domain.model.FileAudioInfo(
            codec = "flac", container = "flac", profile = null, bitrate = 4_608_000, bitDepth = 24, sampleRate = 96_000, channels = 2,
            channelLayout = "stereo", spatial = com.rubengb.kalena.domain.model.SpatialFormat.NONE, sizeBytes = 120_000_000,
        ))
    }
    @Test fun applePhotos() = show("apple_photos") { com.rubengb.kalena.ui.settings.ApplePhotosDialog(setOf(com.rubengb.kalena.data.settings.ApplePicture.PHOTO, com.rubengb.kalena.data.settings.ApplePicture.LOGO), { emptyList() }, { _, _ -> }, {}) }
    // Rubén, 17-dic: «Elegir artistas» open, with a search list and two chosen. Only the window's inside:
    // a text field inside an AlertDialog never lets Robolectric go idle (the same as gemini, stationAdd…).
    @Test fun applePhotosChoose() {
        val names = listOf("Harry Styles", "Taylor Swift", "Sabrina Carpenter", "Dua Lipa", "Bad Bunny", "Rosalía", "Aitana", "Olivia Rodrigo")
        val list = names.mapIndexed { i, n -> com.rubengb.kalena.domain.model.Artist("a$i", n, null, null, null, false) }
        show("apple_photos_choose") {
            val scheme = androidx.compose.material3.MaterialTheme.colorScheme
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.padding(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(scheme.surfaceContainerHigh).padding(24.dp),
            ) {
                androidx.compose.material3.Text("Fotos y logos de Apple Music", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
                androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.padding(top = 16.dp))
                com.rubengb.kalena.ui.settings.MaterialApplePhotosBody(
                    kinds = setOf(com.rubengb.kalena.data.settings.ApplePicture.PHOTO), onKind = {}, who = 2, onWho = {},
                    query = "", onQuery = {}, artists = list, chosen = setOf("a0", "a3"), onArtist = {},
                )
            }
        }
    }
    @Test fun update() {
        container.updates.present(com.rubengb.kalena.data.update.AppUpdate("3.1.8", listOf("Una novedad", "Otra"), "https://x/k.apk", 40_000_000))
        show("update") { com.rubengb.kalena.ui.update.UpdateScreen(container.updates) }
    }

    @Test fun radioSettings() = show("radio_settings") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "RADIO") }
    @Test fun lyricsSettings() = show("lyrics_settings") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "LYRICS") }
    @Test fun cacheSettings() = show("cache_settings") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "CACHE") }
    @Test fun aboutSettings() = show("about_settings") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "ABOUT") }
    @Test fun equalizer() = show("equalizer") { com.rubengb.kalena.ui.settings.EqualizerScreen(androidx.compose.foundation.layout.PaddingValues()) }

    @Test fun sound() = show("s_sound") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "SOUND") }
    @Test fun playback() = show("s_playback") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "PLAYBACK") }
    @Test fun appearance() = show("s_appearance") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "APPEARANCE") }
    @Test fun playerS() = show("s_player") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "PLAYER") }
    @Test fun homeS() = show("s_home") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "HOME") }
    @Test fun libraryS() = show("s_library") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "LIBRARY") }
    @Test fun connectionS() = show("s_connection") { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "CONNECTION") }

    @Test fun login() = show("login") { com.rubengb.kalena.ui.login.LoginScreen(null) }
}
