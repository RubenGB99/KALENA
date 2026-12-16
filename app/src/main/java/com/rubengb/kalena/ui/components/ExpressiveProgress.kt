package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.Dp
import com.rubengb.kalena.ui.theme.Sonora

/*
 * Material 3 Expressive's progress (Rubén, 16-dic: «quiero los elementos Material nuevos y que
 * sustituyan a los antiguos»): in style Material, a wait is Google's loading indicator (a shape
 * that morphs, as in Android 16) and a bar is the wavy one. Galaxy and Kalena keep theirs.
 */

/** A wait with no known end: the morphing shape in Material, the spinner elsewhere. */
@Composable
fun Spinner(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth,
) {
    if (Sonora.visual.material) {
        LoadingIndicator(modifier = modifier, color = if (color.isSpecified) color else LoadingIndicatorDefaults.indicatorColor)
    } else {
        CircularProgressIndicator(modifier = modifier, color = if (color.isSpecified) color else ProgressIndicatorDefaults.circularColor, strokeWidth = strokeWidth)
    }
}

/**
 * A whole screen waiting: in Material, Google's loading indicator in its round container
 * (`ContainedLoadingIndicator`, 48), as Android 16's apps; elsewhere the spinner.
 */
@Composable
fun ScreenSpinner(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    if (Sonora.visual.material) androidx.compose.material3.ContainedLoadingIndicator(modifier = modifier.size(56.dp))
    else Spinner(modifier.size(36.dp), color = color, strokeWidth = 3.dp)
}

/** A bar, [progress] null for a wait with no known end: wavy in Material. */
@Composable
fun LineProgress(
    progress: (() -> Float)?,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    trackColor: Color = Color.Unspecified,
    stopDot: Boolean = true,
) {
    if (Sonora.visual.material) {
        val c = if (color.isSpecified) color else WavyProgressIndicatorDefaults.indicatorColor
        val t = if (trackColor.isSpecified) trackColor else WavyProgressIndicatorDefaults.trackColor
        if (progress == null) LinearWavyProgressIndicator(modifier = modifier, color = c, trackColor = t)
        else LinearWavyProgressIndicator(progress = progress, modifier = modifier, color = c, trackColor = t)
    } else {
        val c = if (color.isSpecified) color else ProgressIndicatorDefaults.linearColor
        val t = if (trackColor.isSpecified) trackColor else ProgressIndicatorDefaults.linearTrackColor
        if (progress == null) LinearProgressIndicator(modifier = modifier, color = c, trackColor = t)
        // [stopDot] false: no dot at the end, as those bars were in Galaxy and Kalena.
        else if (stopDot) LinearProgressIndicator(progress = progress, modifier = modifier, color = c, trackColor = t)
        else LinearProgressIndicator(progress = progress, modifier = modifier, color = c, trackColor = t, drawStopIndicator = {})
    }
}

/** A ring with a known end: wavy in Material. */
@Composable
fun RingProgress(progress: () -> Float, modifier: Modifier = Modifier, color: Color, trackColor: Color, strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth) {
    if (Sonora.visual.material) CircularWavyProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor)
    else CircularProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor, strokeWidth = strokeWidth)
}

/** Pull-to-refresh's indicator: the loading indicator in its container in Material. */
@Composable
fun BoxScope.RefreshIndicator(state: androidx.compose.material3.pulltorefresh.PullToRefreshState, refreshing: Boolean) {
    if (Sonora.visual.material) PullToRefreshDefaults.LoadingIndicator(state = state, isRefreshing = refreshing, modifier = Modifier.align(Alignment.TopCenter))
    else PullToRefreshDefaults.Indicator(state = state, isRefreshing = refreshing, modifier = Modifier.align(Alignment.TopCenter))
}

