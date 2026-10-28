package com.rubengb.kalena.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.settings.Pin
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.offline.OfflineCollection
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.launch

/*
 * Phase 6 of Inmersivo's reform (Rubén, 28-oct): long-pressing an album, playlist or artist card
 * anywhere opens Apple Music's context menu, the same glass panel as the «⋯» ones, growing out of
 * the card's cover and going back into it. Galaxy and Coche keep their cards as they were.
 */

/** What a card's menu is about. */
sealed interface MenuTarget {
    data class OfAlbum(val album: Album) : MenuTarget
    data class OfPlaylist(val playlist: Playlist) : MenuTarget
    data class OfArtist(val artist: Artist) : MenuTarget
}

/**
 * A card's long press in Inmersivo: opens [target]'s menu (composed here while open). Null where
 * cards have no such menu (Galaxy, Coche, inside a sheet).
 */
@Composable
fun rememberCardMenu(target: MenuTarget): (() -> Unit)? {
    val host = LocalMenuHost.current
    if (host == null || !tintedMenus()) return null
    var open by remember { mutableStateOf(false) }
    var genre by remember { mutableStateOf(false) }
    if (open) CardMenu(host, target, onDismiss = { open = false }, onGenre = { genre = true })
    if (genre && target is MenuTarget.OfAlbum) {
        com.rubengb.kalena.ui.search.AlbumGenreSheet(target.album.id, target.album.title, onDismiss = { genre = false })
    }
    return remember { { open = true } }
}

@Composable
private fun CardMenu(host: MenuHost, target: MenuTarget, onDismiss: () -> Unit, onGenre: () -> Unit) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val spots = com.rubengb.kalena.ui.navigation.LocalArtSpots.current
    val downloadedCollections = LocalDownloadedCollections.current

    /** The songs of [target], in order (an artist's shuffled when [shuffle]). */
    suspend fun songs(shuffle: Boolean = false): List<Song> = when (target) {
        is MenuTarget.OfAlbum -> container.library.albumSongs(target.album.id)
        is MenuTarget.OfPlaylist -> container.library.playlistSongs(target.playlist.id)
        is MenuTarget.OfArtist -> container.library.artistSongs(target.artist.id, shuffle)
    }
    val context = when (target) {
        is MenuTarget.OfAlbum -> PlaybackContext(ContextType.ALBUM, target.album.id, target.album.title)
        is MenuTarget.OfPlaylist -> PlaybackContext(ContextType.PLAYLIST, target.playlist.id, target.playlist.name)
        is MenuTarget.OfArtist -> PlaybackContext(ContextType.ARTIST, target.artist.id, target.artist.name)
    }
    fun withSongs(shuffle: Boolean = false, then: (List<Song>) -> Unit) {
        onDismiss()
        scope.launch {
            when (val r = outcome { songs(shuffle) }) {
                is Outcome.Success -> if (r.value.isEmpty()) messenger.show("No tiene canciones disponibles") else then(r.value)
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
    val pin = when (target) {
        is MenuTarget.OfAlbum -> Pin(Pin.Kind.ALBUM, target.album.id, target.album.title, target.album.artistLine.ifBlank { null }, target.album.artwork)
        is MenuTarget.OfPlaylist -> Pin(Pin.Kind.PLAYLIST, target.playlist.id, target.playlist.name, null, target.playlist.artwork, target.playlist.localCoverPath)
        is MenuTarget.OfArtist -> Pin(Pin.Kind.ARTIST, target.artist.id, target.artist.name, null, target.artist.artwork)
    }
    val quick = listOf(
        MenuQuick("Reproducir", Icons.Rounded.PlayArrow) { withSongs { container.player.play(it, 0, context) } },
        MenuQuick("Aleatorio", Icons.Rounded.Shuffle) { withSongs(shuffle = true) { container.player.play(it, 0, context, shuffle = true) } },
        rememberPinQuick(pin, onDone = onDismiss),
    )
    AnchoredMenu(host, onDismiss, quick, cover = { p -> spots?.coverAt(p) }) {
        Row(Icons.AutoMirrored.Rounded.PlaylistPlay, "Reproducir a continuación") { withSongs { container.player.playNext(it) } }
        Row(Icons.AutoMirrored.Rounded.QueueMusic, "Añadir a la cola") { withSongs { container.player.addToQueue(it) } }
        val collection = when (target) {
            is MenuTarget.OfAlbum -> OfflineCollection(target.album.id, OfflineCollection.Type.ALBUM, target.album.title, target.album.artistLine, target.album.artwork)
            is MenuTarget.OfPlaylist -> OfflineCollection(target.playlist.id, OfflineCollection.Type.PLAYLIST, target.playlist.name, null, target.playlist.artwork, target.playlist.localCoverPath)
            is MenuTarget.OfArtist -> null
        }
        if (collection != null) {
            KalenaMenuDivider()
            if (collection.id in downloadedCollections) {
                Row(Icons.Rounded.DeleteOutline, "Eliminar descarga") {
                    onDismiss()
                    scope.launch {
                        container.offline.removeCollection(collection.id)
                        messenger.show("Descarga eliminada")
                    }
                }
            } else {
                Row(Icons.Rounded.Download, "Descargar") {
                    withSongs { songs ->
                        scope.launch {
                            container.offline.downloadCollection(collection, songs)
                            messenger.show(downloadStartedMessage(container.settings.current.downloadWifiOnly))
                        }
                    }
                }
            }
        }
        if (target is MenuTarget.OfAlbum) {
            KalenaMenuDivider()
            target.album.artists.firstOrNull { it.id != null }?.let { artist ->
                Row(Icons.Rounded.Person, "Ir al artista") {
                    onDismiss()
                    navigator.openArtist(artist.id!!)
                }
            }
            // Its genre in Buscar, chosen by hand (Rubén, 28-oct).
            Row(androidx.compose.material.icons.Icons.Rounded.Sell, "Género") {
                onDismiss()
                onGenre()
            }
        }
    }
}

@Composable
private fun Row(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    PopupMenuRow(
        text = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = null,
        enabled = true,
    )
}
