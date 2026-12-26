package com.rubengb.kalena.ui.player

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.components.ListReorder
import com.rubengb.kalena.ui.components.rememberListReorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The key of the heading of the songs Kalena adds. */
internal const val AUTO_TITLE = "a:title"

/** A song of the queue on screen, with a [key] that stays its own wherever it is moved. */
internal data class QueueLine(val key: String, val entry: QueueEntry) {
    val song get() = entry.song
    val index get() = entry.index
}

/**
 * The names of the queue's rows. Until 3.16.5 a row was named by its place, so a move gave a new
 * name to every row it passed: they were all made again (covers and all) as the song was let go.
 */
internal class QueueNames {
    private var last: List<Pair<String, String>> = emptyList()
    private var made = 0

    /** The row [name] is on its way out: its name goes with it (the same song twice in a row, the other one took it). */
    fun gone(name: String) { last = last.filter { it.first != name } }

    /** A name for each of [ids] (the songs' ids, in order): the one it had in the rows last [shown]. */
    fun of(ids: List<String>, shown: List<Pair<String, String>>? = null): List<String> {
        val before = shown ?: last
        val names = arrayOfNulls<String>(ids.size)
        var a = 0
        while (a < ids.size && a < before.size && before[a].second == ids[a]) { names[a] = before[a].first; a++ }
        var z = 0
        while (z < ids.size - a && z < before.size - a && before[before.size - 1 - z].second == ids[ids.size - 1 - z]) {
            names[ids.size - 1 - z] = before[before.size - 1 - z].first; z++
        }
        // What is left in between changed: each song takes its own name, in order if it is there twice.
        val left = before.subList(a, before.size - z).groupByTo(HashMap(), { it.second }, { it.first })
        for (i in a until ids.size - z) names[i] = left[ids[i]]?.removeFirstOrNull() ?: "q:${made++}"
        last = ids.mapIndexed { i, id -> names[i]!! to id }
        return last.map { it.first }
    }
}

/** [rows] in the order of [keys] while one is held; if the queue changed meanwhile, the one [held] after the row it was under. */
internal fun arrange(rows: List<QueueLine>, keys: List<String>, held: String): List<QueueLine> {
    val by = rows.associateBy { it.key }
    if (keys.size == rows.size && keys.all { it in by }) return keys.map { by.getValue(it) }
    val mine = by[held] ?: return rows
    val rest = rows.filter { it.key != held }
    val above = keys.subList(0, keys.indexOf(held).coerceAtLeast(0)).lastOrNull { it in by } ?: return listOf(mine) + rest
    val at = rest.indexOfFirst { it.key == above } + 1
    return rest.subList(0, at) + mine + rest.subList(at, rest.size)
}

/** The queue as both styles show it, and moving its songs (3.16.5, one for the two). */
internal class QueueOrder(
    val history: List<QueueLine>,
    val current: QueueLine?,
    val upcoming: List<QueueLine>,
    val list: LazyListState,
    val reorder: ListReorder,
    /** A song of the list is about to be played: the list goes to it. */
    val follow: () -> Unit,
    /** How many of [upcoming] are yours. */
    private val split: Int,
    private val out: (key: String, removeAt: (Int) -> Unit) -> Unit,
) {
    private val places by lazy(LazyThreadSafetyMode.NONE) { upcoming.withIndex().associate { (i, e) -> e.key to i } }
    /** The songs of the same part as [e], and its place there (long queues: looked up, not searched). */
    fun part(e: QueueLine): Pair<List<QueueLine>, Int> { val i = places[e.key] ?: -1; return if (i < split) next to i else auto to i - split }
    /** Takes the row [key] out, wherever it is by now; never the one sounding. */
    fun take(key: String, removeAt: (Int) -> Unit) = out(key, removeAt)

    // (A song moves only within its own part, as in Apple Music: Rubén's video of 26-dic, 21:18.)
    val next = upcoming.subList(0, split)
    val auto = upcoming.subList(split, upcoming.size)
    /**
     * The songs to come as one list, null standing for the heading of Kalena's own: a song held that
     * goes past it is still the same row (in two lists it was made again, and the finger lost it).
     */
    val rows: List<QueueLine?> = if (auto.isEmpty()) next else next + null + auto
}

private class PlaceCache {
    private var held: Any? = null
    private var base: Any? = null
    private var places: Map<Any?, Int> = emptyMap()
    fun of(held: Any?, base: Any, rows: () -> List<QueueLine>): Map<Any?, Int> {
        if (held !== this.held || base !== this.base) { places = rows().withIndex().associate { (i, e) -> e.key to i }; this.held = held; this.base = base }
        return places
    }
}

private class HeldMove(val keys: List<String>, val held: String, val from: List<QueueLine>, val done: Boolean = false)

/** How long a move may take to come back from the player before the list shows the queue as it is. */
private const val MOVE_WAIT_MS = 2_000L

@Composable
internal fun rememberQueueOrder(state: PlayerUiState, free: Boolean = false, move: (from: Int, to: Int) -> Unit): QueueOrder {
    val scope = rememberCoroutineScope()
    val names = remember { QueueNames() }
    // The song held is moved here; the player gets one move on letting go.
    var held by remember { mutableStateOf<HeldMove?>(null) }
    // The ones already sent out that the queue does not show gone yet: the rest are one place nearer.
    val sent = remember { ArrayList<Int>() }
    val base = remember(state.queue) {
        sent.clear()
        val shown = held?.let { h -> arrange(h.from, h.keys, h.held).map { it.key to it.song.id } }?.takeIf { held?.done == true }
        names.of(state.queue.map { it.song.id }, shown).mapIndexed { i, k -> QueueLine(k, state.queue[i]) }
    }
    // (Asked again on letting go: the last move and the finger up can come together, before a new frame.)
    fun now() = held?.takeUnless { it.done && it.from !== base }?.let { arrange(base, it.keys, it.held) } ?: base
    val rows = now()
    val at = rows.indexOfFirst { it.index == state.currentIndex }
    val history = if (at > 0) rows.subList(0, at) else emptyList()
    val current = rows.getOrNull(at)
    val upcoming = if (at >= 0) rows.subList(at + 1, rows.size) else rows

    // Where yours end and Kalena's begin, by where they are, as they will sound; the same while one is held.
    val split = remember(base, at) { base.indexOfLast { it.entry.context?.isAutoplay != true }.let { maxOf(0, it - at) } }

    // Opens at the song sounding; «Historial» is just above, scrolling up.
    val open = if (history.isEmpty()) 0 else history.size + 1
    val list = rememberLazyListState(open)
    // Where each row is: asked for every row on screen, every frame; made again only when something moves.
    val cache = remember { PlaceCache() }
    val holding = remember { arrayOfNulls<ListReorder>(1) }
    val reorder = rememberListReorder(
        list,
        onMove = { from, to ->
            val keys = now().mapTo(ArrayList()) { it.key }
            val f = keys.indexOf(from)
            val t = keys.indexOf(to)
            if (f >= 0 && t >= 0) { keys.add(t, keys.removeAt(f)); held = HeldMove(keys, from as String, base) }
        },
        onEnd = {
            val h = held
            val left = now()
            val place = left.indexOfFirst { it.key == h?.held }
            val song = left.getOrNull(place)
            // It goes where the song in its new place was before the drag; never before the one sounding.
            val to = base.getOrNull(place)
            if (h == null || song == null || to == null || to.index == song.index || place <= at) held = null
            else {
                val done = HeldMove(left.map { it.key }, h.held, base, done = true)
                held = done
                move(song.index, to.index)
                // If the player does not take it (the queue does not change), the list shows it as it is.
                scope.launch { delay(MOVE_WAIT_MS); if (held === done) held = null }
            }
        },
        // A song moves only among the ones of its part still to play, but the list goes past them all.
        canMoveOver = { key ->
            val k = (cache.of(held, base) { now() }[key] ?: -1) - at - 1
            val h = (cache.of(held, base) { now() }[holding[0]?.lifted] ?: -1) - at - 1
            k >= 0 && h >= 0 && (k < split) == (h < split)
        },
        passes = { key -> (cache.of(held, base) { now() }[key] ?: -1) > at },
        free = free,
        moreBeyond = { key, up -> (cache.of(held, base) { now() }[key] ?: -1).let { i -> if (up) i > at + 1 else i < base.lastIndex } },
    )
    holding[0] = reorder
    LaunchedEffect(base) { if (held?.done == true && held?.from !== base) held = null }

    // The next song: the list goes on with it, unless one is being moved or the rest of the queue looked at.
    val asked = remember { booleanArrayOf(false) }
    val seen = remember { arrayOf(current?.key) }
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    LaunchedEffect(current?.key) {
        if (seen[0] == current?.key) return@LaunchedEffect
        // Whether the list was at the song before this one (wherever it is now) or is already at this one.
        val before = rows.indexOfFirst { it.key == seen[0] }.let { i -> if (i < 0) open else i + (if (i > at) 2 else 1) - (if (history.isEmpty()) 1 else 0) }
        seen[0] = current?.key
        val near = listOf(open, before).any { kotlin.math.abs(list.firstVisibleItemIndex - it) <= 2 }
        if (reorder.dragging != null || !(near || asked[0])) return@LaunchedEffect
        asked[0] = false
        if (still) list.scrollToItem(open) else list.animateScrollToItem(open)
    }
    val latest by androidx.compose.runtime.rememberUpdatedState(base to state.currentIndex)
    return QueueOrder(history, current, upcoming, list, reorder, { asked[0] = true }, split.coerceAtMost(upcoming.size)) { key, removeAt ->
        latest.first.firstOrNull { it.key == key }?.takeIf { it.index != latest.second }?.let { e -> names.gone(key); removeAt(e.index - sent.count { it < e.index }); sent += e.index }
    }
}
