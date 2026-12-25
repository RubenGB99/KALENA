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
open class FavoritasIdeasShots : MaterialShots() {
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

    @Test fun ideas() {
        assumeTrue(System.getProperty("shots") != null && dir != null); fakeServerCovers()
        val covers = java.io.File(dir!!).listFiles { f -> f.extension == "png" }!!.map { it.nameWithoutExtension }.sorted().let { all ->
            (listOf("soclosetowhat", "futurenostalgia", "tpwk", "iusedtothink", "justkeepwatching", "thinklater", "soclosedeluxe") + all).distinct().filter { it in all } }.map { real(it) }
        val nine = (covers + covers).take(9)
        var k by mutableIntStateOf(0)
        setMaterial(0xFF8D6E63.toInt()) {
            val n = rememberNavController(); val navigator = remember(n) { AppNavigator(n) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) { key(k) {
                MaterialAlbumPage(title = "Favoritas", who = "Playlist", meta = "148 canciones · 8 h 12 min", cover = null, songs = list.map { it.copy(isFavorite = true) }, onBack = {}, onPlay = {}, onShuffle = {}, onWho = null,
                    menu = emptyList(), contentPadding = PaddingValues(bottom = 140.dp), playlist = true, heart = true, overCover = { m -> FavoritasIdea(k, nine, m) })
            } }
        }
        for (i in 0..2) { compose.runOnIdle { k = i }; settle(); shot("fav_idea$i"); System.gc() }
    }
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class FavoritasIdeasTabletShots : FavoritasIdeasShots() { override val tablet = true }
