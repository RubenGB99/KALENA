package com.rubengb.kalena.ui.material

import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.AddToPlaylistSheet
import com.rubengb.kalena.ui.components.ArtistPickerSheet
import com.rubengb.kalena.ui.components.downloadStartedMessage
import com.rubengb.kalena.ui.components.withPages
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import kotlinx.coroutines.launch

/**
 * What a song's menu offers in style Material (3.0.1, Rubén: «menús nuevos con opciones que tengan
 * sentido en cada parte», instead of the old sheet), in the prototype's pop-up menu: play it next,
 * add it to the queue or a playlist, like it, download it, go to its album or artist (not to the
 * page it is already on), take it out of the playlist it is in, and its information. [extra] goes
 * first (e.g. the player's timer).
 */
class SongMenu(val entries: List<MenuEntry>, val dialogs: @Composable () -> Unit)

@Composable
fun rememberSongMenu(
    song: Song,
    /** On the album's own page: no «Ir al álbum». */
    onAlbumPage: Boolean = false,
    /** On an artist's page (their id): no «Ir al artista» for them. */
    onArtistPage: String? = null,
    /** Inside a playlist: «Quitar de esta playlist». */
    onRemoveFromPlaylist: (() -> Unit)? = null,
    extra: List<MenuEntry> = emptyList(),
    /** Off where its row has no circle to choose it with (an artist's columns of four). */
    pickable: Boolean = true,
): SongMenu {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val pick = LocalPickScope.current.takeIf { pickable }
    var addTo by remember { mutableStateOf(false) }
    var pickArtist by remember { mutableStateOf(false) }
    var editSong by remember { mutableStateOf(false) }
    var editLyrics by remember { mutableStateOf(false) }
    var syncLyrics by remember { mutableStateOf(false) }
    // As the old menu (SongActions): «Editar canción» for administrators, «Editar letra» for those
    // who may manage lyrics in Jellyfin; none in the car («Versión de la letra» went in 3.1.10: lyrics
    // come only from lrc.red, one version). Rubén, 5-nov: «no puedo editar las letras, no tengo la opción».
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val largeScreen = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    val notInCar = settings.effectiveScreenMode(largeScreen) != com.rubengb.kalena.data.settings.ScreenMode.CAR
    val fav = rememberIsFavorite(song.id, song.isFavorite)
    val toggleFav = rememberFavoriteToggler()
    val offline by container.offline.songs.collectAsStateWithLifecycle()
    val downloaded = offline[song.id]
    val artists = song.artists.withPages().filter { it.id != onArtistPage }
    val entries = buildList {
        addAll(extra)
        add(MenuEntry("playlist_play", "Reproducir a continuación") { container.player.playNext(listOf(song)); messenger.show("«${song.title}» sonará a continuación") })
        add(MenuEntry("queue_music", "Añadir a la cola") { container.player.addToQueue(listOf(song)); messenger.show("«${song.title}» añadida a la cola") })
        add(MenuEntry("playlist_add", "Añadir a una playlist") { addTo = true })
        // Several at once (3.19.25), where the list lets them be chosen.
        pick?.let { add(MenuEntry("check_circle", "Seleccionar") { it.start(song) }) }
        onRemoveFromPlaylist?.let { add(MenuEntry("playlist_remove", "Quitar de esta playlist", onClick = it)) }
        if (com.rubengb.kalena.ui.theme.Sonora.visual.favorites) add(MenuEntry("favorite", if (fav) "Quitar de Me gusta" else "Me gusta", checked = fav) { toggleFav(song.id, fav) })
        if (downloaded != null) add(MenuEntry("delete", if (downloaded.completed) "Quitar descarga" else "Cancelar descarga") {
            scope.launch { container.offline.removeSong(song.id); messenger.show("Descarga eliminada") }
        }) else add(MenuEntry("download", "Descargar") {
            scope.launch { container.offline.downloadSongs(listOf(song)); messenger.show(downloadStartedMessage(container.settings.current.downloadWifiOnly)) }
        })
        if (!onAlbumPage) song.albumId?.let { id -> add(MenuEntry("album", "Ir al álbum") { navigator.openAlbum(id) }) }
        when {
            artists.size > 1 -> add(MenuEntry("person", "Ir a los artistas") { pickArtist = true })
            artists.size == 1 -> add(MenuEntry("person", "Ir al artista") { navigator.openArtist(artists.first().id!!) })
        }
        if (profile?.canManageLyrics == true && notInCar) add(MenuEntry("lyrics", "Editar letra") { editLyrics = true })
        // «Sincronizar letra» (3.6.8, Jorge, 26-nov): for everyone, as Galaxy's.
        if (notInCar && song.hasLyrics != false && !com.rubengb.kalena.data.radio.Radio.isRadio(song.id)) add(MenuEntry("sync", "Sincronizar letra") { syncLyrics = true })
        if (profile?.isAdministrator == true && notInCar) add(MenuEntry("edit", "Editar canción") { editSong = true })
        add(MenuEntry("info", "Información") { navigator.openSong(song.id) })
    }
    return SongMenu(entries) {
        if (addTo) AddToPlaylistSheet(songIds = listOf(song.id), onDismiss = { addTo = false })
        if (editSong) com.rubengb.kalena.ui.edit.SongEditDialog(song, onDismiss = { editSong = false })
        if (editLyrics) com.rubengb.kalena.ui.edit.LyricsEditDialog(song, onDismiss = { editLyrics = false })
        if (syncLyrics) com.rubengb.kalena.ui.player.LyricsSyncSheet(song, onDismiss = { syncLyrics = false })
        if (pickArtist) ArtistPickerSheet(song.artists, onPick = { id -> pickArtist = false; navigator.openArtist(id) }, onDismiss = { pickArtist = false })
    }
}

/**
 * A song row's ⋮ with its menu (growing from it). [open] / [onOpenChange] let a long press on the
 * row open the same menu.
 */
@Composable
fun SongMenuButton(menu: SongMenu, open: Boolean, onOpenChange: (Boolean) -> Unit) {
    menu.dialogs()
    Box {
        IconButton48("more_vert", "Más opciones") { onOpenChange(true) }
        MaterialMenu(open, { onOpenChange(false) }, menu.entries, look = MenuLook.GROUPED)
    }
}

/** A row that plays on a tap and opens its song's menu on a long press. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.songRowClicks(onPlay: () -> Unit, onMenu: () -> Unit): Modifier =
    combinedClickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onPlay, onLongClickLabel = "Más opciones", onLongClick = onMenu)

/**
 * A song in a list (Biblioteca, Buscar): the cover 52 with 10 corners, the title (primary while it
 * sounds) and [subtitle], [trailing] (downloaded mark, length) and its ⋮; a tap plays it, a long
 * press opens its menu.
 */
@Composable
fun MaterialSongRow(
    song: Song,
    subtitle: String,
    current: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    menuExtra: List<MenuEntry> = emptyList(),
    /** The cover's size (Biblioteca's views: smaller, or none in the plain list). */
    art: androidx.compose.ui.unit.Dp? = 52.dp,
    trailing: @Composable () -> Unit = {},
) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val menu = rememberSongMenu(song, extra = menuExtra)
    MaterialSongSwipe(song, modifier, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(scheme.primary.copy(alpha = 0.14f * pickedAlpha(song)))
            .pickClicks(song, Modifier.songRowClicks(onPlay = onPlay, onMenu = { open = true }))
            .padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
    ) {
        // (Nothing at all with no cover and no circle: it took its 14 of air.)
        if (art != null || pickLeadHere()) androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        PickLead(song)
        if (art != null) com.rubengb.kalena.ui.components.Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(art), size = com.rubengb.kalena.ui.components.ArtSize.SMALL, shape = androidx.compose.foundation.shape.RoundedCornerShape(if (art < 52.dp) 8.dp else 10.dp))
        }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(song.title, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, color = if (current) scheme.primary else scheme.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            androidx.compose.material3.Text(subtitle, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        trailing()
        PickTail(menu, open) { open = it }
    }
    }
}

/**
 * Material's song rows swipe like Kalena's and Galaxy's (what each side does, from Ajustes):
 * Jorge, 17-nov, «las opciones al deslizar no funcionan en Material». The action's colour shows
 * only where the row has moved away, in the row's own [shape].
 */
@Composable
fun MaterialSongSwipe(song: com.rubengb.kalena.domain.model.Song, modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape, content: @Composable () -> Unit) {
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    val fav = rememberIsFavorite(song.id, song.isFavorite)
    val toggleFav = rememberFavoriteToggler()
    com.rubengb.kalena.ui.components.SongSwipe(
        song = song,
        isFavorite = fav,
        onQueue = { container.player.addToQueue(listOf(song)) },
        onToggleFavorite = { toggleFav(song.id, fav) },
        modifier = modifier,
        reveal = true,
        shape = shape,
        enabled = LocalPickScope.current?.picking != true,
        content = content,
    )
}
