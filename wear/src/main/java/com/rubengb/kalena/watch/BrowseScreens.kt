package com.rubengb.kalena.watch

import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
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

/** A playlist, album, artist or song in a list: its tile, name and, playing, Kalena's green and bars. */
@Composable
fun ItemRow(item: WearItem, playing: Boolean, downloaded: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fitRound().heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics { if (playing) contentDescription = "${item.title}, sonando" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemTile(item.kind, item.id)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            FitText(
                item.title,
                style = kalenaStyle(17.sp),
                color = if (playing) WatchColors.Accent else WatchColors.Text,
                minSize = 14.sp,
            )
            // The bars go on the second line (1.3.0, Jorge's note 2): on the first they took the
            // room of the name, already narrow near the round edge («ClassicFe…»). Not only the
            // colour says it is playing: the bars do too.
            if (playing || downloaded || item.subtitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Kept on the watch (1.8.0).
                    if (downloaded) {
                        Icon(Icons.Rounded.DownloadDone, contentDescription = "En el reloj", tint = WatchColors.Accent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                    }
                    if (playing) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    item.subtitle?.let { Text(it, fontSize = 13.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

/** A rounded button on the dark surface («Buscar», «Teclado»…). */
@Composable
fun Pill(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fitRound().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(WatchColors.Surface)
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
 * «Buscar» (1.3.0, Jorge's note 12): the watch's own keyboard opens by itself, not the
 * microphone. Samsung's has handwriting, keys and a dictation key, so the voice is still one tap
 * away inside it. Before typing, the last searches (kept only on the watch) to tap directly, and a
 * way to clear them.
 */
@Composable
fun SearchScreen(recents: List<String>, onQuery: (String) -> Unit, onClearRecents: () -> Unit) {
    var opened by rememberSaveable { mutableStateOf(false) }
    val keyboard = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.let { RemoteInput.getResultsFromIntent(it)?.getCharSequence(QUERY_KEY)?.toString() }
        if (!text.isNullOrBlank()) onQuery(text.trim())
    }
    fun type() {
        val input = RemoteInput.Builder(QUERY_KEY).setLabel("Buscar").build()
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(input))
        RemoteInputIntentHelper.putTitleExtra(intent, "Buscar")
        try {
            keyboard.launch(intent)
        } catch (_: ActivityNotFoundException) {
        }
    }
    // Straight to the keyboard when there is nothing recent to choose from.
    LaunchedEffect(Unit) {
        if (!opened && recents.isEmpty()) {
            opened = true
            type()
        }
    }
    val list = rememberScalingLazyListState()
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { Text("Buscar", fontFamily = HeaderFont, fontSize = 22.sp, color = WatchColors.Text) }
            item {
                Pill(onClick = { type() }) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Escribir")
                }
            }
            if (recents.isNotEmpty()) {
                item { Heading("Recientes") }
                items(recents, key = { "r:$it" }) { q ->
                    Row(
                        Modifier.fillMaxWidth().fitRound().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(WatchColors.Surface)
                            .clickable(role = Role.Button, onClickLabel = "Buscar $q") { onQuery(q) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = WatchColors.TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(q, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                item {
                    Text(
                        "Borrar recientes",
                        color = WatchColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onClearRecents() }.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** A heading in a list: in Material, as Inicio's (centred: at the side the round edge cut it). */
@Composable
private fun Heading(text: String) {
    if (WatchLook.material) Text(text, style = materialStyle(15.sp, 700), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    else Text(text, color = WatchColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp))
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
                    // An artist opens their screen (1.4.0): nothing plays until something is chosen.
                    section("Artista", results.artists, playingSong, onOpen)
                    // An album opens its screen too (1.5.0): nothing plays until something is chosen.
                    section("Álbumes", results.albums, playingSong, onOpen)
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
    item { Heading(title) }
    items(entries, key = { "${it.kind}:${it.id}" }) { e ->
        // What each one is, before who (Rubén's video of 21-oct): «Álbum • Julie Bergan».
        val kind = when (e.kind) {
            WearKind.ALBUM -> "Álbum"
            WearKind.SONG -> "Canción"
            WearKind.ARTIST -> "Artista"
            else -> "Playlist"
        }
        val labelled = e.copy(subtitle = listOfNotNull(kind, e.subtitle?.takeIf { it.isNotBlank() }).joinToString(" • "))
        ItemRow(labelled, playing = e.kind == WearKind.SONG && e.id == playingSong, onClick = { onPlay(e) })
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
 *
 * An artist's screen (1.4.0, Jorge's note of 13-oct) is the same with their round photo and
 * every song of theirs (also where they only take part), by album from the newest, each with
 * its small cover and album. «Reproducir» plays them as tapping the artist used to; a song plays
 * from there on in this list's order. The one playing is in Kalena's green with the bars.
 */
@Composable
fun PlaylistScreen(
    ui: WatchUi,
    onPlay: (startIndex: Int, shuffle: Boolean, fromSong: Boolean) -> Unit,
    onMore: () -> Unit,
    /** «Descargar» in the watch (1.8.0): for playlists and albums. */
    download: (@Composable () -> Unit)? = null,
) {
    val page = ui.playlist ?: return
    val artist = page.kind == WearKind.ARTIST
    val album = page.kind == WearKind.ALBUM
    // Galaxy (Jorge's list of 24-oct, G2): the page opens a little higher, so the buttons are above
    // the round edge; the songs readable, the one in the middle big and those at the edges a little
    // smaller and faint (no tiny text peeking at the bottom).
    val galaxy = ui.galaxy
    if (WatchLook.material) {
        val songs = if (page.total < 0) "…" else songsLabel(page.total)
        return MaterialPage(ui, page, onPlay, onMore, if (artist || album || page.durationMs <= 0) songs else "$songs · ${durationLabel(page.durationMs)}", download)
    }
    val list = rememberScalingLazyListState(initialCenterItemIndex = if (galaxy) 2 else 1)
    val playingHere = artist || album || (ui.state?.contextKind == WearKind.PLAYLIST && ui.state.contextId == page.id)
    fun play(index: Int, shuffle: Boolean, fromSong: Boolean) = onPlay(index, shuffle, fromSong)
    val nearEnd by remember(page) {
        derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index >= list.layoutInfo.totalItemsCount - 6 } == true }
    }
    LaunchedEffect(nearEnd, page.songs.size) { if (nearEnd) onMore() }
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            scalingParams = if (galaxy) androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults.scalingParams(edgeScale = 0.82f, edgeAlpha = 0.3f)
            else androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults.scalingParams(),
        ) {
            item { ItemTile(page.kind, page.id, size = 72.dp) }
            item {
                FitText(page.name, style = kalenaStyle(18.sp), color = WatchColors.Text, maxLines = 2, minSize = 14.sp, textAlign = TextAlign.Center)
            }
            // An album: its artist under its name.
            page.subtitle?.let { item { Text(it, fontSize = 14.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            item {
                val info = when {
                    page.total < 0 -> "…"
                    artist || album -> songsLabel(page.total)
                    else -> listOfNotNull(songsLabel(page.total), page.durationMs.takeIf { it > 0 }?.let(::durationLabel)).joinToString(" · ")
                }
                Text(info, fontSize = 13.sp, color = WatchColors.TextSecondary)
            }
            if (galaxy) item { GalaxyPageButtons(page.kind, page.id, enabled = page.total != 0, onPlay = { play(0, it, fromSong = false) }, download = download) }
            else item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(WatchColors.Accent)
                            .clickable(enabled = page.total != 0, role = Role.Button, onClickLabel = "Reproducir") { play(0, false, fromSong = false) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.Black, modifier = Modifier.size(28.dp)) }
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(WatchColors.Surface)
                            .clickable(enabled = page.total != 0, role = Role.Button, onClickLabel = "Aleatorio") { play(0, true, fromSong = false) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio", tint = Color.White, modifier = Modifier.size(24.dp)) }
                    download?.invoke()
                }
            }
            // An album of several discs: «Disco 1», «Disco 2»… before each one's songs.
            val discs = album && page.songs.mapNotNull { it.disc }.distinct().size > 1
            page.songs.forEachIndexed { i, song ->
                if (discs && song.disc != null && song.disc != page.songs.getOrNull(i - 1)?.disc) {
                    item(key = "disc:${song.disc}:$i") {
                        Text("Disco ${song.disc}", color = WatchColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp))
                    }
                }
                item(key = "song:${song.id}") {
                    val playing = playingHere && ui.state?.songId == song.id
                    when {
                        artist -> ItemRow(song, playing = playing) { play(i, false, fromSong = true) }
                        else -> SongLine(song, playing = playing, number = song.track.takeIf { album }) { play(i, false, fromSong = true) }
                    }
                }
            }
            if (page.loading) items(if (page.songs.isEmpty()) 4 else 2) { SkeletonLine() }
            else if (page.total == 0) item {
                Hint(
                    when {
                        artist -> "No hay canciones de este artista."
                        album -> "Este álbum no tiene canciones."
                        else -> "Esta playlist no tiene canciones."
                    },
                )
            }
        }
    }
}

/** Galaxy's page buttons (24-oct, G2): about 17 % of the face's width each. */
@Composable
internal fun galaxyPageButton(): androidx.compose.ui.unit.Dp =
    (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.17f).dp

/**
 * Galaxy's play, shuffle and download on a playlist's page (Jorge's list of 24-oct, G2): the three
 * the same size, centred with room between them and whole inside the round face; play in the
 * colour of the playlist's cover (not a fixed teal), shuffle and download see-through.
 */
@Composable
private fun GalaxyPageButtons(kind: String, id: String, enabled: Boolean, onPlay: (shuffle: Boolean) -> Unit, download: (@Composable () -> Unit)?) {
    val size = galaxyPageButton()
    val gap = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.05f).dp
    val cover = LocalCovers.current.covers["$kind:$id"]
    val tone = androidx.compose.runtime.remember(cover) { cover?.let { coverTone(it) } }
    val play = tone?.let { Color(it) } ?: WatchColors.Accent
    // Black or white on it, whichever reads.
    val ink = if (ClockColor.luminance(play.toArgb()) > 0.35) Color.Black else Color.White
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(size).clip(CircleShape).background(play)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Reproducir") { onPlay(false) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = ink, modifier = Modifier.size(size * 0.54f)) }
        Box(
            Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Aleatorio") { onPlay(true) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio", tint = Color.White, modifier = Modifier.size(size * 0.46f)) }
        download?.invoke()
    }
}

/** The lively colour of a cover (a small copy of it), for Galaxy's play button. */
internal fun coverTone(image: androidx.compose.ui.graphics.ImageBitmap): Int? = runCatching {
    val small = android.graphics.Bitmap.createScaledBitmap(image.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false), 24, 24, true)
    val pixels = IntArray(24 * 24)
    small.getPixels(pixels, 0, 24, 0, 0, 24, 24)
    ClockColor.vivid(pixels)
}.getOrNull()

/** A song in a playlist's screen: title and artist (no cover: the list is long); an album's, its [number] first. */
@Composable
fun SongLine(song: WearItem, playing: Boolean, number: Int? = null, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().fitRound().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .semantics { if (playing) contentDescription = "${song.title}, sonando" },
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (number != null) {
                Text("$number", fontSize = 14.sp, color = if (playing) WatchColors.Accent else WatchColors.TextSecondary, modifier = Modifier.padding(end = 8.dp))
            }
            FitText(song.title, style = kalenaStyle(16.sp), color = if (playing) WatchColors.Accent else WatchColors.Text, minSize = 13.sp, modifier = Modifier.weight(1f, fill = false))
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
fun SkeletonLine() {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Box(Modifier.fillMaxWidth(0.75f).height(13.dp).clip(RoundedCornerShape(7.dp)).background(Placeholder))
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth(0.45f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Placeholder))
    }
}
