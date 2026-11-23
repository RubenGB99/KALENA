package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Album
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.data.lengthText
import com.rubengb.kalena.desktop.data.songsText

/*
 * Galaxy's pages of a playlist, an artist and an album on Windows (Jorge's review of Windows
 * 1.4.0, «Nueva distribución», his canvas «Kalena Windows · Biblioteca»): the list at the left
 * and the picture at the right (an album: its cover at the left of its name, the list all across),
 * the aurora of the phone's Galaxy pages on a tablet behind the picture.
 */

/** The picture at the right of a playlist's and an artist's page. */
private val SIDE_PICTURE = 300.dp

// ------------------------------------------------------------------------------- Playlist

/**
 * A playlist: «Canciones» and its songs at the left (placed by dragging them, [canDrag]); at the
 * right its cover with the name on it and, under it, «N canciones · min», Reproducir and Aleatorio.
 */
@Composable
fun GalaxyPlaylistPage(
    app: AppState,
    name: String,
    art: Art?,
    songs: List<Song>,
    keyOf: (Int, Song) -> String,
    drag: DragOrder<String>,
    canDrag: Boolean,
    onDrop: (List<String>) -> Unit,
    onPlay: (Int) -> Unit,
    onShuffle: () -> Unit,
) {
    Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 28.dp)) {
        ScrollList(app, Modifier.weight(1f).fillMaxHeight()) {
            item { ListTitle("Canciones", Modifier.padding(end = 14.dp, bottom = 8.dp)) }
            itemsIndexed(songs, key = { i, s -> keyOf(i, s) }) { i, s ->
                GalaxySongRow(
                    app, i + 1, s, subtitle = listOfNotNull(s.artistLine.ifBlank { null }, s.album).joinToString(" · "),
                    onPlay = { onPlay(i) }, modifier = Modifier.dragToOrder(drag, keyOf(i, s), canDrag, onDrop),
                )
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
        Spacer(Modifier.width(48.dp))
        Column(Modifier.width(SIDE_PICTURE)) {
            PlaylistCover(app, art, name, Modifier.glowSource(app, art, towards = -1f).size(SIDE_PICTURE), big = true, showName = true)
            Text(
                listOf(songsText(songs.size), minutesText(songs.sumOf { it.durationMs })).joinToString(" · "),
                style = Fluent.style(14, color = GalaxyTextSecondary), modifier = Modifier.padding(top = 24.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentButton("Reproducir", Icons.Rounded.PlayArrow, { onPlay(0) }, Modifier.weight(1f))
                OutlineButton("Aleatorio", Icons.Rounded.Shuffle, onShuffle, Modifier.weight(1f))
            }
        }
    }
}

/** «N min» of [ms], as the design writes a playlist's length. */
private fun minutesText(ms: Long): String = "${Math.round(ms / 60_000.0)} min"

// --------------------------------------------------------------------------------- Artist

/**
 * An artist: «Canciones populares» with Reproducir and Aleatorio as circles at its right, the
 * songs, and «Álbumes» sliding sideways; at the right the photo, round, and the name under it.
 */
@Composable
fun GalaxyArtistPage(app: AppState, name: String, picture: Art?, top: List<Song>, albums: List<Album>, ctx: PlayContext) {
    Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 28.dp)) {
        ScrollList(app, Modifier.weight(1f).fillMaxHeight()) {
            if (top.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(end = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ListTitle("Canciones populares", Modifier.weight(1f))
                        CircleButton(Icons.Rounded.PlayArrow, "Reproducir", filled = true) { app.player?.play(top, 0, ctx) }
                        Spacer(Modifier.width(10.dp))
                        CircleButton(Icons.Rounded.Shuffle, "Aleatorio", filled = false) { app.player?.play(top, -1, ctx, shuffle = true) }
                    }
                }
                itemsIndexed(top.take(TOP_SONGS), key = { i, s -> "t$i:${s.id}" }) { i, s ->
                    GalaxySongRow(app, i + 1, s, subtitle = listOfNotNull(s.artistLine.ifBlank { null }, s.album).joinToString(" · "),
                        onPlay = { app.player?.play(top, i, ctx) })
                }
            }
            if (albums.isNotEmpty()) {
                item { ListTitle("Álbumes", Modifier.padding(top = 30.dp, bottom = 14.dp)) }
                item { ArtistAlbums(app, albums) }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
        Spacer(Modifier.width(48.dp))
        Column(Modifier.width(SIDE_PICTURE)) {
            Cover(
                app.images, picture, 900,
                Modifier.glowSource(app, picture, towards = -1f).size(SIDE_PICTURE).clip(CircleShape)
                    .clickable(onClickLabel = "Ver la foto en grande") { app.zoomed = ZoomedPicture(picture, "Foto de $name", round = true) }
                    .pointerHoverIcon(PointerIcon.Hand),
                shape = CircleShape, description = "Foto de $name",
            )
            Text(
                name,
                style = Fluent.style(42, FontWeight.SemiBold, GalaxyText).copy(lineHeight = 46.sp),
                modifier = Modifier.padding(top = 22.dp),
            )
        }
    }
}

/** The popular songs shown. */
private const val TOP_SONGS = 8

/** An artist's albums: 150 covers sliding sideways, the name under them. */
@Composable
private fun ArtistAlbums(app: AppState, albums: List<Album>) {
    val state = rememberLazyListState()
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Column(Modifier.hoverable(hover)) {
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 10.dp)) {
            items(albums, key = { it.id }) { a ->
                Column(Modifier.width(150.dp).clickable(onClickLabel = a.title) { app.go(Route.Album(a.id)) }.pointerHoverIcon(PointerIcon.Hand)) {
                    Cover(app.images, a.art, 400, Modifier.size(150.dp), shape = coverCorner(10.dp, 20.dp), description = "Carátula de ${a.title}")
                    Text(a.title, style = Fluent.style(14, FontWeight.SemiBold, GalaxyText), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        ThinScrollbar(rememberScrollbarAdapter(state), hovered)
    }
}

/** A row's thin bar (3 dp), only seen with the pointer over it. */
@Composable
internal fun ThinScrollbar(adapter: androidx.compose.foundation.v2.ScrollbarAdapter, hovered: Boolean) {
    HorizontalScrollbar(
        adapter,
        Modifier.fillMaxWidth().height(3.dp),
        style = ScrollbarStyle(
            minimalHeight = 24.dp,
            thickness = 3.dp,
            shape = RoundedCornerShape(2.dp),
            hoverDurationMillis = 200,
            unhoverColor = Color.White.copy(alpha = if (hovered) 0.12f else 0f),
            hoverColor = Color.White.copy(alpha = 0.28f),
        ),
    )
}

// ---------------------------------------------------------------------------------- Album

/**
 * An album: its cover (210) at the left with «Álbum», the title, the artist (opening their page),
 * the numbers and Reproducir / Aleatorio beside it; then «Canciones» all across.
 */
@Composable
fun GalaxyAlbumPage(app: AppState, a: Album, list: List<Song>, favorite: Boolean, setFavorite: (Boolean) -> Unit, ctx: PlayContext) {
    ScrollList(app, Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 28.dp), verticalAlignment = Alignment.Bottom) {
                Cover(
                    app.images, a.art, 600,
                    Modifier.padding(bottom = 26.dp).glowSource(app, a.art, towards = 1f).size(210.dp).clip(coverCorner(10.dp, 28.dp))
                        .clickable(onClickLabel = "Ver la carátula en grande") { app.zoomed = ZoomedPicture(a.art, "Carátula de ${a.title}") }
                        .pointerHoverIcon(PointerIcon.Hand),
                    shape = coverCorner(10.dp, 28.dp), description = "Carátula de ${a.title}",
                )
                Spacer(Modifier.width(32.dp))
                Column(Modifier.weight(1f)) {
                    Text("Álbum", style = Fluent.style(13, color = GalaxyTextSecondary))
                    Text(a.title, style = Fluent.style(48, FontWeight.SemiBold, GalaxyText).copy(lineHeight = 52.sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
                    if (a.artist.isNotBlank()) Text(
                        a.artist, style = Fluent.style(16, color = GalaxyAccent),
                        modifier = a.artistId?.let { aid -> Modifier.clickable(onClickLabel = "Abrir ${a.artist}") { app.go(Route.Artist(aid, a.artist)) }.pointerHoverIcon(PointerIcon.Hand) } ?: Modifier,
                    )
                    Text(
                        listOfNotNull(a.year?.toString(), songsText(list.size), lengthText(list.sumOf { it.durationMs })).joinToString(" · "),
                        style = Fluent.style(14, color = GalaxyTextSecondary), modifier = Modifier.padding(top = 4.dp),
                    )
                    Row(Modifier.padding(top = 20.dp, bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AccentButton("Reproducir", Icons.Rounded.PlayArrow, { app.player?.play(list, 0, ctx) })
                        OutlineButton("Aleatorio", Icons.Rounded.Shuffle, { app.player?.play(list, -1, ctx, shuffle = true) })
                        // The album's favourite, as before (a small round button at the end).
                        CircleButton(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                            filled = false, size = 38) { app.favorite(a.id, !favorite) { setFavorite(it) } }
                    }
                }
            }
        }
        item { ListTitle("Canciones", Modifier.padding(start = 40.dp, end = 54.dp, bottom = 8.dp)) }
        val discs = list.mapNotNull { it.disc }.distinct().size > 1
        var lastDisc: Int? = null
        list.forEachIndexed { i, s ->
            if (discs && s.disc != lastDisc) {
                lastDisc = s.disc
                item { Text("Disco ${s.disc ?: 1}", style = Fluent.style(14, color = GalaxyTextSecondary), modifier = Modifier.padding(start = 54.dp, top = 16.dp, bottom = 4.dp)) }
            }
            item(key = s.id) {
                GalaxySongRow(app, s.track ?: (i + 1), s, subtitle = s.artistLine, onPlay = { app.player?.play(list, i, ctx) }, modifier = Modifier.padding(horizontal = 40.dp))
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

// ------------------------------------------------------------------------------ Pieces

/** A list's title in ZunekiKalena 24 («Canciones», «Canciones populares», «Álbumes»). */
@Composable
private fun ListTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = TextStyle(fontFamily = LocalLook.current.display, fontWeight = FontWeight.Normal, fontSize = 24.sp, color = GalaxyText), modifier = modifier)
}

/**
 * A song of these pages (the design's): its number at the right of its place (♪ of 24 in the accent
 * for the one playing), the cover (54), the title (17) and [subtitle] (15), the length and «⋮».
 */
@Composable
fun GalaxySongRow(app: AppState, number: Int, song: Song, subtitle: String, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val playing = LocalPlayerState.current.current?.id == song.id
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(
        modifier.fillMaxWidth()
            .drawBehind { drawRect(Color.White.copy(alpha = 0.05f), Offset(0f, size.height - 1.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) }
            .clip(RoundedCornerShape(8.dp))
            .background(if (hovered) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .hoverable(hover)
            .clickable(onClickLabel = "Reproducir ${song.title}", onClick = onPlay)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.width(26.dp), contentAlignment = Alignment.CenterEnd) {
            if (playing) Text("♪", style = TextStyle(fontSize = 24.sp, color = GalaxyAccent, lineHeight = 24.sp), modifier = Modifier.semantics { contentDescription = "Sonando" })
            else Text(number.toString(), style = TextStyle(fontFamily = Fluent.font, fontSize = 16.sp, color = GalaxyTextSecondary, lineHeight = 16.sp), textAlign = TextAlign.End)
        }
        Cover(app.images, song.art, 96, Modifier.size(54.dp), shape = coverCorner(5.dp, 12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = Fluent.style(17, FontWeight.SemiBold, if (playing) GalaxyAccent else GalaxyText), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = Fluent.style(15, color = GalaxyTextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Text(clock(song.durationMs), style = Fluent.style(15, color = GalaxyTextSecondary))
        SongMenu(app, song)
    }
}

/** Pressed: a little smaller, and back with a bounce (the design's «kpress»). */
@Composable
internal fun Modifier.pressBounce(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val reduce = LocalLook.current.reduceMotion
    val k by animateFloatAsState(
        if (pressed && !reduce) 0.88f else 1f,
        if (pressed) tween(90) else spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "press",
    )
    return this.graphicsLayer { scaleX = k; scaleY = k }
}

/** «Reproducir»: the accent, dark text (38 high). */
@Composable
private fun AccentButton(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    Row(
        modifier.pressBounce(press).height(if (LocalLook.current.scheme != null) 44.dp else 38.dp).clip(if (LocalLook.current.scheme != null) RoundedCornerShape(50) else RoundedCornerShape(6.dp)).background(GalaxyAccent)
            .clickable(interactionSource = press, indication = null, onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = OnAccent, modifier = Modifier.size(16.dp))
        Text(label, style = Fluent.style(15, FontWeight.SemiBold, OnAccent))
    }
}

/** «Aleatorio»: a light edge (38 high). */
@Composable
private fun OutlineButton(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val scheme = LocalLook.current.scheme
    Row(
        // Material (23-nov): a tonal pill (secondary-container), no edge.
        (if (scheme != null) modifier.pressBounce(press).height(44.dp).clip(RoundedCornerShape(50)).background(if (hovered) scheme.secondaryContainer.copy(alpha = 0.85f) else scheme.secondaryContainer)
        else modifier.pressBounce(press).height(38.dp).clip(RoundedCornerShape(6.dp))
            .background(if (hovered) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(6.dp)))
            .hoverable(hover)
            .clickable(interactionSource = press, indication = null, onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = scheme?.onSecondaryContainer ?: GalaxyText, modifier = Modifier.size(16.dp))
        Text(label, style = Fluent.style(15, color = scheme?.onSecondaryContainer ?: GalaxyText))
    }
}

/** Only an icon in a circle: the accent ([filled]) or a light edge. */
@Composable
private fun CircleButton(icon: ImageVector, label: String, filled: Boolean, size: Int = 40, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.pressBounce(press).size(size.dp).clip(CircleShape)
            .background(if (filled) GalaxyAccent else if (hovered) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .then(if (filled) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape))
            .hoverable(hover)
            .clickable(interactionSource = press, indication = null, onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (filled) OnAccent else GalaxyText, modifier = Modifier.size(19.dp))
    }
}

/** The text on Galaxy's accent (the design's). */
private val OnAccent: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable
    get() = LocalLook.current.scheme?.onPrimary ?: Color(0xFF1E1B1A)

// ------------------------------------------------------------------------------- Aurora

/**
 * The aurora of a page (as the phone's Galaxy pages on a tablet): a glow of the cover's colour
 * behind its picture and a softer one towards the empty side ([towards]: 1 to the right, -1 to the
 * left), slowly moving (16 and 21 s), fading to black downwards. [center] and [side] in the
 * window's pixels.
 */
@Immutable
data class PageGlow(val colour: Color, val center: Offset, val side: Float, val towards: Float)

/** This picture is the page's aurora's (its place reported to the window while it shows). */
@Composable
private fun Modifier.glowSource(app: AppState, art: Art?, towards: Float): Modifier {
    val colour = coverColour(app.images, art)
    var box by remember { mutableStateOf<Rect?>(null) }
    val glow = remember(colour, box, towards) {
        val b = box
        if (colour == null || b == null) null else PageGlow(colour, b.center, b.width, towards)
    }
    DisposableEffect(glow) {
        if (glow != null) app.pageGlow = glow
        onDispose { if (app.pageGlow == glow) app.pageGlow = null }
    }
    return this.onGloballyPositioned { box = it.boundsInWindow() }
}

/** The ease of the aurora's slow sway (the design's). */
private val SWAY = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** Behind the whole window (the bar at the top too): the page's aurora, if it has one. */
@Composable
fun PageGlowLayer(app: AppState) {
    // Material (23-nov): no glows; its aura, the colour of what plays fading down from the top.
    LocalLook.current.scheme?.let { s -> MaterialAura(s); return }
    val g = app.pageGlow ?: return
    val tones = remember(g.colour) { glowTones(g.colour) }
    val reduce = LocalLook.current.reduceMotion
    val sway = rememberInfiniteTransition(label = "pageGlow")
    val pa by sway.animateFloat(0f, 1f, infiniteRepeatable(tween(16_000, easing = SWAY), RepeatMode.Reverse), label = "glowA")
    val pb by sway.animateFloat(0f, 1f, infiniteRepeatable(tween(21_000, easing = SWAY), RepeatMode.Reverse), label = "glowB")
    Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val a = if (reduce) 0.5f else pa
        val b = if (reduce) 0.5f else pb
        fun lerp(x: Float, y: Float, t: Float) = x + (y - x) * t
        val side = g.side
        val cx = g.center.x
        val cy = g.center.y
        // Behind the picture: 3 × 2.77 sides.
        val sa = lerp(0.96f, 1.07f, a)
        ellipseGlow(tones.first, 0.58f, Offset(cx + lerp(-28f, 30f, a).dp.toPx(), cy + lerp(-18f, 22f, a).dp.toPx()), side * 1.5f * sa, side * 1.385f * sa)
        // Towards the empty side: 3.85 × 1.77 sides.
        val sb = lerp(1.04f, 0.94f, b)
        val bx = cx + g.towards * side * 1.55f
        val by = cy - side * 0.1f
        ellipseGlow(tones.second, 0.22f, Offset(bx + lerp(-36f, 40f, b).dp.toPx(), by + lerp(-14f, 20f, b).dp.toPx()), side * 1.925f * sb, side * 0.885f * sb)
        // Fading to black downwards, from a little under the picture's middle.
        val from = cy + side * 0.4f
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = from, endY = from + 280.dp.toPx()), blendMode = BlendMode.DstIn)
    }
}

/** A soft ellipse of [colour] ([alpha] at its middle), [rx] × [ry] from [center]. */
private fun DrawScope.ellipseGlow(colour: Color, alpha: Float, center: Offset, rx: Float, ry: Float) {
    if (rx <= 0f || ry <= 0f) return
    withTransform({ scale(1f, ry / rx, pivot = center) }) {
        drawCircle(
            Brush.radialGradient(
                0f to colour.copy(alpha = alpha),
                0.35f to colour.copy(alpha = alpha * 0.75f),
                0.68f to colour.copy(alpha = alpha * 0.22f),
                1f to Color.Transparent,
                center = center,
                radius = rx,
            ),
            radius = rx,
            center = center,
        )
    }
}

/**
 * The aurora's two tones from the cover's colour (the design's): its hue, saturated and bright
 * enough to glow on black, and a neighbour a little further round the wheel and darker.
 */
internal fun glowTones(c: Color): Pair<Color, Color> = galaxyTone(c, 0f, 1f) to galaxyTone(c, 14f, 0.9f)

/**
 * A tone of the aurora from the cover's colour [c] (the design's «tones»): its hue turned [shift]
 * degrees, saturated (45–82 %) and as bright as [k] says (30–72 %). Greys stay grey.
 */
internal fun galaxyTone(c: Color, shift: Float, k: Float): Color {
    val r = c.red
    val g = c.green
    val b = c.blue
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val d = mx - mn
    var h = 0f
    if (d > 0f) h = when (mx) {
        r -> ((g - b) / d) % 6f
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    h = (h * 60f + 360f) % 360f
    val sat = if (mx > 0f) d / mx else 0f
    val neutral = sat < 0.12f
    val hh = (h + shift + 360f) % 360f
    val ss = if (neutral) sat else (sat * 1.35f).coerceIn(0.45f, 0.82f)
    val vv = (maxOf(mx, 0.45f) * k).coerceIn(0.3f, 0.72f)
    val cc = vv * ss
    val x = cc * (1f - kotlin.math.abs(((hh / 60f) % 2f) - 1f))
    val m = vv - cc
    val (r1, g1, b1) = when {
        hh < 60f -> Triple(cc, x, 0f)
        hh < 120f -> Triple(x, cc, 0f)
        hh < 180f -> Triple(0f, cc, x)
        hh < 240f -> Triple(0f, x, cc)
        hh < 300f -> Triple(x, 0f, cc)
        else -> Triple(cc, 0f, x)
    }
    return Color(r1 + m, g1 + m, b1 + m)
}


/**
 * Material's aura on Windows (as the phone's): the cover's primary container fading from the top
 * of the window into its surface; [strength] how much of it at the top.
 */
@Composable
internal fun MaterialAura(scheme: androidx.compose.material3.ColorScheme, strength: Float = 0.45f) {
    val top by animateColorAsState(scheme.primaryContainer.copy(alpha = strength), tween(900), label = "auraTop")
    val base by animateColorAsState(scheme.surface, tween(900), label = "auraBase")
    Canvas(Modifier.fillMaxSize()) {
        drawRect(base)
        drawRect(Brush.verticalGradient(0f to top, 0.55f to top.copy(alpha = top.alpha * 0.25f), 1f to Color.Transparent))
    }
}
