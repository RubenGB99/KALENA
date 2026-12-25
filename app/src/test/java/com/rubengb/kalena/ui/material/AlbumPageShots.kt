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

/** An album's new page (3.13.15) with real covers: still, and opening out of its card and going back, for Rubén. */
open class AlbumPageShots : MaterialShots() {
    protected open val mark = ""
    private val dir = System.getenv("KALENA_REAL_COVERS")
    private fun real(name: String): ArtworkRef {
        val f = java.io.File(out, "covers/zz_$name.png").also { it.parentFile!!.mkdirs() }
        java.io.File(dir!!, "$name.png").copyTo(f, overwrite = true)
        return ArtworkRef("zz_$name", "t")
    }
    private val names = listOf("Miss possessive" to 138, "2 hands" to 192, "Revolving door" to 180, "bloodonmyhands" to 177, "Dear god" to 149, "Purple lace bra" to 170, "Sports car" to 165, "Signs" to 165, "I know love" to 147, "Like I do" to 172, "It's ok I'm ok" to 156, "No I'm not in love" to 152, "Means I care" to 156, "Greenlight" to 202, "Nostalgia" to 181)
    private fun songs(): List<Song> = names.mapIndexed { i, (t, s) ->
        song(t, when (i) { 3 -> "Tate McRae, Flo Milli"; 8 -> "Tate McRae, The Kid LAROI"; else -> "Tate McRae" }).copy(id = "a$i", durationMs = s * 1000L, trackNumber = i + 1, isFavorite = i == 1)
    }

    @Composable
    private fun Page(cover: ArtworkRef, title: String, who: String, songs: List<Song>, moving: Boolean, back: () -> Unit) = MaterialAlbumPage(
        title = title, who = who, meta = "Álbum · 2025 · ${songs.size} canciones · 41 min", cover = cover, songs = songs,
        onBack = back, onPlay = {}, onShuffle = {}, onWho = {}, menu = listOf(MenuEntry("queue_music", "Añadir a la cola") {}), contentPadding = PaddingValues(bottom = 140.dp),
        favorite = true, badges = { com.rubengb.kalena.ui.components.AtmosTag() },
        below = { item(key = "o") { MaterialShelfHead("Información") } },
        // A stand-in for Apple's video (none plays here): the cover drifting, with a light over it.
        overCover = if (!moving) null else { m ->
            val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "v").animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1200), androidx.compose.animation.core.RepeatMode.Reverse), label = "v")
            Box(m.clipToBounds()) {
                CompositionLocalProvider(LocalArtSpots provides null) { Artwork(cover, null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1f + 0.12f * t.value; scaleY = scaleX }, size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp)) }
            }
        },
    )
    private fun settle(n: Int = 15) = repeat(n) { Thread.sleep(50); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }

    @Test fun still() {
        assumeTrue(System.getProperty("shots") != null && dir != null)
        fakeServerCovers(); val c = real("soclosetowhat"); val white = real("tpwk")
        var which by mutableIntStateOf(0)
        setMaterial(0xFF8D6E63.toInt()) {
            val n = rememberNavController(); val navigator = remember(n) { AppNavigator(n) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                key(which) { if (which == 0) Page(c, "So Close To What", "Tate McRae", songs(), false) {} else Page(white, "Treat People With Kindness (Edición de lujo)", "Harry Styles", songs().take(4), false) {} }
            }
        }
        settle(); shot("pagina_1$mark")
        compose.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.7f, height * 0.8f)); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * 0.17f)); up() }
        settle(); shot("pagina_2$mark")
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.3f) }
        settle(); shot("pagina_3$mark")
        compose.runOnIdle { which = 1 }; settle(); shot("pagina_4$mark")
    }

    /** Trial (25-dic): the cover whole, against today's page. */
    @Test fun whole() {
        assumeTrue(System.getProperty("shots") != null && dir != null)
        fakeServerCovers(); val covers = listOf("Showgirl" to "The Life of a Showgirl", "LOOM" to "LOOM", "Mercury" to "Mercury – Act 1").map { real(it.first) to it.second }
        var which by mutableIntStateOf(0)
        setMaterial(0xFF8D6E63.toInt()) {
            val n = rememberNavController(); val navigator = remember(n) { AppNavigator(n) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                key(which) { val (c, t) = covers[which / 2]; Page(c, t, if (which < 2) "Taylor Swift" else "Imagine Dragons", songs(), false) {} }
            }
        }
        try { for (k in 0..5) { WholeCoverTrial.on = k % 2 == 1; compose.runOnIdle { which = k }; if (k == 0) settle(); settle(); shot("ent_album_$k$mark") } } finally { WholeCoverTrial.on = false }
    }

    @Test fun flight() = fly(false)
    @Test fun flightMoving() = fly(true)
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
                                Column(Modifier.width(side.dp).clickable { n.navigate(AlbumRoute(covers[i].itemId)) }) {
                                    Artwork(covers[i], null, Modifier.size(side.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(16.dp))
                                    Text(titles[i], Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                }
                            } } }
                        }
                    } }
                    composable<AlbumRoute> { e -> CompositionLocalProvider(LocalEntryId provides e.id) { CardPage(e, n, transform) { Page(covers[1], "So Close To What", "Tate McRae", songs(), moving) { n.popBackStack() } } } }
                }
            }
        }
        settle(10)
        val t = (if (moving) "m" else "q") + (if (tablet) "_tab" else "") + mark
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
class AlbumPageTabletShots : AlbumPageShots() { override val tablet = true }
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class AlbumPagePortraitShots : AlbumPageShots() { override val tablet = true; override val mark = "_v" }

/** The light theme. */
class AlbumPageLightShots : AlbumPageShots() { override val lightTheme = true; override val mark = "_claro" }
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AlbumPageLightTabletShots : AlbumPageShots() { override val tablet = true; override val lightTheme = true; override val mark = "_claro" }
/** A low tablet, sideways, and very big letters. */
@org.robolectric.annotation.Config(qualifiers = "w960dp-h600dp-land-xhdpi", fontScale = 1.6f)
class AlbumPageLowShots : AlbumPageShots() { override val tablet = true; override val mark = "_bajo" }
