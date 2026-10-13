package com.rubengb.kalena.ui.song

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.rubengb.kalena.ui.components.withPages
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.data.repository.SongDetail
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.ui.components.AddToPlaylistSheet
import com.rubengb.kalena.ui.components.DetailHero
import com.rubengb.kalena.ui.components.DetailState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.FavoriteIconButton
import com.rubengb.kalena.ui.components.FileInfoRows
import com.rubengb.kalena.ui.components.InfoRow
import com.rubengb.kalena.ui.components.InfoSection
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.DetailSkeleton
import com.rubengb.kalena.ui.components.PlayButton
import com.rubengb.kalena.ui.components.QualityBadge
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.ui.theme.rememberArtworkColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SongViewModel(private val library: LibraryRepository, private val songId: String) : ViewModel() {
    private val _state = MutableStateFlow(DetailState<SongDetail>())
    val state: StateFlow<DetailState<SongDetail>> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = when (val r = outcome { library.song(songId) }) {
                is Outcome.Success -> DetailState(r.value, loading = false)
                is Outcome.Failure -> DetailState(null, loading = false, error = r.error)
            }
        }
    }
}

@Composable
fun SongScreen(songId: String, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val vm: SongViewModel = viewModel(key = "song_$songId") { SongViewModel(container.library, songId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var addToPlaylist by remember { mutableStateOf(false) }

    val detail = state.data
    when {
        detail == null && state.loading -> DetailSkeleton()
        detail == null -> state.error?.let { ErrorState(it, onRetry = vm::load) }
        else -> {
            val song = detail.song
            val colors = rememberArtworkColors(song.artwork)
            val isFav = rememberIsFavorite(song.id, song.isFavorite)
            if (addToPlaylist) AddToPlaylistSheet(listOf(song.id), onDismiss = { addToPlaylist = false })
            var lyricsPreview by remember(song.id) { mutableStateOf<String?>(null) }
            LaunchedEffect(song.id) {
                val r = container.lyrics.lyricsFor(song).let { j ->
                    container.lyrics.better(song, (j as? LyricsResult.Found)?.lyrics)?.let { LyricsResult.Found(it) } ?: j
                }
                lyricsPreview = when (r) {
                    is LyricsResult.Found -> buildString {
                        append(
                            when (r.lyrics.sync) {
                                LyricsSync.WORD -> if (r.lyrics.syllables) "Karaoke por sílabas" else "Sincronizada palabra por palabra"
                                LyricsSync.LINE -> "Sincronizada por líneas"
                                LyricsSync.NONE -> "Sin sincronizar"
                            }
                        )
                        append(" · fuente: ").append(r.lyrics.source)
                        if (r.lyrics.edited) append(" (editada)")
                        append("\n\n")
                        append(r.lyrics.lines.take(8).joinToString("\n") { it.text })
                        if (r.lyrics.lines.size > 8) append("\n…")
                    }
                    LyricsResult.NotFound -> "Esta canción no tiene letra en Jellyfin."
                    is LyricsResult.Error -> r.error.message
                }
            }
            var pickArtists by remember { mutableStateOf(false) }
            if (pickArtists) {
                com.rubengb.kalena.ui.components.ArtistPickerSheet(
                    song.artists,
                    onPick = { id -> pickArtists = false; navigator.openArtist(id) },
                    onDismiss = { pickArtists = false },
                )
            }
            val withPages = song.artists.withPages()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
                item(key = "hero") {
                    DetailHero(
                        artwork = song.artwork,
                        colors = colors,
                        title = song.title,
                        subtitle = song.artistLine,
                        meta = listOfNotNull(song.album, song.year?.toString(), formatDuration(song.durationMs)).joinToString(" · "),
                        onBack = navigator::back,
                        // Several artists: choose which one (as in Spotify).
                        onSubtitleClick = when {
                            withPages.size > 1 -> { { pickArtists = true } }
                            withPages.size == 1 -> { { navigator.openArtist(withPages.first().id!!) } }
                            else -> null
                        },
                        badges = {
                            AudioQualityFormatter.compactLabel(detail.file, null)?.let { QualityBadge(it, tint = Color.White.copy(alpha = 0.85f)) }
                        },
                    ) {
                        PlayButton(onClick = { container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title)) })
                        FavoriteIconButton(isFav, onToggle = { toggleFavorite(song.id, isFav) })
                        IconButton(onClick = { container.player.addToQueue(listOf(song)) }, modifier = Modifier.glass(CircleShape, 0.8f)) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Añadir a la cola", tint = Color.White)
                        }
                        IconButton(onClick = { addToPlaylist = true }, modifier = Modifier.glass(CircleShape, 0.8f)) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Añadir a una playlist", tint = Color.White)
                        }
                    }
                }
                item(key = "details") {
                    Column(
                        Modifier
                            .padding(horizontal = 20.dp)
                            .fillMaxWidth()
                            .glass(KalenaShapes.container)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        InfoSection("Canción", null) {
                            song.album?.let { album ->
                                Row(
                                    Modifier.fillMaxWidth().then(
                                        if (song.albumId != null) Modifier.clickable(role = Role.Button) { navigator.openAlbum(song.albumId) } else Modifier
                                    )
                                ) { InfoRow("Álbum", album) }
                            }
                            song.trackNumber?.let { InfoRow("Pista", listOfNotNull(song.discNumber?.let { d -> "Disco $d" }, "Pista $it").joinToString(" · ")) }
                            InfoRow("Duración", formatDuration(song.durationMs))
                            InfoRow("Reproducciones", song.playCount.toString())
                            song.trackGainDb?.let { InfoRow("Ganancia de pista", String.format(java.util.Locale.US, "%+.2f dB", it)) }
                            song.albumGainDb?.let { InfoRow("Ganancia de álbum", String.format(java.util.Locale.US, "%+.2f dB", it)) }
                        }
                        detail.file?.let { file ->
                            InfoSection("Archivo", "Información del archivo analizada por Jellyfin (ffprobe)") { FileInfoRows(file) }
                        } ?: Text(
                            "Jellyfin no ha proporcionado información técnica de este archivo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Sonora.colors.textTertiary,
                            fontWeight = Sonora.lightWeight,
                        )
                    }
                }
                item(key = "lyrics") {
                    Column(
                        Modifier
                            .padding(20.dp)
                            .fillMaxWidth()
                            .glass(KalenaShapes.container)
                            .padding(16.dp)
                    ) {
                        Text("Letra", style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            lyricsPreview ?: "Cargando…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Sonora.colors.textSecondary,
                            fontWeight = Sonora.lightWeight,
                        )
                    }
                }
            }
        }
    }
}
