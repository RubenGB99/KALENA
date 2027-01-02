package com.rubengb.kalena.ui.components

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.material.popIn
import com.rubengb.kalena.ui.theme.glass
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.ui.theme.Sonora

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) {
        com.rubengb.kalena.ui.components.ScreenSpinner(color = Sonora.colors.accent)
    }
}

@Composable
fun ErrorState(error: AppError, onRetry: (() -> Unit)?, modifier: Modifier = Modifier, plain: Boolean = false) {
    MessageState(
        icon = Icons.Rounded.CloudOff,
        title = "No se ha podido cargar",
        message = error.message,
        actionLabel = if (onRetry != null) "Reintentar" else null,
        onAction = onRetry,
        modifier = modifier,
        plain = plain,
    )
}

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Rounded.LibraryMusic, plain: Boolean = false) {
    MessageState(icon, title, message, null, null, modifier, plain)
}

@Composable
fun MessageState(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier,
    // The car's screens keep this look in every style (Coche is not touched).
    plain: Boolean = false,
    // Material: over the player's blurred cover (the lyrics' side), white ink as the lyrics themselves.
    onGlass: Boolean = false,
) {
    // 3.8.5 (Rubén, 17-dic, the review of Biblioteca and Buscar): Material's as the player's empty
    // sides: the symbol in a cookie, the title, the line, and «Reintentar» as a filled button.
    if (Sonora.visual.material && !plain) {
        val scheme = MaterialTheme.colorScheme
        Column(
            modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.popIn(turn = false).size(72.dp)
                    .clip(com.rubengb.kalena.ui.material.CookieShape).background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(32.dp)) }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (onGlass) Color.White else scheme.onSurface, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = if (onGlass) Color.White.copy(alpha = 0.7f) else scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(20.dp))
                com.rubengb.kalena.ui.material.MaterialDialogButton(actionLabel, onAction)
            }
        }
        return
    }
    // Galaxy (Jorge, 21-dic, «avisos con dibujo», as Material's of 3.8.5): the symbol in a glass circle that
    // pops in, the title, the line and «Reintentar»; over the player (onGlass) in white ink.
    if (Sonora.visual.galaxyNew && !plain) {
        Column(
            modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                // Over the player (always dark behind its lyrics), a white veil: Galaxy's glass turns
                // white in the light theme and the white symbol would be lost in it (review of 21-dic).
                Modifier.popIn(turn = false).size(72.dp).then(
                    if (onGlass) Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)) else Modifier.glass(CircleShape),
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = if (onGlass) Color.White else Sonora.colors.textPrimary, modifier = Modifier.size(32.dp)) }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (onGlass) Color.White else Sonora.colors.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = if (onGlass) Color.White.copy(alpha = 0.7f) else Sonora.colors.textSecondary, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(20.dp))
                androidx.compose.material3.Button(
                    onClick = onAction,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent, contentColor = Color.White),
                ) { Text(actionLabel) }
            }
        }
        return
    }
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Sonora.colors.textTertiary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            FilledTonalButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/**
 * Soft shimmer shared by every skeleton on screen: a light band sweeps slowly across the
 * placeholder colour (static when "reducir movimiento" is on).
 */
@Composable
fun skeletonBrush(onDark: Boolean = false): Brush {
    val colors = Sonora.colors
    val base = if (onDark) Color.White.copy(alpha = 0.10f) else if (colors.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
    val highlight = if (onDark) Color.White.copy(alpha = 0.18f) else if (colors.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.10f)
    if (Sonora.visual.reduceMotion) return SolidColor(base)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(-600f, 1600f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "shimmerX")
    return Brush.linearGradient(listOf(base, highlight, base), start = Offset(x, 0f), end = Offset(x + 500f, 260f))
}

@Composable
fun SkeletonBox(modifier: Modifier, shape: Shape = KalenaShapes.art, brush: Brush = skeletonBrush()) {
    Box(modifier.clip(shape).background(brush))
}

/** Text line placeholder. */
@Composable
private fun SkeletonLine(width: Dp, height: Dp = 12.dp, brush: Brush) =
    SkeletonBox(Modifier.width(width).height(height), RoundedCornerShape(50), brush)

/** Home while the first feed arrives: shortcuts grid and two carousels, in their real places. */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val brush = skeletonBrush()
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Cargando" }) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) { SkeletonBox(Modifier.weight(1f).height(56.dp), KalenaShapes.tile, brush) }
                }
            }
        }
        repeat(2) {
            Spacer(Modifier.height(24.dp))
            Column(Modifier.padding(horizontal = 20.dp)) {
                SkeletonLine(170.dp, 18.dp, brush)
                Spacer(Modifier.height(8.dp))
                SkeletonLine(120.dp, 10.dp, brush)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(3) {
                    Column {
                        SkeletonBox(Modifier.size(156.dp), KalenaShapes.art, brush)
                        Spacer(Modifier.height(10.dp))
                        SkeletonLine(110.dp, 12.dp, brush)
                        Spacer(Modifier.height(6.dp))
                        SkeletonLine(70.dp, 10.dp, brush)
                    }
                }
            }
        }
    }
}

/** List of songs/items while loading. */
@Composable
fun ListSkeleton(modifier: Modifier = Modifier, rows: Int = 8, circular: Boolean = false, onDark: Boolean = false) {
    val brush = skeletonBrush(onDark = onDark)
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { contentDescription = "Cargando" }) {
        repeat(rows) { i ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(Modifier.size(48.dp), if (circular) CircleShape else KalenaShapes.art, brush)
                Spacer(Modifier.width(14.dp))
                Column {
                    SkeletonLine(if (i % 3 == 0) 180.dp else if (i % 3 == 1) 140.dp else 200.dp, 12.dp, brush)
                    Spacer(Modifier.height(8.dp))
                    SkeletonLine(if (i % 2 == 0) 100.dp else 130.dp, 10.dp, brush)
                }
            }
        }
    }
}

/** Album / artist / playlist page while loading: hero cover, titles, buttons and rows. */
@Composable
fun DetailSkeleton(modifier: Modifier = Modifier, circular: Boolean = false) {
    // Galaxy (Jorge, 1-ene: a page opening went black until it loaded): the aurora of what plays behind the
    // blocks from the first moment, so the page never jumps from black to colour.
    if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) {
        val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
        val playing = container.player.state.collectAsStateWithLifecycle().value
        androidx.compose.foundation.layout.Box(modifier.fillMaxSize()) {
            com.rubengb.kalena.ui.theme.CoverAurora(playing.current?.artwork, paused = com.rubengb.kalena.ui.theme.coverAuroraPaused(), top = true)
            DetailSkeletonBlocks(Modifier, circular)
        }
        return
    }
    DetailSkeletonBlocks(modifier, circular)
}

@Composable
private fun DetailSkeletonBlocks(modifier: Modifier, circular: Boolean) {
    val brush = skeletonBrush(onDark = com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew)
    Column(
        modifier.fillMaxWidth().statusBarsPadding().padding(top = 56.dp).semantics { contentDescription = "Cargando" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SkeletonBox(Modifier.size(220.dp), if (circular) CircleShape else KalenaShapes.art, brush)
        Spacer(Modifier.height(20.dp))
        SkeletonLine(200.dp, 22.dp, brush)
        Spacer(Modifier.height(10.dp))
        SkeletonLine(140.dp, 14.dp, brush)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SkeletonBox(Modifier.width(132.dp).height(48.dp), KalenaShapes.pill, brush)
            SkeletonBox(Modifier.width(120.dp).height(48.dp), KalenaShapes.pill, brush)
        }
        Spacer(Modifier.height(12.dp))
        ListSkeleton(rows = 5, onDark = com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew)
    }
}

/** Lyrics lines while they load (drawn on the dark player background). */
@Composable
fun LyricsSkeleton(modifier: Modifier = Modifier) {
    val brush = skeletonBrush(onDark = true)
    val widths = listOf(0.82f, 0.64f, 0.9f, 0.55f, 0.75f, 0.68f, 0.86f)
    Column(modifier.fillMaxWidth().padding(vertical = 24.dp).semantics { contentDescription = "Cargando letra" }, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        widths.forEach { w -> SkeletonBox(Modifier.fillMaxWidth(w).height(20.dp), RoundedCornerShape(50), brush) }
    }
}
