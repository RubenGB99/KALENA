package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/**
 * Search's categories (Rubén's brief of 15-nov, piece 26). Kalena has no genres; of what the trial
 * proposed from his own library, Rubén chose «Añadido recientemente», «Tus favoritos» and his
 * playlists (3.2.0).
 */
data class SearchCategory(val id: String, val title: String, val kind: String, val art: ArtworkRef?)

object SearchCategories {
    /** What was worked out, kept while Kalena is open (not when the library was still empty). */
    @Volatile var kept: List<SearchCategory>? = null

    /**
     * «Añadido recientemente» (albums added in the last 30 days), «Tus favoritos» (albums marked)
     * and the playlists (up to 6). ([minPerDecade]: the trial's decades, no longer shown.)
     */
    @Suppress("UNUSED_PARAMETER")
    fun propose(
        albums: List<Album>,
        playlists: List<Playlist>,
        now: java.time.Instant = java.time.Instant.now(),
        minPerDecade: Int = 3,
    ): List<SearchCategory> {
        val out = ArrayList<SearchCategory>()
        val recent = albums.filter { a ->
            val added = a.dateAdded?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() } ?: return@filter false
            java.time.Duration.between(added, now).toDays() in 0..30
        }
        if (recent.isNotEmpty()) out += SearchCategory("recent", "Añadido recientemente", "Novedades", recent.maxByOrNull { it.dateAdded ?: "" }?.artwork)
        val favs = albums.filter { it.isFavorite }
        if (favs.isNotEmpty()) out += SearchCategory("favorites", "Tus favoritos", "Favoritos", favs.first().artwork)
        playlists.take(6).forEach { out += SearchCategory("playlist:${it.id}", it.name, "Playlist", it.artwork) }
        return out
    }
}

/**
 * The cards (piece 26): two columns on a phone (four on a tablet), ≈ 172 × 56 with 12 corners, the
 * colour from its picture, the title at the bottom left and the picture cut on the right, tilted.
 */
@Composable
fun SearchCategoryGrid(categories: List<SearchCategory>, columns: Int, onOpen: (SearchCategory) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c -> SearchCategoryCard(c, Modifier.weight(1f)) { onOpen(c) } }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SearchCategoryCard(c: SearchCategory, modifier: Modifier, onClick: () -> Unit) {
    // Its colour only once known (never a flash of Kalena's pink first: final review, 17-nov).
    val colours = com.rubengb.kalena.ui.theme.rememberKnownArtworkColors(c.art)
    // A deep tone of the picture's colour, so white text always reads (never a light card).
    val bg by androidx.compose.animation.animateColorAsState(colours?.vibrant?.let(::deepTone) ?: MaterialTheme.colorScheme.surfaceContainerHigh, label = "category")
    Box(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick),
    ) {
        Artwork(
            c.art, contentDescription = null, size = ArtSize.SMALL, shape = com.rubengb.kalena.ui.theme.KalenaShapes.art,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 0.dp).size(52.dp)
                .graphicsLayer { rotationZ = 18f; translationX = 10.dp.toPx(); translationY = 8.dp.toPx() },
        )
        Text(
            // Two lines if it needs them (never cut with «…»: «Añadido recientemente» was, on a phone).
            c.title, color = onCard(bg), maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight(600), lineHeight = 16.sp),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 48.dp, bottom = 7.dp),
        )
    }
}

/** The colour's own hue, deep (value 0.40, saturation at most 0.75): white reads on it, light covers too (brief 4.6). */
internal fun deepTone(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
    hsv[1] = hsv[1].coerceAtMost(0.75f)
    hsv[2] = 0.40f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
