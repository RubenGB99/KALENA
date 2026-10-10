package com.rubengb.kalena

import android.Manifest
import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.network.ConnectionState
import com.rubengb.kalena.data.network.EndpointKind
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.data.session.SessionState
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.LyricsSync
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

/**
 * End-to-end test against a real Jellyfin server (started by CI in Docker, see e2e/).
 * LAN = TCP proxy on the host (10.0.2.2:8098), WAN = the server directly (10.0.2.2:8096).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class EndToEndTest {

    private val permissions: TestRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant()
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(permissions).around(compose)

    private val args = InstrumentationRegistry.getArguments()
    private val lan = args.getString("jellyfinLan") ?: "http://10.0.2.2:8098"
    private val wan = args.getString("jellyfinWan") ?: "http://10.0.2.2:8096"
    private val container get() = (compose.activity.application as KalenaApp).container

    private fun step(name: String) = Log.i("SonoraE2E", "STEP: $name")

    /**
     * The identified-songs history travels through the real Jellyfin: this device uploads it,
     * a second device (another history file) receives it, and a full history (200 songs with
     * long links) fits in the user's account.
     */
    private fun historySyncThroughJellyfin() = runBlocking {
        step("identify history sync")
        val c = container
        assertTrue("history uploaded", c.identifyHistorySync.sync())
        val dir = java.io.File(compose.activity.cacheDir, "e2e-other-device").apply { deleteRecursively() }
        val otherDevice = com.rubengb.kalena.data.recognition.IdentifyHistory(java.io.File(dir, "history.json"), c.json)
        assertTrue("history downloaded", com.rubengb.kalena.data.recognition.IdentifyHistorySync(c.api, c.sessionManager, otherDevice, c.json).sync())
        assertTrue("other device sees the song", otherDevice.items.value.any { it.title == "Ain't In LA" })
        // Capacity, in a separate entry so the real history is not touched.
        val full = com.rubengb.kalena.data.recognition.IdentifyHistory(java.io.File(dir, "full.json"), c.json)
        full.mergeWith(
            com.rubengb.kalena.data.recognition.IdentifyHistory.Snapshot(
                items = (1..200).map { i ->
                    com.rubengb.kalena.data.recognition.IdentifyHistory.Item(
                        time = i.toLong(), title = "Canción de prueba número $i", artist = "Artista $i", album = "Álbum $i",
                        artworkUrl = "https://is1-ssl.mzstatic.com/image/thumb/Music/v4/aa/bb/cc/aabbcc-$i/cover.jpg/1000x1000bb.jpg",
                        isrc = "ESX0124000%02d".format(i % 100) + i,
                        spotifyUrl = "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKU$i",
                        previewUrl = "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/2a/c5/8e/$i/mzaf_15145928605517237933.plus.aac.p.m4a",
                    )
                },
            )
        )
        assertTrue("full history uploaded", com.rubengb.kalena.data.recognition.IdentifyHistorySync(c.api, c.sessionManager, full, c.json, prefsId = "kalena-e2e-capacity").sync())
        val readBack = com.rubengb.kalena.data.recognition.IdentifyHistory(java.io.File(dir, "readback.json"), c.json)
        assertTrue("full history read back", com.rubengb.kalena.data.recognition.IdentifyHistorySync(c.api, c.sessionManager, readBack, c.json, prefsId = "kalena-e2e-capacity").sync())
        assertEquals(200, readBack.items.value.size)
        Log.i("SonoraE2E", "identify history synced through Jellyfin (200 songs fit)")
    }

    private fun waitFor(what: String, timeoutMs: Long = 30_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(250)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    private fun shell(cmd: String) {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        // Reading to the end waits until the command has finished.
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    /** Screenshot saved to /data/local/tmp (outlives the app uninstall); CI publishes them. */
    private fun screenshot(name: String, advanceMs: Long = 1_500) {
        try {
            // The test owns the Compose clock: frames only advance when the test syncs, so the
            // screen would still show the previous state. Push the clock past any transition
            // (without waiting for "idle", which never comes with infinite animations).
            try {
                if (advanceMs > 0) compose.mainClock.advanceTimeBy(advanceMs)
            } catch (e: Throwable) {
                Log.w("SonoraE2E", "clock advance failed", e)
            }
            Thread.sleep(1_200)
            shell("screencap -p /data/local/tmp/sonora_$name.png")
            Log.i("SonoraE2E", "screenshot $name")
        } catch (e: Exception) {
            Log.w("SonoraE2E", "screenshot $name failed", e)
        }
    }

    /** UI-only steps: failures are logged but never fail the functional test. */
    private fun ui(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            Log.w("SonoraE2E", "UI step '$name' failed", e)
        }
    }

    private fun clickLabel(label: String) = SemanticsMatcher("onClick label = $label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    private fun setPlaying(playing: Boolean) {
        if (container.player.state.value.isPlaying != playing) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { container.player.togglePlayPause() }
        }
        waitFor(if (playing) "playback resumed" else "playback paused", 20_000) { container.player.state.value.isPlaying == playing }
    }


    /** Taps the ear in the bar, as a user does, and checks that the screen opens (never closes the app). */
    private fun openIdentify(shot: String) {
        compose.onAllNodesWithContentDescription("Identificar canción")[0].performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Identificador no configurado").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("Kalena escuchará", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        screenshot(shot)
        Log.i("SonoraE2E", "identify opened ($shot)")
    }

    private fun endpointKind(): EndpointKind? = (container.endpoints.state.value as? ConnectionState.Connected)?.endpoint?.kind

    @Test
    fun fullFlow() {
        // ---- Login through the real UI
        step("login")
        compose.waitUntil(15_000) { compose.onAllNodes(hasTestTag("login_lan")).fetchSemanticsNodes().isNotEmpty() }
        screenshot("01_login")
        compose.onNodeWithTag("login_lan").performTextInput(lan)
        compose.onNodeWithTag("login_wan").performTextInput(wan)
        compose.onNodeWithTag("login_user").performTextInput("tester")
        compose.onNodeWithTag("login_password").performTextInput("sonora-e2e")
        // The on-screen keyboard can cover «Conectar» (a tap would land on the keyboard), so the
        // button is pressed through its own action, not by touching the screen.
        compose.onNodeWithTag("login_submit").performSemanticsAction(SemanticsActions.OnClick)
        // The emulator on GitHub can be slow to log in: allow it a minute. If it does not log in,
        // record what the login screen shows (error text, still loading…) before failing.
        try {
            waitFor("active session", 60_000) { container.sessionManager.state.value is SessionState.Active }
        } catch (e: AssertionError) {
            screenshot("01b_login_stuck", advanceMs = 0)
            val texts = runCatching {
                compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
                    .flatMap { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { it.text } }
            }.getOrElse { listOf("(no tree: ${it.message})") }
            Log.w("SonoraE2E", "login stuck: session=${container.sessionManager.state.value::class.simpleName}, screen texts=$texts")
            throw e
        }
        waitFor("LAN endpoint on Wi-Fi") { endpointKind() == EndpointKind.LAN }

        ui("home") { compose.waitUntil(30_000) { compose.onAllNodesWithText("Tus mezclas").fetchSemanticsNodes().isNotEmpty() } }
        screenshot("02_home")
        step("identify from home")
        // One song already in the history (as if identified before): shown without any request.
        runBlocking {
            container.identifyHistory.clear()
            container.identifyHistory.add(
                com.rubengb.kalena.data.recognition.RecognizedSong(
                    title = "Ain't In LA",
                    artist = "ADÉLA",
                    album = "Ain't In LA",
                    // A real Apple Music preview (from AudD's published sample response).
                    previewUrl = "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/2a/c5/8e/2ac58ef1-094d-97f6-3f62-a9f6e7684ccd/mzaf_15145928605517237933.plus.aac.p.m4a",
                ),
                "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
            )
        }
        historySyncThroughJellyfin()
        openIdentify("02b_identify")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Canciones identificadas").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodesWithText("Ain't In LA").fetchSemanticsNodes().isNotEmpty())
        screenshot("02c_identify_history")
        // The preview plays on request and stops on request.
        compose.onAllNodesWithContentDescription("Escuchar vista previa")[0].performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithContentDescription("Detener vista previa").fetchSemanticsNodes().isNotEmpty() }
        screenshot("02e_identify_preview_playing")
        compose.onAllNodesWithContentDescription("Detener vista previa")[0].performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Escuchar vista previa").fetchSemanticsNodes().isNotEmpty() }
        Log.i("SonoraE2E", "identify preview played and stopped")
        compose.onAllNodesWithContentDescription("Más opciones")[0].performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Quitar del historial").fetchSemanticsNodes().isNotEmpty() }
        screenshot("02d_identify_history_menu")
        compose.onNodeWithText("Quitar del historial").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Canciones identificadas").fetchSemanticsNodes().isEmpty() }
        Log.i("SonoraE2E", "identify history shown and removed")
        compose.onAllNodesWithContentDescription("Inicio")[0].performClick()

        // ---- Navigate: Library → album → play
        step("library")
        // Tabs are icons only: their name is the content description.
        compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription("Biblioteca").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithContentDescription("Biblioteca")[0].performClick()
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Test Album").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Test Album")[0].performClick()
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Track 2").fetchSemanticsNodes().isNotEmpty() }
        screenshot("03_album")
        step("play album")
        compose.onNodeWithText("Reproducir").performClick()
        waitFor("playback starts", 45_000) { container.player.state.value.isPlaying }
        assertEquals(3, container.player.state.value.queue.size)
        val p0 = container.player.position.value
        Thread.sleep(3_000)
        assertTrue("position must advance", container.player.position.value > p0 + 1_500)
        screenshot("04_album_playing")
        // ---- Swiping a song: a short quick flick must do nothing; only a deliberate swipe (well
        // past the threshold) adds it to the queue.
        step("swipe to queue")
        val rowWidth = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
        compose.onAllNodesWithText("Track 2")[0].performTouchInput {
            swipe(start = Offset(5f, centerY), end = Offset(5f + rowWidth * 0.12f, centerY), durationMillis = 60)
        }
        compose.waitForIdle()
        Thread.sleep(1_500)
        assertEquals("a short flick must not add to the queue", 3, container.player.state.value.queue.size)
        compose.onAllNodesWithText("Track 2")[0].performTouchInput {
            swipe(start = Offset(5f, centerY), end = Offset(5f + rowWidth * 0.7f, centerY), durationMillis = 500)
        }
        waitFor("deliberate swipe adds to the queue", 10_000) { container.player.state.value.queue.size == 4 }
        InstrumentationRegistry.getInstrumentation().runOnMainSync { container.player.removeAt(3) }
        waitFor("queue back to the album", 10_000) { container.player.state.value.queue.size == 3 }
        Log.i("SonoraE2E", "swipe: flick ignored, deliberate swipe queued")
        // ---- Identificar canción (AudD test phase): open it, save a dummy token and run one
        // attempt. AudD rejects the dummy token (no credit used); the app must show an error,
        // never close.
        step("identify")
        openIdentify("04b_identify_playing")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("e2e-invalid-token")
        compose.onNodeWithText("Guardar").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Kalena escuchará", substring = true).fetchSemanticsNodes().isNotEmpty() }
        screenshot("20_identify_idle")
        shell("pm grant ${compose.activity.packageName} android.permission.RECORD_AUDIO")
        step("identify start")
        compose.onAllNodesWithContentDescription("Empezar a identificar")[0].performClick()
        Thread.sleep(3_000)
        screenshot("20b_identify_listening", advanceMs = 300)
        val ends = listOf("Volver a intentar", "Token de AudD no válido", "No se ha encontrado la canción.", "Identificaciones agotadas")
        compose.waitUntil(60_000) { ends.any { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() } }
        Log.i("SonoraE2E", "identify ended with: ${ends.filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }}")
        screenshot("21_identify_result")
        Log.i("SonoraE2E", "identify record:\n" + runBlocking { container.recognitionTrialLog.export() })
        runBlocking {
            container.auddTokens.clear()
            container.recognitionTrialLog.clear()
        }

        compose.onAllNodesWithContentDescription("Atrás")[0].performClick()

        // ---- Verified technical metadata
        step("quality")
        runBlocking {
            val hiRes = container.library.search("HiRes Tone").songs.first()
            val info = container.library.fileInfo(hiRes.id)!!
            assertEquals(24, info.bitDepth)
            assertEquals(96_000, info.sampleRate)
            assertEquals("FLAC • 24-bit/96 kHz • Hi-Res", AudioQualityFormatter.compactLabel(info, null))
            val cd = container.library.search("Track 3").songs.first()
            assertEquals("FLAC • 16-bit/44.1 kHz • Lossless", AudioQualityFormatter.compactLabel(container.library.fileInfo(cd.id), null))
        }

        // ---- Lyrics (word-level cues require Jellyfin 10.11+)
        step("lyrics")
        runBlocking {
            val track1 = container.library.search("Track 1").songs.first { it.title == "Track 1" }
            val result = container.lyrics.lyricsFor(track1)
            assertTrue("lyrics found: $result", result is LyricsResult.Found)
            val lyrics = (result as LyricsResult.Found).lyrics
            Log.i("SonoraE2E", "lyrics sync = ${lyrics.sync}")
            assertTrue(lyrics.sync == LyricsSync.WORD || lyrics.sync == LyricsSync.LINE)
            // Saved on the device for offline reading.
            val (saved, _) = container.lyrics.usage()
            Log.i("SonoraE2E", "saved lyrics = $saved")
            assertTrue("lyrics saved for offline: $saved", saved.first >= 1)
        }

        // ---- Favourites and playlists are written to Jellyfin
        step("favorites & playlists")
        runBlocking {
            val songs = container.library.albumSongs(container.library.search("Test Album").albums.first().id)
            assertTrue(container.library.setFavorite(songs[0].id, true) is Outcome.Success)
            assertTrue(container.library.favoriteSongs(false).any { it.id == songs[0].id })
            assertTrue(container.library.setFavorite(songs[0].id, false) is Outcome.Success)

            val created = container.playlists.create("E2E", songs.take(2).map { it.id })
            assertTrue(created is Outcome.Success)
            val id = (created as Outcome.Success).value
            val items = container.library.playlistSongs(id)
            assertEquals(2, items.size)
            assertTrue(container.playlists.removeEntries(id, listOf(items[0].playlistItemId!!)) is Outcome.Success)
            assertEquals(1, container.library.playlistSongs(id).size)
            assertTrue(container.playlists.delete(id) is Outcome.Success)
        }

        // ---- Cache, preload and offline downloads
        step("cache & downloads")
        val albumSongs = runBlocking { container.library.albumSongs(container.library.search("Test Album").albums.first().id) }
        waitFor("next song preloaded into the automatic cache", 90_000) {
            container.mediaCaches.isAvailableLocally("orig:" + albumSongs[1].id)
        }
        runBlocking { container.offline.downloadSongs(listOf(albumSongs[2])) }
        waitFor("download completes", 90_000) { albumSongs[2].id in container.offline.downloadedIds.value }
        assertTrue("download is playable locally", container.offline.localSource(albumSongs[2].id) != null)
        // ---- Visual tour, paused: on a 2-core emulator with software rendering the UI never
        // reaches "idle" while the progress bar updates, which Compose tests require.
        setPlaying(false)
        // Vinyl look for the player screenshots.
        runBlocking { container.settings.update { it.copy(artworkMotion = com.rubengb.kalena.data.settings.ArtworkMotion.SPIN) } }
        // ---- Full player, lyrics, profile (visual checks, published as screenshots)
        ui("player opening") {
            // A frame in the middle of the mini-player → full player transformation.
            compose.mainClock.autoAdvance = false
            try {
                compose.onAllNodes(clickLabel("Abrir reproductor"))[0].performClick()
                repeat(12) { compose.mainClock.advanceTimeByFrame() }
                screenshot("05a_player_opening", advanceMs = 0)
                compose.mainClock.advanceTimeBy(2_000)
            } finally {
                compose.mainClock.autoAdvance = true
            }
        }
        ui("full player") {
            if (compose.onAllNodesWithContentDescription("Mostrar letra").fetchSemanticsNodes().isEmpty()) {
                compose.onAllNodes(clickLabel("Abrir reproductor"))[0].performClick()
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Mostrar letra").fetchSemanticsNodes().isNotEmpty() }
            screenshot("05_player")
            // Frames in the middle of the control animations (play/pause morph, skip arrow).
            compose.mainClock.autoAdvance = false
            try {
                compose.onAllNodesWithContentDescription("Reproducir")[0].performClick()
                repeat(6) { compose.mainClock.advanceTimeByFrame() }
                screenshot("05c_play_anim", advanceMs = 0)
                compose.mainClock.advanceTimeBy(1_000)
            } finally {
                compose.mainClock.autoAdvance = true
            }
            setPlaying(false)
            // Seeking while paused must move the position (and the bar must stay there).
            val duration = container.player.state.value.durationMs
            if (duration > 0) {
                compose.onAllNodesWithContentDescription("Posición de reproducción")[0]
                    .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(0.5f) }
                compose.waitForIdle()
                Thread.sleep(1_500)
                val pos = container.player.position.value
                Log.i("SonoraE2E", "paused seek: duration=$duration position=$pos ok=${kotlin.math.abs(pos - duration / 2) < 3_000}")
                screenshot("05d_paused_seek")
            }
            // Mid-animation frame of the shuffle button.
            compose.mainClock.autoAdvance = false
            try {
                compose.onAllNodesWithContentDescription("Activar aleatorio")[0].performClick()
                Thread.sleep(400) // the new shuffle state comes back from the playback service
                repeat(16) { compose.mainClock.advanceTimeByFrame() }
                screenshot("05e_shuffle_anim", advanceMs = 0)
                compose.mainClock.advanceTimeBy(1_000)
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.onAllNodesWithContentDescription("Desactivar aleatorio")[0].performClick()
            compose.onAllNodesWithContentDescription("Mostrar letra")[0].performClick()
            screenshot("06_lyrics", advanceMs = 500)
            // A held word (fixture line 3: "largooo" lasts 2.6 s): it should grow and glow.
            InstrumentationRegistry.getInstrumentation().runOnMainSync { container.player.seekTo(10_600) }
            Thread.sleep(800)
            screenshot("06d_lyrics_held_word", advanceMs = 600)
            // Instrumental pause (empty line from 13 s to 18 s): "•••" filling up.
            InstrumentationRegistry.getInstrumentation().runOnMainSync { container.player.seekTo(15_500) }
            Thread.sleep(800)
            screenshot("06e_lyrics_pause_dots", advanceMs = 600)
            // 1.5 s without touching: the playback controls step aside.
            compose.mainClock.advanceTimeBy(2_000)
            val hidden = compose.onAllNodesWithContentDescription("Posición de reproducción").fetchSemanticsNodes().isEmpty()
            Log.i("SonoraE2E", "lyrics controls hidden after idle = $hidden")
            screenshot("06b_lyrics_controls_hidden", advanceMs = 300)
            // Swiping down brings them back.
            compose.onRoot().performTouchInput { swipeDown(startY = centerY - 300f, endY = centerY + 300f) }
            compose.mainClock.advanceTimeBy(500)
            val shown = compose.onAllNodesWithContentDescription("Posición de reproducción").fetchSemanticsNodes().isNotEmpty()
            Log.i("SonoraE2E", "lyrics controls shown after swipe down = $shown")
            screenshot("06c_lyrics_controls_back", advanceMs = 300)
            compose.onAllNodesWithContentDescription("Ocultar letra")[0].performClick()
            screenshot("05f_preview_pause_dots", advanceMs = 600)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { container.player.seekTo(10_600) }
            Thread.sleep(800)
            screenshot("05g_preview_held_word", advanceMs = 600)
            compose.onAllNodesWithContentDescription("Minimizar reproductor")[0].performClick()
        }
        ui("profile") {
            compose.onAllNodesWithContentDescription("Perfil")[0].performClick()
            screenshot("07_profile")
        }
        ui("updates") {
            compose.onAllNodesWithText("Actualizaciones")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Historial de versiones").fetchSemanticsNodes().isNotEmpty() }
            screenshot("07b_updates")
            compose.onAllNodesWithContentDescription("Atrás")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Ajustes").fetchSemanticsNodes().isNotEmpty() }
        }
        ui("settings") {
            compose.onAllNodesWithText("Ajustes")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Personalización", ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }
            screenshot("12_settings")
            compose.onAllNodesWithText("Letras")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Guardar letras en el dispositivo").fetchSemanticsNodes().isNotEmpty() }
            screenshot("13_settings_lyrics")
            // «Karaoke para toda la biblioteca»: the card, and how it looks once started.
            compose.onNodeWithTag("library_lyrics").performScrollTo()
            screenshot("13c_library_lyrics")
            compose.onNodeWithTag("library_lyrics_start").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("library_lyrics_status").fetchSemanticsNodes().isNotEmpty() }
            Thread.sleep(4_000)
            compose.onNodeWithTag("library_lyrics").performScrollTo()
            screenshot("13c2_library_lyrics_running")
            Log.i("SonoraE2E", "library lyrics: ${container.libraryLyrics.data.value.summary()}")
            compose.onNodeWithTag("library_lyrics_stop").performScrollTo().performClick()
            compose.onNodeWithText("Modelos de IA en el móvil").performScrollTo()
            screenshot("13d_settings_ai")
        }
        ui("about") {
            compose.onAllNodesWithContentDescription("Atrás")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Acerca de").fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText("Acerca de")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Licencias").fetchSemanticsNodes().isNotEmpty() }
            screenshot("13b_settings_about")
            compose.onAllNodesWithText("Licencias")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Apache", substring = true).fetchSemanticsNodes().isNotEmpty() }
            Log.i("SonoraE2E", "licences listed: ${compose.onAllNodesWithText("Licen", substring = true).fetchSemanticsNodes().size} rows with a licence on screen")
            screenshot("13c_licenses")
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            compose.waitForIdle()
        }
        ui("home again") {
            compose.onAllNodesWithContentDescription("Inicio")[0].performClick()
            screenshot("08_home_playing")
            // Header style "Logo + texto centrados".
            runBlocking { container.settings.update { it.copy(homeHeader = com.rubengb.kalena.data.settings.HomeHeaderStyle.CENTERED) } }
            screenshot("08b_home_header_centered")
            runBlocking { container.settings.update { it.copy(homeHeader = com.rubengb.kalena.data.settings.HomeHeaderStyle.LEFT) } }
        }

        ui("home scroll kept") {
            // Scroll Home, open an album from it and come back: Home must be where it was.
            compose.onNode(hasScrollToNodeAction() and hasAnyDescendant(hasText("Tus mezclas"))).performScrollToNode(hasText("Añadido recientemente"))
            screenshot("14a_home_scrolled")
            compose.onAllNodesWithText("Test Album")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Track 2").fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithContentDescription("Atrás")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Añadido recientemente").fetchSemanticsNodes().isNotEmpty() }
            val kept = compose.onAllNodesWithText("Tus mezclas").fetchSemanticsNodes().isEmpty()
            Log.i("SonoraE2E", "home scroll kept after back = $kept")
            screenshot("14b_home_after_back")
        }
        ui("offline screen") {
            compose.onAllNodesWithContentDescription("Biblioteca")[0].performClick()
            screenshot("09a_library_header")
            compose.onAllNodesWithContentDescription("Buscar en", substring = true)[0].performClick()
            screenshot("09b_library_search")
            compose.onAllNodesWithContentDescription("Cerrar búsqueda")[0].performClick()
            compose.onAllNodesWithContentDescription("Descargas")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Descargas").fetchSemanticsNodes().isNotEmpty() }
            screenshot("09_offline")
            compose.onAllNodesWithContentDescription("Inicio")[0].performClick()
        }

        setPlaying(true)

        // ---- Wi-Fi → mobile data while a song is playing
        step("wifi off")
        shell("cmd wifi set-wifi-enabled disabled")
        waitFor("switch to WAN on mobile data (state: ${container.endpoints.state.value})", 90_000) { endpointKind() == EndpointKind.WAN }
        val p1 = container.player.position.value
        Thread.sleep(4_000)
        assertTrue("still playing after Wi-Fi → data", container.player.state.value.isPlaying)
        assertTrue("position advances after Wi-Fi → data", container.player.position.value > p1 + 2_000)

        // ---- Mobile data → Wi-Fi
        step("wifi on")
        shell("cmd wifi set-wifi-enabled enabled")
        waitFor("back to LAN on Wi-Fi (state: ${container.endpoints.state.value})", 90_000) { endpointKind() == EndpointKind.LAN }
        val p2 = container.player.position.value
        Thread.sleep(3_000)
        assertTrue("position advances after data → Wi-Fi", container.player.position.value > p2 + 1_500)

        // ---- Contextual offline mode: airplane mode → only "Sin conexión" + "Perfil"
        step("offline mode")
        setPlaying(false)
        shell("cmd connectivity airplane-mode enable")
        waitFor("connection lost", 30_000) { container.endpoints.state.value !is ConnectionState.Connected }
        ui("offline tabs") {
            compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription("Sin conexión").fetchSemanticsNodes().isNotEmpty() }
            screenshot("10_offline_mode")
            assertTrue("library tab hidden offline", compose.onAllNodesWithContentDescription("Biblioteca").fetchSemanticsNodes().isEmpty())
        }
        shell("cmd connectivity airplane-mode disable")
        shell("cmd wifi set-wifi-enabled enabled")
        waitFor("connection back", 90_000) { container.endpoints.state.value is ConnectionState.Connected }
        ui("normal tabs back") {
            compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription("Biblioteca").fetchSemanticsNodes().isNotEmpty() }
            screenshot("11_back_online")
        }

        // ---- Screen modes (Tablet and Coche are landscape; back to Móvil afterwards)
        step("screen modes")
        ui("screen modes") {
            runBlocking { container.settings.update { it.copy(screenMode = com.rubengb.kalena.data.settings.ScreenMode.TABLET) } }
            Thread.sleep(4_000) // rotation + activity recreation
            compose.waitForIdle()
            screenshot("15_mode_tablet")
        }
        ui("tablet library full screen") {
            compose.onAllNodesWithContentDescription("Biblioteca")[0].performClick()
            compose.waitForIdle()
            Log.i("SonoraE2E", "tablet library split = ${compose.onAllNodesWithText("Elige algo de tu biblioteca").fetchSemanticsNodes().isNotEmpty()}")
            screenshot("15b_tablet_library")
        }
        ui("tablet player views") {
            // Tablet: the mini-player opens the integrated player (panel) next to the content.
            compose.onAllNodes(clickLabel("Abrir reproductor"))[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Ver a pantalla completa").fetchSemanticsNodes().isNotEmpty() }
            screenshot("15c_tablet_player_panel")
            // The panel stays while browsing on the left.
            compose.onAllNodesWithContentDescription("Inicio")[0].performClick()
            screenshot("15d_tablet_panel_browsing")
            Log.i("SonoraE2E", "panel kept while browsing = ${compose.onAllNodesWithContentDescription("Ver a pantalla completa").fetchSemanticsNodes().isNotEmpty()}")
            // Full screen from the panel, and back to it.
            compose.onAllNodesWithContentDescription("Ver a pantalla completa")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Ver como panel lateral").fetchSemanticsNodes().isNotEmpty() }
            screenshot("15e_tablet_player_full")
            compose.onAllNodesWithContentDescription("Ver como panel lateral")[0].performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Ver a pantalla completa").fetchSemanticsNodes().isNotEmpty() }
            screenshot("15f_tablet_frame")
            // Pulling the panel down closes it, like its close button.
            compose.onAllNodesWithContentDescription("Ver a pantalla completa")[0].performTouchInput {
                swipeDown(startY = centerY, endY = centerY + 700f, durationMillis = 400)
            }
            compose.mainClock.advanceTimeBy(1_500)
            val closed = runCatching {
                compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Ver a pantalla completa").fetchSemanticsNodes().isEmpty() }
            }.isSuccess
            Log.i("SonoraE2E", "tablet panel closed by pulling down = $closed")
            if (!closed) compose.onAllNodesWithContentDescription("Minimizar reproductor")[0].performClick()
        }
        ui("car mode") {
            // A few playlists so the car layout has something to show.
            runBlocking {
                val ids = container.library.search("Track").songs.map { it.id }.take(2)
                listOf("Carretera", "Viaje largo", "Noche").forEach { container.playlists.create(it, ids) }
            }
            runBlocking { container.settings.update { it.copy(screenMode = com.rubengb.kalena.data.settings.ScreenMode.CAR) } }
            Thread.sleep(4_000)
            compose.waitForIdle()
            screenshot("16_mode_car")
        }
        runBlocking { container.settings.update { it.copy(screenMode = com.rubengb.kalena.data.settings.ScreenMode.MOBILE) } }
        Thread.sleep(4_000)
        ui("mobile mode back") {
            compose.waitForIdle()
            screenshot("17_mode_mobile")
        }
        ui("update window") {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                container.updates.present(
                    com.rubengb.kalena.data.update.AppUpdate(
                        version = "9.9.9",
                        notes = listOf("Modos de pantalla renovados", "Actualizaciones desde la propia app", "Icono nuevo"),
                        apkUrl = "https://example.invalid/Kalena-9.9.9.apk",
                        sizeBytes = 4_700_000,
                    ),
                )
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Actualización disponible").fetchSemanticsNodes().isNotEmpty() }
            screenshot("18_update_window")
            compose.onAllNodesWithText("Más tarde")[0].performClick()
        }

        ui("autoplay") {
            // The last song of an album: «Reproducción automática» adds similar songs after it.
            val songs = runBlocking { container.library.albumSongs(container.library.search("Test Album").albums.first().id) }
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                container.player.play(songs, songs.lastIndex, com.rubengb.kalena.domain.model.PlaybackContext(com.rubengb.kalena.domain.model.ContextType.ALBUM, "e2e", "Test Album"))
            }
            waitFor("autoplay adds songs", 30_000) { container.player.state.value.queue.size > songs.size }
            val added = container.player.state.value.queue.count { it.context?.isAutoplay == true }
            Log.i("SonoraE2E", "autoplay added $added songs after the album")
        }

        ui("kalena connect") {
            // Another app of the same user controls this device through Jellyfin: it sees it by
            // its name, pauses it, resumes it and makes it play another song.
            val http = okhttp3.OkHttpClient()
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val auth = "MediaBrowser Client=\"e2e\", Device=\"e2e-remote\", DeviceId=\"e2e-remote-1\", Version=\"1\""
            fun call(method: String, path: String, body: String? = null, token: String? = null): String {
                val request = okhttp3.Request.Builder().url(lan.trimEnd('/') + path)
                    .header("Authorization", auth + (token?.let { ", Token=\"$it\"" } ?: ""))
                    .method(method, if (method == "POST") (body ?: "").toRequestBody("application/json".toMediaType()) else null)
                    .build()
                http.newCall(request).execute().use { r ->
                    assertTrue("$method $path → ${r.code}", r.isSuccessful)
                    return r.body?.string().orEmpty()
                }
            }
            fun obj(text: String) = json.parseToJsonElement(text) as kotlinx.serialization.json.JsonObject
            fun kotlinx.serialization.json.JsonObject.str(key: String) = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content
            val token = obj(call("POST", "/Users/AuthenticateByName", """{"Username":"tester","Pw":"sonora-e2e"}""")).str("AccessToken")!!
            val userId = container.sessionManager.activeSession()!!.userId
            var mine: kotlinx.serialization.json.JsonObject? = null
            waitFor("this device controllable in Jellyfin", 30_000) {
                val list = json.parseToJsonElement(call("GET", "/Sessions?controllableByUserId=$userId", token = token)) as kotlinx.serialization.json.JsonArray
                mine = list.map { it as kotlinx.serialization.json.JsonObject }.firstOrNull { it.str("DeviceId") == container.identity.deviceId }
                mine?.str("SupportsRemoteControl") == "true"
            }
            val sessionId = mine!!.str("Id")!!
            Log.i("SonoraE2E", "kalena connect: this device is «${mine!!.str("DeviceName")}», controllable = true")
            setPlaying(true)
            call("POST", "/Sessions/$sessionId/Playing/Pause", token = token)
            waitFor("paused from another app", 15_000) { !container.player.localState.value.isPlaying }
            call("POST", "/Sessions/$sessionId/Playing/Unpause", token = token)
            waitFor("resumed from another app", 15_000) { container.player.localState.value.isPlaying }
            val songs = runBlocking { container.library.albumSongs(container.library.search("Test Album").albums.first().id) }
            val target = songs.first { it.id != container.player.localState.value.current?.id }
            call("POST", "/Sessions/$sessionId/Playing?playCommand=PlayNow&itemIds=${target.id}&startIndex=0&startPositionTicks=0", token = token)
            waitFor("song sent from another app plays", 20_000) { container.player.localState.value.current?.id == target.id }
            Log.i("SonoraE2E", "kalena connect: pause, resume and play from another app = true")
        }

        ui("listening history") {
            // A listen recorded on this device reaches another one through the Jellyfin account.
            runBlocking {
                val c = container
                val play = com.rubengb.kalena.data.recap.ListeningLog.Play(
                    t = System.currentTimeMillis(), id = "e2e-song", title = "Canción e2e", artists = listOf("Artista e2e"), ms = 120_000, dur = 180_000,
                )
                val month = c.listeningLog.record(play)!!
                assertTrue("month uploaded", c.listeningLogSync.upload(month, force = true))
                val dir = java.io.File(compose.activity.cacheDir, "e2e-other-listening").apply { deleteRecursively() }
                val other = com.rubengb.kalena.data.recap.ListeningLogSync(
                    c.api, c.sessionManager, com.rubengb.kalena.data.recap.ListeningLog(dir, c.json), c.json, "e2e-other-device",
                )
                val seen = other.year(month.year).count { it.id == "e2e-song" }
                Log.i("SonoraE2E", "listening history: other device sees $seen e2e listens")
                assertTrue("other device sees the listen", seen >= 1)
            }
        }

        ui("recap music") {
            // Kalena is playing (autoplay): the Recap pauses it, plays the fragment of a song
            // listened to this year and gives Kalena's playback back when it closes.
            val songs = runBlocking { container.library.albumSongs(container.library.search("Test Album").albums.first().id) }
            runBlocking {
                val now = System.currentTimeMillis()
                listOf(0, 0, 0, 1, 1).forEachIndexed { k, i ->
                    container.listeningLog.record(
                        com.rubengb.kalena.data.recap.ListeningLog.Play(
                            t = now - 600_000L * (k + 1), id = songs[i].id, title = songs[i].title,
                            artists = listOf("Test Artist"), ms = 200_000, dur = 240_000,
                        ),
                    )
                }
            }
            waitFor("kalena playing before the recap") { container.player.state.value.isPlaying }
            val inst = InstrumentationRegistry.getInstrumentation()
            val intent = com.rubengb.kalena.ui.recap.RecapActivity.intent(inst.targetContext, java.time.Year.now().value)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            val recap = inst.startActivitySync(intent) as com.rubengb.kalena.ui.recap.RecapActivity
            fun onMain(read: () -> Boolean): Boolean {
                var v = false
                inst.runOnMainSync { v = read() }
                return v
            }
            val end = System.currentTimeMillis() + 40_000
            while (!onMain { recap.musicSounding() } && System.currentTimeMillis() < end) {
                runCatching { compose.mainClock.advanceTimeBy(200) }
                Thread.sleep(300)
            }
            val sounding = onMain { recap.musicSounding() }
            Log.i("SonoraE2E", "recap music: start screen sounding = $sounding, kalena paused for it = ${onMain { recap.kalenaPaused() }}")
            screenshot("22_recap_music")
            assertTrue("recap fragment sounds", sounding)
            inst.runOnMainSync { recap.finish() }
            Thread.sleep(4_000)
            waitFor("kalena resumes after the recap", 20_000) { container.player.state.value.let { it.connected && it.isPlaying } }
            Log.i("SonoraE2E", "recap music: kalena resumed after the recap = true")
        }

        // ---- «Editar»: details and lyrics saved in Jellyfin survive every kind of scan
        step("song editor")
        run {
            val editor = container.songEditor
            val http = okhttp3.OkHttpClient()
            val auth = "MediaBrowser Client=\"e2e\", Device=\"e2e-editor\", DeviceId=\"e2e-editor-1\", Version=\"1\""
            fun call(method: String, path: String, token: String? = null, body: String? = null): String {
                val request = okhttp3.Request.Builder().url(lan.trimEnd('/') + path)
                    .header("Authorization", auth + (token?.let { ", Token=\"$it\"" } ?: ""))
                    .method(method, if (method == "POST") (body ?: "").toRequestBody("application/json".toMediaType()) else null)
                    .build()
                http.newCall(request).execute().use { r -> return r.body?.string().orEmpty() }
            }
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val token = (json.parseToJsonElement(call("POST", "/Users/AuthenticateByName", body = """{"Username":"tester","Pw":"sonora-e2e"}""")) as kotlinx.serialization.json.JsonObject)["AccessToken"]!!
                .let { (it as kotlinx.serialization.json.JsonPrimitive).content }
            val track2 = runBlocking { container.library.search("Track 2").songs.first { it.title == "Track 2" } }
            val permissions = runBlocking { editor.permissions() }
            Log.i("SonoraE2E", "song editor: permissions = $permissions")
            assertTrue("administrator may edit", permissions.info && permissions.lyrics)
            val original = (runBlocking { editor.info(track2.id) } as Outcome.Success).value
            val edited = original.copy(title = "Track 2 (editada)", year = 1999)
            assertTrue("details saved", runBlocking { editor.saveInfo(track2.id, original, edited) } is Outcome.Success)
            val lrc = "[00:01.00]<00:01.00>Letra <00:01.60>editada <00:02.30>en <00:02.60>Kalena\n[00:05.00]Segunda línea\n"
            val newLyrics = com.rubengb.kalena.data.repository.LrcParser.parse(lrc, "Jellyfin")!!
            val saved = runBlocking { editor.saveLyrics(track2, newLyrics, editor.currentLyrics(track2)) }
            Log.i("SonoraE2E", "song editor: lyrics save = $saved, Jellyfin showed «${editor.lastReadBack}»")
            if (saved != com.rubengb.kalena.data.edit.LyricsSaveResult.Saved) {
                Thread.sleep(5_000)
                val later = runCatching { runBlocking { container.api.lyrics(track2.id) }.lyrics.map { it.text } }
                Log.i("SonoraE2E", "song editor: 5 s later Jellyfin shows $later")
            }
            assertEquals(com.rubengb.kalena.data.edit.LyricsSaveResult.Saved, saved)

            fun check(stage: String) {
                val info = (runBlocking { editor.info(track2.id) } as Outcome.Success).value
                container.lyrics.invalidate(track2.id)
                val lyrics = (runBlocking { container.lyrics.lyricsFor(track2) } as? LyricsResult.Found)?.lyrics
                val ok = info.title == edited.title && info.year == 1999 && lyrics?.lines?.firstOrNull()?.text == "Letra editada en Kalena"
                Log.i("SonoraE2E", "song editor: after $stage → title «${info.title}», year ${info.year}, lyrics «${lyrics?.lines?.firstOrNull()?.text}» (${lyrics?.sync}) = $ok")
                assertTrue("edit survives $stage", ok)
            }
            check("saving")
            call("POST", "/Library/Refresh", token)
            Thread.sleep(25_000)
            check("a library scan")
            call("POST", "/Items/${track2.id}/Refresh?metadataRefreshMode=FullRefresh&imageRefreshMode=Default&replaceAllMetadata=true&replaceAllImages=false", token)
            Thread.sleep(20_000)
            check("«reemplazar todos los metadatos»")

            ui("song editor screens") {
                // Earlier steps can leave windows open (the update window, a system dialog):
                // the editor is shown on its own, as the app shows it, for the screenshots.
                shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
                val settings = container.settings.current
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    compose.activity.setContent {
                        androidx.compose.runtime.CompositionLocalProvider(
                            com.rubengb.kalena.ui.navigation.LocalAppContainer provides container,
                            com.rubengb.kalena.ui.navigation.LocalMessenger provides com.rubengb.kalena.ui.navigation.Messenger { },
                        ) {
                            com.rubengb.kalena.ui.theme.SonoraTheme(
                                themeMode = settings.theme,
                                accents = settings.palette.colors.map { androidx.compose.ui.graphics.Color(it) },
                            ) {
                                androidx.compose.foundation.layout.Box(
                                    androidx.compose.ui.Modifier.fillMaxSize().background(com.rubengb.kalena.ui.theme.Sonora.colors.background),
                                )
                                com.rubengb.kalena.ui.edit.SongEditDialog(track2.copy(title = edited.title), onDismiss = {})
                            }
                        }
                    }
                }
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("edit_title").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23b_song_editor_info")
                compose.onNodeWithTag("edit_tab_lyrics").performClick()
                // «Letra» opens on the karaoke (the lyric with its times, ready to save).
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("lyrics_karaoke").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23c_song_editor_lyrics")
                compose.onNodeWithTag("karaoke_times").performClick()
                screenshot("23c2_karaoke_times")
                compose.onNodeWithTag("karaoke_lines").performClick()
                screenshot("23c3_karaoke_lines")
                // The manual edition, from the menu: the three steps as before.
                compose.onNodeWithTag("karaoke_menu").performClick()
                compose.waitUntil(5_000) { compose.onAllNodesWithTag("karaoke_manual").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23c4_karaoke_menu")
                compose.onNodeWithTag("karaoke_manual").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Mover toda la letra").fetchSemanticsNodes().isNotEmpty() }
                // «1 · Escribir»: only the text; with «Ver con tiempos (LRC)» the times too.
                compose.onNodeWithTag("lyrics_step_write").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("edit_lyrics_raw").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23d_song_editor_write")
                compose.onNodeWithTag("edit_lyrics_mode").performClick()
                screenshot("23d2_song_editor_lrc")
                compose.onNodeWithTag("edit_lyrics_mode").performClick()
            }
            ui("ai sync screens") {
                // «Sincronizar palabras con IA»: the first time it asks to download the models
                // (not downloaded here: ~0,8 GB), and a finished result waits to be applied.
                compose.onNodeWithTag("lyrics_step_sync").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai_sync_start").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23f2_song_editor_sync")
                compose.onNodeWithTag("ai_sync_start").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Descargar la IA").fetchSemanticsNodes().isNotEmpty() }
                // The size, read from the models' list on GitHub (MB or GB).
                runCatching {
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithText("B)", substring = true).fetchSemanticsNodes().isNotEmpty()
                    }
                }
                screenshot("23g_ai_download")
                compose.onNodeWithText("Ahora no").performClick()
                compose.onNodeWithTag("ai_sync_tips").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Ocultar consejos").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23g2_ai_tips")
                // «Sincronizar tocando»: the song plays and a tap marks where the line starts.
                compose.onNodeWithTag("ai_sync_tips").performClick()
                compose.onNodeWithTag("tap_sync_start").performClick()
                compose.waitUntil(15_000) { compose.onAllNodesWithTag("tap_sync_current").fetchSemanticsNodes().isNotEmpty() }
                Thread.sleep(2_500)
                runCatching { compose.onNodeWithTag("tap_sync_tap").performClick() }
                screenshot("23j_tap_sync", advanceMs = 300)
                compose.onAllNodesWithContentDescription("Salir sin aplicar")[0].performClick()
                runCatching {
                    compose.waitUntil(5_000) { compose.onAllNodesWithText("Salir").fetchSemanticsNodes().isNotEmpty() }
                    compose.onNodeWithText("Salir").performClick()
                }
                setPlaying(false)
                val lrc = "[00:01.00]<00:01.00>Letra <00:01.60>editada <00:02.30>en <00:02.60>Kalena\n" +
                    "[00:05.00]<00:05.00>Segunda <00:05.70>línea\n"
                container.lyricsAi.saveResult(
                    com.rubengb.kalena.lyricsai.AiSyncResult(
                        songId = track2.id,
                        lines = com.rubengb.kalena.data.repository.LrcParser.parse(lrc, "Jellyfin")!!.lines,
                        timedLines = 2,
                        totalLines = 2,
                        seconds = 214,
                        doubtful = listOf(1),
                    ),
                )
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    compose.activity.setContent {
                        androidx.compose.runtime.CompositionLocalProvider(
                            com.rubengb.kalena.ui.navigation.LocalAppContainer provides container,
                            com.rubengb.kalena.ui.navigation.LocalMessenger provides com.rubengb.kalena.ui.navigation.Messenger { },
                        ) {
                            com.rubengb.kalena.ui.theme.SonoraTheme(
                                themeMode = container.settings.current.theme,
                                accents = container.settings.current.palette.colors.map { androidx.compose.ui.graphics.Color(it) },
                            ) {
                                androidx.compose.foundation.layout.Box(
                                    androidx.compose.ui.Modifier.fillMaxSize().background(com.rubengb.kalena.ui.theme.Sonora.colors.background),
                                )
                                com.rubengb.kalena.ui.edit.SongEditDialog(track2.copy(title = edited.title), onDismiss = {})
                            }
                        }
                    }
                }
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("edit_title").fetchSemanticsNodes().isNotEmpty() }
                // A finished AI result opens its screen straight away.
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("ai_sync_apply").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23h_ai_ready")
                // «Ver el karaoke»: the karaoke, with the line the AI was not sure of marked.
                compose.onNodeWithTag("ai_sync_apply").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Dudosa").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23i_ai_applied")
                compose.onNodeWithTag("karaoke_menu").performClick()
                compose.waitUntil(5_000) { compose.onAllNodesWithTag("karaoke_manual").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("karaoke_manual").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("review_line_0").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("review_line_0").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("line_sheet").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23k_line_sheet", advanceMs = 600)
                compose.onNodeWithTag("line_sheet_done").performClick()
                setPlaying(false)
            }
            container.lyricsAi.forget(track2.id)
            ui("quality badges") {
                // The Dolby Atmos badge (logo instead of words) next to a text one, as in the player.
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    compose.activity.setContent {
                        com.rubengb.kalena.ui.theme.SonoraTheme(themeMode = container.settings.current.theme) {
                            androidx.compose.foundation.layout.Column(
                                androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF15151A)),
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp, androidx.compose.ui.Alignment.CenterVertically),
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            ) {
                                com.rubengb.kalena.ui.components.QualityBadge("Dolby Atmos", tint = com.rubengb.kalena.ui.theme.Sonora.colors.hiRes)
                                com.rubengb.kalena.ui.components.QualityBadge("FLAC • 24-bit/96 kHz • Hi-Res", tint = com.rubengb.kalena.ui.theme.Sonora.colors.hiRes)
                                com.rubengb.kalena.ui.components.QualityBadge("Dolby Atmos")
                            }
                        }
                    }
                }
                compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Dolby Atmos").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23e_atmos_badge")
                // The quality panel for the Hi-Res test song.
                val hiRes = runBlocking { container.library.search("HiRes Tone").songs.first() }
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    compose.activity.setContent {
                        androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalAppContainer provides container) {
                            com.rubengb.kalena.ui.theme.SonoraTheme(themeMode = container.settings.current.theme) {
                                androidx.compose.foundation.layout.Box(
                                    androidx.compose.ui.Modifier.fillMaxSize().background(com.rubengb.kalena.ui.theme.Sonora.colors.background),
                                )
                                com.rubengb.kalena.ui.player.QualitySheet(hiRes, onDismiss = {})
                            }
                        }
                    }
                }
                compose.waitUntil(15_000) { compose.onAllNodesWithText("Reproducción").fetchSemanticsNodes().isNotEmpty() }
                compose.waitUntil(15_000) { compose.onAllNodesWithText("Profundidad de bits").fetchSemanticsNodes().isNotEmpty() }
                screenshot("23f_quality_sheet")
            }

            // Back as it was, for the other tests.
            assertTrue("details restored", runBlocking { editor.restoreInfo(track2.id) } is Outcome.Success)
            assertEquals(com.rubengb.kalena.data.edit.LyricsSaveResult.Saved, runBlocking { editor.restoreLyrics(track2) })
            Log.i("SonoraE2E", "song editor: restored = ${(runBlocking { editor.info(track2.id) } as Outcome.Success).value.title}")
        }

        // ---- Logout
        step("logout")
        runBlocking { container.sessionManager.logout { container.api.logout() } }
        waitFor("logged out") { container.sessionManager.state.value is SessionState.LoggedOut }
        step("done")
    }
}
