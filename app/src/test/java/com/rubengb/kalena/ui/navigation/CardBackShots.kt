package com.rubengb.kalena.ui.navigation

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.material.MaterialShots
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The back gesture on a page opened out of a card (Rubén's video of 4-nov: the album vanished at
 * once as the gesture began and came back at once when it was cancelled). The same NavHost
 * transitions as the app for that case, the real [CardPage]; the share of the album's colour on
 * screen is measured at every step of the finger.
 */
class CardBackShots : MaterialShots() {
    private val albumColor = Color(0xFF1565C0)

    /** How wide the page is now, as a share of the screen: the box of everything that is not Inicio's background. */
    private fun albumShare(): Float {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        var minX = bmp.width; var maxX = -1
        for (y in 0 until bmp.height step 6) for (x in 0 until bmp.width step 3) {
            val c = bmp.getPixel(x, y)
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            if (kotlin.math.abs(r - 0x2A) + kotlin.math.abs(g - 0x20) + kotlin.math.abs(b - 0x20) > 30) { if (x < minX) minX = x; if (x > maxX) maxX = x }
        }
        return if (maxX < 0) 0f else (maxX - minX + 1).toFloat() / bmp.width
    }

    @Test fun gestureIntoCard() {
        var dispatcher: OnBackPressedDispatcher? = null
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            val nav = rememberNavController()
            val transform = remember { CardTransform() }
            fun intoCard(l: androidx.navigation.NavBackStackEntry, b: androidx.navigation.NavBackStackEntry) = transform.origins[l.id]?.fromEntry == b.id
            val popEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = { EnterTransition.None }
            val popExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
                if (intoCard(initialState, targetState)) ExitTransition.None else fadeOut()
            }
            CompositionLocalProvider(LocalArtSpots provides transform) {
                NavHost(
                    nav, startDestination = HomeRoute, modifier = Modifier.cardTaps(transform),
                    enterTransition = { if (transform.opensFromCard(initialState, targetState)) EnterTransition.None else EnterTransition.None },
                    exitTransition = { fadeOut(tween(CARD_OPEN_MS), targetAlpha = 1f) },
                    popEnterTransition = popEnter, popExitTransition = popExit,
                    predictivePopEnterTransition = { _ -> popEnter() },
                    predictivePopExitTransition = { _ -> popExit() },
                ) {
                    composable<HomeRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            Box(Modifier.fillMaxSize().background(Color(0xFF2A2020))) {
                                Box(
                                    Modifier.offset(200.dp, 60.dp).size(56.dp)
                                        .artSpot(ArtworkRef("al1", null), null, ArtSize.SMALL, RoundedCornerShape(8.dp))
                                        .background(Color(0xFFE0A030)).clickable { nav.navigate(AlbumRoute("al1")) },
                                )
                            }
                        }
                    }
                    composable<AlbumRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            CardPage(entry, nav, transform) { Box(Modifier.fillMaxSize().background(albumColor)) }
                        }
                    }
                }
            }
        }
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        // A tap on the card (its spot records the finger), as in the app.
        compose.onRoot().let { root ->
            root.performTouchInput { down(androidx.compose.ui.geometry.Offset(228.dp.toPx(), 88.dp.toPx())); up() }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        val open = albumShare()
        println("open: $open")
        shot("cardback_open")
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        // The finger moves a little every frame (16 ms), as on the phone: 2 % of the way each.
        val shares = mutableListOf<Float>()
        for (k in 0..45) {
            val p = k * 0.02f
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16)
            val s = albumShare()
            shares += s
            println("p=%.2f album=%.3f".format(p, s))
            if (k % 5 == 0) shot("cardback_%02d".format(k * 2))
        }
        compose.runOnIdle { dispatcher!!.dispatchOnBackCancelled() }
        val back = (1..6).map { i -> compose.mainClock.advanceTimeBy(50); albumShare().also { println("cancel +${i * 50}ms album=$it") } }
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        println("after cancel: ${albumShare()}")
        // The page must shrink step by step with the finger, never jump.
        assertTrue("open $open", open > 0.9f)
        // The page shrinks with the finger: no frame takes away more than a few % of it (the spring
        // took 65 % of it in one step of the finger).
        // (Measured while the page is still bigger than a third of the screen: past that it is the
        // card's dark picture on the dark background, which the measure cannot tell apart.)
        for (i in 1 until shares.size) if (shares[i - 1] > 0.33f) assertTrue("jump between frames: $shares", shares[i - 1] - shares[i] < 0.06f)
        // Let go halfway, it grows back steadily (the spring kept it in the card for 150 ms; since
        // 3.0.10 the way back is never faster than opening, CardCoverShots). Since 3.1.4 this page
        // (no cover of its own) goes the one way too, the card's picture first and then the
        // window: it grows back from the card, never smaller on the way (1 % of measuring noise),
        // and whole in the end.
        assertTrue("grows back when cancelled: $back", back[0] > 0.1f && back.last() > 0.5f && back.zipWithNext().all { (a, b) -> b >= a - 0.01f })
        assertTrue("whole again: ${albumShare()}", albumShare() > 0.9f)
        assertTrue("at 20 % of the gesture the page is still most of the screen: $shares", shares[10] > 0.7f)
    }
}
