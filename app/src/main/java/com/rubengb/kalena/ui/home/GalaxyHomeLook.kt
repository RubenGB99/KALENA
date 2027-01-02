package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawWithContent
import com.rubengb.kalena.ui.theme.drawAurora
import com.rubengb.kalena.ui.theme.GALAXY_PLAYER_AURORA_PACE
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.asCollection
import com.rubengb.kalena.ui.theme.Sonora

/**
 * 27-dic, Jorge: «Galaxy se está quedando obsoleta y aburrida… es plano, simple y aburrido». Galaxy's
 * look for Inicio (and, next, Biblioteca): One UI. Only the look changes: the same sections as
 * Material's, in the same order, doing the same.
 */
enum class GalaxyHomeLook {
    /** As it was (3.17): flat, every section a row of squares. Car mode and the other styles. */
    TODAY,
    /**
     * «One UI» (Jorge, 27-dic: «Galaxy tiene que representar One UI: si Samsung tuviera un servicio de música
     * como Apple Music, ¿cómo sería?»; and «eso es One UI 5, no es actual»): One UI 8.5/9 as on his phone
     * (his video of 27-dic: Galaxy Themes, Samsung Health, Galería, Ajustes): the top washed in a colour, wide
     * banners with a 1/n count, tall posters, bold section titles, songs in rounded cards, sections that rise in.
     */
    ONEUI,
}

/** One UI 9's colours for Galaxy (from Jorge's phone, 27-dic): the page, its cards, the tiles, the fine lines. */
internal object OneUi {
    // 3.24.0 (Jorge, 2-ene: «el fondo negro», the black and dark grey of One UI's SmartThings settings, measured):
    // the page #010101, the cards #161616, the lines between rows #323232.
    val page @Composable get() = if (Sonora.colors.isDark) Color(0xFF010101) else Color(0xFFF2F2F4)
    val block @Composable get() = if (Sonora.colors.isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val tile @Composable get() = if (Sonora.colors.isDark) Color(0xFF2C2C2F) else Color(0xFFE6E6EA)
    val line @Composable get() = if (Sonora.colors.isDark) Color(0xFF323232) else Color.Black.copy(alpha = 0.07f)
    val shape = RoundedCornerShape(26.dp)
    /** A section's card over the coloured page (3.19.45, as Samsung Health's): dark, barely see-through. */
    val card @Composable get() = if (Sonora.colors.isDark) Color(0xFF161616) else Color.White.copy(alpha = 0.82f)
}

val LocalGalaxyHomeLook = staticCompositionLocalOf { GalaxyHomeLook.TODAY }

/** A section of Inicio: in One UI, coming in with a small rise; otherwise as it was. */
@Composable
internal fun Modifier.homePanel(card: Boolean = true): Modifier = when (LocalGalaxyHomeLook.current) {
    // As Samsung Health (Jorge, 30-dic): each section on its own dark card over the coloured page; [card] false for
    // the ones that are already glass (songs, playlists) or full pictures («Hecho para ti», the bands).
    GalaxyHomeLook.ONEUI -> if (!card) oneUiAppear().padding(top = 6.dp) else {
        val side = if (LocalLayoutClassIsWide()) 24.dp else 12.dp
        oneUiAppear().padding(start = side, end = side, top = 6.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(28.dp)).background(OneUi.card).padding(top = 6.dp, bottom = 2.dp)
    }
    else -> this
}

/**
 * One UI's grouped list for a section of songs: rows (cover, title, artist) with a fine line between
 * them in a rounded card, four to a card; with more, the cards side by side, as many as it takes, so
 * every song is there as in Material's row of them.
 */
@Composable
internal fun OneUiSongList(songs: List<Song>, onClick: (Int) -> Unit, onLongClick: (Song) -> Unit, numbered: Boolean = false) {
    // Up to five, one card (Tu semana's five were four and a lonely one; Jorge's video, 28-dic); more, cards of four.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // On the width the window will settle at (the player's panel may be opening), so nothing jumps halfway.
        val settled = maxWidth + LocalWidthToCome.current
        val wide = settled > 700.dp
        // A tablet: the width filled, never a card alone with black beside it (Jorge, 29-dic): the songs shared
        // out among as many cards as fit side by side (two songs, two cards); many, cards of four that slide.
        val avail = maxWidth - 40.dp
        // How many across from the width it settles at (the player's panel may be opening: no reshuffle halfway).
        val cols = ((settled - 40.dp + 10.dp) / 340.dp).toInt().coerceIn(2, 4)
        // Many: as even as can be, never a card with one song left over (13 → 4, 3, 3, 3).
        val even = { per: Int -> val n = (songs.size + per - 1) / per; songs.chunked((songs.size + n - 1) / n) }
        val pages = if (!wide) { if (songs.size <= 5) listOf(songs) else even(4) }
            else if (songs.size <= cols * 5) songs.chunked((songs.size + cols - 1) / cols) else even(4)
        val starts = pages.runningFold(0) { a, pg -> a + pg.size }
        val w = if (wide) (if (pages.size <= cols) (avail - 10.dp * (pages.size - 1)) / pages.size else (avail - 10.dp * (cols - 1)) / cols)
            else if (pages.size == 1) maxWidth - 40.dp else maxWidth - 60.dp
        val row = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyRow(state = row, flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(row),
            contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(pages) { p, page ->
                Column(Modifier.width(w).oneUiGlass(OneUi.shape, radius = 26.dp).padding(vertical = 6.dp)) {
                    page.forEachIndexed { k, s ->
                        if (k > 0) androidx.compose.material3.HorizontalDivider(Modifier.padding(start = if (numbered) 112.dp else 84.dp, end = 18.dp), color = OneUi.line)
                        Row(
                            Modifier.fillMaxWidth()
                                .combinedClickable(role = Role.Button, onClick = { onClick(starts[p] + k) }, onLongClick = { onLongClick(s) }, onLongClickLabel = "Más opciones")
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // «Tu semana» numbered, as Material's.
                            if (numbered) Text("${starts[p] + k + 1}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textSecondary,
                                modifier = Modifier.width(28.dp))
                            Artwork(ref = s.artwork, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp))
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(s.title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * «One UI», Jorge 27-dic («sigue siendo aburrido» → «Color arriba»): the top of the page washed in a
 * colour (what plays) fading into it, as Samsung Health's yellow-green. Behind the list, moving up
 * with it: [scrolled] is how far the page has gone (px), so it never vanishes all at once.
 */
@Composable
internal fun OneUiWash(color: Color, scrolled: () -> Float, tall: Dp = 460.dp) {
    val strong = if (Sonora.colors.isDark) 0.62f else 0.40f
    val c by androidx.compose.animation.animateColorAsState(color, androidx.compose.animation.core.tween(900), label = "wash")
    Box(
        Modifier.fillMaxWidth().height(tall)
            .graphicsLayer { val y = scrolled(); translationY = -y; alpha = if (y >= size.height) 0f else 1f }
            .background(Brush.verticalGradient(0f to c.copy(alpha = strong), 0.45f to c.copy(alpha = strong * 0.45f), 1f to Color.Transparent)),
    )
}

/**
 * How far [state] has gone from its top, in px, for what moves with it from outside it: exact while
 * the first item shows; then added up from the scrolls; if it starts already down (back to the page),
 * far enough that nothing of the top shows.
 */
@Composable
internal fun rememberPageScroll(state: androidx.compose.foundation.lazy.LazyListState): Pair<androidx.compose.ui.input.nestedscroll.NestedScrollConnection, () -> Float> {
    val far = with(androidx.compose.ui.platform.LocalDensity.current) { 2000.dp.toPx() }
    val total = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(if (state.firstVisibleItemIndex > 0) far else state.firstVisibleItemScrollOffset.toFloat()) }
    val connection = androidx.compose.runtime.remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                total.floatValue = (total.floatValue - consumed.y).coerceAtLeast(0f)
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    // At the top it is exact again (also after a jump to the top, which no scroll reports).
    androidx.compose.runtime.LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (i, o) -> if (i == 0) total.floatValue = o.toFloat() }
    }
    return connection to { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else total.floatValue }
}

/**
 * The page fading out at the top as it scrolls, as a mask on the list (3.19.40): what goes up melts into the aurora
 * behind instead of a band of the page's colour over it (Jorge, 29-dic: «que no tenga zonas negras»). Its own
 * layer only while scrolled.
 */
internal fun Modifier.oneUiTopMask(scrolled: () -> Float): Modifier = this
    .graphicsLayer { compositingStrategy = if (scrolled() > 0f) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        val a = (scrolled() / 56.dp.toPx()).coerceIn(0f, 1f)
        if (a > 0f) drawRect(
            Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - a), 0.5f to Color.Black.copy(alpha = 1f - a * 0.85f), 1f to Color.Black, startY = 0f, endY = 96.dp.toPx()),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }

/** The sections of Inicio that have already risen in (kept by its ViewModel): back to Inicio, nothing rises again. */
val LocalRisen = staticCompositionLocalOf<MutableSet<Int>?> { null }

/** «One UI» («Más movimiento»): a section comes in with a small rise the first time it reaches the screen. */
@Composable
internal fun Modifier.oneUiAppear(): Modifier {
    if (LocalGalaxyHomeLook.current != GalaxyHomeLook.ONEUI || Sonora.visual.reduceMotion) return this
    val id = androidx.compose.runtime.currentCompositeKeyHash
    val risen = LocalRisen.current
    val first = androidx.compose.runtime.remember { risen?.add(id) ?: true }
    if (!first) return this
    val a = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 260f)) }
    val rise = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    return graphicsLayer { alpha = (a.value * 1.4f).coerceAtMost(1f); translationY = (1f - a.value) * rise }
}

/** A tall poster (as Galaxy Themes' cards): the cover filling it, its name over a dark fade at the foot. */
@Composable
internal fun OneUiPoster(album: com.rubengb.kalena.domain.model.Album, onClick: () -> Unit) {
    val title = album.title; val subtitle = album.artistLine; val art = album.artwork
    val menu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
    Box(Modifier.size(156.dp, 232.dp).clip(RoundedCornerShape(20.dp))
        .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = menu?.let { m -> { m(album.asCollection()) } }, onLongClickLabel = "Más opciones")
        .semantics(mergeDescendants = true) {}) {
        Artwork(ref = art, contentDescription = null, modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A wide card in its cover's colours, the cover round at the side (for the radios). */
@Composable
internal fun OneUiWideCard(mix: SmartMix, onClick: () -> Unit) {
    val c = com.rubengb.kalena.ui.theme.rememberArtworkColors(mix.covers.firstOrNull())
    Row(
        // 3.24.0 (Jorge, 2-ene): One UI's grey, not a colour card of its own (the cover round at the side gives the colour).
        Modifier.size(280.dp, 108.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF161616))
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(mix.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
        }
        Artwork(ref = mix.covers.firstOrNull(), contentDescription = null, modifier = Modifier.padding(start = 10.dp).size(80.dp), size = ArtSize.SMALL, shape = CircleShape)
    }
}

/** Whether TalkBack (touch exploration) is on: then nothing moves by itself. */
@Composable
internal fun rememberTouchExploration(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(context) {
        (context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true
    }
}

/**
 * «Hecho para ti» as Samsung TV Plus's top (Jorge's video, 28-dic; and «el aspecto de Material lo veo más
 * sólido»): tall cards filling the width, the mix's covers to the edges, its name big at the foot over a
 * dark fade, a tag in Galaxy's pink, the next cards peeking at the sides; they pass by themselves.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun OneUiHero(mixes: List<SmartMix>, wide: Boolean, onPlay: (SmartMix) -> Unit) {
    if (mixes.isEmpty()) return
    // In a loop (Jorge, 28-dic: «que sean en bucle»), unless they all fit at once (a tablet shows nearly four:
    // the same card twice on screen) or TalkBack is on (it would count thousands of pages).
    val loop = mixes.size > 1 && !rememberTouchExploration() && (!(wide || LocalLayoutClassIsWide()) || mixes.size > 4)
    // A new count (the feed read again) starts again in the middle on the first, never on another mix by chance.
    androidx.compose.runtime.key(mixes.size, loop) { OneUiHeroPages(mixes, wide, loop, onPlay) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OneUiHeroPages(mixes: List<SmartMix>, wide: Boolean, loop: Boolean, onPlay: (SmartMix) -> Unit) {
    val pages = if (loop) mixes.size * LOOP_ROUNDS else mixes.size
    val pool = androidx.compose.runtime.remember(mixes) {
        val firsts = mixes.mapNotNull { it.covers.firstOrNull()?.itemId }.toSet()
        mixes.flatMap { it.covers }.distinctBy { it.itemId }.filter { it.itemId !in firsts }.ifEmpty { mixes.flatMap { it.covers }.distinctBy { it.itemId } }
    }
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = if (loop) mixes.size * (LOOP_ROUNDS / 2) else 0) { pages }
    val talkBack = rememberTouchExploration()
    if (!Sonora.visual.reduceMotion && !talkBack && mixes.size > 1) androidx.compose.runtime.LaunchedEffect(mixes.size) {
        // Not while a finger is on it; at the end (on a tablet two or three fit, so it ends before the last), back to the first.
        val held = pager.interactionSource.interactions
        var pressed = false
        launch { held.collect { pressed = it is androidx.compose.foundation.interaction.PressInteraction.Press || it is androidx.compose.foundation.interaction.DragInteraction.Start } }
        while (true) {
            kotlinx.coroutines.delay(6_000)
            if (!pager.isScrollInProgress && !pressed) pager.animateScrollToPage(if (!pager.canScrollForward) 0 else pager.currentPage + 1)
        }
    }
    // Which cover each card shows (its page → the cover's place in its mix, and whether it changed in view).
    val turns = androidx.compose.runtime.remember(mixes) { androidx.compose.runtime.mutableStateMapOf<Int, Pair<Int, Boolean>>() }
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!Sonora.visual.reduceMotion && !talkBack) androidx.compose.runtime.LaunchedEffect(mixes) {
        var next = 0
        while (true) {
            // About every 15 s for each card in view, one at a time.
            kotlinx.coroutines.delay((15_000L / pager.layoutInfo.visiblePagesInfo.size.coerceAtLeast(1)).coerceAtLeast(4_000L))
            if (pager.isScrollInProgress) continue
            // What is in view now, even a card only peeping in (it never changes at once where it is seen).
            val size = pager.layoutInfo.pageSize
            val inView = pager.layoutInfo.visiblePagesInfo.map { it.index }
            val whole = pager.layoutInfo.visiblePagesInfo.filter { it.offset >= -size / 4 && it.offset + size <= pager.layoutInfo.viewportSize.width + size / 4 }.map { it.index }
            // Out of view (the ones next to the screen): a new cover at once, unseen.
            val near = (pager.currentPage - 3..pager.currentPage + 6).filter { it in 0 until pages && it !in inView }
            near.forEach { k -> val c = mixes[k % mixes.size].covers.size; if (c > 1) turns[k] = ((turns[k]?.first ?: 0) + 1) % c to false }
            val k = whole.filter { mixes[it % mixes.size].covers.size > 1 }.let { if (it.isEmpty()) null else it[next++ % it.size] } ?: continue
            val covers = mixes[k % mixes.size].covers
            val want = ((turns[k]?.first ?: 0) + 1) % covers.size
            // The next one read first (never a frame with no cover while it loads); one that cannot be read is passed over.
            val ready = try {
                coil3.SingletonImageLoader.get(context).execute(
                    coil3.request.ImageRequest.Builder(context).data(com.rubengb.kalena.data.artwork.ArtworkPrefetch.url(covers[want], ArtSize.LARGE.px)).build(),
                ) is coil3.request.SuccessResult
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { false }
            turns[k] = (if (ready) want else (want + 1) % covers.size) to true
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val settled = maxWidth + LocalWidthToCome.current
        // Samsung TV Plus's tall cards (Jorge, 28-dic, «Vevo Navidad», «Mr Bean»): one picture, 3:4.
        val w = if (wide || settled > 700.dp) 320.dp else maxWidth - 56.dp
        val h = (w * 1.33f).coerceAtMost(500.dp)
        androidx.compose.foundation.pager.HorizontalPager(
            pager, contentPadding = PaddingValues(horizontal = if (wide || settled > 700.dp) 20.dp else 28.dp), pageSpacing = 10.dp,
            pageSize = androidx.compose.foundation.pager.PageSize.Fixed(w),
        ) { i ->
            val mix = mixes[i % mixes.size]
            // Every card with a picture (Jorge, 29-dic): a mix without covers borrows one the others do not show first.
            val cover = mix.covers.firstOrNull() ?: pool.takeIf { it.isNotEmpty() }?.let { it[(i % mixes.size * 7) % it.size] }
            val c = com.rubengb.kalena.ui.theme.rememberArtworkColors(cover)
            Box(
                Modifier.size(w, h).clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(c.vibrant, c.dark)))
                    .clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(mix) }.semantics(mergeDescendants = true) {},
            ) {
                // One picture to the edges, as TV Plus's (the four in a square read as Material's).
                // Its covers one after another (Jorge, 29-dic: «que también vaya cambiando la imagen»); since 3.21.0
                // (Jorge, 30-dic: «que las portadas tengan un cambio más prolongado o que cambien cuando no están
                // visibles, así parece que hay más variedad») the cards in view one at a time, a long fade, and the
                // ones out of view at once (see the turn above). Still with «Reducir movimiento» or TalkBack.
                val covers = mix.covers.ifEmpty { listOfNotNull(cover) }
                val turn = turns[i]
                val ref = covers.getOrNull((turn?.first ?: 0) % covers.size.coerceAtLeast(1)) ?: cover
                androidx.compose.animation.Crossfade(ref, Modifier.fillMaxSize(), if (turn?.second == false) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(1_600), label = "mixCover") { r ->
                    if (r != null) Artwork(ref = r, contentDescription = null, modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp), size = ArtSize.LARGE)
                }
                // Dark enough under the text even on a white cover (the review: from 55 % the title sat on 9–25 % black).
                // Darkened in the card's own deep tone, never pure black, and a fine light edge: the whole shape of the card
                // shows against the page (Jorge, 28-dic: «que se note la forma entera de la tarjeta como en Samsung TV Plus»).
                // (Jorge, 29-dic: the fine edge stays, the dark fade black again, as it was.)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.6f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.9f))))
                Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp)))
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    Text("MEZCLA", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Sonora.colors.accent).padding(horizontal = 7.dp, vertical = 3.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(mix.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** «Novedades para ti» in two rows, as Material's (the same albums, the same long-press menu); Galaxy's cards. */
@Composable
internal fun OneUiTwoRows(albums: List<com.rubengb.kalena.domain.model.Album>, onAlbum: (String) -> Unit) {
    val cols = albums.chunked(2)
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(cols.size, key = { "nfy2" + cols[it].first().id }) { k ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cols[k].forEach { a -> com.rubengb.kalena.ui.components.AlbumCard(a, onClick = { onAlbum(a.id) }, width = 140.dp) }
            }
        }
    }
}

/**
 * «Artista del día» as Samsung TV Plus's bands («El mundo del fútbol»): the artist's picture across the
 * whole width, darkened towards the page, the name big over it.
 */
@Composable
internal fun OneUiArtistBand(artist: com.rubengb.kalena.domain.model.Artist, onClick: () -> Unit) {
    val page = OneUi.page
    Box(Modifier.fillMaxWidth().height(260.dp).clickable(role = Role.Button, onClickLabel = "Ver artista", onClick = onClick).semantics(mergeDescendants = true) {}) {
        // Melting into what is behind at its top and foot (a mask: on the aurora, no bands of the page's colour).
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.25f to Color.Black, 0.7f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }) {
            Artwork(ref = artist.artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp), monogram = artist.name, size = ArtSize.XL)
            Box(Modifier.fillMaxSize().background(page.copy(alpha = 0.3f)))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 18.dp)) {
            Text("HOY", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Sonora.colors.accent).padding(horizontal = 7.dp, vertical = 3.dp))
            Spacer(Modifier.height(8.dp))
            Text(artist.name, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * «Esenciales de tus artistas» with the artist's photo clean, its name under it (Jorge, 28-dic: no
 * colour fading up over the photos); a touch plays them, as Material's.
 */
@Composable
internal fun OneUiEssential(mix: SmartMix, onClick: () -> Unit) {
    Column(Modifier.width(156.dp).clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onClick).padding(bottom = 6.dp).semantics(mergeDescendants = true) {}) {
        Artwork(ref = mix.covers.firstOrNull(), contentDescription = null, modifier = Modifier.size(156.dp), shape = RoundedCornerShape(20.dp), monogram = mix.title.removePrefix("Esenciales de "))
        Spacer(Modifier.height(8.dp))
        Text(mix.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One UI's glass (Jorge, 28-dic: «las partes que están en una tarjeta gris cambiarlo por cristal de One UI»):
 * a veil that lets what is behind show through (the band's blurred cover, the wash at the top), lit at its
 * top edge, in place of the solid grey card.
 */
@Composable
internal fun Modifier.oneUiGlass(shape: androidx.compose.ui.graphics.Shape, part: GlassPart = GlassPart.WHOLE, radius: Dp = 26.dp): Modifier {
    // The glass of the bars below (Jorge, 29-dic: «el cristal que tienen todas las tarjetas que sea como el que
    // tienen las barras inferiores y con su borde finito»): the same grey veil and top light as `liquidGlass` in
    // Galaxy, and a fine edge. [part]: one piece of a card made of several rows (the edge only where it goes).
    val dark = Sonora.colors.isDark
    val fill = if (dark) Color(0xFF66666C).copy(alpha = 0.40f) else Color.White.copy(alpha = 0.62f)
    val top = part == GlassPart.WHOLE || part == GlassPart.TOP
    val bottom = part == GlassPart.WHOLE || part == GlassPart.BOTTOM
    return this.clip(shape).background(fill).drawWithCache {
        val r = radius.toPx()
        val w = 0.8.dp.toPx()
        val ext = r * 2f + w
        val y0 = if (top) w / 2f else -ext
        val y1 = if (bottom) size.height - w / 2f else size.height + ext
        val edgePath = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(w / 2f, y0, size.width - w / 2f, y1, androidx.compose.ui.geometry.CornerRadius(r)))
        }
        val edgeColor = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
        val topEdge = if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.85f)
        val edgeBrush = if (top) Brush.verticalGradient(0f to topEdge, (r * 1.5f / size.height).coerceIn(0.05f, 1f) to edgeColor) else androidx.compose.ui.graphics.SolidColor(edgeColor)
        val light = Brush.verticalGradient(0f to Color.White.copy(alpha = if (dark) 0.06f else 0.22f), 0.45f to Color.White.copy(alpha = 0f), endY = maxOf(size.height, 1f).coerceAtMost(r * 6f))
        onDrawWithContent {
            if (top) drawRect(light)
            drawContent()
            drawPath(edgePath, edgeBrush, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w))
        }
    }
}

/**
 * One row of a grey group, as the lists of One UI's SmartThings settings (Jorge, 2-ene): #161616 with big corners on
 * the first and the last, a #323232 line between rows from [lineStart]. [card] false when the group's card is
 * already drawn round the whole list (the tablet's right side): only the lines.
 */
@Composable
internal fun Modifier.oneUiGroupRow(first: Boolean, last: Boolean, card: Boolean = true, lineStart: Dp = 20.dp, side: Dp = 12.dp): Modifier {
    val fill = OneUi.card
    val line = OneUi.line
    val r = 26.dp
    val shape = RoundedCornerShape(topStart = if (first) r else 0.dp, topEnd = if (first) r else 0.dp, bottomStart = if (last) r else 0.dp, bottomEnd = if (last) r else 0.dp)
    val base = if (card) this.padding(horizontal = side).clip(shape).background(fill) else this
    return base.drawWithContent {
        drawContent()
        if (!first) {
            val x = lineStart.toPx()
            drawLine(line, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(size.width - 16.dp.toPx(), 0f), strokeWidth = 1.dp.toPx())
        }
    }.then(if (card && last) Modifier.padding(bottom = 6.dp) else Modifier)
}

/** Which piece of a glass card a row is (a card of several rows draws one edge round all of them). */
internal enum class GlassPart { WHOLE, TOP, MIDDLE, BOTTOM }

/**
 * A section as Samsung TV Plus's football band («El mundo del fútbol», Jorge, 28-dic): a wide picture on top
 * (its first cover, dimmed) melting into the band's own ground, a shade lighter than the page; the title over
 * the bottom of the picture and the section's row below, on that ground. Outside One UI, or without a
 * cover, as the other sections.
 */
@Composable
internal fun HomeBlock(cover: com.rubengb.kalena.domain.model.ArtworkRef?, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (LocalGalaxyHomeLook.current != GalaxyHomeLook.ONEUI || cover == null) { Column(Modifier.homePanel(), content = content); return }
    val dark = Sonora.colors.isDark
    // In Claro a shade darker than the page, so the white glass shows on it.
    val ground = if (dark) Color(0xFF151518) else Color(0xFFE6E6EB)
    // The picture taller, as TV Plus's stadium (Jorge, 29-dic: «el fondo un poco más alto/grande»).
    val bandTall = if (LocalLayoutClassIsWide()) 300.dp else 250.dp
    // A card as the others over the coloured page (3.19.45), not a band from edge to edge.
    val side = if (LocalLayoutClassIsWide()) 24.dp else 12.dp
    Box(Modifier.fillMaxWidth().homePanel(card = false).padding(start = side, end = side, top = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(28.dp)).background(ground)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(bandTall).clipToBounds(), contentAlignment = Alignment.Center) {
            // At the width the window settles at (the player's panel may be opening), so it never grows and
            // shrinks frame by frame; softly blurred, so a square cover widened this much shows no grain.
            val wide = maxWidth + LocalWidthToCome.current
            // The picture changes softly with the song in front (Jorge, 28-dic).
            androidx.compose.animation.Crossfade(cover, androidx.compose.ui.Modifier, if (Sonora.visual.reduceMotion) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(450), label = "band") { c ->
                Artwork(
                    ref = c, contentDescription = null, size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), transparentPlaceholder = true,
                    modifier = Modifier.requiredWidth(wide).fillMaxHeight()
                        // A little less blurred (Jorge, 29-dic: «quítale un poquito de desenfoque»).
                        .blur(8.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle)
                        .graphicsLayer { alpha = if (dark) 0.7f else 0.55f },
                )
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ground.copy(alpha = 0.15f), 0.55f to ground.copy(alpha = 0.45f), 1f to ground)))
        }
        Column(Modifier.padding(top = bandTall - 52.dp, bottom = 12.dp), content = content)
    }
}

/**
 * «Favoritos olvidados» as Samsung TV Plus's «El mundo del fútbol» (Jorge, 28-dic: «las canciones que vayan
 * independientes y conforme vas deslizando va cambiando la imagen»): each song its own card, and the band's
 * picture is that of the song in front of the row (the first one more than half in sight).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun OneUiSongBand(title: String, subtitle: String, songs: List<Song>, onClick: (Int) -> Unit, onLongClick: (Song) -> Unit) {
    if (songs.isEmpty()) return
    // In a loop too (Jorge, 28-dic), unless they all fit (tablet) or TalkBack is on; a new count starts again.
    val loop = songs.size > 1 && !rememberTouchExploration() && (!LocalLayoutClassIsWide() || songs.size > 5)
    androidx.compose.runtime.key(songs.size, loop) { OneUiSongBandRow(title, subtitle, songs, loop, onClick, onLongClick) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OneUiSongBandRow(title: String, subtitle: String, songs: List<Song>, loop: Boolean, onClick: (Int) -> Unit, onLongClick: (Song) -> Unit) {
    val count = if (loop) songs.size * LOOP_ROUNDS else songs.size
    val row = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = if (loop) songs.size * (LOOP_ROUNDS / 2) else 0)
    val songsNow by androidx.compose.runtime.rememberUpdatedState(songs)
    val front by androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf {
            val songs = songsNow
            val first = row.layoutInfo.visibleItemsInfo.firstOrNull()
            // (In a loop there is no end: the next always comes.) Which song, of the round it is in.
            // The one in the middle of the screen counts (Jorge, 29-dic), not the first at the left.
            val info = row.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            // Without a loop, the first and the last also get their turn: at the start the first, at the end the last.
            val i = if (first == null) 0
                else if (!loop && !row.canScrollBackward) 0
                else if (!loop && !row.canScrollForward) songs.lastIndex
                else info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - middle) }?.index ?: first.index
            i % songs.size
        }
    }
    // A song without a cover keeps the one before (the band never comes and goes, the page never jumps).
    val firstCover = androidx.compose.runtime.remember(songs) { songs.firstNotNullOfOrNull { it.artwork } }
    val last = androidx.compose.runtime.remember(songs) { arrayOf(firstCover) }
    val shown = songs.getOrNull(front)?.artwork ?: last[0]
    last[0] = shown
    HomeBlock(shown) {
        com.rubengb.kalena.ui.components.SectionHeader(title, subtitle = subtitle)
        // Square, as they were (Jorge, 29-dic: «el fondo más alto, no las tarjetas más anchas»).
        val cardW = 150.dp
        LazyRow(
            state = row, flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(row),
            contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(count, key = { "ffb$it" }) { n ->
                val i = n % songs.size
                val s = songs[i]
                Column(
                    // No clip on the column: it cut the first letter of the texts (Jorge, 29-dic); the cover keeps its corners.
                    Modifier.width(cardW)
                        .combinedClickable(role = Role.Button, onClickLabel = "Reproducir", onClick = { onClick(i) }, onLongClick = { onLongClick(s) }, onLongClickLabel = "Más opciones")
                        .padding(bottom = 6.dp),
                ) {
                    Artwork(ref = s.artwork, contentDescription = null, modifier = Modifier.size(cardW), size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(s.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** How many times round a carousel in a loop holds (started in the middle: far more than anyone slides). */
private const val LOOP_ROUNDS = 1000

/**
 * The whole page an aurora (Jorge, 29-dic: «pon el fondo completo de aurora», Inicio and Biblioteca): Galaxy's
 * player aurora in the tones of what plays, standing still behind the page while it scrolls, drifting slowly
 * (still with «Reducir movimiento», and not under the full player).
 */
@Composable
internal fun OneUiAuroraPage(color: Color) {
    val c by androidx.compose.animation.animateColorAsState(color, androidx.compose.animation.core.tween(900), label = "auroraPage")
    val motion = !Sonora.visual.reduceMotion
    val dark = Sonora.colors.isDark
    val time = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    // Frames only while it is seen: not under the full player.
    val morph = com.rubengb.kalena.ui.player.LocalPlayerMorph.current
    if (motion) androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { morph.progress.value < 1f }.collectLatest { seen ->
            if (seen) {
                val base = time.longValue
                val begin = androidx.compose.runtime.withFrameMillis { it }
                while (true) androidx.compose.runtime.withFrameMillis { f -> time.longValue = base + (f - begin) }
            }
        }
    }
    // No black anywhere: the colour's own deep (or pale) ground, and five tones of it (Jorge, 29-dic).
    val aurora = androidx.compose.runtime.remember(c, dark) { com.rubengb.kalena.ui.theme.pageAurora(c, dark) }
    androidx.compose.foundation.layout.Spacer(Modifier.fillMaxSize().then(Modifier.drawWithContent {
        drawRect(aurora.ground)
        drawAurora(aurora.tones, time.longValue * GALAXY_PLAYER_AURORA_PACE, 1f, 1f, 1.3f, alive = true)
    }))
}

/**
 * The top of the page in the colours of what plays (3.19.12), going up with the page. Not used since
 * 3.19.25 (Jorge: no colour on top); the whole page's, [OneUiAuroraPage], since 3.19.40.
 */
@Composable
internal fun OneUiAurora(color: Color, scrolled: () -> Float, tall: Dp = 520.dp) {
    val c by androidx.compose.animation.animateColorAsState(color, androidx.compose.animation.core.tween(900), label = "aurora")
    val motion = !Sonora.visual.reduceMotion
    val dark = Sonora.colors.isDark
    val time = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val tallPx = with(androidx.compose.ui.platform.LocalDensity.current) { tall.toPx() }
    // Frames only while it is in sight (scrolled away, nothing asks for them).
    if (motion) androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { scrolled() < tallPx }.collectLatest { seen ->
            if (seen) {
                val base = time.longValue
                val begin = androidx.compose.runtime.withFrameMillis { it }
                while (true) androidx.compose.runtime.withFrameMillis { f -> time.longValue = base + (f - begin) }
            }
        }
    }
    val tones = androidx.compose.runtime.remember(c) { com.rubengb.kalena.ui.theme.playerTones(c) }
    Box(
        Modifier.fillMaxWidth().height(tall)
            .graphicsLayer { val y = scrolled(); translationY = -y; alpha = if (y >= size.height) 0f else 1f; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawAurora(tones, time.longValue * GALAXY_PLAYER_AURORA_PACE, 1f, if (dark) 0.85f else 0.6f, 1.2f, alive = true)
                // Melting into the page at its foot.
                drawRect(Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            },
    )
}

@Composable
private fun LocalLayoutClassIsWide() = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
