package com.rubengb.kalena.watch

import android.app.Activity
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.derivedStateOf
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.input.RemoteInputIntentHelper
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind
import com.rubengb.kalena.wearlink.WearState

/**
 * «Inicio»: the logo, «Buscar» and the playlists in the phone's order, with their covers; the
 * one playing stands out. Tapping one opens its screen.
 */
@Composable
fun HomeScreen(ui: WatchUi, onSearch: () -> Unit, onOpen: (WearItem) -> Unit, onNowPlaying: () -> Unit, onRetry: () -> Unit) {
    val list = rememberScalingLazyListState()
    val state = ui.state
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { KalenaLogo(height = 26.dp) }
            item { Pill(onClick = onSearch) { Icon(Icons.Rounded.Search, null, tint = Color.White); Spacer(Modifier.width(8.dp)); Text("Buscar", fontSize = 18.sp) } }
            // Playing something that is not one of the playlists: a way back to it.
            if (state?.songId != null && state.contextKind != WearKind.PLAYLIST) {
                item { NowPlayingRow(state, onNowPlaying) }
            }
            when {
                ui.problem != null && ui.playlists == null -> item { Problem(ui.problem, onRetry) }
                ui.playlists == null -> items(4) { SkeletonRow() }
                ui.playlists.isEmpty() -> item { Hint("No tienes playlists todavía.") }
                else -> items(ui.playlists, key = { it.id }) { p ->
                    val playing = state?.contextKind == WearKind.PLAYLIST && state.contextId == p.id
                    val item = WearItem(WearKind.PLAYLIST, p.id, p.name, p.songCount?.let(::songsLabel))
                    ItemRow(item = item, playing = playing, onClick = { onOpen(item) })
                }
            }
        }
    }
}

@Composable
private fun NowPlayingRow(state: WearState, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(WatchColors.Surface)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("Sonando", fontSize = 12.sp, color = WatchColors.TextSecondary)
            Text(state.title.orEmpty(), style = kalenaStyle(15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, color = WatchColors.Accent)
        }
    }
}

/** A playlist, album, artist or song in a list: its tile, name and, playing, Kalena's green and bars. */
@Composable
fun ItemRow(item: WearItem, playing: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics { if (playing) contentDescription = "${item.title}, sonando" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemTile(item.kind, item.id)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title,
                    style = kalenaStyle(17.sp),
                    color = if (playing) WatchColors.Accent else WatchColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // Not only the colour: the bars say it too.
                if (playing) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(18.dp))
                }
            }
            item.subtitle?.let { Text(it, fontSize = 13.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** A rounded button on the dark surface («Buscar», «Teclado»…). */
@Composable
fun Pill(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(WatchColors.Surface)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
fun Hint(text: String) {
    Text(text, color = WatchColors.TextSecondary, textAlign = TextAlign.Center, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
}

/** The phone could not be reached: why, and a way to try again. */
@Composable
fun Problem(text: String, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
        Hint(text)
        Pill(onClick = onRetry) { Text("Reintentar") }
    }
}

/**
 * «Buscar»: by voice first (writing on a watch is awkward), with the keyboard as a fallback.
 * The voice opens by itself on arriving here.
 */
@Composable
fun SearchScreen(onQuery: (String) -> Unit) {
    var heard by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var listening by rememberSaveable { mutableStateOf(false) }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        listening = false
        val text = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        } else null
        heard = !text.isNullOrBlank()
        if (!text.isNullOrBlank()) onQuery(text.trim())
    }
    val keyboard = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.let { RemoteInput.getResultsFromIntent(it)?.getCharSequence(QUERY_KEY)?.toString() }
        if (!text.isNullOrBlank()) onQuery(text.trim())
    }
    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Di una canción, un artista, un álbum o una playlist")
        try {
            listening = true
            voice.launch(intent)
        } catch (_: ActivityNotFoundException) {
            listening = false
            heard = false
        }
    }
    fun type() {
        val input = RemoteInput.Builder(QUERY_KEY).setLabel("Buscar").build()
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(input))
        try {
            keyboard.launch(intent)
        } catch (_: ActivityNotFoundException) {
        }
    }
    LaunchedEffect(Unit) { if (heard == null && !listening) listen() }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Buscar", fontFamily = HeaderFont, fontSize = 22.sp, color = WatchColors.Text)
        Spacer(Modifier.size(10.dp))
        Box(
            Modifier.size(104.dp).border(1.dp, WatchColors.Accent.copy(alpha = 0.25f), CircleShape).padding(8.dp)
                .border(2.dp, WatchColors.Accent.copy(alpha = 0.45f), CircleShape).padding(8.dp)
                .clip(CircleShape).background(WatchColors.Accent)
                .clickable(role = Role.Button, onClickLabel = "Hablar") { listen() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = "Buscar por voz", tint = Color.Black, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.size(10.dp))
        Text(
            when {
                listening -> "Escuchando…"
                heard == false -> "No te he entendido"
                else -> "Toca para hablar"
            },
            color = WatchColors.Accent,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
        )
        Text(
            "Di una canción, un artista, un álbum o una playlist",
            color = WatchColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(8.dp))
        Pill(onClick = { type() }) {
            Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Teclado")
        }
    }
}

private const val QUERY_KEY = "kalena_query"

/**
 * What the search found: artists, albums, playlists and songs. A playlist opens its screen; the
 * rest plays on the phone.
 */
@Composable
fun ResultsScreen(query: String, ui: WatchUi, onPlay: (WearItem) -> Unit, onOpen: (WearItem) -> Unit, onSearchAgain: () -> Unit) {
    val list = rememberScalingLazyListState()
    val results = ui.results?.takeIf { it.query.equals(query, ignoreCase = true) || ui.searching }
    val playingSong = ui.state?.songId
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item {
                Pill(onClick = onSearchAgain) {
                    Icon(Icons.Rounded.Search, null, tint = WatchColors.TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("«$query»", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            when {
                ui.searching || results == null -> items(4) { SkeletonRow() }
                results.artists.isEmpty() && results.albums.isEmpty() && results.playlists.isEmpty() && results.songs.isEmpty() ->
                    item { Hint("No he encontrado nada con «$query».") }
                else -> {
                    section("Artista", results.artists, playingSong, onPlay)
                    section("Álbumes", results.albums, playingSong, onPlay)
                    section("Playlists", results.playlists, playingSong, onOpen)
                    section("Canciones", results.songs, playingSong, onPlay)
                }
            }
        }
    }
}

private fun androidx.wear.compose.foundation.lazy.ScalingLazyListScope.section(
    title: String,
    entries: List<WearItem>,
    playingSong: String?,
    onPlay: (WearItem) -> Unit,
) {
    if (entries.isEmpty()) return
    item { Text(title, color = WatchColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp)) }
    items(entries, key = { "${it.kind}:${it.id}" }) { e ->
        ItemRow(e, playing = e.kind == WearKind.SONG && e.id == playingSong, onClick = { onPlay(e) })
    }
}

/** «12 canciones», «1 canción». */
fun songsLabel(count: Int): String = if (count == 1) "1 canción" else "$count canciones"

/** «1 h 12 min», «48 min». */
private fun durationLabel(ms: Long): String {
    val minutes = (ms / 60_000).toInt()
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

/**
 * A playlist's screen: its cover, name, how many songs and how long, «Reproducir» and
 * «Aleatorio», and all its songs in their order in Jellyfin, loaded bit by bit as the list goes
 * down (the bezel scrolls it). Tapping a song plays the playlist from that song.
 */
@Composable
fun PlaylistScreen(ui: WatchUi, onPlay: (startIndex: Int, shuffle: Boolean) -> Unit, onMore: () -> Unit) {
    val page = ui.playlist ?: return
    val list = rememberScalingLazyListState()
    val playingHere = ui.state?.contextKind == WearKind.PLAYLIST && ui.state.contextId == page.id
    val nearEnd by remember(page) {
        derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index >= list.layoutInfo.totalItemsCount - 6 } == true }
    }
    LaunchedEffect(nearEnd, page.songs.size) { if (nearEnd) onMore() }
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { ItemTile(WearKind.PLAYLIST, page.id, size = 72.dp) }
            item {
                Text(page.name, style = kalenaStyle(18.sp), color = WatchColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            item {
                val info = if (page.total < 0) "…" else listOfNotNull(songsLabel(page.total), page.durationMs.takeIf { it > 0 }?.let(::durationLabel)).joinToString(" · ")
                Text(info, fontSize = 13.sp, color = WatchColors.TextSecondary)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(WatchColors.Accent)
                            .clickable(enabled = page.total != 0, role = Role.Button, onClickLabel = "Reproducir") { onPlay(0, false) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.Black, modifier = Modifier.size(28.dp)) }
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(WatchColors.Surface)
                            .clickable(enabled = page.total != 0, role = Role.Button, onClickLabel = "Aleatorio") { onPlay(0, true) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio", tint = Color.White, modifier = Modifier.size(24.dp)) }
                }
            }
            itemsIndexed(page.songs, key = { i, song -> "$i:${song.id}" }) { i, song ->
                SongLine(song, playing = playingHere && ui.state?.songId == song.id) { onPlay(i, false) }
            }
            if (page.loading) items(if (page.songs.isEmpty()) 4 else 2) { SkeletonLine() }
            else if (page.total == 0) item { Hint("Esta playlist no tiene canciones.") }
        }
    }
}

/** A song in a playlist's screen: title and artist (no cover: the list is long). */
@Composable
private fun SongLine(song: WearItem, playing: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .semantics { if (playing) contentDescription = "${song.title}, sonando" },
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(song.title, style = kalenaStyle(16.sp), color = if (playing) WatchColors.Accent else WatchColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (playing) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(16.dp))
            }
        }
        song.subtitle?.let { Text(it, fontSize = 12.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** A grey song line while the songs arrive. */
@Composable
private fun SkeletonLine() {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Box(Modifier.fillMaxWidth(0.75f).height(13.dp).clip(RoundedCornerShape(7.dp)).background(Placeholder))
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth(0.45f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Placeholder))
    }
}
