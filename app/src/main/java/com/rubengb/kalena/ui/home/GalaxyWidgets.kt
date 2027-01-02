package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.asCollection

/*
 * Galaxy's Inicio in widgets (Jorge, 30-dic, his mock-up approved: «sí»). The same sections as Material and the
 * same things to do in each (Jorge, 30-dic: «las mismas secciones/apartados pero diseño/forma diferente»), each in
 * a shape of its own: squares two by two, wide widgets, the shortcuts as app icons; a small block lets one slide
 * to choose (a song, a radio, an album), never only «play it all».
 */

private val Block = RoundedCornerShape(28.dp)

/** A widget's ground: glass, or a dark card (as the sections' of 3.19.50). */
@Composable
private fun Modifier.widget(glass: Boolean): Modifier =
    if (glass) oneUiGlass(Block, radius = 28.dp).clip(Block) else clip(Block).background(OneUi.card)

/**
 * A «colour» card (the balance of 31-dic): the tone of what it shows, deepened so white reads on it.
 * One of the four kinds — dark, glass, colour, the bare aurora — never two of a kind in a row.
 */
@Composable
internal fun Modifier.oneUiTone(
    art: com.rubengb.kalena.domain.model.ArtworkRef?,
    shape: androidx.compose.ui.graphics.Shape = Block,
    /** The screen's one colour card (Galaxy's colours «Sobrio» and «Neutro y acento», 2-ene). */
    hero: Boolean = false,
): Modifier {
    val colours = com.rubengb.kalena.ui.theme.galaxyColorsNow
    // «Un solo tono»: every colour card from the song that sounds.
    val source = if (colours == com.rubengb.kalena.data.settings.GalaxyColors.TONO) com.rubengb.kalena.ui.theme.galaxyPlayingArt() ?: art else art
    val tone by androidx.compose.animation.animateColorAsState(
        com.rubengb.kalena.ui.theme.rememberArtworkColors(source).vibrant, androidx.compose.animation.core.tween(500), label = "cardTone",
    )
    return when (colours) {
        // Grey; the hero with a fine border in the accent.
        com.rubengb.kalena.data.settings.GalaxyColors.NEUTRO -> {
            // Always the dark grey, in the light theme too: these cards write in white.
            val base = clip(shape).background(com.rubengb.kalena.ui.theme.GalaxyGrey)
            if (hero) base.border(1.5.dp, com.rubengb.kalena.ui.theme.galaxyAccent(), shape) else base
        }
        // Only the hero in colour; the others nearly dark, barely tinted.
        com.rubengb.kalena.data.settings.GalaxyColors.SOBRIO -> if (hero) {
            val (deep, mid) = com.rubengb.kalena.ui.theme.toneCard(tone, 0.08f)
            clip(shape).background(Brush.horizontalGradient(listOf(deep, mid)))
        } else clip(shape).background(Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.lerp(tone, Color.Black, 0.86f), androidx.compose.ui.graphics.lerp(tone, Color.Black, 0.78f))))
        // The same tone for all, the hero a shade brighter.
        com.rubengb.kalena.data.settings.GalaxyColors.TONO -> {
            val (deep, mid) = com.rubengb.kalena.ui.theme.toneCard(tone, if (hero) 0f else 0.14f)
            clip(shape).background(Brush.horizontalGradient(listOf(deep, mid)))
        }
        null -> {
            val (deep, mid) = com.rubengb.kalena.ui.theme.toneCard(tone)
            clip(shape).background(Brush.horizontalGradient(listOf(deep, mid)))
        }
    }
}

/** The page's sides for the widgets: 12 dp on a phone, the tablet's 24. */
@Composable
internal fun widgetSide() = if (com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) 24.dp else 12.dp

/** Two half-width widgets side by side (or one across when the other is off). */
@Composable
internal fun OneUiPair(first: (@Composable (Modifier) -> Unit)?, second: (@Composable (Modifier) -> Unit)?, height: androidx.compose.ui.unit.Dp) =
    OneUiRow(listOf(first to 1f, second to 1f), height)

/**
 * A row of widgets, each with its share of the width (a tablet's: two squares and a wide one of two shares),
 * all as tall as the tallest; the ones off are left out and the others take the room.
 */
@Composable
internal fun OneUiRow(cells: List<Pair<(@Composable (Modifier) -> Unit)?, Float>>, height: androidx.compose.ui.unit.Dp? = null) {
    val side = widgetSide()
    // A set height, never an intrinsic one (the sliding widgets cannot be asked for theirs).
    Row(
        Modifier.oneUiAppear().fillMaxWidth().padding(start = side, end = side, top = 6.dp, bottom = 6.dp).then(if (height != null) Modifier.height(height) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cells.forEach { (cell, share) -> cell?.invoke(Modifier.weight(share).then(if (height != null) Modifier.fillMaxHeight() else Modifier)) }
    }
}

/** A widget across the page. */
@Composable
internal fun OneUiWide(content: @Composable (Modifier) -> Unit) {
    val side = widgetSide()
    Box(Modifier.oneUiAppear().fillMaxWidth().padding(start = side, end = side, top = 6.dp, bottom = 6.dp)) { content(Modifier.fillMaxWidth()) }
}

/**
 * The widgets of several pages turn by themselves (Jorge, 30-dic: «que además de manualmente también se muevan
 * solas»): the next every 6 s, back to the first after the last; a touch stops it for 12 s. Still with «Reducir
 * movimiento» or TalkBack (it would move what is being read).
 */
@Composable
private fun AutoTurn(pager: androidx.compose.foundation.pager.PagerState, count: Int) {
    val talkBack = rememberTouchExploration()
    if (count < 2 || Sonora.visual.reduceMotion || talkBack) return
    LaunchedEffect(pager, count) {
        var touched = 0L
        launch {
            pager.interactionSource.interactions.collect {
                if (it is androidx.compose.foundation.interaction.DragInteraction.Start || it is androidx.compose.foundation.interaction.PressInteraction.Press) touched = android.os.SystemClock.uptimeMillis()
            }
        }
        while (true) {
            kotlinx.coroutines.delay(6_000)
            if (pager.isScrollInProgress || android.os.SystemClock.uptimeMillis() - touched < 12_000) continue
            pager.animateScrollToPage(if (pager.currentPage + 1 >= count) 0 else pager.currentPage + 1)
        }
    }
}

@Composable
private fun Dots(count: Int, current: Int, light: Boolean = false) {
    if (count < 2) return
    val on = if (light) Color.White else Sonora.colors.textPrimary
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        // Up to 8 dots; more pages, the 8 share them (the 12th still lights the last).
        val dots = count.coerceAtMost(8)
        val lit = if (count <= 8) current else current * dots / count
        repeat(dots) { i ->
            Box(Modifier.height(6.dp).width(if (i == lit) 16.dp else 6.dp).clip(CircleShape).background(if (i == lit) on else on.copy(alpha = 0.35f)))
        }
    }
}

@Composable
private fun PlayDot(onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 40.dp, label: String = "Reproducir", onColour: Boolean = false) {
    // On glass in the light theme a white dot is lost: the page's dark one there. The whole widget already
    // plays it on a touch, so this is a mark to the eye, not a second button for TalkBack.
    val light = !onColour && !Sonora.colors.isDark
    Box(
        Modifier.size(size).clip(CircleShape).background(if (light) Sonora.colors.textPrimary else Color.White).clickable(onClick = onClick).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.PlayArrow, null, tint = if (light) Sonora.colors.background else Color.Black, modifier = Modifier.size(size * 0.6f)) }
}

/** «Favoritos olvidados» as a square of glass: one song at a time, slide to choose, ▶ (or a touch) plays it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OneUiSongSquare(title: String, songs: List<Song>, modifier: Modifier, onPlay: (Int) -> Unit, onLongClick: (Song) -> Unit) {
    // Wide (a tablet; Jorge, 31-dic, approved mock-up): two or three at a time side by side, a page each three.
    val tablet = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    BoxWithConstraints(modifier) {
        val per = if (!tablet) 1 else ((maxWidth - 32.dp) / 84.dp).toInt().coerceIn(1, 3)
        if (per > 1 && songs.size > 1) { OneUiSongStrip(title, songs, per, Modifier.fillMaxSize(), onPlay, onLongClick); return@BoxWithConstraints }
        OneUiSongSquareOne(title, songs, Modifier.fillMaxSize(), onPlay, onLongClick)
    }
}

/** [OneUiSongSquare] with [per] songs on each page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OneUiSongStrip(title: String, songs: List<Song>, per: Int, modifier: Modifier, onPlay: (Int) -> Unit, onLongClick: (Song) -> Unit) {
    val pages = remember(songs, per) { songs.indices.chunked(per) }
    val pager = rememberPagerState { pages.size }
    AutoTurn(pager, pages.size)
    Column(modifier.heightIn(min = 214.dp).widget(glass = true)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary, modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp))
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { pg ->
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (k in 0 until per) {
                    val i = pages[pg].getOrNull(k)
                    if (i == null) { Spacer(Modifier.weight(1f)); continue }
                    val s = songs[i]
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val cover = minOf(maxWidth, maxHeight - 46.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).coerceAtLeast(48.dp)
                        Column(Modifier.fillMaxSize().combinedClickable(onClickLabel = "Reproducir", onLongClickLabel = "Más opciones", onLongClick = { onLongClick(s) }, onClick = { onPlay(i) })) {
                            Artwork(s.artwork, contentDescription = null, size = if (cover > 100.dp) ArtSize.MEDIUM else ArtSize.SMALL, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(cover))
                            Spacer(Modifier.weight(1f))
                            com.rubengb.kalena.ui.components.SyncedLines(s.id) {
                                com.rubengb.kalena.ui.components.MarqueeText(s.title, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), Sonora.colors.textPrimary)
                                com.rubengb.kalena.ui.components.MarqueeText(s.artistLine, MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.padding(start = 16.dp, bottom = 14.dp)) { Dots(pages.size, pager.currentPage) }
    }
}

/** [OneUiSongSquare] one at a time (a phone, or a narrow square). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OneUiSongSquareOne(title: String, songs: List<Song>, modifier: Modifier, onPlay: (Int) -> Unit, onLongClick: (Song) -> Unit) {
    val pager = rememberPagerState { songs.size }
    AutoTurn(pager, songs.size)
    Column(modifier.heightIn(min = 214.dp).widget(glass = true)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary, modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp))
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { songs[it].id }) { i ->
            val s = songs[i]
            BoxWithConstraints(Modifier.fillMaxSize()) {
            // The cover as big as the square lets it (Jorge, 30-dic: on a tablet it sat small in a big square),
            // leaving room for the two lines of text under it.
            val cover = (minOf(maxWidth - 32.dp - 48.dp, maxHeight - 20.dp - 46.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f))).coerceIn(66.dp, 150.dp)
            Column(
                Modifier.fillMaxSize().combinedClickable(onClickLabel = "Reproducir", onLongClickLabel = "Más opciones", onLongClick = { onLongClick(s) }, onClick = { onPlay(i) }).padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Artwork(s.artwork, contentDescription = null, size = if (cover > 100.dp) ArtSize.MEDIUM else ArtSize.SMALL, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(cover))
                    Spacer(Modifier.width(10.dp))
                    PlayDot({ onPlay(i) }, size = 38.dp)
                }
                Spacer(Modifier.weight(1f))
                com.rubengb.kalena.ui.components.SyncedLines(s.id) {
                    com.rubengb.kalena.ui.components.MarqueeText(s.title, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), Sonora.colors.textPrimary)
                    com.rubengb.kalena.ui.components.MarqueeText(s.artistLine, MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
                }
            }
            }
        }
        Box(Modifier.padding(start = 16.dp, bottom = 14.dp)) { Dots(songs.size, pager.currentPage) }
    }
}

/** A mix as a square at full colour (its cover across it): «Descubre en tu biblioteca». */
@Composable
internal fun OneUiMixSquare(kicker: String, mix: SmartMix, modifier: Modifier, onPlay: (SmartMix) -> Unit) {
    Box(modifier.heightIn(min = 214.dp).clip(Block).clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(mix) }) {
        Artwork(mix.covers.firstOrNull(), contentDescription = null, size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
        if (!mix.title.equals(kicker, ignoreCase = true)) Text(kicker, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 2, modifier = Modifier.padding(16.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(mix.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            mix.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** «Radios para ti» as a wide widget in the colour of the radio shown: slide to change radio, ▶ plays it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OneUiRadioWide(title: String, mixes: List<SmartMix>, modifier: Modifier, onPlay: (SmartMix) -> Unit) {
    val pager = rememberPagerState { mixes.size }
    AutoTurn(pager, mixes.size)
    val shown = mixes.getOrNull(pager.currentPage)
    Column(modifier.oneUiTone(shown?.covers?.firstOrNull()).padding(vertical = 14.dp), verticalArrangement = Arrangement.Center) {
        HorizontalPager(pager, Modifier.fillMaxWidth(), key = { mixes[it].key }) { i ->
            val m = mixes[i]
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Wide (a tablet; Jorge, 31-dic, approved mock-up): in the middle, a strip of the radio's artists.
            val strip = if (maxWidth >= 480.dp) m.covers.drop(1).distinct().take(((maxWidth - 430.dp) / 92.dp).toInt().coerceIn(0, 5)) else emptyList()
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(m) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(m.covers.firstOrNull(), contentDescription = null, size = ArtSize.SMALL, shape = CircleShape, modifier = Modifier.size(70.dp))
                Spacer(Modifier.width(14.dp))
                Column(if (strip.isEmpty()) Modifier.weight(1f) else Modifier.width(260.dp)) {
                    Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.78f))
                    Text(m.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    m.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if (strip.isNotEmpty()) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                    strip.forEach { c -> Artwork(c, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(16.dp), modifier = Modifier.size(80.dp)) }
                }
                Spacer(Modifier.width(10.dp))
                PlayDot({ onPlay(m) }, size = 46.dp, onColour = true)
            }
            }
        }
        Box(Modifier.padding(start = 100.dp, top = 8.dp)) { Dots(mixes.size, pager.currentPage, light = true) }
    }
}

/** «Novedades para ti» as a bento: one big and two small per page; slide for the next three; a touch opens it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OneUiAlbumBento(title: String, subtitle: String, albums: List<Album>, wide: Boolean, onAlbum: (String) -> Unit) {
    // Only full pages (a last page of one or two left a hole beside them; Jorge, 31-dic). With fewer
    // than three in all, the one page shares its width out among them.
    val pages = remember(albums) { if (albums.size >= 3) albums.take(albums.size / 3 * 3).chunked(3) else listOf(albums).filter { it.isNotEmpty() } }
    val pager = rememberPagerState { pages.size }
    // (Two in view on a tablet: it turns until the last pair is in view.)
    AutoTurn(pager, if (wide && pages.size > 1) pages.size - 1 else pages.size)
    val halves = remember(wide, pages.size > 1) {
        if (wide && pages.size > 1) object : androidx.compose.foundation.pager.PageSize {
            override fun androidx.compose.ui.unit.Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int) = (availableSpace - pageSpacing) / 2
        } else androidx.compose.foundation.pager.PageSize.Fill
    }
    OneUiWide { m ->
        Column(m.widget(glass = false).padding(vertical = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(12.dp))
            // A tablet: two pages in view (one alone ran across the whole width, a strip).
            HorizontalPager(
                pager, Modifier.fillMaxWidth(), pageSpacing = 12.dp, contentPadding = PaddingValues(horizontal = 16.dp),
                pageSize = halves,
            ) { p ->
                val page = pages[p]
                Row(Modifier.fillMaxWidth().height(230.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    page.getOrNull(0)?.let { a -> AlbumTile(a, Modifier.weight(2f).fillMaxSize(), big = true, onAlbum = onAlbum) }
                    if (page.size == 2) AlbumTile(page[1], Modifier.weight(1f).fillMaxSize(), big = true, onAlbum = onAlbum)
                    else if (page.size > 2) Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        page.getOrNull(1)?.let { a -> AlbumTile(a, Modifier.weight(1f).fillMaxWidth(), big = false, onAlbum = onAlbum) } ?: Spacer(Modifier.weight(1f))
                        page.getOrNull(2)?.let { a -> AlbumTile(a, Modifier.weight(1f).fillMaxWidth(), big = false, onAlbum = onAlbum) } ?: Spacer(Modifier.weight(1f))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) { Dots(pages.size, pager.currentPage) }
        }
    }
}

@Composable
private fun AlbumTile(a: Album, modifier: Modifier, big: Boolean, onAlbum: (String) -> Unit) {
    val shape = RoundedCornerShape(if (big) 20.dp else 16.dp)
    val menu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
    Box(modifier.clip(shape).combinedClickable(role = Role.Button, onClickLabel = "Abrir", onClick = { onAlbum(a.id) },
        onLongClick = menu?.let { m -> { m(a.asCollection()) } }, onLongClickLabel = "Más opciones").semantics(mergeDescendants = true) {}) {
        Artwork(com.rubengb.kalena.ui.components.rememberAlbumArtwork(a.id, a.artwork), contentDescription = a.title, size = if (big) ArtSize.LARGE else ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxSize())
        if (big) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                com.rubengb.kalena.ui.components.SyncedLines(a.id) {
                    com.rubengb.kalena.ui.components.MarqueeText(a.title, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), Color.White)
                    com.rubengb.kalena.ui.components.MarqueeText(listOfNotNull(a.artists.joinToString { it.name }.ifBlank { null }, a.year?.toString()).joinToString(" · "), MaterialTheme.typography.bodySmall, Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

/**
 * «Tu semana» as a glass widget: number one big, the next four two by two; a touch plays any. [wide] (a tablet,
 * Jorge 30-dic: a hollow under the two rows): number one big on the left, the next four in a column beside it,
 * filling the widget's height.
 */
@Composable
internal fun OneUiWeekWidget(title: String, songs: List<Song>, modifier: Modifier, onPlay: (Int) -> Unit, onLongClick: (Song) -> Unit, wide: Boolean = false) {
    if (songs.isEmpty()) return
    Column(modifier.widget(glass = true).padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
        Spacer(Modifier.height(12.dp))
        val top = songs[0]
        val rest = songs.drop(1).take(4)
        @Composable
        fun Small(i: Int, s: Song, m: Modifier) = Row(
            m.clip(RoundedCornerShape(12.dp)).combinedClickable(onClickLabel = "Reproducir", onLongClickLabel = "Más opciones", onLongClick = { onLongClick(s) }, onClick = { onPlay(i) }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(s.artwork, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(44.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                com.rubengb.kalena.ui.components.SyncedLines(s.id) {
                    com.rubengb.kalena.ui.components.MarqueeText("${i + 1} · ${s.title}", MaterialTheme.typography.labelLarge, Sonora.colors.textPrimary)
                    com.rubengb.kalena.ui.components.MarqueeText(s.artistLine, MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
                }
            }
        }
        if (wide) {
            // A tablet (Jorge, 31-dic, approved mock-up `docs/bocetos/huecos.html`): Nº 1 big with its texts beside it,
            // and 2–5 in two columns with bigger covers (2 and 3 on the left, 4 and 5 on the right): no hollows.
            @Composable
            fun Big(i: Int, s: Song, m: Modifier) = Row(
                m.clip(RoundedCornerShape(14.dp)).combinedClickable(onClickLabel = "Reproducir", onLongClickLabel = "Más opciones", onLongClick = { onLongClick(s) }, onClick = { onPlay(i) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(s.artwork, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(64.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    com.rubengb.kalena.ui.components.SyncedLines(s.id) {
                        com.rubengb.kalena.ui.components.MarqueeText("${i + 1} · ${s.title}", MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), Sonora.colors.textPrimary)
                        com.rubengb.kalena.ui.components.MarqueeText(s.artistLine, MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                BoxWithConstraints(Modifier.weight(1.25f).fillMaxHeight()) {
                    // The cover leaves its texts room to be read (Jorge, 1-ene: «Sweet Like Can…» in a thin strip).
                    val textRoom = 170.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                    val side = maxHeight.coerceAtMost(maxWidth - textRoom).coerceAtLeast(64.dp)
                    Row(
                        Modifier.fillMaxSize().combinedClickable(onClickLabel = "Reproducir", onLongClickLabel = "Más opciones", onLongClick = { onLongClick(top) }, onClick = { onPlay(0) }),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Artwork(top.artwork, contentDescription = null, size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp), modifier = Modifier.size(side))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                            Text("Nº 1", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.accent)
                            com.rubengb.kalena.ui.components.SyncedLines(top.id) {
                                com.rubengb.kalena.ui.components.MarqueeText(top.title, MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), Sonora.colors.textPrimary)
                                com.rubengb.kalena.ui.components.MarqueeText(top.artistLine, MaterialTheme.typography.bodyMedium, Sonora.colors.textSecondary)
                            }
                        }
                    }
                }
                // Two columns when each has room for a cover and its text (a tablet standing or with the panel open: one).
                BoxWithConstraints(Modifier.weight(1.15f).fillMaxHeight()) {
                    if (maxWidth >= 330.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (c in 0 until 2) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                            for (r in 0 until 2) rest.getOrNull(c * 2 + r)?.let { s -> Big(1 + c * 2 + r, s, Modifier.fillMaxWidth()) }
                        }
                    } else Column(Modifier.fillMaxSize(), verticalArrangement = if (rest.size == 4) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp)) {
                        rest.forEachIndexed { k, s -> Small(1 + k, s, Modifier.fillMaxWidth()) }
                    }
                }
            }
        } else {
            // A phone: Nº 1 big on the left, the next four beside it (the row of Nº 1 with its text
            // alone left a hole on its right; Jorge, 31-dic).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // (Not clipped as a whole: the rounded corner ate the first letters of the name and artist; the
                // cover is rounded by itself. Jorge, 31-dic: «Emilia» without its E.)
                Column(
                    Modifier.weight(1f)
                        .combinedClickable(onClickLabel = "Reproducir", onLongClickLabel = "Más opciones", onLongClick = { onLongClick(top) }, onClick = { onPlay(0) }),
                ) {
                    Artwork(top.artwork, contentDescription = null, size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                    Spacer(Modifier.height(8.dp))
                    Text("Nº 1", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.accent)
                    com.rubengb.kalena.ui.components.SyncedLines(top.id) {
                        com.rubengb.kalena.ui.components.MarqueeText(top.title, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), Sonora.colors.textPrimary)
                        com.rubengb.kalena.ui.components.MarqueeText(top.artistLine, MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
                    }
                }
                // (Only one this week: the room beside it stays, so its cover is not as wide as the card.)
                Column(Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rest.forEachIndexed { k, s -> Small(1 + k, s, Modifier.fillMaxWidth()) }
                }
            }
        }
    }
}

/** «Un día como hoy» as a square of glass: the year, and what played; a touch opens it. */
@Composable
internal fun OneUiDaySquare(title: String, year: Int, album: String, art: com.rubengb.kalena.domain.model.ArtworkRef?, modifier: Modifier, onOpen: () -> Unit) {
    Column(modifier.heightIn(min = 196.dp).widget(glass = true).clickable(role = Role.Button, onClickLabel = "Abrir", onClick = onOpen).padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
        Text(year.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
        Text("escuchabas", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(art, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(42.dp))
            Spacer(Modifier.width(8.dp))
            Text(album, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * «Tus emisoras» in the shape its room asks for (Jorge, 30-dic): a row of logos with their names when the widget is
 * wide (alone on a phone, or with room on a tablet), else the square of four.
 */
@Composable
internal fun OneUiStations(
    title: String, stations: List<com.rubengb.kalena.data.radio.RadioStation>, modifier: Modifier,
    onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit, onAll: () -> Unit,
) {
    BoxWithConstraints(modifier) {
        if (maxWidth >= 300.dp) OneUiStationsWide(title, stations, Modifier.fillMaxSize(), onStation, onAll)
        else OneUiStationsSquare(title, stations, Modifier.fillMaxSize(), onStation, onAll)
    }
}

/** «Tus emisoras» as a square: up to four logos (three and «+N» when there are more); a touch plays one, «+N» opens Radio. */
@Composable
internal fun OneUiStationsSquare(
    title: String, stations: List<com.rubengb.kalena.data.radio.RadioStation>, modifier: Modifier,
    onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit, onAll: () -> Unit,
) {
    val more = stations.size > 4
    val shown = if (more) stations.take(3) else stations
    Column(modifier.heightIn(min = 196.dp).widget(glass = false).padding(14.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
        Spacer(Modifier.height(10.dp))
        // Cells: a station, or (last, when there are more) «+N».
        val cells: List<com.rubengb.kalena.data.radio.RadioStation?> = shown + if (more) listOf(null) else emptyList()
        cells.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                row.forEach { st ->
                    if (st != null) Box(Modifier.size(60.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Poner ${st.shownName}") { onStation(st) }, contentAlignment = Alignment.Center) {
                        Artwork(
                            com.rubengb.kalena.data.radio.Radio.song(st).artwork, contentDescription = st.shownName, size = ArtSize.SMALL, shape = CircleShape,
                            placeholderIcon = Icons.Rounded.Radio, iconBehind = false, modifier = Modifier.fillMaxSize(),
                        )
                    } else Box(Modifier.size(60.dp).clip(CircleShape).background(Sonora.colors.textPrimary.copy(alpha = 0.1f)).clickable(role = Role.Button, onClickLabel = "Ver todas las emisoras", onClick = onAll), contentAlignment = Alignment.Center) {
                        Text("+${stations.size - 3}", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary)
                    }
                }
                if (row.size == 1) Spacer(Modifier.size(60.dp))
            }
        }
    }
}

/**
 * «Tus emisoras» alone across the page («Un día como hoy» off or empty; Jorge, 30-dic: «la sección de radio está
 * rara», the square's 2×2 stretched): the logos in one row with their names, «+N» at its end opening Radio.
 */
@Composable
internal fun OneUiStationsWide(
    title: String, stations: List<com.rubengb.kalena.data.radio.RadioStation>, modifier: Modifier,
    onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit, onAll: () -> Unit,
) {
    BoxWithConstraints(modifier.widget(glass = false).padding(vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
        // Tall enough (a tablet, beside «Tu semana»; Jorge, 31-dic, approved mock-up): two rows of big logos.
        if (maxHeight != androidx.compose.ui.unit.Dp.Infinity && maxHeight >= 240.dp && maxWidth >= 280.dp) { StationsTwoRows(title, stations, maxWidth, maxHeight, onStation, onAll); return@BoxWithConstraints }
        // As many as fit at 76 dp each (four on a phone), the last place «+N» when there are more.
        val fit = ((maxWidth - 28.dp) / 76.dp).toInt().coerceAtLeast(3)
        val more = stations.size > fit
        val shown = if (more) stations.take(fit - 1) else stations
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                shown.forEach { st ->
                    Column(
                        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = "Poner") { onStation(st) }.semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Artwork(
                            com.rubengb.kalena.data.radio.Radio.song(st).artwork, contentDescription = null, size = ArtSize.SMALL, shape = CircleShape,
                            placeholderIcon = Icons.Rounded.Radio, iconBehind = false, modifier = Modifier.size(60.dp),
                        )
                        com.rubengb.kalena.ui.components.LoopText(st.shownName, MaterialTheme.typography.labelMedium, Sonora.colors.textPrimary, Modifier.padding(top = 6.dp))
                    }
                }
                if (more) Column(
                    Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = "Ver todas las emisoras", onClick = onAll),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(60.dp).clip(CircleShape).background(Sonora.colors.textPrimary.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                        Text("+${stations.size - shown.size}", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary)
                    }
                    Text("Todas", style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

/** [OneUiStationsWide] in two rows filling a tall card: the logos as big as the room allows, «Todas» last. */
@Composable
private fun StationsTwoRows(
    title: String, stations: List<com.rubengb.kalena.data.radio.RadioStation>, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp,
    onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit, onAll: () -> Unit,
) {
    val across = ((width - 28.dp) / 90.dp).toInt().coerceIn(3, 5)
    val cells = across * 2
    val shown = if (stations.size >= cells) stations.take(cells - 1) else stations
    val nameRoom = 24.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val logo = minOf((width - 28.dp) / across - 12.dp, (height - 34.dp) / 2 - nameRoom - 10.dp).coerceIn(56.dp, 124.dp)
    Column(Modifier.fillMaxSize()) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(8.dp))
        val all: List<com.rubengb.kalena.data.radio.RadioStation?> = shown + listOf(null)
        all.take(cells).chunked(across).forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { st ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(
                            if (st != null) Modifier.clickable(role = Role.Button, onClickLabel = "Poner") { onStation(st) }
                            else Modifier.clickable(role = Role.Button, onClickLabel = "Ver todas las emisoras", onClick = onAll),
                        ).semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (st != null) {
                            Artwork(
                                com.rubengb.kalena.data.radio.Radio.song(st).artwork, contentDescription = null, size = ArtSize.SMALL, shape = CircleShape,
                                placeholderIcon = Icons.Rounded.Radio, iconBehind = false, modifier = Modifier.size(logo),
                            )
                            Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).clipToBounds(), contentAlignment = Alignment.Center) {
                                com.rubengb.kalena.ui.components.LoopText(st.shownName, MaterialTheme.typography.labelLarge, Sonora.colors.textPrimary, Modifier.padding(top = 6.dp))
                            }
                        } else {
                            Box(Modifier.size(logo).clip(CircleShape).background(Sonora.colors.textPrimary.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                                Text("Todas", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
                            }
                            Text(" ", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** «Tus playlists» as squares at full picture, two in view, sliding; a touch opens one. */
@Composable
internal fun OneUiPlaylistTiles(playlists: List<Playlist>, onPlaylist: (String) -> Unit) {
    val side = widgetSide()
    BoxWithConstraints(Modifier.oneUiAppear().fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)) {
        val wide = side > 12.dp
        val across = if (wide) 4 else 2
        val w = (maxWidth - side * 2 - 12.dp * (across - 1)) / across
        val menu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
        LazyRow(contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(playlists, key = { it.id }) { p ->
                Box(Modifier.width(w).aspectRatio(1f).clip(Block).combinedClickable(role = Role.Button, onClickLabel = "Abrir", onClick = { onPlaylist(p.id) },
                    onLongClick = menu?.let { m -> { m(p.asCollection()) } }, onLongClickLabel = "Más opciones").semantics(mergeDescendants = true) {}) {
                    Artwork(p.artwork, localPath = p.localCoverPath, contentDescription = p.name, size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxSize(),
                        mark = com.rubengb.kalena.ui.components.CoverMark(p.name))
                    // (At the top: the cover's own name is at its foot.)
                    p.songCount?.let {
                        Text(if (it == 1) "1 canción" else "$it canciones", style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                            .clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }
        }
    }
}
/** The shortcuts as a phone's app icons: the cover (round for an artist) with its name under it; 4 across (8 on a tablet). */
@Composable
internal fun OneUiQuickIcons(items: List<QuickItem>, wide: Boolean, playingContextId: String?, onClick: (QuickItem) -> Unit) {
    val across = if (wide) 8 else 4
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items.take(across * 2).chunked(across).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { q ->
                    androidx.compose.runtime.key(q.kind, q.id) {
                        val artist = q.kind == ContextType.ARTIST
                        val playing = q.id == playingContextId
                        val shape = if (artist) CircleShape else RoundedCornerShape(18.dp)
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = "Abrir") { onClick(q) }
                                .semantics(mergeDescendants = true) {}.padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Artwork(
                                ref = q.artwork, localPath = q.localCover, contentDescription = null, size = ArtSize.SMALL, shape = shape,
                                monogram = if (artist) q.title else null,
                                mark = if (q.kind == ContextType.PLAYLIST && !com.rubengb.kalena.data.radio.Radio.isRadio(q.id)) com.rubengb.kalena.ui.components.CoverMark(q.title) else null,
                                modifier = Modifier.size(if (wide) 64.dp else 62.dp)
                                    .then(if (playing) Modifier.border(2.5.dp, Sonora.colors.accent, shape) else Modifier),
                            )
                            Spacer(Modifier.height(6.dp))
                            // In a loop when it does not fit (Jorge, 31-dic: «GTAVI: The Al…» did not move), within its own
                            // column (it went past it: «Ciao Adios» cut at the edge, «Ultimate» under the next cover).
                            Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).clipToBounds(), contentAlignment = Alignment.Center) {
                                com.rubengb.kalena.ui.components.LoopText(
                                    q.title, MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), if (playing) Sonora.colors.accent else Sonora.colors.textPrimary,
                                )
                            }
                        }
                    }
                }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** «Esenciales de tus artistas» in One UI's widgets: each artist in a circle with the name under it; a touch plays their essentials. */
@Composable
internal fun OneUiEssentialRound(mix: SmartMix, onClick: () -> Unit) {
    val name = mix.title.removePrefix("Esenciales de ")
    Column(
        Modifier.width(112.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onClick).semantics(mergeDescendants = true) {}.padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(ref = mix.covers.firstOrNull(), contentDescription = null, modifier = Modifier.size(104.dp), shape = CircleShape, monogram = name, size = ArtSize.MEDIUM)
        Spacer(Modifier.height(8.dp))
        com.rubengb.kalena.ui.components.LoopText(name, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), Sonora.colors.textPrimary)
    }
}
