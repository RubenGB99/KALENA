package com.rubengb.kalena.ui.material

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import java.time.DayOfWeek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/** What «Tu mes en Kalena» shows, worked out from the listening history of the month. */
data class MonthSummary(
    val month: YearMonth,
    val minutes: Long,
    /** Change against the month before, in %, when there was listening then. */
    val change: Int?,
    val songs: Int,
    val artists: Int,
    val topSongs: List<Ranked>,
    val topArtist: Ranked?,
    val topAlbum: Ranked?,
    /** Minutes by day of the week, Monday first. */
    val byWeekday: List<Long>,
    val firstDiscovery: Ranked?,
) {
    data class Ranked(val name: String, val detail: String?, val plays: Int, val minutes: Long, val art: ArtworkRef?)

    companion object {
        /** A listen counts in rankings with 30 s or half the song heard (as Recap). */
        private fun counts(p: ListeningLog.Play) = p.ms >= 30_000 || (p.dur > 0 && p.ms * 2 >= p.dur)

        fun of(month: YearMonth, plays: List<ListeningLog.Play>, before: List<ListeningLog.Play>, earlierIds: Set<String>, zone: ZoneId = ZoneId.systemDefault()): MonthSummary {
            val counted = plays.filter(::counts)
            val minutes = plays.sumOf { it.ms } / 60_000
            val prev = before.sumOf { it.ms } / 60_000
            fun rank(key: (ListeningLog.Play) -> String?, make: (List<ListeningLog.Play>) -> Ranked) =
                counted.groupBy(key).filterKeys { it != null }.values.sortedWith(compareByDescending<List<ListeningLog.Play>> { it.size }.thenByDescending { l -> l.sumOf { it.ms } }).map(make)
            val songs = rank({ it.id }) { l -> Ranked(l[0].title, l[0].artists.joinToString(", "), l.size, l.sumOf { it.ms } / 60_000, l[0].art) }
            val artists = rank({ it.artists.firstOrNull() }) { l -> Ranked(l[0].artists.first(), null, l.size, l.sumOf { it.ms } / 60_000, l[0].artistId?.let { ArtworkRef(it, null) } ?: l[0].art) }
            val albums = rank({ it.albumId }) { l -> Ranked(l[0].album ?: l[0].title, l[0].artists.firstOrNull(), l.size, l.sumOf { it.ms } / 60_000, l[0].art) }
            val week = LongArray(7)
            plays.forEach { p -> week[Instant.ofEpochMilli(p.t).atZone(zone).dayOfWeek.value - 1] += p.ms / 60_000 }
            val discovery = counted.firstOrNull { it.id !in earlierIds }?.let { p -> Ranked(p.title, p.artists.joinToString(", "), counted.count { it.id == p.id }, 0, p.art) }
            return MonthSummary(
                month, minutes, if (prev > 0) (((minutes - prev) * 100) / prev).toInt() else null,
                plays.map { it.id }.distinct().size, plays.flatMap { it.artists.take(1) }.distinct().size,
                songs.take(5), artists.firstOrNull(), albums.firstOrNull(), week.toList(), discovery,
            )
        }
    }
}

/**
 * «Tu <mes> en Kalena» as stories (prototype, 2-nov: it replaces the Recap): how much, your five
 * songs, your artist, your album, your discovery, when you listen and the summary. A touch on the
 * right goes on, on the left goes back; holding pauses; swiping down or «x» closes. Each story
 * lasts [STORY_MS]; only one leaves while the next comes (no pile-up with fast touches). It opens
 * growing from its card and closes back into it, with a spring.
 */
@Composable
fun MaterialMonthStory(month: YearMonth, onClose: () -> Unit) {
    val container = LocalAppContainer.current
    var summary by remember { mutableStateOf<MonthSummary?>(null) }
    LaunchedEffect(month) {
        val plays = runCatching { container.listeningLog.month(month) }.getOrDefault(emptyList())
        val before = runCatching { container.listeningLog.month(month.minusMonths(1)) }.getOrDefault(emptyList())
        val earlier = runCatching { container.listeningLog.year(month.year) }.getOrDefault(emptyList()).filter { YearMonth.from(Instant.ofEpochMilli(it.t).atZone(ZoneId.systemDefault())) < month }.map { it.id }.toSet() + before.map { it.id }
        summary = MonthSummary.of(month, plays, before, earlier)
    }
    val open = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(closing) {
        if (!closing) open.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
        else { open.animateTo(0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)); onClose() }
    }
    val close = { closing = true }
    BackHandler(onBack = close)
    val s = summary
    val slides = s?.let { slidesOf(it) }.orEmpty()
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(index, paused, slides.size) {
        if (slides.isEmpty() || paused) return@LaunchedEffect
        progress.animateTo(1f, tween(((1f - progress.value) * STORY_MS).toInt(), easing = LinearEasing))
        if (index < slides.lastIndex) { index++; progress.snapTo(0f) } else close()
    }
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer {
            val p = open.value
            alpha = (p * 1.6f).coerceIn(0f, 1f)
            scaleX = 0.86f + 0.14f * p
            scaleY = 0.86f + 0.14f * p
            translationY = (1f - p) * size.height * 0.12f
            clip = true
            // The spring passes 1 a little: never a negative corner (it crashed: ProfileShots, 3-nov).
            shape = RoundedCornerShape(((1f - p) * 48f).coerceAtLeast(0f))
        }.background(Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.surface, scheme.tertiaryContainer))),
    ) {
        val width = constraints.maxWidth
        Box(
            Modifier.fillMaxSize().pointerInput(slides.size) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    paused = true
                    val start = System.currentTimeMillis()
                    val up = waitForUpOrCancellation()
                    paused = false
                    if (up == null) return@awaitEachGesture
                    val dy = up.position.y - down.position.y
                    if (dy > 160f) { close(); return@awaitEachGesture }
                    // A short touch moves (a hold only paused).
                    if (System.currentTimeMillis() - start < 350 && slides.isNotEmpty()) {
                        val forward = down.position.x > width * 0.3f
                        if (forward) { if (index < slides.lastIndex) { index++; scope.launch { progress.snapTo(0f) } } else close() }
                        else if (index > 0) { index--; scope.launch { progress.snapTo(0f) } }
                    }
                }
            },
        ) {
            if (slides.isNotEmpty()) AnimatedContent(
                targetState = index,
                transitionSpec = {
                    val d = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(320)) + slideInHorizontally(tween(320)) { it / 10 * d }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 10 * d })
                },
                label = "story",
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 56.dp, start = 24.dp, end = 24.dp, bottom = 32.dp),
            ) { i -> slides[i]() }
        }
        // Progress segments and close.
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                slides.indices.forEach { k ->
                    val f = when { k < index -> 1f; k == index -> progress.value; else -> 0f }
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(scheme.onSurface.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(scheme.onSurface))
                    }
                }
            }
            Box(
                Modifier.align(Alignment.End).padding(top = 6.dp).size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = close).semantics { contentDescription = "Cerrar" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = scheme.onSurface) }
        }
    }
}

private fun slidesOf(s: MonthSummary): List<@Composable () -> Unit> {
    val monthName = s.month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("es-ES"))
    val list = mutableListOf<@Composable () -> Unit>()
    list += {
        Centered {
            Small("TU ${monthName.uppercase()} EN KALENA")
            val h = s.minutes / 60
            CountUp(if (h >= 1) h else s.minutes, Modifier.padding(top = 8.dp))
            Big(if (h >= 1) (if (h == 1L) "hora de música" else "horas de música") else if (s.minutes == 1L) "minuto de música" else "minutos de música")
            s.change?.let { c -> Small((if (c >= 0) "▲ " else "▼ ") + "${kotlin.math.abs(c)} % que el mes pasado", Modifier.padding(top = 12.dp)) }
        }
    }
    if (s.topSongs.isNotEmpty()) list += {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Small("TUS ${s.topSongs.size} CANCIONES DEL MES")
            Spacer(Modifier.height(16.dp))
            s.topSongs.forEachIndexed { i, r ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(32.dp))
                    Artwork(r.art, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(r.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        r.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Text("${r.plays}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    s.topArtist?.let { a -> list += { Feature("TU ARTISTA DEL MES", a.name, "${a.plays} canciones · ${a.minutes} min", a.art, round = true) } }
    s.topAlbum?.let { a -> list += { Feature("TU ÁLBUM DEL MES", a.name, a.detail, a.art, round = false) } }
    s.firstDiscovery?.let { d -> list += { Feature("TU DESCUBRIMIENTO", d.name, listOfNotNull(d.detail, "la pusiste ${d.plays} veces").joinToString(" · "), d.art, round = false) } }
    if (s.byWeekday.any { it > 0 }) list += {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Small("CUÁNDO ESCUCHAS")
            val max = s.byWeekday.max().coerceAtLeast(1)
            val best = DayOfWeek.of(s.byWeekday.indexOf(max) + 1).getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es-ES"))
            Big("Sobre todo los $best" + if (best.endsWith("s")) "" else "s", Modifier.padding(top = 8.dp, bottom = 24.dp))
            Row(Modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                s.byWeekday.forEachIndexed { i, m ->
                    val target = m.toFloat() / max
                    val f by animateFloatAsState(target, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "bar$i")
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height((150 * f).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(8.dp)).background(if (m == max) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer))
                        Text(DayOfWeek.of(i + 1).getDisplayName(TextStyle.NARROW, Locale.forLanguageTag("es-ES")).uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
    list += {
        Centered {
            Small("TU ${monthName.uppercase()}, EN RESUMEN")
            Big("${s.minutes / 60} h · ${s.songs} canciones · ${s.artists} artistas", Modifier.padding(top = 12.dp))
            s.topArtist?.let { Small("Tu artista: ${it.name}", Modifier.padding(top = 8.dp)) }
            s.topSongs.firstOrNull()?.let { Small("Tu canción: ${it.name}", Modifier.padding(top = 4.dp)) }
        }
    }
    return list
}

@Composable private fun Centered(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }
}
@Composable private fun Small(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = modifier)
@Composable private fun Big(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = modifier)

/** The big number counting up to its value. */
@Composable private fun CountUp(value: Long, modifier: Modifier) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value) { shown.animateTo(value.toFloat(), tween(1_200)) }
    Text("${shown.value.toLong()}", style = MaterialTheme.typography.displaySmall.copy(fontSize = 96.sp, lineHeight = 100.sp, fontWeight = FontWeight(800)), color = MaterialTheme.colorScheme.primary, modifier = modifier)
}

@Composable private fun Feature(label: String, title: String, detail: String?, art: ArtworkRef?, round: Boolean) {
    Centered {
        Small(label)
        Artwork(art, contentDescription = null, modifier = Modifier.padding(vertical = 20.dp).size(220.dp), size = ArtSize.LARGE, shape = if (round) CircleShape else RoundedCornerShape(28.dp), monogram = if (round) title else null)
        Big(title)
        detail?.let { Small(it, Modifier.padding(top = 6.dp)) }
    }
}

/** How long each story stays before the next. */
const val STORY_MS = 6_000
