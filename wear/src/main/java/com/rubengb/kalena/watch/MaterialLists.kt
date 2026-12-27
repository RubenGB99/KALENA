package com.rubengb.kalena.watch

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind

/** The colours of the page open (an album in its own cover's), for the pieces that come from elsewhere. */
val LocalPageTones = staticCompositionLocalOf<CoverTones?> { null }

/** [kind] [id]'s cover big enough for a card or a page's top; the small one while it comes. */
@Composable
internal fun bigCover(kind: String, id: String): Pair<ImageBitmap?, Boolean> {
    val source = LocalCovers.current
    LaunchedEffect(kind, id) { source.ask(kind, id); source.askBig(kind, id) }
    val key = "$kind:$id"
    return (source.covers["$BIG$key"] ?: source.covers[key]) to source.covers.containsKey(key)
}

/** The big covers' keys, apart from the small ones'. */
internal const val BIG = "big:"

/** Something of Inicio (Rubén's 2): its cover as a wide card, its name on it. */
@Composable
internal fun CoverCard(item: WearItem, playing: Boolean, downloaded: Boolean = false, onClick: () -> Unit) {
    val (image, known) = bigCover(item.kind, item.id)
    Box(
        Modifier.fillMaxWidth().fitRound(5.dp).height(112.dp).clip(RoundedCornerShape(28.dp)).background(if (known || image != null) coverless(item.id) else Placeholder)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (playing) contentDescription = "${item.title}, sonando" },
    ) {
        if (image != null) Image(image, contentDescription = null, contentScale = ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(0f, -0.35f), modifier = Modifier.fillMaxSize())
        else if (known) Icon(
            when (item.kind) { WearKind.ARTIST -> Icons.Rounded.Person; WearKind.ALBUM -> Icons.Rounded.Album; else -> Icons.Rounded.MusicNote },
            contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.align(Alignment.Center).padding(bottom = 26.dp).size(38.dp),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 0.72f to Color.Black.copy(alpha = 0.62f), 1f to Color.Black.copy(alpha = 0.86f))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 17.dp, end = 17.dp, bottom = 10.dp)) {
            FitText(item.title, style = materialStyle(17.sp, 800), color = Color.White, minSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (downloaded) Icon(Icons.Rounded.DownloadDone, contentDescription = "En el reloj", tint = Color.White, modifier = Modifier.padding(end = 3.dp).size(14.dp))
                if (playing) Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.padding(end = 4.dp).size(16.dp))
                item.subtitle?.takeIf { it.isNotBlank() }?.let { Text(it, style = materialStyle(12.sp, 500), color = Color.White.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

private fun coverless(id: String) = Color.hsv(((id.hashCode() and Int.MAX_VALUE) % 360).toFloat(), 0.35f, 0.3f)

/**
 * An album, a playlist or an artist (Rubén's 2): the cover whole on top, melting into the page, its
 * name on it, play (in that cover's colour), shuffle and download, and the songs. The cover goes
 * up with the page.
 */
@Composable
internal fun MaterialPage(
    ui: WatchUi,
    page: PlaylistPage,
    onPlay: (startIndex: Int, shuffle: Boolean, fromSong: Boolean) -> Unit,
    onMore: () -> Unit,
    info: String,
    download: (@Composable () -> Unit)?,
) {
    val artist = page.kind == WearKind.ARTIST
    val album = page.kind == WearKind.ALBUM
    val here = artist || album || (ui.state?.contextKind == WearKind.PLAYLIST && ui.state.contextId == page.id)
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val nearEnd by remember(page) { derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index >= list.layoutInfo.totalItemsCount - 6 } == true } }
    LaunchedEffect(nearEnd, page.songs.size) { if (nearEnd) onMore() }
    val (cover, _) = bigCover(page.kind, page.id)
    val tones = remember(cover) { cover?.let { tonesOf(coverTone(it), null) } } ?: remember { tonesOf(0xFF808080.toInt(), null) }
    val enabled = page.total != 0
    CompositionLocalProvider(LocalPageTones provides tones) {
        Scaffold(positionIndicator = { PositionIndicator(lazyListState = list) }) {
            BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                val u = maxWidth / 226f
                Box(Modifier.fillMaxWidth().height(u * 156f).graphicsLayer {
                    // With the page: gone when its first item is.
                    val up = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else size.height
                    translationY = -up
                    alpha = if (up >= size.height) 0f else 1f
                }) {
                    if (cover != null) Image(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Box(Modifier.fillMaxSize().background(tones.ground))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.12f), 0.3f to Color.Black.copy(alpha = 0.1f), 0.62f to Color.Black.copy(alpha = 0.66f), 1f to Color.Black)))
                }
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize().rotaryScrollable(RotaryScrollableDefaults.behavior(list), focus),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = u * 70f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // One item, as tall as the cover needs to leave with it.
                    item(key = "head") {
                        Column(Modifier.fillMaxWidth().padding(top = u * 62f), horizontalAlignment = Alignment.CenterHorizontally) {
                            FitText(page.name, style = materialStyle(21.sp, 800), color = Color.White, maxLines = 2, minSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.94f))
                            val under = listOfNotNull(page.subtitle, info).joinToString(" · ")
                            FitText(under, style = materialStyle(12.sp, 500), color = Color.White.copy(alpha = 0.8f), minSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.9f))
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.alpha(if (enabled) 1f else DIMMED)) {
                                Box(
                                    Modifier.size(pageButton() * 1.6f, pageButton()).clip(CircleShape).background(tones.tone)
                                        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Reproducir") { onPlay(0, false, false) },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = tones.ink, modifier = Modifier.size(29.dp)) }
                                Box(
                                    Modifier.size(pageButton()).clip(CircleShape).background(WatchColors.Surface)
                                        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Aleatorio") { onPlay(0, true, false) },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio", tint = Color.White, modifier = Modifier.size(22.dp)) }
                                download?.invoke()
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    val discs = album && page.songs.mapNotNull { it.disc }.distinct().size > 1
                    page.songs.forEachIndexed { i, song ->
                        if (discs && song.disc != null && song.disc != page.songs.getOrNull(i - 1)?.disc) item(key = "disc:${song.disc}:$i") {
                            Text("Disco ${song.disc}", style = materialStyle(14.sp, 700), color = Color.White, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                        }
                        item(key = "song:${song.id}") {
                            val playing = here && ui.state?.songId == song.id
                            if (artist) ItemRow(song, playing = playing) { onPlay(i, false, true) }
                            else MaterialSong(song, playing, song.track.takeIf { album }, tones) { onPlay(i, false, true) }
                        }
                    }
                    if (page.loading) items(if (page.songs.isEmpty()) 4 else 2) { SkeletonLine() }
                    else if (page.total == 0) item { Hint(if (artist) "No hay canciones de este artista." else if (album) "Este álbum no tiene canciones." else "Esta playlist no tiene canciones.") }
                }
            }
        }
    }
}

/** A page's round buttons: a fifth of the screen (48 on a 226 dp face, never under 40), so the three fit on a small watch. */
@Composable
internal fun pageButton(): androidx.compose.ui.unit.Dp = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.21f).dp

/** A song of a page: its number (an album's) and name; the one playing on a soft band of the cover's colour. */
@Composable
private fun MaterialSong(song: WearItem, playing: Boolean, number: Int?, tones: CoverTones, onClick: () -> Unit) {
    val color = if (playing) tones.tone else Color.White
    Row(
        Modifier.fillMaxWidth().fitRound(5.dp).height(50.dp).clip(RoundedCornerShape(18.dp))
            .then(if (playing) Modifier.background(tones.tone.copy(alpha = 0.2f)) else Modifier)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp)
            .semantics { if (playing) contentDescription = "${song.title}, sonando" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (playing) Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        else if (number != null) Text("$number", style = materialStyle(13.sp, 500), color = WatchColors.TextSecondary, maxLines = 1, modifier = Modifier.width(18.dp), textAlign = TextAlign.Center)
        if (playing || number != null) Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            FitText(song.title, style = materialStyle(15.sp, 600), color = color, minSize = 13.sp)
            song.subtitle?.takeIf { it.isNotBlank() }?.let { Text(it, style = materialStyle(12.sp, 400), color = if (playing) color.copy(alpha = 0.85f) else WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
