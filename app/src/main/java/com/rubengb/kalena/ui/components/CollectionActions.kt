package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.launch

/** An album, a playlist or an artist, as a card shows it (for its long-press menu, 3.8.10). */
data class CollectionRef(
    val kind: Kind,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val artwork: ArtworkRef? = null,
    /** An album's artist, for «Ir al artista». */
    val artistId: String? = null,
) {
    enum class Kind { ALBUM, PLAYLIST, ARTIST }
}

/**
 * 3.8.10 (Rubén, 21-dic: «Mantener pulsado álbum/playlist», as Spotify, Apple Music and YouTube
 * Music): held, an album's, a playlist's or an artist's card opens this menu — play, shuffle, next,
 * to the queue, download and (an album) its artist —, in the sheet of each style (Material's or
 * Galaxy's, as a song's menu). The songs are fetched when an action is chosen.
 */
@Composable
fun CollectionActionsSheet(item: CollectionRef, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    // The app's own scope: the sheet (and its scope) is gone when the songs arrive.
    val scope = container.appScope
    val ctx = PlaybackContext(
        when (item.kind) { CollectionRef.Kind.ALBUM -> ContextType.ALBUM; CollectionRef.Kind.PLAYLIST -> ContextType.PLAYLIST; CollectionRef.Kind.ARTIST -> ContextType.ARTIST },
        item.id, item.title,
    )
    fun withSongs(shuffleArtist: Boolean = false, then: (List<Song>) -> Unit) {
        onDismiss()
        // On the main thread: the player (Media3's controller) is only spoken to there (the review).
        scope.launch(kotlinx.coroutines.Dispatchers.Main) {
            val songs = runCatching {
                when (item.kind) {
                    CollectionRef.Kind.ALBUM -> container.library.albumSongs(item.id)
                    CollectionRef.Kind.PLAYLIST -> container.library.playlistSongs(item.id)
                    CollectionRef.Kind.ARTIST -> container.library.artistSongs(item.id, shuffleArtist)
                }
            }.getOrNull()
            when {
                songs == null -> messenger.show("No se ha podido cargar")
                songs.isEmpty() -> messenger.show("No tiene canciones")
                else -> then(songs)
            }
        }
    }
    KalenaSheet(onDismiss, SheetHeader.Picture(item.artwork, item.title, item.subtitle)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            // Galaxy: its own header, as a song's menu (Material's is the sheet's).
            if (!LocalSheetTinted.current) {
                androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Artwork(
                        item.artwork, contentDescription = null, modifier = Modifier.size(56.dp), size = ArtSize.SMALL,
                        shape = if (item.kind == CollectionRef.Kind.ARTIST) androidx.compose.foundation.shape.CircleShape else com.rubengb.kalena.ui.theme.KalenaShapes.art,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        androidx.compose.material3.Text(item.title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = com.rubengb.kalena.ui.theme.Sonora.colors.textPrimary)
                        item.subtitle?.let { androidx.compose.material3.Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = com.rubengb.kalena.ui.theme.Sonora.colors.textSecondary) }
                    }
                }
                androidx.compose.material3.HorizontalDivider(color = com.rubengb.kalena.ui.theme.Sonora.colors.divider, modifier = Modifier.padding(vertical = 6.dp))
            }
            SheetAction(Icons.Rounded.PlayArrow, "Reproducir") { withSongs { container.player.play(it, 0, ctx) } }
            SheetAction(Icons.Rounded.Shuffle, "Aleatorio") { withSongs(shuffleArtist = true) { container.player.play(it, 0, ctx, shuffle = true) } }
            SheetAction(Icons.AutoMirrored.Rounded.PlaylistPlay, "Reproducir a continuación") {
                withSongs { container.player.playNext(it, ctx); messenger.show("Sonará a continuación") }
            }
            SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "Añadir a la cola") {
                withSongs { container.player.addToQueue(it, ctx); messenger.show("Añadido a la cola") }
            }
            if (item.kind != CollectionRef.Kind.ARTIST) SheetAction(Icons.Rounded.Download, "Descargar para escuchar sin conexión") {
                withSongs { songs ->
                    // As a whole (shown in Descargas as the album or playlist), as their pages do.
                    val c = com.rubengb.kalena.offline.OfflineCollection(
                        id = item.id,
                        type = if (item.kind == CollectionRef.Kind.ALBUM) com.rubengb.kalena.offline.OfflineCollection.Type.ALBUM else com.rubengb.kalena.offline.OfflineCollection.Type.PLAYLIST,
                        title = item.title, subtitle = item.subtitle, artwork = item.artwork,
                    )
                    scope.launch(kotlinx.coroutines.Dispatchers.Main) { container.offline.downloadCollection(c, songs) }
                    messenger.show(downloadStartedMessage(container.settings.current.downloadWifiOnly))
                }
            }
            if (item.kind == CollectionRef.Kind.ALBUM && item.artistId != null) SheetAction(Icons.Rounded.Person, "Ir al artista") {
                onDismiss(); navigator.openArtist(item.artistId)
            }
        }
    }
}

fun com.rubengb.kalena.domain.model.Album.asCollection() = CollectionRef(CollectionRef.Kind.ALBUM, id, title, artistLine.ifBlank { null }, artwork, artists.firstOrNull()?.id)
fun com.rubengb.kalena.domain.model.Playlist.asCollection() = CollectionRef(CollectionRef.Kind.PLAYLIST, id, name, null, artwork)
fun com.rubengb.kalena.domain.model.Artist.asCollection() = CollectionRef(CollectionRef.Kind.ARTIST, id, name, null, artwork)

/** Which card's menu is open (the app keeps one; [CollectionMenuSheet] draws it). */
class CollectionMenuState {
    var item by androidx.compose.runtime.mutableStateOf<CollectionRef?>(null)
    val open: (CollectionRef) -> Unit = { item = it }
}

/** Draws the open card's menu; put it inside everything the sheet needs (navigator, messenger…). */
@Composable
fun CollectionMenuSheet(state: CollectionMenuState) {
    state.item?.let { CollectionActionsSheet(it) { state.item = null } }
}

/** For a screen on its own (tests): its own state and sheet, drawn here. */
@Composable
fun rememberCollectionMenu(): (CollectionRef) -> Unit {
    val state = androidx.compose.runtime.remember { CollectionMenuState() }
    CollectionMenuSheet(state)
    return state.open
}

/** The app's long-press menu for cards (given by MainScaffold); nothing where it is not given. */
val LocalCollectionMenu = androidx.compose.runtime.staticCompositionLocalOf<((CollectionRef) -> Unit)?> { null }
