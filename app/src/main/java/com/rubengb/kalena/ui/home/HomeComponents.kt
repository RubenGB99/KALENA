package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import com.rubengb.kalena.R
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.glass
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.repository.Mood
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.theme.Sonora
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState

/** Spotify-style grid of shortcuts to what was played last. */
@Composable
fun QuickAccessGrid(items: List<QuickItem>, columns: Int, playingContextId: String?, onClick: (QuickItem) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Keyed by item: when the list changes, each tile keeps its own cover instead of
                // showing the one that was in its place until the new one loads (4-nov).
                row.forEach { item -> androidx.compose.runtime.key(item.kind, item.id) { QuickTile(item, item.id == playingContextId, { onClick(item) }, Modifier.weight(1f)) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun QuickTile(item: QuickItem, playing: Boolean, onClick: () -> Unit, modifier: Modifier) {
    if (Sonora.visual.material) {
        MaterialQuickTile(item, playing, onClick, modifier)
        return
    }
    val colors = Sonora.colors
    val shape = KalenaShapes.tile
    Row(
        modifier
            .height(56.dp)
            .clip(shape)
            .then(
                // Galaxy's Inicio in its new looks (27-dic proposals): glass tiles over the aurora.
                if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) Modifier.clip(RoundedCornerShape(20.dp)).background(OneUi.tile)
                else if (LocalGalaxyHomeLook.current != GalaxyHomeLook.TODAY) Modifier.homeGlass(shape, 0.10f)
                else Modifier.background(if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            ref = item.artwork,
            localPath = item.localCover,
            contentDescription = null,
            // Inset cover inside the rounded tile (like an icon inside a quick-settings tile).
            modifier = Modifier.padding(start = 6.dp).size(44.dp),
            size = ArtSize.SMALL,
            shape = if (item.kind == ContextType.ARTIST) CircleShape else KalenaShapes.art,
            placeholderIcon = when (item.kind) {
                ContextType.ARTIST -> Icons.Rounded.Person
                ContextType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
                else -> Icons.Rounded.AutoAwesome
            },
            monogram = if (item.kind == ContextType.ARTIST) item.title else null,
            // Kalena's K is for your playlists, never on a radio station's logo (Rubén, 3-nov).
            mark = if (item.kind == ContextType.PLAYLIST && !com.rubengb.kalena.data.radio.Radio.isRadio(item.id)) com.rubengb.kalena.ui.components.CoverMark(item.title) else null,
        )
        Text(
            item.title,
            style = MaterialTheme.typography.labelLarge,
            color = if (playing) colors.accent else colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        if (playing) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Sonando", tint = colors.accent, modifier = Modifier.padding(end = 8.dp).size(18.dp))
        }
    }
}

/** Mix card: 2×2 collage of covers from the mix, palette glow and title. */
@Composable
fun SmartMixCard(mix: SmartMix, onClick: () -> Unit) {
    if (Sonora.visual.material) {
        MaterialMixCard(mix, onClick)
        return
    }
    val colors = Sonora.colors
    Column(
        Modifier
            .width(156.dp)
            .clickable(role = Role.Button, onClickLabel = "Reproducir mezcla", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}. ${mix.subtitle}" },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(KalenaShapes.art)) {
            val covers = mix.covers
            if (covers.size >= 4) {
                Column(Modifier.fillMaxSize()) {
                    for (r in 0 until 2) {
                        Row(Modifier.weight(1f)) {
                            for (c in 0 until 2) {
                                Artwork(covers[r * 2 + c], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp))
                            }
                        }
                    }
                }
            } else {
                Artwork(covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.AutoAwesome)
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to colors.accentTertiary.copy(alpha = 0.10f),
                        1f to colors.accent.copy(alpha = 0.85f),
                    )
                )
            )
            Text(
                mix.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Mood card: the mood's illustration with the Kalena logo in the top-right corner and the
 * mood's icon and name at the bottom; plays random songs that fit the mood. The name,
 * icon and logo are drawn by Kalena (always sharp, official logo), not part of the picture.
 */
@Composable
fun MoodCard(mix: SmartMix, onClick: () -> Unit) {
    val mood = mix.mood ?: Mood.CHILL
    val (c1, c2) = moodColors(mood)
    // Kalena's logo takes the illustration's most vivid colour (white until it is known).
    val logoTint = com.rubengb.kalena.ui.theme.logoTintOf(
        com.rubengb.kalena.ui.theme.rememberImageColors(moodCover(mood), com.rubengb.kalena.ui.theme.LogoFallbackColors).vibrant
    )
    Box(
        Modifier
            .width(MOOD_CARD_WIDTH)
            .height(MOOD_CARD_HEIGHT)
            .clip(KalenaShapes.tile)
            .background(Brush.linearGradient(listOf(c1, c2)))
            .border(1.dp, Color.White.copy(alpha = 0.14f), KalenaShapes.tile)
            .clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = mix.title },
    ) {
        Image(
            painter = painterResource(moodCover(mood)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Darker towards the bottom so the name always reads well.
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f))),
        )
        // The logo sits on the picture (soft shade from the corner, no badge), as on the covers.
        com.rubengb.kalena.ui.components.CoverMarkOverlay(com.rubengb.kalena.ui.components.CoverMark(null), round = false, logoTint = logoTint)
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, bottom = 9.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Icon(moodIcon(mood), contentDescription = null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(16.dp))
                Spacer(Modifier.height(3.dp))
                Text(mix.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
        }
    }
}

private val MOOD_CARD_WIDTH = 132.dp
// Same proportion as the illustrations (1200 × 1255).
private val MOOD_CARD_HEIGHT = 138.dp

private fun moodCover(mood: Mood): Int = when (mood) {
    Mood.ENERGY -> R.drawable.mood_energy
    Mood.PARTY -> R.drawable.mood_party
    Mood.CHILL -> R.drawable.mood_chill
    Mood.FOCUS -> R.drawable.mood_focus
    Mood.NOSTALGIA -> R.drawable.mood_nostalgia
    Mood.MELANCHOLY -> R.drawable.mood_melancholy
    Mood.ROMANTIC -> R.drawable.mood_romantic
    Mood.NIGHT -> R.drawable.mood_night
}

private fun moodIcon(mood: Mood): ImageVector = when (mood) {
    Mood.ENERGY -> Icons.Rounded.Bolt
    Mood.PARTY -> Icons.Rounded.Celebration
    Mood.CHILL -> Icons.Rounded.Spa
    Mood.FOCUS -> Icons.Rounded.Psychology
    Mood.NOSTALGIA -> Icons.Rounded.History
    Mood.MELANCHOLY -> Icons.Rounded.WaterDrop
    Mood.ROMANTIC -> Icons.Rounded.Favorite
    Mood.NIGHT -> Icons.Rounded.NightsStay
}

private fun moodColors(mood: Mood): Pair<Color, Color> = when (mood) {
    Mood.ENERGY -> Color(0xFFFF512F) to Color(0xFFF09819)
    Mood.PARTY -> Color(0xFFFF3CAC) to Color(0xFF784BA0)
    Mood.CHILL -> Color(0xFF2BB39A) to Color(0xFF185A9D)
    Mood.FOCUS -> Color(0xFF4B6CB7) to Color(0xFF182848)
    Mood.NOSTALGIA -> Color(0xFFC06C84) to Color(0xFFF67280)
    Mood.MELANCHOLY -> Color(0xFF536976) to Color(0xFF292E49)
    Mood.ROMANTIC -> Color(0xFFE0457B) to Color(0xFF8E2DE2)
    Mood.NIGHT -> Color(0xFF141E30) to Color(0xFF5B3CC4)
}

/**
 * Style Material's «recientes» card, as the prototype's `.recent button`: 56 high, 14 corners,
 * on the scheme's container colour; the picture 44 × 44 with 8 corners, 6 from the left edge
 * (artists round since 19-nov, as Galaxy's — Rubén: «las que salen arriba al principio»; before,
 * 2-nov, square: «rectangulares y las imágenes cuadradas»), the name 10 after
 * it in label-l on up to two lines; what plays, its name in primary. Pressed, the card's corners
 * round to 22 (prototype: `border-radius .25s cubic-bezier(.2,0,0,1)`).
 */
@Composable
private fun MaterialQuickTile(item: QuickItem, playing: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by androidx.compose.animation.core.animateDpAsState(
        if (pressed) 28.dp else 16.dp,
        com.rubengb.kalena.ui.theme.Expressive.fastSpatial(),
        label = "quickCorner",
    )
    // The new Material (Rubén, 16-nov: «con más color»): each pill in its own cover's colour.
    val tint = com.rubengb.kalena.ui.material.rememberCardTint(item.artwork, item.localCover, amount = 0.55f)
    val bg by androidx.compose.animation.animateColorAsState(if (pressed) Color.White.copy(alpha = 0.10f).compositeOver(tint) else tint, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "quickBg")
    Row(
        modifier
            .height(56.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(corner))
            .background(bg)
            .clickable(interactionSource = press, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = 6.dp, end = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            ref = item.artwork,
            localPath = item.localCover,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            size = ArtSize.SMALL,
            // Artists round in the pills too, as Galaxy's (Rubén, 19-nov: «las que salen arriba al principio»).
            shape = if (item.kind == ContextType.ARTIST) CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
            placeholderIcon = when (item.kind) {
                ContextType.ARTIST -> Icons.Rounded.Person
                ContextType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
                else -> Icons.Rounded.AutoAwesome
            },
            monogram = if (item.kind == ContextType.ARTIST) item.title else null,
            // Kalena's K is for your playlists, never on a radio station's logo (Rubén, 3-nov).
            iconBehind = !com.rubengb.kalena.data.radio.Radio.isRadio(item.id),
            mark = if (item.kind == ContextType.PLAYLIST && !com.rubengb.kalena.data.radio.Radio.isRadio(item.id)) com.rubengb.kalena.ui.components.CoverMark(item.title) else null,
            spotId = item.id,
        )
        Text(
            item.title,
            style = MaterialTheme.typography.labelLarge,
            color = if (playing) scheme.primary else scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
        )
    }
}

/**
 * Style Material's mix on a tablet (Jorge, 23-nov): the same card laid wide, [width] across — the
 * four covers on the left, its name, what it holds and the play button on the right.
 */
@Composable
fun WideMixCard(mix: SmartMix, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    // 3.9.0 (Rubén, 21-dic: «me cansa tanto color por todos lados»): the mix's card a calm grey; its covers are the colour.
    val tint = MaterialTheme.colorScheme.surfaceContainerHigh
    val shownTint by androidx.compose.animation.animateColorAsState(tint, com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "wideMixTint")
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.98f else 1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "wideMixScale")
    Row(
        Modifier
            .width(width)
            .height(WIDE_MIX_H)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .background(shownTint)
            .clickable(interactionSource = press, indication = null, role = Role.Button, onClickLabel = "Reproducir mezcla", onClick = onClick)
            .padding(10.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}. ${mix.subtitle}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tile = androidx.compose.ui.graphics.RectangleShape
        Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))) {
            val covers = mix.covers
            if (covers.size >= 4) {
                Column(Modifier.fillMaxSize()) {
                    for (r in 0 until 2) {
                        Row(Modifier.weight(1f)) {
                            for (c in 0 until 2) Artwork(covers[r * 2 + c], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), size = ArtSize.SMALL, shape = tile)
                        }
                    }
                }
            } else Artwork(covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = tile, placeholderIcon = Icons.Rounded.AutoAwesome)
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
            Text(
                mix.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750), fontSize = 24.sp, lineHeight = 28.sp),
                color = com.rubengb.kalena.ui.material.onCard(shownTint), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                mix.subtitle, style = MaterialTheme.typography.bodyLarge, color = com.rubengb.kalena.ui.material.onCard(shownTint, variant = true), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            Box(Modifier.weight(1f))
            val corner by androidx.compose.animation.core.animateDpAsState(if (pressed) 14.dp else 26.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "wideMixPlay")
            Box(
                Modifier.align(Alignment.End).size(52.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(corner))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp)) }
        }
    }
}

/**
 * Galaxy's mix on a tablet (Jorge, 21-dic, as Material's [WideMixCard]): the four covers on the left, the
 * name, what it holds and a play button on the right, on Galaxy's glass.
 */
@Composable
fun GalaxyWideMixCard(mix: SmartMix, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val colors = Sonora.colors
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed && !Sonora.visual.reduceMotion) 0.98f else 1f, androidx.compose.animation.core.tween(150), label = "galaxyWideMixScale")
    Row(
        Modifier
            .width(width)
            .height(GALAXY_WIDE_MIX_H)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .glass(KalenaShapes.tile)
            .clip(KalenaShapes.tile)
            .clickable(interactionSource = press, indication = null, role = Role.Button, onClickLabel = "Reproducir mezcla", onClick = onClick)
            .padding(10.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}. ${mix.subtitle}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tile = androidx.compose.ui.graphics.RectangleShape
        Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(KalenaShapes.art)) {
            val covers = mix.covers
            if (covers.size >= 4) {
                Column(Modifier.fillMaxSize()) {
                    for (r in 0 until 2) {
                        Row(Modifier.weight(1f)) {
                            for (c in 0 until 2) Artwork(covers[r * 2 + c], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), size = ArtSize.SMALL, shape = tile)
                        }
                    }
                }
            } else Artwork(covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = tile, placeholderIcon = Icons.Rounded.AutoAwesome)
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 2.dp)) {
            Text(mix.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Box(Modifier.weight(1f))
            Box(
                Modifier.align(Alignment.End).size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.accent),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        }
    }
}

/** How tall Galaxy's wide mix is (its block of covers 160). */
private val GALAXY_WIDE_MIX_H = 180.dp

/** How tall a wide mix is: its block of covers 180 (the phone's card's block is 192). */
private val WIDE_MIX_H = 200.dp

/** Outer corners of a mix's block of four covers (Rubén, 3-nov: sharper than Expressive's 28). */
private val MIX_CORNER = 12.dp

/**
 * Style Material's mix (prototype, «Mezclas del día»): four covers in a 2 × 2 block with no gap
 * and sharp-ish outer corners, the mix's name in a tonal tag under it and what it holds
 * after; no glow over the covers.
 */
@Composable
private fun MaterialMixCard(mix: SmartMix, onClick: () -> Unit) {
    // The new Material (Rubén, 16-nov): the mix is a card of its own colour (its first cover's),
    // the block of four covers inside it, its name big and white, and a round play button that
    // squares itself while pressed (Expressive's shape morph).
    // 3.9.0 (Rubén, 21-dic: «me cansa tanto color por todos lados»): the mix's card a calm grey; its covers are the colour.
    val tint = MaterialTheme.colorScheme.surfaceContainerHigh
    val shownTint by androidx.compose.animation.animateColorAsState(tint, com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "mixTint")
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.96f else 1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "mixScale")
    Column(
        Modifier
            .width(212.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .background(shownTint)
            .clickable(interactionSource = press, indication = null, role = Role.Button, onClickLabel = "Reproducir mezcla", onClick = onClick)
            .padding(10.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}. ${mix.subtitle}" },
    ) {
        val tile = androidx.compose.ui.graphics.RectangleShape
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Box(Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))) {
                val covers = mix.covers
                if (covers.size >= 4) {
                    Column(Modifier.fillMaxSize()) {
                        for (r in 0 until 2) {
                            Row(Modifier.weight(1f)) {
                                for (c in 0 until 2) {
                                    Artwork(covers[r * 2 + c], contentDescription = null, modifier = Modifier.weight(1f).fillMaxHeight(), size = ArtSize.SMALL, shape = tile)
                                }
                            }
                        }
                    }
                } else {
                    Artwork(covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = tile, placeholderIcon = Icons.Rounded.AutoAwesome)
                }
            }
            val corner by androidx.compose.animation.core.animateDpAsState(if (pressed) 14.dp else 26.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "mixPlay")
            Box(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).size(52.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(corner))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp)) }
        }
        Text(
            mix.title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750), fontSize = 20.sp, lineHeight = 24.sp),
            color = com.rubengb.kalena.ui.material.onCard(shownTint), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp),
        )
        Text(
            mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = com.rubengb.kalena.ui.material.onCard(shownTint, variant = true), minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
        )
    }
}
