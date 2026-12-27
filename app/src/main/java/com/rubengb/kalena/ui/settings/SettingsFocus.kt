package com.rubengb.kalena.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.delay

/**
 * The option a search of «Ajustes» led to (3.6.20, Jorge chose «Lleva a la opción»): its name, or
 * null. The section scrolls to it and lights it up for a moment.
 */
val LocalSettingsFocus = compositionLocalOf<String?> { null }

/**
 * Wraps one option. When it is the one the search led to: once the section is on screen, it
 * scrolls into view and its row lights up in the style's colour (Galaxy: the accent; Material:
 * primary), fading out in about a second and a half.
 */
@Composable
fun SettingFocusTarget(title: String, /** Material: the round corners of what lights up. */ corner: androidx.compose.ui.unit.Dp = 22.dp, content: @Composable () -> Unit) {
    val focus = LocalSettingsFocus.current
    if (focus == null || focus != title) {
        content()
        return
    }
    val requester = remember { BringIntoViewRequester() }
    val glow = remember { Animatable(0f) }
    val material = Sonora.visual.material
    val colour = if (material) MaterialTheme.colorScheme.primary else Sonora.colors.accent
    val reduce = Sonora.visual.reduceMotion
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
    // Once per opening of the section: not again after a rotation.
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(title) {
        if (done) return@LaunchedEffect
        done = true
        // After the page has come in (its entering animation), so the scroll is seen.
        delay(if (reduce) 0L else 320L)
        // With room around it (not glued to the bottom edge, under the gesture bar).
        runCatching { requester.bringIntoView(androidx.compose.ui.geometry.Rect(0f, -margin, size.width.toFloat(), size.height + margin)) }
        if (reduce) {
            glow.snapTo(0.22f)
            delay(1200)
            glow.snapTo(0f)
        } else {
            glow.animateTo(0.24f, tween(220, easing = FastOutSlowInEasing))
            delay(700)
            glow.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .onSizeChanged { size = it }
            .drawBehind {
                // (Material's lines have round corners, 27-dic; Galaxy's rows fill their group.)
                if (glow.value > 0f) drawRoundRect(colour.copy(alpha = glow.value), cornerRadius = androidx.compose.ui.geometry.CornerRadius(if (material) corner.toPx() else 0f))
            },
    ) { content() }
}
