package com.rubengb.kalena.ui.player

import androidx.compose.ui.layout.layout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.LyricsSkeleton
import com.rubengb.kalena.ui.components.MessageState
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Premium lyrics view. Line sync uses Jellyfin's line timestamps; word-by-word highlighting is
 * only used when Jellyfin returned real per-word cues. Tapping a synced line seeks to it.
 */
/** The lyrics of a song as shown (Jellyfin's, then better ones), and their translation when on. */
class LyricsState(val result: LyricsResult?, val translation: List<String?>?, val settled: Boolean)

/**
 * Loads [song]'s lyrics (the copy on the device at once, then Jellyfin's, then better ones from
 * the internet) and, with «Traducir letras» on, their translation streamed line by line from the
 * one being sung. Shared by every lyrics view, so they all show the same thing.
 */
@Composable
fun rememberLyricsState(song: Song): LyricsState {
    val container = LocalAppContainer.current
    // Jorge, 9-nov: changing song, the lyrics' card stood empty a moment. The lyrics of the songs
    // around (see PrefetchLyrics) and of those seen lately are in memory: they show at once.
    var result by remember(song.id) { mutableStateOf<LyricsResult?>(LyricsMemory.get(song.id)?.let { LyricsResult.Found(it) }) }
    // The lyrics are as they stay (Jellyfin's, or better ones from the internet): only then is a
    // new translation asked, so it is made once and not again for each version shown on the way.
    var settled by remember(song.id) { mutableStateOf(false) }
    // Loaded again when a version is picked or the lyrics are edited by hand.
    val revision by container.lyrics.revision.collectAsStateWithLifecycle()
    LaunchedEffect(song.id, revision) {
        // The copy on the device at once; then as Jellyfin has them (edited on another device).
        container.lyrics.onDevice(song)?.let { result = LyricsResult.Found(it) }
        val jellyfin = container.lyrics.lyricsFor(song)
        result = jellyfin
        // Better ones from the internet (by syllables, word by word…), when there are.
        container.lyrics.better(song, (jellyfin as? LyricsResult.Found)?.lyrics)?.let { result = LyricsResult.Found(it) }
        settled = true
        (result as? LyricsResult.Found)?.let { LyricsMemory.put(song.id, it.lyrics) }
    }
    // «Traducir letras» (Rubén, 16-oct): Spanish under each line, with the button over the lyrics.
    val translate by container.translator.enabled.collectAsStateWithLifecycle()
    val shown = (result as? LyricsResult.Found)?.lyrics
    val messenger = com.rubengb.kalena.ui.navigation.LocalMessenger.current
    val translation by androidx.compose.runtime.produceState<List<String?>?>(null, song.id, shown, translate, settled) {
        if (!translate || shown == null) {
            value = null
            return@produceState
        }
        // Already made (ahead, while the song played): at once.
        val ready = container.translator.ready(song.id, shown)
        if (ready != null) {
            value = ready.lines.takeUnless { ready.alreadySpanish }
            return@produceState
        }
        // Nothing of another song or version meanwhile.
        value = null
        if (!settled) return@produceState
        val t = container.translator.translate(song.id, shown)
        value = when (t) {
            is com.rubengb.kalena.data.lyrics.LyricsTranslator.Result.Done -> {
                if (t.translation.alreadySpanish) messenger.show("La letra ya está en español")
                t.translation.lines.takeUnless { t.translation.alreadySpanish }
            }
            is com.rubengb.kalena.data.lyrics.LyricsTranslator.Result.Failed -> { messenger.show(t.message); null }
        }
    }
    // «Sincronizar letra» (3.6.8): the times as adjusted for this song (the translation and the
    // lyrics kept here are the unmoved ones).
    val offsets by container.lyricsOffsets.offsets.collectAsStateWithLifecycle()
    LaunchedEffect(song.id) { container.lyricsOffsets.refresh(song.id) }
    val offset = offsets[song.id] ?: 0L
    val moved = remember(result, offset) { (result as? LyricsResult.Found)?.takeIf { offset != 0L }?.let { LyricsResult.Found(it.lyrics.shifted(offset)) } ?: result }
    return LyricsState(moved, translation, settled)
}

@Composable
fun LyricsPanel(song: Song, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val container = LocalAppContainer.current
    val lyricsState = rememberLyricsState(song)
    var result by remember(song.id, lyricsState.result) { mutableStateOf(lyricsState.result) }
    val translation = lyricsState.translation
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val spotifyLook = settings.lyricsLook == com.rubengb.kalena.data.settings.LyricsLook.SPOTIFY
    // As Spotify, the lines not sung in a light tone of the cover (Jorge's video of 22-dic, Spotify's
    // peach on Go Easy's orange); only the text, the background stays.
    val spotifyTint = if (spotifyLook) spotifyInk(com.rubengb.kalena.ui.theme.rememberArtworkColors(song.artwork).vibrant) else Color.White
    when (val r = result) {
        null -> LyricsSkeleton(modifier.padding(horizontal = 8.dp))
        is LyricsResult.NotFound -> MessageState(
            Icons.Rounded.FormatQuote,
            "Sin letra",
            if (settings.onlineLyrics) "Ni Jellyfin ni las fuentes de internet tienen la letra de esta canción."
            else "Jellyfin no tiene la letra de esta canción. Puedes añadir archivos .lrc junto a tus canciones o activar la búsqueda en internet en Ajustes → Letras.",
            null,
            null,
            modifier,
            onGlass = true,
        )
        is LyricsResult.Error -> MessageState(Icons.Rounded.FormatQuote, "No se pudo cargar la letra", r.error.message, "Reintentar", {
            container.lyrics.invalidate(song.id)
            result = null
        }, modifier, onGlass = true)
        is LyricsResult.Found -> SyncedLyrics(
            lyrics = r.lyrics,
            // «Aspecto de la letra» as Spotify (Jorge, 21-dic): only the text changes, the background stays.
            textScale = settings.lyricsTextScale * if (spotifyLook) SPOTIFY_SCALE else 1f,
            reduceMotion = settings.reduceMotion || !settings.lyricsSmoothScroll,
            highlight = settings.lyricsHighlight,
            // Karaoke only with real word timings: line-synced lyrics are never filled by estimate.
            // Galaxy: line by line, as Spotify (Jorge, 10-nov), never by words or syllables (Material's).
            karaoke = settings.lyricsKaraoke && r.lyrics.sync == LyricsSync.WORD && !com.rubengb.kalena.ui.theme.Sonora.visual.galaxy,
            positionNow = { container.player.currentPositionNow() },
            positionAt = { container.player.voicePosition(it) },
            isPlaying = { container.player.state.value.isPlaying },
            onSeek = { container.player.seekTo(it) },
            modifier = modifier,
            contentPadding = contentPadding,
            translation = translation,
            spotify = spotifyLook,
            spotifyTint = spotifyTint,
        )
    }
}

/** Where the line being sung starts, below the top of the lyrics (measured on Apple Music). */
private val ACTIVE_LINE_TOP = 24.dp

/** How long before a line the view goes to it (Apple Music, measured by Rubén on 17-dic; Material's `SCROLL_LEAD_MS`). */
private const val SCROLL_LEAD_MS = 500L

/** «Aspecto de la letra» as Spotify: the text this much of Apple's size (Spotify's on the same tablet, Jorge's video of 21-dic). */
private const val SPOTIFY_SCALE = 0.8f

/** As Spotify: the line being sung this much bigger (measured on Spotify in Jorge's video of 22-dic: ~1,2 times the other lines). */
private const val SPOTIFY_ACTIVE_GROW = 1.2f

/** As Spotify: where the line being sung sits, as a share of the height from the top (Jorge's video: ~0,4). */
private const val SPOTIFY_LINE_AT = 0.38f

/**
 * As Spotify, the colour of the lines not being sung: clearly the song's colour (Spotify's peach on an orange
 * cover), not near-white as at 32 % (Jorge's video of 22-dic: the line sung hardly stood out), lifted toward
 * white only as far as it takes to read well on the dark player.
 */
fun spotifyInk(tone: Color): Color {
    var c = androidx.compose.ui.graphics.lerp(Color.White, tone, 0.62f)
    var k = 0
    while (c.luminance() < 0.42f && k < 8) { c = androidx.compose.ui.graphics.lerp(c, Color.White, 0.18f); k++ }
    return c
}

/** Background vocals: their size against the line's, and their distance from it (Apple Music). */
private const val BACKGROUND_SIZE = 0.65f
private val BACKGROUND_GAP = 14.dp
private val BACKGROUND_AFTER = 4.dp
private const val BACKGROUND_DIM = 0.28f
private const val BACKGROUND_LIT = 0.47f

/** Height of the fade at the top of the lyrics. */
private val TOP_FADE = 40.dp

/** Galaxy: height of the fade where the lyrics meet the controls. */
private val BOTTOM_FADE = 56.dp

/**
 * Room the lyrics may draw beyond their sides: the fade's layer cuts whatever goes outside it, and
 * a lit line's glow and its growing letters go a little past the left edge (the «f» of «faster»
 * came out cut straight, Rubén's video of 12-oct). The list is this much wider on each side and
 * its text stays exactly where it was.
 */
private val SIDE_BLEED = 20.dp

/**
 * How lines away from the one being sung look in Apple Music (Rubén's recordings of 12-oct):
 * each line further away is dimmer, the next one as dim as the unsung part of the current line.
 * Apple also blurs the far ones a little: Galaxy too since 21-dic (Jorge; on 12-oct he had asked for none).
 */
private fun depthAlpha(depth: Int): Float = 0.34f * Math.pow(0.8, (depth - 1).coerceAtLeast(0).toDouble()).toFloat()

/**
 * Size of the lyrics text for the text-size setting: 33 at "Normal", the size of Apple Music's
 * on the same phone (measured side by side on Rubén's recordings of 13-oct: same cap height).
 */
private fun baseSizeFor(textScale: Float) = (33 * textScale).sp

/** What the lyrics list shows: a line, or the "•••" of an instrumental pause. */
private sealed interface LyricEntry {
    val key: String

    data class Line(val index: Int) : LyricEntry {
        override val key get() = "l$index"
    }

    data class Pause(val gap: com.rubengb.kalena.domain.model.LyricGap) : LyricEntry {
        override val key get() = "g${gap.beforeLine}"
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    textScale: Float,
    reduceMotion: Boolean,
    highlight: Boolean,
    karaoke: Boolean,
    positionNow: () -> Long,
    /** The place for the frame at its time ([com.rubengb.kalena.player.VoiceClock]). */
    positionAt: (Long) -> Long = { positionNow() },
    isPlaying: () -> Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
    /** «Traducir letras»: the Spanish of each line (by index), or null. */
    translation: List<String?>? = null,
    /** «Aspecto de la letra» as Spotify: every line easy to read, no blur, no half second ahead. */
    spotify: Boolean = false,
    /** As Spotify: the colour of the lines not being sung. */
    spotifyTint: Color = Color.White,
) {
    val listState = rememberLazyListState()
    // Frame-accurate position only while this panel is visible.
    var position by remember { mutableLongStateOf(positionNow()) }
    LaunchedEffect(lyrics) {
        while (true) {
            withFrameMillis { t -> position = positionAt(t) }
            if (!isPlaying()) kotlinx.coroutines.delay(250)
        }
    }
    val activeIndex by remember(lyrics) { derivedStateOf { lyrics.activeLineIndex(position) } }
    // Instrumental pauses ("•••") sit between the lines they separate; empty lines are not shown.
    val gaps = remember(lyrics) { lyrics.gaps() }
    val entries = remember(lyrics, gaps) {
        buildList {
            lyrics.lines.forEachIndexed { i, line ->
                gaps.firstOrNull { it.beforeLine == i }?.let { add(LyricEntry.Pause(it)) }
                if (lyrics.sync == LyricsSync.NONE || com.rubengb.kalena.domain.model.Lyrics.hasWords(line.text)) add(LyricEntry.Line(i))
            }
        }
    }
    val activeGap by remember(lyrics) { derivedStateOf { Lyrics.gapAt(gaps, position) } }
    // A line whose last word is still held stays lit with the next one, and the view waits for it.
    val ends = remember(lyrics) { lyrics.sungEnds() }
    val firstLit by remember(lyrics, highlight, spotify) {
        // As Spotify (Jorge's video of 22-dic): one line lit and the view goes to it as soon as it starts, no
        // waiting for the last word of the one before (it went ~1,4 s late).
        derivedStateOf { if (highlight && activeGap == null && !spotify) Lyrics.heldFrom(ends, activeIndex, position) else activeIndex }
    }
    // Entry the view follows: the pause playing, or the first line still being sung. Half a second
    // ahead, as Apple Music and Material's (3.7.5; Jorge, 21-dic, «letra como Apple Music»): the view
    // is already there when the line starts; the lines light at their real time.
    // Galaxy only, not in the car; in a pause the view stays on its «•••» to its end (no early jump past
    // them, review of 21-dic). The where-to (an index) is worked out apart, so the list's entries are
    // searched only when it changes, not on every frame.
    val lead = Sonora.visual.galaxyNew && !spotify
    val aheadLine by remember(lyrics, highlight, lead) {
        derivedStateOf {
            if (!lead || activeGap != null) return@derivedStateOf null
            val ahead = position + SCROLL_LEAD_MS
            if (Lyrics.gapAt(gaps, ahead) != null) return@derivedStateOf null
            val activeA = lyrics.activeLineIndex(ahead)
            if (highlight) Lyrics.heldFrom(ends, activeA, ahead) else activeA
        }
    }
    val followed by remember(lyrics) {
        derivedStateOf {
            val litA = aheadLine ?: firstLit
            activeGap?.let { g -> entries.indexOfFirst { it is LyricEntry.Pause && it.gap == g } }
                ?: entries.indexOfLast { it is LyricEntry.Line && it.index <= litA }
        }
    }
    // Place of each line among the shown lines (how far apart two lines look); a line that is not
    // shown (empty) takes the place of the one before it.
    val rank = remember(entries) {
        val shown = entries.mapNotNullTo(HashSet()) { (it as? LyricEntry.Line)?.index }
        var k = -1
        IntArray(lyrics.lines.size) { i -> if (i in shown) ++k else k.coerceAtLeast(0) }
    }
    // Only the finger counts (the view's own scrolling does not): while reading on your own and
    // 4 s after, the view stays where you left it and every line looks the same; then it goes back.
    var browsing by remember { mutableStateOf(false) }
    // A new song: followed from the start, even if the last lyrics were being read by hand (3.8.15).
    LaunchedEffect(lyrics) { browsing = false }
    LaunchedEffect(listState) {
        var settle: kotlinx.coroutines.Job? = null
        listState.interactionSource.interactions.collect { i ->
            when (i) {
                is androidx.compose.foundation.interaction.DragInteraction.Start -> {
                    settle?.cancel()
                    browsing = true
                }
                is androidx.compose.foundation.interaction.DragInteraction.Stop,
                is androidx.compose.foundation.interaction.DragInteraction.Cancel -> {
                    settle?.cancel()
                    settle = launch {
                        kotlinx.coroutines.delay(4_000)
                        browsing = false
                    }
                }
            }
        }
    }
    val density = LocalDensity.current
    val cascade = remember { LineCascade() }
    LaunchedEffect(followed, browsing) {
        if (lyrics.sync == LyricsSync.NONE || followed < 0 || browsing) return@LaunchedEffect
        // The line being sung sits near the top, with the one before it above (Apple Music).
        // As Spotify (Jorge's video of 22-dic): the line being sung at about two fifths of the height.
        val offset = if (spotify) -(listState.layoutInfo.viewportSize.height * SPOTIFY_LINE_AT).toInt()
            else with(density) { -ACTIVE_LINE_TOP.roundToPx() }
        if (reduceMotion) listState.scrollToItem(followed, offset) else cascade.follow(listState, followed, offset)
    }
    val dotSize = with(density) { (baseSizeFor(textScale).toPx() * 0.42f).toDp() }
    val baseSize = baseSizeFor(textScale)

    Column(modifier.fillMaxSize()) {
        val galaxyFade = LocalGalaxyPlayer.current
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .bleedSideways(SIDE_BLEED)
                // The line before the one being sung fades out under the top edge (Apple Music).
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (lyrics.sync == LyricsSync.NONE) return@drawWithContent
                    val fade = (TOP_FADE.toPx() / size.height).coerceIn(0f, 0.5f)
                    // Galaxy (Jorge's note of 22-oct, G5): the controls stay, so the lyrics also fade into them.
                    val bottom = if (galaxyFade) (BOTTOM_FADE.toPx() / size.height).coerceIn(0f, 0.5f) else 0f
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.Transparent,
                            fade to Color.Black,
                            1f - bottom to Color.Black,
                            1f to (if (galaxyFade) Color.Transparent else Color.Black),
                        ),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
            contentPadding = PaddingValues(
                // The lyrics start where the cover above them does (as in Apple Music).
                start = SIDE_BLEED,
                end = 24.dp + SIDE_BLEED,
                top = contentPadding.calculateTopPadding() + 24.dp,
                // Galaxy (Jorge's list of 24-oct, G7): at the end of the song the lyrics stop rising;
                // the last line stays down, just above the fade into the controls, instead of
                // going up to the middle and leaving a big black gap. The list cannot scroll past
                // its end, so the line being followed simply moves down over the last few lines.
                bottom = contentPadding.calculateBottomPadding() + if (galaxyFade) BOTTOM_FADE + 8.dp else 160.dp,
            ),
        ) {
            items(entries.size, key = { entries[it].key }) { e ->
              // The lines under the one being sung follow the list a moment later (a cascade).
              androidx.compose.foundation.layout.Box(Modifier.graphicsLayer { translationY = cascade.lag(e) }) {
                val entry = entries[e]
                if (entry is LyricEntry.Pause) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = activeGap == entry.gap,
                        enter = androidx.compose.animation.expandVertically(com.rubengb.kalena.ui.theme.KalenaMotion.enter()) +
                            androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.KalenaMotion.enter()),
                        exit = androidx.compose.animation.shrinkVertically(com.rubengb.kalena.ui.theme.KalenaMotion.exit()) +
                            androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.KalenaMotion.exit()),
                        label = "interlude",
                    ) {
                        InterludeDots(
                            gap = entry.gap,
                            positionMs = { position },
                            dot = dotSize,
                            modifier = Modifier.padding(vertical = 12.dp),
                            motion = !Sonora.visual.reduceMotion,
                        )
                    }
                    return@Box
                }
                val index = (entry as LyricEntry.Line).index
                val line = lyrics.lines[index]
                if (lyrics.sync == LyricsSync.NONE) {
                    Column(Modifier.padding(vertical = 2.dp)) {
                        Text(
                            line.text,
                            style = com.rubengb.kalena.ui.theme.lyricsStyle(MaterialTheme.typography.titleLarge.copy(fontSize = (25 * textScale).sp, lineHeight = (33 * textScale).sp)),
                            color = Color.White.copy(alpha = 0.9f),
                        )
                        translation?.getOrNull(index)?.let { TranslatedLine(it, (25 * textScale).sp, 1f) }
                    }
                } else {
                    // With highlighting off every line looks the same (the view still follows the song).
                    val inPause = activeGap != null
                    // (A line in between that has already ended is not lit: Lyrics.heldLines, 17-dic.)
                    val isActive = highlight && !inPause && index in firstLit..activeIndex &&
                        (index == activeIndex || ends.getOrNull(index)?.let { it > position } == true)
                    // How many lines away from the ones being sung (or from the pause).
                    val depth = when {
                        !highlight || browsing || isActive -> 0
                        index > activeIndex -> if (activeIndex < 0) rank[index] + 1 else rank[index] - rank[activeIndex]
                        inPause -> rank[activeIndex] - rank[index] + 1
                        else -> rank[firstLit] - rank[index]
                    }
                    SyncedLine(
                        line = line,
                        isActive = isActive,
                        depth = depth,
                        // In a pause, the line coming stays sharp (as Material's, review of 21-dic).
                        blurDepth = if (inPause && index > activeIndex && activeIndex >= 0 && rank[index] - rank[activeIndex] == 1) 0 else depth,
                        karaokeWords = if (karaoke && isActive) remember(lyrics, index) { lyrics.karaokeWords(index) } else null,
                        backgroundWords = if (karaoke && isActive) remember(lyrics, index) { lyrics.backgroundWords(index) } else null,
                        // As Spotify, the whole line lights at once.
                        wordSync = lyrics.sync == LyricsSync.WORD && !spotify,
                        glow = lyrics.sync == LyricsSync.WORD,
                        positionProvider = { position },
                        fontSize = baseSize,
                        reduceMotion = reduceMotion,
                        // A tap plays from the verse and the view follows the song again at once (3.8.15, both styles).
                        onClick = { line.startMs?.let { onSeek(it); browsing = false } },
                        uniform = !highlight,
                        translation = translation?.getOrNull(index),
                        spotify = spotify,
                        spotifyTint = spotifyTint,
                    )
                }
              }
            }
        }
    }
}

/**
 * The move to the next line, as in Apple Music (Rubén's recordings of 12-oct): the list glides up
 * and each line under the one being sung follows it a moment later than the one above, so the
 * lyrics flow like a cascade instead of moving as one block. The list itself scrolls (nothing is
 * left out of it); the lag is only drawn. Touching the list stops it, as before.
 */
@androidx.compose.runtime.Stable
private class LineCascade {
    private var distance by androidx.compose.runtime.mutableFloatStateOf(0f)
    private var elapsed by androidx.compose.runtime.mutableFloatStateOf(Float.MAX_VALUE)
    private var base = 0

    /** How far behind the list entry [index] is drawn now (only the ones below the line followed). */
    fun lag(index: Int): Float {
        val rank = index - base
        if (rank <= 0 || elapsed >= TOTAL_MS) return 0f
        val delay = minOf(rank, MAX_RANK) * STAGGER_MS
        return distance * (progress(elapsed) - progress(elapsed - delay))
    }

    /** Scrolls to [index] (placed [offset] like animateScrollToItem would) with the cascade. */
    suspend fun follow(list: androidx.compose.foundation.lazy.LazyListState, index: Int, offset: Int) {
        val target = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        if (target == null) {
            // Far away (a seek, a new song): straight there.
            elapsed = Float.MAX_VALUE
            list.scrollToItem(index, offset)
            return
        }
        // How far the list has to move: measured by going there and coming back at once
        // (nothing is drawn in between).
        val before = target.offset
        list.scrollToItem(index, offset)
        val after = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.offset ?: before
        val d = (before - after).toFloat()
        list.scrollBy(-d)
        if (kotlin.math.abs(d) < 1f) return
        distance = d
        base = index
        try {
            var done = 0f
            list.scroll {
                val clock = androidx.compose.animation.core.Animatable(0f)
                clock.animateTo(TOTAL_MS, androidx.compose.animation.core.tween(TOTAL_MS.toInt(), easing = androidx.compose.animation.core.LinearEasing)) {
                    elapsed = value
                    val step = d * progress(value) - done
                    done += scrollBy(step)
                }
            }
        } finally {
            elapsed = Float.MAX_VALUE
        }
    }

    private fun progress(t: Float): Float =
        // As Apple Music (13-oct recordings, 60 fps): a gentle start of about 60 ms, quick in the
        // middle and a long, soft landing; not a jump in the first frame.
        MOVE_EASING.transform((t / MOVE_MS).coerceIn(0f, 1f))

    private companion object {
        /** The list's own move… */
        const val MOVE_MS = 400f
        val MOVE_EASING = androidx.compose.animation.core.CubicBezierEasing(0.33f, 0f, 0.22f, 1f)
        /** …each line below starts this much after the one above… */
        const val STAGGER_MS = 35f
        /** …counting up to this many lines (further down they all follow together). */
        const val MAX_RANK = 6
        const val TOTAL_MS = MOVE_MS + MAX_RANK * STAGGER_MS
    }
}

@Composable
private fun SyncedLine(
    line: LyricLine,
    isActive: Boolean,
    depth: Int,
    /** How far it is for the blur (the line coming in a pause is sharp). */
    blurDepth: Int = depth,
    karaokeWords: List<com.rubengb.kalena.domain.model.KaraokeWord>?,
    backgroundWords: List<com.rubengb.kalena.domain.model.KaraokeWord>?,
    wordSync: Boolean,
    glow: Boolean,
    positionProvider: () -> Long,
    fontSize: androidx.compose.ui.unit.TextUnit,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    uniform: Boolean = false,
    translation: String? = null,
    spotify: Boolean = false,
    spotifyTint: Color = Color.White,
) {
    val targetAlpha = when {
        uniform -> 0.85f
        isActive -> 1f
        // As Spotify (Jorge, 21/22-dic): the other lines all alike, easy to read, in the cover's tone.
        spotify -> 0.92f
        else -> depthAlpha(depth)
    }
    val color by animateColorAsState((if (spotify && !isActive) spotifyTint else Color.White).copy(alpha = targetAlpha), tween(if (reduceMotion) 0 else 350), label = "lineColor")
    // As Spotify: the line being sung clearly bigger than the rest (its size, not a zoom, so it wraps).
    val spotifyGrow by animateFloatAsState(if (spotify && isActive) SPOTIFY_ACTIVE_GROW else 1f, tween(if (reduceMotion) 0 else 250), label = "spotifyGrow")
    // The duet's second voice on the right, as Apple Music (3.6.95, Rubén, 15-dic).
    val right = line.voice == 2
    val align = if (right) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start
    // The line being sung is a touch bigger, growing from its own edge (Apple Music: +2 %).
    val scale by animateFloatAsState(if (isActive && !reduceMotion && !spotify) 1.02f else 1f, tween(350), label = "lineScale")
    // Galaxy (Jorge, 21-dic, «letra como Apple Music»): the lines not being sung a little blurred, more
    // the further away, as Material's (3.7.5, measured on Rubén's iPhone video); sharp while you move the
    // lyrics by hand (depth 0 then). Android 12 and up.
    val blurOn = Sonora.visual.galaxyNew && !uniform && !spotify
    val blur by animateFloatAsState(
        if (!blurOn) 0f else when (blurDepth) { 0 -> 0f; 1 -> 3f; 2 -> 4.75f; 3 -> 6f; else -> 7f },
        tween(if (reduceMotion) 0 else 350), label = "lineBlur",
    )
    val blurred = Modifier.graphicsLayer {
        val r = blur.dp.toPx()
        renderEffect = if (r < 0.5f || android.os.Build.VERSION.SDK_INT < 31) null
            else androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
    }
    // As Spotify, the line being sung grows as a picture (laid out at the others' size and a little narrower,
    // so grown it still fits): growing by its size pushed the lines under it down (Jorge's video of 22-dic).
    val grow = Modifier
        .then(if (spotify) Modifier.fillMaxWidth(1f / SPOTIFY_ACTIVE_GROW) else Modifier)
        .graphicsLayer {
            scaleX = scale * spotifyGrow
            scaleY = scale * spotifyGrow
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (right) 1f else 0f, 0.5f)
        }
    val text: AnnotatedString = if (isActive && wordSync && line.cues.isNotEmpty()) {
        wordHighlighted(line, positionProvider())
    } else AnnotatedString(line.text.ifBlank { "♪" })

    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = line.startMs != null, role = Role.Button, onClickLabel = "Ir a esta línea", onClick = onClick)
            .padding(vertical = if (spotify) 7.dp else 16.dp)
            .then(blurred),
        horizontalAlignment = if (right) Alignment.End else Alignment.Start,
    ) {
        // Bold, as Apple's (stem against cap height), with its line spacing.
        val size = fontSize
        val lineStyle = com.rubengb.kalena.ui.theme.lyricsStyle(MaterialTheme.typography.headlineSmall.copy(fontSize = size, lineHeight = size * if (spotify) 1.2f else 1.3f, fontWeight = FontWeight.Bold, textAlign = align))
        if (!karaokeWords.isNullOrEmpty()) {
            // Karaoke: the line lights up word by word with the voice.
            KaraokeText(
                text = line.text,
                sungChars = { Lyrics.sungChars(karaokeWords, line.text.length, positionProvider()) },
                style = lineStyle,
                modifier = grow,
                dimColor = Color.White.copy(alpha = 0.34f),
                words = karaokeWords,
                positionMs = positionProvider,
                motion = !Sonora.visual.reduceMotion,
                glow = glow,
            )
        } else {
            Text(
                text,
                style = lineStyle,
                color = if (isActive && wordSync && line.cues.isNotEmpty()) Color.Unspecified else color,
                modifier = grow,
            )
        }
        // «Traducir letras»: the Spanish under the line, in Kalena's colour; it lights up with it.
        if (translation != null) TranslatedLine(translation, fontSize, targetAlpha, reduceMotion, align)
        // Background vocals (2.17.0): smaller, under the line, while it is sung (as Apple Music).
        val back = line.background
        if (back != null && back.text.isNotBlank()) {
            androidx.compose.animation.AnimatedVisibility(
                visible = isActive || uniform,
                // The room opens first and the words come in a moment later (Apple Music).
                enter = androidx.compose.animation.expandVertically(tween(if (reduceMotion) 0 else 350, easing = androidx.compose.animation.core.CubicBezierEasing(0.33f, 0f, 0.22f, 1f))) +
                    androidx.compose.animation.fadeIn(tween(if (reduceMotion) 0 else 300, delayMillis = if (reduceMotion) 0 else 150)),
                exit = androidx.compose.animation.shrinkVertically(tween(if (reduceMotion) 0 else 300)) + androidx.compose.animation.fadeOut(tween(if (reduceMotion) 0 else 300)),
                label = "backgroundVocals",
            ) {
                // As Apple Music (Rubén's videos of 13-oct): no parentheses, about 60 % of the line's
                // size, semi-bold, and a little apart from the line above.
                val backStyle = com.rubengb.kalena.ui.theme.lyricsStyle(MaterialTheme.typography.titleMedium.copy(fontSize = fontSize * BACKGROUND_SIZE, lineHeight = fontSize * BACKGROUND_SIZE * 1.3f, fontWeight = FontWeight.SemiBold, textAlign = align), secondary = true)
                val (backText, backWords) = remember(back.text, backgroundWords) { Lyrics.unwrapBackground(back.text, backgroundWords.orEmpty()) }
                if (backWords.isNotEmpty()) {
                    KaraokeText(
                        text = backText,
                        sungChars = { Lyrics.sungChars(backWords, backText.length, positionProvider()) },
                        style = backStyle,
                        modifier = Modifier.padding(top = BACKGROUND_GAP, bottom = BACKGROUND_AFTER),
                        // Much quieter than the line, lit and unlit: measured on Apple Music's recording
                        // (13-oct), unlit 28 % and lit 47 % of white over the background.
                        dimColor = Color.White.copy(alpha = BACKGROUND_DIM),
                        litColor = Color.White.copy(alpha = BACKGROUND_LIT),
                        words = backWords,
                        positionMs = positionProvider,
                        motion = !Sonora.visual.reduceMotion,
                        glow = false,
                    )
                } else {
                    Text(backText, style = backStyle, color = Color.White.copy(alpha = BACKGROUND_LIT), modifier = Modifier.padding(top = BACKGROUND_GAP, bottom = BACKGROUND_AFTER))
                }
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}

/**
 * A line's translation (Rubén, 16-oct): smaller than the line, under it, in Kalena's colour so it
 * is not taken for the original; as lit as its line ([lineAlpha]) and lit with it.
 */
@Composable
private fun TranslatedLine(text: String, lineSize: androidx.compose.ui.unit.TextUnit, lineAlpha: Float, reduceMotion: Boolean = false, align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start) {
    val alpha by androidx.compose.animation.core.animateFloatAsState(
        (lineAlpha * 1.15f).coerceAtMost(1f), tween(if (reduceMotion) 0 else 350), label = "translationAlpha",
    )
    val tint = androidx.compose.ui.graphics.lerp(Sonora.colors.accent, Color.White, 0.35f)
    Text(
        text,
        style = com.rubengb.kalena.ui.theme.lyricsStyle(
            MaterialTheme.typography.titleMedium.copy(fontSize = lineSize * TRANSLATION_SIZE, lineHeight = lineSize * TRANSLATION_SIZE * 1.3f, fontWeight = FontWeight.SemiBold, textAlign = align),
            secondary = true,
        ),
        color = tint.copy(alpha = alpha),
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** A translation's size against its line's. */
private const val TRANSLATION_SIZE = 0.6f

/** Words already sung are bright, the current word fills progressively, the rest are dimmed. */
private fun wordHighlighted(line: LyricLine, position: Long): AnnotatedString = buildAnnotatedString {
    val text = line.text
    var cursor = 0
    val dim = SpanStyle(color = Color.White.copy(alpha = 0.40f))
    val bright = SpanStyle(color = Color.White)
    for (cue in line.cues.sortedBy { it.startChar }) {
        if (cue.startChar > cursor) withStyle(if (position >= cue.startMs) bright else dim) { append(text.substring(cursor, cue.startChar)) }
        val word = text.substring(cue.startChar, cue.endChar)
        val end = cue.endMs ?: (cue.startMs + 600)
        when {
            position >= end -> withStyle(bright) { append(word) }
            position < cue.startMs -> withStyle(dim) { append(word) }
            else -> {
                val progress = ((position - cue.startMs).toFloat() / (end - cue.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                val split = (word.length * progress).toInt().coerceIn(0, word.length)
                withStyle(bright) { append(word.substring(0, split)) }
                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.40f + 0.6f * progress))) { append(word.substring(split)) }
            }
        }
        cursor = cue.endChar
    }
    if (cursor < text.length) withStyle(dim) { append(text.substring(cursor)) }
}

/**
 * Lyrics for the preview under the cover, for [song]: kept from the previous song until the new
 * ones arrive (so the layout does not jump while they load), null when the song has none.
 * Returns the song id they belong to together with the lyrics.
 */
@Composable
fun rememberPreviewLyrics(song: Song): Pair<String, Lyrics>? {
    val container = LocalAppContainer.current
    var current by remember { mutableStateOf<Pair<String, Lyrics>?>(null) }
    val revision by container.lyrics.revision.collectAsStateWithLifecycle()
    LaunchedEffect(song.id, revision) {
        container.lyrics.onDevice(song)?.takeIf { l -> l.lines.any { Lyrics.hasWords(it.text) } }?.let { current = song.id to it }
        val jellyfin = (container.lyrics.lyricsFor(song) as? LyricsResult.Found)?.lyrics
        val found = (container.lyrics.better(song, jellyfin) ?: jellyfin)
            ?.takeIf { l -> l.lines.any { Lyrics.hasWords(it.text) } }
        current = found?.let { song.id to it }
    }
    // «Sincronizar letra» (3.6.8), as [rememberLyricsState].
    val offsets by container.lyricsOffsets.offsets.collectAsStateWithLifecycle()
    LaunchedEffect(song.id) { container.lyricsOffsets.refresh(song.id) }
    val c = current
    val offset = c?.let { offsets[it.first] } ?: 0L
    return remember(c, offset) { if (c == null || offset == 0L) c else c.first to c.second.shifted(offset) }
}

/**
 * Small preview of the lyrics under the cover of the full player: the line being sung (the
 * first one when the lyrics are not synced), up to two text lines so long phrases are readable,
 * on the player background itself, lighting up word by word in karaoke mode. Tapping it opens
 * the full lyrics. Uses the same lyrics (and offline cache) as the lyrics panel.
 */
@Composable
fun LyricsPreview(lyrics: Lyrics, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val l = lyrics
    // Material: the scheme's text colours (in its card), not white over the cover.
    val material = Sonora.visual.material
    val ink = if (material) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.85f)
    val dim = if (material) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.45f)
    // Frame-accurate position while the preview is visible (smooth karaoke fill).
    var position by remember { mutableLongStateOf(container.player.currentPositionNow()) }
    LaunchedEffect(l) {
        while (true) {
            withFrameMillis { t -> position = container.player.voicePosition(t) }
            if (!container.player.state.value.isPlaying) kotlinx.coroutines.delay(250)
        }
    }
    val index by remember(l) {
        derivedStateOf {
            if (l.sync == LyricsSync.NONE) l.lines.indexOfFirst { com.rubengb.kalena.domain.model.Lyrics.hasWords(it.text) }
            else {
                // The line being sung (not one timed early over it, Jorge's Housewife, 8-dic).
                val active = l.previewLineIndex(position).coerceAtLeast(0)
                // Instrumental gaps (blank lines) keep showing the line that was sung.
                (active downTo 0).firstOrNull { com.rubengb.kalena.domain.model.Lyrics.hasWords(l.lines[it].text) }
                    ?: l.lines.indexOfFirst { com.rubengb.kalena.domain.model.Lyrics.hasWords(it.text) }
            }
        }
    }
    // Karaoke only with real word timings (see the full lyrics): never an estimated fill.
    val karaoke = settings.lyricsKaraoke && l.sync == LyricsSync.WORD && !com.rubengb.kalena.ui.theme.Sonora.visual.galaxy
    // During an instrumental pause the preview shows the "•••" instead of the last line.
    val gaps = remember(l) { l.gaps() }
    val pause by remember(l) { derivedStateOf { Lyrics.gapAt(gaps, position) } }
    androidx.compose.animation.AnimatedContent(
        targetState = Triple(l, index, pause),
        transitionSpec = {
            (androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.KalenaMotion.enter()) +
                androidx.compose.animation.slideInVertically(com.rubengb.kalena.ui.theme.KalenaMotion.enter()) { it / 3 }) togetherWith
                (androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.KalenaMotion.exit(160)) +
                    androidx.compose.animation.slideOutVertically(com.rubengb.kalena.ui.theme.KalenaMotion.exit(160)) { -it / 3 })
        },
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Ver letra completa", onClick = onOpen)
            .padding(vertical = 4.dp),
        label = "lyricsPreview",
    ) { (shown, i, gap) ->
        val line = shown.lines.getOrNull(i)?.text.orEmpty()
        val style = com.rubengb.kalena.ui.theme.lyricsStyle(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        if (gap != null) {
            InterludeDots(
                gap = gap,
                positionMs = { position },
                dot = with(LocalDensity.current) { (style.fontSize.toPx() * 0.42f).toDp() },
                dimColor = dim,
                motion = !Sonora.visual.reduceMotion,
            )
        } else if (karaoke) {
            val words = remember(shown, i) { shown.karaokeWords(i) }
            KaraokeText(
                text = line,
                sungChars = { Lyrics.sungChars(words, line.length, position) },
                style = style,
                maxLines = 2,
                dimColor = dim,
                words = words,
                positionMs = { position },
                motion = !Sonora.visual.reduceMotion,
                glow = shown.sync == LyricsSync.WORD,
            )
        } else {
            Text(
                line,
                style = style,
                color = ink,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Lets the lyrics run down to the very bottom of the screen: the list is measured [extra] taller
 * than its slot (into the navigation bar / bottom margin), so lines are not cut above it.
 */
/** Measures [bleed] wider on each side than the room given and spills over both sides by it. */
private fun Modifier.bleedSideways(bleed: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val px = bleed.roundToPx()
        if (!constraints.hasBoundedWidth) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val placeable = measurable.measure(
            constraints.copy(minWidth = constraints.minWidth + 2 * px, maxWidth = constraints.maxWidth + 2 * px),
        )
        layout(placeable.width - 2 * px, placeable.height) { placeable.place(-px, 0) }
    },
)

fun Modifier.extendLyricsBelow(extra: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val px = extra.roundToPx()
        val placeable = measurable.measure(
            if (constraints.hasBoundedHeight) constraints.copy(minHeight = constraints.minHeight + px, maxHeight = constraints.maxHeight + px) else constraints,
        )
        layout(placeable.width, (placeable.height - px).coerceAtLeast(0)) { placeable.place(0, 0) }
    },
)

/** Lyrics already loaded, by song: the last few, for the card to show at once. */
internal object LyricsMemory {
    private val map = android.util.LruCache<String, com.rubengb.kalena.domain.model.Lyrics>(24)
    fun get(id: String): com.rubengb.kalena.domain.model.Lyrics? = map.get(id)
    fun put(id: String, lyrics: com.rubengb.kalena.domain.model.Lyrics) { map.put(id, lyrics) }
}

/**
 * Loads ahead the lyrics of [songs] (the next and the previous one), as the player would, so a
 * swipe or a skip finds them ready. One at a time, after a moment, and not again once known.
 */
@Composable
fun PrefetchLyrics(songs: List<Song>) {
    val container = LocalAppContainer.current
    LaunchedEffect(songs.map { it.id }) {
        kotlinx.coroutines.delay(1_500)
        for (song in songs) {
            if (LyricsMemory.get(song.id) != null) continue
            runCatching {
                var found = container.lyrics.onDevice(song)
                val jellyfin = container.lyrics.lyricsFor(song)
                (jellyfin as? LyricsResult.Found)?.let { found = it.lyrics }
                container.lyrics.better(song, (jellyfin as? LyricsResult.Found)?.lyrics)?.let { found = it }
                found?.let { LyricsMemory.put(song.id, it) }
            }
        }
    }
}
