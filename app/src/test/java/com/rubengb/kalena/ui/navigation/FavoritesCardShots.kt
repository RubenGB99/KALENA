package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.rubengb.kalena.data.repository.ExploreItem
import com.rubengb.kalena.data.repository.ExplorePage
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.material.MaterialShots
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * «Favoritas» (3.14.5): its page opens out of its card in Biblioteca and goes back into it, as a
 * playlist's. Its white heart is found in every frame: always one, no jumps; nothing blinks.
 */
open class FavoritesCardShots : MaterialShots() {
    private val list = List(12) { song("Canción $it", "Artista").copy(id = "f$it") }
    private val home = Color(0xFF101010)

    private fun heartBox(): android.graphics.Rect? {
        compose.onRoot().captureToImage().asAndroidBitmap().recycle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var maxX = -1; var maxY = -1
        // White with the drawing's violet or pink a little to its left (a text's ground is dark).
        for (y in 0 until bmp.height step 2) {
            var run = 0
            for (x in 0 until bmp.width step 2) {
                val c = bmp.getPixel(x, y)
                if ((c shr 16) and 0xFF > 236 && (c shr 8) and 0xFF > 236 && c and 0xFF > 236) run++ else {
                    if (run in 5..400) {
                        val o = bmp.getPixel((x - run * 2 - 8).coerceAtLeast(0), y); val r = (o shr 16) and 0xFF; val g = (o shr 8) and 0xFF; val b = o and 0xFF
                        if (b > g + 24 && r > g + 14) { minX = minOf(minX, x - run * 2); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y) }
                    }
                    run = 0
                }
            }
        }
        bmp.recycle()
        return if (maxX < 0) null else android.graphics.Rect(minX, minY, maxX + 4, maxY + 4)
    }

    /** Down its list, to another page and back: the list is where it was (review of 3.14.5). */
    @Test fun keepsItsPlace() {
        fakeServerCovers()
        val songs = List(60) { song("Canción $it", "Artista").copy(id = "f$it") }
        var nav: NavHostController? = null
        setMaterial(0xFF3D7F7E.toInt()) {
            val n = rememberNavController().also { nav = it }
            val navigator = remember(n) { AppNavigator(n) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides (if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT)) {
                NavHost(n, startDestination = FavoriteSongsRoute) {
                    composable<FavoriteSongsRoute> {
                        val vm: com.rubengb.kalena.ui.material.FavoritesViewModel = androidx.lifecycle.viewmodel.compose.viewModel { com.rubengb.kalena.ui.material.FavoritesViewModel { kotlinx.coroutines.delay(200); songs } }
                        androidx.compose.runtime.LaunchedEffect(vm) { vm.load() }
                        com.rubengb.kalena.ui.material.FavoritesContent(vm.songs, vm.failed, PaddingValues()) {}
                    }
                    composable<SearchRoute> { Box(Modifier.fillMaxSize()) }
                }
            }
        }
        fun wait() = repeat(12) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        wait()
        compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToIndex(30); wait()
        fun top() = (0 until 60).first { compose.onAllNodes(androidx.compose.ui.test.hasText("Canción $it")).fetchSemanticsNodes().isNotEmpty() }
        val before = top(); assertTrue("scrolled: $before", before > 15)
        compose.runOnIdle { nav!!.navigate(SearchRoute) }; wait()
        compose.runOnIdle { nav!!.popBackStack() }; wait()
        org.junit.Assert.assertEquals("the same song at the top", before, top())
    }

    @Test fun opensOutOfItsCardAndGoesBack() {
        tapFreshMs = 60_000L
        fakeServerCovers()
        var nav: NavHostController? = null
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val n = rememberNavController().also { nav = it }
            val transform = remember { CardTransform() }
            val navigator = remember(n) { AppNavigator(n) {} }
            val popEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = { EnterTransition.None }
            val popExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
                if (transform.backIntoCard(initialState, targetState)) ExitTransition.None else fadeOut()
            }
            CompositionLocalProvider(LocalArtSpots provides transform, LocalNavigator provides navigator, LocalLayoutClass provides (if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT)) {
                NavHost(
                    n, startDestination = SearchRoute, modifier = Modifier.cardTaps(transform),
                    enterTransition = { transform.opensFromCard(initialState, targetState); EnterTransition.None },
                    exitTransition = { fadeOut(tween(CARD_OPEN_MS), targetAlpha = 1f) },
                    popEnterTransition = popEnter, popExitTransition = popExit,
                ) {
                    composable<SearchRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            Box(Modifier.fillMaxSize().background(home)) {
                                Box(Modifier.offset(x = 40.dp, y = 320.dp)) { com.rubengb.kalena.ui.material.FavoritesCover(
                                    Modifier.size(if (tablet) 200.dp else 160.dp).clickable { navigator.openFavoriteSongs() }.semantics { contentDescription = "Favoritas" }, RoundedCornerShape(20.dp)) }
                            }
                        }
                    }
                    composable<FavoriteSongsRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            CardPage(entry, n, transform) {
                                Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface)) {
                                    com.rubengb.kalena.ui.material.FavoritesContent(list, null, PaddingValues()) {}
                                }
                            }
                        }
                    }
                }
            }
        }
        repeat(10) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(50) }
        repeat(15) { compose.mainClock.advanceTimeBy(100) }
        val rest = heartBox()!!
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Favoritas")).performClick()

        fun record(name: String, frames: Int): List<android.graphics.Rect?> {
            val audit = com.rubengb.kalena.ui.FrameAudit(24)
            val boxes = ArrayList<android.graphics.Rect?>()
            for (i in 0 until frames) {
                compose.mainClock.advanceTimeBy(16)
                boxes += heartBox()
                compose.onRoot().captureToImage().asAndroidBitmap().let { audit.add(it); it.recycle() }
                if (System.getProperty("shots") != null && i % 4 == 0) shot("%s_%03d".format(name, i))
                if (i % 20 == 0) System.gc()
            }
            val blinks = audit.blinks()
            assertTrue("$name: blinks: $blinks", blinks.isEmpty())
            return boxes
        }
        val opening = record("favoritas_abre", 44).drop(1)
        assertTrue("opening: the picture is there all the way: ${opening.withIndex().filter { it.value == null }.map { it.index }}", opening.all { it != null })
        val w = compose.onRoot().captureToImage().width
        for (k in 1 until opening.size) {
            val a = opening[k - 1]!!; val b = opening[k]!!
            val move = kotlin.math.hypot((b.exactCenterX() - a.exactCenterX()).toDouble(), (b.exactCenterY() - a.exactCenterY()).toDouble())
            assertTrue("opening: jump at frame $k: $a → $b", move < 0.12 * w)
        }
        compose.runOnIdle { nav!!.popBackStack() }
        val closing = record("favoritas_cierra", 40)
        assertTrue("closing: the picture is there all the way: ${closing.withIndex().filter { it.value == null }.map { it.index }}", closing.all { it != null })
        // Landed on its card, the same it was.
        val end = closing.last()!!
        assertTrue("lands on its card: $rest → $end", kotlin.math.abs(end.exactCenterX() - rest.exactCenterX()) < 6 && kotlin.math.abs(end.exactCenterY() - rest.exactCenterY()) < 6 && kotlin.math.abs(end.width() - rest.width()) < 8)
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class FavoritesCardTabletShots : FavoritesCardShots() {
    override val tablet = true
}
