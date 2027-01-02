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
import androidx.compose.ui.graphics.toArgb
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
    // 3.24.0 (Jorge, 2-ene, `docs/bocetos/galaxy-oneui-panel.html`): One UI's black. Canciones and Descargadas as
    // short pills (as the quick panel's Wi-Fi and Bluetooth) with Álbumes beside them; Artistas, round faces with no
    // card; Playlists, the card that leads, with the aurora inside and its covers big; then Todo as a row.
    Column(modifier.fillMaxWidth().padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val albums = LibrarySpot.ALBUMS in spots
        val songsOn = LibrarySpot.SONGS in spots
        val downOn = LibrarySpot.DOWNLOADED in spots
        val pill = scaledHeight(64.dp)
        val accent = Sonora.colors.accent
        if (albums || songsOn || downOn) Row(Modifier.fillMaxWidth().height(if ((songsOn && downOn) || albums) pill * 2 + 12.dp else pill), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (songsOn || downOn) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                if (songsOn) PillWidget(Icons.Rounded.MusicNote, accent, filled = true, "Canciones", overview?.songCount?.let { "%,d".format(it).replace(',', '.') } ?: " ", glass = false, Modifier.height(pill)) { onSpot(LibrarySpot.SONGS) }
                if (downOn) PillWidget(Icons.Rounded.DownloadDone, accent, filled = false, "Descargadas", if (downloaded == 0) "Nada" else "%,d".format(downloaded).replace(',', '.'), glass = true, Modifier.height(pill)) { onSpot(LibrarySpot.DOWNLOADED) }
            }
            if (albums) AlbumsWidget(overview, Modifier.weight(1.1f).fillMaxHeight()) { onSpot(LibrarySpot.ALBUMS) }
        }
        if (LibrarySpot.ARTISTS in spots) ArtistsWidget(overview, Modifier.fillMaxWidth()) { onSpot(LibrarySpot.ARTISTS) }
        if (LibrarySpot.PLAYLISTS in spots) PlaylistsWidget(playlists, Modifier.fillMaxWidth().then(if (fill) Modifier.weight(1f, fill = false) else Modifier)) { onSpot(LibrarySpot.PLAYLISTS) }
        if (allRow && LibrarySpot.ALL in spots) RowWidget(Icons.AutoMirrored.Rounded.ViewList, accent, "Todo", "Playlists, artistas y álbumes", kind = Kind.DARK) { onSpot(LibrarySpot.ALL) }
    }
}

/**
 * A section as a pill of One UI's quick panel (Wi-Fi, Bluetooth): a round icon at the start, its name and how many;
 * grey or glass. The icon filled with the accent ([filled]) or in the accent on a soft round.
 */
@Composable
private fun PillWidget(icon: ImageVector, accent: Color, filled: Boolean, title: String, sub: String, glass: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth().then(if (glass) Modifier.oneUiGlass(pill, radius = 40.dp) else Modifier.clip(pill).background(OneUi.card))
            .clip(pill).open(title.lowercase(), onClick).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.fillMaxHeight().padding(vertical = 6.dp).aspectRatio(1f, matchHeightConstraintsFirst = true), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(if (filled) accent else accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = if (filled) Color.White else accent, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) { WidgetTitle(title, sub) }
    }
}

/** [c] turned [hue] degrees round the colour wheel and brought [lighter] towards white (a tone of the same family). */
internal fun shifted(c: Color, hue: Float, lighter: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[0] = (hsv[0] + hue + 360f) % 360f
    hsv[1] = hsv[1].coerceAtLeast(0.45f)
    hsv[2] = hsv[2].coerceIn(0.55f, 0.9f)
    return androidx.compose.ui.graphics.lerp(Color(android.graphics.Color.HSVToColor(hsv)), Color.White, lighter)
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

/** «Álbumes»: the newest six covers, three by two, in One UI's grey. */
@Composable
private fun AlbumsWidget(overview: LibraryRepository.LibraryOverview?, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(Widget).background(OneUi.card).open("álbumes", onClick).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(overview?.albumCount?.let { "Álbumes · ${"%,d".format(it).replace(',', '.')}" } ?: "Álbumes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        val covers = overview?.albums.orEmpty()
        // Square covers as big as both the width and the height let them be (never squeezed).
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val cell = minOf((maxWidth - 10.dp) / 3, (maxHeight - 5.dp) / 2).coerceAtLeast(0.dp)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (r in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (c in 0 until 3) {
                    val a = covers.getOrNull(r * 3 + c)
                    Box(Modifier.size(cell).clip(RoundedCornerShape(9.dp)).background(OneUi.tile)) {
                        if (a != null) Artwork(com.rubengb.kalena.ui.components.rememberAlbumArtwork(a.id, a.artwork), contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
        }
}

/** «Artistas»: «Artistas · N» and up to five round faces, with no card (Jorge, 2-ene). */
@Composable
private fun ArtistsWidget(overview: LibraryRepository.LibraryOverview?, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(Widget).open("artistas", onClick).padding(horizontal = 4.dp, vertical = 4.dp)) {
        StripTitle("Artistas", overview?.artistCount?.let { "%,d".format(it).replace(',', '.') }, light = false)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(scaledHeight(64.dp).coerceAtMost(76.dp)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until 5) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                overview?.artists?.getOrNull(i)?.let { a ->
                    val d = minOf(maxWidth, maxHeight)
                    Artwork(a.artwork, contentDescription = null, size = if (d > 100.dp) ArtSize.MEDIUM else ArtSize.SMALL, shape = CircleShape, monogram = a.name,
                        modifier = Modifier.size(d).clip(CircleShape).background(OneUi.page))
                }
            }
        }
    }
}

/** A strip's title: its name and how many on one line («Artistas · 299»). */
@Composable
private fun StripTitle(title: String, n: String?, light: Boolean) {
    Text(if (n == null) title else "$title · $n", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
        color = if (light) Color.White else Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** «Playlists»: the card that leads Biblioteca (Jorge, 2-ene), the aurora inside; three covers and «Ver todas», two by two. */
@Composable
private fun PlaylistsWidget(playlists: List<Playlist>?, modifier: Modifier, onClick: () -> Unit) {
    com.rubengb.kalena.ui.home.OneUiAuroraCard(playlists?.firstOrNull()?.artwork, modifier, Widget, localPath = playlists?.firstOrNull()?.localCoverPath) {
    Column(Modifier.fillMaxWidth().open("playlists", onClick).padding(12.dp)) {
        StripTitle("Playlists", playlists?.size?.toString(), light = true)
        Spacer(Modifier.height(10.dp))
        val list = playlists.orEmpty()
        // «Ver todas» right after the covers (with one or two playlists, no holes between).
        val cells = list.take(3).map { it as Playlist? } + listOf(null)
        // Square cells as big as the room lets them be (a tablet in landscape has less height than width).
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val rows = (cells.size + 1) / 2
        val byWidth = (maxWidth - 10.dp) / 2
        val side = if (maxHeight != androidx.compose.ui.unit.Dp.Infinity) minOf(byWidth, (maxHeight - 10.dp * (rows - 1)) / rows).coerceAtLeast(0.dp) else byWidth
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            cells.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { p ->
                        val cell = Modifier.size(side).clip(RoundedCornerShape(18.dp))
                        if (p != null) Artwork(p.artwork, localPath = p.localCoverPath, contentDescription = null, size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp), modifier = cell)
                        else if (list.isNotEmpty()) Box(cell.background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            Text("Ver todas", style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.size(side))
                }
            }
        }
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

