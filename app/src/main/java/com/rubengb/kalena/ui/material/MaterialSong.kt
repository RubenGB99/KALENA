package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.ui.components.AddToPlaylistSheet
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.FileInfoRows
import com.rubengb.kalena.ui.components.withPages
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.song.SongViewModel
import com.rubengb.kalena.ui.song.songLyricsPreview

/**
 * A song's page («Información») in style Material (3.1.3, Rubén 10-nov): the same as Galaxy's —
 * cover, title, artists (to their page), what to do with it, its details, its file as Jellyfin
 * read it and its lyrics — in Material's pieces: the page bar, the cover with Expressive's
 * corners, Material's buttons and Ajustes' groups.
 */
@Composable
fun MaterialSongScreen(
    songId: String,
    contentPadding: PaddingValues,
    /** The song as if loaded (pictures of the screen in the tests). */
    shown: com.rubengb.kalena.data.repository.SongDetail? = null,
) {
    // 3.6.90 (Rubén, 15-dic): the page in its own cover's colours, buttons included, as an album's
    // (its background already was; its buttons took the screens' fixed colour).
    val container = LocalAppContainer.current
    val vm: SongViewModel = viewModel(key = "song_$songId") { SongViewModel(container.library, songId) }
    val state by vm.state.collectAsStateWithLifecycle()
    MaterialPageTheme((shown ?: state.data)?.song?.artwork) { MaterialSongContent(songId, contentPadding, shown) }
}

@Composable
private fun MaterialSongContent(
    songId: String,
    contentPadding: PaddingValues,
    shown: com.rubengb.kalena.data.repository.SongDetail?,
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val scheme = MaterialTheme.colorScheme
    val vm: SongViewModel = viewModel(key = "song_$songId") { SongViewModel(container.library, songId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var addToPlaylist by remember { mutableStateOf(false) }
    var pickArtists by remember { mutableStateOf(false) }

    // The new Material (16-nov): the song's page over its cover's colours, as its album's and the
    // player (until they are known, what plays; then they fade in, MaterialCoverStage).
    Box(Modifier.fillMaxSize()) {
    MaterialCoverStage(rememberCoverLights((shown ?: state.data)?.song?.artwork), height = 640.dp)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        MaterialPageBar("Canción", navigator::back)
        val detail = shown ?: state.data
        if (detail == null) {
            Box(Modifier.fillMaxWidth().padding(top = 64.dp), contentAlignment = Alignment.Center) {
                if (state.loading) com.rubengb.kalena.ui.components.Spinner(color = scheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.error?.message ?: "No se ha podido cargar la canción", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
                    MaterialButton("Reintentar", "refresh", filled = false, onClick = vm::load, modifier = Modifier.padding(top = 16.dp), height = 48.dp)
                }
            }
            return@Column
        }
        val song = detail.song
        val isFav = rememberIsFavorite(song.id, song.isFavorite)
        if (addToPlaylist) AddToPlaylistSheet(listOf(song.id), onDismiss = { addToPlaylist = false })
        if (pickArtists) com.rubengb.kalena.ui.components.ArtistPickerSheet(song.artists, onPick = { id -> pickArtists = false; navigator.openArtist(id) }, onDismiss = { pickArtists = false })
        var lyrics by remember(song.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(song.id) { lyrics = songLyricsPreview(container, song) }
        val withPages = song.artists.withPages()

        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = centredSide(maxWidth, 640.dp)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = side, end = side, bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
            item(key = "hero") {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(COVER).clip(RoundedCornerShape(28.dp)), size = ArtSize.LARGE, shape = RoundedCornerShape(28.dp))
                    Text(
                        song.title, style = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(750), fontSize = 26.sp, lineHeight = 32.sp),
                        color = scheme.onSurface, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 20.dp).widthIn(max = 560.dp),
                    )
                    Text(
                        song.artistLine, style = MaterialTheme.typography.titleMedium, color = scheme.primary, textAlign = TextAlign.Center, maxLines = 2,
                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = withPages.isNotEmpty(), role = Role.Button) {
                            if (withPages.size > 1) pickArtists = true else withPages.firstOrNull()?.id?.let(navigator::openArtist)
                        }.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Text(
                        listOfNotNull(song.album, song.year?.toString(), formatDuration(song.durationMs)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            item(key = "actions") {
                // Rubén, 11-nov, 00:17-00:21: «Reproduci» on his phone (narrow, large text), and no
                // button on a row of its own: always in one row; when tight, its sides narrower and,
                // if still needed, smaller letters (never cut).
                val needed = materialButtonWidth("Reproducir") + (56.dp + 8.dp) * 3
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                    val sides = if (maxWidth >= needed) 24.dp else 16.dp
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MaterialButton(
                            "Reproducir", "play_arrow", filled = true, iconFill = true, modifier = Modifier.weight(1f),
                            sides = sides,
                            onClick = { container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title)) },
                        )
                        RoundAction(if (isFav) "favorite" else "favorite_border", if (isFav) "Quitar de favoritos" else "Añadir a favoritos", on = isFav) { toggleFavorite(song.id, isFav) }
                        RoundAction("queue_music", "Añadir a la cola") { container.player.addToQueue(listOf(song)) }
                        RoundAction("playlist_add", "Añadir a una playlist") { addToPlaylist = true }
                    }
                }
            }
            item(key = "song") {
                MaterialSettingsHeading("Detalles")
                InfoGroup {
                    song.album?.let { album -> InfoLine("Álbum", album, onClick = song.albumId?.let { id -> { navigator.openAlbum(id) } }) }
                    song.trackNumber?.let { InfoLine("Pista", listOfNotNull(song.discNumber?.let { d -> "Disco $d" }, "Pista $it").joinToString(" · ")) }
                    InfoLine("Duración", formatDuration(song.durationMs))
                    InfoLine("Reproducciones", song.playCount.toString())
                    song.trackGainDb?.let { InfoLine("Ganancia de pista", String.format(java.util.Locale.US, "%+.2f dB", it)) }
                    song.albumGainDb?.let { InfoLine("Ganancia de álbum", String.format(java.util.Locale.US, "%+.2f dB", it)) }
                }
            }
            item(key = "file") {
                MaterialSettingsHeading("Archivo")
                InfoGroup {
                    val file = detail.file
                    if (file != null) FileInfoRows(file) { l, v -> InfoLine(l, v) }
                    else Text("Jellyfin no ha dado información técnica de este archivo.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                }
                if (detail.file != null) MaterialSettingsNote("Tal como lo analizó Jellyfin.")
            }
            item(key = "lyrics") {
                MaterialSettingsHeading("Letra")
                InfoGroup {
                    Text(lyrics ?: "Cargando…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                }
            }
        }
        }
    }
    }
}

private val COVER: Dp = 240.dp

/** A round tonal action of 56 (on: filled in primary). */
@Composable
private fun RoundAction(icon: String, label: String, on: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // 3.8.5: Material 3 Expressive's filled icon button, 56 (pressed, the circle squares up).
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.FilledIconButton(
        onClick = onClick,
        shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
        interactionSource = press,
        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
            containerColor = if (on) scheme.primary else scheme.secondaryContainer,
            contentColor = if (on) scheme.onPrimary else scheme.onSecondaryContainer,
        ),
        modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(56.dp).pressOf(press) }.semantics { contentDescription = label },
    ) { MSym(icon, fill = on, tint = if (on) scheme.onPrimary else scheme.onSecondaryContainer) }
}

/** Ajustes' group: rows on surface-container with 24 corners. */
@Composable
private fun InfoGroup(content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 8.dp)) { content() }
}

/** A detail: its name on the left, its value on the right (tappable when it opens something). */
@Composable
private fun InfoLine(label: String, value: String, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick) else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = if (onClick != null) scheme.primary else scheme.onSurface, textAlign = TextAlign.End, modifier = Modifier.weight(0.55f))
    }
}
