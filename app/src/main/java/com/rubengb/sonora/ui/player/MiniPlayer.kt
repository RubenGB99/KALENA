package com.rubengb.sonora.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.sonora.ui.components.ArtSize
import com.rubengb.sonora.ui.components.Artwork
import com.rubengb.sonora.ui.components.SongActionsSheet
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalNavigator
import com.rubengb.sonora.ui.theme.Sonora
import com.rubengb.sonora.ui.theme.glass
import com.rubengb.sonora.ui.theme.rememberArtworkColors

/**
 * Persistent mini-player. Tap or swipe up → full player; swipe sideways → next/previous;
 * long-press → song actions (album, artist, song page…).
 */
@Composable
fun MiniPlayer(onExpand: () -> Unit, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val position by container.player.position.collectAsStateWithLifecycle()
    val song = state.current ?: return
    val colors = rememberArtworkColors(song.artwork)
    var showActions by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    if (showActions) SongActionsSheet(song, onDismiss = { showActions = false })

    Box(
        modifier
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(18.dp), strength = 1.5f)
            .background(colors.dark.copy(alpha = 0.35f))
            .pointerInput(song.id) {
                detectDragGestures(
                    onDragEnd = {
                        when {
                            drag.y < -60f && kotlin.math.abs(drag.y) > kotlin.math.abs(drag.x) -> onExpand()
                            drag.x < -90f -> container.player.next()
                            drag.x > 90f -> container.player.previous()
                        }
                        drag = Offset.Zero
                    },
                    onDragCancel = { drag = Offset.Zero },
                    onDrag = { change, amount ->
                        change.consume()
                        drag += amount
                    },
                )
            }
            .combinedClickable(
                onClickLabel = "Abrir reproductor",
                onClick = onExpand,
                onLongClickLabel = "Opciones de la canción",
                onLongClick = { showActions = true },
            )
            .semantics {
                customActions = listOfNotNull(
                    song.albumId?.let { id -> CustomAccessibilityAction("Ir al álbum") { navigator.openAlbum(id); true } },
                    song.primaryArtist?.id?.let { id -> CustomAccessibilityAction("Ir al artista") { navigator.openArtist(id); true } },
                    CustomAccessibilityAction("Siguiente canción") { container.player.next(); true },
                )
            },
    ) {
        Column {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(46.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
                Spacer(Modifier.width(12.dp))
                AnimatedContent(
                    targetState = song,
                    transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "miniSong",
                    contentKey = { it.id },
                ) { s ->
                    Column {
                        Text(s.title, style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = container.player::togglePlayPause) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                        tint = Sonora.colors.textPrimary,
                        modifier = Modifier.size(30.dp),
                    )
                }
                IconButton(onClick = container.player::next, enabled = state.hasNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente", tint = Sonora.colors.textPrimary, modifier = Modifier.size(28.dp))
                }
            }
            val duration = state.durationMs.takeIf { it > 0 } ?: song.durationMs
            val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .padding(horizontal = 14.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Sonora.colors.textPrimary.copy(alpha = 0.15f))
            ) {
                Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(colors.vibrant))
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
