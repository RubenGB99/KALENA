package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.player.PlayerState
import com.rubengb.kalena.desktop.ui.ListScrollbar
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.domain.model.KaraokeWord
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import kotlinx.coroutines.CancellationException
import kotlin.math.abs

/** The computer's clock (the pictures of the tests put their own). */
internal var pcNow: () -> Long = System::nanoTime

/**
 * The second the music is at, every frame: mpv says it a few times a second, and between them the
 * clock goes on by itself from when it was said, so the words fill without steps. Only read where it is drawn.
 */
@Composable
internal fun rememberClock(state: PlayerState, every: Long = 0, matters: (from: Long, to: Long) -> Boolean = { _, _ -> true }): State<Long> {
    val at = remember { mutableLongStateOf(state.positionMs) }
    // What mpv said last, and when it came.
    val told = remember { longArrayOf(state.positionMs, pcNow()) }
    if (told[0] != state.positionMs) { told[0] = state.positionMs; told[1] = pcNow() }
    val says by rememberUpdatedState(matters)
    LaunchedEffect(state.positionMs, state.playing) { if (!state.playing && (state.positionMs > at.longValue || at.longValue - state.positionMs > 400)) at.longValue = state.positionMs }
    LaunchedEffect(state.current?.id, state.playing, every) {
        if (!state.playing) return@LaunchedEffect
        told[1] = pcNow()
        at.longValue = told[0]
        // [every] so many ms and not at each picture of the screen: the window rests in between, for the mouse.
        // (Said only when something changes with it: each time it is said, the whole window is drawn again.)
        while (every > 0) {
            val t = told[0] + ((pcNow() - told[1]) / 1_000_000).coerceAtMost(2_000)
            if (says(at.longValue, t)) at.longValue = t
            kotlinx.coroutines.delay(every) }
        var exact = told[0].toDouble()
        var before = withFrameNanos { it }
        while (true) withFrameNanos { t ->
            // (Nothing said for two seconds: it waits, the music may be stopped loading.)
            val real = told[0] + ((pcNow() - told[1]) / 1e6).coerceAtMost(2_000.0)
            val step = ((t - before) / 1e6).coerceIn(0.0, 100.0)
            before = t
            // Far from it, a jump; near, it goes on at its pace and joins it softly, never back.
            exact = if (abs(real - exact) > 250) real else maxOf(exact, exact + step + (real - exact - step) * 0.12)
            at.longValue = exact.toLong()
        }
    }
    return at
}

private class ReadLyrics(val lyrics: Lyrics?)

/**
 * The lyrics going with the song, as they are in Jellyfin: by syllables or by words they fill as they
 * are sung; by lines, the line lights. The second voice at the right, the backing ones smaller under
 * their line, «•••» in the pauses. A click on a line goes to it; moved with the wheel, they wait a
 * moment before following again.
 */
@Composable
internal fun PcLyrics(app: AppState, size: Int, bright: Color = S.onSurface, side: Dp = 18.dp, middle: Boolean = false) {
    val still = LocalStill.current
    val song = still.current ?: return Empty("La letra de lo que suene sale aquí")
    if (Radio.isRadio(song.id)) return Empty("La radio en directo no tiene letra")
    val key = "timed:${song.id}"
    val read by produceState<Pair<String, ReadLyrics>?>(app.pc.page<ReadLyrics>(key)?.let { key to it }, key) {
        // Changed a while ago on the phone: read again each time, the one there was meanwhile.
        app.pc.page<ReadLyrics>(key)?.let { value = key to it }
        val r = try { ReadLyrics(app.jellyfin.timedLyrics(song.id)) } catch (e: CancellationException) { throw e } catch (_: Exception) { return@produceState run { if (value?.first != key) value = key to ReadLyrics(null) } }
        app.pc.keep(key, r)
        value = key to r
    }
    val lyrics = (read?.takeIf { it.first == key } ?: return Waiting()).second.lyrics ?: return Empty("Esta canción no tiene letra")
    // Only what fills word by word needs each picture; the lines light at their time all the same.
    val marks = remember(lyrics) { (lyrics.lines.mapNotNull { it.startMs }.flatMap { listOf(it, it - 200) } + lyrics.sungEnds().filterNotNull()).toLongArray() }
    val pauses = remember(lyrics) { lyrics.gaps() }
    val clock = rememberClock(LocalPlayerState.current, if (lyrics.sync == LyricsSync.WORD && !app.slowScreen && (app.windowFocused || app.miniShown)) 0 else 40) { from, to ->
        from - to > 250 || to - from > 1_000 || (lyrics.sync == LyricsSync.WORD) || marks.any { it in (from + 1)..to } || pauses.any { to >= it.startMs && from <= it.endMs }
    }
    val synced = lyrics.sync != LyricsSync.NONE
    val ends = remember(lyrics) { lyrics.sungEnds() }
    val gaps = remember(lyrics) { lyrics.gaps() }
    // By words they fill at their time; by lines they light a touch before, to be read.
    val lead = if (lyrics.sync == LyricsSync.LINE) 200L else 0L
    val on by remember(lyrics) { derivedStateOf { lyrics.leadLineIndex(clock.value + lead) } }
    val held by remember(lyrics) { derivedStateOf { Lyrics.heldLines(ends, lyrics.activeLineIndex(clock.value + lead), clock.value).toSet() + setOf(lyrics.leadLineIndex(clock.value + lead), lyrics.activeLineIndex(clock.value + lead)) } }
    val gap by remember(lyrics) { derivedStateOf { Lyrics.gapAt(gaps, clock.value) } }
    val aimed = gap?.beforeLine ?: on
    val list = remember(song.id) { LazyListState() }
    var tall by remember { mutableIntStateOf(0) }
    var handAt by remember { mutableStateOf(0L) }
    val calm = app.look.reduceMotion
    LaunchedEffect(aimed, gap != null, tall, song.id) {
        if (!synced || tall == 0 || System.currentTimeMillis() - handAt < 4_000) return@LaunchedEffect
        if (aimed < 0) { if (list.firstVisibleItemIndex > 0) list.scrollToItem(0); return@LaunchedEffect }
        // (The «•••» come in before it is measured.)
        withFrameNanos { }
        val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == aimed }
        val aim = (tall * if (middle) 0.38f else 0.3f).toInt()
        if (row == null || calm) list.scrollToItem(aimed, -aim + (row?.size ?: 0) / 2)
        else list.glide(row.offset + row.size / 2f - aim)
    }
    Box(Modifier.fillMaxSize().onSizeChanged { tall = it.height }.pointerInput(Unit) { awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Scroll) handAt = System.currentTimeMillis() } }) {
        val foot = with(LocalDensity.current) { (tall * 0.6f).toDp() }
        LazyColumn(Modifier.fillMaxSize().soft(if (middle) 0.12f else 0.05f), list, PaddingValues(top = if (middle) foot * 0.55f else 14.dp, bottom = if (synced) foot else 20.dp)) {
            itemsIndexed(lyrics.lines) { i, line ->
                val source = remember { MutableInteractionSource() }
                val hover by source.collectIsHoveredAsState()
                val lit = synced && i in held && gap == null
                val words = remember(lyrics, i) { if (lyrics.sync == LyricsSync.WORD) lyrics.karaokeWords(i) else emptyList() }
                val light by animateFloatAsState(if (!synced || (lit && words.isEmpty())) 1f else if (hover) 0.7f else if (i < on && !lit) 0.28f else 0.42f, tween(if (calm) 0 else 220), label = "line")
                val seen by animateFloatAsState(if (lit) 1f else 0f, tween(if (calm) 0 else if (lit) 90 else 260), label = "sung")
                val at = if (line.voice == 2) TextAlign.End else TextAlign.Start
                val w = if (size > 24) FontWeight.ExtraBold else FontWeight.Bold
                Column(
                    Modifier.fillMaxWidth().then(if (synced && line.startMs != null) Modifier.hoverable(source).tap("Ir a esta línea", source = source) { handAt = 0; app.player?.seek(line.startMs!!) } else Modifier)
                        .padding(start = if (line.voice == 2) side + 36.dp else side, end = if (line.voice == 2) side else side + 4.dp, top = (size * 0.42f).dp, bottom = (size * 0.42f).dp),
                ) {
                    gap?.takeIf { it.beforeLine == i }?.let { g -> Dots(g.startMs, g.endMs, clock, size, bright) }
                    if (Lyrics.hasWords(line.text)) Sung(line.text, words, clock, size, w, bright, light, seen, at)
                    else if (!synced) T("", size, w)
                    line.background?.let { b ->
                        val (t, bw) = remember(lyrics, i) { Lyrics.unwrapBackground(b.text, lyrics.backgroundWords(i)) }
                        Sung(t, bw, clock, (size * 0.68f).toInt(), FontWeight.SemiBold, bright, light, seen, at)
                    }
                }
            }
        }
        if (!synced) ListScrollbar(rememberScrollbarAdapter(list))
    }
}

/** A line whose words fill as they are sung ([words] empty: it is only its light). Only drawn again, never laid out. */
@Composable
private fun Sung(text: String, words: List<KaraokeWord>, clock: State<Long>, size: Int, w: FontWeight, bright: Color, light: Float, seen: Float, align: TextAlign) {
    var laid by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text, style = pcStyle(size, w, bright.copy(alpha = light)), textAlign = align, onTextLayout = { laid = it },
        modifier = Modifier.fillMaxWidth().then(if (words.isEmpty()) Modifier else Modifier.graphicsLayer().drawWithContent {
            drawContent()
            val l = laid ?: return@drawWithContent
            if (seen <= 0f) return@drawWithContent
            val chars = Lyrics.sungChars(words, text.length, clock.value).coerceAtMost(text.length.toFloat())
            if (chars <= 0f) return@drawWithContent
            val whole = chars.toInt().coerceAtMost(text.length)
            for (n in 0 until l.lineCount) {
                val a = l.getLineStart(n); val b = l.getLineEnd(n, visibleEnd = true)
                if (whole < a) break
                val top = l.getLineTop(n); val bottom = l.getLineBottom(n)
                if (whole >= b) { clipRect(0f, top, this.size.width, bottom) { drawText(l, bright, alpha = seen) }; continue }
                val x0 = l.getHorizontalPosition(whole, true); val x1 = if (whole + 1 >= b) l.getLineRight(n) else l.getHorizontalPosition(whole + 1, true)
                val x = x0 + (x1 - x0) * (chars - whole)
                // Its edge is soft, about a third of a letter's height.
                val soft = (bottom - top) * 0.3f
                val area = Rect(0f, top, x + soft, bottom)
                drawIntoCanvas { c ->
                    c.saveLayer(area, Paint())
                    clipRect(area.left, area.top, area.right, area.bottom) { drawText(l, bright, alpha = seen) }
                    drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), x - soft / 2, x + soft), Offset(area.left, area.top), Size(area.width, area.height), blendMode = BlendMode.DstIn)
                    c.restore()
                }
            }
        }),
    )
}

/** «•••»: a pause with no voice, lighting one after another as it goes by. */
@Composable
private fun Dots(from: Long, to: Long, clock: State<Long>, size: Int, bright: Color) = Row(Modifier.padding(bottom = (size * 0.7f).dp), Arrangement.spacedBy((size * 0.3f).dp)) {
    repeat(3) { k ->
        Box(Modifier.size((size * 0.34f).dp).graphicsLayer {
            val f = ((clock.value - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f)
            alpha = 0.25f + 0.75f * (f * 3 - k).coerceIn(0f, 1f)
        }.clip(CircleShape).background(bright))
    }
}
