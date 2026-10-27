package com.rubengb.kalena.ui.offline

import androidx.compose.foundation.clickable
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import com.rubengb.kalena.ui.components.FilledTonalButton
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import com.rubengb.kalena.ui.components.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.offline.OfflineCollection
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.Sonora

private enum class OfflineTab(val label: String) { SONGS("Canciones"), ALBUMS("Álbumes"), PLAYLISTS("Playlists") }

/**
 * "Disponible sin conexión": everything the user downloaded, playable without Jellyfin.
 * The list comes from the local download index, so it works in airplane mode too.
 */
@Composable
fun OfflineScreen(
    contentPadding: PaddingValues,
    /** Opened from Inmersivo's Biblioteca («Descargadas»): its back button. */
    onBack: (() -> Unit)? = null,
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val all by container.offline.songs.collectAsStateWithLifecycle()
    val collections by container.offline.collections.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }

    val completed = remember(all) { container.offline.completedSongs() }
    val pending = all.values.filter { it.pending }
    val failed = all.values.count { it.failed }
    val totalBytes = all.values.filter { it.completed }.sumOf { it.bytes }
    val albums = collections.filter { it.type == OfflineCollection.Type.ALBUM }
    val playlists = collections.filter { it.type == OfflineCollection.Type.PLAYLIST }
    val context = PlaybackContext(ContextType.LIBRARY, title = "Sin conexión")

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(top = if (onBack != null) com.rubengb.kalena.ui.theme.ImmersiveLibrary.HEADER_TOP else 8.dp)) {
            if (onBack != null) {
                Row(Modifier.height(com.rubengb.kalena.ui.theme.ImmersiveLibrary.HEADER_HEIGHT).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.rubengb.kalena.ui.library.ImmersiveBackButton(onBack)
                }
            }
            val connection by container.endpoints.state.collectAsStateWithLifecycle()
            val online = connection is com.rubengb.kalena.data.network.ConnectionState.Connected
            // Contextual screen: "Sin conexión" when Jellyfin is unreachable, "Descargas" when opened from the library.
            Text(if (online) "Descargas" else "Sin conexión", style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, "Sin conexión"), color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 20.dp))
            if (!online) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (connection is com.rubengb.kalena.data.network.ConnectionState.Offline) "El móvil no tiene conexión. Puedes escuchar lo que está guardado en el dispositivo."
                        else "No se puede conectar con Jellyfin. Puedes escuchar lo que está guardado en el dispositivo; se sigue intentando.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    com.rubengb.kalena.ui.components.TextButton(onClick = { container.endpoints.refresh() }) { Text("Reintentar") }
                }
            }
            Text(
                "${com.rubengb.kalena.core.pluralEs(completed.size, "canción", "canciones")} · ${formatBytes(totalBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Sonora.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (pending.isNotEmpty()) {
                val waiting = container.offline.isWaitingForWifi()
                val progress = pending.map { it.percent }.average().toFloat() / 100f
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        if (waiting) "${pending.size} pendientes · esperando una red Wi-Fi" else "Descargando ${pending.size}…",
                        style = MaterialTheme.typography.labelLarge,
                        color = Sonora.colors.accent,
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = Sonora.colors.accent,
                        trackColor = Sonora.colors.divider,
                    )
                }
            }
            if (failed > 0) {
                Text(
                    "${com.rubengb.kalena.core.pluralEs(failed, "descarga ha fallado", "descargas han fallado")}. Vuelve a intentarlo desde el menú de la canción.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.danger,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            ScrollableTabRow(
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
                contentColor = Sonora.colors.textPrimary,
                edgePadding = 12.dp,
                divider = {},
                indicator = { positions ->
                    if (tab < positions.size) {
                        TabRowDefaults.PrimaryIndicator(Modifier.tabIndicatorOffset(positions[tab]), color = Sonora.colors.accent, width = 28.dp)
                    }
                },
            ) {
                OfflineTab.entries.forEachIndexed { i, t ->
                    val count = when (t) {
                        OfflineTab.SONGS -> completed.size
                        OfflineTab.ALBUMS -> albums.size
                        OfflineTab.PLAYLISTS -> playlists.size
                    }
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text("${t.label} ($count)", style = MaterialTheme.typography.titleSmall) },
                        selectedContentColor = Sonora.colors.textPrimary,
                        unselectedContentColor = Sonora.colors.textTertiary,
                    )
                }
            }
        }
        when (OfflineTab.entries[tab]) {
            OfflineTab.SONGS -> if (completed.isEmpty()) {
                EmptyState(
                    "Nada descargado todavía",
                    "En cualquier canción, álbum o playlist elige «Descargar para escuchar sin conexión».",
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                    item(key = "actions") {
                        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FilledTonalButton(onClick = { container.player.play(completed, 0, context) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Reproducir")
                            }
                            FilledTonalButton(onClick = { container.player.play(completed, 0, context, shuffle = true) }) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Aleatorio")
                            }
                        }
                    }
                    items(completed, key = { it.id }) { song ->
                        SongRow(
                            song = song,
                            onClick = { container.player.play(completed, completed.indexOf(song), context) },
                            onMore = { sheetSong = song },
                            isCurrent = player.current?.id == song.id,
                            isPlaying = player.isPlaying,
                            subtitle = listOfNotNull(song.artistLine, song.album).joinToString(" · "),
                            onQueue = { container.player.addToQueue(listOf(song)) },
                        )
                    }
                }
            }
            OfflineTab.ALBUMS -> CollectionList(albums, contentPadding, "Sin álbumes descargados", onOpen = { navigator.openAlbum(it.id) }) { c ->
                container.player.play(container.offline.completedSongs(c.songIds), 0, PlaybackContext(ContextType.ALBUM, c.id, c.title))
            }
            OfflineTab.PLAYLISTS -> CollectionList(playlists, contentPadding, "Sin playlists descargadas", onOpen = { navigator.openPlaylist(it.id) }) { c ->
                container.player.play(container.offline.completedSongs(c.songIds), 0, PlaybackContext(ContextType.PLAYLIST, c.id, c.title))
            }
        }
    }
}

@Composable
private fun CollectionList(
    items: List<OfflineCollection>,
    contentPadding: PaddingValues,
    emptyTitle: String,
    onOpen: (OfflineCollection) -> Unit,
    onPlay: (OfflineCollection) -> Unit,
) {
    val downloaded = com.rubengb.kalena.ui.components.LocalDownloadedIds.current
    if (items.isEmpty()) {
        EmptyState(emptyTitle, "Ábrelo y elige «Descargar para escuchar sin conexión» en el menú «…».")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        items(items, key = { it.id }) { c ->
            val done = c.songIds.count { it in downloaded }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onOpen(c) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(
                    c.artwork,
                    localPath = c.localCover,
                    contentDescription = null,
                    modifier = Modifier.size(58.dp),
                    size = ArtSize.SMALL,
                    shape = KalenaShapes.art,
                    placeholderIcon = if (c.type == OfflineCollection.Type.ALBUM) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.QueueMusic,
                    mark = if (c.type == OfflineCollection.Type.PLAYLIST) com.rubengb.kalena.ui.components.CoverMark(c.title) else null,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.title, style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(c.subtitle, if (done < c.songIds.size) "$done/${c.songIds.size} descargadas" else com.rubengb.kalena.core.pluralEs(done, "canción", "canciones"))
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onPlay(c) }, enabled = done > 0) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir ${c.title} sin conexión", tint = Sonora.colors.accent)
                }
            }
        }
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(java.util.Locale("es", "ES"), "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "${bytes / (1L shl 20)} MB"
    else -> "${bytes / 1024} KB"
}
