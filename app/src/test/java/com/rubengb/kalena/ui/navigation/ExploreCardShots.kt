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

/**
 * Buscar's genres (Rubén, 22-dic: «animaciones correspondientes para que no sea muy tosco al
 * entrar o salir»): the genre's page opens out of its card and goes back into it, as an album's.
 * A green cover is found in every frame: always there, never two, no jumps; nothing blinks.
 */
open class ExploreCardShots : MaterialShots() {
    private val home = Color(0xFF1C2638)

    private fun greenCover(): ArtworkRef {
        val f = java.io.File(out, "covers/zz_green.png").also { it.parentFile!!.mkdirs() }
        val b = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        b.eraseColor(android.graphics.Color.rgb(0, 230, 118))
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return ArtworkRef("zz_green", "t")
    }

    private fun greenBox(): android.graphics.Rect? {
        compose.onRoot().captureToImage().asAndroidBitmap().recycle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var maxX = -1; var maxY = -1
        // Rows with a real stretch of the picture (8 samples or more): a button's anti-aliased edge
        // or an icon's tint never makes one.
        for (y in 0 until bmp.height step 4) {
            var n = 0; var x0 = Int.MAX_VALUE; var x1 = -1
            for (x in 0 until bmp.width step 4) {
                val c = bmp.getPixel(x, y); val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                if (g > 170 && r < 90 && b in 60..170) { n++; x0 = minOf(x0, x); x1 = maxOf(x1, x) }
            }
            if (n >= 8) { minX = minOf(minX, x0); maxX = maxOf(maxX, x1); minY = minOf(minY, y); maxY = maxOf(maxY, y) }
        }
        bmp.recycle()
        return if (maxX < 0) null else android.graphics.Rect(minX, minY, maxX + 4, maxY + 4)
    }

    @Test fun genreOpensOutOfItsCardAndGoesBack() = there("genre")
    /** A decade: the whole card, its four covers, grows onto the four of the header (3.14.5). */
    @Test fun decadeOpensOutOfItsCardAndGoesBack() = there("decade")

    private fun there(kind: String) {
        tapFreshMs = 60_000L
        fakeServerCovers()
        val green = greenCover()
        val item = ExploreItem(kind, "g1", "Pop", listOf(green, art("e2", 200f), art("e3", 300f), art("e4", 40f)), 412)
        val page = ExplorePage(listOf(song("Shameless", "Camila Cabello"), song("Levitating", "Dua Lipa")), emptyList(), emptyList(), 412)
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
                                // Buscar's real genre card, with its entrance once (as the screens: back from the
                                // page it must already be there, still, for the picture to land on).
                                var explored by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                                androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(1000); explored = true }
                                Box(Modifier.offset(y = 300.dp)) {
                                    com.rubengb.kalena.ui.material.SearchExplore(if (tablet) 4 else 2, if (kind == "genre") listOf(item) else emptyList(), if (kind == "decade") listOf(item) else emptyList(),
                                        onExplore = { n.navigate(ExploreRoute(kind, "g1", "Pop")) }, animate = !explored)
                                }
                            }
                        }
                    }
                    composable<ExploreRoute> { entry ->
                        entry.toRoute<ExploreRoute>()
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            CardPage(entry, n, transform) {
                                Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface)) {
                                    com.rubengb.kalena.ui.material.ExplorePageContent(item, page, PaddingValues())
                                }
                            }
                        }
                    }
                }
            }
        }
        repeat(10) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(50) }
        repeat(15) { compose.mainClock.advanceTimeBy(100) }
        compose.onNode(androidx.compose.ui.test.hasContentDescription(if (kind == "genre") "Género Pop" else "Década: Pop")).performClick()

        fun record(name: String, frames: Int): List<android.graphics.Rect?> {
            val audit = com.rubengb.kalena.ui.FrameAudit(24)
            val boxes = ArrayList<android.graphics.Rect?>()
            for (i in 0 until frames) {
                compose.mainClock.advanceTimeBy(16)
                boxes += greenBox()
                compose.onRoot().captureToImage().asAndroidBitmap().let { audit.add(it); it.recycle() }
                if (System.getProperty("shots") != null && i % 4 == 0) shot("%s_%03d".format(name, i))
                if (i % 20 == 0) System.gc()
            }
            val blinks = audit.blinks()
            assertTrue("$name: blinks: $blinks", blinks.isEmpty())
            return boxes
        }
        val opening = record("explore_${kind}_open", 44).drop(1)
        // (A decade's covers are darkened under its name, not that green, until its page opens: nothing blinks, and that is looked for above.)
        if (kind == "decade") { compose.runOnIdle { nav!!.popBackStack() }; record("explore_${kind}_close", 40); return }
        assertTrue("opening: the picture is there all the way: ${opening.withIndex().filter { it.value == null }.map { it.index }}", opening.all { it != null })
        val w = compose.onRoot().captureToImage().width
        for (k in 1 until opening.size) {
            val a = opening[k - 1]!!; val b = opening[k]!!
            val move = kotlin.math.hypot((b.exactCenterX() - a.exactCenterX()).toDouble(), (b.exactCenterY() - a.exactCenterY()).toDouble())
            assertTrue("opening: jump at frame $k: $a → $b", move < 0.12 * w)
        }
        compose.runOnIdle { nav!!.popBackStack() }
        val closing = record("explore_${kind}_close", 40)
        assertTrue("closing: the picture is there all the way: ${closing.withIndex().filter { it.value == null }.map { it.index }}", closing.all { it != null })
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ExploreCardTabletShots : ExploreCardShots() {
    override val tablet = true
}
