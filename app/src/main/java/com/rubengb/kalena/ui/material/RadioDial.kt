package com.rubengb.kalena.ui.material

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radio as RadioIcon
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.rubengb.kalena.ui.theme.GALAXY_PLAYER_AURORA_PACE
import com.rubengb.kalena.ui.theme.playerTones
import com.rubengb.kalena.ui.theme.drawAurora
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.MarqueeText
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor

/** What Radio's page needs to know and to do (Material's; Galaxy keeps its card). */
internal class RadioDialData(
    val stations: List<RadioStation>, val discover: List<RadioStation>,
    /** The one at the front: the one on air, the one picked or the last one heard. */
    val front: RadioStation?,
    /** The one on air (or paused) in the player. */
    val onAir: String?,
    /** It sounds, or is about to. */
    val sounding: Boolean, val buffering: Boolean,
    /** What the one on air says it plays (artist, song), and its cover once found. */
    val live: Pair<String?, String>?, val cover: ArtworkRef?,
    /** The last one heard. */
    val heard: String? = null,
    /** The one on air could not be reached. */
    val failed: Boolean = false,
)

/**
 * Radio in Material (3.16.0; Rubén, 26-dic: «¿no se puede hacer un mix del 1 y 2?»): the page's top is
 * the station on, in the colour of what it plays, as the player (its song's cover; its logo while it is
 * not known), with the others at its sides. Sliding tunes the next one: the dial goes with the finger and
 * the colour from one station's to the other's. Below, Kalena's others to add (no «Tus emisoras» since 3.19.35: all are on the dial).
 *
 * Tuning while the radio sounds plays the new one; with it stopped it is only left ready.
 */
@Composable
internal fun RadioDial(
    d: RadioDialData, tablet: Boolean, contentPadding: PaddingValues,
    onTune: (RadioStation) -> Unit, onPlay: (RadioStation) -> Unit, onToggle: () -> Unit, onStep: (Int) -> Unit,
    /** The cover touched while it sounds: the player (null: there is none, the tablet's page has its controls). */
    onOpen: (() -> Unit)?,
    onAdd: (RadioStation) -> Unit, onRemove: (RadioStation) -> Unit,
) {
    val list = rememberLazyListState()
    val ground = remember { StageGround() }
    // Galaxy: its own opaque page, black in both themes as its player (Jorge, 29-dic: «eso va negro»; the review:
    // a light page left its white buttons and its texts, dark-themed in Galaxy, unread).
    val page = if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) com.rubengb.kalena.ui.theme.GalaxyBlack else MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val statusTop = with(density) { com.rubengb.kalena.ui.navigation.pageStatusTop(density).toDp() } + contentPadding.calculateTopPadding()
    val galaxyPage = com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew
    BoxWithConstraints(Modifier.fillMaxSize().background(page)) {
        val side = if (tablet) 24.dp else 16.dp
        val cols = if (maxWidth < 600.dp) 4 else ((maxWidth - side * 2 + 14.dp) / 126.dp).toInt().coerceIn(4, 12)
        val front = d.front
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
            item(key = "stage") {
                if (front == null) DialTitle(tablet, Modifier.padding(top = statusTop))
                else Stage(d, front, tablet, statusTop, ground, onTune, onPlay, onToggle, onStep, onOpen)
            }
            // No «Tus emisoras» below (Jorge, 29-dic, both styles): they are all on the dial; taken off in Ajustes → Radio.
            if (d.stations.isEmpty()) item(key = "mine_empty") {
                Text("Añade emisoras de «Descubre más» con el +, o en Ajustes → Radio.", Modifier.padding(start = side, end = side, top = 16.dp), style = MaterialTheme.typography.bodyMedium, color = onPage(variant = true))
            }
            if (d.discover.isNotEmpty()) item(key = "more_head") { DialHead("Descubre más", side) }
            logos("more", d.discover, cols, side) { s, m ->
                Box(m.aspectRatio(1f)) {
                    Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = "Escuchar") { onPlay(s) }.semantics { contentDescription = s.shownName }, size = ArtSize.MEDIUM, shape = RoundedCornerShape(24.dp), placeholderIcon = Icons.Rounded.RadioIcon, iconBehind = false)
                    // (Its touch is bigger than it: 44. White in both themes: the logos' tile is dark in both.)
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(44.dp).clip(CircleShape).clickable(role = Role.Button) { onAdd(s) }.semantics { contentDescription = "Añadir ${s.shownName} a tus emisoras" }.padding(end = 7.dp, bottom = 7.dp),
                        contentAlignment = Alignment.BottomEnd,
                    ) { Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFFF0F0F0)), contentAlignment = Alignment.Center) { MSym("add", size = 18.dp, tint = Color(0xFF0E0E0E)) } }
                }
            }
        }
        // What goes up goes under the clock, not over it: a veil of the ground's own colour at that height.
        Box(Modifier.fillMaxWidth().height(statusTop + 40.dp).drawBehind {
            val gone = list.firstVisibleItemScrollOffset; val stage = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "stage" }?.size
            val a = if (stage == null) 1f else (gone / 48.dp.toPx()).coerceIn(0f, 1f)
            if (a <= 0f) return@drawBehind
            val c = if (stage == null || galaxyPage) page else ground.at((gone + statusTop.toPx() / 2) / stage) ?: page
            drawRect(Brush.verticalGradient(0f to c.copy(alpha = a), statusTop.toPx() / this.size.height to c.copy(alpha = a), 1f to c.copy(alpha = 0f)))
        })
    }
}

@Composable
private fun DialTitle(tablet: Boolean, modifier: Modifier = Modifier) =
    Text("Radio", modifier.padding(start = if (tablet) 24.dp else 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() }, style = if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold) else MaterialTitles.screen(tablet), color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun DialHead(title: String, side: Dp) =
    Text(title, Modifier.fillMaxWidth().padding(start = side, end = side, top = 24.dp, bottom = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = onPage())

/** Logos in rows of [cols], each with its name under it. */
private fun LazyListScope.logos(key: String, list: List<RadioStation>, cols: Int, side: Dp, logo: @Composable (RadioStation, Modifier) -> Unit) {
    list.chunked(cols).forEachIndexed { r, row ->
        item(key = "${key}_$r") {
            Row(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = if (r == 0) 0.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(if (cols > 4) 14.dp else 12.dp)) {
                row.forEach { s ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        logo(s, Modifier.fillMaxWidth())
                        // (Its logo says it already to who cannot see it.)
                        Text(s.shownName, Modifier.padding(top = 6.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium, color = onPage(variant = true), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The colours a station's stage has: its ground's, moving when its picture changes (a song's cover found). */
private class StageColours(top: androidx.compose.runtime.State<Color>, middle: androidx.compose.runtime.State<Color>) { val top by top; val middle by middle }

@Composable
private fun stageColours(ref: ArtworkRef?): StageColours {
    val context = LocalContext.current; val dark = LocalMaterialDark.current
    val seed by produceState(ref?.let { CoverScheme.knownSeed(it) }, ref) { value = ref?.let { CoverScheme.seedOf(context, it) } }
    val g = remember(seed, dark) { CoverScheme.colorScheme(seed, dark = dark, picture = true).playerGround() }
    val top = animateColorAsState(g.top, tween(500), label = "stageTop"); val middle = animateColorAsState(g.middle, tween(500), label = "stageMiddle")
    // (Read only while drawing: changing, they recompose nothing.)
    return remember(top, middle) { StageColours(top, middle) }
}

/** The stage's ground as it is now (the two nearest stations', by where the dial is), for who draws over it. */
private class StageGround {
    var top: () -> Color = { Color.Unspecified }; var middle: () -> Color = { Color.Unspecified }; var page = Color.Unspecified
    /** Its colour at [y] (0: its top, 1: its foot); null: there is none. */
    fun at(y: Float): Color? { if (page == Color.Unspecified) return null; return if (y <= MIDDLE) lerp(top(), middle(), (y / MIDDLE).coerceAtLeast(0f)) else lerp(middle(), page, ((y - MIDDLE) / (1f - MIDDLE)).coerceAtMost(1f)) }
    companion object { const val MIDDLE = 0.62f }
}

/** Where the dial is, in stations (2.4: between the third and the fourth, nearer the third). */
private fun PagerState.place(): Float = currentPage + currentPageOffsetFraction

@Composable
private fun Stage(
    d: RadioDialData, front: RadioStation, tablet: Boolean, statusTop: Dp, ground: StageGround,
    onTune: (RadioStation) -> Unit, onPlay: (RadioStation) -> Unit, onToggle: () -> Unit, onStep: (Int) -> Unit, onOpen: (() -> Unit)?,
) {
    // One that sounds without being yours (from «Descubre más») is on the dial too, before them.
    val foreign = front.takeIf { f -> d.stations.none { it.uuid == f.uuid } }
    val pages = remember(d.stations, foreign) { listOfNotNull(foreign) + d.stations }
    val at = pages.indexOfFirst { it.uuid == front.uuid }.coerceAtLeast(0)
    val pager = rememberPagerState(at) { pages.size }
    val pagesNow by rememberUpdatedState(pages); val frontNow by rememberUpdatedState(front); val tune by rememberUpdatedState(onTune)
    // Moved by hand (or a neighbour touched): once still, that station. Moved by the app, nothing to do.
    var byHand by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    // (The app's own moves, as opposed to a finger's, a mouse wheel's or TalkBack's.)
    // Each with its number: one cut short by the next does not take that one's mark away.
    val appMove = remember { intArrayOf(0, 0) }
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    suspend fun go(to: Int, slowly: Boolean) { if (slowly && !still) pager.animateScrollToPage(to) else pager.scrollToPage(to) }
    LaunchedEffect(pager) { pager.interactionSource.interactions.collect { if (it is DragInteraction.Start) byHand = true } }
    LaunchedEffect(pager) { snapshotFlow { pager.isScrollInProgress }.collect { if (it && appMove[1] == 0) byHand = true } }
    LaunchedEffect(pager) {
        snapshotFlow { Triple(pager.isScrollInProgress, pager.currentPage, abs(pager.currentPageOffsetFraction) < 0.002f) }.collect { (moving, p, inPlace) ->
            if (moving || !inPlace || !byHand) return@collect
            byHand = false
            pagesNow.getOrNull(p)?.takeIf { it.uuid != frontNow.uuid }?.let { tune(it) }
        }
    }
    // Left between two (a mouse wheel): to the nearest. (Moved from outside: it would cut itself short.)
    LaunchedEffect(pager) {
        snapshotFlow { !pager.isScrollInProgress && abs(pager.currentPageOffsetFraction) >= 0.002f }.collectLatest { between ->
            if (between) { kotlinx.coroutines.delay(160); scope.launch { go(pager.currentPage, true) } }
        }
    }
    // A little tick of the dial as each station goes by under the finger.
    LaunchedEffect(pager) {
        var before = pager.currentPage
        snapshotFlow { pager.currentPage }.collect { p -> if (p != before && byHand) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); before = p }
    }
    // The station changed elsewhere (its logo below, ⏮ ⏭, the notification): the dial goes to it.
    // (At once if it is the list that changed: the same station in another place.)
    val order = pages.map { it.uuid }
    val orderBefore = remember { mutableStateOf(order) }
    LaunchedEffect(at, order) {
        val same = orderBefore.value == order; orderBefore.value = order
        if ((pager.currentPage != at || abs(pager.currentPageOffsetFraction) >= 0.002f) && !byHand) {
            val me = ++appMove[0]; appMove[1] = me
            try { go(at, same) } finally { if (appMove[1] == me) appMove[1] = 0 }
        }
    }

    val shown = pages.getOrElse(pager.currentPage) { front }
    val on = shown.uuid == d.onAir
    val live = d.live?.takeIf { on }
    // Sounding, or about to as soon as the finger lets go: no ▶ for a moment in between.
    // Nor while the dial is on its way to the one that sounds (⏭, the notification, its logo below).
    val coming = !on && !byHand && front.uuid == d.onAir
    val sounds = d.sounding && (on || byHand || coming)
    fun picture(s: RadioStation): ArtworkRef? = d.cover?.takeIf { s.uuid == d.onAir } ?: Radio.song(s).artwork
    val colours = pages.map { s -> key(s.uuid) { stageColours(picture(s)) } }
    // Galaxy: its own opaque page, black in both themes as its player (Jorge, 29-dic: «eso va negro»; the review:
    // a light page left its white buttons and its texts, dark-themed in Galaxy, unread).
    val page = if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) com.rubengb.kalena.ui.theme.GalaxyBlack else MaterialTheme.colorScheme.surface
    fun mix(of: (StageColours) -> Color): Color {
        val x = pager.place().coerceIn(0f, (colours.size - 1).toFloat()); val i = floor(x).toInt()
        return lerp(of(colours[i]), of(colours[(i + 1).coerceAtMost(colours.size - 1)]), x - i)
    }
    androidx.compose.runtime.SideEffect { ground.top = { mix { it.top } }; ground.middle = { mix { it.middle } }; ground.page = page }
    // Its buttons' and texts' colours: the nearest station's, fading as it changes.
    val dark = LocalMaterialDark.current
    val first = remember { picture(shown)?.let { CoverScheme.knownSeed(it) }?.let { CoverScheme.colorScheme(it, dark = dark, picture = true) } ?: CoverScheme.colorScheme(null, dark = dark) }
    val plain = rememberCoverColorScheme(picture(shown), dark = dark, idle = first)
    val scheme: ColorScheme = remember(plain) { plain.onPlayerGround() }

    // Galaxy: an aurora in the station's colours (the player's), its glass buttons frosting it.
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew
    val haze = remember { dev.chrisbanes.haze.HazeState() }
    val auroraTime = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val tones = remember { AuroraTones() }
    // Frames only while it is seen: not under the full player (the review: it ran behind it every frame).
    val morph = com.rubengb.kalena.ui.player.LocalPlayerMorph.current
    if (galaxy && !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { morph.progress.value < 1f }.collectLatest { seen ->
            if (seen) {
                val base = auroraTime.longValue
                val begin = androidx.compose.runtime.withFrameMillis { it }
                while (true) androidx.compose.runtime.withFrameMillis { f -> auroraTime.longValue = base + (f - begin) }
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().then(if (galaxy) Modifier else Modifier.drawBehind {
            drawRect(Brush.verticalGradient(0f to mix { it.top }, StageGround.MIDDLE to mix { it.middle }, 1f to page))
        }),
    ) {
        // (Clipped: the aurora spread below the stage, over «Descubre más».)
        if (galaxy) Box(Modifier.matchParentSize().clipToBounds().hazeSource(haze).drawBehind {
            drawRect(page)
            drawAurora(tones.of(mix { it.top }), auroraTime.longValue * GALAXY_PLAYER_AURORA_PACE, 1f, 1f, 1.35f, alive = true)
            drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to page))
        })
        androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.theme.LocalPlayerHaze provides haze.takeIf { galaxy }, com.rubengb.kalena.ui.player.LocalGalaxyPlayer provides galaxy) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            Column(Modifier.fillMaxWidth().padding(top = statusTop), horizontalAlignment = Alignment.CenterHorizontally) {
                DialTitle(tablet, Modifier.fillMaxWidth())
                BoxWithConstraints(Modifier.fillMaxWidth().padding(top = if (tablet) 0.dp else 10.dp)) {
                    val cover = if (tablet) 256.dp else minOf(232.dp, maxWidth * 0.56f)
                    HorizontalPager(
                        pager, pageSize = PageSize.Fixed(cover), contentPadding = PaddingValues(horizontal = (maxWidth - cover) / 2), beyondViewportPageCount = if (tablet) 3 else 1,
                        key = { pages.getOrNull(it)?.uuid ?: it }, flingBehavior = PagerDefaults.flingBehavior(pager, pagerSnapDistance = PagerSnapDistance.atMost(3)),
                    ) { i ->
                        val s = pages.getOrNull(i) ?: return@HorizontalPager
                        Dialled(
                            s, d.cover?.takeIf { s.uuid == d.onAir }, cover,
                            far = { abs(pager.place() - i) },
                            label = if (i != pager.currentPage) "Sintonizar ${s.shownName}" else if (on && d.sounding && onOpen != null) "Abrir el reproductor" else if (on && d.sounding) null else "Escuchar",
                            onClick = { if (i != pager.currentPage) { byHand = true; scope.launch { go(i, true) } } else if (!on) onPlay(s) else if (!d.sounding) onToggle() else onOpen?.invoke() },
                        )
                    }
                }
                Ruler(pager, scheme, Modifier.padding(top = 24.dp).height(34.dp).fillMaxWidth())
                Column(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp).graphicsLayer { alpha = (1f - 2.4f * abs(pager.currentPageOffsetFraction)).coerceIn(0f, 1f) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (live != null && d.cover != null) Artwork(Radio.song(shown).artwork, contentDescription = null, modifier = Modifier.size(26.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp), placeholderIcon = Icons.Rounded.RadioIcon, iconBehind = false)
                        val connecting = sounds && d.buffering && !byHand
                        if (sounds && !connecting) LiveDot()
                        val state = if (connecting) "Conectando…" else if (sounds) "En directo" else if (on && d.failed) "No se pudo conectar" else if (on) "En pausa" else if (shown.uuid == d.heard) "Escuchada recientemente" else "Lista para escuchar"
                        Text(if (live != null) "$state · ${shown.shownName}" else state, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight(800), textAlign = TextAlign.Center)
                    MarqueeText(live?.second ?: shown.shownName, style, scheme.onSurface, Modifier.padding(top = 4.dp))
                    val under = if (live != null) live.first.orEmpty() else shown.tags.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" · ").replaceFirstChar { it.uppercase() }
                    Text(under, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DialControls(shown, sounds, sounds && d.buffering, { if (on || coming) onToggle() else onPlay(shown) }, onStep, Modifier.padding(top = 16.dp, bottom = if (tablet) 20.dp else 28.dp))
            }
        }
        }
    }
}

/** A station on the dial: smaller and quieter the farther it is; the one on air with its song's cover over its logo. */
@Composable
private fun Dialled(s: RadioStation, cover: ArtworkRef?, side: Dp, far: () -> Float, label: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val seen by animateFloatAsState(if (cover != null) 1f else 0f, tween(500), label = "dialCover")
    var last by remember { mutableStateOf(cover) }
    LaunchedEffect(cover) { if (cover != null) last = cover }
    Box(
        Modifier.size(side)
            .graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; val f = far().coerceAtMost(1f); val k = 1f - 0.26f * f; scaleX = k; scaleY = k; alpha = 1f - 0.45f * f }
            .dropShadow(shape, Shadow(radius = 24.dp, color = Color.Black, alpha = 0.4f, offset = DpOffset(0.dp, 8.dp)))
            .clip(shape)
            .then(if (label == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick))
            .semantics { contentDescription = s.shownName },
    ) {
        // (Not under its cover: at the sides, half clear, it showed through.)
        if (seen < 1f) Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.RadioIcon, iconBehind = false)
        last?.let { c -> if (seen > 0f) Artwork(c, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = seen }, size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), transparentPlaceholder = true) }
    }
}

/** The dial's marks, going by under its needle as the stations do. */
@Composable
private fun Ruler(pager: PagerState, scheme: ColorScheme, modifier: Modifier) = Canvas(modifier) {
    val step = 11.dp.toPx(); val mid = size.width / 2; val per = 12
    val go = pager.place() * per; val n = (mid / step).toInt() + 1
    for (k in floor(go).toInt() - n..floor(go).toInt() + n + 1) {
        val x = mid + (k - go) * step; val near = 1f - abs(x - mid) / mid
        if (near <= 0f) continue
        val station = k.mod(per) == 0; val half = k.mod(per / 2) == 0
        drawLine(
            scheme.onSurface.copy(alpha = (if (station) 0.9f else if (half) 0.6f else 0.32f) * near),
            Offset(x, size.height), Offset(x, size.height - (if (station) 22.dp else if (half) 16.dp else 11.dp).toPx()), 2.dp.toPx(), StrokeCap.Round,
        )
    }
    drawLine(scheme.primary, Offset(mid, 2.dp.toPx()), Offset(mid, size.height), 4.dp.toPx(), StrokeCap.Round)
}

/** The player's own buttons, with the timer and the devices at their sides (Jorge, 8-nov: Radio has no other player on the tablet). */
@Composable
private fun DialControls(s: RadioStation, playing: Boolean, buffering: Boolean, onToggle: () -> Unit, onStep: (Int) -> Unit, modifier: Modifier) {
    var timer by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf(false) }
    if (timer) com.rubengb.kalena.ui.player.SleepTimerDialog(onDismiss = { timer = false })
    if (devices) OutputCardDialog(onDismiss = { devices = false })
    val state = remember(s, playing, buffering) { PlayerUiState(connected = true, current = Radio.song(s), isPlaying = playing, playWhenReady = playing, isBuffering = buffering, hasNext = true, hasPrevious = true) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton48("bedtime", "Temporizador") { timer = true }
        // Galaxy: the player's own buttons (glass circles, white play), as Jorge asked.
        if (com.rubengb.kalena.ui.player.LocalGalaxyPlayer.current) com.rubengb.kalena.ui.player.TransportControls(
            state, onShuffle = {}, onPrevious = { onStep(-1) }, onPlayPause = onToggle, onNext = { onStep(1) }, onRepeat = {},
            modifier = Modifier.width(236.dp), large = true, scale = 0.86f, showShuffleRepeat = false, scrub = false, gaps = false,
        ) else MaterialTransport(state, onPrevious = { onStep(-1) }, onPlayPause = onToggle, onNext = { onStep(1) }, modifier = Modifier.width(236.dp), scale = 0.86f, previousLabel = "Emisora anterior", nextLabel = "Emisora siguiente", scrub = false)
        IconButton48("speaker_group", "Dispositivos") { devices = true }
    }
}

/** The aurora's tones, made again only when its colour changes (not every frame). */
private class AuroraTones {
    private var last = Color.Unspecified; private var tones: List<Color> = emptyList()
    fun of(c: Color): List<Color> { if (c != last) { last = c; tones = playerTones(c) }; return tones }
}

/** The texts on the page under the stage: Galaxy's page is black in both themes, so they are light there. */
@Composable
private fun onPage(variant: Boolean = false): Color =
    if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) Color.White.copy(alpha = if (variant) 0.7f else 1f)
    else if (variant) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
