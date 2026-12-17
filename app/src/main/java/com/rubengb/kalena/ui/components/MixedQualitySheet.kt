package com.rubengb.kalena.ui.components

import com.rubengb.kalena.ui.material.riseIn
import com.rubengb.kalena.ui.material.popIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.theme.Sonora

/**
 * «Calidad mixta» (Rubén, 15-oct): an album whose songs differ in quality shows, on tapping its
 * tag, just each song with its small cover, title, artist and its own quality tag. Nothing more.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixedQualitySheet(songs: List<Song>, files: Map<String, FileAudioInfo>, onDismiss: () -> Unit) {
    if (Sonora.visual.material) {
        MaterialMixedQuality(songs, files, onDismiss)
        return
    }
    KalenaSheet(onDismiss, SheetHeader.Plain(androidx.compose.material.icons.Icons.Rounded.GraphicEq, "Calidad de las canciones")) {
        Column(Modifier.navigationBarsPadding()) {
            if (!LocalSheetTinted.current) Text(
                "Calidad de las canciones",
                style = MaterialTheme.typography.titleLarge,
                color = Sonora.colors.textPrimary,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth()) {
                items(songs, key = { it.id }) { song ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(44.dp), shape = RoundedCornerShape(6.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(6.dp))
                            QualityTag(files[song.id], null, content = Sonora.colors.textPrimary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Material 3 Expressive (Rubén, 17-dic): a shaped picture by the title and each song in a block of
 * its own with its cover, the blocks arriving one after another, each with its tonal quality tag.
 */
@Composable
private fun MaterialMixedQuality(songs: List<Song>, files: Map<String, FileAudioInfo>, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    com.rubengb.kalena.ui.material.MaterialSheet(onDismiss) { _ ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(
                Modifier.popIn().size(52.dp).clip(com.rubengb.kalena.ui.material.CookieShape).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { com.rubengb.kalena.ui.material.MSym("graphic_eq", tint = scheme.onPrimaryContainer) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Calidad de las canciones", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
                Text("Este álbum mezcla calidades", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        val seen = com.rubengb.kalena.ui.material.rememberRiseSeen()
        LazyColumn(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
            items(songs.size, key = { songs[it].id }) { k ->
                val song = songs[k]
                Row(
                    Modifier.riseIn(k, seen, song.id).fillMaxWidth().clip(com.rubengb.kalena.ui.material.groupedShape(k == 0, k == songs.lastIndex, 0f, big = 24.dp))
                        .background(scheme.surfaceContainerHigh).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(56.dp), shape = RoundedCornerShape(12.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(8.dp))
                        QualityTag(files[song.id], null)
                    }
                }
            }
        }
    }
}
