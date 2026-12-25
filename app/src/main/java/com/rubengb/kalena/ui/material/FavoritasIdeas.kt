package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/** PROPOSAL (25-dic, pictures only): three covers for «Favoritas» with the new playlist page. Not in any version. */
@Composable
fun FavoritasIdea(which: Int, covers: List<ArtworkRef>, modifier: Modifier) = CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
    val sharp = RoundedCornerShape(0.dp)
    when (which) {
        // 1: its purple and pink with the heart, as today, from edge to edge.
        0 -> FavoritesArt(modifier)
        // 2: the covers of your own favourites.
        1 -> Column(modifier.clipToBounds()) {
            covers.take(9).chunked(3).forEach { row -> Row(Modifier.weight(1f)) { row.forEach { Artwork(it, null, Modifier.weight(1f).fillMaxHeight(), size = ArtSize.MEDIUM, shape = sharp) } } }
        }
        // 3: the last favourite's cover, out of focus, with a big white heart.
        else -> Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
            Artwork(covers.first(), null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.25f; scaleY = 1.25f }.blur(28.dp), size = ArtSize.LARGE, shape = sharp)
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.18f)))
            MSym("favorite", size = 132.dp, fill = true, tint = Color.White)
        }
    }
}
