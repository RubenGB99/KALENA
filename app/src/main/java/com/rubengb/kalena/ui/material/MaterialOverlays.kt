package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The prototype's bottom sheet (`openStyleSheet`): a scrim of black at 60 % fading in (250 ms), the
 * sheet in surface-container-low with 28 corners on top, a 32 × 4 handle, padding 8 / 20 / 24;
 * it rises on the spatial spring and goes down on the spatial-fast one (the scrim out in 200), and
 * dragging it down more than 100 closes it (less: it springs back). [content] gets `close`.
 */
@Composable
fun MaterialSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val anchor = LocalSheetAnchor.current?.invoke()
    val y = remember { Animatable(1f) }        // 1 = all the way down (fraction of its height)
    val scrim = remember { Animatable(0f) }
    val drag = remember { Animatable(0f) }     // px, the finger's
    val scope = rememberCoroutineScope()
    var height by remember { mutableStateOf(1f) }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                launch { scrim.animateTo(0f, com.rubengb.kalena.ui.theme.Expressive.effects()) }
                y.animateTo(1f, MaterialSprings.spatialFast())
                onDismiss()
            }
        }
    }
    LaunchedEffect(Unit) {
        launch { scrim.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.effects()) }
        y.animateTo(0f, MaterialSprings.spatial())
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = scrim.value }.background(Color.Black.copy(alpha = 0.6f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
            )
            Column(
                Modifier
                    .then(
                        // Opened from the tablet's side panel: in the panel, as wide as it and at
                        // its foot (Rubén, 13-nov: the queue came up in the middle of the screen,
                        // half over the page beside it).
                        if (anchor != null) Modifier.layout { m, c ->
                            val w = anchor.width.roundToInt().coerceIn(1, c.maxWidth)
                            val placed = m.measure(c.copy(minWidth = w, maxWidth = w, minHeight = 0))
                            layout(c.maxWidth, c.maxHeight) { placed.place(anchor.left.roundToInt(), (anchor.bottom - placed.height).roundToInt().coerceAtLeast(0)) }
                        } else Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth(),
                    )
                    .graphicsLayer {
                        height = size.height
                        translationY = y.value.coerceAtLeast(-0.05f) * size.height + drag.value
                    }
                    // (In the panel, its foot rounded as the panel's.)
                    .clip(if (anchor != null) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (drag.value > 100.dp.toPx()) close()
                                else scope.launch { drag.animateTo(0f, MaterialSprings.spatialFast()) }
                            },
                            onVerticalDrag = { ch, dy -> ch.consume(); scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } },
                        )
                    }
                    .then(if (anchor != null) Modifier else Modifier.navigationBarsPadding())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 16.dp).width(32.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outlineVariant))
                // Text without a colour of its own takes the sheet's, never black.
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content(close) }
            }
        }
    }
}

/**
 * Where a [MaterialSheet] opened from here goes (root coordinates): the tablet's side panel with
 * the player, so its sheets (the queue…) come up in it; null: at the foot of the screen.
 */
val LocalSheetAnchor = androidx.compose.runtime.compositionLocalOf<(() -> androidx.compose.ui.geometry.Rect?)?> { null }

/**
 * The prototype's dialog (`confirmDialog`): a scrim (black 60 %, 200 ms), the box in
 * surface-container-high with 28 corners, at most 380 wide (88 %), padding 24 / 24 / 12, centred;
 * its icon (28, primary), the title (headline-m at 24), the text (body-m) and the text buttons at
 * the end, the dangerous one in #ffb4ab. It comes in from 85 % (320 ms, emphasized-decelerate)
 * and goes to 95 % fading (150 ms).
 */
@Composable
fun MaterialDialog(
    icon: String?,
    title: String,
    text: String?,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String? = "Cancelar",
    danger: Boolean = false,
    body: (@Composable () -> Unit)? = null,
) {
    val appear = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { appear.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.slowEffects()) }
    val close: (() -> Unit) -> Unit = { then ->
        if (!leaving) {
            leaving = true
            scope.launch { appear.animateTo(0f, com.rubengb.kalena.ui.theme.Expressive.fastEffects()); onDismiss(); then() }
        }
    }
    Dialog(onDismissRequest = { close {} }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = appear.value }.background(Color.Black.copy(alpha = 0.6f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close {} },
            )
            Column(
                Modifier
                    // 3.8.0: at most 380 wide on a tablet too (after fillMaxWidth the 88 % won and the
                    // window went almost edge to edge, seen in the tablet captures).
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val v = appear.value
                        val s = if (leaving) 0.95f + 0.05f * v else 0.85f + 0.15f * v
                        scaleX = s; scaleY = s; alpha = v
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 3.8.0 (Rubén, 17-dic): its picture in a cookie that pops in, as the other windows'.
                if (icon != null) MaterialDialogIcon(icon, danger = danger)
                Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(600)), color = scheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.padding(top = if (icon != null) 16.dp else 0.dp, bottom = 8.dp))
                if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
                // Text in the body without a colour of its own takes the window's (it came out black: Rubén, 17-dic).
                if (body != null) androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onSurfaceVariant) { body() }
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    if (dismiss != null) TextButton(dismiss, scheme.primary) { close {} }
                    // 3.8.0: the main action filled (red when it removes), its corners tightening under the finger.
                    MaterialDialogButton(confirm, { close(onConfirm) }, danger = danger)
                }
            }
        }
    }
}

/**
 * A text button: 3.8.5 (Rubén, 17-dic: «lo que pueda llevar Material le pones el Material nuevo con sus
 * animaciones»), Material 3 Expressive's own, whose corners tighten while pressed (ButtonDefaults.shapes).
 */
@Composable
fun TextButton(label: String, color: Color, compact: Boolean = false, onClick: () -> Unit) {
    // Through Kalena's wrapper: the shape change and Kalena's press (Material's ripple is off in the app).
    // [compact]: a heading's action («Borrar todo», «Ver todo»), 32 high (Material 3 Expressive's
    // extra-small button), so the heading is no taller than the others.
    com.rubengb.kalena.ui.components.TextButton(
        onClick = onClick,
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = color),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = if (compact) 10.dp else 12.dp),
        modifier = if (compact) Modifier.height(32.dp).defaultMinSize(minWidth = 1.dp, minHeight = 1.dp) else Modifier.height(40.dp),
    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
}

/**
 * The prototype's toast (`.toast`): on-surface with the screen's colour as text, 8 corners,
 * padding 14 × 16, body-m, 16 from the sides and 172 above the bottom; it comes up 20 fading
 * (opacity 200 ms, movement 300 ms on the standard curve) and stays 2.4 s.
 */
@Composable
fun BoxScope.MaterialToastHost(state: SnackbarHostState, bottom: androidx.compose.ui.unit.Dp) {
    val data = state.currentSnackbarData
    var shown by remember { mutableStateOf<String?>(null) }
    val alpha = remember { Animatable(0f) }
    val rise = remember { Animatable(1f) }
    LaunchedEffect(data) {
        if (data == null) return@LaunchedEffect
        shown = data.visuals.message
        launch { alpha.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.effects()) }
        launch { rise.animateTo(0f, com.rubengb.kalena.ui.theme.Expressive.spatial()) }
        delay(2400)
        launch { rise.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.spatial()) }
        alpha.animateTo(0f, com.rubengb.kalena.ui.theme.Expressive.fastEffects())
        data.dismiss()
    }
    val text = shown ?: return
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = bottom)
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha.value; translationY = rise.value * with(density) { 20.dp.toPx() } }
            .clip(RoundedCornerShape(8.dp))
            .background(scheme.onSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.surface)
    }
}
