package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/**
 * PROPUESTA (22-dic, Rubén: «quiero otro contenido en Buscar, no me convence el actual»). Solo para
 * las capturas de esta rama: tres contenidos distintos para Buscar antes de escribir. Nada de esto se
 * fusiona hasta que elija.
 */
object SearchProposal {
    @Volatile var variant = 0
    var topArtists: List<Artist> = emptyList()
    var rareArtists: List<Artist> = emptyList()
    var forgotten: List<Album> = emptyList()
    var unheard: List<Song> = emptyList()
    var added: List<Album> = emptyList()
}

@Composable
fun SearchProposalContent(variant: Int, tablet: Boolean) {
    val d = SearchProposal
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (variant) {
            // 1 · Tus artistas: los que más escuchas, a un toque; y los que casi nunca suenan.
            1 -> {
                ExploreHead("Tus artistas")
                val cols = if (tablet) 6 else 3
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    d.topArtists.take(cols * 2).chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { a -> ArtistBubble(a, Modifier.weight(1f)) }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                ExploreHead("Apenas los escuchas")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(d.rareArtists, key = { "r" + it.id }) { a -> ArtistBubble(a, Modifier.width(96.dp)) }
                }
            }
            // 2 · Para redescubrir: lo olvidado, lo que nunca ha sonado y lo último que ha llegado.
            2 -> {
                ExploreHead("Para redescubrir")
                AlbumsRow(d.forgotten)
                ExploreHead("Sin estrenar")
                Column(Modifier.padding(horizontal = 12.dp)) {
                    d.unheard.take(4).forEach { s -> MaterialSongRow(s, s.artistLine, current = false, onPlay = {}) }
                }
                ExploreHead("Añadido recientemente")
                AlbumsRow(d.added)
            }
            // 3 · Directo: cuatro accesos grandes y nada más (lo demás ya está en Inicio).
            3 -> {
                ExploreHead("Ir a")
                val scheme = MaterialTheme.colorScheme
                val tiles = listOf(
                    Triple(Icons.Rounded.Favorite, "Tus favoritos", scheme.primaryContainer to scheme.onPrimaryContainer),
                    Triple(Icons.Rounded.NewReleases, "Añadido recientemente", scheme.secondaryContainer to scheme.onSecondaryContainer),
                    Triple(Icons.Rounded.QueueMusic, "Tus playlists", scheme.tertiaryContainer to scheme.onTertiaryContainer),
                    Triple(Icons.Rounded.GraphicEq, "Identificar canción", scheme.surfaceContainerHighest to scheme.onSurface),
                )
                val cols = if (tablet) 4 else 2
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tiles.chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (icon, label, colors) -> Tile(icon, label, colors.first, colors.second, Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistBubble(a: Artist, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable { }, horizontalAlignment = Alignment.CenterHorizontally) {
        Artwork(a.artwork, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = CircleShape,
            placeholderIcon = Icons.Rounded.Person, monogram = a.name)
        Text(a.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun AlbumsRow(albums: List<Album>) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(albums, key = { "al" + it.id }) { a -> MaterialAlbumCard(a.title, a.artistLine.ifBlank { null }, a.artwork) {} }
    }
}

@Composable
private fun Tile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, fg: Color, modifier: Modifier) {
    Column(modifier.height(120.dp).clip(RoundedCornerShape(20.dp)).background(bg).clickable { }.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(28.dp))
        Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = fg, maxLines = 2)
    }
}
