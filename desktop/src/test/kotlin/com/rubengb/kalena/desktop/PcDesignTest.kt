package com.rubengb.kalena.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.ui.CoverScheme
import com.rubengb.kalena.desktop.ui.pc.*
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Pictures of the PC design to choose from (Rubén, 29-dic). Only with real covers on this machine (KALENA_REAL_COVERS). */
class PcDesignTest {
    private val dir = System.getenv("KALENA_REAL_COVERS")?.let(::File)
    private val cache = HashMap<String, ImageBitmap?>()
    private fun c(f: String) = cache.getOrPut(f) { dir?.let { File(it, "$f.png") }?.takeIf { it.exists() }?.let { org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap() } }
    private fun p(t: String, s: String, f: String, round: Boolean = false) = PItem(t, s, c(f), round)
    private val now by lazy { p("Eyes Closed", "Imagine Dragons", "LOOM") }
    private val seed by lazy { c("LOOM")!!.let { b -> IntArray(b.width * b.height).also { px -> b.readPixels(px) }.let { px -> CoverScheme.seedOf(IntArray(4096) { px[it * (px.size / 4096)] }) } } }
    private val playlists by lazy { listOf(p("Para el coche", "", "OASIS"), p("Pop de ahora", "", "tpwk"), p("Tarde tranquila", "", "soclosedeluxe"), p("Gimnasio", "", "Mercury"), p("Verano", "", "LOOM"), p("Tate McRae", "", "thinklater"), p("Descubrimientos", "", "futurenostalgia"), p("Clásicos de casa", "", "reputation"), p("Bandas sonoras", "", "justkeepwatching"), p("Para dormir", "", "soclosetowhat")) }
    private val songs by lazy { listOf(
        s("Eyes Closed", "Imagine Dragons", "LOOM", "Hoy", 41, "2:50", "LOOM"), s("The Fate of Ophelia", "Taylor Swift", "The Life of a Showgirl", "Ayer", 63, "3:46", "Showgirl"), s("Sports car", "Tate McRae", "So Close To What", "26 dic", 88, "2:45", "soclosetowhat"),
        s("Revolving door", "Tate McRae", "So Close To What", "26 dic", 52, "3:00", "soclosetowhat"), s("Just Keep Watching", "Tate McRae", "F1 The Album", "21 dic", 37, "2:22", "justkeepwatching"), s("Levitating", "Dua Lipa", "Future Nostalgia", "18 dic", 74, "3:23", "futurenostalgia"),
        s("Enemy", "Imagine Dragons, JID", "Mercury", "18 dic", 45, "2:53", "Mercury"), s("Adore You", "Harry Styles", "Fine Line", "12 dic", 29, "3:27", "tpwk"), s("Delicate", "Taylor Swift", "reputation", "12 dic", 58, "3:52", "reputation"),
        s("LA CANCIÓN", "J Balvin, Bad Bunny", "OASIS", "9 dic", 33, "4:02", "OASIS"), s("greedy", "Tate McRae", "THINK LATER", "2 dic", 96, "2:11", "thinklater"), s("Watermelon Sugar", "Harry Styles", "Fine Line", "2 dic", 40, "2:54", "tpwk"),
        s("Bones", "Imagine Dragons", "Mercury", "28 nov", 22, "2:45", "Mercury"), s("Don't Start Now", "Dua Lipa", "Future Nostalgia", "28 nov", 67, "3:03", "futurenostalgia"), s("Getaway Car", "Taylor Swift", "reputation", "20 nov", 49, "3:53", "reputation"), s("Take Me to the Beach", "Imagine Dragons", "LOOM", "14 nov", 18, "2:43", "LOOM")) }
    private fun s(t: String, a: String, al: String, d: String, n: Int, l: String, f: String) = PSong(t, a, al, d, n, l, c(f))
    private val quick by lazy { listOf(p("reputation", "", "reputation"), p("Para el coche", "", "OASIS"), p("Tate McRae", "", "thinklater", true), p("Fine Line", "", "tpwk"), p("Dua Lipa", "", "futurenostalgia", true), p("Mercury", "", "Mercury"), p("Showgirl", "", "Showgirl"), p("LOOM", "", "LOOM")) }
    private val made by lazy { listOf(p("Mezcla de Taylor Swift", "Con Dua Lipa y Tate McRae", "Showgirl"), p("Mezcla de Imagine Dragons", "Con Harry Styles", "Mercury"), p("Descubre", "50 sin escuchar", "tpwk"), p("Mezcla de Tate McRae", "Con Taylor Swift", "soclosetowhat"), p("Urbano latino", "Tu estilo", "OASIS"), p("Pop", "Tu estilo", "futurenostalgia")) }
    private val fresh by lazy { listOf(p("LOOM", "Imagine Dragons", "LOOM"), p("The Life of a Showgirl", "Taylor Swift", "Showgirl"), p("F1 The Album", "Varios artistas", "justkeepwatching"), p("So Close To What", "Tate McRae", "soclosedeluxe"), p("reputation", "Taylor Swift", "reputation"), p("THINK LATER", "Tate McRae", "thinklater")) }
    private val next by lazy { songs.drop(1).take(11).map { PItem(it.title, it.artist, it.img) } }
    // Invented words: no real song's lyrics in the repository.
    private val words = listOf("Una línea que ya ha pasado", "y otra que se acaba de cantar", "Esta es la que suena ahora", "la siguiente espera su turno", "y detrás viene otra más", "hasta que llega el estribillo", "que ocupa dos líneas cuando es larga de verdad")

    private fun shot(name: String, w: Int = 1440, h: Int = 900, d: Float = 1.5f, content: @Composable () -> Unit) {
        val scene = ImageComposeScene((w * d).toInt(), (h * d).toInt(), Density(d)) { PcTheme(seed, content) }
        repeat(3) { scene.render(it * 50_000_000L) }
        File("build/screens").mkdirs(); File("build/screens/pc_$name.png").writeBytes(scene.render(200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }

    @Test fun pictures() {
        assumeTrue(dir != null)
        val queue: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = { PcQueue(now, next) }
        shot("inicio") { PcWindow("Inicio", playlists, now, panel = queue, panelTab = "Cola") { PcHome(quick, made, next.take(6), fresh, cards = 5) } }
        shot("canciones") { PcWindow("Canciones", playlists, now, over = { PcMenu(Modifier.offset(560.dp, 330.dp)) }) { PcSongs(songs, setOf(3, 4, 5), 0) } }
        shot("artistas") { PcWindow("Artistas", playlists, now) { PcArtists(listOf(p("Aitana", "4 álbumes", "Showgirl"), p("Bad Bunny", "7 álbumes", "OASIS"), p("Dua Lipa", "3 álbumes", "futurenostalgia"), p("Harry Styles", "3 álbumes", "tpwk"), p("Imagine Dragons", "8 álbumes", "Mercury"), p("Tate McRae", "4 álbumes", "thinklater"), p("Taylor Swift", "12 álbumes", "reputation")).drop(1), 4,
            listOf(p("So Close To What", "2025", "soclosetowhat"), p("Deluxe", "2025", "soclosedeluxe"), p("THINK LATER", "2023", "thinklater"), p("i used to think…", "2022", "iusedtothink")), 0,
            listOf("Miss possessive", "2 hands", "Sports car", "Revolving door", "Purple lace bra", "Dear god", "Bloodonmyhands", "Signs", "Greenlight").mapIndexed { i, t -> s(t, "Tate McRae", "", "", 88 - i * 7, "2:${20 + i * 4}", "soclosetowhat") }) } }
        shot("album") { PcWindow("Álbumes", playlists, now, panel = { PcLyrics(words, 2) }, panelTab = "Letra") { PcAlbum(p("LOOM", "Imagine Dragons", "LOOM"), "2024 · 10 canciones · 31 min",
            listOf("Wake Up", "Nice to Meet You", "Eyes Closed", "Take Me to the Beach", "In Your Corner", "Gods Don't Pray", "Don't Forget Me", "Kid", "Fire in These Hills").mapIndexed { i, t -> s(t, "Imagine Dragons", "", "", 41 - i * 3, "2:${43 + i}", "LOOM") }, 2) } }
        shot("buscar") { PcWindow("Inicio", playlists, now, panel = queue, panelTab = "Cola", over = { PcSearch("tay", listOf("Mejor resultado" to listOf(p("Taylor Swift", "Artista", "reputation", true)), "Canciones" to listOf(p("The Fate of Ophelia", "Taylor Swift", "Showgirl"), p("Delicate", "Taylor Swift", "reputation"), p("Getaway Car", "Taylor Swift", "reputation")), "Álbumes" to listOf(p("The Life of a Showgirl", "Taylor Swift · 2025", "Showgirl"), p("reputation", "Taylor Swift · 2017", "reputation")))) }) { PcHome(quick, made, next.take(6), fresh, cards = 5) } }
        shot("completo") { PcFull(now, "LOOM", words.drop(1), 1) }
        shot("pequena", 1000, 640) { PcWindow("Inicio", playlists, now, narrow = true) { PcHome(quick, made, next.take(6), fresh, cards = 5) } }
        shot("mini", 340, 128, 2f) { PcMini(now) }
    }
}
