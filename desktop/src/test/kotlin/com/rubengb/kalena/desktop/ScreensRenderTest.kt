package com.rubengb.kalena.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Session
import com.rubengb.kalena.desktop.data.Store
import com.rubengb.kalena.desktop.player.Engine
import com.rubengb.kalena.desktop.ui.KalenaTheme
import com.rubengb.kalena.desktop.ui.KalenaWindow
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.desktop.ui.WindowControls
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.jetbrains.skia.EncodedImageFormat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/**
 * The screens of Kalena for Windows drawn without a window, against a Jellyfin of mentirijillas
 * (made-up songs and covers): nothing breaks, and the pictures (build/screens) are compared by
 * eye with Jorge's design.
 */
class ScreensRenderTest {
    private val server = MockWebServer()
    private lateinit var dir: File

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    "/Images/" in path -> MockResponse().setBody(Buffer().write(cover(path))).setHeader("Content-Type", "image/png")
                    path.startsWith("/Items?") && "MusicAlbum" in path -> json(items(albums))
                    path.startsWith("/Items?") && "ids=" in path -> json(items(listOf(albums[0])))
                    path.startsWith("/Items?") && "parentId=" in path -> json(items(tracks))
                    path.startsWith("/Items?") -> json(items(songs))
                    path.startsWith("/Audio/") && path.contains("/Lyrics") -> json("""{"Lyrics":[${lyrics.joinToString(",")}]}""")
                    else -> MockResponse().setResponseCode(204)
                }
            }
        }
        server.start()
        dir = Files.createTempDirectory("kalena-test").toFile()
    }

    @After
    fun stop() {
        server.shutdown()
        dir.deleteRecursively()
    }

    @Test
    fun drawsTheDesignScreens() {
        val out = File("build/screens").apply { mkdirs() }
        for (galaxy in listOf(true, false)) {
            val name = if (galaxy) "galaxy" else "inmersivo"
            val app = newApp(galaxy)
            shot(app, File(out, "$name-biblioteca.png"))
            // One distribution for both styles (Jorge, 23-nov): the same pages in each, to compare.
            app.go(Route.Library(com.rubengb.kalena.desktop.LibraryTab.ALBUMS))
            shot(app, File(out, "$name-albumes.png"))
            app.go(Route.Playlists)
            shot(app, File(out, "$name-playlists.png"))
            app.go(Route.Artist("ar0", "KAROL G"))
            shot(app, File(out, "$name-artista.png"))
            app.go(Route.Radio)
            shot(app, File(out, "$name-radio.png"))
            app.go(Route.Settings)
            shot(app, File(out, "$name-ajustes.png"))
            app.go(Route.Home)
            app.go(Route.Album("al0"))
            shot(app, File(out, "$name-album.png"))
            app.fullPlayer = true
            shot(app, File(out, "$name-reproductor.png"))
            mini(app, File(out, "$name-mini.png"))
        }
        assertTrue(File(out, "galaxy-album.png").length() > 10_000)
    }

    /** The updater, in Windows' look: Ajustes in each state and the bar at the top. */
    @Test
    fun galaxyProfileGoesBack() {
        // Jorge, 4-nov: in Galaxy the profile's back button was off (the profile cleared the history).
        val app = newApp(true)
        app.go(Route.Radio)
        app.go(Route.Profile)
        assertTrue(app.canGoBack)
        app.back()
        org.junit.Assert.assertEquals(Route.Radio, app.route)
    }

    @Test
    fun drawsTheUpdater() {
        val out = File("build/screens").apply { mkdirs() }
        val app = newApp(true)
        val info = com.rubengb.kalena.desktop.data.UpdateInfo("1.2.0", "Kalena-Windows-1.2.0.msi", "0".repeat(64), 182_000_000)
        // Windows list 3, point 1: its own page, from the profile.
        app.go(Route.Profile)
        app.go(Route.Updates)
        val states = listOf(
            "al-dia" to UpdateState.UpToDate,
            "disponible" to UpdateState.Available(info),
            "descargando" to UpdateState.Downloading(info, 0.45f),
            "lista" to UpdateState.Ready(info, File("x.msi")),
        )
        for ((name, state) in states) {
            app.update = state
            settingsShot(app, File(out, "actualizar-$name.png"))
        }
        app.go(Route.Library())
        app.update = UpdateState.Available(info)
        shot(app, File(out, "actualizar-barra.png"))
        assertTrue(File(out, "actualizar-barra.png").length() > 10_000)
    }

    /** «Actualizaciones». */
    private fun settingsShot(app: AppState, file: File) {
        val scene = ImageComposeScene(1440, 900, Density(1f)) { KalenaWindow(app, WindowControls()) }
        var t = 0L
        repeat(10) { scene.render(t * 1_000_000).close(); t += 50; Thread.sleep(30) }
        app.scrollKeys(androidx.compose.ui.input.key.Key.MoveEnd)
        render(scene, file, t)
    }

    /**
     * Jorge's list 1, point 1: the mouse wheel moves the lists. Over the list itself: in Galaxy
     * the player runs along the bottom of the window (Windows list 2, G4), so a little higher.
     */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun theWheelScrollsTheList() {
        val app = newApp(true)
        app.setReduceMotion(true)
        // The songs' list (Galaxy opens on «Biblioteca», its rows of covers).
        app.go(Route.Library())
        val scene = ImageComposeScene(1440, 500, Density(1f)) { KalenaWindow(app, WindowControls()) }
        var t = 0L
        repeat(30) { scene.render(t * 1_000_000).close(); t += 50; Thread.sleep(40) }
        val before = scene.render(t * 1_000_000).let { listPixels(it) }
        repeat(6) {
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, androidx.compose.ui.geometry.Offset(600f, 300f))
            scene.sendPointerEvent(
                androidx.compose.ui.input.pointer.PointerEventType.Scroll,
                androidx.compose.ui.geometry.Offset(600f, 300f),
                scrollDelta = androidx.compose.ui.geometry.Offset(0f, 3f),
            )
            t += 50
            scene.render(t * 1_000_000).close()
        }
        repeat(10) { t += 50; scene.render(t * 1_000_000).close(); Thread.sleep(30) }
        val after = scene.render(t * 1_000_000).let { listPixels(it) }
        scene.close()
        assertTrue("the list did not move with the wheel", !before.contentEquals(after))
    }

    /** And the keyboard: Av Pág moves it, Inicio takes it back. */
    @Test
    fun theKeysScrollTheList() {
        val app = newApp(true)
        app.setReduceMotion(true)
        // The songs' list (Galaxy opens on «Biblioteca», its rows of covers).
        app.go(Route.Library())
        val scene = ImageComposeScene(1440, 500, Density(1f)) { KalenaWindow(app, WindowControls()) }
        var t = 0L
        fun frames(n: Int) = repeat(n) { t += 50; scene.render(t * 1_000_000).close(); Thread.sleep(30) }
        // (Time enough for the songs to come, also on a slow machine.)
        frames(90)
        val before = listPixels(scene.render(t * 1_000_000))
        assertTrue(app.scrollKeys(androidx.compose.ui.input.key.Key.PageDown))
        frames(20)
        val after = listPixels(scene.render(t * 1_000_000))
        app.scrollKeys(androidx.compose.ui.input.key.Key.MoveHome)
        frames(20)
        val back = listPixels(scene.render(t * 1_000_000))
        scene.close()
        assertTrue("Av Pág did not move the list", !before.contentEquals(after))
        assertTrue("Inicio did not take it back", before.contentEquals(back))
    }

    /** The pixels of the songs' list only (not the player at the right). */
    private fun listPixels(image: org.jetbrains.skia.Image): IntArray {
        val bmp = org.jetbrains.skia.Bitmap.makeFromImage(image)
        return IntArray(700 * 200) { i -> bmp.getColor(260 + i % 700, 280 + i / 700) }
    }

    private fun newApp(galaxy: Boolean): AppState {
        val store = Store(dir)
        store.update { it.copy(galaxy = galaxy) }
        val jellyfin = Jellyfin("test-device", "Equipo", "1.0.0")
        val app = AppState(store, jellyfin) { FakeEngine() }
        app.signedIn(Session(server.url("/").toString().trimEnd('/'), "u1", "Jorge", "token-de-prueba"))
        runCatching { kotlinx.coroutines.runBlocking { app.jellyfin.albumSongs("al0") } }.getOrNull()?.let { tracks ->
            app.player!!.play(tracks, 1, PlayContext(PlayContext.Kind.ALBUM, "Tropicoqueta"))
            app.player.seek(84_000)
        }
        return app
    }

    private fun shot(app: AppState, file: File) {
        val scene = ImageComposeScene(1440, 900, Density(1f)) { KalenaWindow(app, WindowControls()) }
        render(scene, file)
    }

    private fun mini(app: AppState, file: File) {
        val scene = ImageComposeScene(400, 148, Density(1f)) {
            val state = app.player!!.state.value
            KalenaTheme(app.look) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPlayerState provides state) { com.rubengb.kalena.desktop.ui.GalaxyMini(app) {} }
            }
        }
        render(scene, file)
    }

    private fun render(scene: ImageComposeScene, file: File, start: Long = 0L) {
        var t = start
        repeat(40) {
            scene.render(t * 1_000_000).close()
            t += 50
            Thread.sleep(60)
        }
        val image = scene.render(t * 1_000_000)
        file.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }

    private class FakeEngine : Engine {
        override var listener: (Engine.Event) -> Unit = {}
        private var count = 0
        override fun load(url: String, replace: Boolean) { count = if (replace) 1 else count + 1 }
        override fun removeFromPlaylist(index: Int) { count-- }
        override fun playlistCount() = count
        override fun setPause(paused: Boolean) {}
        override fun seek(seconds: Double) { listener(Engine.Event.Time(seconds)) }
        override fun setVolume(percent: Int) {}
        override fun setHeaders(headers: List<String>) {}
        override fun stop() {}
        override fun close() {}
    }

    private fun json(body: String) = MockResponse().setBody(body).setHeader("Content-Type", "application/json")
    private fun items(list: List<String>) = """{"Items":[${list.joinToString(",")}],"TotalRecordCount":${list.size}}"""

    private val songs by lazy { (0 until 5).flatMap { r -> baseSongs.map { it.replace("\"Id\":\"s", "\"Id\":\"r${r}s") } } }
    private val baseSongs = listOf(
        "10 Minutes - Play & Win Radio Edit" to "INNA", "2AM" to "Sebastian Yatra, Bad Gyal", "4 besos" to "Lola Indigo", "6 DE FEBRERO" to "Aitana",
        "7 Dias" to "INNA", "A otro ritmo" to "Ana Mena", "Acróstico - Milan + Sasha" to "Shakira", "Africa" to "TOTO",
    ).mapIndexed { i, (t, a) -> song("s$i", t, a, "Álbum $i", "al$i", 180_000L + i * 7_000, i + 1) }
    private val tracks = listOf("Ivonny Bonita", "Papasito", "LATINA FOREVA", "Cuando Me Muera Te Olvido", "Verano Rosa", "Viajando Por El Mundo", "Si Antes Te Hubiera Conocido")
        .mapIndexed { i, t -> song("t$i", t, "KAROL G", "Tropicoqueta", "al0", 160_000L + i * 9_000, listOf(2, 3, 4, 6, 13, 18, 19)[i]) }
    private val albums = listOf("Tropicoqueta" to "KAROL G", "CUARTO AZUL" to "Aitana", "La Niña" to "Lola Indigo", "Toto IV" to "TOTO", "Hot" to "INNA", "Las Mujeres Ya No Lloran" to "Shakira")
        .mapIndexed { i, (t, a) -> """{"Id":"al$i","Name":"$t","AlbumArtist":"$a","ProductionYear":${2025 - i},"ChildCount":${8 + i},"Type":"MusicAlbum","ImageTags":{"Primary":"c$i"}}""" }
    private val lyrics = listOf("Ivonny bonita, ay qué rica", "Bailando en la orilla", "Con el sol en la cara", "Nadie nos para")
        .mapIndexed { i, l -> """{"Text":"$l","Start":${(70_000L + i * 8_000) * 10_000}}""" }

    private fun song(id: String, title: String, artist: String, album: String, albumId: String, ms: Long, track: Int) =
        """{"Id":"$id","Name":"$title","Artists":["$artist"],"Album":"$album","AlbumId":"$albumId","RunTimeTicks":${ms * 10_000},"IndexNumber":$track,"Type":"Audio","AlbumPrimaryImageTag":"c${albumId.drop(2)}"}"""

    /** A made-up cover: a diagonal gradient of a colour that depends on the album. */
    private fun cover(path: String): ByteArray {
        val n = Regex("/Items/al(\\d+)/").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val hues = listOf(0.04f, 0.6f, 0.92f, 0.08f, 0.8f, 0.12f)
        val img = BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.paint = GradientPaint(0f, 0f, Color.getHSBColor(hues[n % hues.size], 0.75f, 0.85f), 256f, 256f, Color.getHSBColor(hues[n % hues.size] + 0.08f, 0.8f, 0.35f))
        g.fillRect(0, 0, 256, 256)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }
}
