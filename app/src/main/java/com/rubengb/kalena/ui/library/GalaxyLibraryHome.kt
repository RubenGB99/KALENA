package com.rubengb.kalena.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.home.OneUi
import com.rubengb.kalena.ui.home.oneUiGlass
import com.rubengb.kalena.ui.home.oneUiTone
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/*
 * Galaxy's Biblioteca in widgets (Jorge, 30-dic, his mock-ups approved): the same sections as Material's, each a
 * widget of its own shape (the albums as a mosaic, the artists as faces, the playlists, the songs and what is
 * downloaded as rows); a touch opens that section's page, with its pills to go to the others.
 */

/** A section of Biblioteca a widget opens. */
internal enum class LibrarySpot(val label: String) { ALBUMS("Álbumes"), ARTISTS("Artistas"), PLAYLISTS("Playlists"), SONGS("Canciones"), DOWNLOADED("Descargadas"), ALL("Todo") }

private val Widget = RoundedCornerShape(26.dp)

/** What the widgets show, read once (kept for the next time Biblioteca opens). */
@Composable
internal fun rememberLibraryOverview(): LibraryRepository.LibraryOverview? {
    val library = LocalAppContainer.current.library
    var overview by remember { mutableStateOf(library.keptOverview()) }
    // What it showed last comes at once; read again when it is more than ten minutes old.
    LaunchedEffect(Unit) {
        if (overview == null) library.savedOverview()?.let { overview = it }
        runCatching { library.libraryOverview() }.getOrNull()?.let { overview = it }
    }
    return overview
}

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "${"%,d".format(n).replace(',', '.')} $many"

/**
 * The widgets: Álbumes (a mosaic) beside Artistas and Playlists one over the other; then Canciones, Descargadas
 * and (when [allRow]) Todo as rows. Only the sections that are on ([spots]).
 */
@Composable
internal fun GalaxyLibraryWidgets(
    overview: LibraryRepository.LibraryOverview?,
    playlists: List<Playlist>?,
    downloaded: Int,
    spots: Set<LibrarySpot>,
    allRow: Boolean,
    side: androidx.compose.ui.unit.Dp,
    onSpot: (LibrarySpot) -> Unit,
    /** Nothing under them (no pins, no «Todo»): they grow to fill the screen (Jorge, 31-dic, option A). */
    fill: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val albums = LibrarySpot.ALBUMS in spots
        val right = listOfNotNull(LibrarySpot.ARTISTS.takeIf { it in spots }, LibrarySpot.PLAYLISTS.takeIf { it in spots })
        val top = scaledHeight(236.dp)
        if (albums || right.isNotEmpty()) Row(
            Modifier.fillMaxWidth().then(if (fill) Modifier.weight(1f).heightIn(min = top) else Modifier.height(top)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (albums) AlbumsWidget(overview, Modifier.weight(1f).fillMaxHeight(), rows = if (fill) 4 else 3) { onSpot(LibrarySpot.ALBUMS) }
            if (right.isNotEmpty()) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                right.forEach { s ->
                    val m = Modifier.weight(1f).fillMaxWidth()
                    if (s == LibrarySpot.ARTISTS) ArtistsWidget(overview, m, grid = fill) { onSpot(s) } else PlaylistsWidget(playlists, m, grid = fill) { onSpot(s) }
                }
            }
        }
        if (LibrarySpot.SONGS in spots) RowWidget(Icons.Rounded.MusicNote, Color(0xFFFF5A6E), "Canciones", overview?.songCount?.let { count(it, "canción", "canciones") } ?: " ", kind = Kind.COLOUR) { onSpot(LibrarySpot.SONGS) }
        if (LibrarySpot.DOWNLOADED in spots) RowWidget(Icons.Rounded.DownloadDone, Color(0xFF3DBE5C), "Descargadas", if (downloaded == 0) "Nada descargado" else count(downloaded, "canción", "canciones"), kind = Kind.GLASS) { onSpot(LibrarySpot.DOWNLOADED) }
        if (allRow && LibrarySpot.ALL in spots) RowWidget(Icons.AutoMirrored.Rounded.ViewList, Color(0xFF8E6CFF), "Todo", "Playlists, artistas y álbumes", kind = Kind.DARK) { onSpot(LibrarySpot.ALL) }
    }
}

/** A widget's height grown with the system's text size (its two lines of title and count). */
@Composable
private fun scaledHeight(h: androidx.compose.ui.unit.Dp) = h * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

@Composable
private fun WidgetTitle(title: String, sub: String?, light: Boolean = false) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (light) Color.White else Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(sub ?: " ", style = MaterialTheme.typography.bodySmall, color = if (light) Color.White.copy(alpha = 0.75f) else Sonora.colors.textSecondary, maxLines = 1)
}

private fun Modifier.open(label: String, onClick: () -> Unit) =
    clickable(role = Role.Button, onClickLabel = "Abrir $label", onClick = onClick).semantics(mergeDescendants = true) {}

/** «Álbumes»: the newest six covers in a mosaic, two by three. */
@Composable
private fun AlbumsWidget(overview: LibraryRepository.LibraryOverview?, modifier: Modifier, rows: Int = 3, onClick: () -> Unit) {
    Column(modifier.clip(Widget).background(OneUi.card).open("álbumes", onClick).padding(12.dp)) {
        WidgetTitle("Álbumes", overview?.albumCount?.let { count(it, "álbum", "álbumes") })
        Spacer(Modifier.height(8.dp))
        val covers = overview?.albums.orEmpty()
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in 0 until rows) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until 2) {
                    val a = covers.getOrNull(r * 2 + c)
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(OneUi.tile)) {
                        if (a != null) Artwork(a.artwork, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

/** «Artistas»: their faces in a row, overlapping. */
@Composable
private fun ArtistsWidget(overview: LibraryRepository.LibraryOverview?, modifier: Modifier, grid: Boolean = false, onClick: () -> Unit) {
    Column(modifier.oneUiGlass(Widget).clip(Widget).open("artistas", onClick).padding(12.dp)) {
        WidgetTitle("Artistas", overview?.artistCount?.let { count(it, "artista", "artistas") })
        // Grown (no pins nor «Todo» under them; Jorge, 31-dic, option A): four big faces, two by two.
        if (grid) {
            Spacer(Modifier.height(8.dp))
            TwoByTwo(Modifier.weight(1f)) { i, cell ->
                overview?.artists?.getOrNull(i)?.let { a ->
                    androidx.compose.foundation.layout.BoxWithConstraints(cell, contentAlignment = Alignment.Center) {
                        Artwork(a.artwork, contentDescription = null, size = if (minOf(maxWidth, maxHeight) > 100.dp) ArtSize.MEDIUM else ArtSize.SMALL, shape = CircleShape, monogram = a.name,
                            modifier = Modifier.size(minOf(maxWidth, maxHeight)).clip(CircleShape).background(OneUi.page))
                    }
                }
            }
            return@Column
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.height(44.dp).fillMaxWidth()) {
            overview?.artists.orEmpty().take(4).forEachIndexed { i, a ->
                Artwork(
                    a.artwork, contentDescription = null, size = ArtSize.SMALL, shape = CircleShape, monogram = a.name,
                    modifier = Modifier.offset(x = 30.dp * i).size(44.dp).clip(CircleShape).background(OneUi.page),
                )
            }
        }
    }
}

/** «Playlists»: how many, and the first covers. */
@Composable
private fun PlaylistsWidget(playlists: List<Playlist>?, modifier: Modifier, grid: Boolean = false, onClick: () -> Unit) {
    // A «colour» card in the tone of the first playlist (the balance of 31-dic: dark, glass, colour).
    Column(modifier.oneUiTone(playlists?.firstOrNull()?.artwork, Widget).open("playlists", onClick).padding(12.dp)) {
        WidgetTitle("Playlists", playlists?.size?.let { count(it, "playlist", "playlists") }, light = true)
        // Grown: three big covers and «Ver todas», two by two (option A).
        if (grid) {
            Spacer(Modifier.height(8.dp))
            val list = playlists.orEmpty()
            TwoByTwo(Modifier.weight(1f)) { i, cell ->
                val p = list.getOrNull(i)
                // «Ver todas» right after the covers (with one or two playlists, no holes between).
                if (i < 3 && p != null) Artwork(p.artwork, localPath = p.localCoverPath, contentDescription = null, size = ArtSize.MEDIUM, shape = RoundedCornerShape(12.dp), modifier = cell)
                else if (i == minOf(list.size, 3) && list.isNotEmpty()) Box(cell.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Text("Ver todas", style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            return@Column
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            playlists.orEmpty().take(3).forEach { p ->
                Artwork(p.artwork, localPath = p.localCoverPath, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(44.dp))
            }
        }
    }
}

/** The four kinds of card of the balance (31-dic); the fourth, the bare aurora, has no card. */
private enum class Kind { DARK, GLASS, COLOUR }

/** A section as a row: its coloured icon, its name and how many, and «›». */
@Composable
private fun RowWidget(icon: ImageVector, tint: Color, title: String, sub: String, kind: Kind, onClick: () -> Unit) {
    val light = kind == Kind.COLOUR
    Row(
        Modifier.fillMaxWidth().then(
            when (kind) {
                Kind.GLASS -> Modifier.oneUiGlass(Widget)
                Kind.DARK -> Modifier.clip(Widget).background(OneUi.card)
                // Its colour: the tone of its icon, deepened so white reads on it.
                Kind.COLOUR -> Modifier.clip(Widget).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(
                    androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.6f), androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.35f))))
            },
        ).clip(Widget)
            .open(title.lowercase(), onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { WidgetTitle(title, sub, light) }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = if (light) Color.White.copy(alpha = 0.75f) else Sonora.colors.textSecondary)
    }
}

/** Four cells, two by two, filling [modifier]; [cell] draws the i-th in the modifier it is given. */
@Composable
private fun TwoByTwo(modifier: Modifier, cell: @Composable (Int, Modifier) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0 until 2) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0 until 2) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { cell(r * 2 + c, Modifier.fillMaxSize()) }
        }
    }
}
