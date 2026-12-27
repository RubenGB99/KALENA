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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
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
     * como Apple Music, ¿cómo sería?»): the big centred title in the top third (One UI's viewing area), then
     * every section in its own rounded block (One UI's focus blocks: 26 dp, a card a shade off the background),
     * songs as One UI's grouped lists, the shortcuts as widgets. Light or dark as the phone.
     */
    ONEUI,
}

/** One UI's colours for Galaxy: the page, its blocks and the tiles inside them. */
internal object OneUi {
    val page @Composable get() = if (Sonora.colors.isDark) Color(0xFF000000) else Color(0xFFF2F2F4)
    val block @Composable get() = if (Sonora.colors.isDark) Color(0xFF17171A) else Color(0xFFFFFFFF)
    val tile @Composable get() = if (Sonora.colors.isDark) Color(0xFF242428) else Color(0xFFF2F2F4)
    val line @Composable get() = if (Sonora.colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
    val shape = RoundedCornerShape(26.dp)
}

/**
 * One UI's viewing area: the screen's title big and centred with a line under it, in the top third,
 * nothing to touch; what you use starts below, within the thumb's reach.
 */
@Composable
internal fun OneUiViewingArea(title: String, subtitle: String?, wide: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        Column(
            Modifier.fillMaxWidth().height(screen * (if (wide) 0.26f else 0.30f)).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Spacer(Modifier.height(8.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
    GalaxyHomeLook.ONEUI -> padding(horizontal = 12.dp, vertical = 6.dp).clip(OneUi.shape).background(OneUi.block).padding(top = 10.dp, bottom = 6.dp)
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
    Column(Modifier.fillMaxWidth()) {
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
