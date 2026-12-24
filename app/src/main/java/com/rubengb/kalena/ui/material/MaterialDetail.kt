package com.rubengb.kalena.ui.material

import coil3.compose.asPainter
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.max
import kotlin.math.roundToInt

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
private fun smooth(v: Float) = v * v * (3 - 2 * v)

/** How far a list is scrolled (px), as long as its first item ([n] items) is the header. */
private fun LazyListState.headerScroll(headerPx: Float): Float =
    if (firstVisibleItemIndex == 0) firstVisibleItemScrollOffset.toFloat() else headerPx + 100_000f

/**
 * The room at the end of a page (24 dp at least): with few songs, enough for the header to fold
 * all the way up (Jorge, 11-nov: «con pocas canciones al deslizar hacia arriba se quedan a la
 * mitad»). Measured from where the end starts, so it does not change with its own height.
 */
@Composable
internal fun collapseRoom(list: LazyListState, range: () -> Float): androidx.compose.ui.unit.Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Kept while the head is scrolled away (only measured with the head on screen), so the page
    // does not jump back when it folds.
    var px by remember(list) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(list) {
        androidx.compose.runtime.snapshotFlow {
            val info = list.layoutInfo
            val end = info.visibleItemsInfo.lastOrNull()?.takeIf { it.index == info.totalItemsCount - 1 }
            if (end == null) 0f
            else if (list.firstVisibleItemIndex != 0) null
            else {
                val endAt = end.offset + list.firstVisibleItemScrollOffset
                val view = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
                (range() + view - endAt).coerceAtLeast(0f)
            }
        }.collect { v -> if (v != null) px = v }
    }
    return with(density) { px.toDp() }.coerceAtLeast(24.dp)
}

/**
 * The fling of a page with a collapsing header: a fling (or a lift without one) that would leave
 * the header half-way carries on, with the finger's speed, to fully open or fully collapsed —
 * whichever the fling was heading to — on a critically damped spring; anywhere else it is the
 * ordinary fling.
 */
@Composable
internal fun headerSnapFling(list: LazyListState, range: () -> Float): androidx.compose.foundation.gestures.FlingBehavior {
    val default = androidx.compose.foundation.gestures.ScrollableDefaults.flingBehavior()
    val decay = androidx.compose.animation.rememberSplineBasedDecay<Float>()
    return remember(list, default, decay) {
        object : androidx.compose.foundation.gestures.FlingBehavior {
            override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(initialVelocity: Float): Float {
                val S = range()
                val y0 = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
                val projected = if (y0 == Float.MAX_VALUE) Float.MAX_VALUE else y0 + decay.calculateTargetValue(0f, initialVelocity)
                val halfway = y0 < S && projected > 0.5f && projected < S - 0.5f
                if (!halfway) return with(default) { performFling(initialVelocity) }
                val target = if (projected >= S / 2f) S else 0f
                var last = y0
                var left = 0f
                androidx.compose.animation.core.AnimationState(y0, initialVelocity).animateTo(
                    target, spring(dampingRatio = 1f, stiffness = 300f), sequentialAnimation = false,
                ) {
                    val delta = value - last
                    val used = scrollBy(delta)
                    last += used
                    if (kotlin.math.abs(delta - used) > 0.5f) { left = velocity; cancelAnimation() }
                }
                return left
            }
        }
    }
}

/** The bar over a page (`.abar`): 56 high under the status bar, back on the left, [end] on the right. */
@Composable
internal fun PageBar(onBack: () -> Unit, tint: Color, pill: Float, end: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = with(LocalDensity.current) { com.rubengb.kalena.ui.navigation.pageStatusTop(this).toDp() }).height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // (The first page beside Biblioteca's list has nowhere to go back to.)
        if (!LocalPaneRoot.current) BarIcon("arrow_back", "Atrás", tint, pill, onBack)
        Spacer(Modifier.weight(1f))
        end()
    }
}

/**
 * A 48 round button of the page's bar, the icon alone: no dark circle behind it on the artist's
 * photo (Rubén, 3-nov: «quitar la sombra de los botones, le da un toque feo»).
 */
@Composable
internal fun BarIcon(icon: String, label: String, tint: Color, @Suppress("UNUSED_PARAMETER") pill: Float, onClick: () -> Unit, fill: Boolean = false, iconModifier: Modifier = Modifier) {
    // 3.8.5: Material 3 Expressive's icon button (pressed, the circle squares up on its spring).
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.IconButton(
        onClick = onClick,
        shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(contentColor = tint),
        interactionSource = press,
        modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(48.dp).pressOf(press) }.semantics { contentDescription = label },
    ) { MSym(icon, tint = tint, fill = fill, modifier = iconModifier) }
}

/** The soft band behind the bar once the header has gone (`.ascrim`: 80 high, surface 62 % → clear). */
@Composable
internal fun TopScrim(alpha: () -> Float) {
    val surface = MaterialTheme.colorScheme.surface
    val top = with(LocalDensity.current) { com.rubengb.kalena.ui.navigation.pageStatusTop(this).toDp() }
    Box(
        Modifier.fillMaxWidth().height(top + 80.dp).graphicsLayer { this.alpha = alpha() }
            .background(Brush.verticalGradient(0f to surface, 0.62f to surface, 1f to Color.Transparent)),
    )
}

/**
 * Album and playlist pages in style Material, exactly the prototype's `buildAlbum`: the cover 260
 * with 28 corners centred, the title (headline-m), who (title-m in primary) and what it is
 * (body-m), Reproducir and Aleatorio, then the songs numbered (the one playing in primary).
 *
 * Scrolling, until the buttons reach the bar, the cover travels from its big place to a small one
 * (36, 8 corners) beside the title in the middle of the bar, and the title and who travel with it
 * — one text that changes size, weight and colour on its way (28 → 16, 600 → 500; 16 → 12, primary
 * → on-surface-variant), from centred under the cover to beside it, first out to the side and then
 * up so it never crosses the cover; what it is fades at once; a band of the screen's colour comes
 * in behind the bar at the end. Let go half-way, the fling settles it ([headerSnapFling]).
 */
@Composable
fun MaterialCollectionPage(
    title: String,
    who: String,
    meta: String,
    cover: ArtworkRef?,
    localCover: String?,
    songs: List<Song>,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    onShuffle: () -> Unit,
    onWho: (() -> Unit)?,
    menu: List<MenuEntry>,
    contentPadding: PaddingValues,
    favoritesCover: Boolean = false,
    songSubtitle: (Song) -> String = { it.artistLine },
    listState: LazyListState? = null,
    /** The album's own page: its songs' menus have no «Ir al álbum». */
    onAlbumPage: Boolean = false,
    /** A playlist: its songs' menus can take them out of it. */
    removeFromPlaylist: ((Int, Song) -> Unit)? = null,
    /** The ✓ of a song that is in a playlist (not inside a playlist itself). */
    markInPlaylist: Boolean = true,
    /** A playlist: Kalena's frame and K on the cover. */
    playlistMark: Boolean = false,
    /** Over the cover (an album: its moving cover from Apple Music, Rubén 13-nov). */
    overCover: (@Composable (Modifier) -> Unit)? = null,
    /**
     * 3.3.0, Galaxy's functions (Jorge, 18-nov): an album's own track numbers and, with several
     * discs, «Disco N» before each; under what it is, its quality, Atmos and «descargado» tags; a
     * line when what shows is the copy kept on the phone; more after the songs (Información, «Más
     * de…»); and pulling down reads it again from Jellyfin.
     */
    discs: Boolean = false,
    badges: (@Composable () -> Unit)? = null,
    notice: String? = null,
    below: (LazyListScope.() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    refreshedWith: Any? = null,
    /** Over the songs (a playlist: the order they show in, as Galaxy's). */
    tools: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val player by LocalAppContainer.current.player.state.collectAsStateWithLifecycle()
    val list = listState ?: rememberLazyListState()
    val inset = com.rubengb.kalena.ui.navigation.pageStatusTop(density)
    var heroPx by remember { mutableFloatStateOf(1f) }
    val barPx = with(density) { 56.dp.toPx() }
    // The collapse lasts until the buttons reach the bar (prototype: actions.offsetTop − (bar + 8)).
    val range: () -> Float = { max(1f, heroPx + with(density) { 20.dp.toPx() } - (inset + barPx + with(density) { 8.dp.toPx() })) }
    var menuOpen by remember { mutableStateOf(false) }
    val titleBig = if (tablet) 32f else 28f
    // The new Material on a tablet (brief of 15-nov, section 7): the cover 320, the songs in a
    // centred column of at most 720; held sideways, Rubén chooses between that and two panes.
    val coverDp = collectionCoverDp(tablet)

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(scheme.surface)) {
        val rowSide = if (tablet) ((maxWidth - 720.dp) / 2).coerceAtLeast(0.dp) else 0.dp
        // Beside Biblioteca's list (3.13.0): the cover lying beside its title, so the songs begin at once.
        if (LocalLibraryPane.current) {
            CollectionPane(
                title, who, meta, cover, localCover, songs, onBack, onPlay, onShuffle, onWho, menu, contentPadding,
                favoritesCover, songSubtitle, onAlbumPage, removeFromPlaylist, markInPlaylist, playlistMark, overCover, list,
                discs, badges, notice, below, onRefresh, refreshedWith, tools,
            )
            return@BoxWithConstraints
        }
        val split = collectionSplit(tablet, maxWidth, maxHeight)
        // (3.9.0: no cover's lights behind the page any more, see MaterialAura.)
        if (split) {
            CollectionSplit(
                title, who, meta, cover, localCover, songs, onBack, onPlay, onShuffle, onWho, menu, contentPadding,
                favoritesCover, songSubtitle, onAlbumPage, removeFromPlaylist, markInPlaylist, playlistMark, overCover, list,
                discs, badges, notice, below, onRefresh, refreshedWith, tools,
            )
            return@BoxWithConstraints
        }
        RefreshBox(onRefresh, refreshedWith) {
        androidx.compose.runtime.CompositionLocalProvider(LocalCollectionSide provides rowSide) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = contentPadding, flingBehavior = headerSnapFling(list, range)) {
            item(key = "hero") {
                // Place-holders (the travelling cover and title are drawn over them): 56 under the bar,
                // the cover 260 (4 above), the title 24 under it, who 4, what it is 4.
                Column(
                    Modifier.fillMaxWidth().onSizeChanged { heroPx = it.height.toFloat() }.padding(top = with(density) { inset.toDp() } + 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(4.dp + coverDp.dp))
                    // The title and who, invisible, so their room is exactly what the travelling ones
                    // take (with a bigger font size in Android's settings, or the tablet's 32, a fixed
                    // room let what it is overlap who: Rubén's capture, 3-nov).
                    Spacer(Modifier.height(24.dp))
                    Column(Modifier.padding(horizontal = 24.dp).graphicsLayer { alpha = 0f }.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, maxLines = 1, style = TextStyle(fontFamily = materialFamily, fontSize = titleBig.sp, lineHeight = (titleBig + 8f).sp, fontWeight = FontWeight(600)))
                        Spacer(Modifier.height(4.dp))
                        Text(who, maxLines = 1, style = TextStyle(fontFamily = materialFamily, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight(500)))
                    }
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp, start = 24.dp, end = 24.dp).graphicsLayer {
                            alpha = 1f - clamp01(list.headerScroll(heroPx) / (range() * 0.12f))
                        },
                    )
                    if (badges != null) Row(
                        Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp).graphicsLayer {
                            alpha = 1f - clamp01(list.headerScroll(heroPx) / (range() * 0.12f))
                        },
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { badges() }
                }
            }
            item(key = "actions") {
                ActionGroup(playShuffle(onPlay, onShuffle), Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp))
            }
            if (notice != null) item(key = "notice") { NoticeLine(notice) }
            if (tools != null) item(key = "tools") { Box(Modifier.padding(horizontal = rowSide + 8.dp)) { tools() } }
            item(key = "tracks_top") { Spacer(Modifier.height(8.dp)) }
            collectionTracks(songs, discs, onAlbumPage, side = rowSide) { i, s, number, pos, count ->
                CollectionTrackRow(i, s, player.current?.id == s.id, onPlay, onAlbumPage, removeFromPlaylist, songSubtitle, markInPlaylist, Modifier.padding(horizontal = rowSide), count = count, number = number, pos = pos)
            }
            below?.invoke(this)
            item(key = "end") { Spacer(Modifier.height(collapseRoom(list, range))) }
        }
        }
        }

        val q: () -> Float = { clamp01(list.headerScroll(heroPx) / range()) }
        TopScrim { clamp01((q() - 0.85f) / 0.15f) }
        PageBar(onBack, scheme.onSurface, 0f) {
            if (menu.isNotEmpty()) Box {
                BarIcon("more_vert", "Más opciones", scheme.onSurface, 0f, { menuOpen = true })
                MaterialMenu(menuOpen, { menuOpen = false }, menu, look = MenuLook.GROUPED)
            }
        }

        // The travelling cover and text (drawn over the list, not scrolled with it).
        val pc = q()
        val smallTitle = MaterialTheme.typography.titleMedium
        val smallWho = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(500))
        val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
        Layout(
            content = {
                // 0: the cover. Its corner for its width (28 big, 8 in the bar), for a page closing onto it.
                androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalHeroCorner provides { w ->
                    val big = with(density) { coverDp.dp.toPx() }
                    val small = with(density) { 36.dp.toPx() }
                    with(density) { lerpF(28f, 8f, clamp01((big - w) / (big - small))).dp.toPx() }
                }) {
                Box(Modifier.clearAndSetSemantics {}) {
                    if (favoritesCover) FavoritesArt(Modifier.fillMaxSize())
                    else {
                        // The card's own picture (already loaded) under the big one, so the page
                        // never opens empty while the big one comes (Jorge, 3-nov).
                        Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), localPath = localCover)
                        // Animated covers move in the header, as Galaxy's album page (Jorge, 4-nov).
                        Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), localPath = localCover, transparentPlaceholder = true, animate = true)
                        overCover?.invoke(Modifier.fillMaxSize())
                        // A playlist's header: Kalena's mark on it (Jorge, 9-nov), as on its card.
                        // On the corners the header really has (28 → 8 as it scrolls, see the layer below).
                        if (playlistMark) com.rubengb.kalena.ui.material.MaterialPlaylistMark(cover, localCover, remember {
                            object : androidx.compose.ui.graphics.Shape {
                                override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
                                    androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(with(density) { lerpF(28f, 8f, q()).dp.toPx() })))
                            }
                        })
                    }
                }
                }
                // 1: the title, 2: who.
                Text(
                    title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                    style = TextStyle(fontFamily = materialFamily, fontSize = lerpF(titleBig, 16f, pc).sp, lineHeight = lerpF(titleBig + 8f, 22f, pc).sp, fontWeight = FontWeight(lerpF(600f, 500f, pc).roundToInt()), color = scheme.onSurface),
                )
                Text(
                    who, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = if (onWho != null) Modifier.clickable(role = Role.Button, onClick = onWho) else Modifier,
                    style = TextStyle(fontFamily = materialFamily, fontSize = lerpF(16f, 12f, pc).sp, lineHeight = lerpF(24f, 16f, pc).sp, fontWeight = FontWeight(500), color = lerp(scheme.primary, scheme.onSurfaceVariant, pc)),
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) { ms, c ->
            val cw = c.maxWidth.toFloat()
            val p = q()
            // (CardTransform puts a loading page's cover here too: the same numbers.)
            val B = coverDp.dp.toPx()
            val sm = 36.dp.toPx()
            val top0 = inset + com.rubengb.kalena.ui.navigation.COLLECTION_COVER_TOP_DP.dp.toPx()
            // Where the small cover and text land: centred together in the bar, 10 apart.
            val smallTitleW = textMeasurer.measure(title, smallTitle).size.width.toFloat()
            val smallWhoW = textMeasurer.measure(who, smallWho).size.width.toFloat()
            val groupW = minOf(sm + 10.dp.toPx() + max(smallTitleW, smallWhoW), cw - 120.dp.toPx())
            val sx = cw / 2 - groupW / 2
            val sy = inset + (56.dp.toPx() - sm) / 2
            val size = lerpF(B, sm, p)
            val qx = 1 - (1 - p) * (1 - p)
            val cx = lerpF((cw - size) / 2, sx, qx)
            val cy = lerpF(top0, sy, p)
            val coverP = ms[0].measure(Constraints.fixed(size.roundToInt(), size.roundToInt()))
            val maxW = (cw - 48.dp.toPx()).roundToInt()
            val titleP = ms[1].measure(Constraints(maxWidth = maxW))
            val whoP = ms[2].measure(Constraints(maxWidth = maxW))
            val tw = max(titleP.width, whoP.width).toFloat()
            val gap = lerpF(4f, 0f, p).dp.toPx()
            val th = titleP.height + gap + whoP.height
            val mx = smooth(clamp01((p - 0.15f) / 0.4f))
            val my = smooth(clamp01((p - 0.35f) / 0.45f))
            val belowX = cx + size / 2 - tw / 2
            val belowY = cy + size + lerpF(24f, 8f, p).dp.toPx()
            val besideX = cx + size + 10.dp.toPx()
            val besideY = cy + size / 2 - th / 2
            val tx = lerpF(belowX, besideX, mx)
            val ty = lerpF(belowY, besideY, my)
            layout(c.maxWidth, c.maxHeight) {
                coverP.placeWithLayer(cx.roundToInt(), cy.roundToInt()) {
                    val r = lerpF(28f, 8f, p).dp.toPx()
                    shape = RoundedCornerShape(r)
                    clip = true
                    shadowElevation = lerpF(16f, 1f, p).dp.toPx()
                    ambientShadowColor = Color.Black.copy(alpha = 0.4f); spotShadowColor = Color.Black.copy(alpha = 0.4f)
                }
                // Centred lines under the cover, left-aligned beside it.
                val tIn = max(0f, (whoP.width - titleP.width) / 2f) * (1 - mx)
                val wIn = max(0f, (titleP.width - whoP.width) / 2f) * (1 - mx)
                titleP.place((tx + tIn).roundToInt(), ty.roundToInt())
                whoP.place((tx + wIn).roundToInt(), (ty + titleP.height + gap).roundToInt())
            }
        }
    }
}

/** The album / playlist header cover's side: 260 on a phone, 320 on a tablet (brief of 15-nov, section 7). */
internal fun collectionCoverDp(tablet: Boolean): Int = if (tablet) 320 else com.rubengb.kalena.ui.navigation.COLLECTION_COVER_DP

/**
 * Two panes (Rubén's trial A): a tablet held sideways. By the screen's way, not the page's: the
 * page narrows every frame as the player opens on the side, and by its own size it went from two
 * panes to one column half-way (review of 15-nov).
 */
@Composable
// (Not «and the page at least 600 wide» either: on a tablet 900–1031 wide, the page went under it
// as the player opened on the side, and the album changed layout half-way. Final review, 17-nov.)
internal fun collectionSplit(tablet: Boolean, @Suppress("UNUSED_PARAMETER") w: androidx.compose.ui.unit.Dp, @Suppress("UNUSED_PARAMETER") h: androidx.compose.ui.unit.Dp): Boolean =
    tablet && splitScreen(androidx.compose.ui.platform.LocalConfiguration.current) &&
        com.rubengb.kalena.ui.navigation.LocalCiderTrial.current.album == com.rubengb.kalena.ui.navigation.CiderAlbumTablet.SPLIT

/** A screen held sideways and wide enough for two panes. */
internal fun splitScreen(c: android.content.res.Configuration): Boolean =
    c.screenWidthDp > c.screenHeightDp && c.screenWidthDp >= 900

/** Where the split page's cover is, in the page (px): its pane 40 % wide, the cover at most 320, 80 under the status bar. */
internal fun splitCoverRect(w: Float, statusTop: Float, density: androidx.compose.ui.unit.Density): androidx.compose.ui.geometry.Rect = with(density) {
    val pane = w * SPLIT_SHARE
    val side = minOf(320.dp.toPx(), pane - 48.dp.toPx())
    androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset((pane - side) / 2f, statusTop + SPLIT_COVER_TOP.dp.toPx()), androidx.compose.ui.geometry.Size(side, side))
}

private const val SPLIT_SHARE = 0.4f
private const val SPLIT_COVER_TOP = 80

/**
 * Trial A of Rubén's brief (0.1, section 7): an album or playlist on a tablet held sideways in two
 * panes. On the left (40 %) the cover (at most 320, 28 corners), the title, who, what it is and
 * the buttons, fixed; on the right the songs, scrolling on their own.
 */
@Composable
private fun CollectionSplit(
    title: String,
    who: String,
    meta: String,
    cover: ArtworkRef?,
    localCover: String?,
    songs: List<Song>,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    onShuffle: () -> Unit,
    onWho: (() -> Unit)?,
    menu: List<MenuEntry>,
    contentPadding: PaddingValues,
    favoritesCover: Boolean,
    songSubtitle: (Song) -> String,
    onAlbumPage: Boolean,
    removeFromPlaylist: ((Int, Song) -> Unit)?,
    markInPlaylist: Boolean,
    playlistMark: Boolean,
    overCover: (@Composable (Modifier) -> Unit)?,
    list: LazyListState,
    discs: Boolean,
    badges: (@Composable () -> Unit)?,
    notice: String?,
    below: (LazyListScope.() -> Unit)?,
    onRefresh: (() -> Unit)?,
    refreshedWith: Any?,
    tools: (@Composable () -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val player by LocalAppContainer.current.player.state.collectAsStateWithLifecycle()
    val inset = com.rubengb.kalena.ui.navigation.pageStatusTop(density)
    var menuOpen by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = with(density) { maxWidth.toPx() }
        val rect = splitCoverRect(w, inset, density)
        val pane = maxWidth * SPLIT_SHARE
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.width(pane).fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = contentPadding.calculateBottomPadding()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(with(density) { rect.top.toDp() }))
                val side = with(density) { rect.width.toDp() }
                androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalHeroCorner provides { with(density) { 28.dp.toPx() } }) {
                    Box(
                        Modifier.size(side)
                            .graphicsLayer {
                                shape = RoundedCornerShape(28.dp); clip = true
                                shadowElevation = 16.dp.toPx()
                                ambientShadowColor = Color.Black.copy(alpha = 0.4f); spotShadowColor = Color.Black.copy(alpha = 0.4f)
                            }
                            .clearAndSetSemantics {},
                    ) {
                        if (favoritesCover) FavoritesArt(Modifier.fillMaxSize())
                        else {
                            Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), localPath = localCover)
                            Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), localPath = localCover, transparentPlaceholder = true, animate = true)
                            overCover?.invoke(Modifier.fillMaxSize())
                            if (playlistMark) com.rubengb.kalena.ui.material.MaterialPlaylistMark(cover, localCover, RoundedCornerShape(28.dp))
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    title, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
                    style = TextStyle(fontFamily = materialFamily, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight(600), color = scheme.onSurface),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    who, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp).then(if (onWho != null) Modifier.clickable(role = Role.Button, onClick = onWho) else Modifier),
                    style = TextStyle(fontFamily = materialFamily, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight(500), color = scheme.primary),
                )
                Text(meta, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, start = 24.dp, end = 24.dp))
                if (badges != null) Row(Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { badges() }
                ActionGroup(playShuffle(onPlay, onShuffle), Modifier.padding(top = 20.dp, start = 16.dp, end = 16.dp))
            }
            Box(Modifier.weight(1f).fillMaxSize()) {
            RefreshBox(onRefresh, refreshedWith) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                contentPadding = PaddingValues(top = with(density) { inset.toDp() } + 64.dp, bottom = contentPadding.calculateBottomPadding(), end = 16.dp),
            ) {
                if (notice != null) item(key = "notice") { NoticeLine(notice) }
                if (tools != null) item(key = "tools") { Box(Modifier.padding(horizontal = 8.dp)) { tools() } }
                collectionTracks(songs, discs, onAlbumPage) { i, s, number, pos, count ->
                    CollectionTrackRow(i, s, player.current?.id == s.id, onPlay, onAlbumPage, removeFromPlaylist, songSubtitle, markInPlaylist, count = count, number = number, pos = pos)
                }
                below?.invoke(this)
            }
            }
            }
        }
        // The songs going up under the status bar and the bar's buttons: the screen's colour behind them.
        TopScrim { if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) 1f else 0f }
        PageBar(onBack, scheme.onSurface, 0f) {
            if (menu.isNotEmpty()) Box {
                BarIcon("more_vert", "Más opciones", scheme.onSurface, 0f, { menuOpen = true })
                MaterialMenu(menuOpen, { menuOpen = false }, menu, look = MenuLook.GROUPED)
            }
        }
    }
}

/**
 * An album or playlist beside Biblioteca's list (3.13.0, Rubén 23-dic, the design he chose): the
 * cover with its title, who, what it is and its buttons at its right, and the songs right under it.
 */
@Composable
private fun CollectionPane(
    title: String, who: String, meta: String, cover: ArtworkRef?, localCover: String?, songs: List<Song>,
    onBack: () -> Unit, onPlay: (Int) -> Unit, onShuffle: () -> Unit, onWho: (() -> Unit)?, menu: List<MenuEntry>, contentPadding: PaddingValues,
    favoritesCover: Boolean, songSubtitle: (Song) -> String, onAlbumPage: Boolean, removeFromPlaylist: ((Int, Song) -> Unit)?, markInPlaylist: Boolean,
    playlistMark: Boolean, overCover: (@Composable (Modifier) -> Unit)?, list: LazyListState, discs: Boolean, badges: (@Composable () -> Unit)?, notice: String?,
    below: (LazyListScope.() -> Unit)?, onRefresh: (() -> Unit)?, refreshedWith: Any?, tools: (@Composable () -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val player by LocalAppContainer.current.player.state.collectAsStateWithLifecycle()
    val inset = with(density) { com.rubengb.kalena.ui.navigation.pageStatusTop(density).toDp() }
    val root = LocalPaneRoot.current
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    RefreshBox(onRefresh, refreshedWith) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = inset + if (root) 24.dp else 60.dp, bottom = contentPadding.calculateBottomPadding())) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Box(
                        Modifier.size(224.dp).graphicsLayer {
                            this.shape = shape; clip = true; shadowElevation = 10.dp.toPx()
                            ambientShadowColor = Color.Black.copy(alpha = 0.4f); spotShadowColor = Color.Black.copy(alpha = 0.4f)
                        }.clearAndSetSemantics {},
                    ) {
                        if (favoritesCover) FavoritesArt(Modifier.fillMaxSize())
                        else {
                            Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), localPath = localCover)
                            Artwork(cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), localPath = localCover, transparentPlaceholder = true, animate = true)
                            overCover?.invoke(Modifier.fillMaxSize())
                            if (playlistMark) com.rubengb.kalena.ui.material.MaterialPlaylistMark(cover, localCover, shape)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight(800)), color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                        Text(
                            who, style = MaterialTheme.typography.titleMedium, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp).then(if (onWho != null) Modifier.clickable(role = Role.Button, onClick = onWho) else Modifier),
                        )
                        Text(meta, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        if (badges != null) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { badges() }
                        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            MaterialButton("Reproducir", "play_arrow", filled = true, iconFill = true, height = 48.dp, sides = 20.dp, enabled = songs.isNotEmpty(), onClick = { onPlay(0) })
                            MaterialButton("Aleatorio", "shuffle", filled = false, height = 48.dp, sides = 20.dp, enabled = songs.isNotEmpty(), onClick = onShuffle)
                            if (menu.isNotEmpty()) Box {
                                IconButton48("more_vert", "Más opciones") { menuOpen = true }
                                MaterialMenu(menuOpen, { menuOpen = false }, menu, look = MenuLook.GROUPED)
                            }
                        }
                    }
                }
            }
            if (notice != null) item(key = "notice") { NoticeLine(notice) }
            if (tools != null) item(key = "tools") { Box(Modifier.padding(horizontal = 16.dp)) { tools() } }
            collectionTracks(songs, discs, onAlbumPage) { i, s, number, pos, count ->
                CollectionTrackRow(i, s, player.current?.id == s.id, onPlay, onAlbumPage, removeFromPlaylist, songSubtitle, markInPlaylist, count = count, number = number, pos = pos)
            }
            below?.invoke(this)
        }
    }
    TopScrim { if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 24.dp.toPx() }) 1f else 0f }
    if (!root) PageBar(onBack, scheme.onSurface, 0f) {}
}

/** The side of a page's centred column on a tablet (0 elsewhere): what goes under its songs uses it. */
val LocalCollectionSide = androidx.compose.runtime.compositionLocalOf { 0.dp }

/**
 * The songs of an album or playlist page: an album with several discs, «Disco N» before each, its
 * songs a block of their own; an album's songs with their own track numbers (as Galaxy's).
 */
private fun LazyListScope.collectionTracks(
    songs: List<Song>,
    discs: Boolean,
    onAlbumPage: Boolean,
    /** The tablet column's side (as its rows'), so «Disco N» lines up with the songs. */
    side: androidx.compose.ui.unit.Dp = 0.dp,
    row: @Composable (i: Int, s: Song, number: String, pos: Int, count: Int) -> Unit,
) {
    val blocks: List<Pair<Int?, List<Int>>> =
        if (discs) songs.indices.groupBy { songs[it].discNumber ?: 1 }.toList().map { (d, l) -> d to l }
        else listOf(null to songs.indices.toList())
    blocks.forEach { (disc, idx) ->
        if (disc != null) item(key = "disc_$disc") { Box(Modifier.padding(horizontal = side)) { MaterialShelfHead("Disco $disc") } }
        items(idx.size, key = { k -> "t${idx[k]}${songs[idx[k]].id}" }) { k ->
            val i = idx[k]
            val s = songs[i]
            row(i, s, if (onAlbumPage) "${s.trackNumber ?: (i + 1)}" else "${i + 1}", k, idx.size)
        }
    }
}

/** «Mostrando datos guardados: …» (Galaxy's line): what shows is the copy kept on the phone. */
@Composable
private fun NoticeLine(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
    )
}

/** Pull down to read the page again from Jellyfin (Galaxy's), when it can. */
@Composable
private fun RefreshBox(onRefresh: (() -> Unit)?, refreshedWith: Any?, content: @Composable () -> Unit) {
    if (onRefresh == null) content() else com.rubengb.kalena.ui.components.PullToRefresh(onRefresh, refreshedWith, content)
}

/** One song of an album or playlist page: its number (primary while it plays), title, who, length, ✓ and ⋮. */
@Composable
private fun CollectionTrackRow(
    i: Int,
    s: Song,
    now: Boolean,
    onPlay: (Int) -> Unit,
    onAlbumPage: Boolean,
    removeFromPlaylist: ((Int, Song) -> Unit)?,
    songSubtitle: (Song) -> String,
    markInPlaylist: Boolean,
    modifier: Modifier = Modifier,
    /** Of how many songs this is one (the new Material: the songs in one container of rounded ends). */
    count: Int = 0,
    /** What shows on its left (an album: its own track number). */
    number: String = "${i + 1}",
    /** Its place in its block (a disc's songs are a block of their own). */
    pos: Int = i,
) {
    val scheme = MaterialTheme.colorScheme
    // The new Material (16-nov): the songs as one block (Expressive's grouped list), 28 at its ends,
    // 6 between them; the one that plays in its own colour.
    val big = 28.dp; val small = 6.dp
    val group = RoundedCornerShape(if (pos == 0) big else small, if (pos == 0) big else small, if (pos == count - 1) big else small, if (pos == count - 1) big else small)
    // 3.0.1: each song has its ⋮ (and a long press opens the same menu).
    var menuOpen by remember { mutableStateOf(false) }
    val menu = rememberSongMenu(s, onAlbumPage = onAlbumPage, onRemoveFromPlaylist = removeFromPlaylist?.let { r -> { r(i, s) } })
    // Swiping it does what Ajustes says, as in the other styles (Jorge, 17-nov).
    MaterialSongSwipe(s, modifier.padding(horizontal = 16.dp).padding(bottom = if (pos < count - 1) 2.dp else 0.dp), group) {
    Row(
        Modifier.fillMaxWidth().clip(group)
            .background(if (now) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainer.copy(alpha = 0.72f)).songRowClicks(onPlay = { onPlay(i) }, onMenu = { menuOpen = true })
            .padding(start = 12.dp, end = 0.dp, top = 6.dp, bottom = 6.dp).semantics(mergeDescendants = false) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(number, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = if (now) LocalArtistText.current.takeOrElse { scheme.primary } else scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.width(20.dp).wrapContentWidth(unbounded = true))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge, color = if (now) scheme.primary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(songSubtitle(s), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // 3.3.0 (parity with Galaxy's rows, Jorge 18-nov): downloaded and favourite marks.
        val down = s.id in com.rubengb.kalena.ui.components.LocalDownloadedIds.current
        val fav = com.rubengb.kalena.ui.navigation.rememberIsFavorite(s.id, s.isFavorite) && com.rubengb.kalena.ui.theme.Sonora.visual.favorites
        // Together, close to each other (as Galaxy's), so the length keeps its place.
        if (down || fav) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (down) MSym("download_done", size = 18.dp, tint = scheme.primary, modifier = Modifier.semantics { contentDescription = "Disponible sin conexión" })
            if (fav) MSym("favorite", size = 18.dp, fill = true, tint = scheme.primary, modifier = Modifier.semantics { contentDescription = "Favorito" })
        }
        if (s.durationMs > 0) Text(formatDuration(s.durationMs), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = scheme.onSurfaceVariant)
        if (markInPlaylist) MaterialInPlaylistMark(s.id)
        SongMenuButton(menu, menuOpen) { menuOpen = it }
    }
    }
}

/** «Favoritas»' picture (purple to pink with a white heart), for its page. */
@Composable
internal fun FavoritesArt(modifier: Modifier) = Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF7B2FF7), Color(0xFFF107A3)))), contentAlignment = Alignment.Center) {
    MSym("favorite", size = 96.dp, fill = true, tint = Color.White)
}

/** The tablet's artist header with no wide picture: the photo in a circle over its colours (3.2.1 proposal). */
internal object ArtistHeaderTrial { var circle = true }

/**
 * The artist's page in style Material, exactly the prototype's `buildArtist`: the photo 340 high
 * behind (fading into the screen's colour at the bottom, a little dark at the top), the name big
 * (650 44/48) at its foot; shuffle, a big play and the artist's mix in one group; «Lo que más
 * escuchas» (ten songs, numbered) and «Álbumes» (their year under them).
 *
 * Scrolling, the photo stays behind with depth (it moves at 45 % of the list, grows 6 %, blurs
 * up to 14 and darkens to 45 %), the name travels and shrinks to the middle of the bar (44 → 16,
 * 650 → 500) and a small round photo comes in beside it at the very end; the bar's buttons lose
 * their dark circles. Let go half-way, the fling settles it ([headerSnapFling]).
 */
@Composable
fun MaterialArtistPage(
    name: String,
    photo: ArtworkRef?,
    face: ArtworkRef?,
    topSongs: List<Song>,
    albums: List<Album>,
    favorite: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onMix: () -> Unit,
    onSong: (Int) -> Unit,
    onAlbum: (Album) -> Unit,
    menu: List<MenuEntry>,
    contentPadding: PaddingValues,
    listState: LazyListState? = null,
    /** The artist's id: their songs' menus have no «Ir al artista» to them. */
    artistId: String? = null,
    /** «N álbumes · N singles y EPs» (Galaxy's), and pulling down reads the page again (3.3.0). */
    summary: String? = null,
    onRefresh: (() -> Unit)? = null,
    refreshedWith: Any? = null,
    /** The artist's moving picture (Apple Music), over the photo when there is one (Jorge, 4-nov). */
    video: com.rubengb.kalena.data.artwork.AppleVideo? = null,
    /**
     * The artist's logo (Apple Music's, else Jellyfin's; Rubén, 3 and 4-nov: «los logos de los
     * artistas»): at the foot of the photo in place of the name, which takes over as the header
     * folds. Without one, or if it does not load, the name as always.
     */
    logo: String? = null,
    /**
     * Tablet: Apple Music's wide picture of the artist (as Galaxy's), filling the band (Jorge's
     * video of 9-nov: «algunas imágenes anchas no se aplican y se ve el corte con ese difuminado»).
     */
    wide: String? = null,
    /** A small copy of [wide], shown first while the big one comes (Rubén, 19-nov). */
    widePreview: String? = null,
) {
    // Jorge's video of 9-nov (tablet): while the photo came, its initials («WK» on purple) showed in
    // the header. Only an artist with no photo has them; else the copy already seen (the card's,
    // from the caches) is under the big one at once, and nothing until then.
    val initials = name.takeIf { photo?.tag == null }
    val scheme = MaterialTheme.colorScheme
    var logoShown by remember(logo) { mutableStateOf(false) }
    // The logo comes in over the name softly (Rubén's video of 11-nov: the name, then the logo at once).
    // One already in memory is there from the first frame, as before.
    val logoFade = remember(logo) { androidx.compose.animation.core.Animatable(0f) }
    val logoSince = remember(logo) { System.nanoTime() }
    LaunchedEffect(logoShown) {
        when {
            !logoShown -> logoFade.snapTo(0f)
            System.nanoTime() - logoSince < 80_000_000L -> logoFade.snapTo(1f)
            else -> logoFade.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.effects())
        }
    }
    val logoIn: () -> Float = { logoFade.value }
    // One after the other, never both (Jorge's video of 24-nov, CA7RIEL & Paco Amoroso on the
    // tablet: halfway the written name and the logo showed one over the other, two titles at once).
    val nameOut: () -> Float = { clamp01(logoFade.value * 2f) }
    val logoUp: () -> Float = { clamp01(logoFade.value * 2f - 1f) }
    val density = LocalDensity.current
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val list = listState ?: rememberLazyListState()
    val inset = com.rubengb.kalena.ui.navigation.pageStatusTop(density)
    // The header takes the photo's own shape where it can (Rubén, 3-nov: «que la imagen no se vea
    // cortada»): on the phone as tall as the photo is at the screen's width, between the prototype's
    // 340 and a square; on the tablet a fixed band, the photo whole in it over itself blurred.
    // Jorge, 9-nov: «dan como un pequeño parpadeo mientras cargan»: the shape was only known when the
    // big photo came, and then the header changed (its height on the phone; on the tablet from
    // filling the band to whole in the middle). Now it is read from the small copy (in the caches,
    // at once) and remembered for the next time the page opens.
    val shapeKey = photo?.toString()
    // Opened out of a card: the picture that card was showing, the one that travelled here. Under
    // the header's own until it comes (Rubén's video of 11-nov, 15:47: the page opened dark, its
    // photo came a moment later), and its shape the header's the first time.
    val carried = com.rubengb.kalena.ui.navigation.LocalArtSpots.current?.cardPicture(com.rubengb.kalena.ui.navigation.LocalEntryId.current)
    var aspect by remember(photo) {
        mutableFloatStateOf(shapeKey?.let { KNOWN_PHOTO_SHAPES[it] } ?: carried?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height } ?: 0f)
    }
    val readShape: (android.graphics.drawable.Drawable) -> Unit = { d ->
        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
            val a = d.intrinsicWidth.toFloat() / d.intrinsicHeight
            if (kotlin.math.abs(a - aspect) > 0.02f) aspect = a
            if (shapeKey != null) KNOWN_PHOTO_SHAPES[shapeKey] = a
        }
    }
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val headDp = if (tablet) 420.dp else if (aspect > 0f) (screenW / aspect).coerceIn(340.dp, screenW) else 340.dp
    val headPx = with(density) { headDp.toPx() }
    val range: () -> Float = { max(1f, headPx + with(density) { 20.dp.toPx() } - (inset + with(density) { 64.dp.toPx() })) }
    val y: () -> Float = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else headPx * 4 }
    val q: () -> Float = { clamp01(y() / range()) }
    var menuOpen by remember { mutableStateOf(false) }
    // The tablet's circle (an artist with no wide picture): it scrolls with the page (Jorge's video
    // of 14-dic, Emilia): going up at 0,55 of the list, the name and the buttons went over it.
    var bandFollows by remember { mutableStateOf(false) }
    val big = if (tablet) 64f else 44f

    Box(Modifier.fillMaxSize().background(scheme.surface)) {
        // The photo: behind the list, not part of it (it keeps its depth while the list moves).
        Box(
            Modifier.fillMaxWidth().height(headDp).graphicsLayer {
                val yy = y().coerceAtMost(headPx * 2)
                val s = if (bandFollows) 1f else 1f + 0.06f * q()
                scaleX = s; scaleY = s
                // Its lower edge on a whole pixel (Rubén's video of 9-nov: a light line between the
                // photo or video and the page). Going up at 0,45 of the list and scaled from the
                // middle, it fell between two pixels and that row came out lighter; with the edge
                // rounded, measured in PageShots.artistEdge, there is none at any fold.
                val h = size.height
                val bottom = h / 2f + s * h / 2f + (-yy + if (bandFollows) 0f else yy * 0.45f)
                translationY = kotlin.math.round(bottom) - (h / 2f + s * h / 2f)
                // Jorge's video of 4-nov (tablet): the blurred copy behind the photo is drawn 1,3 times
                // bigger and spilled out under the header, a light band across the buttons and «Lo que
                // más escuchas» that moved with the list. Nothing of the header goes out of its band.
                clip = true
            },
        ) {
            // Rubén, 19-nov: «que no salga la foto estándar y de golpe salga el vídeo o la foto ancha»:
            // the wide picture (its small copy first) now fades in over the photo (450 ms) instead
            // of appearing at once; the photo underneath keeps its place until the fade is over, so
            // it does not jump from whole-in-the-middle to filling the band during it. One already
            // in memory is there from the first frame, as before.
            var wideShown by remember(wide) { mutableStateOf(false) }
            val wideFade = remember(wide) { androidx.compose.animation.core.Animatable(0f) }
            val wideSince = remember(wide) { System.nanoTime() }
            LaunchedEffect(wideShown) {
                when {
                    !wideShown -> wideFade.snapTo(0f)
                    System.nanoTime() - wideSince < 80_000_000L -> wideFade.snapTo(1f)
                    else -> wideFade.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.slowEffects())
                }
            }
            val wideDone = wideFade.value >= 1f
            val wholeOnTablet = tablet && aspect in 0.01f..1.5f && !wideDone
            // Jorge, 17-nov: an artist with no wide picture nor video (Halsey) «hay que darle una
            // vuelta»: the photo stood in the middle of the band with itself blurred at its sides.
            // Now the band in the photo's own colours (as the player and the albums) and the photo
            // whole in a big circle over them, as the artists everywhere else in Material.
            val circle = wholeOnTablet && ArtistHeaderTrial.circle && video == null
            androidx.compose.runtime.SideEffect { bandFollows = circle }
            val circleSide = (headDp * 0.62f)
            if (circle) {
                // The band in the page's colour, the foot of the photo's (Jorge, 14-dic, Apple Music's
                // artist pages): [ArtistColours]. Nothing to draw: the page's own background.
            } else if (wholeOnTablet) {
                // Not much wider than tall (most artists' photos): itself blurred across the band and
                // whole in the middle, so heads are neither huge nor cut.
                // Not the photo the card's flies to (Rubén, 12-nov, 22:03: tablet animations done
                // «como si fueses un cirujano»): the biggest picture of the artist on the page was
                // taken for it, this blurred copy 1,3 times the band, so the flying photo carried the
                // blurred sides, the name and the buttons (measured: 1,5 wide for 1 high).
                androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
                    Artwork(photo, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.blur(40.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp), monogram = initials, transparentPlaceholder = initials == null)
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
            }
            // The blur grows with the scroll in the drawing only (Jorge, 3-nov): reading it here
            // rebuilt the whole header on every frame of the scroll.
            // Jorge's video of 4-nov (tablet): the big photo took a moment and its initial («J» on a
            // gold field) showed meanwhile. Under it, the small picture the card already showed (in
            // memory), so the page opens with the photo; the big one sharpens it when it comes.
            Artwork(
                photo, contentDescription = null,
                modifier = if (circle) Modifier.align(Alignment.TopCenter).padding(top = headDp * 0.1f).size(circleSide) else if (wholeOnTablet) Modifier.fillMaxHeight().aspectRatio(aspect).align(Alignment.Center) else Modifier.fillMaxSize(),
                size = ArtSize.SMALL, shape = if (circle) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(0.dp), monogram = initials, transparentPlaceholder = initials == null,
                alignment = androidx.compose.ui.BiasAlignment(0f, -0.6f),
                onPicture = readShape,
                // Rubén's videos of 16-dic, 01:21 and 01:26 (Ana Mena on the tablet, Becky G on the
                // phone): an artist with no photo of their own in Jellyfin (the one shown found by
                // name) had no header picture for the page's way back into its card, so holding the
                // back gesture a small copy of the card's picture sat at the top over this one.
                spotId = artistId,
            )
            if (carried != null) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val painter = remember(carried) { carried.asPainter(context) }
                androidx.compose.foundation.Image(
                    painter, contentDescription = null,
                    modifier = if (circle) Modifier.align(Alignment.TopCenter).padding(top = headDp * 0.1f).size(circleSide).clip(androidx.compose.foundation.shape.CircleShape) else if (wholeOnTablet) Modifier.fillMaxHeight().aspectRatio(aspect).align(Alignment.Center) else Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = androidx.compose.ui.BiasAlignment(0f, -0.6f),
                )
            }
            Artwork(
                photo, contentDescription = null,
                modifier = (if (circle) Modifier.align(Alignment.TopCenter).padding(top = headDp * 0.1f).size(circleSide) else if (wholeOnTablet) Modifier.fillMaxHeight().aspectRatio(aspect).align(Alignment.Center) else Modifier.fillMaxSize()).graphicsLayer {
                    val r = q() * 14f * this.density
                    // On the tablet the photo sits whole in the band: blurred, its edges fade into the
                    // blurred copy behind (Decal) instead of showing as a box (Jorge's video, 4-nov).
                    renderEffect = if (r > 0.5f * this.density && android.os.Build.VERSION.SDK_INT >= 31) androidx.compose.ui.graphics.BlurEffect(r, r, if (wholeOnTablet) androidx.compose.ui.graphics.TileMode.Decal else androidx.compose.ui.graphics.TileMode.Clamp) else null
                },
                size = ArtSize.XL, shape = if (circle) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(0.dp), transparentPlaceholder = true,
                // Faces are in the upper part: a crop keeps the top.
                alignment = androidx.compose.ui.BiasAlignment(0f, -0.6f),
                // Animated pictures in Jellyfin (an artist's «video») move here.
                animate = true,
                onPicture = readShape,
                spotId = artistId,
            )
            // The wide picture over the Jellyfin one, once it is there (until then, that one as always):
            // its small copy, then the big one over it (the same picture, sharper).
            if (wide != null) Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = wideFade.value
                    val r = q() * 14f * this.density
                    renderEffect = if (r > 0.5f * this.density && android.os.Build.VERSION.SDK_INT >= 31) androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp) else null
                },
            ) {
                val context = androidx.compose.ui.platform.LocalContext.current
                var bigShown by remember(wide) { mutableStateOf(false) }
                if (widePreview != null && !bigShown) coil3.compose.AsyncImage(
                    model = coil3.request.ImageRequest.Builder(context).data(widePreview).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = androidx.compose.ui.BiasAlignment(0f, APPLE_KEEP_TOP),
                    onSuccess = { wideShown = true },
                    modifier = Modifier.fillMaxSize(),
                )
                coil3.compose.AsyncImage(
                    model = coil3.request.ImageRequest.Builder(context).data(wide).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    // As the video's (Apple's pictures have the face near the middle: keeping the top
                    // showed Ana Mena's sky and hair).
                    alignment = androidx.compose.ui.BiasAlignment(0f, APPLE_KEEP_TOP),
                    onSuccess = { wideShown = true; bigShown = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Jorge, 4-nov: «si hay, en vez de la foto del artista que salga el vídeo banner», as
            // Galaxy's did: over the photo (its first frame shows meanwhile), still with «Reducir
            // movimiento» or the battery saver.
            if (video != null && !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion && !com.rubengb.kalena.ui.components.rememberPowerSaveMode()) {
                com.rubengb.kalena.ui.artist.HeroVideo(video.url, aspect = if (tablet) 9f / 16f else 1f, keepTop = APPLE_KEEP_TOP)
            }
            // brightness(1 → 0.45)
            if (!circle) Box(Modifier.fillMaxSize().graphicsLayer { alpha = lerpF(0f, 0.55f, q()) }.background(Color.Black))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x59000000), 0.28f to Color.Transparent, 0.48f to Color.Transparent, 1f to scheme.surface)))
        }
        RefreshBox(onRefresh, refreshedWith) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = contentPadding, flingBehavior = headerSnapFling(list, range)) {
            item(key = "head") { Spacer(Modifier.fillMaxWidth().height(headDp)) }
            item(key = "actions") {
                ActionGroup(
                    listOf(
                        GroupButton("Aleatorio", "shuffle", onShuffle) { s, m -> RoundButton("shuffle", "Aleatorio", onShuffle, m, s) },
                        GroupButton("Reproducir", "play_arrow", onPlay) { s, m -> PlayBig(onPlay, m, s) },
                        GroupButton("Mezcla", "sensors", onMix) { s, m -> RoundButton("sensors", "Mezcla de $name: sus canciones y otras parecidas", onMix, m, s) },
                    ),
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                    space = 12.dp,
                )
            }
            // «N álbumes · N singles y EPs», as Galaxy's (3.3.0).
            if (summary != null) item(key = "summary") {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp))
            }
            // «Canciones»: all the artist's songs, theirs and those they take part in, then the albums.
            // Under each, all its artists, as Spotify (Rubén, 12-nov, 17:19).
            if (topSongs.isNotEmpty()) {
                item(key = "top_h") { MaterialShelfHead("Canciones") }
                // As Galaxy's (Jorge, 11-nov): columns of four side by side; swipe for the next four,
                // the next column peeking in at the edge.
                item(key = "top") { SongColumns("top", topSongs, artistId, { it.artistLine }, onSong) }
            }
            if (albums.isNotEmpty()) {
                item(key = "al_h") { MaterialShelfHead("Álbumes") }
                item(key = "al") {
                    FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(albums, key = { it.id }) { a -> MaterialAlbumCard(a.title, a.year?.toString(), a.artwork, com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.ALBUM, a.id, a.title, a.artistLine.ifBlank { null }, a.artwork, a.artists.firstOrNull()?.id)) { onAlbum(a) } }
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(collapseRoom(list, range))) }
        }
        }
        TopScrim { clamp01((q() - 0.85f) / 0.15f) }
        // The bar: white icons on dark circles that fade as the header goes; the heart pink when on.
        val pill = 1f - q()
        val beat = remember { Animatable(1f) }
        LaunchedEffect(favorite) { if (beat.value == 1f && favorite) { beat.animateTo(1.3f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial()); beat.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial()) } }
        PageBar(onBack, Color.White, pill) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // Favoritos off: no heart (as Galaxy).
                if (com.rubengb.kalena.ui.theme.Sonora.visual.favorites) BarIcon(
                    "favorite", if (favorite) "Quitar de favoritos" else "Artista favorito", if (favorite) Color(0xFFFF8FA3) else Color.White, pill, onFavorite, fill = favorite,
                    iconModifier = Modifier.graphicsLayer { scaleX = beat.value; scaleY = beat.value },
                )
                if (menu.isNotEmpty()) Box {
                    BarIcon("more_vert", "Más opciones", Color.White, pill, { menuOpen = true })
                    MaterialMenu(menuOpen, { menuOpen = false }, menu, look = MenuLook.GROUPED)
                }
            }
        }
        // The travelling name, and the small photo beside its landing place.
        val pc = q()
        Layout(
            content = {
                // Whole, never «Sabrina Carpe…» (Rubén, 15-dic: «que se vean bien los nombres y no se
                // vean cortados»): a long name gets smaller until it fits on its line (down to 45 %),
                // as Apple Music; only a name too long even then keeps the «…».
                val size = lerpF(big, 16f, pc)
                androidx.compose.foundation.text.BasicText(
                    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    // With the logo shown, the name comes in as the header folds (and the logo goes).
                    modifier = Modifier.semantics { heading() }.graphicsLayer { alpha = 1f - nameOut() * (1f - clamp01((q() - 0.25f) / 0.35f)) },
                    style = TextStyle(
                        fontFamily = materialFamily, fontSize = size.sp, lineHeight = lerpF(big + 4f, 22f, pc).sp,
                        fontWeight = FontWeight(lerpF(650f, 500f, pc).roundToInt()), letterSpacing = lerpF(-0.5f, 0f, pc).sp, color = lerp(LocalArtistText.current.takeOrElse { scheme.primary }, scheme.onSurface, pc),
                        textAlign = TextAlign.Center,
                    ),
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = minOf(size, maxOf(16f, size * 0.45f)).sp, maxFontSize = size.sp, stepSize = 0.5.sp),
                )
                Artwork(face, contentDescription = null, modifier = Modifier.size(32.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = name)
                if (logo != null) coil3.compose.AsyncImage(
                    model = coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(logo).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    onSuccess = { logoShown = true },
                    onError = { logoShown = false },
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) { ms, c ->
            val cw = c.maxWidth.toFloat()
            val p = q()
            val nameP = ms[0].measure(Constraints(maxWidth = (cw - 48.dp.toPx()).roundToInt()))
            val faceP = ms[1].measure(Constraints.fixed(32.dp.roundToPx(), 32.dp.roundToPx()))
            // Where it lands: the group [photo 32 · 10 · name] centred in the bar.
            val slotW = minOf(nameP.width.toFloat(), cw - 120.dp.toPx() - 42.dp.toPx())
            val groupW = 32.dp.toPx() + 10.dp.toPx() + slotW
            val gx = cw / 2 - groupW / 2
            val barMid = inset + 28.dp.toPx()
            val slotCx = gx + 42.dp.toPx() + slotW / 2
            // Where it starts: centred at the foot of the photo (bottom 8, scrolling with the page).
            val startY = headPx - 8.dp.toPx() - nameP.height - y().coerceAtMost(headPx * 2)
            val nx = lerpF(cw / 2, slotCx, p) - nameP.width / 2
            val ny = lerpF(startY, barMid - nameP.height / 2, p)
            val f = clamp01((p - 0.92f) / 0.08f)
            // The logo: up to 72 % of the width and 72 (tablet 96) high, standing on the name's place.
            val logoH = (if (tablet) 96.dp else 72.dp).roundToPx()
            val logoW = (cw * 0.72f).roundToInt().coerceAtMost(420.dp.roundToPx())
            val logoP = ms.getOrNull(2)?.measure(Constraints.fixed(logoW, logoH))
            layout(c.maxWidth, c.maxHeight) {
                logoP?.placeWithLayer(((cw - logoW) / 2).roundToInt(), (startY + nameP.height - logoH).roundToInt()) {
                    alpha = logoUp() * (1f - clamp01(p / 0.35f))
                }
                nameP.place(nx.roundToInt(), ny.roundToInt())
                faceP.placeWithLayer(gx.roundToInt(), (barMid - 16.dp.toPx()).roundToInt()) { alpha = f; val s = lerpF(0.6f, 1f, f); scaleX = s; scaleY = s }
            }
        }
    }
}

/** The written name goes, then the logo comes (half each). */
private const val LOGO_SWAP_MS = 360

/** `.round-btn`: 56 round in secondary-container; pressed its corners go to 16 and it shrinks to 94 %. */
@Composable
private fun RoundButton(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, interactionSource: MutableInteractionSource? = null) {
    val scheme = MaterialTheme.colorScheme
    val press = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 16.dp else 28.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "rbCorner")
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "rbScale")
    Box(
        modifier.height(56.dp).widthIn(min = 56.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(corner)).background(scheme.secondaryContainer)
            .clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { MSym(icon, tint = scheme.onSecondaryContainer) }
}

/** `.play-big`: 96 × 72 in primary, round (36); pressed 20 corners and 97 %. */
@Composable
private fun PlayBig(onClick: () -> Unit, modifier: Modifier = Modifier, interactionSource: MutableInteractionSource? = null) {
    val scheme = MaterialTheme.colorScheme
    val press = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 20.dp else 36.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "pbCorner")
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "pbScale")
    Box(
        modifier.widthIn(min = 96.dp).height(72.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(corner)).background(scheme.primary)
            .clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Reproducir", onClick = onClick)
            .semantics { contentDescription = "Reproducir" },
        contentAlignment = Alignment.Center,
    ) { MSym("play_arrow", size = 40.dp, fill = true, tint = scheme.onPrimary) }
}

/** Width / height of artists' photos already seen, by picture: the header has its shape at once. */
private val KNOWN_PHOTO_SHAPES = java.util.concurrent.ConcurrentHashMap<String, Float>()

/** Where Apple's pictures and videos are cut in the header, from -1 (the top) to 1: near the middle. */
private const val APPLE_KEEP_TOP = -0.2f

/**
 * An artist's songs as columns of four side by side (as Galaxy's, Jorge, 11-nov): swipe for the
 * next four, the next column peeking in at the edge. [below]: the line under each title.
 */
@Composable
private fun SongColumns(key: String, songs: List<Song>, artistId: String?, below: (Song) -> String, onSong: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val pages = remember(songs) { songs.chunked(4) }
    // (Only which song plays: not every change of the player's state, a pause, a load…)
    val playerState = LocalAppContainer.current.player.state.collectAsStateWithLifecycle()
    val playing by remember { androidx.compose.runtime.derivedStateOf { playerState.value.current?.id } }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columnWidth = minOf(if (pages.size > 1) maxWidth - 40.dp else maxWidth, 480.dp)
        val pagerState = androidx.compose.foundation.pager.rememberPagerState { pages.size }
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            pageSize = androidx.compose.foundation.pager.PageSize.Fixed(columnWidth),
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top,
            key = { "${key}_page_$it" },
        ) { p ->
            Column(Modifier.width(columnWidth).padding(horizontal = 8.dp)) {
                val n = pages[p].size
                pages[p].forEachIndexed { j, s ->
                    val i = p * 4 + j
                    var songMenuOpen by remember { mutableStateOf(false) }
                    val songMenu = rememberSongMenu(s, onArtistPage = artistId)
                    // The new Material (16-nov): each column of four as one block, as the album's
                    // songs (28 at its ends, 6 between them); the one that plays in its own colour.
                    val now = s.id == playing
                    val big = 28.dp; val small = 6.dp
                    val group = RoundedCornerShape(if (j == 0) big else small, if (j == 0) big else small, if (j == n - 1) big else small, if (j == n - 1) big else small)
                    Row(
                        Modifier.padding(bottom = if (j < n - 1) 2.dp else 0.dp).fillMaxWidth().clip(group)
                            .background(if (now) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainer.copy(alpha = 0.72f))
                            .songRowClicks(onPlay = { onSong(i) }, onMenu = { songMenuOpen = true }).padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = if (now) LocalArtistText.current.takeOrElse { scheme.primary } else scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.width(20.dp).wrapContentWidth(unbounded = true))
                        Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp))
                        Column(Modifier.weight(1f)) {
                            // Jorge, 10-nov: long names move instead of «…».
                            com.rubengb.kalena.ui.components.MarqueeText(s.title, MaterialTheme.typography.bodyLarge, if (now) LocalArtistText.current.takeOrElse { scheme.primary } else scheme.onSurface)
                            com.rubengb.kalena.ui.components.MarqueeText(below(s), MaterialTheme.typography.bodyMedium, scheme.onSurfaceVariant)
                        }
                        MaterialInPlaylistMark(s.id)
                        SongMenuButton(songMenu, songMenuOpen) { songMenuOpen = it }
                    }
                }
            }
        }
    }
}

/** The sort button of Material's lists (Biblioteca, a playlist): ⇅ and what it is, its menu under it. */
@Composable
internal fun MaterialSortButton(label: String, entries: List<MenuEntry>) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { open = true }.padding(start = 8.dp, end = 12.dp)
                .semantics { contentDescription = "Ordenar: $label" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MSym("swap_vert", size = 20.dp, tint = scheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
        }
        MaterialMenu(open, { open = false }, entries, fromRight = false, look = MenuLook.CHOICE)
    }
}


/** Reproducir and Aleatorio of an album's or a playlist's page, as an [ActionGroup]. */
private fun playShuffle(onPlay: (Int) -> Unit, onShuffle: () -> Unit) = listOf(
    GroupButton("Reproducir", "play_arrow", { onPlay(0) }) { s, m -> MaterialButton("Reproducir", "play_arrow", filled = true, onClick = { onPlay(0) }, iconFill = true, modifier = m, interactionSource = s) },
    GroupButton("Aleatorio", "shuffle", onShuffle) { s, m -> MaterialButton("Aleatorio", "shuffle", filled = false, onClick = onShuffle, modifier = m, interactionSource = s) },
)
