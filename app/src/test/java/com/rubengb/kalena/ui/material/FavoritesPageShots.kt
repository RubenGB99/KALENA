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
import androidx.compose.ui.draw.clip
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

/** «Favoritas» (3.14.5): its page, and its hearts going out as it opens. */
open class FavoritesPageShots : MaterialShots() {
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
    private fun settle(n: Int = 15) = repeat(n) { Thread.sleep(50); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }

    private val echoed = mutableStateOf(false)
    @Composable private fun Page() = MaterialPageTheme(null, seed = FAVORITES_SEED) { CompositionLocalProvider(LocalHeartMarks provides false) {
        MaterialAlbumPage(title = "Favoritas", who = "Playlist", meta = "148 canciones · 8 h 12 min", cover = null, songs = list.mapIndexed { i, s -> s.copy(isFavorite = i != 2) }, onBack = {}, onPlay = {}, onShuffle = {}, onWho = null,
            menu = emptyList(), contentPadding = PaddingValues(bottom = 140.dp), playlist = true, heart = true, overCover = { m -> FavoritesArt(m, echoed) })
    } }
    private var shown by mutableStateOf(0)
    /** Its card in Biblioteca, in the grid and in the list, among other playlists. */
    @Composable private fun Cards() {
        val others = listOf("GalaxyFest" to "futurenostalgia", "FavsRadio" to "tpwk", "Entrenar" to "thinklater")
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(20.dp, 56.dp)) {
            @Composable fun cover(k: Int, m: Modifier) { if (k == 0) FavoritesArt(m, moving = false) else Artwork(real(others[k - 1].second), null, m, size = ArtSize.MEDIUM) }
            fun name(k: Int) = if (k == 0) "Favoritas" else others[k - 1].first
            for (r in 0..1) Row(Modifier.padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { for (k in listOf(r * 2, r * 2 + 1)) Column { cover(k, Modifier.size(172.dp).clip(RoundedCornerShape(20.dp))); Text(name(k), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface) } }
            for (k in 0..3) Row(Modifier.padding(top = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { cover(k, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))); Text(name(k), Modifier.padding(start = 14.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
    /** Beside Biblioteca's list, as wide as its panel. */
    @Composable private fun Pane() = CompositionLocalProvider(LocalLibraryPane provides true, LocalPaneRoot provides true) {
        Box(Modifier.width(845.dp).fillMaxHeight()) { MaterialPageTheme(null, seed = FAVORITES_SEED) { FavoritesContent(list, null, PaddingValues(bottom = 100.dp)) {} } }
    }
    private fun scene() {
        fakeServerCovers()
        setMaterial(0xFF8D6E63.toInt()) {
            val n = rememberNavController(); val navigator = remember(n) { AppNavigator(n) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, LocalCoverFollows provides true) {
                when (shown) { 1 -> Page(); 2 -> Cards(); 3 -> Pane() }
            }
        }
    }
    @Test fun page() {
        assumeTrue(System.getProperty("shots") != null && dir != null); scene()
        compose.runOnIdle { shown = 1 }; settle(); shot("favoritas_a$mark")
        compose.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.7f, height * 0.8f)); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * 0.3f)); advanceEventTime(300); up() }
        settle(3); shot("favoritas_b$mark")
        compose.runOnIdle { shown = 2 }; settle(); shot("favoritas_tarjeta$mark")
        if (tablet) { compose.runOnIdle { shown = 3 }; settle(30); shot("favoritas_panel$mark") }
    }
    /** Down until the picture is taken away and back up: the hearts are all there, not going out again (review of 3.14.5). */
    @Test fun echoesOnlyOnce() {
        assumeTrue(System.getProperty("shots") != null && dir != null); compose.mainClock.autoAdvance = false; scene(); settle(4)
        compose.runOnIdle { shown = 1 }; settle(20)
        fun picture(): Int { compose.onRoot().captureToImage().asAndroidBitmap().recycle(); val b = compose.onRoot().captureToImage().asAndroidBitmap(); val c = b.getPixel((b.width * 0.12f).toInt(), (b.width * 0.22f).toInt()); b.recycle(); return c }
        val before = picture()
        fun drag(by: Float) { compose.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.7f, height * (if (by < 0) 0.85f else 0.3f))); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, height * by / 10)); advanceEventTime(16) }; advanceEventTime(300); up() }; compose.mainClock.advanceTimeBy(32) }
        drag(-0.6f); settle(2); org.junit.Assert.assertNotEquals("scrolled down", before, picture()); drag(0.65f); drag(0.65f)
        org.junit.Assert.assertEquals("the same picture at once", before, picture())
    }

    @Test fun echoes() {
        assumeTrue(System.getProperty("shots") != null && dir != null); compose.mainClock.autoAdvance = false; scene(); settle(4)
        compose.runOnIdle { shown = 1 }
        for (i in 0..80) {
            compose.mainClock.advanceTimeBy(16)
            compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            val b = compose.onRoot().captureToImage().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            java.io.File(out, "ecos${if (tablet) "_tab" else ""}_%02d.jpg".format(i)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle(); if (i % 10 == 0) System.gc()
        }
    }
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class FavoritesPageTabletShots : FavoritesPageShots() { override val tablet = true }
class FavoritesPageLightShots : FavoritesPageShots() { override val lightTheme = true; override val mark = "_cl" }
