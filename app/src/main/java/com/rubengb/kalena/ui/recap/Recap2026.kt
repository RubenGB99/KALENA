package com.rubengb.kalena.ui.recap

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.R
import com.rubengb.kalena.data.recap.RecapStats
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.KalenaLogo
import com.rubengb.kalena.ui.theme.Sonora
import java.time.Month
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Kalena Recap 2026 — the design approved by Rubén (sample video of 6/10/2026): colourful stories
 * with geometric backgrounds that move, one after another like Instagram's. Each year gets a new
 * design; this one belongs to 2026 only.
 */
object Recap2026Palette {
    val ink = Color(0xFF0E0F14)
    val cream = Color(0xFFF3EEE4)
    val teal = Color(0xFF46B3A9)
    val deep = Color(0xFF1F5E5B)
    val coral = Color(0xFFFF5A4E)
    val violet = Color(0xFF6B4CFF)
    val lime = Color(0xFFC6F432)
    val sun = Color(0xFFFFC23D)
    /** Colours of the bars, bubbles and ranks, in turn. */
    val accents = listOf(teal, lime, sun, coral, violet)
}

private val P = Recap2026Palette

private val Jakarta = FontFamily(
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_bold, FontWeight.Bold),
    Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

private fun text(size: TextUnit, weight: FontWeight = FontWeight.ExtraBold, spacing: TextUnit = 0.sp, line: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = Jakarta, fontSize = size, fontWeight = weight, letterSpacing = spacing, lineHeight = line)

private val es = Locale("es", "ES")

private fun Long.dots(): String = "%,d".format(this).replace(',', '.')

/** One story: how long it lasts, its background and what it shows at [t] milliseconds. */
private class Story(
    val key: String,
    val ms: Long,
    val background: Color,
    /** The song whose fragment sounds at [t] (null: no change). */
    val song: (t: Long) -> String? = { null },
    val content: @Composable (t: Long) -> Unit,
)

/**
 * The stories of [stats], one after another: tap on the right to go on, on the left to go back,
 * hold to pause. Stories without data are left out (a short first year has no genres yet, for
 * example). The last one stays until it is closed.
 */
@Composable
fun Recap2026(
    stats: RecapStats,
    name: String,
    onClose: () -> Unit,
    music: RecapMusic? = null,
    onShare: ((ImageBitmap) -> Unit)? = null,
    onCreatePlaylist: (suspend () -> Boolean)? = null,
    playlistMade: Boolean = false,
    onSeenAll: () -> Unit = {},
) {
    val stories = remember(stats, name) { buildStories(stats, name, onCreatePlaylist, playlistMade) }
    var index by remember { mutableIntStateOf(0) }
    var timeMs by remember { mutableLongStateOf(0L) }
    var paused by remember { mutableStateOf(false) }
    var muted by rememberSaveable { mutableStateOf(false) }
    // After the last story: the summary of the year (a card, not a story).
    var summary by rememberSaveable { mutableStateOf(false) }
    // Before the stories: the start screen, whose «Rebobinar» has to be pressed.
    var started by rememberSaveable { mutableStateOf(false) }
    // «Rebobinar»: 0 → 1 while the story runs backwards; null when not rewinding.
    var rewinding by remember { mutableStateOf<Float?>(null) }
    val story = stories[index]
    LaunchedEffect(index) { if (index == stories.lastIndex) onSeenAll() }
    val songNow = when {
        !started -> null
        summary -> stats.topSongs.firstOrNull()?.id
        else -> story.song(timeMs)
    }
    // The start screen has its own calm loop; it stops when the tape is rewound.
    LaunchedEffect(started) { if (!started) music?.playAmbient() else music?.stopAmbient() }
    LaunchedEffect(songNow) { music?.play(songNow) }
    LaunchedEffect(paused, rewinding != null) { music?.setPaused(paused || rewinding != null) }
    LaunchedEffect(muted) { music?.setMuted(muted) }
    val shot = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(rewinding != null) {
        if (rewinding == null) return@LaunchedEffect
        music?.stopAmbient()
        val sound = if (muted) null else runCatching { android.media.MediaPlayer.create(context, R.raw.recap_rewind) }.getOrNull()
        sound?.setOnCompletionListener { it.release() }
        sound?.start()
        val total = if (reduceMotion) 400L else REWIND_MS
        val start = withFrameMillis { it }
        while (true) {
            val p = ((withFrameMillis { it } - start).toFloat() / total).coerceIn(0f, 1f)
            rewinding = p
            if (p >= 1f) break
        }
        rewinding = null
        timeMs = 0
        index = 0
        started = true
    }
    LaunchedEffect(index, paused, started, summary) {
        if (paused || !started || summary) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (timeMs < story.ms) {
            val now = withFrameMillis { it }
            timeMs = (timeMs + (now - last)).coerceAtMost(story.ms)
            last = now
        }
        if (index < stories.lastIndex) {
            timeMs = 0
            index++
        } else {
            summary = true
        }
    }
    fun go(to: Int) {
        if (to > stories.lastIndex) {
            summary = true
            return
        }
        val target = to.coerceIn(0, stories.lastIndex)
        if (target == index) timeMs = 0 else {
            timeMs = 0
            index = target
        }
    }
    if (!started) {
        RecapStartScreen(
            year = stats.year,
            name = name,
            partial = (stats.firstDay?.monthValue ?: 1) > 1,
            rewinding = rewinding,
            muted = muted,
            onMute = if (music != null) ({ muted = !muted }) else null,
            onRewind = { if (rewinding == null) rewinding = 0f },
            onClose = onClose,
        )
        return
    }
    if (summary) {
        RecapSummaryScreen(
            stats = stats,
            name = name,
            muted = muted,
            onMute = if (music != null) ({ muted = !muted }) else null,
            onShare = onShare,
            onBack = { summary = false },
            onAgain = {
                summary = false
                timeMs = 0
                index = 0
            },
            onClose = onClose,
        )
        return
    }
    Box(Modifier.fillMaxSize()) {
        // What a shared picture shows: the story with its background and the brand, no buttons.
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    shot.record { this@drawWithContent.drawContent() }
                    drawLayer(shot)
                }
                .background(story.background),
        ) {
            // Taps and holds anywhere that is not a button of the story itself.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(stories.size) {
                        detectTapGestures(
                            onPress = {
                                paused = true
                                tryAwaitRelease()
                                paused = false
                            },
                            onTap = { offset -> if (offset.x < size.width / 3f) go(index - 1) else go(index + 1) },
                        )
                    },
            ) {}
            Box(
                Modifier
                    .fillMaxSize()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                key(story.key) { story.content(timeMs) }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, top = 19.dp).height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val onBg = onColor(story.background)
                KalenaLogo(size = 20.dp, tint = onBg)
                Spacer(Modifier.width(8.dp))
                Text("Kalena Recap", style = text(15.sp, FontWeight.Bold), color = onBg)
            }
        }
        // Progress bars, sound and the close button.
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val onBg = onColor(story.background)
                stories.forEachIndexed { i, s ->
                    val fill = when {
                        i < index -> 1f
                        i > index -> 0f
                        else -> (timeMs.toFloat() / s.ms).coerceIn(0f, 1f)
                    }
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(onBg.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(onBg))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val onBg = onColor(story.background)
                Spacer(Modifier.weight(1f))
                if (music != null) {
                    IconButton(onClick = { muted = !muted }) {
                        Icon(
                            if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (muted) "Activar el sonido" else "Silenciar",
                            tint = onBg,
                        )
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Cerrar Kalena Recap", tint = onBg) }
            }
        }
        if (onShare != null) {
            val onBg = onColor(story.background)
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
                    .clip(CircleShape)
                    .background(onBg.copy(alpha = 0.16f))
                    .clickable(role = Role.Button) {
                        scope.launch { runCatching { shot.toImageBitmap() }.getOrNull()?.let(onShare) }
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = onBg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Compartir esta historia", style = text(14.sp, FontWeight.Bold), color = onBg)
            }
        }
    }
}

/** Text colour that reads on each background. */
private const val REWIND_MS = 1_250L

private fun onColor(bg: Color): Color = if (bg == P.lime || bg == P.sun || bg == P.cream) P.ink else Color.White

// ---------------------------------------------------------------------------------------------
// The stories

private fun buildStories(s: RecapStats, name: String, onCreatePlaylist: (suspend () -> Boolean)?, playlistMade: Boolean): List<Story> {
    val year = s.year
    // The music: each story a song of the top, the n.º 1 kept for its own story (and the quiz
    // never plays it, it would give the answer away).
    val ids = s.topSongs.mapNotNull { it.id }
    fun pick(vararg ranks: Int): String? = ranks.asList().firstNotNullOfOrNull { ids.getOrNull(it) } ?: ids.firstOrNull()
    val first = ids.firstOrNull()
    // A first Recap that starts after January (2026: from 6 October) talks of «tus últimos meses».
    val partial = (s.firstDay?.monthValue ?: 1) > 1
    val firstName = name.trim().split(' ').firstOrNull().orEmpty().ifEmpty { "Hola" }
    val list = mutableListOf<Story>()
    list += Story("intro", 8_000, P.teal, song = { pick(1) }) { t -> Intro(t, firstName, partial, year) }
    list += Story("minutes", 9_000, P.coral, song = { pick(2, 1) }) { t -> Minutes(t, s.minutes) }
    if (s.topGenres.isNotEmpty()) list += Story("genres", 10_000, P.lime, song = { pick(3, 2, 1) }) { t -> Genres(t, s.genres, s.topGenres) }
    s.soundAge?.let { age -> list += Story("age", 9_000, P.violet, song = { pick(4, 3, 2, 1) }) { t -> SoundAge(t, age) } }
    if (s.topSongs.size >= 3) list += Story("quiz", 12_000, P.sun, song = { pick(2, 1) }) { t -> Quiz(t, s.songs, s.topSongs) }
    if (s.topSongs.isNotEmpty()) {
        val n = s.topSongs.size
        // Each song sounds while it is the last one revealed, as in TopSongs.
        list += Story("top", n * 5_000L + 4_000, P.ink, song = { t ->
            val shown = (n - ((t - 700).coerceAtLeast(0) / 5_000L).toInt()).coerceIn(1, n)
            s.topSongs[shown - 1].id
        }) { t -> TopSongs(t, s.topSongs, "Tu podio, de abajo arriba") }
        list += Story("song", 10_000, P.teal, song = { first }) { t -> SongOfTheYear(t, s.topSongs.first(), partial) }
    }
    if (s.topArtists.isNotEmpty()) list += Story("artists", 11_000, P.cream, song = { s.songOfArtist[s.topArtists.first().key] }) { t -> Artists(t, s.artists, s.topArtists) }
    val months = monthsWithMusic(s)
    if (months.size >= 2) list += Story("months", 10_000, P.ink, song = { pick(1) }) { t -> MonthByMonth(t, months, partial) }
    s.longestStreak?.takeIf { it.days >= 2 }?.let { streak ->
        list += Story("streak", 9_000, P.coral, song = { s.songOfArtist[streak.artist] }) { t -> Streak(t, streak) }
    }
    val playlist = onCreatePlaylist?.takeIf { s.yearSongs.size >= 2 }
    list += Story("outro", 8_000, P.teal, song = { first }) { t -> Outro(t, year, partial, playlist, playlistMade) }
    return list
}

/** Month, its minutes and who led it, from the first month with music to the last one. */
private fun monthsWithMusic(s: RecapStats): List<Triple<Month, Long, String?>> {
    val first = s.minutesByMonth.indexOfFirst { it > 0 }
    val last = s.minutesByMonth.indexOfLast { it > 0 }
    if (first < 0) return emptyList()
    return (first..last).map { i -> Month.of(i + 1).let { m -> Triple(m, s.minutesByMonth[i], s.artistByMonth[m]?.name) } }
}

// ---------------------------------------------------------------------------------------------
// Motion helpers: everything enters softly and in turn; «Reducir movimiento» shows it at once.

private fun ease(x: Float): Float = FastOutSlowInEasing.transform(x.coerceIn(0f, 1f))

/** 0 → 1 over [durationMs] starting at [delayMs]. */
private fun progress(t: Long, delayMs: Long, durationMs: Long = 600): Float = ease((t - delayMs).toFloat() / durationMs)

@Composable
private fun Modifier.enter(t: Long, delayMs: Long, rise: Dp = 18.dp): Modifier {
    val reduce = Sonora.visual.reduceMotion
    val p = if (reduce) 1f else progress(t, delayMs)
    return graphicsLayer {
        alpha = p
        translationY = (1f - p) * rise.toPx()
    }
}

/** Seconds since the story started, for the backgrounds that keep moving. */
@Composable
private fun seconds(t: Long): Float = if (Sonora.visual.reduceMotion) 0f else t / 1000f

@Composable
private fun StoryText(
    value: String,
    style: TextStyle,
    color: Color,
    t: Long,
    delayMs: Long,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(value, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier.enter(t, delayMs))
}

@Composable
private fun StoryColumn(top: Dp = 110.dp, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = top)) { content() }
}

// ---------------------------------------------------------------------------------------------
// 1 · Intro

@Composable
private fun Intro(t: Long, firstName: String, partial: Boolean, year: Int) {
    val sec = seconds(t)
    EqualizerBars(sec, colors = P.accents, modifier = Modifier.fillMaxSize(), heightFraction = 0.34f)
    Box(Modifier.fillMaxSize()) {
        KalenaLogo(
            size = 300.dp,
            tint = P.deep.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 70.dp, y = 120.dp).graphicsLayer { rotationZ = 8f * sin(sec * 0.6f) },
        )
    }
    StoryColumn(top = 180.dp) {
        StoryText("$firstName, ya está rebobinado.", text(20.sp, FontWeight.Medium), Color.White, t, 200)
        StoryText(if (partial) "Tus últimos meses," else "Tu $year,", text(30.sp, spacing = (-1).sp), Color.White, t, 450)
        StoryText("en bucle.", text(64.sp, spacing = (-2).sp, line = 64.sp), Color.White, t, 700)
        Spacer(Modifier.height(16.dp))
        StoryText("Kalena Recap $year", text(16.sp, FontWeight.Medium), Color.White.copy(alpha = 0.85f), t, 1_200)
    }
}

/**
 * The rewind: the story plays backwards fast (its own entrances undone), with the lines of a
 * tape being rewound and the ◀◀ sign, while [progress] goes from 0 to 1.
 */
@Composable
private fun RewindOverlay(progress: Float, onBg: Color, showIcon: Boolean = true) {
    Canvas(Modifier.fillMaxSize()) {
        val lines = 14
        val gap = size.height / lines
        val shift = (progress * 9f % 1f) * gap
        for (i in -1..lines) {
            val y = size.height - (i * gap + shift)
            drawRect(onBg.copy(alpha = 0.10f), topLeft = Offset(0f, y), size = Size(size.width, 3.dp.toPx()))
        }
    }
    if (showIcon) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val pulse = 1f + 0.12f * sin(progress * 6f * PI.toFloat())
        Icon(
            Icons.Rounded.FastRewind,
            contentDescription = "Rebobinando",
            tint = onBg,
            modifier = Modifier.size(120.dp).graphicsLayer {
                scaleX = pulse
                scaleY = pulse
                alpha = (if (progress < 0.85f) 1f else (1f - progress) / 0.15f) * 0.9f
            },
        )
    }
}

// 2 · Minutes

@Composable
private fun Minutes(t: Long, minutes: Long) {
    VinylGrooves(seconds(t), Modifier.fillMaxSize())
    val shown = if (Sonora.visual.reduceMotion) minutes else (minutes * ease((t - 700) / 2_400f)).roundToInt().toLong()
    StoryColumn {
        StoryText("El contador de Kalena marca", text(18.sp, FontWeight.Medium), P.ink, t, 100)
        StoryText(shown.dots(), text(88.sp, spacing = (-4).sp, line = 92.sp), P.ink, t, 400, maxLines = 1)
        StoryText("minutos", text(26.sp), P.ink, t, 400)
        Spacer(Modifier.height(12.dp))
        val days = minutes / 1440f
        val line = when {
            days >= 1.5f -> "Eso son ${days.roundToInt()} días sin bajar el volumen."
            minutes >= 120 -> "${(minutes / 60f).roundToInt()} horas: ninguna película aguanta tanto."
            else -> "Esto solo está calentando."
        }
        StoryText(line, text(16.sp, FontWeight.Medium), P.ink, t, 1_400)
    }
}

// 3 · Genres

@Composable
private fun Genres(t: Long, count: Int, top: List<RecapStats.Entry>) {
    Waves(seconds(t), listOf(P.ink, P.violet), Modifier.fillMaxSize(), baseline = 0.82f)
    StoryColumn {
        StoryText(if (count == 1) "Un solo género, sin dudarlo." else "Saltaste entre $count géneros.", text(17.sp, FontWeight.Medium), P.ink, t, 100)
        StoryText(if (top.size == 1) "Fiel a un solo género:" else "Tu mezcla, por orden:", text(26.sp), P.ink, t, 300)
        Spacer(Modifier.height(16.dp))
        top.forEachIndexed { i, g ->
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.enter(t, 800L + i * 350L)) {
                Text("${i + 1}", style = text(14.sp, FontWeight.Bold), color = P.ink, modifier = Modifier.width(18.dp).padding(bottom = 6.dp))
                Text(g.name, style = text((40 - i * 5).sp, spacing = (-1).sp), color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// 4 · Sound age

@Composable
private fun SoundAge(t: Long, age: Int) {
    RotatingArcs(seconds(t), Modifier.fillMaxSize())
    StoryColumn {
        StoryText("Si tu música fuera una persona, tendría", text(18.sp, FontWeight.Medium), Color.White, t, 100)
        StoryText("$age", text(150.sp, spacing = (-7).sp, line = 150.sp), Color.White, t, 400, maxLines = 1)
        StoryText("años", text(28.sp), Color.White, t, 500)
        Spacer(Modifier.height(10.dp))
        val line = when {
            age < 30 -> "Recién salida del horno."
            age < 45 -> "Mitad estreno, mitad recuerdo."
            age < 60 -> "Con canas bien puestas y mucho que contar."
            else -> "Una leyenda de las de antes."
        }
        StoryText(line, text(16.sp, FontWeight.Medium), Color.White.copy(alpha = 0.9f), t, 1_200)
    }
}

// 5 · Guess your n.º 1

@Composable
private fun Quiz(t: Long, songs: Int, top: List<RecapStats.Entry>) {
    val options = remember(top) { top.take(4).shuffled(java.util.Random(top.first().key.hashCode().toLong())) }
    var picked by remember { mutableStateOf<String?>(null) }
    // Nobody answered: it answers itself.
    val answer = picked ?: if (t > 8_000) top.first().key else null
    StoryColumn {
        StoryText(if (songs == 1) "Por tus oídos pasó 1 canción." else "Por tus oídos pasaron ${songs.toLong().dots()} canciones.", text(16.sp, FontWeight.Medium), P.ink, t, 100)
        StoryText("Una sonó más que ninguna. ¿Cuál?", text(26.sp, line = 30.sp), P.ink, t, 300)
        Spacer(Modifier.height(18.dp))
        options.forEachIndexed { i, e ->
            val correct = e.key == top.first().key
            val revealed = answer != null
            val bg = when {
                revealed && correct -> P.ink
                else -> Color.Transparent
            }
            Row(
                Modifier
                    .padding(bottom = 10.dp)
                    .enter(t, 700L + i * 150L)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .border(2.dp, P.ink.copy(alpha = if (revealed && !correct) 0.25f else 1f), RoundedCornerShape(16.dp))
                    .clickable(enabled = !revealed, role = Role.Button) { picked = e.key }
                    .padding(8.dp)
                    .graphicsLayer { alpha = if (revealed && !correct) 0.45f else 1f },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(e.art, null, Modifier.size(44.dp), ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    e.name + if (revealed && correct) "  ✓" else "",
                    style = text(17.sp, FontWeight.Bold),
                    color = if (revealed && correct) P.lime else P.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (answer != null) {
            val right = picked == top.first().key
            Text(
                when {
                    picked == null -> "Te lo decimos: «${top.first().name}»."
                    right -> "¡Bingo! Te conoces bien."
                    else -> "Uy, no. Era «${top.first().name}»."
                },
                style = text(20.sp),
                color = P.ink,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

// 6 · Top songs, from the 5th to the 1st, 5 seconds each

@Composable
private fun TopSongs(t: Long, top: List<RecapStats.Entry>, title: String) {
    Waves(seconds(t), listOf(P.teal, P.coral), Modifier.fillMaxSize(), baseline = 0.9f, top = true)
    val n = top.size
    val reduce = Sonora.visual.reduceMotion
    // Under the top wave, so nothing crosses the title.
    StoryColumn(top = 190.dp) {
        StoryText(title, text(30.sp, spacing = (-1).sp, line = 32.sp), Color.White, t, 100)
        // The rank just shown, and the intrigue while the n.º 1 is still to come.
        val shown = (n - ((t - 700).coerceAtLeast(0) / 5_000L).toInt()).coerceIn(1, n)
        Text(
            if (shown == 2 && n > 1) "Redoble de tambores…" else "n.º $shown",
            style = text(16.sp, FontWeight.Bold),
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(top = 6.dp).enter(t, 400),
        )
        Spacer(Modifier.height(16.dp))
        top.forEachIndexed { i, e ->
            val rank = i + 1
            // The last one first: n.º n at once, then one more every 5 s, the n.º 1 last.
            val at = (n - rank) * 5_000L + 700
            val p = if (reduce) (if (t >= at) 1f else 0f) else progress(t, at, 900)
            Row(
                Modifier
                    .padding(bottom = 10.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = p
                        val s = 0.92f + 0.08f * p
                        scaleX = s
                        scaleY = s
                    }
                    .then(if (Build.VERSION.SDK_INT >= 31 && p < 1f) Modifier.blur((14 * (1f - p)).dp) else Modifier)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (rank == 1) P.teal.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$rank", style = text(30.sp), color = P.accents[i % P.accents.size], modifier = Modifier.width(34.dp))
                Artwork(e.art, null, Modifier.size(54.dp), ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = text(18.sp, FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    e.detail?.let { Text(it, style = text(13.sp, FontWeight.Medium), color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

// 7 · Song of the year

@Composable
private fun SongOfTheYear(t: Long, song: RecapStats.Entry, partial: Boolean) {
    EqualizerBars(seconds(t), colors = listOf(P.ink, P.cream, P.deep), modifier = Modifier.fillMaxSize(), heightFraction = 0.24f)
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 120.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(
            song.art,
            "Portada de ${song.name}",
            Modifier.size(230.dp).enter(t, 200, rise = 40.dp),
            ArtSize.LARGE,
            shape = RoundedCornerShape(24.dp),
        )
        Spacer(Modifier.height(26.dp))
        StoryText("La que más pusiste en bucle", text(16.sp, FontWeight.Medium), P.ink, t, 700)
        StoryText(song.name, text(38.sp, spacing = (-1).sp, line = 40.sp), P.ink, t, 900, maxLines = 2)
        StoryText(
            listOfNotNull(song.detail, "sonó ${song.plays} ${if (song.plays == 1) "vez" else "veces"}").joinToString(" · "),
            text(15.sp, FontWeight.Medium),
            P.ink,
            t,
            1_300,
        )
    }
}

// 8 · Top artists, as bubbles

@Composable
private fun Artists(t: Long, count: Int, top: List<RecapStats.Entry>) {
    StoryColumn {
        StoryText(if (count == 1) "1 artista pasó por tus auriculares." else "$count artistas pasaron por tus auriculares.", text(17.sp, FontWeight.Medium), P.ink, t, 100)
        StoryText(if (top.size == 1) "Y se quedó a vivir:" else "Estos se quedaron a vivir:", text(26.sp), P.ink, t, 300)
    }
    // Where each bubble goes (fractions of the screen) and how big it is: the n.º 1, the biggest.
    val spots = listOf(
        Triple(0.62f, 0.33f, 150.dp),
        Triple(0.22f, 0.44f, 118.dp),
        Triple(0.66f, 0.56f, 100.dp),
        Triple(0.28f, 0.66f, 88.dp),
        Triple(0.68f, 0.76f, 78.dp),
    )
    val sec = seconds(t)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        top.take(5).forEachIndexed { i, e ->
            val (fx, fy, size) = spots[i]
            // Smallest first, the n.º 1 last.
            val delay = 800L + (top.size - 1 - i) * 450L
            val bob = 6f * sin(sec * 1.3f + i)
            Column(
                Modifier
                    .offset(x = maxWidth * fx - size / 2, y = maxHeight * fy - size / 2 + bob.dp)
                    .enter(t, delay, rise = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Artwork(
                    e.id?.let { ArtworkRef(it, null) },
                    null,
                    Modifier.size(size).border(4.dp, P.accents[i % P.accents.size], CircleShape),
                    ArtSize.MEDIUM,
                    shape = CircleShape,
                    monogram = e.name,
                )
                Text("${i + 1}. ${e.name}", style = text(13.sp, FontWeight.Bold), color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(size + 40.dp).padding(top = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

// 9 · Month by month

@Composable
private fun MonthByMonth(t: Long, months: List<Triple<Month, Long, String?>>, partial: Boolean) {
    StoryColumn {
        StoryText(if (partial) "Tus meses, a todo volumen" else "Tu año, a todo volumen", text(30.sp, spacing = (-1).sp), Color.White, t, 100)
        StoryText("Más alta la barra, más volumen. Encima, quién sonaba.", text(15.sp, FontWeight.Medium), Color.White.copy(alpha = 0.8f), t, 300)
    }
    val max = months.maxOf { it.second }.coerceAtLeast(1)
    val reduce = Sonora.visual.reduceMotion
    Row(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 260.dp, bottom = 60.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        months.forEachIndexed { i, (month, minutes, artist) ->
            val grow = if (reduce) 1f else progress(t, 600L + i * 180L, 900)
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                if (artist != null) {
                    Text(
                        artist,
                        style = text(11.sp, FontWeight.Bold),
                        color = Color.White.copy(alpha = grow),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 6.dp).vertical(),
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.78f * (minutes.toFloat() / max) * grow + 0.004f)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(P.accents[i % P.accents.size]),
                )
                Text(
                    month.getDisplayName(DateTextStyle.NARROW, es).uppercase(es),
                    style = text(12.sp, FontWeight.Bold),
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** Text written upwards (for the artist over each bar), at most 110 dp long. */
private fun Modifier.vertical(): Modifier = layout { measurable, _ ->
    val p = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = 110.dp.roundToPx()))
    layout(p.height, p.width) {
        // Turned around its centre, so it fits the rotated box.
        p.placeWithLayer(p.height / 2 - p.width / 2, p.width / 2 - p.height / 2) { rotationZ = -90f }
    }
}

// 10 · Longest streak

@Composable
private fun Streak(t: Long, streak: RecapStats.Streak) {
    StoryColumn {
        StoryText("Tu racha más fiel", text(18.sp, FontWeight.Medium), P.ink, t, 100)
        StoryText("${streak.days} días", text(80.sp, spacing = (-4).sp, line = 84.sp), P.ink, t, 400, maxLines = 1)
        StoryText("seguidos con ${streak.artist} en tu día a día", text(20.sp, FontWeight.Bold), P.ink, t, 700)
    }
    // A calendar: one circle per day, filling up day by day.
    val total = ((streak.days + 6) / 7 * 7).coerceIn(7, 35)
    val reduce = Sonora.visual.reduceMotion
    Column(
        Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 380.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        (0 until total / 7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                (0 until 7).forEach { col ->
                    val day = row * 7 + col
                    val filled = day < streak.days && (reduce || t > 1_000 + day * (3_000L / streak.days.coerceAtLeast(1)))
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (filled) P.ink else Color.Transparent)
                            .border(2.dp, P.ink.copy(alpha = if (day < streak.days) 0.9f else 0.3f), CircleShape),
                    )
                }
            }
        }
    }
}

// 11 · Thanks

@Composable
private fun Outro(t: Long, year: Int, partial: Boolean, onCreatePlaylist: (suspend () -> Boolean)?, playlistMade: Boolean) {
    EqualizerBars(seconds(t), colors = P.accents, modifier = Modifier.fillMaxSize(), heightFraction = 0.28f)
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 170.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KalenaLogo(size = 150.dp, tint = P.deep, modifier = Modifier.enter(t, 100, rise = 30.dp))
        Spacer(Modifier.height(24.dp))
        StoryText(if (partial) "Esto ha sido la cara A." else "Fin del disco de $year.", text(32.sp, spacing = (-1).sp, line = 36.sp), Color.White, t, 500)
        Spacer(Modifier.height(8.dp))
        StoryText(
            if (partial) "La cara B empieza ahora. Nos vemos en el Recap ${year + 1}." else "Dale la vuelta: nos vemos en el Recap ${year + 1}.",
            text(16.sp, FontWeight.Medium),
            Color.White.copy(alpha = 0.9f),
            t,
            900,
        )
        if (onCreatePlaylist != null) {
            Spacer(Modifier.height(28.dp))
            YearPlaylistButton(t, year, partial, playlistMade, onCreatePlaylist)
        }
    }
}

/** The year's playlist in Jellyfin: the most played songs, the n.º 1 first. */
@Composable
private fun YearPlaylistButton(t: Long, year: Int, partial: Boolean, made: Boolean, onCreate: suspend () -> Boolean) {
    // null: not yet; true: created; false: it failed (try again).
    var done by rememberSaveable { mutableStateOf(if (made) true else null) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.enter(t, 1_300)) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(if (done == true) P.deep else P.ink)
                .clickable(enabled = done != true && !working, role = Role.Button) {
                    working = true
                    scope.launch {
                        done = onCreate()
                        working = false
                    }
                }
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (done == true) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = null,
                tint = P.lime,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    working -> "Creando…"
                    done == true -> "Playlist creada"
                    else -> "Crear playlist"
                },
                style = text(16.sp, FontWeight.Bold),
                color = Color.White,
            )
        }
        Text(
            when (done) {
                true -> "«Kalena Recap $year» ya está en tus playlists."
                false -> "No se pudo crear. Inténtalo otra vez."
                null -> if (partial) "Tus canciones más escuchadas de estos meses." else "Tus canciones más escuchadas de $year."
            },
            style = text(13.sp, FontWeight.Medium),
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Backgrounds (geometric, drawn by Kalena)

@Composable
private fun EqualizerBars(sec: Float, colors: List<Color>, modifier: Modifier, heightFraction: Float, bars: Int = 16) {
    Canvas(modifier) {
        val w = size.width / bars
        for (i in 0 until bars) {
            val phase = sin(sec * (1.6f + (i % 5) * 0.35f) + i * 1.7f) * 0.5f + 0.5f
            val h = size.height * heightFraction * (0.25f + 0.75f * phase)
            drawRoundRect(
                colors[i % colors.size],
                topLeft = Offset(i * w + w * 0.18f, size.height - h),
                size = Size(w * 0.64f, h + 20f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.32f),
            )
        }
    }
}

@Composable
private fun VinylGrooves(sec: Float, modifier: Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height * 0.86f)
        val stroke = Stroke(2.dp.toPx())
        for (i in 0 until 16) {
            drawCircle(P.ink.copy(alpha = 0.8f), radius = size.width * 0.18f + i * 14.dp.toPx(), center = c, style = stroke)
        }
        val pulse = 1f + 0.04f * sin(sec * 2.4f)
        drawCircle(P.cream, radius = size.width * 0.14f * pulse, center = c)
    }
}

@Composable
private fun Waves(sec: Float, colors: List<Color>, modifier: Modifier, baseline: Float, top: Boolean = false) {
    Canvas(modifier) {
        colors.forEachIndexed { k, color ->
            val path = Path()
            val y0 = size.height * (baseline + k * 0.04f)
            val amp = 26.dp.toPx()
            var x = 0f
            path.moveTo(0f, y0)
            while (x <= size.width) {
                path.lineTo(x, y0 + amp * sin((x / size.width) * 2f * PI.toFloat() + sec * (1.2f + k * 0.5f) + k).toFloat())
                x += 8f
            }
            drawPath(path, color, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
            if (top) {
                val p2 = Path()
                val y1 = size.height * (0.16f + k * 0.03f)
                x = 0f
                p2.moveTo(0f, y1)
                while (x <= size.width) {
                    p2.lineTo(x, y1 + amp * sin((x / size.width) * 2f * PI.toFloat() - sec * (1f + k * 0.4f) + 2 * k).toFloat())
                    x += 8f
                }
                drawPath(p2, colors[(k + 1) % colors.size].copy(alpha = 0.9f), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
private fun RotatingArcs(sec: Float, modifier: Modifier) {
    Canvas(modifier) {
        // Low enough to leave the text above it clear.
        val c = Offset(size.width * 0.55f, size.height * 0.88f)
        val big = size.width * 0.62f
        val small = size.width * 0.42f
        drawArc(
            P.sun, sec * 40f, 270f, false,
            topLeft = Offset(c.x - big, c.y - big), size = Size(big * 2, big * 2),
            style = Stroke(34.dp.toPx(), cap = StrokeCap.Butt),
        )
        drawArc(
            P.coral, -sec * 55f + 90f, 300f, false,
            topLeft = Offset(c.x - small, c.y - small), size = Size(small * 2, small * 2),
            style = Stroke(26.dp.toPx(), cap = StrokeCap.Butt),
        )
    }
}


// ---------------------------------------------------------------------------------------------
// The summary: once the stories are over, the year on one card (to keep or share).

@Composable
private fun RecapSummaryScreen(
    stats: RecapStats,
    name: String,
    muted: Boolean,
    onMute: (() -> Unit)?,
    onShare: ((ImageBitmap) -> Unit)?,
    onBack: () -> Unit,
    onAgain: () -> Unit,
    onClose: () -> Unit,
) {
    val card = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val elapsed by produceState(0L) {
        val start = withFrameMillis { it }
        while (true) value = withFrameMillis { it } - start
    }
    Box(Modifier.fillMaxSize().background(P.ink)) {
        Waves(seconds(elapsed), listOf(P.teal, P.violet), Modifier.fillMaxSize(), baseline = 0.95f)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a la última historia", tint = Color.White) }
                Text("Tu resumen", style = text(16.sp, FontWeight.Bold), color = Color.White, modifier = Modifier.weight(1f))
                if (onMute != null) {
                    IconButton(onClick = onMute) {
                        Icon(
                            if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (muted) "Activar el sonido" else "Silenciar",
                            tint = Color.White,
                        )
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Cerrar Kalena Recap", tint = Color.White) }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                // As big as fits, in the proportion of a phone screen (good for sharing).
                val width = minOf(maxWidth, maxHeight * 0.58f)
                Box(
                    Modifier
                        .size(width, width / 0.58f)
                        .drawWithContent {
                            card.record { this@drawWithContent.drawContent() }
                            drawLayer(card)
                        },
                ) {
                    SummaryCard(stats, name)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                SummaryButton(Icons.Rounded.Replay, "Ver otra vez", P.cream.copy(alpha = 0.14f), Color.White, onAgain)
                if (onShare != null) {
                    SummaryButton(Icons.Rounded.Share, "Compartir", P.lime, P.ink) {
                        scope.launch { runCatching { card.toImageBitmap() }.getOrNull()?.let(onShare) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = text(15.sp, FontWeight.Bold), color = fg)
    }
}

/**
 * The card itself: the n.º 1 artist framed by the Recap's shapes, the year standing up on the
 * side, the five artists and five songs, the minutes and the genre, and Kalena's mark.
 */
@Composable
private fun SummaryCard(s: RecapStats, name: String) {
    val partial = (s.firstDay?.monthValue ?: 1) > 1
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(26.dp))
            .background(P.cream),
    ) {
        val w = maxWidth
        val pad = w * 0.06f
        Column(Modifier.fillMaxSize()) {
            // Top: the year on a coral band and the n.º 1 artist on the Recap's shapes.
            Row(Modifier.fillMaxWidth().weight(0.48f)) {
                Box(
                    Modifier.fillMaxHeight().width(w * 0.2f).background(P.coral),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${s.year}",
                        style = text((w.value * 0.15f).sp, spacing = (-1).sp),
                        color = P.ink,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.standingUp(),
                    )
                }
                Box(Modifier.fillMaxHeight().weight(1f), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(P.lime, radius = size.minDimension * 0.42f, center = Offset(size.width * 0.78f, size.height * 0.24f))
                        drawRect(P.teal, topLeft = Offset(0f, size.height * 0.62f), size = Size(size.width * 0.5f, size.height * 0.38f))
                        drawArc(P.violet, 180f, 90f, useCenter = true, topLeft = Offset(size.width * 0.55f, size.height * 0.6f), size = Size(size.width * 0.9f, size.height * 0.9f))
                    }
                    val artist = s.topArtists.firstOrNull()
                    Artwork(
                        artist?.id?.let { ArtworkRef(it, null) } ?: s.topSongs.firstOrNull()?.art,
                        artist?.name,
                        Modifier.fillMaxHeight(0.78f).aspectRatio(1f).border(4.dp, P.ink, RoundedCornerShape(18.dp)),
                        ArtSize.LARGE,
                        shape = RoundedCornerShape(18.dp),
                        monogram = artist?.name,
                    )
                }
            }
            // The lists.
            Row(Modifier.fillMaxWidth().weight(0.32f).padding(start = pad, end = pad, top = pad * 0.8f)) {
                SummaryList("Tus artistas", s.topArtists.map { it.name }, Modifier.weight(1f))
                Spacer(Modifier.width(pad * 0.6f))
                SummaryList("Tus canciones", s.topSongs.map { it.name }, Modifier.weight(1f))
            }
            // The numbers.
            Row(Modifier.fillMaxWidth().weight(0.12f).padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
                SummaryFigure("Minutos en bucle", s.minutes.dots(), Modifier.weight(1f))
                Spacer(Modifier.width(pad * 0.6f))
                SummaryFigure("Tu género", s.topGenres.firstOrNull()?.name ?: "—", Modifier.weight(1f))
            }
            // Kalena's mark.
            Row(
                Modifier.fillMaxWidth().weight(0.08f).background(P.ink).padding(horizontal = pad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KalenaLogo(size = 20.dp, tint = P.lime)
                Spacer(Modifier.width(8.dp))
                Text("Kalena Recap", style = text(14.sp, FontWeight.Bold), color = Color.White, modifier = Modifier.weight(1f))
                Text(
                    listOfNotNull(name.trim().split(' ').firstOrNull()?.takeIf { it.isNotBlank() }, if (partial) "tus últimos meses" else "${s.year}").joinToString(" · "),
                    style = text(12.sp, FontWeight.Medium),
                    color = P.cream.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SummaryList(title: String, items: List<String>, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = text(13.sp, FontWeight.Medium), color = P.ink.copy(alpha = 0.7f))
        Spacer(Modifier.height(4.dp))
        items.take(5).forEachIndexed { i, item ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                Text("${i + 1}", style = text(14.sp), color = P.accents[i % P.accents.size].let { if (it == P.lime || it == P.sun) P.deep else it }, modifier = Modifier.width(16.dp))
                Text(item, style = text(14.sp, FontWeight.Bold), color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SummaryFigure(title: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = text(13.sp, FontWeight.Medium), color = P.ink.copy(alpha = 0.7f))
        Text(value, style = text(24.sp, spacing = (-0.5).sp), color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Text turned to stand up (bottom to top), taking the rotated room. */
private fun Modifier.standingUp(): Modifier = layout { measurable, _ ->
    val p = measurable.measure(androidx.compose.ui.unit.Constraints())
    layout(p.height, p.width) {
        p.placeWithLayer(p.height / 2 - p.width / 2, p.width / 2 - p.height / 2) { rotationZ = -90f }
    }
}


// ---------------------------------------------------------------------------------------------
// The start: the tape is recorded; «Rebobinar» (which has to be pressed) starts the Recap.

@Composable
private fun RecapStartScreen(
    year: Int,
    name: String,
    partial: Boolean,
    rewinding: Float?,
    muted: Boolean,
    onMute: (() -> Unit)?,
    onRewind: () -> Unit,
    onClose: () -> Unit,
) {
    val elapsed by produceState(0L) {
        val start = withFrameMillis { it }
        while (true) value = withFrameMillis { it } - start
    }
    val sec = seconds(elapsed)
    val firstName = name.trim().split(' ').firstOrNull().orEmpty()
    val p = rewinding ?: 0f
    Box(Modifier.fillMaxSize().background(P.ink)) {
        // The reels: grooves turning slowly, and fast backwards while rewinding.
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.52f)
            val turn = sec * 24f - ease(p) * 900f
            for (i in 0 until 9) {
                val r = size.width * 0.2f + i * 16.dp.toPx()
                drawArc(
                    color = P.accents[i % P.accents.size].copy(alpha = 0.55f - i * 0.04f),
                    startAngle = turn * (1f + i * 0.08f) + i * 37f,
                    sweepAngle = 200f - i * 12f,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2, r * 2),
                    style = Stroke(5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            if (onMute != null) {
                IconButton(onClick = onMute) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (muted) "Activar el sonido" else "Silenciar",
                        tint = Color.White,
                    )
                }
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Cerrar Kalena Recap", tint = Color.White) }
        }
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 84.dp, start = 28.dp, end = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KalenaLogo(size = 22.dp, tint = P.lime)
                Spacer(Modifier.width(8.dp))
                Text("Kalena Recap $year", style = text(17.sp, FontWeight.Bold), color = Color.White)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                (if (firstName.isNotBlank()) "$firstName, " else "") + if (partial) "tus últimos meses ya están grabados." else "tu $year ya está grabado.",
                style = text(24.sp, line = 30.sp),
                color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        // The button, in the middle of the reels.
        Box(
            Modifier.fillMaxSize().padding(bottom = 0.dp),
            contentAlignment = BiasAlignment(0f, 0.04f),
        ) {
            val pulse = if (rewinding != null || Sonora.visual.reduceMotion) 1f else 1f + 0.05f * sin(sec * 3f)
            Box(
                Modifier
                    .size(132.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                        rotationZ = -ease(p) * 360f
                    }
                    .clip(CircleShape)
                    .background(P.lime)
                    .clickable(enabled = rewinding == null, role = Role.Button, onClickLabel = "Rebobinar y empezar", onClick = onRewind),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.FastRewind, contentDescription = "Rebobinar", tint = P.ink, modifier = Modifier.size(64.dp))
            }
        }
        Text(
            if (rewinding != null) "Rebobinando…" else "Pulsa para rebobinar",
            style = text(16.sp, FontWeight.Bold),
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 56.dp),
        )
        rewinding?.let { RewindOverlay(it, Color.White, showIcon = false) }
    }
}
