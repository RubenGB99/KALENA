package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.Art

/**
 * A picture shown big over the window (Jorge's video of 2-nov, Spotify's): a song's cover from
 * the bar at the bottom, an album's cover or an artist's photo, from their pages.
 */
data class ZoomedPicture(val art: Art?, val description: String, val round: Boolean = false)

/**
 * The window darkens and the picture comes out big in the middle, leaning a little towards the
 * pointer as it moves over the window (a card held in the hand), with «Cerrar» under it. A click
 * anywhere, «Cerrar» or Esc closes it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CoverZoom(app: AppState) {
    // Kept while it fades out, so the picture does not vanish before the dark does.
    var shown by remember { mutableStateOf<ZoomedPicture?>(null) }
    LaunchedEffect(app.zoomed) { app.zoomed?.let { shown = it } }
    val open = app.zoomed != null
    val calm = app.prefs.reduceMotion
    AnimatedVisibility(
        visible = open,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
    ) {
        val picture = shown ?: return@AnimatedVisibility
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        var pointer by remember { mutableStateOf<Offset?>(null) }
        var centre by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .pointerInput(Unit) { detectTapGestures { app.zoomed = null } }
                .onPointerEvent(PointerEventType.Move) { e -> pointer = e.changes.firstOrNull()?.position }
                .onPointerEvent(PointerEventType.Exit) { pointer = null }
                .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { app.zoomed = null; true } else false }
                .focusRequester(focus).focusable(),
            contentAlignment = Alignment.Center,
        ) {
            val side = minOf(maxHeight * 0.74f, maxWidth * 0.6f, 780.dp)
            // Half the picture, in pixels (the pointer comes in pixels).
            val half = side.value / 2f * androidx.compose.ui.platform.LocalDensity.current.density
            // How far the pointer is from the picture's middle, in its own half-sizes (−1…1).
            val p = pointer
            val dx = if (p == null || calm) 0f else ((p.x - centre.x) / half).coerceIn(-1.4f, 1.4f) / 1.4f
            val dy = if (p == null || calm) 0f else ((p.y - centre.y) / half).coerceIn(-1.4f, 1.4f) / 1.4f
            val springy = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
            val turnY by animateFloatAsState(dx * MAX_TILT, springy, label = "zoomTurnY")
            val turnX by animateFloatAsState(-dy * MAX_TILT, springy, label = "zoomTurnX")
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
                // It grows a little as it comes out (not with «Reducir movimiento»).
                var appeared by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { appeared = true }
                val grow by animateFloatAsState(if (appeared || calm) 1f else 0.9f, tween(220), label = "zoomGrow")
                run {
                    val shape = if (picture.round) CircleShape else RoundedCornerShape(8.dp)
                    Box(
                        Modifier.size(side)
                            .onGloballyPositioned { c -> centre = c.positionInRoot() + Offset(c.size.width / 2f, c.size.height / 2f) }
                            .graphicsLayer {
                                scaleX = grow
                                scaleY = grow
                                rotationY = turnY
                                rotationX = turnX
                                cameraDistance = 16f * density
                            }
                            .shadow(40.dp, shape, ambientColor = Color.Black.copy(alpha = 0.6f), spotColor = Color.Black.copy(alpha = 0.6f))
                            // A click on the picture itself does not close it.
                            .pointerInput(Unit) { detectTapGestures { } },
                    ) {
                        Cover(app.images, picture.art, 1200, Modifier.fillMaxSize(), shape = shape, description = picture.description)
                    }
                }
                Text(
                    "Cerrar",
                    style = Fluent.style(15, FontWeight.SemiBold, Color.White),
                    modifier = Modifier
                        .clickable(role = Role.Button, onClickLabel = "Cerrar") { app.zoomed = null }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** How much the picture leans at most towards the pointer (degrees), as Spotify's. */
private const val MAX_TILT = 9f
