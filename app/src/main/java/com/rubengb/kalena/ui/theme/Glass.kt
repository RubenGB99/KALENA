package com.rubengb.kalena.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * "Liquid glass" surface: a translucent tint, a soft vertical sheen and a hairline gradient
 * border. It is drawn with plain gradients (no real-time blur), so it costs almost nothing;
 * the blurred look comes from the artwork backdrops placed underneath.
 */
@Composable
fun Modifier.glass(
    shape: Shape = KalenaShapes.tile,
    strength: Float = 1f,
    borderWidth: Dp = 1.dp,
): Modifier {
    val colors = Sonora.colors
    val intensity = (Sonora.visual.glassIntensity * strength).coerceIn(0f, 1f)
    val base = if (colors.isDark) 0.05f + 0.09f * intensity else 0.55f + 0.3f * intensity
    val tint = if (colors.isDark) colors.glassTint.copy(alpha = base) else Color.White.copy(alpha = base)
    val sheen = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (colors.isDark) 0.06f * intensity else 0.25f * intensity),
            Color.Transparent,
        )
    )
    val border = Brush.verticalGradient(
        listOf(
            colors.glassBorder.copy(alpha = if (colors.isDark) 0.22f * intensity + 0.04f else 0.10f),
            colors.glassBorder.copy(alpha = if (colors.isDark) 0.04f else 0.04f),
        )
    )
    return this
        .clip(shape)
        .background(tint, shape)
        .background(sheen, shape)
        .border(borderWidth, border, shape)
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = KalenaShapes.container,
    strength: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.glass(shape, strength), content = content)
}

/**
 * Whether Android allows blurring what lies behind a dialog's window right now (Android 12+; the
 * user or the system, e.g. battery saver, can switch it off): followed live, so an open sheet's
 * glass and its blur change together.
 */
@Composable
fun rememberCrossWindowBlurEnabled(): Boolean {
    if (android.os.Build.VERSION.SDK_INT < 31) return false
    val context = androidx.compose.ui.platform.LocalContext.current
    val wm = androidx.compose.runtime.remember(context) {
        context.getSystemService(android.view.WindowManager::class.java)
    }
    val enabled = androidx.compose.runtime.remember(wm) {
        androidx.compose.runtime.mutableStateOf(wm?.isCrossWindowBlurEnabled == true)
    }
    androidx.compose.runtime.DisposableEffect(wm) {
        val listener = java.util.function.Consumer<Boolean> { enabled.value = it }
        if (wm != null) {
            wm.addCrossWindowBlurEnabledListener(listener)
            enabled.value = wm.isCrossWindowBlurEnabled
        }
        onDispose {
            if (wm != null) wm.removeCrossWindowBlurEnabledListener(listener)
        }
    }
    return enabled.value
}

/**
 * Call inside the content of a dialog or bottom sheet: on Android 12+ (when the device allows
 * cross-window blur) the screen behind it is blurred, so the dialog sits on frosted glass.
 * The blur flag is removed when unavailable or when the sheet leaves composition.
 * Elsewhere nothing changes (the usual dimmed background).
 */
@Composable
fun FrostedBackdrop(radius: Dp = 24.dp) {
    if (android.os.Build.VERSION.SDK_INT < 31) return
    val view = androidx.compose.ui.platform.LocalView.current
    val blurEnabled = rememberCrossWindowBlurEnabled()
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { radius.roundToPx() }
    androidx.compose.runtime.DisposableEffect(view, px, blurEnabled) {
        var parent: android.view.ViewParent? = view.parent
        var window: android.view.Window? = null
        while (parent != null && window == null) {
            window = (parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            parent = parent.parent
        }
        window?.let { w ->
            val flag = android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            if (blurEnabled) {
                w.addFlags(flag)
                w.attributes = w.attributes.apply { blurBehindRadius = px }
            } else {
                w.clearFlags(flag)
                w.attributes = w.attributes.apply { blurBehindRadius = 0 }
            }
        }
        onDispose {
            window?.let { w ->
                w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                w.attributes = w.attributes.apply { blurBehindRadius = 0 }
            }
        }
    }
}
