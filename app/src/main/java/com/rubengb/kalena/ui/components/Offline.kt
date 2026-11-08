package com.rubengb.kalena.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.offline.OfflineCollection
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/** Ids of songs downloaded for offline listening (provided once at the app root). */
val LocalDownloadedIds = compositionLocalOf<Set<String>> { emptySet() }

/** Ids of the songs that are in some playlist: the check after «⋮» (Jorge's review of 2.57.0). */
val LocalPlaylistSongIds = compositionLocalOf<Set<String>> { emptySet() }

/** In how many of your playlists each song is (see PlaylistMembership.songCounts). */
val LocalPlaylistSongCounts = compositionLocalOf<Map<String, Int>> { emptyMap() }

/** Ids of albums / playlists the user marked for offline listening. */
val LocalDownloadedCollections = compositionLocalOf<Set<String>> { emptySet() }

/** "Descargar para escuchar sin conexión" / "Eliminar descarga" entry for an album or playlist menu. */
@Composable
fun OfflineCollectionMenuItem(collection: OfflineCollection, songs: List<Song>, onDone: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val downloaded = collection.id in LocalDownloadedCollections.current
    if (downloaded) {
        DropdownMenuItem(
            text = { Text("Eliminar descarga") },
            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
            onClick = {
                onDone()
                scope.launch {
                    container.offline.removeCollection(collection.id)
                    messenger.show("Descarga eliminada")
                }
            },
        )
    } else {
        DropdownMenuItem(
            text = { Text("Descargar para escuchar sin conexión") },
            leadingIcon = { Icon(Icons.Rounded.Download, null) },
            enabled = songs.isNotEmpty(),
            onClick = {
                onDone()
                scope.launch {
                    container.offline.downloadCollection(collection, songs)
                    messenger.show(downloadStartedMessage(container.settings.current.downloadWifiOnly))
                }
            },
        )
    }
}

/** Small "available offline" badge for detail headers, with the download progress while pending. */
@Composable
fun OfflineBadge(songIds: List<String>, collectionId: String) {
    if (collectionId !in LocalDownloadedCollections.current || songIds.isEmpty()) return
    val done = songIds.count { it in LocalDownloadedIds.current }
    val label = if (done >= songIds.size) "Sin conexión" else "Descargando $done/${songIds.size}"
    QualityPill(TagLead.Symbol(Icons.Rounded.DownloadDone), label)
}

/** «En una playlist», «En 2 playlists»… for screen readers. */
fun inPlaylistsLabel(n: Int): String = if (n == 1) "En una playlist" else "En $n playlists"
