package com.rubengb.kalena.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.ui.theme.VisualPrefs
import com.rubengb.kalena.ui.theme.liquidGlass
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Inmersivo's mini-player (reform of 27-oct, §9) drawn where Apple's is in its own screenshots (a
 * 393 dp phone, the capsule 351.6 × 48.5 pt at 20.7 pt from the sides; an 820 dp iPad, 451 pt wide),
 * to measure it against Apple's with numbers, and its change of song frame by frame. Only when
 * KALENA_RENDER is set: the pictures go to app/build/mini-render and never into the repository.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h300dp-xxhdpi", application = android.app.Application::class)
class MiniRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/mini-render").apply { mkdirs() }

    private fun song(id: String, title: String, artist: String) = Song(
        id = id, title = title, artists = listOf(ArtistRef(null, artist)), albumArtist = artist, album = null, albumId = null,
        durationMs = 200_000, trackNumber = null, discNumber = null, year = null, artwork = null, isFavorite = false,
        playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
    )

    private var current by mutableStateOf(song("a", "Cruel World", "Holly Humberstone"))

    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    @Composable
    private fun Mini(theme: ThemeMode, style: MiniStyle, width: Dp, left: Dp, reduce: Boolean = false, folded: Boolean = false) {
        androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalAppContainer provides container) {
            MiniOnScreen(theme, style, width, left, reduce, folded)
        }
    }

    @Composable
    private fun MiniOnScreen(theme: ThemeMode, style: MiniStyle, width: Dp, left: Dp, reduce: Boolean, folded: Boolean) {
        // The app's own font by default (Figtree), so the letters measure as on the phone.
        val font = com.rubengb.kalena.ui.theme.fontFamilyFor(com.rubengb.kalena.data.settings.FontChoice.FIGTREE, emptyList())
        SonoraTheme(themeMode = theme, visual = VisualPrefs(reduceMotion = reduce), fontFamily = font) {
            val back = if (theme == ThemeMode.LIGHT) Color.White else Color.Black
            Box(Modifier.fillMaxSize().background(back)) {
                Box(
                    Modifier
                        .offset(x = left, y = 100.dp)
                        .width(width)
                        .height(miniPlayerHeight(style))
                        .liquidGlass(KalenaShapes.pill, state = null, elevation = 14.dp),
                ) {
                    ImmersiveMiniContent(
                        song = current,
                        state = PlayerUiState(isPlaying = true, hasNext = true, current = current),
                        style = style,
                        ghost = false,
                        compact = { if (folded) 1f else 0f },
                        slide = { 0f },
                        onPlayPause = {},
                        onNext = {},
                    )
                }
            }
        }
    }

    private fun shot(name: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun still(name: String, content: @Composable () -> Unit) {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        compose.setContent(content)
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        shot(name)
    }

    @Test fun phoneLight() = still("phone_light") { Mini(ThemeMode.LIGHT, MiniStyle.PHONE, 351.6.dp, 20.7.dp) }

    @Test fun phoneDark() = still("phone_dark") { Mini(ThemeMode.DARK, MiniStyle.PHONE, 351.6.dp, 20.7.dp) }

    @Test fun phoneBlack() = still("phone_black") { Mini(ThemeMode.BLACK, MiniStyle.PHONE, 351.6.dp, 20.7.dp) }

    @Test fun phoneLongTexts() {
        current = song("l", "Una canción con un título larguísimo que no cabe de ninguna manera", "Artista con un nombre también muy largo, y otro artista más")
        still("phone_long") { Mini(ThemeMode.LIGHT, MiniStyle.PHONE, 351.6.dp, 20.7.dp) }
    }

    /** Móvil's folded tab bar: the mini-player narrowed between the two round buttons, without its buttons. */
    @Test fun phoneFolded() = still("phone_folded") { Mini(ThemeMode.DARK, MiniStyle.PHONE, 239.dp, 77.dp, folded = true) }

    @Test @Config(qualifiers = "w820dp-h400dp-xhdpi") fun tabletLight() =
        still("tablet_light") { Mini(ThemeMode.LIGHT, MiniStyle.TABLET, 451.dp, 184.5.dp) }

    /**
     * Folding Móvil's tab bar, frame by frame (16 ms): the capsule narrows from 351.6 to 233 dp (the
     * room between the two round buttons) with the bar's own curve and time while «next» folds away;
     * play has to glide to where next was, without a jump.
     */
    @Test fun foldFrames() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles { f -> f.name.startsWith("fold_") }?.forEach { it.delete() }
        var folding by mutableStateOf(false)
        compose.setContent {
            val f = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
            androidx.compose.runtime.LaunchedEffect(folding) {
                f.animateTo(if (folding) 1f else 0f, androidx.compose.animation.core.tween(560, easing = androidx.compose.animation.core.CubicBezierEasing(0.45f, 0f, 0.2f, 1f)))
            }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalAppContainer provides container) {
                val font = com.rubengb.kalena.ui.theme.fontFamilyFor(com.rubengb.kalena.data.settings.FontChoice.FIGTREE, emptyList())
                SonoraTheme(themeMode = ThemeMode.LIGHT, fontFamily = font) {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        Box(
                            Modifier
                                .offset(y = 100.dp)
                                .layoutWidth { 351.6f + (233f - 351.6f) * f.value }
                                .height(miniPlayerHeight(MiniStyle.PHONE))
                                .liquidGlass(KalenaShapes.pill, state = null),
                        ) {
                            ImmersiveMiniContent(
                                song = current, state = PlayerUiState(isPlaying = true, hasNext = true, current = current),
                                style = MiniStyle.PHONE, ghost = false, compact = { f.value }, slide = { 0f },
                                onPlayPause = {}, onNext = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        shot("fold_000")
        folding = true
        for (i in 1..44) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            shot("fold_%03d".format(i))
        }
    }

    /** Width in dp read while laying out (the bar sets the mini-player's width the same way). */
    private fun Modifier.layoutWidth(widthDp: () -> Float): Modifier = layout { measurable, constraints ->
        val w = (widthDp() * density).toInt()
        val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
        layout(w, placeable.height) { placeable.place(0, 0) }
    }

    /** A change of song, frame by frame (16 ms): the texts fade out and in, never both whole at once. */
    @Test fun songChange() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles { f -> f.name.startsWith("change_") || f.name.startsWith("calm_") }?.forEach { it.delete() }
        compose.setContent { Mini(ThemeMode.LIGHT, MiniStyle.PHONE, 351.6.dp, 20.7.dp) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        shot("change_000")
        current = song("b", "Hold", "Another Artist")
        for (i in 1..40) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            shot("change_%03d".format(i))
        }
    }
}
