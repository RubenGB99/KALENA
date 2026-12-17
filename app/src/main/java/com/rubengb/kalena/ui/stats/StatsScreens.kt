package com.rubengb.kalena.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.recap.ListeningStats
import com.rubengb.kalena.data.recap.StatsPeriod
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/**
 * «Estadísticas de escucha» (3.1.0, Rubén, 10-nov: «algo así como las estadísticas de escucha de
 * Spotify pero con diseños de Material y Galaxy»): the pages are laid out once here, after
 * Spotify's (a summary of cards that open their lists, the earlier periods below), and each style
 * dresses them with its own [StatsLook]: Material's in ui/material/MaterialStats.kt (Galaxy's is
 * Leo's to do, Rubén 10-nov). Without Spotify's friends' cards (Rubén: «Quitarlas»), with week, month and year.
 */
@Immutable
data class StatsColors(
    val fg: Color,
    val fgVariant: Color,
    val accent: Color,
    /** The bars of the chart and the figures of the sentences. */
    val chart: Color,
    /** Bars with no listening, and the placeholders. */
    val track: Color,
    val up: Color,
    val down: Color,
    val newBg: Color,
    val newFg: Color,
)

@Immutable
data class StatsType(
    /** «Esta semana» over the summary. */
    val heading: TextStyle,
    /** The big number of the minutes card. */
    val big: TextStyle,
    /** The sentence at the top of a list («Esta semana has escuchado 4 canciones»). */
    val sentence: TextStyle,
    /** A card's label («Artista top») and a list's small lines. */
    val label: TextStyle,
    /** The name in a card. */
    val cardName: TextStyle,
    /** «Semanas anteriores». */
    val section: TextStyle,
    val rowTitle: TextStyle,
    val rowDetail: TextStyle,
    val body: TextStyle,
)

enum class StatsIcon { ARTIST, SONG, ALBUM, CHEVRON }

/** How a style draws the pages: its colours, letters, cards, bar and choice of period. */
interface StatsLook {
    @Composable fun colors(): StatsColors
    @Composable fun type(): StatsType
    val cardShape: Shape
    val coverShape: Shape
    /** The page's side margin. */
    val gutter: Dp get() = 16.dp

    /** The page: its bar with [title] and the back arrow, and [content] scrolling under it. */
    @Composable fun Page(title: String, contentPadding: PaddingValues, content: LazyListScope.() -> Unit)

    /** A card of the summary (and the chart's): its surface, tappable if [onClick]. */
    @Composable fun Card(modifier: Modifier, onClick: (() -> Unit)?, label: String?, content: @Composable ColumnScope.() -> Unit)

    /** Semana · Mes · Año. */
    @Composable fun Choice(selected: StatsPeriod.Kind, onSelect: (StatsPeriod.Kind) -> Unit, modifier: Modifier)

    @Composable fun Icon(icon: StatsIcon, tint: Color, size: Dp)
}

private val PAGE_MAX = 640.dp

// widthIn before fillMaxWidth: the other way round the page took a tablet's whole width (3.1.3).
private fun Modifier.page(look: StatsLook, max: androidx.compose.ui.unit.Dp = PAGE_MAX) = this.widthIn(max = max).fillMaxWidth().padding(horizontal = look.gutter)

/** The summary on a tablet (Jorge, 10-nov: «que aproveche mejor la pantalla»): wider, its four cards in one row. */
private val SUMMARY_MAX = 1120.dp

/** From this width the summary's four cards go in one row. */
private val SUMMARY_ONE_ROW = 840.dp

/** The summary of a period: [start] null, the current one, whose week, month or year can be chosen. */
@Composable
fun StatsSummaryScreen(look: StatsLook, kind: String, start: String?, contentPadding: PaddingValues) {
    val vm = statsViewModel(kind, start)
    val state by vm.state.collectAsStateWithLifecycle()
    val actions = rememberStatsActions()
    val c = look.colors()
    val t = look.type()
    look.Page(StatsText.TITLE, contentPadding) {
        if (state.choosable) item(key = "choice") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                look.Choice(state.period.kind, vm::select, Modifier.page(look, SUMMARY_MAX).padding(top = 4.dp, bottom = 12.dp))
            }
        }
        item(key = "heading") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.page(look, SUMMARY_MAX).padding(top = 8.dp, bottom = 16.dp)) {
                    Text(state.period.title(state.today), style = t.heading, color = c.fg, modifier = Modifier.semantics { heading() })
                    // An earlier week is titled by its dates already: they are not written twice.
                    val range = rangeLine(state.period, state.today)
                    if (range != state.period.title(state.today)) Text(range, style = t.body, color = c.fgVariant)
                    if (state.syncing) Text("Sumando lo escuchado en tus otros dispositivos…", style = t.label, color = c.fgVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        val s = state.shown
        if (s == null) {
            item(key = "loading") { Loading(c) }
            return@Page
        }
        item(key = "cards") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                SummaryCards(look, s, state.today, actions, Modifier.page(look, SUMMARY_MAX))
            }
        }
        val earlier = state.earlier.filter { it.period.kind == s.period.kind }
        if (state.choosable && earlier.isNotEmpty()) {
            item(key = "earlierTitle") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Text(
                        StatsText.earlierTitle(s.period.kind), style = t.section, color = c.fg,
                        modifier = Modifier.page(look, SUMMARY_MAX).padding(top = 28.dp, bottom = 12.dp).semantics { heading() },
                    )
                }
            }
            item(key = "earlier") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    look.Card(Modifier.page(look, SUMMARY_MAX), onClick = null, label = null) {
                        earlier.forEach { e -> EarlierRow(look, e, state.today) { actions.openPeriod(e.period) } }
                    }
                }
            }
        }
    }
}

/** «9–15 nov», «Noviembre de 2026», «2026»: under the heading, and over a list. */
fun rangeLine(period: StatsPeriod, today: java.time.LocalDate) = period.range(today.year).replaceFirstChar { it.uppercase() }

@Composable
private fun Loading(c: StatsColors) {
    Box(Modifier.fillMaxWidth().padding(top = 64.dp), contentAlignment = Alignment.Center) {
        com.rubengb.kalena.ui.components.Spinner(color = c.accent, strokeWidth = 3.dp, modifier = Modifier.size(36.dp).semantics { contentDescription = "Cargando estadísticas" })
    }
}

@Composable
private fun SummaryCards(look: StatsLook, s: ListeningStats, today: java.time.LocalDate, actions: StatsActions, modifier: Modifier) {
    val c = look.colors()
    val t = look.type()
    val empty = s.isEmpty
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val oneRow = maxWidth >= SUMMARY_ONE_ROW
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Minutes, the whole width: the figure, and how they spread over the period.
        look.Card(Modifier.fillMaxWidth(), onClick = { actions.openList(StatsSection.MINUTES, s.period) }, label = StatsText.MINUTES) {
            Text(StatsText.number(s.minutes), style = t.big, color = c.fg, maxLines = 1, modifier = Modifier.semantics { contentDescription = StatsText.minutes(s.minutes) })
            Bars(s.parts.map { it.minutes }, c, Modifier.fillMaxWidth().height(48.dp).padding(top = 8.dp), maxBar = 12.dp)
        }
        // A tablet: the four cards in one row; a phone: two rows of two.
        val cards: List<@Composable androidx.compose.foundation.layout.RowScope.() -> Unit> = listOf(
            {
            val artist = s.topArtists.firstOrNull()
            TopCard(
                look, StatsText.TOP_ARTIST, artist, StatsText.EMPTY_ARTIST, StatsIcon.ARTIST, CircleShape,
                onClick = if (empty) null else ({ actions.openList(StatsSection.ARTISTS, s.period) }),
                monogram = artist?.entry?.name, modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            },
            {
            val song = s.topSongs.firstOrNull()
            TopCard(
                look, StatsText.TOP_SONG, song, StatsText.EMPTY_SONG, StatsIcon.SONG, look.coverShape,
                onClick = if (empty) null else ({ actions.openList(StatsSection.SONGS, s.period) }),
                monogram = null, modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            },
            {
            val album = s.topAlbums.firstOrNull()
            TopCard(
                look, StatsText.TOP_ALBUM, album, StatsText.EMPTY_ALBUM, StatsIcon.ALBUM, look.coverShape,
                onClick = if (empty) null else ({ actions.openList(StatsSection.ALBUMS, s.period) }),
                monogram = null, modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            },
            {
            look.Card(Modifier.weight(1f).fillMaxHeight(), onClick = null, label = "En cifras") {
                Spacer(Modifier.height(4.dp))
                Figure(StatsText.number(s.plays), if (s.plays == 1) "reproducción" else "reproducciones", t, c)
                Figure(StatsText.number(s.songCount), if (s.songCount == 1) "canción" else "canciones", t, c)
                Figure(StatsText.number(s.artistCount), if (s.artistCount == 1) "artista" else "artistas", t, c)
                Figure(StatsText.number(s.albumCount), if (s.albumCount == 1) "álbum" else "álbumes", t, c)
            }
            },
        )
        cards.chunked(if (oneRow) 4 else 2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { it() }
            }
        }
    }
    }
}


@Composable
private fun Figure(value: String, label: String, t: StatsType, c: StatsColors) {
    Column(Modifier.padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Text(value, style = t.cardName, color = c.fg, maxLines = 1)
        Text(label, style = t.label, color = c.fgVariant, maxLines = 1)
    }
}

/** «Artista top», «Canción top», «Álbum top»: the name, how it moved, and its picture. */
@Composable
private fun TopCard(
    look: StatsLook,
    label: String,
    top: ListeningStats.Ranked?,
    empty: String,
    icon: StatsIcon,
    shape: Shape,
    onClick: (() -> Unit)?,
    monogram: String?,
    modifier: Modifier,
) {
    val c = look.colors()
    val t = look.type()
    look.Card(modifier, onClick, label) {
        Text(
            top?.entry?.name ?: empty,
            style = t.cardName, color = if (top == null) c.fgVariant else c.fg,
            maxLines = if (top == null) 3 else 2, minLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) { top?.move?.let { MoveBadge(it, c, t) } }
        Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
        val pic = Modifier.fillMaxWidth().aspectRatio(1f)
        if (top == null) {
            Box(pic.clip(shape).background(c.track), contentAlignment = Alignment.Center) { look.Icon(icon, c.fgVariant, 48.dp) }
        } else {
            Artwork(top.art, contentDescription = null, modifier = pic, size = ArtSize.MEDIUM, shape = shape, monogram = monogram)
        }
    }
}

/** How a song, artist or album moved since the period before: ▲ 2, ▼ 1, «Nuevo». */
@Composable
fun MoveBadge(move: ListeningStats.Move, c: StatsColors, t: StatsType, modifier: Modifier = Modifier) {
    val description = StatsText.moveDescription(move).orEmpty()
    when (move) {
        is ListeningStats.Move.Up, is ListeningStats.Move.Down -> {
            val up = move is ListeningStats.Move.Up
            val by = (move as? ListeningStats.Move.Up)?.by ?: (move as ListeningStats.Move.Down).by
            val color = if (up) c.up else c.down
            Row(modifier.clearAndSetSemantics { contentDescription = description }, verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(9.dp, 7.dp)) {
                    val p = Path().apply {
                        if (up) { moveTo(size.width / 2, 0f); lineTo(size.width, size.height); lineTo(0f, size.height) }
                        else { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height) }
                        close()
                    }
                    drawPath(p, color)
                }
                Text("$by", style = t.label, color = color, modifier = Modifier.padding(start = 3.dp))
            }
        }
        ListeningStats.Move.New -> Box(
            modifier.clip(RoundedCornerShape(50)).background(c.newBg).padding(horizontal = 8.dp, vertical = 1.dp)
                .clearAndSetSemantics { contentDescription = description },
        ) { Text(StatsText.NEW, style = t.label, color = c.newFg) }
        // Same place: nothing, as Spotify (a mark on every quiet row was only noise).
        ListeningStats.Move.Same -> Unit
    }
}

/**
 * Bars of minutes, rounded at both ends, from the bottom, each in the middle of its own equal share
 * of the width (as [BarLabels] places the labels); empty ones keep a stub on the track.
 */
@Composable
fun Bars(values: List<Long>, c: StatsColors, modifier: Modifier, highlight: Int = -1, maxBar: Dp = 28.dp) {
    val max = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Canvas(modifier) {
        val n = values.size.coerceAtLeast(1)
        val slot = size.width / n
        val w = (slot * 0.7f).coerceAtMost(maxBar.toPx())
        val r = CornerRadius(w / 2, w / 2)
        values.forEachIndexed { i, v ->
            val x = slot * i + (slot - w) / 2
            val stub = w.coerceAtMost(size.height)
            val h = if (v <= 0) stub else (size.height * v / max).coerceAtLeast(stub)
            val color = when {
                v <= 0 -> c.track
                highlight < 0 || highlight == i -> c.chart
                else -> c.chart.copy(alpha = 0.55f)
            }
            drawRoundRect(color, Offset(x, size.height - h), Size(w, h), r)
        }
    }
}

/** The labels under [Bars]: each centred under its bar, wider than its share if it must be. */
@Composable
private fun BarLabels(labels: List<String?>, style: TextStyle, color: Color, strong: Int, strongColor: Color, modifier: Modifier) {
    androidx.compose.ui.layout.Layout(
        content = { labels.forEachIndexed { i, l -> Text(l.orEmpty(), style = style, color = if (i == strong) strongColor else color, maxLines = 1, softWrap = false) } },
        modifier = modifier.clearAndSetSemantics { },
    ) { measurables, constraints ->
        val slot = constraints.maxWidth.toFloat() / measurables.size.coerceAtLeast(1)
        val placeables = measurables.map { it.measure(androidx.compose.ui.unit.Constraints()) }
        val h = placeables.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, h) {
            placeables.forEachIndexed { i, p ->
                val x = (slot * i + slot / 2 - p.width / 2f).toInt().coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0))
                p.place(x, 0)
            }
        }
    }
}

@Composable
private fun EarlierRow(look: StatsLook, e: ListeningStats.Summary, today: java.time.LocalDate, onClick: () -> Unit) {
    val c = look.colors()
    val t = look.type()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val artist = e.topArtist
        if (artist != null) {
            Artwork(artist.id?.let { com.rubengb.kalena.domain.model.ArtworkRef(it, null) }, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = artist.name)
        } else {
            Box(Modifier.size(48.dp).clip(CircleShape).background(c.track), contentAlignment = Alignment.Center) { look.Icon(StatsIcon.SONG, c.fgVariant, 24.dp) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(e.period.title(today), style = t.rowTitle, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(StatsText.summaryLine(e), style = t.rowDetail, color = c.fgVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        look.Icon(StatsIcon.CHEVRON, c.fgVariant, 24.dp)
    }
}

/** One of the lists: minutes (the chart), songs, artists or albums of a period. */
@Composable
fun StatsListScreen(look: StatsLook, section: String, kind: String, start: String, contentPadding: PaddingValues) {
    val vm = statsViewModel(kind, start)
    val state by vm.state.collectAsStateWithLifecycle()
    val actions = rememberStatsActions()
    val c = look.colors()
    val t = look.type()
    val which = runCatching { StatsSection.valueOf(section) }.getOrDefault(StatsSection.MINUTES)
    val title = when (which) {
        StatsSection.MINUTES -> StatsText.MINUTES
        StatsSection.SONGS -> StatsText.TOP_SONGS
        StatsSection.ARTISTS -> StatsText.TOP_ARTISTS
        StatsSection.ALBUMS -> StatsText.TOP_ALBUMS
    }
    look.Page(title, contentPadding) {
        val s = state.shown
        item(key = "head") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.page(look).padding(top = 8.dp)) {
                    Text(rangeLine(state.period, state.today), style = t.body, color = c.fgVariant)
                    if (s != null) {
                        val sentence = when (which) {
                            StatsSection.MINUTES -> StatsText.minutesSentence(s, state.today)
                            StatsSection.SONGS -> StatsText.songsSentence(s, state.today)
                            StatsSection.ARTISTS -> StatsText.artistsSentence(s, state.today)
                            StatsSection.ALBUMS -> StatsText.albumsSentence(s, state.today)
                        }
                        Text(
                            buildAnnotatedString {
                                append(sentence.before)
                                withStyle(SpanStyle(color = c.chart)) { append(sentence.figure) }
                                append(sentence.after)
                            },
                            style = t.sentence, color = c.fg,
                            modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                        )
                        if (state.syncing) Text("Sumando lo escuchado en tus otros dispositivos…", style = t.label, color = c.fgVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                    Box(Modifier.padding(top = 20.dp, bottom = 12.dp).fillMaxWidth().height(1.dp).background(c.track))
                }
            }
        }
        if (s == null) { item(key = "loading") { Loading(c) }; return@Page }
        val ranked = when (which) {
            StatsSection.MINUTES -> null
            StatsSection.SONGS -> s.topSongs
            StatsSection.ARTISTS -> s.topArtists
            StatsSection.ALBUMS -> s.topAlbums
        }
        if (ranked == null) {
            item(key = "chart") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { MinutesChart(look, s, state.today, actions, Modifier.page(look)) }
            }
        } else if (ranked.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Text(StatsText.emptyList(s.period, state.today), style = t.body, color = c.fgVariant, textAlign = TextAlign.Center, modifier = Modifier.page(look).padding(top = 32.dp))
                }
            }
        } else {
            itemsIndexed(ranked, key = { _, r -> r.entry.key }) { i, r ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    RankedRow(look, which, r, Modifier.page(look)) {
                        when (which) {
                            StatsSection.SONGS -> actions.play(ranked, i, "${StatsText.TOP_SONGS} · ${rangeLine(s.period, state.today)}")
                            StatsSection.ARTISTS -> actions.openArtist(r.entry)
                            else -> actions.openAlbum(r.entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankedRow(look: StatsLook, section: StatsSection, r: ListeningStats.Ranked, modifier: Modifier, onClick: () -> Unit) {
    val c = look.colors()
    val t = look.type()
    val artist = section == StatsSection.ARTISTS
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${r.place}", style = t.rowTitle, color = c.fg, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
        Spacer(Modifier.width(8.dp))
        Artwork(
            r.art, contentDescription = null, modifier = Modifier.size(64.dp), size = ArtSize.SMALL,
            shape = if (artist) CircleShape else look.coverShape, monogram = if (artist) r.entry.name else null,
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(r.entry.name, style = t.rowTitle, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!artist) r.entry.detail?.let { Text(it, style = t.rowDetail, color = c.fgVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(
                if (artist) "${StatsText.plays(r.entry.plays)} · ${StatsText.shortMinutes(r.entry.minutes)}" else StatsText.plays(r.entry.plays),
                style = t.label, color = c.fgVariant, maxLines = 1,
            )
        }
        Box(Modifier.widthIn(min = 40.dp), contentAlignment = Alignment.Center) { r.move?.let { MoveBadge(it, c, t) } }
    }
}

/**
 * The minutes' page: the bars of the period with their labels, the average and the busiest part.
 * The bars can be touched (Rubén, 10-nov, 16:06: «con los gráficos no puedo interactuar y ver las
 * cifras de otros días y meses»): a tap, or the finger sliding along them, picks one and its
 * figure shows above; a day of a month or a month of a year can be opened from there.
 */
@Composable
private fun MinutesChart(look: StatsLook, s: ListeningStats, today: java.time.LocalDate, actions: StatsActions, modifier: Modifier) {
    val c = look.colors()
    val t = look.type()
    val busiest = s.busiest?.let { s.parts.indexOf(it) } ?: -1
    var picked by androidx.compose.runtime.saveable.rememberSaveable(s.period) { androidx.compose.runtime.mutableIntStateOf(busiest) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun pick(x: Float, width: Int) {
        val n = s.parts.size
        if (n == 0 || width <= 0) return
        val i = (x / width * n).toInt().coerceIn(0, n - 1)
        if (i != picked) { picked = i; haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
    }
    look.Card(modifier, onClick = null, label = when (s.period.kind) { StatsPeriod.Kind.YEAR -> "Minutos por mes"; else -> "Minutos por día" }) {
        // The part picked: what it is and its minutes (at first, the busiest).
        val shown = picked.takeIf { it in s.parts.indices }
        Text(
            shown?.let { StatsText.part(s, it) } ?: "Toca una barra para ver sus minutos",
            style = t.rowTitle, color = if (shown != null) c.fg else c.fgVariant,
            modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        )
        // Bars and their labels, one area to touch (a bar, or its letter or number under it).
        Column(
            Modifier.fillMaxWidth()
                .testTag("minutesBars")
                .pointerInput(s.period) { detectTapGestures { pick(it.x, size.width) } }
                .pointerInput(s.period) { detectHorizontalDragGestures { change, _ -> pick(change.position.x, size.width) } }
                .semantics { contentDescription = s.parts.filter { it.minutes > 0 }.joinToString { "${it.label}: ${StatsText.shortMinutes(it.minutes)}" }.ifEmpty { "Sin escuchas" } },
        ) {
            Bars(s.parts.map { it.minutes }, c, Modifier.fillMaxWidth().height(160.dp).padding(top = 10.dp), highlight = shown ?: busiest)
            // The labels under the bars: every day of a week, every month of a year, some days of a
            // month (and the one picked, whatever it is).
            BarLabels(
                s.parts.mapIndexed { i, p -> p.label.takeIf { i == shown || s.period.kind != StatsPeriod.Kind.MONTH || i == 0 || (i + 1) % 5 == 0 } },
                t.label, c.fgVariant, shown ?: busiest, c.fg, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp),
            )
        }
        // A month of the year, or the week of a day of a month: its own statistics.
        val opens = shown?.let { StatsText.partPeriod(s, it) }
        if (opens != null && s.parts[shown].minutes > 0) Row(
            Modifier.padding(top = 12.dp).clip(RoundedCornerShape(50)).background(c.track)
                .clickable(role = Role.Button) { actions.openPeriod(opens) }.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(StatsText.openPart(opens, today), style = t.label, color = c.fg)
            look.Icon(StatsIcon.CHEVRON, c.fgVariant, 18.dp)
        }
        val lines = listOfNotNull(StatsText.average(s, today), StatsText.busiest(s))
        if (lines.isNotEmpty()) Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lines.forEach { Text(it, style = t.body, color = c.fg) }
        }
    }
}

/** What the profiles show to open the statistics: this week's minutes and top artist. */
fun profileLine(s: ListeningStats?): String = when {
    s == null -> "Semana, mes y año"
    s.isEmpty -> "Aún no has escuchado nada esta semana"
    else -> listOfNotNull("Esta semana: ${StatsText.shortMinutes(s.minutes)}", s.topArtists.firstOrNull()?.entry?.name).joinToString(" · ")
}

/**
 * This week's figures for the profiles' card: from the history already read if there is one
 * (every device), otherwise this device's own listens of this month and the one before.
 */
@Composable
fun rememberThisWeek(): ListeningStats? {
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    var week: ListeningStats? by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<ListeningStats?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        week = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val today = java.time.LocalDate.now()
            val plays = container.listeningHistory.snapshot.value?.plays ?: run {
                val m = java.time.YearMonth.from(today)
                runCatching { container.listeningLog.month(m) + container.listeningLog.month(m.minusMonths(1)) }.getOrDefault(emptyList())
            }
            ListeningStats.compute(StatsPeriod.current(StatsPeriod.Kind.WEEK, today), plays)
        }
    }
    return week
}
