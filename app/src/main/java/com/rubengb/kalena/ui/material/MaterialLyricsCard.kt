package com.rubengb.kalena.ui.material

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.ui.player.LyricsPreview

/**
 * Style Material's lyrics card in the player (prototype, 2-nov): «LETRA» and the line being sung
 * (two at most), on the scheme's container with Expressive's 28 corners; a touch opens the whole
 * lyrics. Always the same height, with or without lyrics (a fixed slot: nothing above it moves
 * when they arrive or the song changes); a song Jellyfin knows has none says so.
 */
@Composable
fun MaterialLyricsCard(
    lyrics: Lyrics?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** Jellyfin says this song has no lyrics (false), has them (true) or does not know (null). */
    hasLyrics: Boolean? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceContainer)
            .clickable(enabled = lyrics != null, role = Role.Button, onClickLabel = "Ver letra completa", onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text("LETRA", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.6.sp), color = scheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(LINES_HEIGHT), contentAlignment = Alignment.TopStart) {
            Crossfade(lyrics, label = "lyricsCard") { l ->
                // While they load, nothing (never «sin letra» for a song that has it).
                if (l != null) LyricsPreview(l, onOpen = onOpen)
                else if (hasLyrics == false) Text("Sin letra para esta canción", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Two lines of the preview (its bold title style, 24 sp each) and its own small margins. */
private val LINES_HEIGHT = 56.dp
