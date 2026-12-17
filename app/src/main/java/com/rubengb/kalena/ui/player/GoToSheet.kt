package com.rubengb.kalena.ui.player

import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Tapping the song's title in the player (as in Apple Music, Rubén's video of 12-oct): «Ir al
 * artista» for each artist with a page and «Ir al álbum», each with its picture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoToSheet(song: Song, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val artists = song.artists.filter { it.id != null }
    com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, com.rubengb.kalena.ui.components.SheetHeader.Picture(song.artwork, song.title, song.artistLine)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            artists.forEach { artist ->
                GoToRow(
                    title = "Ir al artista",
                    subtitle = artist.name,
                    picture = { m -> Artwork(ArtworkRef(artist.id!!, null), contentDescription = null, modifier = m, size = ArtSize.SMALL, shape = CircleShape, monogram = artist.name) },
                ) {
                    onDismiss()
                    navigator.openArtist(artist.id!!)
                }
            }
            song.albumId?.let { albumId ->
                GoToRow(
                    title = "Ir al álbum",
                    subtitle = song.album ?: song.title,
                    picture = { m -> Artwork(song.artwork, contentDescription = null, modifier = m, size = ArtSize.SMALL, shape = KalenaShapes.art) },
                ) {
                    onDismiss()
                    navigator.openAlbum(albumId)
                }
            }
            if (artists.isEmpty() && song.albumId == null) {
                GoToRow(
                    title = "Ver canción",
                    subtitle = song.title,
                    picture = { m -> Artwork(song.artwork, contentDescription = null, modifier = m, size = ArtSize.SMALL, shape = KalenaShapes.art) },
                ) {
                    onDismiss()
                    navigator.openSong(song.id)
                }
            }
        }
    }
}

@Composable
private fun GoToRow(title: String, subtitle: String, picture: @Composable (Modifier) -> Unit, onClick: () -> Unit) {
    if (Sonora.visual.material) {
        // Material 3 Expressive (17-dic): each place a block of its own, the picture bigger and an arrow;
        // pressed, the block squeezes, rounds up and the arrow steps forward.
        val scheme = MaterialTheme.colorScheme
        val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val press = com.rubengb.kalena.ui.material.pressAmount(source)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.dp).squeeze(press, 0.97f).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp + 8.dp * press))
                .background(scheme.surfaceContainerHigh)
                .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            picture(Modifier.size(56.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.graphicsLayer { translationX = 6.dp.toPx() * press }.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                com.rubengb.kalena.ui.material.MSym("chevron_right", tint = scheme.onSecondaryContainer)
            }
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture(Modifier.size(48.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
