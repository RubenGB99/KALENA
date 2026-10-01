package com.rubengb.sonora.ui.player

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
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
import com.rubengb.sonora.data.repository.LyricsResult
import com.rubengb.sonora.domain.model.LyricLine
import com.rubengb.sonora.domain.model.Lyrics
import com.rubengb.sonora.domain.model.LyricsSync
import com.rubengb.sonora.domain.model.Song
import com.rubengb.sonora.ui.components.LoadingState
import com.rubengb.sonora.ui.components.LyricsSkeleton
import com.rubengb.sonora.ui.components.MessageState
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.theme.Sonora

/**
 * Premium lyrics view. Line sync uses Jellyfin's line timestamps; word-by-word highlighting is
 * only used when Jellyfin returned real per-word cues. Tapping a synced line seeks to it.
 */
@Composable
fun LyricsPanel(song: Song, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val container = LocalAppContainer.current
    var result by remember(song.id) { mutableStateOf<LyricsResult?>(null) }
    LaunchedEffect(song.id) { result = container.lyrics.lyricsFor(song) }
    val settings by container.settings.settings.collectAsStateWithLifecycle()

    when (val r = result) {
        null -> LyricsSkeleton(modifier.padding(horizontal = 8.dp))
        is LyricsResult.NotFound -> MessageState(
            Icons.Rounded.FormatQuote,
            "Sin letra",
            if (settings.externalLyrics) "Ni Jellyfin ni la fuente externa tienen la letra de esta canción."
            else "Jellyfin no tiene la letra de esta canción. Puedes añadir archivos .lrc junto a tus canciones o activar una fuente externa en Ajustes.",
            null,
            null,
            modifier,
        )
        is LyricsResult.Error -> MessageState(Icons.Rounded.FormatQuote, "No se pudo cargar la letra", r.error.message, "Reintentar", {
            container.lyrics.invalidate(song.id)
            result = null
        }, modifier)
        is LyricsResult.Found -> SyncedLyrics(
            lyrics = r.lyrics,
            textScale = settings.lyricsTextScale,
            reduceMotion = settings.reduceMotion || !settings.lyricsSmoothScroll,
            highlight = settings.lyricsHighlight,
            karaoke = settings.lyricsKaraoke,
            positionNow = { container.player.currentPositionNow() },
            isPlaying = { container.player.state.value.isPlaying },
            onSeek = { container.player.seekTo(it) },
            modifier = modifier,
            contentPadding = contentPadding,
        )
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
    isPlaying: () -> Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
) {
    val listState = rememberLazyListState()
    // Frame-accurate position only while this panel is visible.
    var position by remember { mutableLongStateOf(positionNow()) }
    LaunchedEffect(lyrics) {
        while (true) {
            withFrameMillis { position = positionNow() }
            if (!isPlaying()) kotlinx.coroutines.delay(250)
        }
    }
    val activeIndex by remember(lyrics) { derivedStateOf { lyrics.activeLineIndex(position) } }
    var userScrollAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) userScrollAt = System.currentTimeMillis()
        }
    }
    val density = LocalDensity.current
    LaunchedEffect(activeIndex) {
        if (lyrics.sync == LyricsSync.NONE || activeIndex < 0) return@LaunchedEffect
        if (System.currentTimeMillis() - userScrollAt < 4_000) return@LaunchedEffect
        val offset = with(density) { -140.dp.roundToPx() }
        if (reduceMotion) listState.scrollToItem(activeIndex, offset) else listState.animateScrollToItem(activeIndex, offset)
    }
    val baseSize = (26 * textScale).sp

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = contentPadding.calculateTopPadding() + 24.dp,
                bottom = contentPadding.calculateBottomPadding() + 160.dp,
            ),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                if (lyrics.sync == LyricsSync.NONE) {
                    Text(
                        line.text,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = (20 * textScale).sp, lineHeight = (28 * textScale).sp),
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                } else {
                    // With highlighting off every line looks the same (the view still follows the song).
                    val isActive = highlight && index == activeIndex
                    val isPast = highlight && index < activeIndex
                    SyncedLine(
                        line = line,
                        isActive = isActive,
                        isPast = isPast,
                        karaokeWords = if (karaoke && isActive) remember(lyrics, index) { lyrics.karaokeWords(index) } else null,
                        wordSync = lyrics.sync == LyricsSync.WORD,
                        positionProvider = { position },
                        fontSize = baseSize,
                        reduceMotion = reduceMotion,
                        onClick = { line.startMs?.let(onSeek) },
                        uniform = !highlight,
                    )
                }
            }
        }
        Text(
            buildString {
                append("Letra: ").append(lyrics.source)
                append(
                    when (lyrics.sync) {
                        LyricsSync.WORD -> " · sincronizada palabra por palabra"
                        LyricsSync.LINE -> " · sincronizada por líneas"
                        LyricsSync.NONE -> " · sin sincronizar"
                    }
                )
                if (karaoke && lyrics.karaokeIsApproximate) append(" · karaoke aproximado")
            },
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SyncedLine(
    line: LyricLine,
    isActive: Boolean,
    isPast: Boolean,
    karaokeWords: List<com.rubengb.sonora.domain.model.KaraokeWord>?,
    wordSync: Boolean,
    positionProvider: () -> Long,
    fontSize: androidx.compose.ui.unit.TextUnit,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    uniform: Boolean = false,
) {
    val targetAlpha = when {
        isActive -> 1f
        isPast -> 0.35f
        else -> 0.45f
    }.let { if (uniform) 0.85f else it }
    val color by animateColorAsState(Color.White.copy(alpha = targetAlpha), tween(if (reduceMotion) 0 else 350), label = "lineColor")
    val scale by animateFloatAsState(if (isActive && !reduceMotion) 1.04f else 1f, tween(350), label = "lineScale")
    val text: AnnotatedString = if (isActive && wordSync && line.cues.isNotEmpty()) {
        wordHighlighted(line, positionProvider())
    } else AnnotatedString(line.text.ifBlank { "♪" })

    Box(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = line.startMs != null, role = Role.Button, onClickLabel = "Ir a esta línea", onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val lineStyle = MaterialTheme.typography.headlineSmall.copy(fontSize = fontSize, lineHeight = fontSize * 1.25f, fontWeight = FontWeight.ExtraBold)
        if (!karaokeWords.isNullOrEmpty()) {
            // Karaoke: the line lights up word by word with the voice.
            KaraokeText(
                text = line.text,
                sungChars = { Lyrics.sungChars(karaokeWords, line.text.length, positionProvider()) },
                style = lineStyle,
                modifier = Modifier.scale(scale),
                dimColor = Color.White.copy(alpha = 0.42f),
            )
        } else {
            Text(
                text,
                style = lineStyle,
                color = if (isActive && wordSync && line.cues.isNotEmpty()) Color.Unspecified else color,
                modifier = Modifier.scale(scale),
            )
        }
    }
    Spacer(Modifier.height(2.dp))
}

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
 * Small preview of the lyrics under the cover of the full player: just the line being sung
 * (the first one when the lyrics are not synced), on the player background itself, lighting up
 * word by word in karaoke mode. Tapping it opens the full lyrics. Uses the same lyrics (and
 * offline cache) as the lyrics panel; nothing is shown when the song has no lyrics.
 */
@Composable
fun LyricsPreview(song: Song, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(null) }
    LaunchedEffect(song.id) {
        lyrics = (container.lyrics.lyricsFor(song) as? LyricsResult.Found)?.lyrics?.takeIf { l -> l.lines.any { it.text.isNotBlank() } }
    }
    val l = lyrics
    androidx.compose.animation.AnimatedVisibility(
        visible = l != null,
        enter = androidx.compose.animation.fadeIn(com.rubengb.sonora.ui.theme.KalenaMotion.enter()) +
            androidx.compose.animation.expandVertically(com.rubengb.sonora.ui.theme.KalenaMotion.enter()),
        exit = androidx.compose.animation.fadeOut(com.rubengb.sonora.ui.theme.KalenaMotion.exit()) +
            androidx.compose.animation.shrinkVertically(com.rubengb.sonora.ui.theme.KalenaMotion.exit()),
        modifier = modifier,
    ) {
        if (l == null) return@AnimatedVisibility
        // Frame-accurate position while the preview is visible (smooth karaoke fill).
        var position by remember { mutableLongStateOf(container.player.currentPositionNow()) }
        LaunchedEffect(l) {
            while (true) {
                withFrameMillis { position = container.player.currentPositionNow() }
                if (!container.player.state.value.isPlaying) kotlinx.coroutines.delay(250)
            }
        }
        val index by remember(l) {
            derivedStateOf {
                if (l.sync == LyricsSync.NONE) l.lines.indexOfFirst { it.text.isNotBlank() }
                else {
                    val active = l.activeLineIndex(position).coerceAtLeast(0)
                    // Instrumental gaps (blank lines) keep showing the line that was sung.
                    (active downTo 0).firstOrNull { l.lines[it].text.isNotBlank() }
                        ?: l.lines.indexOfFirst { it.text.isNotBlank() }
                }
            }
        }
        val karaoke = settings.lyricsKaraoke && l.sync != LyricsSync.NONE
        androidx.compose.animation.AnimatedContent(
            targetState = index,
            transitionSpec = {
                (androidx.compose.animation.fadeIn(com.rubengb.sonora.ui.theme.KalenaMotion.enter()) +
                    androidx.compose.animation.slideInVertically(com.rubengb.sonora.ui.theme.KalenaMotion.enter()) { it / 2 }) togetherWith
                    (androidx.compose.animation.fadeOut(com.rubengb.sonora.ui.theme.KalenaMotion.exit(160)) +
                        androidx.compose.animation.slideOutVertically(com.rubengb.sonora.ui.theme.KalenaMotion.exit(160)) { -it / 2 })
            },
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Ver letra completa", onClick = onOpen)
                .padding(top = 6.dp, bottom = 2.dp),
            label = "lyricsPreview",
        ) { i ->
            val line = l.lines.getOrNull(i)?.text.orEmpty()
            val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            if (karaoke) {
                val words = remember(l, i) { l.karaokeWords(i) }
                KaraokeText(
                    text = line,
                    sungChars = { Lyrics.sungChars(words, line.length, position) },
                    style = style,
                    maxLines = 1,
                    dimColor = Color.White.copy(alpha = 0.45f),
                )
            } else {
                Text(
                    line,
                    style = style,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Karaoke line: the words fill with light from left to right as they are sung (a soft-edged
 * wipe that follows the voice inside each word, across wrapped lines). [sungChars] is read in
 * the draw phase only, so the fill animates every frame without recomposing.
 */
@Composable
fun KaraokeText(
    text: String,
    sungChars: () -> Float,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    dimColor: Color = Color.White.copy(alpha = 0.38f),
    litColor: Color = Color.White,
    maxLines: Int = Int.MAX_VALUE,
) {
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val feather = with(LocalDensity.current) { 10.dp.toPx() }
    Box(modifier) {
        Text(
            text,
            style = style,
            color = dimColor,
            maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            onTextLayout = { layout = it },
        )
        Text(
            text,
            style = style,
            color = litColor,
            maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    val l = layout ?: return@drawWithContent
                    val f = sungChars()
                    if (f <= 0f) return@drawWithContent
                    drawContent()
                    // Keep only the sung part: a mask per visual line, with a soft edge.
                    for (i in 0 until l.lineCount) {
                        val start = l.getLineStart(i)
                        val end = l.getLineEnd(i, visibleEnd = true)
                        val top = l.getLineTop(i)
                        val bottom = l.getLineBottom(i)
                        val left = l.getLineLeft(i)
                        val right = l.getLineRight(i)
                        val x = when {
                            f >= end -> right + feather
                            f <= start -> left - feather
                            else -> {
                                val c = f.toInt().coerceIn(start, (end - 1).coerceAtLeast(start))
                                val x0 = l.getHorizontalPosition(c, usePrimaryDirection = true)
                                val x1 = l.getHorizontalPosition((c + 1).coerceAtMost(text.length), usePrimaryDirection = true)
                                x0 + (x1 - x0) * (f - c)
                            }
                        }
                        // Opaque up to the fill point, fading over [feather], transparent after.
                        drawRect(
                            brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                0f to Color.Black,
                                1f to Color.Transparent,
                                startX = x - feather / 2f,
                                endX = x + feather / 2f,
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                            size = androidx.compose.ui.geometry.Size(size.width, bottom - top),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    }
                    // Anything outside the text lines (line spacing) is masked out too.
                    val lastBottom = l.getLineBottom(l.lineCount - 1)
                    if (lastBottom < size.height) {
                        drawRect(
                            Color.Transparent,
                            topLeft = androidx.compose.ui.geometry.Offset(0f, lastBottom),
                            size = androidx.compose.ui.geometry.Size(size.width, size.height - lastBottom),
                            blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
                        )
                    }
                },
        )
    }
}
