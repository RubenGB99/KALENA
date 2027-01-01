package com.rubengb.kalena.ui.library

import com.rubengb.kalena.ui.material.popIn
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.foundation.background
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import com.rubengb.kalena.ui.components.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.settings.GridSpacing
import com.rubengb.kalena.data.settings.ViewConfig
import com.rubengb.kalena.data.settings.ViewMode
import com.rubengb.kalena.data.settings.ViewSection
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass

/** What any library item (album, artist, playlist) needs to be drawn in every view mode. */
data class LibItem(
    val title: String,
    val subtitle: String?,
    val artwork: ArtworkRef?,
    val placeholder: ImageVector,
    val onClick: () -> Unit,
    val localPath: String? = null,
    /** Artists: the photo is naturally round in list modes. */
    val round: Boolean = false,
    val offline: Boolean = false,
    val onLongClick: (() -> Unit)? = null,
    /** Playlists: Kalena's mark over the cover. */
    val mark: com.rubengb.kalena.ui.components.CoverMark? = null,
    /** Artists: initials shown when there is no photo. */
    val monogram: String? = null,
    /** Albums grid: an animated cover moves (only in the grid modes). */
    val animate: Boolean = false,
    /** …but stands still while the grid scrolls. */
    val paused: Boolean = false,
    /** Albums: the name in Kalena's own font (Rubén's note of 19-oct, point 4). */
    val titleFont: Boolean = false,
    /** Material's «Favoritas»: its own drawing instead of a cover (3.14.5). */
    val art: (@Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit)? = null,
    /** Albums: with no picture, one of its songs' is looked for by this id (Jorge, 1-ene). */
    val albumId: String? = null,
)

/** [style] for [LibItem.title]: Kalena's own font for albums. */
fun LibItem.titleStyle(style: androidx.compose.ui.text.TextStyle): androidx.compose.ui.text.TextStyle =
    if (titleFont) com.rubengb.kalena.ui.theme.headerStyle(style, title) else style

fun gridCells(config: ViewConfig): GridCells {
    if (!config.mode.isGrid) return GridCells.Fixed(1)
    if (config.columns > 0) return GridCells.Fixed(config.columns)
    return GridCells.Adaptive(gridMinWidth(config.mode))
}

/** The narrowest a tile of [mode] gets in an automatic grid (also Material's Biblioteca). */
fun gridMinWidth(mode: ViewMode): Dp = when (mode) {
    ViewMode.GRID -> 150.dp
    ViewMode.GRID_ROUND -> 118.dp
    ViewMode.GRID_CARDS -> 160.dp
    ViewMode.GRID_IMAGES -> 110.dp
    ViewMode.GRID_WIDE, ViewMode.GRID_WIDE_ROUND -> 280.dp
    ViewMode.OVERLAY_WIDE -> 300.dp
    else -> 400.dp
}

/** Padding / spacing of the grid that hosts a section in [config]. */
data class GridMetrics(val horizontal: Dp, val spacing: Dp, val rowSpacing: Dp)

fun gridMetrics(config: ViewConfig): GridMetrics =
    if (config.mode.isGrid) GridMetrics(20.dp, config.spacing.dp.dp, (config.spacing.dp + 6).dp)
    else GridMetrics(0.dp, 0.dp, 0.dp)

@Composable
fun LibItemView(itemIn: LibItem, mode: ViewMode, modifier: Modifier = Modifier) {
    val item = if (itemIn.artwork == null && itemIn.albumId != null) itemIn.copy(artwork = com.rubengb.kalena.ui.components.rememberAlbumArtwork(itemIn.albumId, null)) else itemIn
    val colors = Sonora.colors
    val clickable = Modifier
        .combinedClickable(role = Role.Button, onClick = item.onClick, onLongClick = item.onLongClick)
    val artShape = if (item.round && !Sonora.visual.galaxyNew) CircleShape else KalenaShapes.art
    // Playlists (the items with Kalena's mark) follow «Nombre de las playlists» in the views with
    // text under the cover; when the name is not written there, TalkBack still reads it.
    // Galaxy (Jorge's list of 24-oct, G8): its own wide overlay cards for playlists.
    val galaxy = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.settings.settings
        .collectAsState().value.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY
    val names = Sonora.visual.playlistNames
    val titleBelow = item.mark == null || names.nameBelow
    val countBelow = item.mark == null || names.countBelow
    val spokenTitle = if (titleBelow) Modifier else Modifier.semantics { contentDescription = item.title }
    @Composable
    fun Art(m: Modifier, shape: androidx.compose.ui.graphics.Shape, size: ArtSize = ArtSize.MEDIUM, mark: com.rubengb.kalena.ui.components.CoverMark? = item.mark) {
        if (item.art != null) item.art.invoke(m, shape)
        else Artwork(
            item.artwork, contentDescription = null, modifier = m, size = size, shape = shape, localPath = item.localPath,
            placeholderIcon = item.placeholder, mark = mark, monogram = item.monogram,
            animate = item.animate && mode.isGrid, paused = item.paused,
        )
    }
    // Material has no glass (Jorge, 17-nov: «en Material no tiene que haber cristal»): the cards of
    // these views are solid, in their cover's colour, as Material's own album cards.
    val material = Sonora.visual.material
    val tint = if (material && (mode == ViewMode.GRID_CARDS || mode == ViewMode.GRID_WIDE || mode == ViewMode.GRID_WIDE_ROUND))
        com.rubengb.kalena.ui.material.rememberCardTint(item.artwork, item.localPath, 0.70f) else null
    // (Material: the whole card travels with its cover when its page opens or goes back, 3.3.3.)
    val card: Modifier = if (tint != null) com.rubengb.kalena.ui.navigation.cardShellOrNot().clip(KalenaShapes.tile).background(tint) else Modifier.glass(KalenaShapes.tile)
    val cardText = if (tint != null) com.rubengb.kalena.ui.material.onCard(tint) else colors.textPrimary
    val cardText2 = if (tint != null) com.rubengb.kalena.ui.material.onCard(tint, variant = true) else colors.textSecondary
    @Composable
    fun OfflineMark() {
        if (item.offline) Icon(Icons.Rounded.DownloadDone, contentDescription = "Disponible sin conexión", tint = cardText2, modifier = Modifier.size(14.dp))
    }
    when (mode) {
        ViewMode.LIST, ViewMode.COMPACT_LIST -> {
            val compact = mode == ViewMode.COMPACT_LIST
            Row(
                modifier.fillMaxWidth().then(clickable).padding(horizontal = 20.dp, vertical = if (compact) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Art(Modifier.size(if (compact) 40.dp else 58.dp), artShape, ArtSize.SMALL, mark = item.mark?.copy(outline = false))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = item.titleStyle(if (compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    item.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                OfflineMark()
            }
        }
        ViewMode.TEXT -> Row(
            modifier.fillMaxWidth().then(clickable).padding(horizontal = 20.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(item.title, style = item.titleStyle(MaterialTheme.typography.bodyLarge), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                item.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            OfflineMark()
        }
        ViewMode.GRID, ViewMode.GRID_ROUND -> {
            // Galaxy: artists' photos square (Jorge, 29-dic).
            val round = mode == ViewMode.GRID_ROUND && !Sonora.visual.galaxyNew
            Column(
                modifier.fillMaxWidth().then(clickable).semantics(mergeDescendants = true) {}.then(spokenTitle),
                horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Art(Modifier.fillMaxWidth().aspectRatio(1f), if (round) CircleShape else KalenaShapes.art)
                // Round covers show only the name under them; the count only when the name is not there.
                val subtitle = item.subtitle?.takeIf { countBelow && (!round || !titleBelow) }
                if (titleBelow || subtitle != null || item.offline) Spacer(Modifier.height(8.dp))
                // Square covers: names that do not fit move in a loop, title and line under it together (Jorge, 31-dic).
                com.rubengb.kalena.ui.components.SyncedLines(item.title) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (titleBelow && !round) {
                        GridLine(item.title, item.titleStyle(MaterialTheme.typography.titleSmall), colors.textPrimary, Modifier.weight(1f, fill = false))
                        if (item.offline) Spacer(Modifier.width(4.dp))
                    } else if (titleBelow) {
                        Text(
                            item.title,
                            style = item.titleStyle(MaterialTheme.typography.titleSmall),
                            color = colors.textPrimary,
                            maxLines = if (round) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = if (round) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.offline) Spacer(Modifier.width(4.dp))
                    }
                    OfflineMark()
                }
                subtitle?.let { GridLine(it, MaterialTheme.typography.bodySmall, colors.textSecondary) }
                }
            }
        }
        ViewMode.GRID_CARDS -> {
            Column(
                modifier.fillMaxWidth().then(card).then(clickable).padding(10.dp).semantics(mergeDescendants = true) {}.then(spokenTitle),
            ) {
                Art(Modifier.fillMaxWidth().aspectRatio(1f), if (item.round && !Sonora.visual.galaxyNew) CircleShape else KalenaShapes.art)
                if (titleBelow || countBelow || item.offline) Spacer(Modifier.height(8.dp))
                com.rubengb.kalena.ui.components.SyncedLines(item.title) {
                if (titleBelow) GridLine(item.title, item.titleStyle(MaterialTheme.typography.titleSmall), cardText)
                if (countBelow || item.offline) Row(verticalAlignment = Alignment.CenterVertically) {
                    GridLine(if (countBelow) item.subtitle.orEmpty() else "", MaterialTheme.typography.bodySmall, cardText2, Modifier.weight(1f))
                    OfflineMark()
                }
                }
            }
        }
        ViewMode.GRID_IMAGES -> Box(
            modifier.fillMaxWidth().aspectRatio(1f).clip(KalenaShapes.art).then(clickable)
                .semantics { contentDescription = item.title },
        ) {
            // No text under these covers: a playlist's name always goes on its cover.
            Art(Modifier.fillMaxSize(), KalenaShapes.art, mark = item.mark?.copy(alwaysName = true))
            if (item.offline) {
                Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(16.dp))
            }
        }
        ViewMode.GRID_WIDE, ViewMode.GRID_WIDE_ROUND -> Row(
            modifier.fillMaxWidth().then(card).then(clickable).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Art(Modifier.size(72.dp), if (mode == ViewMode.GRID_WIDE_ROUND && !Sonora.visual.galaxyNew) CircleShape else KalenaShapes.art, ArtSize.SMALL)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = item.titleStyle(MaterialTheme.typography.titleSmall), color = cardText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                item.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cardText2, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            OfflineMark()
        }
        ViewMode.OVERLAY_WIDE -> if (galaxy && item.mark != null) GalaxyOverlayWide(item, countBelow, clickable, modifier) { m, mark -> Art(m, KalenaShapes.art, mark = mark) } else androidx.compose.foundation.layout.BoxWithConstraints(
            modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(KalenaShapes.art).then(clickable)
                .semantics(mergeDescendants = true) {},
        ) {
            val cardW = maxWidth
            // The name is already written over the picture here: only the logo.
            Art(Modifier.fillMaxSize(), KalenaShapes.art, mark = item.mark?.copy(title = null))
            // Style Material: the shade for the name stays inside Kalena's frame, which keeps one
            // colour all round (Jorge, 10-nov: «que no tenga degradado»; the shade darkened its lower part).
            val framed = com.rubengb.kalena.ui.theme.Sonora.visual.material && item.mark != null
            Box(
                Modifier.fillMaxSize()
                    .then(if (framed) Modifier.padding(3.dp).clip(KalenaShapes.art) else Modifier)
                    .background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                // A playlist's name the size of Galaxy's wide card (7,5 % of the card, 22 to 32): Jorge,
                // 18-nov, «estandarizar el tamaño de los textos».
                Text(item.title, style = if (item.mark != null) com.rubengb.kalena.ui.theme.overCoverStyle(MaterialTheme.typography.titleMedium).let { if (material) it.copy(fontSize = (cardW.value * 0.075f).coerceIn(22f, 32f).sp, lineHeight = 1.12.em) else it } else item.titleStyle(MaterialTheme.typography.titleMedium), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // The view's own text is the name on the cover; the setting only decides the count.
                item.subtitle?.takeIf { countBelow }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (item.offline) {
                Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(18.dp))
            }
        }
    }
}

/**
 * Galaxy (Jorge's list of 24-oct, G8), «Superposición apaisada» of playlists: the name on the
 * cover about twice as big as before (in proportion to the card, as the big view), with room to
 * the edge and the outline; a long name goes on two lines before getting smaller. A soft dark
 * shade at the bottom so it reads on light covers. The song count never goes over the cover: it
 * is written under the card (when «Nombre de las playlists» shows it).
 */
@Composable
private fun GalaxyOverlayWide(
    item: LibItem,
    countBelow: Boolean,
    clickable: Modifier,
    modifier: Modifier,
    art: @Composable (Modifier, com.rubengb.kalena.ui.components.CoverMark?) -> Unit,
) {
    Column(modifier.fillMaxWidth().then(clickable).semantics(mergeDescendants = true) {}) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(KalenaShapes.art),
        ) {
            val w = maxWidth
            val inset = (w * 0.065f).coerceIn(10.dp, 18.dp)
            // The name is written here: the mark keeps only the logo (and the outline).
            art(Modifier.fillMaxSize(), item.mark?.copy(title = null))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
            Text(
                item.title,
                style = com.rubengb.kalena.ui.theme.overCoverStyle(MaterialTheme.typography.titleMedium).copy(
                    fontSize = (w.value * 0.075f).coerceIn(22f, 32f).sp,
                    lineHeight = 1.12.em,
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(0f, 1f), 6f),
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = inset, end = inset, bottom = inset),
            )
            if (item.offline) {
                Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(10.dp).size(18.dp))
            }
        }
        item.subtitle?.takeIf { countBelow }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

/** Bottom sheet to choose the view mode, columns and spacing of one section. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ViewOptionsSheet(section: ViewSection, config: ViewConfig, onChange: (ViewConfig) -> Unit, onDismiss: () -> Unit) {
    if (Sonora.visual.material) {
        MaterialViewOptionsSheet(section, config, onChange, onDismiss)
        return
    }
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = Sonora.colors.accent.copy(alpha = 0.22f),
        selectedLabelColor = Sonora.colors.textPrimary,
        labelColor = Sonora.colors.textSecondary,
    )
    com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, com.rubengb.kalena.ui.components.SheetHeader.Plain(androidx.compose.material.icons.Icons.Rounded.GridView, "Visualización", section.label)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            if (!com.rubengb.kalena.ui.components.LocalSheetTinted.current) {
                Text("Visualización · ${section.label}", style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary)
                Spacer(Modifier.height(14.dp))
            }
            // Galaxy (Jorge, 29-dic: «esta sección quítala y deja como establecida la que está seleccionada, lo
            // mismo en Álbumes y Artistas»): no «Modo» for those three, each keeps the one chosen.
            val fixedMode = Sonora.visual.galaxyNew && section in setOf(ViewSection.PLAYLISTS, ViewSection.ALBUMS, ViewSection.ARTISTS)
            if (!fixedMode) {
            Text("Modo", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                section.modes.forEach { mode ->
                    FilterChip(
                        selected = config.mode == mode,
                        onClick = { onChange(section.sanitize(config.copy(mode = mode))) },
                        label = { Text(mode.label) },
                        colors = chipColors,
                    )
                }
            }
            }
            if (section == ViewSection.PLAYLISTS) {
                // The order of the list of playlists, the same on every device (kept in Jellyfin).
                val store = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.playlistOrder
                val order by store.order.collectAsState()
                Spacer(Modifier.height(14.dp))
                Text("Orden", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.rubengb.kalena.data.repository.PlaylistSort.entries.forEach { sort ->
                        FilterChip(
                            selected = order.sort == sort,
                            onClick = { store.setSort(sort) },
                            label = { Text(sort.label) },
                            colors = chipColors,
                        )
                    }
                }
                if (order.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM) {
                    Text(
                        "Mantén pulsada una playlist y arrástrala a su sitio. Las nuevas se colocan al final.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                    )
                }
            }
            if (config.mode.isGrid) {
                Spacer(Modifier.height(14.dp))
                Text("Columnas", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (0..config.mode.maxColumns).forEach { n ->
                        FilterChip(
                            selected = config.columns == n,
                            onClick = { onChange(config.copy(columns = n)) },
                            label = { Text(if (n == 0) "Automático" else n.toString()) },
                            colors = chipColors,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Espaciado", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GridSpacing.entries.forEach { sp ->
                        FilterChip(
                            selected = config.spacing == sp,
                            onClick = { onChange(config.copy(spacing = sp)) },
                            label = { Text(sp.label) },
                            colors = chipColors,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Se guarda solo para ${section.label.lowercase()}.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textTertiary,
            )
        }
    }
}

/**
 * Material 3 Expressive (Rubén, 17-dic, «feas y sosas… más intuitivas»; «animaciones con sentido y
 * oficiales de Material 3»): Material's own toggle buttons, which change shape when chosen and
 * under the finger; the columns and the spacing as connected button groups.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialViewOptionsSheet(section: ViewSection, config: ViewConfig, onChange: (ViewConfig) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    @Composable
    fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = scheme.primary, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 4.dp))
    @Composable
    fun <T> Connected(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween)) {
            options.forEachIndexed { i, o ->
                androidx.compose.material3.ToggleButton(
                    checked = o == selected,
                    onCheckedChange = { onPick(o) },
                    shapes = when (i) {
                        0 -> androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    // A longer word («Auto», «Compacto») gets the room it needs.
                    modifier = Modifier.weight(if (label(o).length > 2) 1.8f else 1f).semantics { role = androidx.compose.ui.semantics.Role.RadioButton },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                ) { Text(label(o), maxLines = 1, softWrap = false) }
            }
        }
    }
    com.rubengb.kalena.ui.material.MaterialSheet(onDismiss) { _ ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.popIn().size(52.dp).clip(com.rubengb.kalena.ui.material.CookieShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                com.rubengb.kalena.ui.material.MSym("grid_view", tint = scheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Visualización", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
                Text(section.label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Label("Modo")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                section.modes.forEach { mode ->
                    androidx.compose.material3.ToggleButton(
                        checked = config.mode == mode,
                        onCheckedChange = { onChange(section.sanitize(config.copy(mode = mode))) },
                        modifier = Modifier.semantics { role = androidx.compose.ui.semantics.Role.RadioButton },
                    ) { Text(mode.label) }
                }
            }
            if (section == ViewSection.PLAYLISTS) {
                val store = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.playlistOrder
                val order by store.order.collectAsState()
                Label("Orden")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    com.rubengb.kalena.data.repository.PlaylistSort.entries.forEach { sort ->
                        androidx.compose.material3.ToggleButton(
                            checked = order.sort == sort, onCheckedChange = { store.setSort(sort) },
                            modifier = Modifier.semantics { role = androidx.compose.ui.semantics.Role.RadioButton },
                        ) { Text(sort.label) }
                    }
                }
                com.rubengb.kalena.ui.material.GrowIn(order.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM) {
                    com.rubengb.kalena.ui.material.MaterialDialogNote("Mantén pulsada una playlist y arrástrala a su sitio. Las nuevas se colocan al final.", Modifier.padding(top = 8.dp))
                }
            }
            com.rubengb.kalena.ui.material.GrowIn(config.mode.isGrid) {
                Column {
                    Label("Columnas")
                    Connected((0..config.mode.maxColumns).toList(), config.columns, { if (it == 0) "Auto" else it.toString() }) { n -> onChange(config.copy(columns = n)) }
                    Label("Espaciado")
                    Connected(GridSpacing.entries, config.spacing, { it.label }) { sp -> onChange(config.copy(spacing = sp)) }
                }
            }
            Text(
                "Se guarda solo para ${section.label.lowercase()}.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp, bottom = 16.dp, start = 4.dp),
            )
        }
    }
}

/** A name under a cover: in Galaxy it moves in a loop when it does not fit (Jorge, 31-dic); elsewhere «…», as it was. */
@Composable
private fun GridLine(text: String, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    if (Sonora.visual.galaxyNew) com.rubengb.kalena.ui.components.LoopText(text, style, color, modifier)
    else Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
