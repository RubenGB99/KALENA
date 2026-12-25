package com.rubengb.kalena.ui.material

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The new pages of a playlist and an artist (3.14.0), still and opening out of their cards. */
open class ListPageShots : MaterialShots() {
    protected open val mark = ""
    protected open val band = false
    private val dir = System.getenv("KALENA_REAL_COVERS")
    private fun real(name: String): ArtworkRef {
        val f = java.io.File(out, "covers/zz_$name.png").also { it.parentFile!!.mkdirs() }
        java.io.File(dir!!, "$name.png").copyTo(f, overwrite = true)
        return ArtworkRef("zz_$name", "t")
    }
    private fun line(i: Int, t: String, w: String, s: Int, c: String) = song(t, w).copy(id = "s$i", durationMs = s * 1000L, artwork = real(c), isFavorite = i == 1)
    private val list by lazy { listOf(line(0, "Levitating", "Dua Lipa", 203, "futurenostalgia"), line(1, "Sports car", "Tate McRae", 165, "soclosetowhat"), line(2, "Watermelon Sugar", "Harry Styles", 174, "tpwk"), line(3, "she's all i wanna be", "Tate McRae", 206, "iusedtothink"), line(4, "Just Keep Watching", "Tate McRae", 142, "justkeepwatching"), line(5, "Don't Start Now", "Dua Lipa", 183, "futurenostalgia"), line(6, "greedy", "Tate McRae", 131, "thinklater"), line(7, "Adore You", "Harry Styles", 207, "tpwk"), line(8, "Physical", "Dua Lipa", 193, "futurenostalgia"), line(9, "TIT FOR TAT", "Tate McRae", 182, "soclosedeluxe")) }
    /** A drawn landscape standing in for Apple's wide picture (as big as those measured). */
    private fun wide(): String {
        val f = java.io.File(out, "covers/ancha.jpg")
        if (!f.exists()) {
            val b = android.graphics.Bitmap.createBitmap(2560, 1440, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 1440f, intArrayOf(0xFF2B3A67.toInt(), 0xFFE07A5F.toInt(), 0xFF3D2C3A.toInt()), null, android.graphics.Shader.TileMode.CLAMP); c.drawPaint(p); p.shader = null
            p.color = 0xFFF4D6A0.toInt(); c.drawCircle(1750f, 560f, 170f, p)
            for (k in 0..3) { p.color = intArrayOf(0xFF6B4A5E.toInt(), 0xFF523A50.toInt(), 0xFF3A2B40.toInt(), 0xFF241C2C.toInt())[k]; val path = android.graphics.Path(); path.moveTo(0f, 1440f); for (x in 0..2560 step 20) path.lineTo(x.toFloat(), 760f + k * 130 + (70 - k * 8) * kotlin.math.sin(x / (170f + k * 60) + k * 2f) + 30 * kotlin.math.sin(x / 47f + k)); path.lineTo(2560f, 1440f); c.drawPath(path, p) }
            f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }; b.recycle()
        }
        return android.net.Uri.fromFile(f).toString()
    }
    @Composable private fun Playlist(back: () -> Unit) = MaterialAlbumPage(
        title = "GalaxyFest", who = "Playlist", meta = "61 canciones · 3 h 24 min", cover = real("soclosetowhat"), songs = list, onBack = back, onPlay = {}, onShuffle = {}, onWho = null,
        menu = listOf(MenuEntry("edit", "Renombrar") {}), contentPadding = PaddingValues(bottom = 140.dp), playlist = true, albumId = "p", third = MenuEntry("download", "Descargar") {}, tools = { MaterialSortButton("Mi orden", emptyList()) },
    )
    @Composable private fun Artist(band: Boolean, name: String = "Tate McRae", songs: List<Song> = list.filter { it.artistLine == "Tate McRae" }.let { l -> l + l.mapIndexed { i, x -> x.copy(id = "x$i") } }, back: () -> Unit) {
        val albums = listOf("So Close To What" to "soclosetowhat", "So Close To What (Deluxe)" to "soclosedeluxe", "THINK LATER" to "thinklater", "i used to think i could fly" to "iusedtothink").mapIndexed { i, (t, c) -> com.rubengb.kalena.domain.model.Album("al$i", t, listOf(com.rubengb.kalena.domain.model.ArtistRef("h", name)), 2025 - i, 10, null, real(c), false, null) }
        MaterialArtistPage(
            name = name, photo = real("soclosetowhat"), face = real("soclosetowhat"), topSongs = songs, albums = albums, favorite = true, onBack = back, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {},
            menu = listOf(MenuEntry("push_pin", "Fijar arriba") {}), contentPadding = PaddingValues(bottom = 184.dp), artistId = "zz_soclosetowhat", summary = "3 álbumes · 12 singles y EPs", wide = if (band) wide() else null,
        )
    }
    private fun settle(n: Int = 15) = repeat(n) { Thread.sleep(50); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }

    @Test fun still() {
        assumeTrue(System.getProperty("shots") != null && dir != null); fakeServerCovers()
        var k by mutableIntStateOf(0)
        setMaterial(0xFF8D6E63.toInt()) {
            val n = rememberNavController(); val navigator = remember(n) { AppNavigator(n) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                key(k) { when (k) { 0 -> Playlist {}; 1 -> Artist(false) {}; 2 -> Artist(true) {}; else -> Artist(false, "CA7RIEL & Paco Amoroso") {} } }
            }
        }
        for (i in 0..3) {
            compose.runOnIdle { k = i }; settle(); shot("nueva_${i}a$mark")
            compose.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.7f, height * 0.8f)); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * (if (k == 0) 0.17f else 0.4f))); advanceEventTime(300); up() }
            settle(3); shot("nueva_${i}b$mark"); System.gc()
        }
    }

    @Test fun flightPlaylist() = fly(false)
    @Test fun flightArtist() = fly(true)
    private fun fly(moving: Boolean) {
        assumeTrue(System.getProperty("shots") != null && dir != null)
        fakeServerCovers()
        val covers = listOf("thinklater", "soclosetowhat", "futurenostalgia", "tpwk", "iusedtothink", "justkeepwatching", "soclosedeluxe", "thinklater").map { real(it) }
        val titles = listOf("THINK LATER", "So Close To What", "Future Nostalgia", "Fine Line", "i used to think i could fly", "F1 The Album", "So Close To What (Deluxe)", "THINK LATER")
        var dispatcher: OnBackPressedDispatcher? = null; var nav: NavHostController? = null
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) {
            dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            val n = rememberNavController(); nav = n
            val transform = remember { CardTransform() }; val navigator = remember(n) { AppNavigator(n) {} }
            val exit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = { if (transform.backIntoCard(initialState, targetState)) ExitTransition.None else fadeOut() }
            CompositionLocalProvider(LocalArtSpots provides transform, LocalNavigator provides navigator, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                NavHost(n, HomeRoute, Modifier.cardTaps(transform),
                    enterTransition = { transform.opensFromCard(initialState, targetState); EnterTransition.None }, exitTransition = { fadeOut(tween(CARD_OPEN_MS), targetAlpha = 1f) },
                    popEnterTransition = { EnterTransition.None }, popExitTransition = exit, predictivePopEnterTransition = { _ -> EnterTransition.None }, predictivePopExitTransition = { _ -> exit() },
                ) {
                    composable<HomeRoute> { e -> CompositionLocalProvider(LocalEntryId provides e.id) {
                        val cols = if (tablet) 5 else 2; val side = if (tablet) 220 else 170
                        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(20.dp, 56.dp)) {
                            Text("Álbumes", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
                            covers.indices.chunked(cols).forEach { row -> Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { row.forEach { i ->
                                Column(Modifier.width(side.dp).clickable { n.navigate(if (moving) ArtistRoute(covers[i].itemId) else PlaylistRoute(covers[i].itemId)) }) {
                                    Artwork(covers[i], null, Modifier.size(side.dp), size = ArtSize.MEDIUM, shape = if (moving) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(16.dp))
                                    Text(titles[i], Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                }
                            } } }
                        }
                    } }
                    composable<PlaylistRoute> { e -> CompositionLocalProvider(LocalEntryId provides e.id) { CardPage(e, n, transform) { Playlist { n.popBackStack() } } } }
                    composable<ArtistRoute> { e -> CompositionLocalProvider(LocalEntryId provides e.id) { CardPage(e, n, transform) { Artist(band = tablet && band) { n.popBackStack() } } } }
                }
            }
        }
        settle(10)
        val t = (if (moving) "art" else "pl") + (if (tablet) "_tab" else "") + mark
        fun f(name: String) {
            compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            val b = compose.onRoot().captureToImage().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            java.io.File(out, "vueloreal_${t}_$name.jpg").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle()
        }
        val x = if (tablet) 20 + 220 + 16 + 110 else 20 + 170 + 16 + 85
        f("a_00")
        compose.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(x.dp.toPx(), 240.dp.toPx())); up() }
        for (i in 1..40) { compose.mainClock.advanceTimeBy(16); f("a_%02d".format(i)); if (i % 10 == 0) System.gc() }
        settle(4); f("b_00")
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 900f, 0f, BackEventCompat.EDGE_LEFT)) }
        for (i in 1..24) { compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 30f * i, 900f, i / 36f, BackEventCompat.EDGE_LEFT)) }; compose.mainClock.advanceTimeBy(16); f("c_%02d".format(i)); if (i % 10 == 0) System.gc() }
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        for (i in 1..36) { compose.mainClock.advanceTimeBy(16); f("d_%02d".format(i)); if (i % 10 == 0) System.gc() }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ListPageTabletShots : ListPageShots() { override val tablet = true }
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ListPageBandShots : ListPageShots() { override val tablet = true; override val band = true; override val mark = "_ancha" }
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class ListPagePortraitShots : ListPageShots() { override val tablet = true; override val mark = "_v" }
class ListPageLightShots : ListPageShots() { override val lightTheme = true; override val mark = "_cl" }
/** A low tablet and very big letters. */
@org.robolectric.annotation.Config(qualifiers = "w960dp-h600dp-land-xhdpi", fontScale = 1.6f)
class ListPageLowShots : ListPageShots() { override val tablet = true; override val mark = "_bajo" }
/** A narrow phone. */
@org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-xhdpi")
class ListPageNarrowShots : ListPageShots() { override val mark = "_360" }
