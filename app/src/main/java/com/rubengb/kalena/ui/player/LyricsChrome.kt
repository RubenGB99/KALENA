package com.rubengb.kalena.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import com.rubengb.kalena.ui.theme.ImmersiveShapes

/**
 * Inmersivo (reform of 27-oct, §7): the playback controls under the lyrics, which fade and slide
 * away after 1.5 s without touching and come back on swiping down. They keep their room while
 * hidden, so the lyrics' room never changes and no line moves; the lyrics run on under them and
 * fade out just above them, as far as they show ([covered], read only while drawing).
 */
@Stable
internal class LyricsChrome {
    /** The controls' height, in px, as last laid out while shown. */
    var room by mutableIntStateOf(0)

    /** How much they show: 1 shown, 0 hidden (moves with their fade). */
    val shown = Animatable(1f)

    /** How much of the lyrics' bottom they cover now, in px, with [below] (e.g. the navigation bar) under them. */
    fun covered(below: Float): Float = (room + below) * shown.value
}

@Composable
internal fun rememberLyricsChrome(visible: Boolean, calm: Boolean): LyricsChrome {
    val chrome = remember { LyricsChrome() }
    LaunchedEffect(visible) { chrome.shown.animateTo(if (visible) 1f else 0f, chromeSpec(calm)) }
    return chrome
}

/** The controls in their room (see [LyricsChrome]); with [calm] («Reducir movimiento») only a short fade. */
@Composable
internal fun LyricsChromeBox(chrome: LyricsChrome, visible: Boolean, calm: Boolean, content: @Composable () -> Unit) {
    val slide = with(LocalDensity.current) { ImmersiveShapes.LYRICS_CHROME_SLIDE.roundToPx() }
    val room = with(LocalDensity.current) { (if (visible) 0 else chrome.room).toDp() }
    val move = tween<androidx.compose.ui.unit.IntOffset>(ImmersiveMotion.LYRICS_CHROME_MS, easing = ImmersiveMotion.EaseInOut)
    AnimatedVisibility(
        visible = visible,
        // Hidden, its room stays: the lyrics above keep the same size.
        modifier = Modifier.heightIn(min = room),
        enter = fadeIn(chromeSpec(calm)) + (if (calm) EnterTransition.None else slideInVertically(move) { slide }),
        exit = fadeOut(chromeSpec(calm)) + (if (calm) ExitTransition.None else slideOutVertically(move) { slide }),
        label = "lyricsChrome",
    ) {
        androidx.compose.foundation.layout.Box(Modifier.onSizeChanged { if (it.height > 0) chrome.room = it.height }) { content() }
    }
}

private fun chromeSpec(calm: Boolean) =
    tween<Float>(if (calm) ImmersiveMotion.CALM_FADE_MS else ImmersiveMotion.LYRICS_CHROME_MS, easing = ImmersiveMotion.EaseInOut)
