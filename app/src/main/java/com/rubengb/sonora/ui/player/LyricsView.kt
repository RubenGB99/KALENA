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
        Text(
            text,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = fontSize, lineHeight = fontSize * 1.25f, fontWeight = FontWeight.ExtraBold),
            color = if (isActive && wordSync && line.cues.isNotEmpty()) Color.Unspecified else color,
            modifier = Modifier.scale(scale),
        )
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
 * Small preview of the lyrics under the cover of the full player: the current line (or the
 * first ones when the lyrics are not synced) and the next one, in a soft glass card. Tapping it
 * opens the full lyrics. Uses the same lyrics (and offline cache) as the lyrics panel; nothing
 * is shown when the song has no lyrics.
 */
@Composable
fun LyricsPreview(song: Song, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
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
        val position by container.player.position.collectAsStateWithLifecycle()
        val texts = remember(l) { l.lines.map { it.text }.withIndex().filter { it.value.isNotBlank() } }
        // Index (in [texts]) of the line to show first.
        val first = if (l.sync == LyricsSync.NONE) 0 else {
            val active = l.activeLineIndex(position)
            texts.indexOfFirst { it.index >= active }.coerceAtLeast(0)
        }
        val current = texts.getOrNull(first)?.value.orEmpty()
        val next = texts.getOrNull(first + 1)?.value
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .androidxClip()
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(role = Role.Button, onClickLabel = "Ver letra completa", onClick = onOpen)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = current to next,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(com.rubengb.sonora.ui.theme.KalenaMotion.enter()) +
                        androidx.compose.animation.slideInVertically(com.rubengb.sonora.ui.theme.KalenaMotion.enter()) { it / 2 }) togetherWith
                        androidx.compose.animation.fadeOut(com.rubengb.sonora.ui.theme.KalenaMotion.exit(140))
                },
                label = "lyricsPreview",
            ) { (line, following) ->
                Column {
                    Text(
                        line,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    if (following != null) {
                        Text(
                            following,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.androidxClip(): Modifier = this.then(Modifier.clip(com.rubengb.sonora.ui.theme.KalenaShapes.tile))
