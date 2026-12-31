package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.theme.LocalPlayerHaze
import com.rubengb.kalena.ui.theme.liquidGlass
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.player.rememberLyricsState
import kotlinx.coroutines.launch
import androidx.compose.animation.togetherWith

/**
 * The player's lyrics card, exactly the prototype's `.lyric`: 28 corners on surface-container,
 * padding 16 × 20, «LETRA» (label-m, spaced 0.4), the line being sung (600 20/28) — its
 * translation under it (500 15/20) with «Traducir letras» on — and the next line dimmed (60 % of
 * on-surface-variant). On every new line both come up 10 fading in (360 ms emphasized-decelerate,
 * the second 40 later). Its height never changes (nothing moves when lyrics load or a song has
 * none). A tap opens the lyrics whole ([MaterialLyricsFull]).
 */
/**
 * How the card is drawn in style Galaxy (Jorge, 10-nov: «una barra con el estilo de los controles»):
 * the controls' see-through white, white text and the app's own letters.
 */
@androidx.compose.runtime.Immutable
data class LyricsCardLook(val background: androidx.compose.ui.graphics.Color, val fg: androidx.compose.ui.graphics.Color, val fgVariant: androidx.compose.ui.graphics.Color, val corner: androidx.compose.ui.unit.Dp, val family: androidx.compose.ui.text.font.FontFamily?, val vertical: androidx.compose.ui.unit.Dp = 17.dp, val glass: Boolean = false, val horizontal: androidx.compose.ui.unit.Dp = 16.dp)

val GalaxyLyricsCardLook = LyricsCardLook(
    background = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.1f),
    fg = androidx.compose.ui.graphics.Color.White,
    fgVariant = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f),
    corner = 28.dp,
    // The same letters as Material's card, so the text is as big (Jorge, 10-nov).
    family = GoogleSansFlex,
    // Jorge, 10-nov (3.1.1): less tall, 72 (56 of text and 8 above and below).
    vertical = 8.dp,
    // Frosted glass, as the tab bar and the mini-player (Jorge, 10-nov).
    glass = true,
)

/** Galaxy's player since 3.21.0 (Jorge, 30-dic: «la vista previa sin tarjeta»): the two lines over the aurora, no card. */
val GalaxyLyricsBareLook = GalaxyLyricsCardLook.copy(background = androidx.compose.ui.graphics.Color.Transparent, glass = false, vertical = 4.dp, horizontal = 16.dp)

@Composable
fun MaterialLyricsCard(song: Song, onOpen: () -> Unit, modifier: Modifier = Modifier, look: LyricsCardLook? = null) {
    val m3 = MaterialTheme.colorScheme
    // Galaxy's colours through the same names (the rest of the card reads `scheme`).
    // The new Material (16-nov): over the cover's colour, a veil of it (light through), not a dark slab.
    val scheme = if (look == null) m3.copy(surfaceContainer = if (LocalMaterialDark.current) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f)) else m3.copy(onSurface = look.fg, onSurfaceVariant = look.fgVariant, surfaceContainer = look.background)
    // 3.9.0 (Rubén, 21-dic: «las letras de las canciones también con la nueva fuente»): Material's own.
    val family = if (look == null) materialFamily else look.family ?: androidx.compose.ui.text.font.FontFamily.Default
    val container = LocalAppContainer.current
    val lyrics = rememberLyricsState(song)
    val found = (lyrics.result as? LyricsResult.Found)?.lyrics?.takeIf { l -> l.lines.any { com.rubengb.kalena.domain.model.Lyrics.hasWords(it.text) } }
    val translate by container.translator.enabled.collectAsStateWithLifecycle()
    // Ajustes → Letras, as in Galaxy (3.3.0): «Modo karaoke».
    val karaoke = container.settings.settings.collectAsStateWithLifecycle().value.lyricsKaraoke
    var index by remember(song.id) { mutableIntStateOf(-2) }
    // In an instrumental pause: [index] is then the line that comes after it, shown dimmed only.
    var waiting by remember(song.id) { mutableStateOf(false) }
    // The last pause (its «•••» in Material's card, kept while the card leaves it).
    var cardPause by remember(song.id) { mutableStateOf<com.rubengb.kalena.domain.model.LyricGap?>(null) }
    // Two lines sung at once (Rubén, 17-dic, «Treat People With Kindness» in Apple Music): the
    // first one still sung; [index] the newest. Equal to [index] when only one is sung.
    var first by remember(song.id) { mutableIntStateOf(-2) }
    // The voice's place, frame by frame: the line filling word by word (read only in drawing) and the
    // row of a very long one being sung.
    val voice = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(found) {
        val l = found ?: return@LaunchedEffect
        val gaps = l.gaps()
        val firstSung = l.lines.indexOfFirst { com.rubengb.kalena.domain.model.Lyrics.hasWords(it.text) }.coerceAtLeast(0)
        // Every frame (Rubén, 5-nov): checked every 100 ms, a new line showed up to a tenth late.
        while (true) {
            val frameMs = withFrameNanos { it / 1_000_000 }
            // 3.8.15: the same clock as the words (see LyricsLines).
            val pos = container.player.voicePosition(frameMs)
            voice.longValue = pos
            // The line being sung, not one timed early over it (Jorge's Housewife, 8-dic).
            val raw = if (l.sync == LyricsSync.NONE) 0 else l.previewLineIndex(pos).coerceAtLeast(0)
            // Empty lines (the end of a line, or a pause) are never «the line being sung» (Jorge,
            // 10-dic, video of the tablet: the card went blank, or showed a line with nothing under
            // it): the last sung line stays; in a real pause, the one coming, dimmed (as Galaxy's
            // card does with its «•••»).
            val gap = if (l.sync == LyricsSync.NONE) null else com.rubengb.kalena.domain.model.Lyrics.gapAt(gaps, pos)
            val i = gap?.beforeLine ?: (raw downTo 0).firstOrNull { com.rubengb.kalena.domain.model.Lyrics.hasWords(l.lines[it].text) } ?: firstSung
            val w = gap != null
            if (gap != null && gap != cardPause) cardPause = gap
            // 3.8.6 (Rubén, 18-dic, video of the tablet: «lo de que vayan las frases a la vez se ve feo y
            // raro de cojones»): the card shows only the line that has just started, with the next one
            // dimmed under it; a line still held from before leaves as on any change of line. The two at
            // once stay in the whole lyrics, where there is room for them.
            val f = i
            if (i != index || w != waiting || f != first) { index = i; waiting = w; first = f }
        }
    }
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val rise = with(LocalDensity.current) { 10.dp.roundToPx() }
    // Material's player (3.3.3, Jorge, 23-nov: «reduce la altura de la vista previa de la letra y
    // amplía la foto»): two lines of 18 / 24 in 12 above and below (72 high, it was 90); the cover
    // takes what it leaves.
    val compact = look == null
    val lineStyle = TextStyle(fontFamily = family, fontWeight = FontWeight(600), fontSize = if (compact) 18.sp else 20.sp, lineHeight = if (compact) 24.sp else 28.sp)
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (look?.glass == true) Modifier.liquidGlassOver(RoundedCornerShape(look.corner))
                else Modifier.clip(RoundedCornerShape(look?.corner ?: 22.dp)).background(scheme.surfaceContainer),
            )
            .clickable(enabled = found != null, role = Role.Button, onClickLabel = "Ver la letra", onClick = onOpen)
            // Jorge, 9-nov: without «LETRA» and 90 high (56 of text and 17 above and below).
            .padding(horizontal = look?.horizontal ?: 16.dp, vertical = look?.vertical ?: 12.dp),
    ) {
        val l = found
        val i = index.coerceAtLeast(0)
        val tr = lyrics.translation?.getOrNull(i)?.takeIf { translate && it != null }
        // Another song: its lines fade out (90 ms) and the new song's come in as they arrive
        // (Rubén, 12-nov, 23:04, the audit: they were cut to an empty card in one frame).
        val none = found == null && (lyrics.result is LyricsResult.NotFound || (lyrics.settled && song.hasLyrics == false))
        val card = CardLines(song.id, l?.takeIf { index >= -1 }, i, if (waiting) null else tr, none, waiting, first.coerceIn(0, i))
        // Its room in the lines' own unit (sp): with a bigger system font the two lines still fit (3.6.8,
        // Jorge, 26-nov: the tablet showed only the line sung and the phone also the next, same song
        // and second; in dp, a font scale over 1 left the next line out). At scale 1, as before.
        // Each line converted on its own: Android 14 scales big text less than small (non-linear), so
        // 48 sp is not two lines of 24 sp (the review of 26-nov).
        val cardRoom = with(LocalDensity.current) { val line = (if (compact) 24.sp else 28.sp).toDp(); line * 2 + (if (translate) 20.sp.toDp() else 0.dp) }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(cardRoom)) {
          androidx.compose.animation.AnimatedContent(
            targetState = card,
            contentKey = { Triple(it.songId, it.lyrics != null, it.none) },
            transitionSpec = {
                if (reduce) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else androidx.compose.animation.fadeIn(tween(210, delayMillis = 90, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) togetherWith
                    androidx.compose.animation.fadeOut(tween(90, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            },
            label = "lyricCardSong",
          ) { shownCard ->
            val l = shownCard.lyrics
            val i = shownCard.index
            val tr = shownCard.tr
            val waitingNow = shownCard.waiting
            val firstNow = shownCard.first
            if (l != null) {
                // Never «…» (Rubén, 3-nov): each text is shown whole. The line being sung takes up to
                // two lines (a little smaller if even two are not enough), then its translation, then
                // the next line, each only if it fits whole in what is left of the card's fixed room
                // (the card never changes height: nothing in the player moves).
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val widthPx = constraints.maxWidth
                val roomPx = constraints.maxHeight
                val trStyle = TextStyle(fontFamily = family, fontWeight = FontWeight(500), fontSize = 15.sp, lineHeight = 20.sp)
                val dotsRowPx = with(LocalDensity.current) { lineStyle.lineHeight.roundToPx() }
                // How far the card's lines go up while two are sung: the held one's height plus the new
                // one's first row, past the card's room (0 with one line, or when both fit).
                // The lift as drawn now (the newest content's spring), for the lines going up without a jump.
                val liftNow = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                fun twoLift(b: List<Triple<String, TextStyle, Int>>): Int {
                    val second = b.indexOfFirst { it.third == 3 }
                    if (second < 0) return 0
                    val above = b.take(second).sumOf { (t, st, _) -> measurer.measure(t, st, constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx)).size.height }
                    val firstRow = measurer.measure(b[second].first, b[second].second, constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx)).let { it.getLineBottom(0).toInt() }
                    return (above + firstRow - roomPx).coerceAtLeast(0)
                }
                // The room of a line that does not fit: whole rows, never one cut in half.
                val longBoxPx = with(LocalDensity.current) { val row = lineStyle.lineHeight.roundToPx(); ((roomPx - (if (translate) 20.sp.roundToPx() else 0) + 2) / row).coerceAtLeast(1) * row }
                val blocks = remember(i, l, tr, translate, widthPx, roomPx, waitingNow, firstNow) {
                    val out = ArrayList<Triple<String, TextStyle, Int>>()
                    var used = 0
                    fun add(role: Int, text: String, style: TextStyle, maxLines: Int, minSp: Float): Boolean {
                        if (!com.rubengb.kalena.domain.model.Lyrics.hasWords(text)) return true
                        var st = style
                        while (true) {
                            val m = measurer.measure(text, st, constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx))
                            if (m.lineCount <= maxLines && used + m.size.height <= roomPx) { out += Triple(text, st, role); used += m.size.height; return true }
                            if (st.fontSize.value - 1f < minSp) return false
                            st = st.copy(fontSize = (st.fontSize.value - 1f).sp, lineHeight = (st.lineHeight.value * (st.fontSize.value - 1f) / st.fontSize.value).sp)
                        }
                    }
                    if (waitingNow) {
                        // A pause: only the line that comes after it, dimmed; in Material under the
                        // «•••» filling (Rubén, 17-dic), which take the first line's room.
                        if (look == null) used = dotsRowPx
                        val coming = l.lines.getOrNull(i)?.text.orEmpty()
                        if (!add(2, coming, lineStyle, 2, 14f) && !add(2, coming, lineStyle.copy(fontSize = 14.sp, lineHeight = 18.sp), 4, 14f)) out += Triple(coming, lineStyle, 2)
                        return@remember out
                    }
                    if (firstNow < i) {
                        // Two sung at once: the one still held on top, the new one under it, both
                        // filling at their own size (Rubén, 17-dic: not smaller); the card scrolls up
                        // just enough to show the new one's first row ([twoLift]). Role 3: lit as the
                        // sung one, not counted when the lines go up as the held one ends.
                        val held = l.lines.getOrNull(firstNow)?.text.orEmpty()
                        val newer = l.lines.getOrNull(i)?.text.orEmpty()
                        if (com.rubengb.kalena.domain.model.Lyrics.hasWords(held) && com.rubengb.kalena.domain.model.Lyrics.hasWords(newer)) {
                            fun fits(t: String) = measurer.measure(t, lineStyle, constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx)).lineCount <= 2
                            val small = lineStyle.copy(fontSize = 14.sp, lineHeight = 18.sp)
                            out += Triple(held, if (fits(held)) lineStyle else small, 0)
                            out += Triple(newer, if (fits(newer)) lineStyle else small, 3)
                            return@remember out
                        }
                    }
                    val now = l.lines.getOrNull(i)?.text.orEmpty()
                    if (!add(0, now, lineStyle, 2, 14f) && !add(0, now, lineStyle.copy(fontSize = 14.sp, lineHeight = 18.sp), 4, 14f)) {
                        // Too long for the card even small (3.14.0; Rubén, 25-dic: long lines «no aparecen en
                        // la vista previa»: it was left out and only the next one showed, dimmed). At its
                        // own size, going up row by row with the voice ([longLift]).
                        // Role 4: whole rows of it, its translation under them.
                        out += Triple(now, lineStyle, 4)
                        used = longBoxPx
                    }
                    val trOk = !translate || add(1, tr.orEmpty(), trStyle, 2, 13f)
                    // The next line with words (empty ones, the ends of lines, left out).
                    val after = (i + 1 until l.lines.size).firstOrNull { com.rubengb.kalena.domain.model.Lyrics.hasWords(l.lines[it].text) }
                    if (trOk && after != null) add(2, l.lines[after].text, lineStyle, 1, 16f)
                    out
                }
                // A new line: the old one goes up and out while the new comes up 10 fading in (360 ms
                // emphasized-decelerate, the next line 40 later). Rubén, 5-nov: the card went blank
                // for three frames on every line (both snapped to nothing) and read again 260 ms on.
                androidx.compose.animation.AnimatedContent(
                    targetState = Triple(blocks, if (waitingNow) -1 - i else if (firstNow < i) firstNow else i, i),
                    // The lines going up out of the card do not cover «LETRA».
                    modifier = Modifier.clipToBounds(),
                    contentKey = { it.second },
                    transitionSpec = {
                        val (was, from) = initialState
                        // The next line with words (empty lines between, the ends of lines, skipped).
                        val to = targetState.second
                        // Into a pause: the line coming (under the sung one) goes up to the top, as a scroll.
                        val toLine = if (to < 0) -1 - to else to
                        // (3.8.6: also lines that started with the new one, within a frame — a duet's two
                        // voices —, skipped by the card: a slide up, not a seek's fade.)
                        val toStart = l.lines.getOrNull(toLine)?.startMs
                        val next = from >= 0 && toLine > from && (from + 1 until toLine).all { k ->
                            val ln = l.lines.getOrNull(k)
                            !com.rubengb.kalena.domain.model.Lyrics.hasWords(ln?.text.orEmpty()) ||
                                (toStart != null && ln?.startMs != null && ln.startMs >= toStart - 50)
                        }
                        // Out of a pause into the line that was waiting (same place): a cross-fade where
                        // it is, never empty in between (the review of 11-dic).
                        val endOfPause = from < 0 && to == -1 - from
                        // How far the lines go up: what the sung line (and its translation) took, so
                        // the next one lands exactly where the sung one was, as a scroll.
                        // (Less what they had already gone up while two were sung: no jump.)
                        val up = was.filter { it.third != 2 && it.third != 3 }.sumOf { (text, st, role) -> if (role == 4) longBoxPx else measurer.measure(text, st, constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx)).size.height } - liftNow.floatValue.toInt()
                        // Material's «•••» row in a pause (the review of 17-dic): into a pause the coming line
                        // stays where it was (row 2 under the dots); out of it the dots go up and the line
                        // waiting is lit in the same place.
                        val dots = if (look == null) dotsRowPx else 0
                        val intoPause = to < 0 && next && dots > 0
                        val ease = tween<androidx.compose.ui.unit.IntOffset>(420, easing = EmphasizedDecelerate)
                        when {
                            reduce -> androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                            endOfPause && dots > 0 -> androidx.compose.animation.slideInVertically(ease) { dots } togetherWith
                                (androidx.compose.animation.slideOutVertically(ease) { -dots } + androidx.compose.animation.fadeOut(tween(220)))
                            endOfPause -> androidx.compose.animation.fadeIn(tween(220)) togetherWith androidx.compose.animation.fadeOut(tween(220), targetAlpha = 1f)
                            intoPause && up - dots > 0 -> androidx.compose.animation.slideInVertically(ease) { up - dots } togetherWith
                                (androidx.compose.animation.slideOutVertically(ease) { -(up - dots) } + androidx.compose.animation.fadeOut(tween(220)))
                            intoPause -> androidx.compose.animation.fadeIn(tween(220)) togetherWith androidx.compose.animation.fadeOut(tween(220))
                            // The next line (Rubén, 5-nov: the old and the new ones crossed over each
                            // other in the same place): everything goes up one line together.
                            // The new lines come in whole (the line going up is in both, in the same
                            // place: fading both made the card nearly empty for 100 ms); only the old
                            // ones fade, and the card's edge clips what leaves and what comes.
                            next && up > 0 -> androidx.compose.animation.slideInVertically(ease) { up } togetherWith
                                (androidx.compose.animation.slideOutVertically(ease) { -up } + androidx.compose.animation.fadeOut(tween(220)))
                            // A jump (seek): the new lines come up 10 as the old ones fade first.
                            else -> (androidx.compose.animation.fadeIn(tween(300, delayMillis = 90, easing = EmphasizedDecelerate)) + androidx.compose.animation.slideInVertically(tween(390, easing = EmphasizedDecelerate)) { rise }) togetherWith
                                androidx.compose.animation.fadeOut(tween(90))
                        }
                    },
                    label = "lyricCard",
                ) { (shown, line, newest) ->
                // A line longer than the card: up so that the row being sung is the first one seen.
                val longLift by remember(shown, l, line, widthPx, longBoxPx) {
                    val whole = shown.firstOrNull { it.third == 4 }?.let { measurer.measure(it.first, it.second, constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx)) }
                    val sungWords = if (whole != null && line >= 0) l.karaokeWords(line) else emptyList()
                    androidx.compose.runtime.derivedStateOf {
                        if (whole == null) 0f else {
                            val at = sungWords.lastOrNull { it.startMs <= voice.longValue }?.startChar ?: 0
                            val row = whole.getLineForOffset(at.coerceIn(0, whole.layoutInput.text.length))
                            minOf(whole.getLineTop(row), (whole.size.height - longBoxPx).toFloat()).coerceAtLeast(0f)
                        }
                    }
                }
                val rowsUp by androidx.compose.animation.core.animateFloatAsState(longLift, if (reduce) androidx.compose.animation.core.snap() else com.rubengb.kalena.ui.theme.Expressive.spatial(), label = "longLift")
                val lift by androidx.compose.animation.core.animateFloatAsState(twoLift(shown).toFloat(), if (reduce) androidx.compose.animation.core.snap() else com.rubengb.kalena.ui.theme.Expressive.spatial(), label = "twoLift")
                if (shown === blocks) androidx.compose.runtime.SideEffect { liftNow.floatValue = lift }
                Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).graphicsLayer { translationY = -lift }) {
                    if (line < 0 && look == null) cardPause?.let { g ->
                        Box(Modifier.height(with(LocalDensity.current) { lineStyle.lineHeight.toDp() }), contentAlignment = Alignment.CenterStart) {
                            MaterialPauseDots(g, 8.dp)
                        }
                    }
                    shown.forEach { (text, st, role) ->
                        val isNow = role == 0 || role == 3 || role == 4
                        val isTr = role == 1
                        val lineOf = if (role == 3) newest else line
                        // Timed by words: the line being sung fills word by word, as the lyrics whole.
                        // Galaxy's bar (a [look]): the whole line, as Spotify (Jorge, 10-nov).
                        val words = if (karaoke && isNow && l.sync == LyricsSync.WORD && look == null) remember(l, lineOf) { l.karaokeWords(lineOf) } else emptyList()
                        val drawn: @Composable () -> Unit = {
                        if (words.isNotEmpty()) com.rubengb.kalena.ui.player.KaraokeText(
                            text = text,
                            sungChars = { com.rubengb.kalena.domain.model.Lyrics.sungChars(words, text.length, voice.longValue) },
                            style = st,
                            dimColor = scheme.onSurface.copy(alpha = 0.42f),
                            litColor = scheme.onSurface,
                            words = words,
                            positionMs = { voice.longValue },
                            motion = !reduce,
                            glow = false,
                        )
                        else Text(
                            text, style = st, softWrap = true,
                            color = if (isNow) scheme.onSurface else scheme.onSurfaceVariant,
                            modifier = if (role == 2) Modifier.graphicsLayer { alpha = 0.6f } else Modifier,
                        )
                        }
                        if (role == 4) Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { longBoxPx.toDp() }).clipToBounds()) {
                            Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).graphicsLayer { translationY = -rowsUp }) { drawn() }
                        } else drawn()
                    }
                }
                }
            } else if (shownCard.none) {
                Text("Sin letra para esta canción", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
          }
        }
    }
}

/** What the lyrics card shows, for its change of song (see [MaterialLyricsCard]). */
private data class CardLines(val songId: String, val lyrics: com.rubengb.kalena.domain.model.Lyrics?, val index: Int, val tr: String?, val none: Boolean, val waiting: Boolean = false, val first: Int = index)

/**
 * The lyrics whole, exactly the prototype's `.lyfull`: over black, the cover blurred (50) and
 * darkened behind; at the top the cover (44, 10 corners), the title and artist, translate (white
 * when on) and close; the lines (750 30/38, white) under a fade at the top and bottom — the ones
 * to come at 35 % and a little blurred, the sung ones at 50 %, the one being sung whole and 3 %
 * bigger (its size on a springy 500 ms curve) —, the translation under each (500 18/24, «…»
 * blinking while it comes), the one being sung kept 30 % from the top (spatial-slow spring).
 * A tap on a line plays from it.
 *
 * It grows out of the lyrics card ([from], in the player's coordinates): a window opening from
 * the card to the whole screen (corners 28 → 0) on the spatial-slow spring, the top coming in
 * between 50 and 90 % and the lines between 20 and 70 %; it goes back the same way on the spatial
 * spring. Dragging the top down follows the finger; past 110 it closes.
 */
@Composable
fun MaterialLyricsFull(
    song: Song,
    from: () -> Rect?,
    onClosed: () -> Unit,
    shown: androidx.compose.runtime.MutableFloatState? = null,
    /** What plays: with it, the seek bar and the controls stay under the lines (as Galaxy's, 3.3.0). */
    state: com.rubengb.kalena.player.PlayerUiState? = null,
    /** The song's ⋮ at the top (the player's own menu). */
    menu: List<MenuEntry> = emptyList(),
    showBar: Boolean = true,
) {
    val container = LocalAppContainer.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val p = remember { Animatable(0f) }
    // Always over black: light status-bar icons while it is open, even in the light theme (review
    // of 3.3.0: dark on black, the clock and battery did not show).
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        var ctx = view.context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
        val window = (ctx as? android.app.Activity)?.window
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) bars.isAppearanceLightStatusBars = before }
    }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch { p.animateTo(0f, MaterialSprings.spatial()); onClosed() }
        }
    }
    androidx.activity.compose.BackHandler(onBack = close)
    LaunchedEffect(Unit) { p.animateTo(1f, MaterialSprings.spatialSlow(), initialVelocity = 1.5f) }
    if (shown != null) LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { p.value }.collect { shown.floatValue = it } }
    val lyrics = rememberLyricsState(song)
    val found = (lyrics.result as? LyricsResult.Found)?.lyrics
    val translateOn by container.translator.enabled.collectAsStateWithLifecycle()
    var size by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat()) }
            .graphicsLayer {
                val r = from() ?: Rect(0f, size.height * 0.7f, size.width, size.height * 0.85f)
                val q = p.value.coerceIn(0f, 1.02f)
                val box = Rect(r.left * (1 - q), r.top * (1 - q), size.width - (size.width - r.right) * (1 - q), size.height - (size.height - r.bottom) * (1 - q))
                shape = object : androidx.compose.ui.graphics.Shape {
                    override fun createOutline(s: androidx.compose.ui.geometry.Size, l: androidx.compose.ui.unit.LayoutDirection, d: androidx.compose.ui.unit.Density) =
                        androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(box, androidx.compose.ui.geometry.CornerRadius(22.dp.toPx() * (1f - p.value.coerceIn(0f, 1f)))))
                }
                clip = true
                // Jorge's video of 9-nov: closing, a dark blurred box sat over the card (which has its
                // lines) and vanished at the end. The last third, it melts into the card under it
                // (and, opening, grows out of it).
                alpha = (p.value / 0.35f).coerceIn(0f, 1f)
            }
            .background(Color.Black)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { },
    ) {
        // The cover blurred behind (blur 50, saturate 1.5, brightness 0.5, 1.2 ×).
        Artwork(song.artwork, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }.blur(50.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
        Column(Modifier.fillMaxSize()) {
            // The top: drag it down to close.
            var dragged by remember { mutableStateOf(0f) }
            Row(
                Modifier
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .graphicsLayer { alpha = ((p.value - 0.5f) / 0.4f).coerceIn(0f, 1f) }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { dragged = 0f; scope.launch { p.stop() } },
                            onDragEnd = {
                                if (dragged > 110.dp.toPx()) close()
                                else scope.launch { p.animateTo(1f, MaterialSprings.spatialFast()) }
                            },
                            onVerticalDrag = { ch, dy ->
                                ch.consume()
                                dragged += dy
                                scope.launch { p.snapTo(1f - (dragged.coerceAtLeast(0f) / (size.height * 1.2f)).coerceIn(0f, 1f)) }
                            },
                        )
                    }
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 3.8.10 (Rubén, 21-dic: «tocar la portada con las lyrics a pantalla completa para cerrar
                // la pantalla de las lyrics»): the cover (and the title beside it) close them, as in Galaxy.
                val coverPress = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val tapClose = Modifier.clickable(interactionSource = coverPress, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClickLabel = "Cerrar la letra", onClick = close)
                Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).then(tapClose), size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
                Column(Modifier.weight(1f).clickable(interactionSource = coverPress, indication = null, role = Role.Button, onClickLabel = "Cerrar la letra", onClick = close)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                // No «Traducir» since Jorge's list of 8-nov («Quitar las traducciones de las letras»).
                if (menu.isNotEmpty()) Box {
                    var open by remember { mutableStateOf(false) }
                    IconButton48("more_vert", "Más opciones", tint = Color.White) { open = true }
                    MaterialMenu(open, { open = false }, menu, look = MenuLook.GROUPED)
                }
                IconButton48("keyboard_arrow_down", "Cerrar la letra", tint = Color.White, onClick = close)
            }
            LyricsLines(found, if (translateOn) lyrics.translation else null, translateOn, Modifier.weight(1f).graphicsLayer { alpha = ((p.value - 0.2f) / 0.5f).coerceIn(0f, 1f) })
            // 3.3.0 (Jorge, 18-nov: the same functions as Galaxy, whose open lyrics keep the bar and
            // the controls): the seek bar, the times and the button group, a little smaller, coming
            // in with the top.
            // Over the lyrics' black always, so in the dark scheme of the song's colours even in
            // the light theme (3.3.0: light buttons over black did not belong).
            val darkScheme = if (LocalMaterialDark.current) MaterialTheme.colorScheme
                else MaterialTheme.colorScheme.primary.let { seed -> remember(seed) { CoverScheme.colorScheme(android.graphics.Color.argb(255, (seed.red * 255).toInt(), (seed.green * 255).toInt(), (seed.blue * 255).toInt()), dark = true, picture = true) } }
            if (state != null) MaterialTheme(colorScheme = darkScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) { Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)
                    .graphicsLayer { alpha = ((p.value - 0.5f) / 0.4f).coerceIn(0f, 1f) },
            ) {
                if (showBar) {
                    Wave(state, Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(32.dp))
                    Times(state, song, null, onQuality = {}, tech = false)
                }
                MaterialTransport(
                    state,
                    onPrevious = container.player::previous,
                    onPlayPause = container.player::togglePlayPause,
                    onNext = container.player::next,
                    modifier = Modifier.padding(top = 8.dp),
                    scale = 0.72f,
                )
            } }
        }
    }
    @Suppress("UNUSED_VARIABLE") val unused = density
}

/**
 * The lyrics in a column of their own, beside the player on the tablet's whole screen (Jorge,
 * 17-nov: «que tenga la misma distribución que Galaxy»: the cover and the controls on one half, the
 * lyrics, moving with the song, on the other). The same lines as the lyrics whole, on a dark card.
 */
@Composable
fun MaterialLyricsPane(song: Song, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val lyrics = rememberLyricsState(song)
    val found = (lyrics.result as? LyricsResult.Found)?.lyrics
    val translateOn by container.translator.enabled.collectAsStateWithLifecycle()
    var keptEmpty by remember { mutableStateOf(false) }
    if (lyrics.result != null) keptEmpty = found == null
    // Kept only a moment (a quick lookup does not blink); a slow one goes blank instead of saying
    // «no tiene letra» of a song that may have it (independent review).
    androidx.compose.runtime.LaunchedEffect(song.id) {
        kotlinx.coroutines.delay(400)
        if (lyrics.result == null) keptEmpty = false
    }
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(alpha = 0.32f))) {
        if (found != null) LyricsLines(found, if (translateOn) lyrics.translation else null, translateOn, Modifier.fillMaxSize())
        // 3.8.5 (Rubén, 17-dic, the review): with no lyrics, a picture and a word, not a loose line.
        // Kept while the next song's lyrics are looked up (it does not go and come back on each song
        // without lyrics: the tablet's swipe audit saw it blink).
        else if (lyrics.result != null || keptEmpty) MaterialPaneEmpty("lyrics", "Esta canción no tiene letra", "No se ha encontrado la letra.", Modifier.align(Alignment.Center),
            // As the lyrics themselves: white on the pane's dark glass, whatever the theme.
            titleColor = Color.White, helpColor = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
private fun LyricsLines(lyrics: com.rubengb.kalena.domain.model.Lyrics?, translation: List<String?>?, translateOn: Boolean, modifier: Modifier) {
    val container = LocalAppContainer.current
    val density = LocalDensity.current
    val list = rememberLazyListState()
    var now by remember(lyrics) { mutableIntStateOf(-1) }
    // In an instrumental pause: [now] is then the line coming after it, followed but not lit.
    var waiting by remember(lyrics) { mutableStateOf(false) }
    // The pause going on (its «•••») and the last one, kept while they leave.
    var pauseNow by remember(lyrics) { mutableStateOf<com.rubengb.kalena.domain.model.LyricGap?>(null) }
    var lastPause by remember(lyrics) { mutableStateOf<com.rubengb.kalena.domain.model.LyricGap?>(null) }
    // Lines sung at once (Rubén, 17-dic): from [firstLit] to [now], all lit and filling, as Apple
    // Music and Galaxy's lyrics ([Lyrics.heldFrom]).
    var firstLit by remember(lyrics) { mutableIntStateOf(-1) }
    // The earlier lines still sung (a line in between may have ended: it is not lit).
    var heldNow by remember(lyrics) { mutableStateOf(emptyList<Int>()) }
    var height by remember { mutableIntStateOf(0) }
    val synced = lyrics != null && lyrics.sync != LyricsSync.NONE
    // Ajustes → Letras, as in Galaxy (3.3.0): «Resaltar la línea actual», «Modo karaoke»,
    // «Desplazamiento suave».
    val prefs by container.settings.settings.collectAsStateWithLifecycle()
    // «Aspecto de la letra» (Jorge, 21-dic): as Spotify, only the text — smaller, every line easy to read
    // (no blur), followed at its time (no half second ahead); the background stays as it is.
    val spotify = prefs.lyricsLook == com.rubengb.kalena.data.settings.LyricsLook.SPOTIFY
    // As Spotify, the lines not sung in a light tone of the song's colour (Jorge's video of 22-dic).
    // As Spotify, the lines not being sung in a muted grey (Jorge, 22-dic).
    val spotifyTint = Color.White
    val smooth = prefs.lyricsSmoothScroll
    val reduceLines = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    // Apple Music's way of going to the next line (Rubén, 17-dic, «algo así quiero para Material»,
    // measured in his video at 30 frames a second): the lines do not go up as one block; each one
    // follows the one above it a little later (the lower, the later), on Material 3 Expressive's
    // spatial spring.
    val cascade = remember(lyrics) { LyricsCascade() }
    // Each line's place among the lines with words (empty ones take no room): the blur's distance and
    // the cascade's delay count lines on screen, as Galaxy's rank (review of 17-dic).
    val rank = remember(lyrics) {
        var r = 0
        lyrics?.lines.orEmpty().map { line -> if (com.rubengb.kalena.domain.model.Lyrics.hasWords(line.text)) r++ else r }
    }
    val cascadeClock = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    // Moving the lyrics by hand: no blur while reading them (as Apple), until 3 s after letting go.
    val browsing = remember { mutableStateOf(false) }
    LaunchedEffect(list) {
        var job: kotlinx.coroutines.Job? = null
        list.interactionSource.interactions.collect { it ->
            when (it) {
                is androidx.compose.foundation.interaction.DragInteraction.Start -> {
                    job?.cancel(); browsing.value = true
                    // The finger takes the list: what the lines still lag goes in 150 ms (no jump).
                    cascade.settle(cascadeClock.longValue)
                }
                is androidx.compose.foundation.interaction.DragInteraction.Stop, is androidx.compose.foundation.interaction.DragInteraction.Cancel ->
                    job = launch { kotlinx.coroutines.delay(3_000); browsing.value = false }
            }
        }
    }
    // A new song: its lyrics are followed from the start, even if the last ones were being read by hand.
    LaunchedEffect(lyrics) { browsing.value = false }
    LaunchedEffect(lyrics) {
        val l = lyrics ?: return@LaunchedEffect
        if (!synced) return@LaunchedEffect
        val gaps = l.gaps()
        val ends = l.sungEnds()
        // 3.8.15: back from reading by hand (3 s after letting go, or a tap on a verse): the view goes
        // back to the line being sung once, from here (the only place that moves the view, so the way
        // back and a new line never pull against each other: the review of 21-dic).
        var wasBrowsing = browsing.value
        // Every frame (Rubén, 5-nov): every 120 ms, a new line lit up to an eighth of a second late.
        while (true) {
            val frameMs = withFrameNanos { it / 1_000_000 }
            cascadeClock.longValue = if (cascade.active(frameMs)) frameMs else 0L
            // 3.8.15 (Rubén, 21-dic: «la posición real del reproductor como única fuente de verdad»): the
            // line by the same clock as its words (the player's place, smoothed frame by frame), not
            // the raw guess that jumps up to 0,2 s every 3 s (the line lit before its first word, or
            // went off and on again).
            val pos = container.player.voicePosition(frameMs)
            // As the card (15-dic review): the line being sung, not one timed early over it
            // (leadLineIndex); an empty line is never «the line being sung» (the last sung one
            // stays lit, not a blank row with every line dimmed); in a real pause, the one coming,
            // followed but not lit.
            val raw = l.leadLineIndex(pos)
            val gap = com.rubengb.kalena.domain.model.Lyrics.gapAt(gaps, pos)
            val i = gap?.beforeLine ?: if (raw < 0) raw else (raw downTo 0).firstOrNull { com.rubengb.kalena.domain.model.Lyrics.hasWords(l.lines[it].text) }
                ?: l.lines.indexOfFirst { com.rubengb.kalena.domain.model.Lyrics.hasWords(it.text) }
            waiting = gap != null
            if (gap != pauseNow) { pauseNow = gap; if (gap != null) lastPause = gap }
            val held = if (gap != null || i < 0 || l.sync != LyricsSync.WORD) emptyList() else com.rubengb.kalena.domain.model.Lyrics.heldLines(ends, i, pos)
            if (held != heldNow) heldNow = held
            if (i != now) now = i
            // The view follows the first line still sung (as Galaxy's): the newer one lights under it.
            // Half a second ahead, as Apple Music (Rubén, 17-dic, measured in his videos: Apple goes up
            // ~0,5 s before the line is sung, so the eye is there when it starts); a line still held
            // then keeps the view. The lines light at the real time.
            val ahead = pos + if (spotify) 0L else SCROLL_LEAD_MS
            val gapA = com.rubengb.kalena.domain.model.Lyrics.gapAt(gaps, ahead)
            val rawA = l.leadLineIndex(ahead)
            val iA = gapA?.beforeLine ?: if (rawA < 0) rawA else (rawA downTo 0).firstOrNull { com.rubengb.kalena.domain.model.Lyrics.hasWords(l.lines[it].text) } ?: i
            // As Spotify, the view goes to the new line as soon as it starts (no waiting for a held last word:
            // Jorge's video of 22-dic, ~1,4 s late).
            val f = (if (spotify || gapA != null || iA < 0 || l.sync != LyricsSync.WORD) null else com.rubengb.kalena.domain.model.Lyrics.heldLines(ends, iA, ahead).firstOrNull()) ?: iA
            val reading = browsing.value
            val back = wasBrowsing && !reading
            wasBrowsing = reading
            if (back) {
                // Back from reading: a glide on the slow spatial spring (or a plain move with «Desplazamiento
                // suave» off or reduced motion), to the line sung or, before the first one, to the top.
                firstLit = f
                val i = f.coerceAtLeast(0)
                launch {
                    cascade.clear()
                    val target = if (f < 0) 0 else (height * if (spotify) SPOTIFY_LINE_AT else 0.3f).toInt()
                    val info = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }
                    when {
                        !smooth || reduceLines -> list.scrollToItem(i, -target)
                        info != null -> list.animateScrollBy((info.offset - target).toFloat(), MaterialSprings.spatialSlow())
                        else -> list.animateScrollToItem(i, -target)
                    }
                }
            } else if (f != firstLit) {
                firstLit = f
                val i = f
                // The line being sung 30 % from the top (spatial-slow spring). 3.8.15 (Rubén, 21-dic:
                // «permite desplazarse manualmente sin que el desplazamiento automático interfiera»):
                // not while the lyrics are moved by hand (and 3 s after); then the way back above.
                if (i >= 0 && !reading) launch {
                    val info = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }
                    val target = (height * if (spotify) SPOTIFY_LINE_AT else 0.3f).toInt()
                    // The cascade only going down the song with room to go (review of 17-dic: at the top
                    // of the list the jump cannot happen, and going back the lines would overlap).
                    val delta0 = (info?.offset ?: 0) - target
                    if (info != null && smooth && !reduceLines && delta0 > 0 && list.canScrollForward) {
                        val delta = (info.offset - target).toFloat()
                        val at = cascadeClock.longValue.takeIf { it > 0 } ?: withFrameNanos { it / 1_000_000 }
                        cascade.add(delta, rank.getOrElse(i) { i }, at)
                        cascadeClock.longValue = at
                        list.animateScrollBy(delta, com.rubengb.kalena.ui.theme.Expressive.spatial())
                    } else if (info != null && smooth) {
                        list.animateScrollBy((info.offset - target).toFloat(), MaterialSprings.spatialSlow())
                    } else { cascade.clear(); list.scrollToItem(i, -target) }
                }
            }
        }
    }
    val blink = rememberInfiniteTransition(label = "trWait")
    val waitAlpha by blink.animateFloat(0.35f, 0.12f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "trWaitA")
    // The top edge fades out instead of cutting the lines in half under the header (Rubén, 10-nov:
    // «arriba cuando llega la letra se ve cortada… que se viese difuminado»). Only once the list
    // has moved: at rest the first line stands whole below it.
    val topFade by androidx.compose.animation.core.animateFloatAsState(if (list.canScrollBackward) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "topFade")
    LazyColumn(
        modifier
            .onSizeChanged { height = it.height }
            .testTag("lyricsList")
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (topFade > 0f) {
                    val edge = LYRICS_TOP_FADE.toPx()
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 1f - topFade), Color.Black), startY = 0f, endY = edge),
                        size = androidx.compose.ui.geometry.Size(size.width, edge),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                }
            },
        state = list,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = with(density) { (height * 0.55f).toDp() }),
    ) {
        val lines = lyrics?.lines.orEmpty()
        itemsIndexed(lines, key = { i, _ -> i }) { i, line ->
            // Empty lines (the end of a line, a pause) take no room (15-dic review: blank rows of 58
            // between the lines, and the view went to one when it was «the line being sung»).
            if (synced && !com.rubengb.kalena.domain.model.Lyrics.hasWords(line.text)) return@itemsIndexed
            val sungNow = synced && !waiting && i >= 0 && (i == now || (!spotify && i in heldNow))
            val state = when { !synced -> 1; sungNow -> 1; i < now -> 0; else -> -1 }
            // Read in the drawing only (Jorge, 3-nov: smoothness): the lines no longer rebuild on
            // every frame of their fade and growth. No blur on the lines to come (Rubén, 3-nov).
            // The line being sung lights in 150 ms (its first word was sung grey through a 400 ms
            // fade: Rubén, 5-nov); the ones sung dim slowly.
            // Timed by words, the line being sung is whole at once and its words still to come keep
            // the grey of the lines to come (KaraokeText's dim): its fade-in under that dim made it
            // darker than them for 150 ms (measured in LyricsMotionShots).
            val wordNow = sungNow && lyrics?.sync == LyricsSync.WORD && prefs.lyricsKaraoke && !spotify
            val alpha = androidx.compose.animation.core.animateFloatAsState(
                if (!prefs.lyricsHighlight) 1f else when (state) { 1 -> 1f; 0 -> if (spotify) com.rubengb.kalena.ui.player.SPOTIFY_REST_ALPHA else 0.5f; else -> if (spotify) com.rubengb.kalena.ui.player.SPOTIFY_REST_ALPHA else 0.35f },
                if (wordNow) androidx.compose.animation.core.snap() else tween(if (state == 1) 150 else 300),
                label = "lyA",
            )
            // The lines not being sung a little blurred, more the further they are, as Apple Music
            // (Rubén, 17-dic: «que se vea lo que no se está cantando como blurred para que destaque lo
            // que está cantando»; on 3-nov he had asked for none). Material only; Android 12 and up.
            // Measured in his iPhone's Apple Music video (RPReplay, 17-dic, «Así»; blur of each line
            // against the sharp one, as a share of the letters' height): the next line 6,4 %, two away
            // 10,5 %, further a little more (his Android video blurred about half of that).
            val blurOn = synced && prefs.lyricsHighlight && !spotify && com.rubengb.kalena.ui.theme.Sonora.visual.material
            fun rk(x: Int) = rank.getOrElse(x) { x }
            val depth = if (sungNow || now < 0) 0 else minOf(kotlin.math.abs(rk(i) - rk(now)), (heldNow.minOfOrNull { kotlin.math.abs(rk(i) - rk(it)) } ?: Int.MAX_VALUE))
            val blurDp = androidx.compose.animation.core.animateFloatAsState(
                if (!blurOn || browsing.value) 0f else when (depth) { 0 -> 0f; 1 -> 3f; 2 -> 4.75f; 3 -> 6f; else -> 7f },
                com.rubengb.kalena.ui.theme.Expressive.effects(), label = "lyBlur",
            )
            // As Spotify (Jorge's video of 22-dic): the line being sung clearly bigger, by its size (it wraps).
            val spotifyGrow by androidx.compose.animation.core.animateFloatAsState(if (spotify && sungNow && prefs.lyricsHighlight) SPOTIFY_ACTIVE_GROW else 1f, tween(250), label = "lySpotifyGrow")
            val scale = androidx.compose.animation.core.animateFloatAsState(if (sungNow && prefs.lyricsHighlight && !spotify) 1.03f else 1f, (if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) androidx.compose.animation.core.snap() else com.rubengb.kalena.ui.theme.Expressive.spatial()), label = "lyS")
            // The duet's second voice on the right, as Apple Music (3.6.95, Rubén, 15-dic).
            val right = line.voice == 2
            val align = if (right) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start
            // An instrumental pause in Material (Rubén, 17-dic, «los tres puntos de la instrumental
            // llenándose», as Galaxy's): the «•••» filling over the pause, just above the line
            // coming, outside its dimming.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
                if (synced && com.rubengb.kalena.ui.theme.Sonora.visual.material) {
                    val inPause = i == now && waiting && pauseNow != null
                    androidx.compose.animation.AnimatedVisibility(
                        visible = inPause,
                        enter = if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.effects()),
                        exit = if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
                        label = "pauseDots",
                    ) {
                        lastPause?.let { g -> MaterialPauseDots(g, 13.dp, Modifier.padding(top = 14.dp, bottom = 2.dp), lit = Color.White) }
                    }
                }
                Column(
                    horizontalAlignment = if (right) Alignment.End else Alignment.Start,
                    modifier = Modifier
                        // As Spotify, a little narrower: the line sung grows as a picture and still fits.
                        .fillMaxWidth(if (spotify) 1f / SPOTIFY_ACTIVE_GROW else 1f)
                        // A tap plays from the verse; the view follows the song again at once (3.8.15).
                        .clickable(enabled = synced && line.startMs != null, role = Role.Button) { line.startMs?.let { container.player.seekTo(it); browsing.value = false } }
                        .padding(vertical = if (spotify) 7.dp else 10.dp)
                        // Clean, as Material: no blur on the lines to come and no glow (Rubén, 3-nov).
                        // The fade top and bottom (the prototype's mask: clear → solid in the first 6 %,
                        // solid → clear in the last 20 %), line by line: masking the whole list kept
                        // it in an off-screen copy redrawn on every frame, and Material's letra went at
                        // 60 frames a second where Galaxy's goes at 120 (Jorge's videos, 4-nov).
                        .graphicsLayer {
                            val r = blurDp.value.dp.toPx()
                            renderEffect = if (r < 0.5f) null else androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
                            val info = list.layoutInfo
                            val item = info.visibleItemsInfo.firstOrNull { it.index == i }
                            val h = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
                            val edge = if (item == null || h <= 0f) 1f else {
                                val mid = (item.offset + item.size / 2f) - info.viewportStartOffset
                                minOf(((mid) / (h * 0.06f)).coerceIn(0f, 1f), ((h - mid) / (h * 0.2f)).coerceIn(0f, 1f))
                            }
                            this.alpha = (if (wordNow) 1f else alpha.value) * edge; scaleX = scale.value * spotifyGrow; scaleY = scale.value * spotifyGrow; transformOrigin = TransformOrigin(if (right) 1f else 0f, 0.5f)
                            val c = cascadeClock.longValue
                            translationY = if (c == 0L) 0f else cascade.offset(rank.getOrElse(i) { i }, c)
                        },
                ) {
                    val lineStyle = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(750), fontSize = if (spotify) 26.sp else 30.sp, lineHeight = if (spotify) 31.sp else 38.sp, letterSpacing = (-0.3).sp, textAlign = align)
                    // Timed by words or syllables: the line being sung fills word by word (no glow).
                    // Galaxy: the whole line, as Spotify (Jorge, 10/11-nov), also in the full lyrics.
                    val words = if (prefs.lyricsKaraoke && sungNow && !spotify && lyrics?.sync == LyricsSync.WORD && !com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) remember(lyrics, i) { lyrics.karaokeWords(i) } else emptyList()
                    // The voice's place, frame by frame, read only where the line is drawn (Jorge's video of
                    // 4-nov: the fill stuck on the first word and the line lit all at once at its end).
                    // The player's position is no state of its own: nothing redrew the line since #167
                    // took away the list's mask, which used to redraw everything on every frame.
                    val voice = remember(i) { androidx.compose.runtime.mutableLongStateOf(container.player.currentPositionNow()) }
                    // The background vocals' words, while this line is sung.
                    val backWords = if (sungNow && lyrics?.sync == LyricsSync.WORD && line.background != null) remember(lyrics, i) { lyrics.backgroundWords(i) } else emptyList()
                    if (words.isNotEmpty() || backWords.isNotEmpty()) LaunchedEffect(i) { while (true) androidx.compose.runtime.withFrameMillis { t -> voice.longValue = container.player.voicePosition(t) } }
                    if (words.isNotEmpty()) com.rubengb.kalena.ui.player.KaraokeText(
                        text = line.text,
                        sungChars = { com.rubengb.kalena.domain.model.Lyrics.sungChars(words, line.text.length, voice.longValue) },
                        style = lineStyle,
                        dimColor = Color.White.copy(alpha = 0.35f),
                        words = words,
                        positionMs = { voice.longValue },
                        motion = !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion,
                        glow = false,
                    )
                    else Text(line.text, style = lineStyle, color = if (spotify && !sungNow) spotifyTint else Color.White)
                    // Background vocals («coros», Rubén 10-nov, 15:30: they never showed in Material):
                    // under their line while it is sung, as Galaxy and Apple Music show them: smaller,
                    // without the parentheses, much quieter than the line, lit word by word with their
                    // own times. Before, Material's lyrics drew only the line.
                    val back = line.background
                    if (back != null && back.text.isNotBlank()) androidx.compose.animation.AnimatedVisibility(
                        visible = !synced || sungNow,
                        enter = androidx.compose.animation.expandVertically(com.rubengb.kalena.ui.theme.Expressive.size()) +
                            androidx.compose.animation.fadeIn(tween(300, delayMillis = 150)),
                        exit = androidx.compose.animation.shrinkVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
                        label = "coros",
                    ) {
                        val backStyle = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(650), fontSize = 30.sp * BACK_SIZE, lineHeight = 30.sp * BACK_SIZE * 1.3f, textAlign = align)
                        val (backText, backCues) = remember(back.text, backWords) { com.rubengb.kalena.domain.model.Lyrics.unwrapBackground(back.text, backWords) }
                        if (backCues.isNotEmpty() && !com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) com.rubengb.kalena.ui.player.KaraokeText(
                            text = backText,
                            sungChars = { com.rubengb.kalena.domain.model.Lyrics.sungChars(backCues, backText.length, voice.longValue) },
                            style = backStyle,
                            modifier = Modifier.padding(top = 8.dp),
                            dimColor = Color.White.copy(alpha = BACK_DIM),
                            litColor = Color.White.copy(alpha = BACK_LIT),
                            words = backCues,
                            positionMs = { voice.longValue },
                            motion = !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion,
                            glow = false,
                        )
                        else Text(backText, style = backStyle, color = Color.White.copy(alpha = BACK_LIT), modifier = Modifier.padding(top = 8.dp))
                    }
                    if (translateOn) {
                        val tr = translation?.getOrNull(i)
                        val wait = tr == null || tr == "…"
                        if (line.text.isNotBlank()) Text(
                            if (wait) "…" else tr.orEmpty(),
                            style = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(500), fontSize = 18.sp, lineHeight = 24.sp, textAlign = align),
                            color = Color.White.copy(alpha = if (wait) waitAlpha else 0.75f),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}


/** How tall the fade at the top of the full lyrics is (about two thirds of a line). */
private val LYRICS_TOP_FADE = 56.dp

// Background vocals as Galaxy draws them (measured on Apple Music's recording, 13-oct): 65 % of the
// line's size, unlit 28 % and lit 47 % of white.
private const val BACK_SIZE = 0.65f
private const val BACK_DIM = 0.28f
private const val BACK_LIT = 0.47f


/** Frosted glass over the full player's background (its own blur source), as the tab bar's. */
@Composable
private fun Modifier.liquidGlassOver(shape: androidx.compose.ui.graphics.Shape): Modifier =
    liquidGlass(shape, state = LocalPlayerHaze.current)


/**
 * Material's «•••» of an instrumental pause (Rubén, 17-dic): Galaxy's dots
 * ([com.rubengb.kalena.ui.player.InterludeDots], each filling a third of the pause, the last
 * 600 ms swelling away) in the lyrics' colours, redrawn every frame from the player's position.
 */
@Composable
private fun MaterialPauseDots(gap: com.rubengb.kalena.domain.model.LyricGap, dot: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, lit: Color? = null) {
    val container = LocalAppContainer.current
    val scheme = MaterialTheme.colorScheme
    val at = remember { androidx.compose.runtime.mutableLongStateOf(container.player.currentPositionNow()) }
    LaunchedEffect(gap) { while (true) androidx.compose.runtime.withFrameMillis { at.longValue = container.player.currentPositionNow() } }
    com.rubengb.kalena.ui.player.InterludeDots(
        gap = gap,
        positionMs = { at.longValue },
        dot = dot,
        modifier = modifier,
        dimColor = (lit ?: scheme.onSurface).copy(alpha = 0.22f),
        litColor = lit ?: scheme.onSurface,
        motion = !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion,
    )
}

/** How far ahead of the singing the whole lyrics go up to the next line (Apple Music, 17-dic). */
private const val SCROLL_LEAD_MS = 500L

/** «Aspecto de la letra» as Spotify: the line being sung ~1,2 times the others (Jorge's video of 22-dic). */
private const val SPOTIFY_ACTIVE_GROW = 1.08f

/** As Spotify: the line being sung at about two fifths of the height. */
private const val SPOTIFY_LINE_AT = 0.38f

/**
 * The lines catching up one after another when the lyrics go to the next line (Apple Music, 17-dic).
 * The list goes on Material 3 Expressive's spatial spring (0,8 / 380); each line below the one it
 * goes to follows it [STAGGER_MS] later per line (up to 6), drawn behind by what it lags.
 */
private class LyricsCascade {
    private class Jump(val px: Float, val anchor: Int, val atMs: Long)
    private val jumps = ArrayList<Jump>()

    fun add(px: Float, anchor: Int, atMs: Long) {
        if (kotlin.math.abs(px) < 1f) return
        jumps.removeAll { atMs - it.atMs > LAST_MS }
        if (settleAt != 0L) { jumps.clear(); settleAt = 0L }
        jumps += Jump(px, anchor, atMs)
    }

    private var settleAt = 0L

    fun clear() { jumps.clear(); settleAt = 0L }

    /** The finger takes the list: the lag left goes in [SETTLE_MS]. */
    fun settle(nowMs: Long) { if (jumps.isNotEmpty() && nowMs > 0 && settleAt == 0L) settleAt = nowMs }

    fun active(nowMs: Long): Boolean {
        jumps.removeAll { nowMs - it.atMs > LAST_MS }
        if (settleAt != 0L && nowMs - settleAt > SETTLE_MS) clear()
        return jumps.isNotEmpty()
    }

    fun offset(index: Int, nowMs: Long): Float {
        var y = 0f
        for (j in jumps) {
            val delay = (index - j.anchor).coerceIn(0, 6) * STAGGER_MS
            val t = (nowMs - j.atMs - delay) / 1000f
            // The list itself goes on the same spring ([left] of the jump's own time); a lower line
            // lags behind it by what its delay leaves (never ahead: lines above go with the list).
            val tList = (nowMs - j.atMs) / 1000f
            val lagged = if (t <= 0f) 1f else left(t)
            y += j.px * (lagged - left(tList))
        }
        return if (settleAt == 0L) y else y * (1f - (nowMs - settleAt) / SETTLE_MS.toFloat()).coerceIn(0f, 1f)
    }

    /** What is left of the way at [t] s on a spring of damping 0,8 and stiffness 380 (can go below 0). */
    private fun left(t: Float): Float {
        val w = kotlin.math.sqrt(380f)
        val z = 0.8f
        val wd = w * kotlin.math.sqrt(1 - z * z)
        return kotlin.math.exp(-z * w * t) * (kotlin.math.cos(wd * t) + (z * w / wd) * kotlin.math.sin(wd * t))
    }

    private companion object {
        const val STAGGER_MS = 40
        const val LAST_MS = 1_400L
        const val SETTLE_MS = 150L
    }
}

/**
 * An empty side of the player (no lyrics, nothing coming next): its symbol in a cookie, a title and
 * a line of help, centred (3.8.5, as Ajustes' empty equalizer).
 */
@Composable
internal fun MaterialPaneEmpty(
    symbol: String, title: String, help: String?, modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.onSurface, helpColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Column(modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.popIn().size(72.dp).clip(CookieShape).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
            MSym(symbol, tint = scheme.onSecondaryContainer, size = 32.dp)
        }
        androidx.compose.material3.Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor, modifier = Modifier.padding(top = 14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (help != null) androidx.compose.material3.Text(help, style = MaterialTheme.typography.bodyMedium, color = helpColor, modifier = Modifier.padding(top = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
