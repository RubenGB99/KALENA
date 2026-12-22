package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.RadioPick
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/**
 * Inicio «tipo app de streaming» in Material (Rubén, 22-dic). The cards are Material's own (the
 * album card's tinted box, 164 wide), so the new sections read as the rest of the app; what is new
 * is what they hold, and a line under each heading saying what it is.
 */

/** A section's heading with what it is under it. */
@Composable
fun ForYouHead(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp).semantics(mergeDescendants = true) { heading() }) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
}

/** The album card's look with a tag over the picture's corner («Esenciales», «Radio»). */
@Composable
private fun TaggedCard(art: ArtworkRef?, round: Boolean, monogram: String?, tag: String, title: String, subtitle: String, onClick: () -> Unit) {
    val tint = rememberCardTint(art, amount = 0.70f)
    Column(
        Modifier.width(164.dp).clip(RoundedCornerShape(24.dp)).background(tint)
            .clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onClick).padding(8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$title. $subtitle" },
    ) {
        Box(Modifier.size(148.dp)) {
            if (round) {
                // An artist: the photo round on the card's colour, as the app's artists everywhere.
                Artwork(art, contentDescription = null, modifier = Modifier.align(Alignment.Center).size(124.dp), size = ArtSize.MEDIUM, shape = CircleShape, placeholderIcon = Icons.Rounded.Person, monogram = monogram)
            } else {
                Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp), placeholderIcon = Icons.Rounded.Album)
            }
            Text(
                tag, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(700)), color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight(650)), color = onCard(tint), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = onCard(tint, variant = true), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp))
    }
}

/** «Esenciales de…»: one card per artist the user hears most; a tap plays their best. */
fun LazyListScope.materialEssentials(artists: List<Artist>, onPlay: (Artist) -> Unit) {
    if (artists.isEmpty()) return
    item(key = "essentials") {
        Column(Modifier.padding(bottom = 8.dp)) {
            ForYouHead("Esenciales de tus artistas", "Lo mejor de quien más escuchas, listo para poner")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(artists, key = { "ess" + it.id }) { a ->
                    TaggedCard(a.artwork ?: ArtworkRef(a.id, null), round = true, monogram = a.name, tag = "Esenciales", title = a.name, subtitle = "Sus mejores canciones") { onPlay(a) }
                }
            }
        }
    }
}

/** «Radios para ti»: endless music that starts from an artist or a song of the user's. */
fun LazyListScope.materialRadios(radios: List<RadioPick>, onPlay: (RadioPick) -> Unit) {
    if (radios.isEmpty()) return
    item(key = "radios") {
        Column(Modifier.padding(bottom = 8.dp)) {
            ForYouHead("Radios para ti", "Empiezan por algo tuyo y siguen con música parecida de tu biblioteca")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(radios, key = { "rad" + it.itemId }) { r ->
                    val name = r.title.removePrefix("Radio de ").removeSurrounding("«", "»")
                    TaggedCard(r.artwork, round = r.fromArtist, monogram = name, tag = "Radio", title = name, subtitle = if (r.fromArtist) "Y parecidos" else "Y parecidas") { onPlay(r) }
                }
            }
        }
    }
}

/**
 * «Descubre en tu biblioteca»: one big card (Discover Weekly's place). The phone: its four covers
 * two by two, across the page; the tablet: the four in a row, a band 240 high.
 */
fun LazyListScope.materialDiscover(mix: SmartMix?, compact: Boolean, onPlay: (SmartMix) -> Unit) {
    if (mix == null) return
    item(key = "discover") {
        // The card says what it is (its title is the section's): no heading over it.
        Column(Modifier.padding(top = 20.dp, bottom = 8.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                DiscoverCard(mix, maxWidth, if (compact) maxWidth * 0.78f else 240.dp, grid = compact) { onPlay(mix) }
            }
        }
    }
}

@Composable
private fun DiscoverCard(mix: SmartMix, width: Dp, height: Dp, grid: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.width(width).height(height).clip(RoundedCornerShape(32.dp)).clickable(role = Role.Button, onClickLabel = "Reproducir", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}. ${mix.subtitle}" },
    ) {
        val c = mix.covers
        if (grid) Row(Modifier.fillMaxSize()) {
            for (col in 0 until 2) Column(Modifier.weight(1f)) {
                for (row in 0 until 2) Artwork(c.getOrNull(row * 2 + col), contentDescription = null, modifier = Modifier.weight(1f).fillMaxWidth(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
            }
        } else Row(Modifier.fillMaxSize()) {
            for (i in 0 until 4) Artwork(c.getOrNull(i), contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    "HECHO PARA TI", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(700), letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp)),
                    color = Color.White.copy(alpha = 0.85f),
                )
                Text(mix.title, style = if (width < 420.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                Text(mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.padding(start = 12.dp).size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                MSym("play_arrow", tint = MaterialTheme.colorScheme.onPrimary, fill = true)
            }
        }
    }
}
