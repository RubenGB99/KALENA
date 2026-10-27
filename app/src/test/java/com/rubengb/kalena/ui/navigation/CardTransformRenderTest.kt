package com.rubengb.kalena.ui.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.theme.KalenaShapes
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The album / artist / playlist page opening out of its card and going back into it (CardPage),
 * frame by frame (16 ms), with the same transitions as the app's NavHost: tapping, the back button
 * and the predictive back gesture (cancelled halfway and completed). The frames go to
 * app/build/card-frames and are measured by tools/medir_tarjeta.py. Only with KALENA_RENDER set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
open class CardTransformRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private lateinit var nav: NavHostController

    @Composable
    private fun Harness() {
        nav = rememberNavController()
        val transform = remember { CardTransform() }
        fun fromCard(i: androidx.navigation.NavBackStackEntry, t: androidx.navigation.NavBackStackEntry) = transform.opensFromCard(i, t)
        fun intoCard(l: androidx.navigation.NavBackStackEntry, b: androidx.navigation.NavBackStackEntry) = transform.origins[l.id]?.fromEntry == b.id
        CompositionLocalProvider(LocalArtSpots provides transform) {
            NavHost(
                navController = nav,
                startDestination = HomeRoute,
                modifier = Modifier.background(Color.Black).cardTaps(transform),
                enterTransition = { if (fromCard(initialState, targetState)) EnterTransition.None else fadeIn() },
                exitTransition = { if (fromCard(initialState, targetState)) fadeOut(tween(CARD_OPEN_MS), targetAlpha = CARD_UNDER_ALPHA) else fadeOut() },
                popEnterTransition = { if (intoCard(initialState, targetState)) fadeIn(tween(CARD_CLOSE_MS), initialAlpha = CARD_UNDER_ALPHA) else fadeIn() },
                popExitTransition = { if (intoCard(initialState, targetState)) ExitTransition.None else fadeOut() },
                // As the app's NavHost: the gesture plays the same going back.
                predictivePopEnterTransition = { _ -> if (intoCard(initialState, targetState)) fadeIn(tween(CARD_CLOSE_MS), initialAlpha = CARD_UNDER_ALPHA) else fadeIn() },
                predictivePopExitTransition = { _ -> if (intoCard(initialState, targetState)) ExitTransition.None else fadeOut() },
            ) {
                composable<HomeRoute> { entry ->
                    CompositionLocalProvider(LocalEntryId provides entry.id) {
                        Box(Modifier.fillMaxSize().background(HOME)) {
                            Box(
                                Modifier
                                    .offset(40.dp, 300.dp)
                                    .size(160.dp)
                                    .artSpot(ArtworkRef("album1", "t"), null, ArtSize.MEDIUM, KalenaShapes.art)
                                    .background(CARD)
                                    .testTag("card")
                                    .clickable { nav.navigate(AlbumRoute("album1")) },
                            )
                            // A chip as Inicio's on a tablet: a small cover at its start, 300 dp wide.
                            androidx.compose.foundation.layout.Row(
                                Modifier
                                    .offset(20.dp, 40.dp)
                                    .size(300.dp, 48.dp)
                                    .background(Color.DarkGray)
                                    .testTag("chip")
                                    .clickable { nav.navigate(AlbumRoute("album2")) },
                            ) {
                                Box(
                                    Modifier
                                        .padding(8.dp)
                                        .size(32.dp)
                                        .artSpot(ArtworkRef("album2", "t"), null, ArtSize.SMALL, KalenaShapes.art)
                                        .background(CARD),
                                )
                            }
                        }
                    }
                }
                composable<AlbumRoute> { entry ->
                    CompositionLocalProvider(LocalEntryId provides entry.id) {
                        CardPage(entry, nav, transform, picture = { Box(Modifier.fillMaxSize().background(CARD)) }) {
                            Column(Modifier.fillMaxSize().background(PAGE)) {
                                // The page's header (a picture as wide as the page), then its list.
                                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(HEADER))
                                repeat(6) { Box(Modifier.padding(16.dp).fillMaxWidth().height(40.dp).background(ROW)) }
                            }
                        }
                    }
                }
            }
        }
    }

    protected open val outDir = "build/card-frames"
    private val out by lazy { File(outDir).apply { mkdirs() } }

    private fun frame(name: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        // Small, to keep it quick: a third of the size (1 px ≈ 1 dp).
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, view.width / 3, view.height / 3, true)
        File(out, "$name.png").outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        // Freed at once: a tablet's frames are large and some 250 of them ran the tests out of memory.
        small.recycle()
        bmp.recycle()
    }

    private fun frames(prefix: String, count: Int) {
        for (i in 0 until count) {
            frame("%s_%03d".format(prefix, i))
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
        }
    }

    @Test fun openAndBack() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles()?.forEach { it.delete() }
        compose.setContent { Harness() }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        frame("home")
        compose.onNodeWithTag("card").performClick()
        frames("open", 34)
        compose.runOnUiThread { nav.popBackStack() }
        frames("close", 30)
        // Open again, then the predictive back gesture: halfway and let go (cancelled), then completed.
        compose.onNodeWithTag("card").performClick()
        frames("reopen", 34)
        val back = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread { back.dispatchOnBackStarted(BackEventCompat(10f, 400f, 0f, BackEventCompat.EDGE_LEFT)) }
        for (i in 1..10) {
            compose.runOnUiThread { back.dispatchOnBackProgressed(BackEventCompat(10f + i * 15f, 400f, i / 20f, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16); compose.waitForIdle()
            frame("gesture_%03d".format(i))
        }
        compose.runOnUiThread { back.dispatchOnBackCancelled() }
        frames("cancel", 30)
        compose.runOnUiThread { back.dispatchOnBackStarted(BackEventCompat(10f, 400f, 0f, BackEventCompat.EDGE_LEFT)) }
        for (i in 1..10) {
            compose.runOnUiThread { back.dispatchOnBackProgressed(BackEventCompat(10f + i * 15f, 400f, i / 20f, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16); compose.waitForIdle()
            frame("gesture2_%03d".format(i))
        }
        compose.runOnUiThread { back.onBackPressed() }
        frames("complete", 30)
        // A chip tapped at its far end, on its name, 250 dp from its cover: it still opens out of it.
        compose.onNodeWithTag("chip").performTouchInput { click(androidx.compose.ui.geometry.Offset(width - 20f, height / 2f)) }
        frames("chip", 34)
        compose.runOnUiThread { nav.popBackStack() }
        frames("chipclose", 30)
        // Once more from the same card, after having gone back with the gesture.
        compose.onNodeWithTag("card").performClick()
        frames("third", 34)
        compose.runOnUiThread { nav.popBackStack() }
        frames("thirdclose", 30)
    }

    companion object {
        val HOME = Color(0xFF606060)
        val CARD = Color(0xFFE00000)
        val PAGE = Color(0xFF103060)
        val HEADER = Color(0xFF0000E0)
        val ROW = Color(0xFF00C000)
    }
}
