package com.rubengb.sonora.ui.car

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.sonora.core.AppError
import com.rubengb.sonora.core.Outcome
import com.rubengb.sonora.core.outcome
import com.rubengb.sonora.core.pluralEs
import com.rubengb.sonora.domain.model.Playlist
import com.rubengb.sonora.ui.components.ArtSize
import com.rubengb.sonora.ui.components.Artwork
import com.rubengb.sonora.ui.components.EmptyState
import com.rubengb.sonora.ui.components.ErrorState
import com.rubengb.sonora.ui.components.SkeletonBox
import com.rubengb.sonora.ui.components.SonoraWordmark
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalNavigator
import com.rubengb.sonora.ui.theme.KalenaShapes
import com.rubengb.sonora.ui.theme.Sonora

/**
 * Car mode: the Kalena header and the user's playlists as big, easy-to-hit cards. Opening one
 * shows the usual playlist screen; the mini-player and the profile live at the bottom.
 */
@Composable
fun CarHomeScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        when (val r = outcome { container.library.playlists() }) {
            is Outcome.Success -> { playlists = r.value; error = null }
            is Outcome.Failure -> error = r.error
        }
    }
    // Created, renamed or deleted playlists show up at once.
    LaunchedEffect(Unit) { container.playlists.changes.collect { reload++ } }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 240.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            SonoraWordmark(Modifier.statusBarsPadding().padding(top = 12.dp, bottom = 8.dp), home = true)
        }
        val list = playlists
        when {
            list == null && error != null -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                ErrorState(error!!, onRetry = { reload++ })
            }
            list == null -> items(3, key = { "sk$it" }) {
                SkeletonBox(Modifier.fillMaxWidth().aspectRatio(1.5f), KalenaShapes.art)
            }
            list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState("Sin playlists", "Crea tus playlists en Kalena o en Jellyfin y aparecerán aquí.")
            }
            else -> items(list, key = { it.id }) { playlist ->
                CarPlaylistCard(playlist) { navigator.openPlaylist(playlist.id) }
            }
        }
    }
}

@Composable
private fun CarPlaylistCard(playlist: Playlist, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Abrir playlist", onClick = onClick)
            .semantics(mergeDescendants = true) {},
    ) {
        Artwork(
            ref = playlist.artwork,
            localPath = playlist.localCoverPath,
            contentDescription = "Portada de la playlist ${playlist.name}",
            modifier = Modifier.fillMaxWidth().aspectRatio(1.5f),
            size = ArtSize.LARGE,
            shape = KalenaShapes.art,
            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            playlist.name,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = Sonora.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        playlist.songCount?.let {
            Text(pluralEs(it, "canción", "canciones"), style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textSecondary)
        }
    }
}
