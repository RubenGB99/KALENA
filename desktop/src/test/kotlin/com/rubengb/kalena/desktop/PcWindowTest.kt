package com.rubengb.kalena.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.unit.Density
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Session
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.Store
import com.rubengb.kalena.desktop.player.Engine
import com.rubengb.kalena.desktop.ui.KalenaTheme
import com.rubengb.kalena.desktop.ui.KalenaWindow
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.desktop.ui.WindowControls
import com.rubengb.kalena.desktop.ui.pc.pcNow
import com.rubengb.kalena.desktop.ui.pc.Col
import com.rubengb.kalena.desktop.ui.pc.Order
import com.rubengb.kalena.desktop.ui.pc.PcMini
import com.rubengb.kalena.desktop.ui.pc.dayText
import com.rubengb.kalena.desktop.ui.pc.filtered
import com.rubengb.kalena.desktop.ui.pc.movedKey
import com.rubengb.kalena.desktop.ui.pc.nextOrder
import com.rubengb.kalena.desktop.ui.pc.ordered
import com.rubengb.kalena.desktop.ui.pc.rowKeys
import okhttp3.mockwebserver.Dispatcher
import kotlinx.coroutines.launch
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.jetbrains.skia.EncodedImageFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList
import javax.imageio.ImageIO

/**
 * Material's window for a PC (Rubén, 29-dic), drawn and used with a mouse and keys against a Jellyfin
 * of mentirijillas. Pictures in build/screens/pcr_*; with KALENA_REAL_COVERS the covers of that folder.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PcWindowTest {
    private val server = MockWebServer()
    private lateinit var dir: File
    private val asked = CopyOnWriteArrayList<String>()
    private val real = System.getenv("KALENA_REAL_COVERS")?.let(::File)?.listFiles { f -> f.extension == "png" }?.sortedBy { it.name }.orEmpty()

    // Invented songs; only the names of a few real albums, so the pictures look like a library.
    private class Al(val t: String, val a: String, val y: Int, val file: String)
    private val albums = listOf(Al("LOOM", "Imagine Dragons", 2024, "LOOM"), Al("The Life of a Showgirl", "Taylor Swift", 2025, "Showgirl"), Al("So Close To What", "Tate McRae", 2025, "soclosetowhat"), Al("Future Nostalgia", "Dua Lipa", 2020, "futurenostalgia"),
        Al("Mercury", "Imagine Dragons", 2022, "Mercury"), Al("Fine Line", "Harry Styles", 2019, "tpwk"), Al("reputation", "Taylor Swift", 2017, "reputation"), Al("THINK LATER", "Tate McRae", 2023, "thinklater"), Al("OASIS", "J Balvin, Bad Bunny", 2019, "OASIS"), Al("Just Keep Watching", "Tate McRae", 2025, "justkeepwatching"))
    private val words = listOf("Una tarde cualquiera", "Ámbar", "Luz de enero", "Cartas sin sello", "El último metro", "Zigzag", "Ola tras ola", "Medianoche", "Papel de plata", "Todo lo que queda por decir antes de que amanezca")
    private fun songJson(i: Int, entry: String? = null): String {
        val n = i % albums.size; val al = albums[n]
        val names = al.a.split(", ")
        val added = Instant.now().minus(i * 9L, ChronoUnit.HOURS); val last = Instant.now().minus(i * 5L, ChronoUnit.HOURS)
        return """{"Id":"s$i","Name":"${words[(i * 7 + i / 10) % words.size]}${if (i >= 10) " ${i / 10 + 1}" else ""}","Artists":[${names.joinToString(",") { "\"$it\"" }}],"ArtistItems":[${names.joinToString(",") { "{\"Name\":\"$it\",\"Id\":\"ar-${it.hashCode()}\"}" }}],"Album":"${al.t}","AlbumId":"al$n","RunTimeTicks":${(150_000L + i * 1_300 % 90_000) * 10_000},"IndexNumber":${i / 10 + 1},"ParentIndexNumber":1,"Type":"Audio","AlbumPrimaryImageTag":"k$n","ProductionYear":${al.y},"DateCreated":"$added","UserData":{"PlayCount":${(97 - i * 3).coerceAtLeast(0)},"IsFavorite":${i % 6 == 0},"LastPlayedDate":"$last"}${entry?.let { ",\"PlaylistItemId\":\"$it\"" } ?: ""}}"""
    }
    private fun albumJson(n: Int) = albums[n].let { """{"Id":"al$n","Name":"${it.t}","AlbumArtist":"${it.a}","AlbumArtists":[{"Name":"${it.a}","Id":"ar-${it.a.hashCode()}"}],"ProductionYear":${it.y},"ChildCount":9,"Type":"MusicAlbum","ImageTags":{"Primary":"k$n"}}""" }
    /** Imagine Dragons' in Atmos; Taylor's of all kinds; the rest in FLAC, one of them Hi-Res. */
    private fun fileJson(id: String): String {
        val i = id.removePrefix("s").toInt(); val n = i % albums.size
        val kind = if (n == 0) 0 else if (n == 1) i / 10 % 3 else if (n == 2) 1 else 2
        val s = when (kind) {
            0 -> """"Codec":"eac3","Profile":"Dolby Digital Plus + Dolby Atmos","BitRate":768000,"SampleRate":48000,"Channels":6,"ChannelLayout":"5.1","AudioSpatialFormat":"DolbyAtmos""""
            1 -> """"Codec":"flac","BitRate":2890000,"BitDepth":24,"SampleRate":96000,"Channels":2,"ChannelLayout":"stereo""""
            else -> """"Codec":"flac","BitRate":1010000,"BitDepth":16,"SampleRate":44100,"Channels":2,"ChannelLayout":"stereo""""
        }
        return """{"Id":"$id","Type":"Audio","Genres":["Pop"],"NormalizationGain":-8.4,"AlbumNormalizationGain":-7.9,"MediaSources":[{"Container":"${if (kind == 0) "m4a" else "flac"}","Size":${15_000_000 + i * 90_000},"MediaStreams":[{"Type":"Audio",$s}]}]}"""
    }
    private val names = listOf("Para el coche", "Pop de ahora", "Tarde tranquila", "Gimnasio", "Verano", "Descubrimientos", "Clásicos de casa", "Bandas sonoras", "Para dormir", "Fiesta", "Viajes largos", "Domingos")
    private var total = 60
    private var byWords = false
    private var moving = false
    private var broken = false

    /** Invented words, timed by syllables, by words, with a backing line and a pause. */
    private val wordLyrics: String by lazy {
        fun line(at: Long, vararg parts: Pair<String, Long>): String {
            val text = StringBuilder(); val cues = ArrayList<String>(); var t = at
            parts.forEach { (p, ms) -> val from = text.length; text.append(p); val shown = p.trimEnd(); cues += """{"Position":$from,"EndPosition":${from + shown.length},"Start":${t * 10_000},"End":${(t + ms) * 10_000}}"""; t += ms }
            return """{"Text":"${text.toString().trimEnd()}","Start":${at * 10_000},"Cues":[${cues.joinToString(",")}]}"""
        }
        """{"Metadata":{"IsSynced":true},"Lyrics":[${listOf(
            line(74_000, "Una " to 500, "línea " to 700, "ya " to 400, "cantada" to 900),
            line(79_000, "Ca" to 400, "mi" to 400, "nando " to 700, "por " to 500, "la " to 400, "ori" to 600, "lla " to 700, "de " to 500, "la " to 500, "tar" to 700, "de" to 1_600),
            line(85_200, "(ca" to 300, "mi" to 300, "nando " to 500, "más)" to 400),
            line(88_000, "y " to 300, "lue" to 400, "go " to 400, "vol" to 400, "ver" to 900),
            line(97_000, "des" to 300, "pués " to 500, "del " to 300, "si" to 400, "len" to 400, "cio" to 800)).joinToString(",")}]}"""
    }

    /** Two pictures, red and blue, half a second each. */
    private val gif: ByteArray by lazy {
        val out = ByteArrayOutputStream(); val w = ImageIO.getImageWritersByFormatName("gif").next()
        ImageIO.createImageOutputStream(out).use { o ->
            w.output = o; w.prepareWriteSequence(null)
            listOf(Color.RED, Color.BLUE).forEach { c ->
                val img = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB); img.createGraphics().apply { paint = c; fillRect(0, 0, 64, 64); dispose() }
                val meta = w.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(img), null); val f = meta.nativeMetadataFormatName
                val root = meta.getAsTree(f) as javax.imageio.metadata.IIOMetadataNode
                val g = (0 until root.length).map { root.item(it) as javax.imageio.metadata.IIOMetadataNode }.first { it.nodeName == "GraphicControlExtension" }
                g.setAttribute("delayTime", "50"); meta.setFromTree(f, root)
                w.writeToSequence(javax.imageio.IIOImage(img, null, meta), null)
            }
            w.endWriteSequence()
        }
        out.toByteArray()
    }

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if ("/Images/" !in path) asked += "${request.method} $path"
                val q = request.requestUrl!!
                val at = q.queryParameter("startIndex")?.toInt() ?: 0
                val limit = q.queryParameter("limit")?.toInt() ?: 1000
                fun <T> List<T>.part() = drop(at).take(limit)
                return when {
                    "/Images/" in path && "maxWidth" !in path -> if (moving) MockResponse().setBody(Buffer().write(if (broken) gif.copyOf(gif.size / 2) else System.getenv("KALENA_MOVING")?.let { File(it).readBytes() } ?: gif)) else MockResponse().setBody(Buffer().write(cover(path)))
                    "/Images/" in path -> MockResponse().setBody(Buffer().write(cover(path))).setHeader("Content-Type", "image/png")
                    path.startsWith("/Artists") -> json(items(albums.flatMap { a -> a.a.split(", ").map { it to albums.indexOf(a) } }.distinctBy { it.first }.sortedBy { it.first }.map { (n, i) -> """{"Id":"ar-${n.hashCode()}","Name":"$n","ImageTags":{"Primary":"k$i"}}""" }.part()))
                    path.startsWith("/Playlists/") && request.method == "GET" -> json(items((0 until 14).map { songJson(it * 3 % 40, "e$it") }))
                    path.startsWith("/Items?") && "MusicAlbum" in path && "albumArtistIds" in path -> json(items(albums.indices.filter { "ar-${albums[it].a.hashCode()}" == q.queryParameter("albumArtistIds") }.map(::albumJson)))
                    path.startsWith("/Items?") && "MusicAlbum" in path -> json(items(albums.indices.map(::albumJson).part()))
                    path.startsWith("/Items?") && "Playlist" in path -> json(items(names.mapIndexed { i, n -> """{"Id":"pl$i","Name":"$n","ChildCount":${12 + i * 7},"DateCreated":"2026-0${i % 9 + 1}-01T00:00:00Z","ImageTags":{"Primary":"k${(i * 3 + 8) % albums.size}"}}""" }))
                    path.startsWith("/Items?") && "MediaSources" in path -> json(items(q.queryParameter("ids")!!.split(",").map(::fileJson)))
                    path.startsWith("/Items?") && "ids=ar-" in path -> json(items(q.queryParameter("ids")!!.split(",").mapNotNull { id -> albums.indexOfFirst { al -> al.a.split(", ").any { "ar-${it.hashCode()}" == id } }.takeIf { it >= 0 }?.let { """{"Id":"$id","Name":"${albums[it].a}","Type":"MusicArtist","ImageTags":{"Primary":"k$it"}}""" } }))
                    path.startsWith("/DisplayPreferences/kalena-listen-index") -> json("""{"CustomPrefs":{"devices":"movil"}}""")
                    path.startsWith("/DisplayPreferences/kalena-listen-movil-${java.time.YearMonth.now().minusYears(1)}") -> json("""{"CustomPrefs":{"parts":"1","part.0":"[{\"t\":${java.time.LocalDate.now().minusYears(1).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()},\"id\":\"s6\",\"title\":\"x\",\"artists\":[],\"albumId\":\"al6\",\"ms\":90000}]"}}""")
                    path.startsWith("/Items?") && "ids=" in path -> json(items(listOf(albumJson(q.queryParameter("ids")!!.removePrefix("al").toIntOrNull() ?: 0))))
                    path.startsWith("/Items?") && "parentId=" in path -> json(items((0 until 9).map { songJson(it * 10 + q.queryParameter("parentId")!!.removePrefix("al").toInt()) }))
                    path.startsWith("/Items?") && "isPlayed=false" in path -> json(items((45 until 60).map { songJson(it) }))
                    path.startsWith("/Items?") -> json(items((0 until total).map { songJson(it) }.part()))
                    path.startsWith("/hls/") -> hls(path.removePrefix("/hls/"), request.getHeader("Range"))
                    path.startsWith("/release/") -> MockResponse().setBody(Buffer().write(ByteArray(2_000)))
                    path.startsWith("/Audio/") && "/Lyrics" in path && byWords -> json(wordLyrics)
                    path.startsWith("/Audio/") && "/Lyrics" in path -> json("""{"Lyrics":[${lyrics.mapIndexed { i, l -> """{"Text":"$l","Start":${(40_000L + i * 11_000) * 10_000}}""" }.joinToString(",")}]}""")
                    else -> MockResponse().setResponseCode(204)
                }
            }
        }
        server.start()
        dir = Files.createTempDirectory("kalena-pc").toFile()
    }

    private val lyrics = listOf("Una línea que ya ha pasado", "y otra que se acaba de cantar", "Esta no la canta nadie", "Esta es la que suena ahora", "la siguiente espera su turno", "y detrás viene otra más", "hasta que llega el estribillo", "que ocupa dos líneas cuando es larga de verdad", "y vuelve a empezar", "poco a poco", "hasta el final")

    @After
    fun stop() { server.shutdown(); dir.deleteRecursively() }

    /** An artist's loop as Apple gives it: a list of versions, the one of H.264, and its only file by pieces. (KALENA_SHOW: another, for the pictures.) */
    private fun hls(name: String, range: String?): MockResponse {
        val show = System.getenv("KALENA_SHOW")?.let(::File)
        if (name == "todo.m3u8") return MockResponse().setBody("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=9000000,RESOLUTION=3840x2160,CODECS=\"hvc1.2.4\",FRAME-RATE=24.000\nno.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=${if (show != null) "1600x900" else "320x180"},CODECS=\"avc1.64\",FRAME-RATE=24.000\nuna.m3u8\n")
        val bytes = when (name) {
            "una.m3u8" -> show?.readBytes() ?: javaClass.getResource("/hls/loop.m3u8")!!.readBytes()
            "ancha.jpg" -> show?.let { File(it.parentFile, "show.jpg").readBytes() }
            "logo.png" -> show?.let { File(it.parentFile, "logo.png").readBytes() }
            else -> if (show != null) File(show.parentFile, name).readBytes() else javaClass.getResource("/hls/$name")?.readBytes()
        } ?: return MockResponse().setResponseCode(404)
        val (a, b) = range?.removePrefix("bytes=")?.split('-')?.map { it.toInt() } ?: return MockResponse().setBody(Buffer().write(bytes))
        return MockResponse().setResponseCode(206).setBody(Buffer().write(bytes, a, b - a + 1))
    }

    /** The artists with Apple Music's (Rubén, 30-dic): kept as one file, its pictures one after another, round and round, and nothing left running. */
    @Test
    fun theArtistsLoop() {
        val dir = File(dir, "bucle"); val clips = com.rubengb.kalena.desktop.data.Clips(dir)
        val clip = kotlinx.coroutines.runBlocking { clips.of(server.url("/hls/todo.m3u8").toString()) }!!
        assertEquals(320, clip.width); assertEquals(24f, clip.fps)
        assertTrue("the file whole", clip.file.readBytes().contentEquals(javaClass.getResource("/hls/loop.m4s")!!.readBytes()))
        val before = server.requestCount
        assertEquals(clip.file, kotlinx.coroutines.runBlocking { clips.of(server.url("/hls/todo.m3u8").toString()) }!!.file); assertEquals("kept: nothing asked", before, server.requestCount)
        val mpv = com.rubengb.kalena.desktop.player.MpvEngine.find()
        assertTrue("on GitHub's Windows there is an mpv", mpv != null || System.getenv("GITHUB_ACTIONS") == null)
        org.junit.Assume.assumeTrue(mpv != null)
        val seen = ArrayList<Int>(); val stop = androidx.compose.runtime.mutableStateOf(false)
        val clock = object : androidx.compose.runtime.MonotonicFrameClock { override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = onFrame(System.nanoTime()) }
        kotlinx.coroutines.runBlocking {
            val job = launch(clock) { com.rubengb.kalena.desktop.ui.pc.frames(mpv!!, clip, { stop.value }) { i -> val b = org.jetbrains.skia.Bitmap.makeFromImage(i); assertEquals("solid", 255, b.getColor(10, 10) ushr 24); seen += b.getColor(0, 90) xor b.getColor(160, 5) * 31 xor (0 until 320 step 3).sumOf { b.getColor(it, 100) * (it + 1) }; b.close(); i.close() } }
            val t = System.nanoTime()
            while (seen.size < 110 && System.nanoTime() - t < 20_000_000_000) kotlinx.coroutines.delay(20)
            val took = (System.nanoTime() - t) / 1e9
            // With Kalena away it stops, and goes on when it is back.
            stop.value = true; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); kotlinx.coroutines.delay(200)
            val held = seen.size; kotlinx.coroutines.delay(500); assertEquals(held, seen.size)
            stop.value = false; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); kotlinx.coroutines.delay(500); assertTrue(seen.size > held)
            job.cancel(); job.join()
            assertTrue("${seen.size}", seen.size >= 110); assertTrue("at its own pace: $took s", took > 3.5)
        }
        assertEquals("the second time round, the same (48 pictures)", seen.subList(0, 40), seen.subList(48, 88))
        // As big as an artist's: fast enough for its pace, with something to spare.
        val whole = ByteArray(1600 * 900 * 4)
        val rate = com.rubengb.kalena.desktop.ui.pc.Reader(mpv!!, clip.file, 1600, 900).use { p ->
            assertTrue(p.next(whole)); val t = System.nanoTime(); repeat(96) { assertTrue(p.next(whole)) }; 96 / ((System.nanoTime() - t) / 1e9)
        }
        println("KALENA imágenes por segundo a 1600x900: ${rate.toInt()}")
        assertTrue("$rate", rate > 45)
        Thread.sleep(300); assertTrue("mpv ended", ProcessHandle.current().descendants().noneMatch { it.info().command().orElse("").contains("mpv") })
    }

    @Test
    fun theArtistsPage() {
        val app = newApp(); fun a(n: String, w: Int, h: Int) = com.rubengb.kalena.data.artwork.AppleArt(server.url("/hls/$n").toString(), w, h)
        app.looks.ask = { _, name, albums, _ ->
            if (name != "Imagine Dragons") null
            else { assertTrue(albums.isNotEmpty()); com.rubengb.kalena.data.artwork.ArtistLook(logo = a("logo.png", 900, 260), wideVideo = com.rubengb.kalena.data.artwork.AppleVideo(server.url("/hls/todo.m3u8").toString(), a("ancha.jpg", 1600, 900))) }
        }
        app.open(Route.Artist("ar-${"Imagine Dragons".hashCode()}", "Imagine Dragons"))
        shown(app, d = 1.5f) { frames(90); save("artista_video"); frames(20); save("artista_video_2") }
        app.open(Route.Library(LibraryTab.ARTISTS)); shown(app, d = 1.5f) { frames(40); save("artista_foto") }
    }

    private fun newApp(play: Boolean = true): AppState {
        val store = Store(dir)
        store.update { it.copy(galaxy = false) }
        val app = AppState(store, Jellyfin("test-device", "Equipo", "1.0.0")) { FakeEngine() }
        // (Nobody outside is asked in the tests.)
        app.looks.ask = { _, _, _, _ -> null }
        app.clips = com.rubengb.kalena.desktop.data.Clips(File(dir, "clips"))
        app.signedIn(Session(server.url("/").toString().trimEnd('/'), "u1", "Rubén", "token-de-prueba"))
        if (play) {
            val songs = kotlinx.coroutines.runBlocking { app.jellyfin.songsPart(0, 30) }
            app.player!!.play(songs, 0, PlayContext(PlayContext.Kind.PLAYLIST, "Para el coche"))
            app.player.seek(84_000)
        }
        return app
    }

    /** The window drawn, with a clock of its own; the mouse and the keys as Windows gives them. */
    private inner class Shown(val app: AppState, w: Int = 1440, h: Int = 900, val d: Float = 1f) {
        val scene = ui { ImageComposeScene((w * d).toInt(), (h * d).toInt(), Density(d)) { KalenaWindow(app, WindowControls(merged = true)) } }
        var t = 0L
        fun frames(n: Int = 25) { repeat(n) { ui { scene.render(t * 1_000_000).close() }; t += 40; Thread.sleep(20) } }
        private fun at(x: Int, y: Int) = Offset(x * d, y * d)
        fun move(x: Int, y: Int) { ui { scene.sendPointerEvent(PointerEventType.Move, at(x, y), timeMillis = t) }; frames(2) }
        fun click(x: Int, y: Int, button: PointerButton = PointerButton.Primary, ctrl: Boolean = false, shift: Boolean = false) {
            move(x, y)
            val mods = PointerKeyboardModifiers(isCtrlPressed = ctrl, isShiftPressed = shift)
            val b = if (button == PointerButton.Primary) PointerButtons(isPrimaryPressed = true) else PointerButtons(isSecondaryPressed = true)
            ui { scene.sendPointerEvent(PointerEventType.Press, at(x, y), timeMillis = t, buttons = b, keyboardModifiers = mods, button = button); scene.render(t * 1_000_000).close() }; t += 30
            // (A hand never holds the mouse still: it goes two pixels between pressing and letting go. Rubén, 30-dic: «a veces no hace caso».)
            ui { scene.sendPointerEvent(PointerEventType.Move, at(x + 2, y + 1), timeMillis = t, buttons = b); scene.render(t * 1_000_000).close() }; t += 16
            ui { scene.sendPointerEvent(PointerEventType.Release, at(x + 2, y + 1), timeMillis = t, buttons = PointerButtons(), keyboardModifiers = mods, button = button); scene.render(t * 1_000_000).close() }; t += 30
        }
        fun drag(x: Int, from: Int, to: Int, toX: Int = x, before: () -> Unit = {}) {
            move(x, from); val b = PointerButtons(isPrimaryPressed = true)
            ui { scene.sendPointerEvent(PointerEventType.Press, at(x, from), timeMillis = t, buttons = b, button = PointerButton.Primary) }; frames(2)
            for (i in 1..12) { ui { scene.sendPointerEvent(PointerEventType.Move, at(x + (toX - x) * i / 12, from + (to - from) * i / 12), timeMillis = t, buttons = b) }; frames(1) }
            before()
            ui { scene.sendPointerEvent(PointerEventType.Release, at(toX, to), timeMillis = t, buttons = PointerButtons(), button = PointerButton.Primary) }; frames(2)
        }
        fun rest() { t += 600; frames(3) }
        fun key(k: Key, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) = ui { app.pc.key(k, ctrl, shift, alt) }.also { frames(4) }
        fun save(name: String) { File("build/screens").mkdirs(); ui { File("build/screens/pcr_$name.png").writeBytes(scene.render(t * 1_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes) } }
        fun close() = ui { scene.close() }
    }
    /** On the window's own thread, as in Kalena: what the app reads and what is drawn never cross. */
    private fun <R> ui(what: () -> R): R {
        var r: Result<R>? = null
        javax.swing.SwingUtilities.invokeAndWait { r = runCatching(what) }
        return r!!.getOrThrow()
    }

    private fun <R> shown(app: AppState = newApp(), w: Int = 1440, h: Int = 900, d: Float = 1f, use: Shown.() -> R): R = Shown(app, w, h, d).run { try { frames(30); use() } finally { close() } }

    @Test
    fun pictures() {
        val d = if (real.isEmpty()) 1f else 1.5f
        val app = newApp()
        shown(app, d = d) { frames(40); save("inicio"); move(700, 350); frames(5); save("inicio_raton") }
        app.updatePrefs { it.copy(sidePanel = "") }
        app.open(Route.Library(LibraryTab.SONGS))
        shown(app, d = d) { frames(20); click(520, 210); rest(); click(520, 324, shift = true); rest(); click(560, 286, PointerButton.Secondary); frames(8); save("canciones") }
        app.pc.menu = null
        app.updatePrefs { it.copy(songsOrder = "PLAYS-") }; shown(app, d = d) { frames(20); save("reproducciones") }; app.updatePrefs { it.copy(songsOrder = "ADDED-") }
        app.open(Route.Artist("ar-${"Tate McRae".hashCode()}", "Tate McRae")); shown(app, d = d) { frames(20); save("artistas") }
        app.open(Route.Library(LibraryTab.ALBUMS)); shown(app, d = d) { frames(20); save("albumes") }
        app.updatePrefs { it.copy(sidePanel = "LETRA") }
        app.open(Route.Album("al0")); shown(app, d = d) { frames(25); save("album") }
        app.open(Route.Playlist("pl2", "Tarde tranquila")); shown(app, d = d) { frames(20); save("playlist") }
        app.open(Route.Favorites); shown(app, d = d) { frames(20); save("favoritas") }
        app.updatePrefs { it.copy(sidePanel = "COLA") }
        app.open(Route.Home)
        shown(app, d = d) { frames(20); key(Key.K, ctrl = true); frames(8); save("buscar") }
        app.pc.searching = false
        app.open(Route.Settings); shown(app, d = d) { frames(20); save("ajustes") }
        app.settingsSection = SettingsSection.SOUND; shown(app, d = d) { frames(20); save("ajustes_sonido") }
        app.settingsSection = SettingsSection.UPDATES; shown(app, d = d) { frames(20); save("ajustes_actualizaciones") }
        app.settingsSection = SettingsSection.HOME; app.pc.windowPage = true; shown(app, d = d) { frames(20); save("ajustes_ventana"); key(Key.F1); frames(10); save("atajos"); key(Key.Escape) }; app.pc.windowPage = false
        app.open(Route.Radio); shown(app, d = d) { frames(30); save("radio") }
        app.open(Route.Home)
        app.fullPlayer = true; shown(app, d = d) { frames(30); save("completo") }; app.fullPlayer = false
        shown(app, 1000, 640, d) { frames(20); save("pequena") }
        app.open(Route.Library(LibraryTab.SONGS)); shown(app, 1000, 640, d) { frames(20); save("pequena_canciones") }
        val scene = ImageComposeScene(800, 296, Density(2f)) { KalenaTheme(app.look, app.images, app.player!!.state.value.current?.art) { androidx.compose.runtime.CompositionLocalProvider(LocalPlayerState provides app.player.state.value) { PcMini(app) {} } } }
        repeat(30) { scene.render(it * 40_000_000L); Thread.sleep(20) }
        File("build/screens/pcr_mini.png").writeBytes(scene.render(2_000_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        assertTrue(File("build/screens/pcr_canciones.png").length() > 10_000)
    }

    // ---------------------------------------------------------------- El ratón y las teclas

    private val row = { i: Int -> 172 + i * 38 }

    /** The picture flies to its page and back to the card it came from (31-dic), and nothing is left hidden or half way. */
    @Test
    fun thePictureFliesAndComesBack() {
        val app = newApp(); app.updatePrefs { it.copy(sidePanel = "") }; app.open(Route.Library(LibraryTab.ALBUMS)); val f = app.pc.flights
        shown(app) {
            frames(20)
            click(700, 250); assertEquals(Route.Album("al2"), app.route)
            val go = f.now!!; assertTrue(go.opening); assertEquals("album:al2", go.key); val from = go.from
            frames(25); assertEquals(null, f.now); assertEquals("its place in the page", 1f, go.p.value); assertTrue(go.to!!.rect()!!.width > from.width * 1.3f)
            ui { app.back() }; val back = f.now!!; assertFalse(back.opening)
            frames(25); assertEquals(null, f.now); assertEquals("the same card", from, back.to!!.rect())
            // Opened from a name, or going elsewhere: nothing flies.
            ui { app.open(Route.Album("al5")) }; frames(2)
            ui { app.open(Route.Home) }; assertEquals(null, f.now); frames(20)
            // In the middle of a flight, somewhere else.
            ui { app.open(Route.Library(LibraryTab.ARTISTS)) }; frames(20); click(700, 200); assertTrue(f.now != null); ui { app.back() }; frames(3); ui { app.open(Route.Library(LibraryTab.SONGS)) }; frames(25); assertEquals(null, f.now)
            // An album from the artist's page, and back to it.
            ui { app.open(Route.Artist("ar-${"Taylor Swift".hashCode()}", "Taylor Swift")) }; frames(30); save("artista_nuevo")
            click(1110, 640); assertTrue("${app.route}", app.route is Route.Album); frames(25); save("album_nuevo"); ui { app.back() }; assertTrue(f.now != null); frames(25); assertEquals(null, f.now)
        }
        app.open(Route.Album("al1")); shown(app, 1000, 640) { frames(25); save("album_pequeno") }
        app.open(Route.Artist("ar-${"Taylor Swift".hashCode()}", "Taylor Swift")); shown(app, 1000, 640) { frames(25); save("artista_pequeno") }
        app.open(Route.Library(LibraryTab.ARTISTS)); shown(app) { frames(25); save("artistas_todos") }
    }

    /** Inicio has the phone's sections (Rubén, 31-dic), each can be put away, and what does not fit comes with the arrows. */
    @Test
    fun theSectionsOfHome() {
        val app = newApp(); app.updatePrefs { it.copy(sidePanel = "") }
        kotlinx.coroutines.runBlocking { app.seedStations() }
        shown(app, 1440, 2150, if (real.isEmpty()) 1f else 1.5f) {
            frames(60); save("inicio_entero")
            val h = app.pc.home!!
            assertTrue(h.mixes.size > 3); assertTrue(h.albums.isNotEmpty()); assertTrue(h.essentials.all { it.round }); assertTrue(h.radios.size > 4); assertTrue(h.week.isNotEmpty())
            assertEquals("al6", h.thisDay?.album?.id); assertEquals(java.time.LocalDate.now().year - 1, h.thisDay?.year)
            // A mix sounds.
            val songs = kotlinx.coroutines.runBlocking { h.mixes.first { it.title.startsWith("Mezcla de") }.songs() }; assertTrue(songs.isNotEmpty())
            ui { app.updatePrefs { it.copy(homeHidden = com.rubengb.kalena.desktop.data.HomeSection.entries.map { s -> s.name }.toSet() - "STATIONS") } }; frames(10); save("inicio_emisoras")
        }
        app.pc.ownPage = "INICIO"; app.open(Route.Settings); shown(app) { frames(20); save("ajustes_inicio") }
    }

    /** The stations are placed by hand (Rubén, 31-dic: «al moverlas no me hace caso»): over several others, and kept. */
    @Test
    fun theStationsAreOrdered() {
        val app = newApp(play = false); app.updatePrefs { it.copy(sidePanel = "") }
        kotlinx.coroutines.runBlocking { app.seedStations() }; app.kalenaStations.filter { k -> app.stations.none { it.uuid == k.uuid } }.take(6 - app.stations.size).forEach(app::addStation)
        val u = app.stations.map { it.uuid }
        app.settingsSection = SettingsSection.RADIO; app.open(Route.Settings); app.settingsSection = SettingsSection.RADIO
        shown(app) {
            frames(20); save("ajustes_radio")
            drag(700, 165, 165 + 62 * 3)
            assertEquals(listOf(u[1], u[2], u[3], u[0], u[4], u[5]), app.stations.map { it.uuid })
            drag(700, 165 + 62 * 5, 165 + 62)
            assertEquals(listOf(u[1], u[5], u[2], u[3], u[0], u[4]), app.stations.map { it.uuid })
        }
        com.rubengb.kalena.desktop.data.Store.settle(); assertEquals(u[1], Store(dir).prefs().radio.first().uuid)
    }

    /** A long list is ordered apart and starts empty: «Reproducir» of its menu plays the row pressed, also ordered another way (30-dic). */
    @Test
    fun theMenuOfALongListPlaysItsRow() {
        total = 1_230
        val app = newApp(play = false); app.updatePrefs { it.copy(sidePanel = "") }; app.open(Route.Library(LibraryTab.SONGS))
        shown(app) {
            frames(60)
            repeat(2) { n ->
                click(520, row(3 + n), PointerButton.Secondary); frames(8)
                val song = app.pc.menu!!.songs.single(); val m = app.pc.menu!!.at
                click(m.x.toInt() + 60, m.y.toInt() + 21); frames(5)
                assertEquals(null, app.pc.menu)
                assertEquals(song.id, app.player!!.state.value.current?.id)
                rest(); key(Key.DirectionDown); val next = app.pc.table!!.chosen.single(); key(Key.Enter)
                assertEquals(next.id, app.player.state.value.current?.id)
                click(420, 138); rest(); frames(40)
            }
        }
    }

    @Test
    fun aListIsUsedWithTheMouse() {
        val app = newApp(play = false)
        app.updatePrefs { it.copy(sidePanel = "") }
        app.open(Route.Library(LibraryTab.SONGS))
        shown(app) {
            frames(20)
            click(520, row(1)); rest()
            assertEquals(1, app.pc.table!!.chosen.size)
            click(520, row(4), shift = true); rest()
            assertEquals(4, app.pc.table!!.chosen.size)
            click(520, row(6), ctrl = true); rest()
            assertEquals(5, app.pc.table!!.chosen.size)
            val five = app.pc.table!!.chosen
            // The right button over one of them: the menu is for the five; over another, only for it.
            click(520, row(2), PointerButton.Secondary); frames(5)
            assertEquals(five, app.pc.menu!!.songs)
            assertTrue(key(Key.Escape)); assertNull(app.pc.menu)
            click(520, row(8), PointerButton.Secondary); frames(5)
            assertEquals(1, app.pc.menu!!.songs.size)
            key(Key.Escape)
            // Double click plays that one, with the list behind it.
            rest(); click(520, row(3)); click(520, row(3)); frames(5)
            assertEquals(app.pc.table!!.chosen.single().id, app.player!!.state.value.current!!.id)
            assertEquals(60, app.player.state.value.queue.size)
            // The space is play and pause after any click of the mouse.
            key(Key.Spacebar); assertFalse(app.player.state.value.playing)
        }
    }

    @Test
    fun aListIsUsedWithTheKeys() {
        val app = newApp(play = false)
        app.open(Route.Library(LibraryTab.SONGS))
        shown(app) {
            frames(20)
            click(520, row(0)); rest()
            val first = app.pc.table!!.chosen.single()
            key(Key.DirectionDown); key(Key.DirectionDown, shift = true)
            assertEquals(2, app.pc.table!!.chosen.size); assertFalse(first in app.pc.table!!.chosen)
            key(Key.Enter); assertEquals(2, app.player!!.state.value.queue.size)
            key(Key.Q, ctrl = true); assertEquals(4, app.player.state.value.queue.size)
            key(Key.A, ctrl = true); assertEquals(60, app.pc.table!!.chosen.size)
            key(Key.Escape); assertTrue(app.pc.table!!.chosen.isEmpty())
            // Taking a song out of the library is not for a key: the list has no «Quitar».
            click(520, row(0)); assertFalse(key(Key.Delete))
        }
    }

    /** Independent review (29-dic): a playlist's song queued again, two drags one after another, keys with something over the list. */
    @Test
    fun theQueueIsDraggedRight() {
        val app = newApp()
        app.open(Route.Playlist("pl2", "Tarde tranquila"))
        shown(app) {
            frames(20)
            val list = kotlinx.coroutines.runBlocking { app.jellyfin.playlistSongs("pl2") }.take(6)
            app.player!!.play(list, 0, PlayContext(PlayContext.Kind.PLAYLIST, "Tarde tranquila")); frames(6)
            app.player.addToQueue(listOf(list[2])); frames(6)
            fun ids() = app.player.state.value.queue.map { it.id }
            val q = ids()
            // The rows of the queue: 48 high, the first one after the one playing.
            fun y(i: Int) = 217 + i * 48
            drag(1200, y(4), y(0)); frames(10)
            val one = q.toMutableList().apply { add(1, removeAt(5)) }
            assertEquals(one, ids())
            drag(1200, y(4), y(1)); frames(10)
            assertEquals(one.toMutableList().apply { add(2, removeAt(5)) }, ids())
        }
    }

    /** Held past the foot of the list, it goes on to the end with the row under the mouse, and nothing is left half dragged. */
    @Test
    fun theQueueGoesOnWhileDragging() {
        val app = newApp()
        shown(app) {
            frames(20)
            val q = app.player!!.state.value.queue.map { it.id }
            drag(1200, 217, 890) { frames(140) }; frames(20)
            assertEquals(q.toMutableList().apply { add(removeAt(1)) }, app.player.state.value.queue.map { it.id })
        }
    }

    /** An output chosen and gone: it sounds through Windows' own, and comes back with it. */
    @Test
    fun theOutputChosenOnlyWhileItIsThere() {
        val e = FakeEngine(); val store = Store(dir); store.update { it.copy(galaxy = false, audioDevice = "wasapi/{b}") }
        val app = AppState(store, Jellyfin("test-device", "Equipo", "1.0.0")) { e }
        Thread.sleep(500); assertEquals(null, e.device)
        e.now(Engine.Output("wasapi/{b}", "Cascos")); Thread.sleep(300); assertEquals("wasapi/{b}", e.device)
        e.now(); Thread.sleep(300); assertEquals("auto", e.device)
        // Another one chosen: the first is not looked for any more.
        e.there = listOf(Engine.Output("wasapi/{b}", "Cascos"), Engine.Output("wasapi/{c}", "Altavoces")); app.updatePrefs { it.copy(audioDevice = "wasapi/{c}") }
        repeat(8) { Thread.sleep(500); if (it > 0) assertEquals("wasapi/{c}", e.device) }
        // Unplugged while it sounds: the song goes on where it was, through Windows' own.
        app.signedIn(Session(server.url("/").toString().trimEnd('/'), "u1", "Rubén", "token-de-prueba"))
        val songs = kotlinx.coroutines.runBlocking { app.jellyfin.songsPart(0, 5) }
        // (A song that fails by itself changes no output.)
        ui { app.player!!.play(songs, 1) }; ui { e.listener(Engine.Event.Time(42.0)) }; val before = e.device; ui { e.listener(Engine.Event.Failed("x")) }; Thread.sleep(100); assertEquals(before, e.device)
        e.there = emptyList(); e.pos = 0; ui { e.listener(Engine.Event.Failed("x", output = true)); e.listener(Engine.Event.PlaylistPos(1)) }
        Thread.sleep(200); assertEquals("auto", e.device); assertEquals(songs[1].id, app.player!!.state.value.current!!.id); assertEquals(42_000L, app.player.state.value.positionMs)
        app.setStyle(true); Thread.sleep(200); assertEquals("auto", e.device)
    }

    @Test
    fun nothingUnderTheCoverIsTakenOut() {
        val app = newApp()
        app.open(Route.Playlist("pl2", "Tarde tranquila"))
        shown(app) {
            frames(20); click(520, 330); rest()
            app.zoomed = com.rubengb.kalena.desktop.ui.ZoomedPicture(null, "x"); frames(4)
            assertFalse(key(Key.Delete))
            key(Key.Escape); assertNull(app.zoomed)
            app.pc.writing = true; assertFalse(key(Key.Delete)); assertFalse(key(Key.Spacebar)); app.pc.writing = false
            assertTrue(asked.none { it.startsWith("DELETE") })
            // After Ctrl + A the arrows start from the first one.
            key(Key.Escape); key(Key.A, ctrl = true); key(Key.DirectionDown); assertEquals(1, app.pc.table!!.chosen.size)
        }
    }

    /** Songs chosen are carried with the mouse to a playlist of the menu; Esc on the way leaves them. */
    @Test
    fun songsAreCarriedToAPlaylist() {
        val app = newApp(play = false)
        app.open(Route.Library(LibraryTab.SONGS))
        shown(app) {
            frames(20)
            click(520, row(1)); rest(); click(520, row(3), shift = true); rest()
            val three = app.pc.table!!.chosen
            val shelf = app.pc.shelves["pl2"]!!.center
            drag(520, row(2), shelf.y.toInt(), toX = shelf.x.toInt()) { assertEquals("pl2", app.pc.carry!!.over); save("arrastrar") }
            frames(8)
            assertEquals(3, three.size); assertNull(app.pc.carry)
            assertTrue(asked.any { it.startsWith("POST /Playlists/pl2/Items") && three.joinToString("%2C") { s -> s.id } in it })
            val before = asked.count { it.startsWith("POST /Playlists") }
            drag(520, row(2), shelf.y.toInt(), toX = shelf.x.toInt()) { key(Key.Escape) }; frames(5)
            assertEquals(before, asked.count { it.startsWith("POST /Playlists") })
            // Let go without dragging: only that one is left chosen.
            rest(); click(520, row(2)); assertEquals(1, app.pc.table!!.chosen.size)
        }
    }

    @Test
    fun theEdgesAndTheSizesAreKept() {
        val app = newApp()
        shown(app) {
            frames(10)
            drag(240, 400, 400, toX = 300); frames(5)
            assertEquals(288f, app.pc.sideWidth, 2f); assertEquals(288f, app.prefs.sideWidth.toFloat(), 2f)
            drag(240 + 60, 400, 400, toX = 900); frames(5); assertEquals(340, app.prefs.sideWidth)
        }
        app.updatePrefs { it.copy(uiSize = 125, rows = "COMPACT", hiddenColumns = setOf("PLAYS")) }
        app.open(Route.Library(LibraryTab.SONGS))
        shown(app, 1800, 1000) { frames(20); save("tamano_125") }
        // The smallest window with the biggest interface still fits.
        app.updatePrefs { it.copy(uiSize = 150, rows = "NORMAL") }
        shown(app, 1000, 640) { frames(20); save("tamano_150") }
        app.pc.windowPage = true; app.open(Route.Settings); shown(app, 1000, 640) { frames(20); save("ajustes_150"); key(Key.F1); frames(12); save("atajos_150") }
    }

    @Test
    fun windowsThings() {
        assertEquals("\"C:\\Kalena\\Kalena.exe\" --en-la-bandeja", StartWithWindows.order("C:\\Kalena\\Kalena.exe"))
        assertTrue(StartWithWindows.allowed(null)); assertTrue(StartWithWindows.allowed(byteArrayOf(2, 0))); assertFalse(StartWithWindows.allowed(byteArrayOf(3, 0)))
        val o = com.rubengb.kalena.desktop.player.MpvEngine.parseOutputs(kotlinx.serialization.json.Json.parseToJsonElement("""[{"name":"auto","description":"Autoselect device"},{"name":"wasapi/{a}","description":"Altavoces (Realtek)"},{"name":"sdl/x","description":"Default"},{"name":"wasapi/{b}","description":"Cascos"}]"""))
        assertEquals(listOf("Altavoces (Realtek)", "Cascos"), o.map { it.label })
    }

    /** Everything that moves, 60 pictures a second, to look at one by one (only with KALENA_FILM). */
    @Test
    fun film() {
        org.junit.Assume.assumeTrue(System.getenv("KALENA_FILM") != null)
        val d = File("build/screens/film").apply { deleteRecursively(); mkdirs() }
        val app = newApp()
        var n = 0
        val log = StringBuilder()
        shown(app) {
            var x = 720f; var y = 450f
            fun roll(k: Int, say: String = "") = repeat(k) { ui { File(d, "%04d.png".format(n)).writeBytes(scene.render(t * 1_000_000).encodeToData(EncodedImageFormat.PNG, 100)!!.bytes) }; log.append("$n $x $y $say\n"); n++; t += 16 }
            fun go(tx: Int, ty: Int, k: Int = 22, b: PointerButtons = PointerButtons()) { val x0 = x; val y0 = y; for (i in 1..k) { val f = (i / k.toFloat()).let { it * it * (3 - 2 * it) }; x = x0 + (tx - x0) * f; y = y0 + (ty - y0) * f; ui { scene.sendPointerEvent(PointerEventType.Move, Offset(x, y), timeMillis = t, buttons = b) }; roll(1) } }
            fun press(b: PointerButton = PointerButton.Primary) = ui { scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), timeMillis = t, buttons = PointerButtons(isPrimaryPressed = b == PointerButton.Primary, isSecondaryPressed = b != PointerButton.Primary), button = b) }
            fun release(b: PointerButton = PointerButton.Primary) = ui { scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), timeMillis = t, buttons = PointerButtons(), button = b) }
            fun tap(b: PointerButton = PointerButton.Primary) { press(b); roll(4); release(b) }
            frames(30)
            roll(15); go(1406, 858); roll(6); tap(); roll(60)
            go(33, 23); tap(); roll(45)
            go(120, 172); tap(); roll(35)
            go(330, 120); tap(); roll(35)
            go(480, row(3)); tap(); roll(12); tap(PointerButton.Secondary); roll(40); go(520, row(3) + 130, 14); roll(35)
            ui { app.pc.key(Key.Escape, false, false, false) }; roll(15)
            go(480, row(2)); press(); roll(3); val s = app.pc.shelves["pl2"]!!.center; go(s.x.toInt(), s.y.toInt(), 45, PointerButtons(isPrimaryPressed = true)); roll(22); release(); roll(40)
            go(770, 858); tap(); roll(50)
            ui { app.pc.key(Key.K, true, false, false) }; roll(45); ui { app.pc.key(Key.Escape, false, false, false) }; roll(20)
            go(1300, 300); press(); go(1300, 460, 40, PointerButtons(isPrimaryPressed = true)); release(); roll(35)
            go(1128, 400); press(); go(1040, 400, 26, PointerButtons(isPrimaryPressed = true)); roll(8); go(1128, 400, 22, PointerButtons(isPrimaryPressed = true)); release(); roll(25)
        }
        File(d, "log.txt").writeText(log.toString())
    }

    /** The lyrics filling and a cover that moves, as [film] (KALENA_MOVING: the cover's file). */
    @Test
    fun filmLyrics() {
        org.junit.Assume.assumeTrue(System.getenv("KALENA_FILM") != null)
        val d = File("build/screens/film").apply { deleteRecursively(); mkdirs() }
        byWords = true; moving = true
        val app = newApp(); app.updatePrefs { it.copy(sidePanel = "LETRA") }
        app.player!!.seek(81_000)
        val log = StringBuilder(); var n = 0
        try {
            shown(app) {
                pcNow = { t * 1_000_000 }
                val from = t
                fun roll(k: Int) = repeat(k) {
                    if (n % 6 == 0) ui { app.player.seek(81_000 + t - from) }
                    ui { File(d, "%04d.png".format(n)).writeBytes(scene.render(t * 1_000_000).encodeToData(EncodedImageFormat.PNG, 100)!!.bytes) }; log.append("$n 1400 880\n"); n++; t += 16
                }
                roll(230); ui { app.fullPlayer = true }; roll(330)
            }
        } finally { pcNow = System::nanoTime }
        File(d, "log.txt").writeText(log.toString())
    }

    /** An album and an artist opened from their cards and closed again (Rubén, 31-dic), picture by picture. */
    @Test
    fun filmAlbumsAndArtists() {
        org.junit.Assume.assumeTrue(System.getenv("KALENA_FILM") != null)
        val d = File("build/screens/film").apply { deleteRecursively(); mkdirs() }
        val app = newApp(); app.updatePrefs { it.copy(sidePanel = "") }; app.open(Route.Library(LibraryTab.ALBUMS)); var n = 0
        val log = StringBuilder()
        shown(app, 1440, 900, 1f) {
            fun roll(c: Int, say: String = "") { log.append("$n $say\n"); repeat(c) { ui { File(d, "%04d.png".format(n)).writeBytes(scene.render(t * 1_000_000).encodeToData(EncodedImageFormat.PNG, 100)!!.bytes) }; n++; t += 16 } }
            frames(40); roll(20, "albumes"); click(700, 250); roll(75, "album"); ui { app.back() }; roll(60, "vuelta")
            click(870, 520); roll(75, "album 2"); ui { app.back() }; roll(50, "vuelta 2")
            ui { app.open(Route.Library(LibraryTab.ARTISTS)) }; frames(20); roll(20, "artistas"); click(360, 420); roll(80, "artista"); click(1110, 640); roll(75, "su album"); ui { app.back() }; roll(60, "al artista"); ui { app.back() }; roll(60, "vuelta artistas")
        }
        File(d, "log.txt").writeText(log.toString())
    }

    /** The panel opening with the lyrics, over Inicio, a list and the whole player (Rubén, 31-dic: «al abrir la letra, la pantalla como que tiembla»). */
    @Test
    fun filmOpening() {
        org.junit.Assume.assumeTrue(System.getenv("KALENA_FILM") != null)
        val d = File("build/screens/film").apply { deleteRecursively(); mkdirs() }
        for ((k, words) in listOf("a" to false, "b" to true)) {
            byWords = words
            val app = newApp(); app.updatePrefs { it.copy(sidePanel = "") }; app.player!!.seek(81_000); var n = 0
            try {
                shown(app) {
                    pcNow = { t * 1_000_000 }; val from = t
                    fun roll(c: Int) = repeat(c) {
                        if (n % 15 == 0) ui { app.player.seek(81_000 + t - from) }
                        ui { File(d, "$k%04d.png".format(n)).writeBytes(scene.render(t * 1_000_000).encodeToData(EncodedImageFormat.PNG, 100)!!.bytes) }; n++; t += 16
                    }
                    frames(40); roll(5)
                    ui { app.updatePrefs { it.copy(sidePanel = "LETRA") } }; roll(95)
                    ui { app.updatePrefs { it.copy(sidePanel = "") } }; roll(30)
                    ui { app.open(Route.Library(LibraryTab.SONGS)) }; roll(30)
                    ui { app.updatePrefs { it.copy(sidePanel = "LETRA") } }; roll(60)
                    ui { app.fullPlayer = true }; roll(100)
                }
            } finally { pcNow = System::nanoTime }
        }
    }

    /** The new version's card (Rubén, 29-dic): one button does it all; put away, its button stays up by the search. */
    @Test
    fun theNewVersionsCard() {
        val lines = File("novedades.txt").readLines().filter { it.isNotBlank() }
        assertEquals("novedades.txt says what is new in this version", BuildInfo.VERSION, lines.first())
        val info = com.rubengb.kalena.desktop.data.UpdateInfo("9.0.0", "Kalena-Windows-9.0.0.msi", "0".repeat(64), 152_784_425, lines.drop(1))
        val app = newApp(); app.update = UpdateState.Available(info); app.updateCard = true
        shown(app) {
            frames(30); save("actualizar_ventana")
            // The keys are not for what is under it; Esc puts it away.
            val playing = app.player!!.state.value.playing
            ui { app.pc.key(Key.Spacebar, false, false, false) }; assertEquals(playing, app.player.state.value.playing)
            ui { app.update = UpdateState.Downloading(info, 0.46f) }; frames(25); save("actualizar_ventana_descargando")
            ui { app.pc.key(Key.Escape, false, false, false) }; assertEquals(false, app.updateCard); frames(25); save("actualizar_pildora_descargando")
            ui { app.update = UpdateState.Ready(info, File("x.msi")) }; frames(20); save("actualizar_pildora_lista")
            ui { app.update = UpdateState.Failed("Se ha cortado la descarga. Inténtalo de nuevo.", info); app.updateCard = true }; frames(25); save("actualizar_ventana_fallo")
        }
    }

    /** «Actualizar»: downloaded, it goes on by itself; put away meanwhile, it waits for the person. */
    @Test
    fun oneClickGoesAllTheWay() {
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(ByteArray(2_000)).joinToString("") { "%02x".format(it) }
        val info = com.rubengb.kalena.desktop.data.UpdateInfo("9.0.0", "Kalena-Windows-9.0.0.msi", sha, 2_000)
        val installed = mutableListOf<String>(); var quits = 0
        fun run(away: Boolean): UpdateState {
            val app = newApp(); app.updater = com.rubengb.kalena.desktop.data.Updater(okhttp3.OkHttpClient(), server.url("/release").toString(), File(dir, "msi$away"))
            app.install = { file, v -> installed += "${file.name} $v" }; app.quit = { quits++ }
            app.update = UpdateState.Available(info); app.updateCard = true
            app.updateNow(); if (away) app.putUpdateAway()
            Thread.sleep(2_600); return app.update
        }
        run(false); assertEquals(listOf("Kalena-Windows-9.0.0.msi 9.0.0"), installed); assertEquals(1, quits)
        assertTrue(run(true) is UpdateState.Ready); assertEquals(1, installed.size); assertEquals(1, quits)
    }

    /**
     * How long each picture takes while something moves (only with KALENA_FPS): Kalena's own part («kalena», what
     * the computer does too) and drawing it with the processor («pintar», on a computer the graphics card's).
     */
    @Test
    fun howLongEachPictureTakes() {
        org.junit.Assume.assumeTrue(System.getenv("KALENA_FPS") != null)
        val app = newApp(); val out = StringBuilder(); var t = 0L
        val scene = ui { ImageComposeScene(1440, 900, Density(1f)) { KalenaWindow(app, WindowControls(merged = true)) } }
        val field = ImageComposeScene::class.java.getDeclaredField("surface").apply { isAccessible = true }
        val real = field.get(scene) as org.jetbrains.skia.Surface
        val nowhere = org.jetbrains.skia.Surface.makeNull(1440, 900)
        // Composed, measured and told what to draw, with nowhere to draw it; and then for real, the difference.
        fun picture(): Pair<Double, Double> {
            field.set(scene, nowhere); val n = System.nanoTime()
            runCatching { scene.render(t * 1_000_000).close() }; val m = System.nanoTime()
            field.set(scene, real); scene.render(t * 1_000_000).close()
            return (m - n) / 1e6 to (System.nanoTime() - m) / 1e6
        }
        fun rest(k: Int) = repeat(k) { ui { picture() }; t += 40; Thread.sleep(20) }
        rest(60)
        fun measure(name: String, k: Int = 30, each: () -> Unit = {}, start: () -> Unit) {
            val mine = ArrayList<Double>(); val paint = ArrayList<Double>(); val first = ArrayList<Double>()
            for (round in 1..8) {
                ui { start() }
                repeat(k) { i -> var r = 0.0 to 0.0; ui { each(); r = picture() }; t += 16; if (round > 2) { mine += r.first; paint += r.second; if (i == 0) first += r.first } }
                rest(25)
            }
            val l = mine.sorted(); val q = paint.sorted()
            out.append("%-28s kalena: media %5.1f p95 %5.1f peor %5.1f primera %5.1f  >16,7: %3d de %d | pintar: media %5.1f p95 %5.1f\n".format(name, l.average(), l[l.size * 95 / 100], l.last(), first.average(), l.count { it > 16.7 }, l.size, q.average(), q[q.size * 95 / 100]))
        }
        measure("quieta") {}
        var n = 0; var turn = 0
        for ((name, page) in listOf("ir a Canciones" to Route.Library(LibraryTab.SONGS), "ir a Álbumes" to Route.Library(LibraryTab.ALBUMS), "ir a un álbum" to Route.Album("al1"), "ir a una playlist" to Route.Playlist("pl1", "Domingos"), "ir a Inicio" to Route.Home)) {
            measure(name, 16) { app.open(page.takeIf { n++ % 2 == 0 } ?: Route.Radio) }
        }
        fun wheel() { scene.sendPointerEvent(PointerEventType.Scroll, Offset(700f, 500f), scrollDelta = Offset(0f, if (turn % 2 == 0) 2f else -2f), timeMillis = t) }
        ui { app.open(Route.Library(LibraryTab.SONGS)) }; rest(40)
        measure("lista de canciones", 40, ::wheel) { turn++ }
        ui { app.open(Route.Library(LibraryTab.ALBUMS)) }; rest(40)
        measure("cuadrícula de álbumes", 40, ::wheel) { turn++ }
        measure("abrir y cerrar reproductor", 24) { app.fullPlayer = !app.fullPlayer }
        ui { app.fullPlayer = true }; rest(40); measure("reproductor abierto, letra", 30) {}
        ui { app.fullPlayer = false }; rest(30)
        measure("buscador", 16) { app.pc.searching = !app.pc.searching }
        ui { scene.close() }
        File("build/screens").mkdirs(); File("build/screens/tiempos.txt").writeText(out.toString())
    }

    /** Dolby Atmos and the rest of what a file is, as on the phone (Rubén, 29-dic). */
    @Test
    fun whatTheFileIs() {
        val app = newApp(); app.open(Route.Album("al1"))
        shown(app, d = 1.5f) {
            frames(40); save("calidad_mixta_album")
            assertEquals(com.rubengb.kalena.domain.model.SpatialFormat.DOLBY_ATMOS, app.pc.files["s0"]!!.file!!.spatial)
            ui { app.pc.mixed = kotlinx.coroutines.runBlocking { app.jellyfin.albumSongs("al1") } }; frames(30); save("calidad_mixta")
            ui { app.pc.key(Key.Escape, false, false, false) }; assertEquals(null, app.pc.mixed)
            ui { app.pc.info = app.player!!.state.value.current }; frames(30); save("informacion")
        }
        // Read once, not each time it is seen.
        val times = asked.count { "MediaSources" in it }; app.pc.askFiles(listOf(app.player!!.state.value.current!!)); Thread.sleep(200)
        assertEquals(times, asked.count { "MediaSources" in it })
        app.pc.info = null; app.open(Route.Album("al0")); shown(app, d = 1.5f) { frames(40); save("album_atmos") }
    }

    /** The cover over other programs: the name for a moment, only the cover, and the buttons with the mouse over it. */
    @Test
    fun theCoverOverOtherPrograms() {
        val app = newApp(); var opened = 0; var closed = 0; val side = com.rubengb.kalena.desktop.ui.pc.FLOAT_SIDE
        val d = 2f
        val scene = ui { ImageComposeScene((side * d).toInt(), (side * d).toInt(), Density(d)) { val s by app.player!!.state.collectAsState(); KalenaTheme(app.look, app.images, s.current?.art) { androidx.compose.runtime.CompositionLocalProvider(LocalPlayerState provides s) { com.rubengb.kalena.desktop.ui.pc.PcFloat(app, { opened++ }) { closed++ } } } } }
        var t = 0L
        fun frames(n: Int) = repeat(n) { ui { scene.render(t * 1_000_000).close() }; t += 40; Thread.sleep(40) }
        fun save(n: String) = ui { File("build/screens/pcr_$n.png").writeBytes(scene.render(t * 1_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        fun move(x: Int, y: Int) { ui { scene.sendPointerEvent(PointerEventType.Move, Offset(x * d, y * d), timeMillis = t) }; frames(3) }
        fun click(x: Int, y: Int) {
            move(x, y); ui { scene.sendPointerEvent(PointerEventType.Press, Offset(x * d, y * d), timeMillis = t, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary) }; frames(2)
            ui { scene.sendPointerEvent(PointerEventType.Release, Offset(x * d, y * d), timeMillis = t, buttons = PointerButtons(), button = PointerButton.Primary) }; frames(3)
        }
        frames(25); save("flotante_nombre"); frames(80); save("flotante_quieta")
        move(112, 100); frames(8); save("flotante_raton")
        val first = app.player!!.state.value.current!!.id; val foot = side - 12 - 12 - 18
        click(side / 2 + 50, foot); assertTrue("the next one", app.player.state.value.current!!.id != first)
        val playing = app.player.state.value.playing; click(side / 2, foot); assertEquals(!playing, app.player.state.value.playing)
        click(side - 12 - 6 - 14 - 28, 32); assertEquals(1, opened); click(side - 12 - 6 - 14, 32); assertEquals(1, closed)
        ui { scene.close() }
        assertTrue(FullScreen.busy(3)); assertTrue(!FullScreen.busy(5))
    }

    /** Lyrics put by hand in Jellyfin (Rubén, 29-dic), with their syllables: nothing asked outside the server. */
    @Test
    fun theLyricsFillBySyllables() {
        byWords = true
        val app = newApp(); app.updatePrefs { it.copy(sidePanel = "LETRA") }
        val l = kotlinx.coroutines.runBlocking { app.jellyfin.timedLyrics("s0")!! }
        assertEquals(4, l.lines.size); assertTrue(l.syllables); assertEquals("(caminando más)", l.lines[1].background!!.text)
        app.player!!.togglePause(); app.player.seek(81_700)
        shown(app, d = 1.5f) { frames(30); save("letra_silabas"); ui { app.player.seek(93_000) }; frames(25); save("letra_pausa") }
        app.player.seek(82_000); app.fullPlayer = true
        shown(app, d = 1.5f) { frames(40); save("letra_completo") }
    }

    /** As on the phone: a slip of the fingers, and artist and title together. */
    @Test
    fun theSearchForgives() {
        val app = newApp()
        shown(app) {
            ui { app.pc.warmSearch() }; frames(20)
            fun find(t: String) = kotlinx.coroutines.runBlocking { app.pc.search(t) }
            assertEquals("Taylor Swift", find("tailor swift").artists.first().name)
            assertEquals("Medianoche", find("medianoche taylor").songs.first().title)
            assertEquals("Dua Lipa", find("dua lipa").artists.first().name); assertTrue(find("dua lipa").best!!.startsWith("a"))
            assertTrue(find("qwertyuiop").songs.isEmpty())
        }
    }

    @Test
    fun whatGoesOnAfterTheQueue() {
        val app = newApp(play = false)
        val skips = com.rubengb.kalena.desktop.data.Skips(File(dir, "s.json"))
        repeat(3) { skips.stopped("s41", 0, 9_000, 200_000) }; skips.stopped("s42", 0, 1_000, 200_000); skips.stopped("s43", 0, 9_000, 200_000); skips.stopped("s43", 0, 195_000, 200_000)
        com.rubengb.kalena.desktop.data.Store.settle()
        assertEquals(mapOf("s41" to 3), com.rubengb.kalena.desktop.data.Skips(File(dir, "s.json")).counts())
        val going = com.rubengb.kalena.desktop.data.Going(app.jellyfin, skips)
        val all = kotlinx.coroutines.runBlocking { app.jellyfin.songsPart(0, 60) }
        val more = kotlinx.coroutines.runBlocking { going.after(listOf(all[3]), all, setOf("s3", "s6")) }
        assertTrue(more.isNotEmpty()); assertTrue(more.none { it.id in setOf("s3", "s6", "s41") })
        assertTrue(more.take(12).zipWithNext().none { (a, b) -> a.artists.first() == b.artists.first() })
    }

    /** A cover that moves does so in its album and over the whole window; in the lists it stays still. */
    @Test
    fun theCoverMoves() {
        moving = true
        val app = newApp(); app.updatePrefs { it.copy(sidePanel = "") }
        app.open(Route.Album("al0"))
        shown(app) {
            val seen = HashSet<Int>()
            repeat(30) { frames(3); val b = ui { org.jetbrains.skia.Bitmap.makeFromImage(scene.render(t * 1_000_000)) }; seen += b.getColor(344, 146); b.close() }
            assertTrue("no se mueve: $seen", 0xFFFF0000.toInt() in seen && 0xFF0000FF.toInt() in seen)
        }
        assertTrue(com.rubengb.kalena.desktop.ui.pc.Moving.moves("GIF89a".toByteArray())); assertFalse(com.rubengb.kalena.desktop.ui.pc.Moving.moves(cover("tag=k0")))
    }

    /** A cover file that cannot be read leaves the still one, and nothing else happens. */
    @Test
    fun aBrokenCoverStaysStill() {
        moving = true; broken = true
        val app = newApp(); app.open(Route.Album("al0"))
        shown(app) { frames(60); assertEquals(Route.Album("al0"), app.route) }
    }

    @Test
    fun backAndForwardLikeABrowser() {
        val app = newApp()
        app.open(Route.Library(LibraryTab.ALBUMS)); app.open(Route.Album("al0")); app.open(Route.Home)
        shown(app) {
            assertTrue(app.canGoBack); assertFalse(app.canGoForward)
            key(Key.DirectionLeft, alt = true); assertEquals(Route.Album("al0"), app.route)
            key(Key.DirectionLeft, alt = true); key(Key.DirectionRight, alt = true); assertEquals(Route.Album("al0"), app.route)
            app.open(Route.Favorites); assertFalse(app.canGoForward)
        }
    }

    @Test
    fun aPageComesBackWhereItWas() {
        total = 400
        val app = newApp()
        app.open(Route.Library(LibraryTab.SONGS))
        shown(app) {
            frames(30)
            repeat(12) { ui { scene.sendPointerEvent(PointerEventType.Scroll, Offset(600f, 500f), scrollDelta = Offset(0f, 5f), timeMillis = t) }; frames(2) }
            frames(10)
            val before = pixels()
            app.open(Route.Album("al0")); frames(20)
            app.back(); frames(20)
            assertTrue("Canciones no vuelve donde estaba", before.contentEquals(pixels()))
        }
    }

    private fun Shown.pixels(): IntArray { val b = ui { org.jetbrains.skia.Bitmap.makeFromImage(scene.render(t * 1_000_000)) }; return IntArray(400 * 200) { b.getColor(300 + it % 400, 300 + it / 400) } }

    @Test
    fun theSearchOpensWritesAndPlays() {
        val app = newApp(play = false)
        shown(app) {
            frames(10)
            key(Key.K, ctrl = true); assertTrue(app.pc.searching)
            // Under it nothing hears the keys: they are for the writing.
            assertFalse(key(Key.Spacebar)); assertFalse(key(Key.A, ctrl = true))
            key(Key.Escape); assertFalse(app.pc.searching)
            click(720, 23); frames(4); assertTrue(app.pc.searching)
            click(200, 700); frames(4); assertFalse(app.pc.searching)
        }
    }

    @Test
    fun aPlaylistLosesASongAndGetsAnother() {
        val app = newApp()
        app.open(Route.Playlist("pl2", "Tarde tranquila"))
        shown(app) {
            frames(25)
            click(520, 330); rest()
            val gone = app.pc.table!!.chosen.single()
            assertNotNull(gone.entryId)
            assertTrue(key(Key.Delete)); frames(10)
            assertTrue(asked.any { it.startsWith("DELETE /Playlists/pl2/Items") && "entryIds=${gone.entryId}" in it })
            app.pc.addTo(app.pc.playlists!!.first { it.id == "pl3" }, listOf(gone)); frames(10)
            assertTrue(asked.any { it.startsWith("POST /Playlists/pl3/Items") && "ids=${gone.id}" in it })
        }
    }

    @Test
    fun aBigLibraryIsReadWhole() {
        total = 1_230
        val app = newApp()
        app.open(Route.Library(LibraryTab.SONGS))
        shown(app) { frames(60); assertEquals(1_230, app.pc.songs!!.size); assertFalse(app.pc.songsLoading) }
        assertEquals(3, asked.count { "DateCreated%2CSortName" in it && "limit=500" in it })
    }

    @Test
    fun theQueueLosesSongs() {
        val app = newApp(); val p = app.player!!
        Thread.sleep(200)
        val q = p.state.value.queue
        p.skipTo(2)
        p.remove(setOf(0, 2, 5)); Thread.sleep(200)
        // The one playing stays, wherever it is.
        assertEquals(q[2].id, p.state.value.current!!.id); assertEquals(1, p.state.value.index)
        assertEquals(q.filterIndexed { i, _ -> i != 0 && i != 5 }.map { it.id }, p.state.value.queue.map { it.id })
    }

    // -------------------------------------------------------------------------------- Cuentas

    private fun s(id: String, title: String, artist: String = "A", album: String = "B", track: Int = 1, plays: Int = 0, added: String? = null) =
        Song(id, title, listOf(artist), album, "al", 1000, track, 1, null, false, null, added = added, plays = plays)

    @Test
    fun orderFilterAndDates() {
        val l = listOf(s("1", "zeta", plays = 3), s("2", "Ámbar", plays = 9), s("3", "alba", plays = 1))
        fun ids(o: Order?) = ordered(l, o).joinToString("") { it.id }
        assertEquals("321", ids(Order(Col.TITLE, false))); assertEquals("213", ids(Order(Col.PLAYS, true))); assertEquals("123", ids(null))
        // An album the other way round still goes from its first song to its last.
        val a = listOf(s("1", "x", album = "Uno", track = 2), s("2", "y", album = "Uno", track = 1), s("3", "z", album = "Dos"))
        assertEquals("213", ordered(a, Order(Col.ALBUM, true)).joinToString("") { it.id })
        assertEquals(listOf("2"), filtered(l, "ambar a").map { it.id })
        assertEquals(Order(Col.PLAYS, true), nextOrder(null, Col.PLAYS, true)); assertEquals(Order(Col.PLAYS, false), nextOrder(Order(Col.PLAYS, true), Col.PLAYS, true))
        assertNull(nextOrder(Order(Col.PLAYS, false), Col.PLAYS, true)); assertEquals(Order(Col.PLAYS, true), nextOrder(Order(Col.PLAYS, false), Col.PLAYS, false))
        assertEquals(Order(Col.ADDED, true), Order.of("ADDED-")); assertNull(Order.of("x"))
        assertEquals(listOf("1", "2", "1#2"), rowKeys(listOf(l[0], l[1], l[0])))
        val e = l[0].copy(entryId = "e"); assertEquals(listOf("e", "e#2"), rowKeys(listOf(e, e)))
        val today = LocalDate.of(2026, 12, 29)
        assertEquals("Hoy", dayText("2026-12-29", today)); assertEquals("Ayer", dayText("2026-12-28", today)); assertEquals("26 dic", dayText("2026-12-26", today)); assertEquals("4 oct 2025", dayText("2025-10-04", today)); assertEquals("", dayText(null, today))
        assertEquals("a", movedKey(listOf("a", "b", "c"), listOf("b", "c", "a"))); assertEquals("c", movedKey(listOf("a", "b", "c"), listOf("c", "a", "b"))); assertNull(movedKey(listOf("a"), listOf("a")))
    }

    // -------------------------------------------------------------------------------- Piezas

    private class FakeEngine : Engine {
        override var listener: (Engine.Event) -> Unit = {}
        private var count = 0
        override fun load(url: String, replace: Boolean) { count = if (replace) 1 else count + 1 }
        override fun removeFromPlaylist(index: Int) { count-- }
        override fun playlistCount() = count
        @Volatile var pos: Int? = null
        override fun playlistPos() = pos
        override fun setPause(paused: Boolean) {}
        override fun seek(seconds: Double) { listener(Engine.Event.Time(seconds)) }
        override fun setVolume(percent: Int) {}
        override fun setHeaders(headers: List<String>) {}
        override fun stop() {}
        override fun close() {}
        @Volatile var device: String? = null
        @Volatile var there = emptyList<Engine.Output>()
        /** Plugged in or out, as mpv says it. */
        fun now(vararg l: Engine.Output) { there = l.toList(); listener(Engine.Event.Outputs(there)) }
        override fun outputs() = there
        override fun setOption(name: String, value: String) { if (name == "audio-device") device = value }
    }

    private fun json(body: String) = MockResponse().setBody(body).setHeader("Content-Type", "application/json")
    private fun items(list: List<String>) = """{"Items":[${list.joinToString(",")}],"TotalRecordCount":${list.size}}"""

    private fun cover(path: String): ByteArray {
        val n = Regex("tag=k(\\d+)").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        real.firstOrNull { it.nameWithoutExtension == albums[n % albums.size].file }?.let { return it.readBytes() }
        val hues = listOf(0.04f, 0.6f, 0.92f, 0.08f, 0.8f, 0.12f, 0.45f, 0.7f, 0.3f, 0.55f)
        val img = BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.paint = GradientPaint(0f, 0f, Color.getHSBColor(hues[n % 10], 0.75f, 0.85f), 256f, 256f, Color.getHSBColor(hues[n % 10] + 0.08f, 0.8f, 0.35f))
        g.fillRect(0, 0, 256, 256); g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }
}
