package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.theme.GalaxyBackdrop
import com.rubengb.kalena.ui.theme.GalaxyLayout
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberKnownArtworkColors

/**
 * 27-dic, Jorge: «Galaxy se está quedando obsoleta y aburrida… es plano, simple y aburrido». Two
 * proposals for Galaxy's Inicio, to choose from captures of the real app; until then Inicio stays
 * as [TODAY]. Only the look changes: the same sections, in the same order, doing the same.
 */
enum class GalaxyHomeLook {
    /** As it is (3.16): flat black, every section a row of squares. */
    TODAY,
    /** «Luz propia» (was «Aurora y protagonistas»; Jorge, 27-dic: «no podemos usar la aurora como recurso para
     *  todo»): no aurora; black, and the light comes from the covers themselves: the mixes as big cards in their
     *  colours, covers that glow in their colour, the song sections as glass lists. */
    AURORA,
    /** «Cristal y estrellas»: a still, faint sky of stars behind Inicio (no aurora), every section in its own glass panel. */
    GLASS,
    /**
     * «One UI» (Jorge, 27-dic: «Galaxy tiene que representar One UI: si Samsung tuviera un servicio de música
     * como Apple Music, ¿cómo sería?»; and «eso es One UI 5, no es actual»): One UI 8.5/9 as on his phone
     * (his video of 27-dic: Galaxy Themes, Samsung Health, Galería, Ajustes): the title to the left with plain
     * icons, pill segmented tabs, outlined category tiles, wide banners with a 1/n count, bold section titles
     * with ›, songs in rounded cards, and the floating pill bar at the bottom.
     */
    ONEUI,
}

/** One UI 9's colours for Galaxy (measured on Jorge's phone, 27-dic): the page, its cards, the selected segment, the tiles' line. */
internal object OneUi {
    val page @Composable get() = if (Sonora.colors.isDark) Color(0xFF000000) else Color(0xFFF2F2F4)
    val block @Composable get() = if (Sonora.colors.isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val tile @Composable get() = if (Sonora.colors.isDark) Color(0xFF2C2C2F) else Color(0xFFE6E6EA)
    val selected @Composable get() = if (Sonora.colors.isDark) Color(0xFF3A3A3D) else Color(0xFFDADADF)
    val outline @Composable get() = if (Sonora.colors.isDark) Color(0xFF34343A) else Color(0xFFD4D4DA)
    val line @Composable get() = if (Sonora.colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
    val shape = RoundedCornerShape(26.dp)
}

/** One UI 9's app bar: the title to the left, big and bold, plain icons to the right (as Galaxy Themes, Samsung Health). */
@Composable
internal fun OneUiTopBar(title: String, icons: List<Pair<androidx.compose.ui.graphics.vector.ImageVector, String>>, avatar: ArtworkRef? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1)
        for ((icon, label) in icons) Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label) {}, contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = Sonora.colors.textPrimary, modifier = Modifier.size(24.dp))
        }
        if (avatar != null) Artwork(ref = avatar, contentDescription = "Perfil", modifier = Modifier.padding(horizontal = 8.dp).size(32.dp), size = ArtSize.SMALL, shape = CircleShape)
    }
}

/** One UI 9's segmented tabs: a pill, the chosen one filled (as «Destacado | Mejores» in Galaxy Themes). */
@Composable
internal fun OneUiSegmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit = {}) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(labels) { i, t ->
            val on = i == selected
            Text(
                t, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                color = if (on) Sonora.colors.textPrimary else Sonora.colors.textSecondary,
                modifier = Modifier.clip(CircleShape).then(if (on) Modifier.background(OneUi.selected) else Modifier)
                    .clickable(role = Role.Tab) { onSelect(i) }.padding(horizontal = 22.dp, vertical = 11.dp),
            )
        }
    }
}

/** One UI 9's category tiles: outlined rounded squares, a coloured symbol over its name (as «Mis cosas», «Nuevo»…). */
@Composable
internal fun OneUiTiles(tiles: List<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, Color>>, onClick: (Int) -> Unit = {}) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(tiles) { i, (t, icon, c) ->
            Column(
                Modifier.size(96.dp, 108.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, OneUi.outline, RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { onClick(i) }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(c.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = c, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.height(10.dp))
                Text(t, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One UI 9's banner (as «Los temas más candentes del año 1/5»): a mix wide, in its colours, its name big, its covers to the right. */
@Composable
internal fun OneUiBanner(mix: SmartMix, index: Int, count: Int, width: Dp, onClick: () -> Unit) {
    val c = com.rubengb.kalena.ui.theme.rememberArtworkColors(mix.covers.firstOrNull())
    val a = c.glows.getOrNull(0) ?: c.vibrant
    val b = c.glows.getOrNull(1) ?: c.dominant
    Box(
        Modifier.width(width).height(172.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(a, b)))
            .clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onClick).semantics(mergeDescendants = true) {},
    ) {
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp), horizontalArrangement = Arrangement.spacedBy((-34).dp), verticalAlignment = Alignment.CenterVertically) {
            mix.covers.take(3).forEachIndexed { k, ref ->
                Artwork(ref = ref, contentDescription = null, modifier = Modifier.size(if (k == 1) 112.dp else 92.dp).graphicsRotation(if (k == 0) -8f else if (k == 2) 8f else 0f), size = ArtSize.SMALL, shape = RoundedCornerShape(16.dp))
            }
        }
        Column(Modifier.align(Alignment.CenterStart).padding(start = 22.dp).fillMaxWidth(0.5f)) {
            Text(mix.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("${index + 1}/$count", style = MaterialTheme.typography.labelMedium, color = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** One UI 9's floating bar at the bottom: a dark pill, an icon over its name, the chosen one in a lighter pill (as Galaxy Themes, Galería). */
@Composable
internal fun OneUiTabBar(tabs: List<Pair<androidx.compose.ui.graphics.vector.ImageVector, String>>, selected: Int, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Row(
        Modifier.padding(horizontal = 24.dp, vertical = 12.dp).clip(CircleShape)
            .background(if (Sonora.colors.isDark) Color(0xF02A2A2D) else Color(0xF2FFFFFF))
            .border(1.dp, OneUi.line, CircleShape).padding(6.dp),
    ) {
        tabs.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Column(
                Modifier.clip(CircleShape).then(if (on) Modifier.background(OneUi.selected) else Modifier).clickable(role = Role.Tab) {}
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, label, tint = Sonora.colors.textPrimary, modifier = Modifier.size(24.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textPrimary, maxLines = 1)
            }
        }
    }
    }
}

val LocalGalaxyHomeLook = staticCompositionLocalOf { GalaxyHomeLook.TODAY }

/** Galaxy's glass for Inicio: always light on the dark aurora (its sections are on it). */
internal fun Modifier.homeGlass(shape: androidx.compose.ui.graphics.Shape, alpha: Float = 0.08f): Modifier =
    clip(shape).background(Color.White.copy(alpha = alpha)).border(1.dp, Color.White.copy(alpha = 0.12f), shape)

/** A section of Inicio: in [GalaxyHomeLook.GLASS], inside its own glass panel; otherwise as it was. */
@Composable
internal fun Modifier.homePanel(): Modifier = when (LocalGalaxyHomeLook.current) {
    GalaxyHomeLook.GLASS -> padding(horizontal = 12.dp, vertical = 6.dp).homeGlass(RoundedCornerShape(28.dp), 0.07f).padding(top = 8.dp, bottom = 4.dp)
    GalaxyHomeLook.ONEUI -> oneUiAppear().padding(top = 6.dp)
    else -> this
}

/** The colours of what Inicio is about: the first mix (or the first recent album). */
@Composable
internal fun rememberHomeGlows(feed: com.rubengb.kalena.data.repository.HomeFeed?): List<Color> {
    val ref = feed?.smartMixes?.firstOrNull()?.covers?.firstOrNull() ?: feed?.recentAlbums?.firstOrNull()?.artwork
    return com.rubengb.kalena.ui.theme.rememberArtworkColors(ref).glows
}

/**
 * [GalaxyHomeLook.AURORA]: the aurora behind the top of Inicio (header, shortcuts and mixes), fading
 * into the page; drawn from the header down, under what follows (it scrolls away with it).
 */
@Composable
internal fun HomeAuroraTop(glows: List<Color>, wide: Boolean) {
    val tall = if (wide) 560.dp else 720.dp
    Box(
        Modifier.fillMaxWidth().height(0.dp).layout { m, c ->
            val p = m.measure(c.copy(minHeight = tall.roundToPx(), maxHeight = tall.roundToPx()))
            layout(c.maxWidth, 0) { p.place(0, 0, zIndex = -1f) }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(tall)) {
            GalaxyBackdrop(glows, if (wide) GalaxyLayout.PAGE_WIDE else GalaxyLayout.PAGE, motion = !Sonora.visual.reduceMotion,
                modifier = Modifier.matchParentSize(), fadeEnd = tall)
        }
    }
}

/** [GalaxyHomeLook.GLASS]: the aurora behind the whole of Inicio, standing still while it scrolls. */
@Composable
internal fun HomeAuroraBehind(glows: List<Color>, wide: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        GalaxyBackdrop(glows, if (wide) GalaxyLayout.TABLET else GalaxyLayout.PHONE, motion = !Sonora.visual.reduceMotion, modifier = Modifier.matchParentSize())
        // Enough darkness for the panels' text to read on any colour.
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.25f)))
    }
}

/** [GalaxyHomeLook.AURORA]: a cover with a glow of its own colour under it; as it was in the others. */
@Composable
internal fun CoverGlow(ref: ArtworkRef?, round: Boolean = false, content: @Composable () -> Unit) {
    if (LocalGalaxyHomeLook.current != GalaxyHomeLook.AURORA) { content(); return }
    val glow = com.rubengb.kalena.ui.theme.rememberArtworkColors(ref).vibrant
    Box(
        Modifier.drawBehind {
            val r = size.minDimension * 0.62f
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent), center = Offset(size.width / 2, size.height * 0.62f), radius = r),
                radius = r, center = Offset(size.width / 2, size.height * 0.62f))
        },
    ) { content() }
}

/**
 * [GalaxyHomeLook.AURORA]: a mix as a big card: its four covers on the left, its name big on a
 * gradient of its colours, a round play button.
 */
@Composable
internal fun GalaxyHeroMixCard(mix: SmartMix, width: Dp, onClick: () -> Unit) {
    val c = com.rubengb.kalena.ui.theme.rememberArtworkColors(mix.covers.firstOrNull())
    val a = c.glows.getOrNull(0) ?: c.vibrant
    val b = c.glows.getOrNull(1) ?: c.dominant
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier.width(width).height(184.dp).clip(shape)
            .background(Brush.linearGradient(listOf(a.copy(alpha = 0.95f), b.copy(alpha = 0.75f), Color(0xFF101018))))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.size(156.dp).clip(RoundedCornerShape(20.dp))) {
            for (row in 0..1) Row(Modifier.weight(1f)) {
                for (col in 0..1) Artwork(ref = mix.covers.getOrNull(row * 2 + col), contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text("MEZCLA", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(4.dp))
            Text(mix.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF121214), modifier = Modifier.size(24.dp))
            }
        }
    }
}

/**
 * [GalaxyHomeLook.AURORA]: a section of songs as glass pages of four rows (cover, title, artist),
 * side by side, instead of one more row of squares.
 */
@Composable
internal fun GalaxySongColumns(songs: List<Song>, wide: Boolean, onClick: (Int) -> Unit, onLongClick: (Song) -> Unit) {
    val pages = songs.chunked(4)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = if (wide) minOf(420.dp, (maxWidth - 60.dp) / 2) else maxWidth - 64.dp
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(pages) { p, page ->
                Column(Modifier.width(w).homeGlass(RoundedCornerShape(24.dp)).padding(vertical = 6.dp)) {
                    page.forEachIndexed { k, s ->
                        Row(
                            Modifier.fillMaxWidth()
                                .combinedClickable(role = Role.Button, onClick = { onClick(p * 4 + k) }, onLongClick = { onLongClick(s) }, onLongClickLabel = "Más opciones")
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(ref = s.artwork, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(s.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.artistLine, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * [GalaxyHomeLook.GLASS]: a faint sky of stars behind the page (Galaxy without its aurora), a few in
 * the accent; [shift] moves it a little with the scroll (px), slower than the page.
 */
@Composable
internal fun HomeStars(modifier: Modifier = Modifier, shift: () -> Float = { 0f }) {
    val accent = Sonora.colors.accent
    val stars = androidx.compose.runtime.remember {
        val r = java.util.Random(27_12)
        List(240) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.5f + r.nextFloat() * 1.2f, 0.15f + r.nextFloat() * 0.55f, if (r.nextInt(9) == 0) 1f else 0f) }
    }
    androidx.compose.foundation.Canvas(modifier.fillMaxSize().background(Color(0xFF07070C))) {
        val h = size.height * 1.6f
        val off = (shift() * 0.15f) % h
        for (st in stars) {
            var y = st[1] * h - off
            if (y < 0) y += h
            if (y > size.height) continue
            val c = if (st[4] == 1f) accent else Color.White
            drawCircle(c.copy(alpha = st[3]), radius = st[2] * density, center = Offset(st[0] * size.width, y))
        }
    }
}

/** One UI's grouped list: the songs as rows (cover, title, artist), a fine line between them, inside the block. */
@Composable
internal fun OneUiSongList(songs: List<Song>, onClick: (Int) -> Unit, onLongClick: (Song) -> Unit, max: Int = 5) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(OneUi.shape).background(OneUi.block).padding(vertical = 6.dp)) {
        songs.take(max).forEachIndexed { k, s ->
            if (k > 0) androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 78.dp, end = 18.dp), color = OneUi.line)
            Row(
                Modifier.fillMaxWidth()
                    .combinedClickable(role = Role.Button, onClick = { onClick(k) }, onLongClick = { onLongClick(s) }, onLongClickLabel = "Más opciones")
                    .padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(ref = s.artwork, contentDescription = null, modifier = Modifier.size(46.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(s.title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun Modifier.graphicsRotation(deg: Float): Modifier = this.then(Modifier.graphicsLayer { rotationZ = deg })

/**
 * «One UI», Jorge 27-dic («sigue siendo aburrido» → «Color arriba»): the top of the page washed in a
 * colour (what plays, or what the page is about) and fading into it, as Samsung Health's yellow-green.
 * Drawn from the first item down, under what follows; it scrolls away with the page.
 */
@Composable
internal fun OneUiWash(color: Color, tall: Dp = 460.dp) {
    val strong = if (Sonora.colors.isDark) 0.62f else 0.40f
    val c by androidx.compose.animation.animateColorAsState(color, androidx.compose.animation.core.tween(900), label = "wash")
    Box(
        Modifier.fillMaxWidth().height(0.dp).layout { m, k ->
            val p = m.measure(k.copy(minHeight = tall.roundToPx(), maxHeight = tall.roundToPx()))
            layout(k.maxWidth, 0) { p.place(0, 0, zIndex = -1f) }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(tall).background(Brush.verticalGradient(0f to c.copy(alpha = strong), 0.45f to c.copy(alpha = strong * 0.45f), 1f to Color.Transparent)))
    }
}

/** How far a list has left its top, 0 at rest to 1 after [over] (for the bar's change). */
@Composable
internal fun rememberScrolledFrom(state: androidx.compose.foundation.lazy.LazyListState, over: Dp = 56.dp): androidx.compose.runtime.State<Float> {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { over.toPx() }
    return androidx.compose.runtime.remember(state, px) {
        androidx.compose.runtime.derivedStateOf { if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / px).coerceIn(0f, 1f) }
    }
}

/**
 * «One UI» («Más movimiento»): once the page has scrolled, the title has gone with it and its icons
 * gather in a floating pill at the top right (as Galería and Samsung Health), and the top edge fades
 * the page out softly instead of cutting it (One UI 8.5). Over the list, under the status bar.
 */
@Composable
internal fun OneUiScrolledBar(scrolled: Float, icons: List<Pair<androidx.compose.ui.graphics.vector.ImageVector, String>>, avatar: ArtworkRef? = null, modifier: Modifier = Modifier) {
    val shown by androidx.compose.animation.core.animateFloatAsState(if (scrolled >= 0.9f) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 500f), label = "pill")
    val page = OneUi.page
    Box(modifier.fillMaxWidth()) {
        // The soft edge.
        Box(Modifier.fillMaxWidth().height(96.dp).graphicsLayer { alpha = scrolled }.background(Brush.verticalGradient(listOf(page, page.copy(alpha = 0.85f), Color.Transparent))))
        if (shown > 0.01f) Row(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 12.dp)
                .graphicsLayer { alpha = shown; scaleX = 0.85f + 0.15f * shown; scaleY = 0.85f + 0.15f * shown; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f) }
                .clip(CircleShape).background(if (Sonora.colors.isDark) Color(0xF02A2A2D) else Color(0xF2FFFFFF)).border(1.dp, OneUi.line, CircleShape).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for ((icon, label) in icons) Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label) {}, contentAlignment = Alignment.Center) {
                Icon(icon, label, tint = Sonora.colors.textPrimary, modifier = Modifier.size(22.dp))
            }
            if (avatar != null) Artwork(ref = avatar, contentDescription = "Perfil", modifier = Modifier.padding(horizontal = 6.dp).size(28.dp), size = ArtSize.SMALL, shape = CircleShape)
        }
    }
}

/** «One UI» («Más movimiento»): a section comes in with a small rise as it reaches the screen. */
@Composable
internal fun Modifier.oneUiAppear(): Modifier {
    if (LocalGalaxyHomeLook.current != GalaxyHomeLook.ONEUI || Sonora.visual.reduceMotion) return this
    val a = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 260f)) }
    val rise = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    return graphicsLayer { alpha = (a.value * 1.4f).coerceAtMost(1f); translationY = (1f - a.value) * rise }
}

/**
 * «One UI», Jorge 27-dic («ha mejorado… no sé qué [le falta]»): Inicio was every section the same row of
 * squares. Now a rhythm of shapes, as Galaxy Themes and Samsung Health: a big «Sigue escuchando» card at
 * the top that passes with dots, tall posters, wide radio cards, big round artists.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun OneUiHero(albums: List<com.rubengb.kalena.domain.model.Album>, onOpen: (String) -> Unit) {
    if (albums.isEmpty()) return
    val pager = androidx.compose.foundation.pager.rememberPagerState { albums.size }
    if (!Sonora.visual.reduceMotion && albums.size > 1) androidx.compose.runtime.LaunchedEffect(albums.size) {
        while (true) { kotlinx.coroutines.delay(7_000); if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % albums.size) }
    }
    Column(Modifier.padding(top = 2.dp, bottom = 12.dp)) {
        // Tablet: two side by side at most 640 wide, not one across the whole screen.
        val pageW = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 32.dp).coerceAtMost(640.dp)
        androidx.compose.foundation.pager.HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 12.dp,
            pageSize = androidx.compose.foundation.pager.PageSize.Fixed(pageW)) { i ->
            val a = albums[i]
            val c = com.rubengb.kalena.ui.theme.rememberArtworkColors(a.artwork)
            Row(
                Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(c.vibrant, c.dark)))
                    .clickable(role = Role.Button) { onOpen(a.id) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(ref = a.artwork, contentDescription = null, modifier = Modifier.size(188.dp).graphicsLayer { shadowElevation = 24f; shape = RoundedCornerShape(20.dp); clip = true }, shape = RoundedCornerShape(20.dp))
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text("SIGUE ESCUCHANDO", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.height(6.dp))
                    Text(a.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(a.artistLine, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.clip(CircleShape).background(Color.White).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF121214), modifier = Modifier.size(20.dp)); Spacer(Modifier.width(4.dp))
                        Text("Reproducir", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF121214))
                    }
                }
            }
        }
        // The dots, as Samsung Health's card.
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(albums.size) { k ->
                val on = k == pager.currentPage
                Box(Modifier.height(6.dp).width(if (on) 18.dp else 6.dp).clip(CircleShape).background(if (on) Sonora.colors.textPrimary else Sonora.colors.textTertiary))
            }
        }
    }
}

/** A tall poster (as Galaxy Themes' cards): the cover filling it, its name over a dark fade at the foot. */
@Composable
internal fun OneUiPoster(title: String, subtitle: String, art: ArtworkRef?, onClick: () -> Unit) {
    Box(Modifier.size(156.dp, 232.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}) {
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
        Modifier.size(280.dp, 108.dp).clip(RoundedCornerShape(22.dp)).background(Brush.horizontalGradient(listOf(c.dark, c.vibrant)))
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
