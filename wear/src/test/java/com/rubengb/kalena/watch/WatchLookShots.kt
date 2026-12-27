package com.rubengb.kalena.watch

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.rubengb.kalena.wearlink.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Every screen of the watch, in Material and in Galaxy, on a 226 dp round face at twice its density (WATCH_COVERS: a folder of covers, never in the repository). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w226dp-h226dp-round-watch-640dpi")
open class WatchLookShots {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val out = File("build/watch-screens").apply { mkdirs() }
    protected open val tag = ""

    private fun art(n: String) = BitmapFactory.decodeFile("${System.getenv("WATCH_COVERS")}/$n.png").asImageBitmap()
    private fun look(galaxy: Boolean, a: Int?, b: Int?) = runCatching {
        // By name: the same file runs on the version before, to compare Galaxy's pictures.
        val c = Class.forName("com.rubengb.kalena.watch.WatchLook")
        c.getMethod("set", Boolean::class.javaPrimitiveType, Integer::class.java, Integer::class.java).invoke(c.getField("INSTANCE").get(null), galaxy, a, b)
    }

    private fun run(galaxy: Boolean) {
        assumeTrue(System.getenv("WATCH_COVERS") != null)
        val now = System.currentTimeMillis()
        val names = listOf("futurenostalgia" to WearItem(WearKind.MIX, "m", "Tu mezcla diaria", "Tate McRae, Dua Lipa y más"), "Showgirl" to WearItem(WearKind.ALBUM, "s", "The Life of a Showgirl", "Taylor Swift"),
            "soclosedeluxe" to WearItem(WearKind.ALBUM, "c", "So Close To What", "Tate McRae"), "Mercury" to WearItem(WearKind.ALBUM, "y", "Mercury", "Imagine Dragons"), "reputation" to WearItem(WearKind.ALBUM, "r", "reputation", "Taylor Swift"))
        val items = names.map { it.second }
        val songs = listOf("Wake Up", "Nice to Meet You", "Eyes Closed", "Take Me to the Beach", "In Your Corner", "Gods Don’t Pray", "Don’t Forget Me", "Kid", "Fire in These Hills").mapIndexed { i, t -> WearItem(WearKind.SONG, "${i + 1}", t, null, track = i + 1, queueIndex = i) }
        val state = WearState(songId = "3", title = "Eyes Closed", artist = "Imagine Dragons", isPlaying = true, artKey = "k", positionMs = 85_000, positionAt = now, durationMs = 203_000, artColor = 0xFFE0603A.toInt(), accentColor = 0xFFFFB59C.toInt(),
            contextKind = WearKind.ALBUM, contextId = "a", contextTitle = "LOOM", shuffle = true, sleepMinutesLeft = 25, volume = 0.6f, volumeStep = 9, volumeMax = 15, output = "Galaxy Buds4")
        val ui = WatchUi(state = state, stateAt = now, art = art("LOOM"), artKey = "k", galaxy = galaxy, home = listOf(WearSection("Hecho para ti", items)),
            playlists = listOf(WearPlaylist("p1", "GalaxyFest", 142), WearPlaylist("p2", "Para el coche", 86)),
            playlist = PlaylistPage("a", "LOOM", songs, 9, 0, false, WearKind.ALBUM, "Imagine Dragons"),
            queue = QueueList(songs.drop(2).map { it.copy(subtitle = "Imagine Dragons") }, 7, false),
            libraryList = null, recentSearches = listOf("Tate McRae", "Dua Lipa"),
            results = WearSearchResults("tate", artists = listOf(WearItem(WearKind.ARTIST, "t", "Tate McRae")), albums = listOf(items[2])),
            saving = SaveSheet("3", "Eyes Closed", WearSaved("3", true, listOf(WearSavedIn("p1", "GalaxyFest", true), WearSavedIn("p2", "Para el coche"))), true, setOf("p1")),
            devices = listOf(WearDevice(WearDevice.PHONE, "Este móvil", "phone", true), WearDevice("x", "Tablet de Rubén", "tablet", false)))
        val oasis = ui.copy(state = state.copy(title = "Una canción con un título muy largo que no cabe", artist = "Bad Bunny, J Balvin", artKey = "o", artColor = 0xFF2E9BD0.toInt(), accentColor = 0xFF7FD0F5.toInt(), isPlaying = false), art = art("OASIS"), artKey = "o")
        val grey = ui.copy(state = state.copy(title = "Delicate", artist = "Taylor Swift", artKey = "g", artColor = 0xFF8A8A8A.toInt(), accentColor = null), art = art("reputation"), artKey = "g")
        val map = names.associate { (n, i) -> "${i.kind}:${i.id}" to art(n) } + ("${WearKind.ALBUM}:a" to art("LOOM")) + ("${WearKind.ARTIST}:t" to art("thinklater")) + ("${WearKind.PLAYLIST}:p1" to art("OASIS")) + ("${WearKind.PLAYLIST}:p2" to art("lafalda")) + songs.associate { "${WearKind.SONG}:${it.id}" to art("LOOM") }
        val covers = CoverSource(map) { _, _ -> }
        val which = mutableStateOf("")
        val none: (Any?) -> Unit = {}
        look(galaxy, state.artColor, state.accentColor)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalCovers provides covers) { WatchTheme { Box(Modifier.fillMaxSize().background(Color.Black)) {
                androidx.compose.runtime.key(which.value) {
                    @androidx.compose.runtime.Composable fun main(u: WatchUi, p: ImmersivePage) = MainScreen(u, rememberLazyListState(), {}, {}, {}, {}, {}, {}, {}, {}, {}, page = remember { mutableStateOf(p) })
                    when (which.value.substringBefore('@')) {
                        "01rep" -> main(ui, ImmersivePage.CONTROLS); "02pausa" -> main(oasis, ImmersivePage.CONTROLS); "03gris" -> main(grey, ImmersivePage.CONTROLS)
                        "04portada" -> main(ui, ImmersivePage.COVER); "04pausada" -> main(oasis, ImmersivePage.COVER); "05inicio" -> main(ui, ImmersivePage.START); "06nada" -> main(WatchUi(state = WearState(), home = ui.home, galaxy = galaxy), ImmersivePage.START)
                        "10album" -> PlaylistScreen(ui, { _, _, _ -> }, {}, { DownloadButton(ui, WearKind.ALBUM, "a", {}, {}, if (galaxy) galaxyPageButton() else androidx.compose.ui.unit.Dp(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.21f)) })
                        "12cola" -> QueueScreen(ui, {}, {}, {}, {}, {})
                        "13timer" -> TimerScreen(ui) { _, _ -> }
                        "14suena" -> OutputScreen(ui, {}, {}, {})
                        "15guardar" -> SaveScreen(ui, {}, {})
                        "16biblio" -> LibraryScreen(ui, {}, {}, {}, {})
                        "17listas" -> PlaylistsScreen(ui, {}, {})
                        "18buscar" -> SearchScreen(ui.recentSearches, {}, {})
                        "19resultados" -> ResultsScreen("tate", ui, {}, {}, {})
                        "20ajustes" -> WatchSettingsScreen(ui, {}, {}, {}, { _, _ -> }, {})
                        "21reposo" -> AmbientScreen(state, 1_798_000_000_000)
                        "22mover" -> { main(ui, ImmersivePage.CONTROLS); BigSeekRing(ui, 95_000, 203_000, ringTone(state)) }
                        "23volumen" -> VolumeScreen(ui, {}, {})
                    }
                }
            } } }
        }
        val all = (if (galaxy) emptyList() else listOf("01rep", "02pausa", "03gris", "04portada", "04pausada", "05inicio", "05inicio@1", "05inicio@2", "06nada", "16biblio", "17listas")) +
            listOf("10album", "10album@1", "10album@2", "12cola", "12cola@1", "13timer", "14suena", "15guardar", "18buscar", "19resultados", "20ajustes", "21reposo", "22mover", "23volumen")
        for (k in all) {
            compose.runOnUiThread { which.value = k }
            settle(40)
            repeat(k.substringAfter('@', "0").toInt()) {
                compose.onRoot().performTouchInput { val c = Offset(centerX, centerY + 140f); down(c); repeat(8) { moveBy(Offset(0f, -44f)); advanceEventTime(30) }; advanceEventTime(200); up() }
                settle(30)
            }
            val v = compose.activity.window.decorView
            val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { v.draw(android.graphics.Canvas(b)) }
            File(out, "${if (galaxy) "g" else "m"}$tag-$k.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    /** The movements: another song, up to Inicio, down it, an album and its songs. */
    @Test fun film() {
        assumeTrue(System.getenv("WATCH_COVERS") != null && tag == "")
        File(out, "film").apply { deleteRecursively(); mkdirs() }
        val now = System.currentTimeMillis()
        val items = listOf("futurenostalgia" to WearItem(WearKind.MIX, "m", "Tu mezcla diaria", "Dua Lipa, Tate McRae y más"), "Showgirl" to WearItem(WearKind.ALBUM, "s", "The Life of a Showgirl", "Taylor Swift"), "soclosedeluxe" to WearItem(WearKind.ALBUM, "c", "So Close To What", "Tate McRae"), "Mercury" to WearItem(WearKind.ALBUM, "y", "Mercury", "Imagine Dragons"), "reputation" to WearItem(WearKind.ALBUM, "r", "reputation", "Taylor Swift"))
        fun state(id: String, t: String, by: String, c: Long, acc: Long, at: Long) = WearState(songId = id, title = t, artist = by, isPlaying = false, artKey = id, positionMs = at, durationMs = 203_000, artColor = c.toInt(), accentColor = acc.toInt(), contextKind = WearKind.ALBUM, contextId = "s")
        val songs = listOf("The Fate of Ophelia", "Elizabeth Taylor", "Opalite", "Father Figure", "Eldest Daughter", "Ruin the Friendship", "Actually Romantic").mapIndexed { i, t -> WearItem(WearKind.SONG, "w$i", t, null, track = i + 1) }
        val one = WatchUi(state = state("k", "Eyes Closed", "Imagine Dragons", 0xFFE0603A, 0xFFFFB59C, 85_000).copy(isPlaying = true, positionAt = now), stateAt = now, art = art("LOOM"), artKey = "k", home = listOf(WearSection("Hecho para ti", items.map { it.second })), playlist = PlaylistPage("s", "The Life of a Showgirl", songs, 12, 0, false, WearKind.ALBUM, "Taylor Swift"))
        val two = one.copy(state = state("w2", "Opalite", "Taylor Swift", 0xFF3E8F6B, 0xFF8FDDB8, 2_000).copy(isPlaying = true, positionAt = now), art = art("Showgirl"), artKey = "w2")
        val ui = mutableStateOf(one); val album = mutableStateOf(false)
        val covers = CoverSource(items.associate { (n, i) -> "${i.kind}:${i.id}" to art(n) }) { _, _ -> }
        look(false, one.state!!.artColor, one.state!!.accentColor)
        compose.mainClock.autoAdvance = false
        compose.setContent { CompositionLocalProvider(LocalCovers provides covers) { WatchTheme { Box(Modifier.fillMaxSize().background(Color.Black)) {
            val page = remember { mutableStateOf(ImmersivePage.CONTROLS) }
            if (album.value) PlaylistScreen(ui.value, { _, _, _ -> }, {}, { DownloadButton(ui.value, WearKind.ALBUM, "s", {}, {}, pageButton()) })
            else MainScreen(ui.value, rememberLazyListState(), {}, {}, {}, {}, {}, {}, {}, {}, {}, page = page)
        } } } }
        settle(20)
        var n = 0; val finger = StringBuilder()
        fun frames(k: Int, at: Offset? = null) = repeat(k) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32)
            val v = compose.activity.window.decorView; val b = android.graphics.Bitmap.createBitmap(480, 480, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { v.draw(android.graphics.Canvas(b).apply { scale(480f / v.width, 480f / v.height) }) }
            File(out, "film/%04d.jpg".format(n++)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }; b.recycle()
            finger.append(at?.let { "${it.x * 480 / v.width} ${it.y * 480 / v.height}" } ?: "-").append("\n")
        }
        fun drag(by: Float, steps: Int) {
            var p = Offset(0f, 0f)
            compose.onRoot().performTouchInput { p = Offset(centerX * 1.15f, centerY - by * 0.5f); down(p) }; frames(2, p)
            repeat(steps) { p += Offset(0f, by / steps); compose.onRoot().performTouchInput { advanceEventTime(32); moveTo(p) }; frames(1, p) }
            compose.onRoot().performTouchInput { up() }
        }
        frames(16)
        compose.runOnUiThread { ui.value = two; look(false, two.state!!.artColor, two.state!!.accentColor) }; frames(34)
        drag(-420f, 8); frames(18)
        drag(-430f, 12); frames(20); drag(-470f, 12); frames(22)
        compose.runOnUiThread { album.value = true }; frames(24)
        drag(-460f, 14); frames(22)
        File(out, "film/finger.txt").writeText(finger.toString())
    }

    private fun settle(n: Int) = repeat(n) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32) }

    @Test fun material() = run(false)
    @Test fun galaxy() = run(true)
}

/** A small face (a 40 mm watch) and large letters. */
@Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-640dpi", fontScale = 1.24f)
class WatchLookSmallShots : WatchLookShots() { override val tag = "s" }
