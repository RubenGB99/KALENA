package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.core.pluralEs
import com.rubengb.kalena.data.network.ConnectionState
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.offline.OfflineCollection
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.LocalDownloadedIds
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.offline.formatBytes

/**
 * «Sin conexión» / «Descargas» in style Material (3.1.3, Rubén 10-nov: «edita la pantalla esta
 * también a Material»): what is downloaded, playable without Jellyfin, with Biblioteca's pieces —
 * the title as every tab's, the library's line tabs, Material's song rows and buttons — and no
 * explanation under the title (Rubén: «quita la explicación»); only «Reintentar» while Jellyfin
 * cannot be reached. Galaxy keeps its own ([com.rubengb.kalena.ui.offline.OfflineScreen]).
 */
@Composable
fun MaterialOfflineScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val scheme = MaterialTheme.colorScheme
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val all by container.offline.songs.collectAsStateWithLifecycle()
    val collections by container.offline.collections.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val online = connection is ConnectionState.Connected
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val completed = remember(all) { container.offline.completedSongs() }
    val pending = all.values.filter { it.pending }
    val failed = all.values.count { it.failed }
    val totalBytes = all.values.filter { it.completed }.sumOf { it.bytes }
    val albums = collections.filter { it.type == OfflineCollection.Type.ALBUM }
    val playlists = collections.filter { it.type == OfflineCollection.Type.PLAYLIST }
    val context = PlaybackContext(ContextType.LIBRARY, title = "Sin conexión")
    PickableSongs(completed.takeIf { tab == 0 }) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val picks = LocalPickScope.current
    androidx.compose.runtime.LaunchedEffect(tab) { picks?.end() }
    // On a tablet the column stays as wide as a phone's list would want, centred.
    val side = centredSide(maxWidth)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (online) "Descargas" else "Sin conexión",
                style = MaterialTitles.screen(tablet), color = scheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (!online) MaterialButton("Reintentar", "refresh", filled = false, onClick = { container.endpoints.refresh() }, height = 40.dp)
        }
        Text(
            "${pluralEs(completed.size, "canción", "canciones")} · ${formatBytes(totalBytes)}",
            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = side),
        )
        if (pending.isNotEmpty()) {
            val waiting = container.offline.isWaitingForWifi()
            val progress = pending.map { it.percent }.average().toFloat() / 100f
            Column(Modifier.padding(horizontal = side, vertical = 8.dp)) {
                Text(
                    if (waiting) "${pending.size} pendientes · esperando una red Wi-Fi" else "Descargando ${pending.size}…",
                    style = MaterialTheme.typography.labelLarge, color = scheme.primary,
                )
                com.rubengb.kalena.ui.components.LineProgress(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    color = scheme.primary, trackColor = scheme.secondaryContainer,
                )
            }
        }
        if (failed > 0) Text(
            "${pluralEs(failed, "descarga ha fallado", "descargas han fallado")}. Vuelve a intentarlo desde el menú de la canción.",
            style = MaterialTheme.typography.bodyMedium, color = scheme.error,
            modifier = Modifier.padding(horizontal = side, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        MaterialLineTabs(
            listOf("Canciones ${completed.size}", "Álbumes ${albums.size}", "Playlists ${playlists.size}"),
            tab, { tab = it }, tablet, start = side - 16.dp,
        )
        val bottom = PaddingValues(top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp)
        when (tab) {
            0 -> if (completed.isEmpty()) OfflineEmpty("download", "Nada descargado todavía", "En cualquier canción, álbum o playlist elige «Descargar para escuchar sin conexión».")
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
                item(key = "actions") {
                    Row(Modifier.padding(horizontal = side, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaterialButton("Reproducir", "play_arrow", filled = true, iconFill = true, onClick = { container.player.play(completed, 0, context) }, modifier = Modifier.weight(1f))
                        MaterialButton("Aleatorio", "shuffle", filled = false, onClick = { container.player.play(completed, 0, context, shuffle = true) }, modifier = Modifier.weight(1f))
                    }
                }
                items(completed, key = { it.id }) { song ->
                    MaterialSongRow(
                        song, listOfNotNull(song.artistLine.ifBlank { null }, song.album).joinToString(" · "),
                        current = player.current?.id == song.id,
                        onPlay = { container.player.play(completed, completed.indexOf(song), context, keepShuffle = true) },
                        modifier = Modifier.padding(horizontal = side - 4.dp),
                    ) {
                        if (song.durationMs > 0) Text(formatDuration(song.durationMs), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = scheme.onSurfaceVariant)
                    }
                }
            }
            1 -> Collections(albums, bottom, side, "album", "Sin álbumes descargados", onOpen = { navigator.openAlbum(it.id) }) { c ->
                container.player.play(container.offline.completedSongs(c.songIds), 0, PlaybackContext(ContextType.ALBUM, c.id, c.title))
            }
            else -> Collections(playlists, bottom, side, "queue_music", "Sin playlists descargadas", onOpen = { navigator.openPlaylist(it.id) }) { c ->
                container.player.play(container.offline.completedSongs(c.songIds), 0, PlaybackContext(ContextType.PLAYLIST, c.id, c.title))
            }
        }
    }
    }
    }
}

/** Nothing here: a big round tonal icon, a title and what to do. */
@Composable
private fun OfflineEmpty(icon: String, title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // 3.8.5: the cookie, as every other empty state of Material.
        Box(Modifier.popIn(turn = false).size(96.dp).clip(CookieShape).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
            MSym(icon, size = 40.dp, tint = scheme.onSecondaryContainer)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 360.dp).padding(top = 8.dp))
    }
}

/** Downloaded albums or playlists: cover, name, how many are on the phone, and play. */
@Composable
private fun Collections(
    list: List<OfflineCollection>,
    padding: PaddingValues,
    side: androidx.compose.ui.unit.Dp,
    icon: String,
    empty: String,
    onOpen: (OfflineCollection) -> Unit,
    onPlay: (OfflineCollection) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val downloaded = LocalDownloadedIds.current
    if (list.isEmpty()) {
        OfflineEmpty(icon, empty, "Ábrelo y elige «Descargar para escuchar sin conexión» en su menú.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        items(list, key = { it.id }) { c ->
            val done = c.songIds.count { it in downloaded }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = side - 4.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) { onOpen(c) }.padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Artwork(
                    c.artwork, localPath = c.localCover, contentDescription = null,
                    modifier = Modifier.size(56.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp),
                    mark = if (c.type == OfflineCollection.Type.PLAYLIST) com.rubengb.kalena.ui.components.CoverMark(c.title) else null,
                )
                Column(Modifier.weight(1f)) {
                    Text(c.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(c.subtitle, if (done < c.songIds.size) "$done/${c.songIds.size} descargadas" else pluralEs(done, "canción", "canciones")).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier.padding(end = 4.dp).size(40.dp).clip(CircleShape).background(if (done > 0) scheme.primary else scheme.surfaceContainerHigh)
                        .clickable(enabled = done > 0, role = Role.Button) { onPlay(c) }
                        .semantics { contentDescription = "Reproducir ${c.title} sin conexión" },
                    contentAlignment = Alignment.Center,
                ) { MSym("play_arrow", size = 22.dp, fill = true, tint = if (done > 0) scheme.onPrimary else scheme.onSurfaceVariant) }
            }
        }
    }
}

