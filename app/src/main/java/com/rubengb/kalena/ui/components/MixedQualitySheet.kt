package com.rubengb.kalena.ui.components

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
                        Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(44.dp), shape = com.rubengb.kalena.ui.theme.KalenaShapes.art)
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
