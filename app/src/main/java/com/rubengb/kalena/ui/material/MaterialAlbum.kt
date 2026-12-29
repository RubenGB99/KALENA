package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalPageOpen

/** How much of a tablet held sideways the album's cover takes. */
internal const val SIDE_SHARE = 0.46f

/**
 * Where an album's cover is with its page at the top, in a page of [w] × [h] px: square and whole,
 * the page's width on a phone; on a tablet held sideways, its left part. The page's opening out of
 * a card (CardTransform) flies there, so the two always agree.
 */
internal fun albumCoverRect(w: Float, h: Float, sideways: Boolean): Rect =
    if (sideways) Rect(androidx.compose.ui.geometry.Offset.Zero, Size(w * SIDE_SHARE, w * SIDE_SHARE).let { val s = minOf(it.width, h); Size(s, s) })
    else { val s = minOf(w, h * 0.6f); Rect(androidx.compose.ui.geometry.Offset((w - s) / 2f, 0f), Size(s, s)) }

/**
 * An album's page in Material (3.13.15; Rubén, 24-dic: «a mí me gusta el 1»): its cover from edge to
 * edge under the status bar, dissolving into the page, with its name, its artist and its buttons on
 * the end of it; the songs with no boxes, saying only who else sings. On a tablet held sideways the
 * cover on the left and the songs on the right. Scrolling, the cover goes up at half their pace and
 * the name comes into the bar.
 */
@Composable
fun MaterialAlbumPage(
    title: String, who: String, meta: String, cover: ArtworkRef?, songs: List<Song>,
    onBack: () -> Unit, onPlay: (Int) -> Unit, onShuffle: () -> Unit, onWho: (() -> Unit)?, menu: List<MenuEntry>, contentPadding: PaddingValues,
    /** Null: favourites are off in Ajustes. */
    favorite: Boolean? = null, onFavorite: () -> Unit = {},
    listState: LazyListState? = null, discs: Boolean = false, badges: (@Composable () -> Unit)? = null, notice: String? = null,
    below: (LazyListScope.() -> Unit)? = null, onRefresh: (() -> Unit)? = null, refreshedWith: Any? = null,
    overCover: (@Composable (Modifier) -> Unit)? = null,
    /** The album's id: one with no cover goes back into its card from its header too. */
    albumId: String? = null,
    /**
     * A playlist's page (3.14.0; Rubén, 24-dic: «2»): Kalena's K beside «Playlist» (its frame does
     * not go round a cover from edge to edge), each song with its own cover and its artists.
     */
    playlist: Boolean = false,
    localCover: String? = null,
    /** Over the songs (a playlist's order). */
    tools: (@Composable () -> Unit)? = null,
    /** The button after Aleatorio, in place of the heart: its icon, its name and what it does. */
    third: MenuEntry? = null,
    removeFromPlaylist: ((Int, Song) -> Unit)? = null,
    /** «Favoritas» (3.14.5): a heart where a playlist has the K. */
    heart: Boolean = false,
    /** A genre or decade (3.14.5): these over the whole header, in place of a cover; no K, and its songs are in [below], still being read. */
    pictures: (@Composable (Modifier) -> Unit)? = null,
    /** Whether Reproducir and Aleatorio do something. */
    playable: Boolean = songs.isNotEmpty(),
) {
    val s = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val player by LocalAppContainer.current.player.state.collectAsStateWithLifecycle()
    val list = listState ?: rememberLazyListState()
    val statusPx = com.rubengb.kalena.ui.navigation.pageStatusTop(density)
    val inset = with(density) { statusPx.toDp() }
    val sideways = splitScreen(androidx.compose.ui.platform.LocalConfiguration.current) && com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    val pane = LocalLibraryPane.current
    val open = LocalPageOpen.current
    var menuOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().background(s.surface)) {
        val w = with(density) { maxWidth.toPx() }; val h = with(density) { maxHeight.toPx() }
        val rect = albumCoverRect(w, h, sideways)
        val coverH = with(density) { rect.height.toDp() }
        // Where the big name is in the list (px).
        var nameAt by remember { mutableFloatStateOf(h) }
        // How far the songs have gone up (px); past the head, enough for all that follows it.
        val gone = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else h * 4f }

        // Where the texts begin, as a part of the cover's height: its shade is there by then.
        var textAt by remember { mutableFloatStateOf(0.73f) }

        // («Favoritas»: at the songs' own pace, or the white name went over the white heart.)
        // The cover, behind: not in the list, so that it goes at its own pace and is one with its shade.
        if (!pane) Box(
            Modifier.offset(x = with(density) { rect.left.toDp() }).size(with(density) { rect.width.toDp() }, coverH)
                .graphicsLayer { if (!sideways) { val g = gone(); translationY = -g * (if (heart) 1f else 0.5f); alpha = ((rect.height * 0.95f - g) / (rect.height * 0.4f)).coerceIn(0f, 1f) } }
                .clearAndSetSemantics {},
        ) {
            Pictures(cover, localCover, albumId, pictures)
            // The moving one only while it is in sight (a video out of sight would go on playing).
            val inSight by remember(sideways, rect) { derivedStateOf { sideways || gone() < rect.height * 0.95f } }
            if (inSight) overCover?.invoke(Modifier.fillMaxSize())
            Shade(s.surface, sides = !sideways && rect.width < w - 1f, right = sideways) { textAt }
        }

        // 0: the cover under the bar; 1: the bar with its own ground, the big name gone under it.
        val barAt = with(density) { (inset + 56.dp).toPx() }
        val past = { if (sideways) 0f else ((gone() - (nameAt - barAt) - 12f * density.density) / (32f * density.density)).coerceIn(0f, 1f) }
        val overCoverNow by remember(sideways, h) { derivedStateOf { past() < 0.5f && !(heart && !sideways && gone() > rect.height * 0.4f) } }
        // A cover under the clock: light icons, also in the light theme, until the bar has its ground.
        // (A tablet's page begins under the clock's bar.)
        if (com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT && overCoverNow) LightStatusIcons()

        val head: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                Column(Modifier.comesIn(open, 0)) {
                    Text(
                        title, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                        style = (if (title.length > 26) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall).copy(fontWeight = FontWeight(800)), color = s.onSurface,
                    )
                    if (pictures != null) Text(who, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleLarge, color = s.onSurface)
                    else if (playlist) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(32.dp).clip(CookieShape).background(s.primary), contentAlignment = Alignment.Center) {
                            if (heart) MSym("favorite", size = 18.dp, fill = true, tint = s.onPrimary)
                            else androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.rubengb.kalena.R.drawable.kalena_logo_white), null, Modifier.size(17.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(s.onPrimary))
                        }
                        Text(who, style = MaterialTheme.typography.titleLarge, color = s.onSurface)
                    } else Text(
                        who, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge, color = s.onSurface, // (Rubén, 24-dic: «el nombre en blanco, ahí color no»)
                        modifier = Modifier.padding(top = 2.dp).then(if (onWho != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Ver artista", onClick = onWho) else Modifier),
                    )
                    Text(meta, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
                    if (badges != null) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { badges() }
                }
                Row(Modifier.comesIn(open, 1).padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlayPill(playable, { onPlay(0) }, Modifier.weight(1f))
                    HeadButton("shuffle", "Aleatorio", enabled = playable, onClick = onShuffle)
                    if (third != null) HeadButton(third.icon, third.label, tint = if (third.checked == true) s.primary else null, onClick = third.onClick)
                    if (favorite != null) HeadButton("favorite", if (favorite) "Quitar de favoritos" else "Añadir a favoritos", fill = favorite, tint = if (favorite) s.primary else null, onClick = onFavorite)
                }
            }
        }
        val songsOf: LazyListScope.(Dp) -> Unit = { side ->
            if (notice != null) item(key = "notice") { Text(notice, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant, textAlign = TextAlign.Center) }
            if (tools != null) item(key = "tools") { Box(Modifier.comesIn(open, 2).padding(horizontal = side).padding(start = 12.dp, bottom = 4.dp)) { tools() } }
            albumTracks(songs, discs, side) { i, song, number, k ->
                AlbumTrackRow(i, song, player.current?.id == song.id, onPlay, who, number, Modifier.comesIn(open, 2 + k).padding(horizontal = side), playlist, removeFromPlaylist, inPlaylistMark = !playlist || heart)
            }
            below?.invoke(this)
            item(key = "end") { Spacer(Modifier.height(24.dp)) }
        }

        if (pane) {
            // Beside Biblioteca's list (3.14.5, Rubén 25-dic): the cover in the corner, dissolving
            // towards the texts at its right and the songs, which begin right under it (3.13.0).
            val side = minOf(300.dp, maxWidth * 0.46f)
            Refresh(onRefresh, refreshedWith) {
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = contentPadding) {
                    item(key = "head") {
                        Box(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                            Box(Modifier.size(side).clearAndSetSemantics {}) {
                                Pictures(cover, localCover, albumId, pictures)
                                overCover?.invoke(Modifier.fillMaxSize())
                                PaneShade(s.surface)
                            }
                            Box(Modifier.fillMaxWidth().heightIn(min = side).padding(start = side + 4.dp, end = 24.dp, top = inset + 16.dp, bottom = 12.dp), contentAlignment = Alignment.CenterStart) {
                                // (Room for ⋮, in the corner over the texts.)
                                head(Modifier.padding(top = if (menu.isEmpty()) 0.dp else 40.dp))
                            }
                        }
                    }
                    songsOf(0.dp)
                }
            }
            TopScrim { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / (120f * density.density) - 1f).coerceIn(0f, 1f) }
        } else if (sideways) Row(Modifier.fillMaxSize()) {
            // Where the texts start in the page (the column they are in scrolls and lies at the foot).
            val at = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(2) }
            val measure = {
                val pane = at[0]; val text = at[1]
                if (pane?.isAttached == true && text?.isAttached == true) textAt = pane.localPositionOf(text, androidx.compose.ui.geometry.Offset.Zero).y / rect.height.coerceAtLeast(1f)
            }
            Box(Modifier.width(with(density) { (w * SIDE_SHARE).toDp() }).fillMaxHeight().onGloballyPositioned { at[0] = it; measure() }) {
                // On the foot of the cover, or under it when there is room; with big letters it scrolls.
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 32.dp, top = inset + 64.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp)) { head(Modifier.onGloballyPositioned { at[1] = it; measure() }) }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Refresh(onRefresh, refreshedWith) {
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = inset + 60.dp, bottom = contentPadding.calculateBottomPadding())) { songsOf(0.dp) }
                }
                TopScrim { if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) 1f else 0f }
            }
        } else {
            val column = ((maxWidth - 720.dp) / 2).coerceAtLeast(0.dp)
            Refresh(onRefresh, refreshedWith) {
                CompositionLocalProvider(LocalCollectionSide provides column) {
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = contentPadding) {
                        // The texts start on the cover's last part, where it is already dissolving.
                        item(key = "head") {
                            androidx.compose.ui.layout.Layout(content = { head(Modifier.padding(start = 24.dp + column, end = 24.dp + column, bottom = 14.dp)) }) { m, c ->
                                val p = m[0].measure(c.copy(minHeight = 0))
                                val over = minOf(108.dp.toPx(), rect.height * 0.5f)
                                val top = (rect.height - over).toInt()
                                nameAt = top.toFloat(); textAt = top / rect.height.coerceAtLeast(1f)
                                layout(c.maxWidth, top + p.height) { p.place(0, top) }
                            }
                        }
                        songsOf(column)
                    }
                }
            }
            // The bar: its ground and the album's name once the big one has gone under it.
            TopScrim(past)
            Text(
                title, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onSurface,
                modifier = Modifier.fillMaxWidth().padding(top = inset + 16.dp, start = 72.dp, end = 72.dp).graphicsLayer { alpha = past(); translationY = 10.dp.toPx() * (1f - past()) }.clearAndSetSemantics {},
            )
        }

        if (SongPicking.on && SongPicking.look == 3) PickTop(inset)
        else Row(Modifier.fillMaxWidth().padding(top = inset + 4.dp, start = 12.dp, end = 12.dp).comesIn(open, 0, rise = false)) {
            // In Biblioteca's panel the first page has nowhere to go back to.
            if (!(pane && LocalPaneRoot.current)) OverButton("arrow_back", "Atrás", overCoverNow && !pane, onBack)
            Spacer(Modifier.weight(1f))
            if (menu.isNotEmpty()) Box {
                OverButton("more_vert", "Más opciones", overCoverNow && !sideways && !pane) { menuOpen = true }
                MaterialMenu(menuOpen, { menuOpen = false }, menu, look = MenuLook.GROUPED)
            }
        }
    }
}

/** A page's picture, filling its box: its cover (the card's own, already loaded, under the big one) or a genre's four. */
@Composable
private fun BoxScope.Pictures(cover: ArtworkRef?, localCover: String?, albumId: String?, pictures: (@Composable (Modifier) -> Unit)?) {
    if (pictures != null) { pictures(Modifier.fillMaxSize()); return }
    // Never empty while the big one comes.
    Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), localPath = localCover, spotId = albumId)
    CarriedPicture()
    Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.XL, shape = RoundedCornerShape(0.dp), localPath = localCover, transparentPlaceholder = true, animate = true)
}

/** In Biblioteca's panel: the cover dissolving at its right and its foot. */
@Composable
private fun BoxScope.PaneShade(ground: Color) {
    val none = ground.copy(alpha = 0f)
    Box(Modifier.matchParentSize().drawBehind {
        val past = 2.dp.toPx(); val from = androidx.compose.ui.geometry.Offset(-past, -past); val all = Size(size.width + past * 2, size.height + past * 2)
        drawRect(Brush.horizontalGradient(0.56f to none, 0.8f to ground.copy(alpha = 0.6f), 1f to ground, startX = 0f, endX = size.width), from, all)
        drawRect(Brush.verticalGradient(0.66f to none, 0.85f to ground.copy(alpha = 0.6f), 1f to ground, startY = 0f, endY = size.height), from, all)
    })
}

/** The cover dissolving into the page: at its foot; also at its sides when it is narrower than the page, or towards the songs. */
@Composable
internal fun BoxScope.Shade(ground: Color, sides: Boolean, right: Boolean, textAt: () -> Float) {
    val none = ground.copy(alpha = 0f)
    // (A little at the top, for the clock and the buttons on a white cover.)
    Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(0f to if (right) ground.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.34f), 1f to if (right) none else Color.Transparent)))
    // A little past the cover's edges: scrolled to half a pixel, a thin line of it showed at its foot.
    Box(Modifier.matchParentSize().drawBehind {
        val past = 2.dp.toPx()
        val from = androidx.compose.ui.geometry.Offset(-past, -past); val all = Size(size.width + past * 2, size.height + past * 2)
        if (right) drawRect(Brush.horizontalGradient(0.58f to none, 1f to ground, startX = 0f, endX = size.width), from, all)
        if (sides) drawRect(Brush.horizontalGradient(0f to ground, 0.16f to none, 0.84f to none, 1f to ground, startX = 0f, endX = size.width), from, all)
        val at = minOf(0.66f, textAt()).coerceAtLeast(0.2f)
        drawRect(Brush.verticalGradient((at - 0.26f).coerceAtLeast(0f) to none, at to ground.copy(alpha = 0.55f), 0.84f to ground.copy(alpha = 0.88f), 1f to ground, startY = 0f, endY = size.height), from, all)
    })
}

/** The page opening out of its card: its texts come one after another once the cover is in its place. */
internal fun Modifier.comesIn(open: () -> Float, order: Int, rise: Boolean = true) = graphicsLayer {
    val from = 0.25f + minOf(order, 8) * 0.045f
    val t = ((open() - from) / 0.36f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    alpha = t; if (rise) translationY = 24.dp.toPx() * (1f - t)
}

@Composable
internal fun OverButton(icon: String, label: String, overPicture: Boolean, onClick: () -> Unit) {
    // White on dark glass over the cover; the page's own colours off it (in the light theme, white
    // on a light ground did not show: review of 3.13.15).
    val s = MaterialTheme.colorScheme
    val ground by androidx.compose.animation.animateColorAsState(if (overPicture) Color.Black.copy(alpha = 0.32f) else s.surfaceContainerHigh.copy(alpha = 0.6f), label = "ground")
    val ink by androidx.compose.animation.animateColorAsState(if (overPicture) Color.White else s.onSurface, label = "ink")
    Box(
    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(2.dp).clip(CircleShape).background(ground).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { MSym(icon, tint = ink) }
}

/** Light status-bar icons while this is there; the ones there were, once it goes. */
@Composable
internal fun LightStatusIcons() = StatusIcons(overPicture = true)

/** The theme's own icons while this is there, whatever the page under it asked for: the open player's (3.15.5: its ground is light in the light theme). */
@Composable
internal fun ThemeStatusIcons() = StatusIcons(overPicture = false)

@Composable
private fun StatusIcons(overPicture: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        var ctx = view.context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
        val bars = (ctx as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        LightIcons.change(bars, overPicture, 1)
        onDispose { LightIcons.change(bars, overPicture, -1) }
    }
}

/**
 * Several pages at once (an artist's going, an album's coming, the player over them): the icons there
 * were go back only when the last one leaves; each on its own put back what the other had set.
 */
private object LightIcons {
    private var pages = 0
    private var players = 0
    private var before: Boolean? = null
    fun change(bars: androidx.core.view.WindowInsetsControllerCompat?, overPicture: Boolean, by: Int) {
        if (pages == 0 && players == 0) before = bars?.isAppearanceLightStatusBars
        if (overPicture) pages += by else players += by
        val theme = before ?: return
        bars?.isAppearanceLightStatusBars = if (players == 0 && pages > 0) false else theme
    }
}

/** «Reproducir», the page's one wide button. */
@Composable
internal fun PlayPill(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, ground: Color = MaterialTheme.colorScheme.onSurface, ink: Color = MaterialTheme.colorScheme.surface) {
    val density = LocalDensity.current
    Row(
        modifier.heightIn(min = 56.dp).clip(CircleShape).background(ground).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = "Reproducir" }.padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        MSym("play_arrow", fill = true, tint = ink)
        // The word whole or not at all (a narrow page, very big letters).
        BoxWithConstraints(Modifier.weight(1f, fill = false)) {
            val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val need = remember(style, density) { measurer.measure("Reproducir", style, density = density).size.width } + with(density) { 9.dp.roundToPx() }
            if (constraints.maxWidth >= need) Text("Reproducir", Modifier.padding(start = 8.dp), style = style, color = ink, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun HeadButton(icon: String, label: String, fill: Boolean = false, tint: Color? = null, enabled: Boolean = true, side: Dp = 56.dp, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    Box(
        Modifier.size(side).clip(CircleShape).background(s.onSurface.copy(alpha = 0.12f)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { MSym(icon, size = 26.dp, fill = fill, tint = tint ?: s.onSurface) }
}

@Composable
internal fun Refresh(onRefresh: (() -> Unit)?, with: Any?, content: @Composable () -> Unit) {
    if (onRefresh == null) content() else com.rubengb.kalena.ui.components.PullToRefresh(onRefresh, with, content)
}

/** An album's songs with their own numbers; several discs, «Disco N» before each. */
internal fun LazyListScope.albumTracks(songs: List<Song>, discs: Boolean, side: Dp, row: @Composable (i: Int, s: Song, number: String, k: Int) -> Unit) {
    val blocks: List<Pair<Int?, List<Int>>> = if (discs) songs.indices.groupBy { songs[it].discNumber ?: 1 }.toList() else listOf(null to songs.indices.toList())
    blocks.forEach { (disc, idx) ->
        if (disc != null) item(key = "disc_$disc") { Box(Modifier.padding(horizontal = side)) { MaterialShelfHead("Disco $disc") } }
        items(idx.size, key = { k -> "t${idx[k]}${songs[idx[k]].id}" }) { k -> val i = idx[k]; row(i, songs[i], "${songs[i].trackNumber ?: (i + 1)}", i) }
    }
}

/** One song of an album: its number (a sound mark on the one playing), its name, who else sings, its marks, its length and ⋮. */
@Composable
internal fun AlbumTrackRow(i: Int, song: Song, now: Boolean, onPlay: (Int) -> Unit, albumWho: String, number: String, modifier: Modifier = Modifier, playlist: Boolean = false, removeFromPlaylist: ((Int, Song) -> Unit)? = null, inPlaylistMark: Boolean = !playlist) {
    val s = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val menu = rememberSongMenu(song, onAlbumPage = !playlist, onRemoveFromPlaylist = removeFromPlaylist?.let { r -> { r(i, song) } })
    val shape = RoundedCornerShape(18.dp)
    val picking = SongPicking.on
    val picked = picking && song.id in SongPicking.ids
    // The album's own artist is not said again on every line; a song with someone else says them all.
    val others = song.artistLine.takeIf { it.isNotBlank() && (playlist || !it.equals(albumWho, ignoreCase = true)) }
    MaterialSongSwipe(song, modifier.padding(horizontal = 12.dp), shape) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(if (if (picking) picked && SongPicking.look != 2 else now) s.primary.copy(alpha = 0.14f) else s.surface.copy(alpha = 0f))
                .songRowClicks(onPlay = { if (picking) SongPicking.toggle(song.id) else onPlay(i) }, onMenu = { menuOpen = true }).heightIn(min = if (playlist) 64.dp else 58.dp).padding(start = if (playlist) 12.dp else 6.dp).semantics(mergeDescendants = false) { if (now) stateDescription = "Sonando" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (playlist) {
                // Not a cover the page's opening may fly to: only its header's is (one of a song
                // with the playlist's own picture took it down to the list).
                CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
                    if (picking && SongPicking.look == 3) { PickMark(picked); Spacer(Modifier.width(14.dp)) }
                    Box {
                        SongCover(song, now && !picking)
                        if (picked && SongPicking.look == 1) Box(Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).background(s.primary.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) { MSym("check", size = 28.dp, weight = 700, tint = s.onPrimary) }
                    }
                }
            } else Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
                if (now) MSym("graphic_eq", size = 22.dp, tint = s.primary)
                else Text(number, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = s.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
            Column(Modifier.weight(1f).padding(start = if (playlist) 14.dp else 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)) {
                Text(song.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(if (now) 700 else 500)), color = if (now) s.primary else s.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (others != null) Text(others, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val down = song.id in com.rubengb.kalena.ui.components.LocalDownloadedIds.current
            val fav = com.rubengb.kalena.ui.navigation.rememberIsFavorite(song.id, song.isFavorite) && com.rubengb.kalena.ui.theme.Sonora.visual.favorites && LocalHeartMarks.current
            // In «Favoritas» the heart says nothing (all have it), but one just taken out does.
            val taken = !LocalHeartMarks.current && !com.rubengb.kalena.ui.navigation.rememberIsFavorite(song.id, song.isFavorite)
            if (down || fav || taken) Row(Modifier.padding(end = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (down) MSym("download_done", size = 18.dp, tint = s.primary, modifier = Modifier.semantics { contentDescription = "Disponible sin conexión" })
                if (taken) MSym("favorite", size = 18.dp, tint = s.onSurfaceVariant, modifier = Modifier.semantics { contentDescription = "Ya no es favorita" })
                if (fav) MSym("favorite", size = 18.dp, fill = true, tint = s.primary, modifier = Modifier.semantics { contentDescription = "Favorito" })
            }
            if (song.durationMs > 0) Text(com.rubengb.kalena.core.formatDuration(song.durationMs), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = s.onSurfaceVariant)
            // (Inside a playlist every song is in one: no ✓, as in Galaxy.)
            if (inPlaylistMark) MaterialInPlaylistMark(song.id)
            if (!picking) SongMenuButton(menu, menuOpen) { menuOpen = it }
            else if (SongPicking.look == 2) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { PickMark(picked) }
            else Spacer(Modifier.width(16.dp))
        }
    }
}
