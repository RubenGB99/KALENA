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
    // Option B of Jorge (1-ene, `docs/bocetos/biblioteca-disposicion.html`): a bento. Álbumes big with Canciones and
    // Descargadas as two squares beside it; Artistas and Playlists as wide strips; then Todo as a row.
    Column(modifier.fillMaxWidth().padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val albums = LibrarySpot.ALBUMS in spots
        val songsOn = LibrarySpot.SONGS in spots
        val downOn = LibrarySpot.DOWNLOADED in spots
        val top = scaledHeight(236.dp)
        val strip = scaledHeight(118.dp)
        // Jorge, 1-ene, option 4: Canciones and Descargadas' icon follow Playlists' colour (the first playlist's cover),
        // a little towards violet and a little towards pink, so the three go together and change together.
        // Galaxy's colours (2-ene): one accent for the app, from the song that sounds; Canciones a colour card only in
        // «Un solo tono» (in «Sobrio» the colour card of the screen is Playlists).
        val tone = com.rubengb.kalena.ui.theme.galaxyAccent()
        val songsTint = shifted(tone, hue = -12f, lighter = 0.0f)
        val downTint = shifted(tone, hue = 12f, lighter = 0.2f)
        val songsKind = if (com.rubengb.kalena.ui.theme.galaxyColorsNow == com.rubengb.kalena.data.settings.GalaxyColors.TONO) Kind.COLOUR else Kind.GLASS
        if (albums || songsOn || downOn) Row(
            Modifier.fillMaxWidth().then(if (fill) Modifier.weight(1.3f).heightIn(min = top) else Modifier.height(top)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (albums) AlbumsWidget(overview, Modifier.weight(1.6f).fillMaxHeight(), rows = 2) { onSpot(LibrarySpot.ALBUMS) }
            if (songsOn || downOn) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (songsOn) SquareWidget(Icons.Rounded.MusicNote, songsTint, "Canciones", overview?.songCount?.let { "%,d".format(it).replace(',', '.') } ?: " ", songsKind, Modifier.weight(1f)) { onSpot(LibrarySpot.SONGS) }
                if (downOn) SquareWidget(Icons.Rounded.DownloadDone, downTint, "Descargadas", if (downloaded == 0) "Nada" else "%,d".format(downloaded).replace(',', '.'), Kind.GLASS, Modifier.weight(1f)) { onSpot(LibrarySpot.DOWNLOADED) }
            }
        }
        val stripMod = Modifier.fillMaxWidth().then(if (fill) Modifier.weight(0.62f).heightIn(min = strip) else Modifier.height(strip))
        if (LibrarySpot.ARTISTS in spots) ArtistsWidget(overview, stripMod) { onSpot(LibrarySpot.ARTISTS) }
        if (LibrarySpot.PLAYLISTS in spots) PlaylistsWidget(playlists, stripMod) { onSpot(LibrarySpot.PLAYLISTS) }
        if (allRow && LibrarySpot.ALL in spots) RowWidget(Icons.AutoMirrored.Rounded.ViewList, tone, "Todo", "Playlists, artistas y álbumes", kind = Kind.DARK) { onSpot(LibrarySpot.ALL) }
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

/** A section as a square (Canciones, Descargadas): its icon at the top, its name and how many at the bottom. */
@Composable
private fun SquareWidget(icon: ImageVector, tint: Color, title: String, sub: String, kind: Kind, modifier: Modifier, onClick: () -> Unit) {
    val light = kind == Kind.COLOUR
    Column(
        modifier.fillMaxWidth().then(
            when (kind) {
                Kind.GLASS -> Modifier.oneUiGlass(Widget)
                Kind.DARK -> Modifier.clip(Widget).background(OneUi.card)
                Kind.COLOUR -> Modifier.clip(Widget).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                    androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.6f), androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.35f))))
            },
        ).clip(Widget).open(title.lowercase(), onClick).padding(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.weight(1f))
        WidgetTitle(title, sub, light)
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

/** «Álbumes»: the newest covers in a mosaic, two across and [rows] down. */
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

/** «Artistas» as a strip: «Artistas · N» and up to five faces in a row, as big as the strip lets them be. */
@Composable
private fun ArtistsWidget(overview: LibraryRepository.LibraryOverview?, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.oneUiGlass(Widget).clip(Widget).open("artistas", onClick).padding(12.dp)) {
        StripTitle("Artistas", overview?.artistCount?.let { "%,d".format(it).replace(',', '.') }, light = false)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** «Playlists» as a strip: «Playlists · N», the first three covers and «Ver todas». */
@Composable
private fun PlaylistsWidget(playlists: List<Playlist>?, modifier: Modifier, onClick: () -> Unit) {
    // A «colour» card in the tone of the first playlist (the balance of 31-dic: dark, glass, colour).
    Column(modifier.oneUiTone(playlists?.firstOrNull()?.artwork, Widget, hero = true).open("playlists", onClick).padding(12.dp)) {
        StripTitle("Playlists", playlists?.size?.toString(), light = true)
        Spacer(Modifier.height(8.dp))
        val list = playlists.orEmpty()
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until 4) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val p = list.getOrNull(i)
                val cell = Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true)
                // «Ver todas» right after the covers (with one or two playlists, no holes between).
                if (i < 3 && p != null) Artwork(p.artwork, localPath = p.localCoverPath, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp), modifier = cell)
                else if (i == minOf(list.size, 3) && list.isNotEmpty()) Box(cell.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Text("Ver todas", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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

