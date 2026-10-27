package com.rubengb.kalena.desktop.data

/**
 * The phone's own (app: data/repository/PlaylistMoves.kt), the same on Windows (list 3, point 10).
 *
 * How Jellyfin moves a song inside a playlist (`POST Playlists/{id}/Items/{entry}/Move/{index}`).
 * Each version does it its own way, and some get it wrong (Rubén, 15-oct: «no hace nada»): 10.10's
 * later releases leave a song asked to go to the top where it was, and send one asked to go down a
 * place two places down. So Kalena works out which move gives the order wanted under the
 * server's way of doing it, instead of trusting the index it asks for. Every function here only
 * simulates what the server does (read from Jellyfin's source), on the playlist's entry ids.
 */
internal object PlaylistMoves {

    /** Jellyfin's ways of moving an entry, newest first. */
    enum class Model {
        /** 10.11 and later. */
        CURRENT,
        /** Later 10.10 releases: the index of the entry before the new place, plus one. */
        PRIOR_PLUS_ONE,
        /** 10.9 and early 10.10: a plain insert at the index. */
        PLAIN,
    }

    /** The ways to try for a server of [version] («10.10.7»), the likeliest first. */
    fun modelsFor(version: String?): List<Model> {
        val parts = version?.split('.')?.mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }.orEmpty()
        val major = parts.getOrNull(0) ?: return Model.entries
        val minor = parts.getOrNull(1) ?: 0
        return when {
            major > 10 || (major == 10 && minor >= 11) -> listOf(Model.CURRENT, Model.PRIOR_PLUS_ONE, Model.PLAIN)
            major == 10 && minor == 10 -> listOf(Model.PRIOR_PLUS_ONE, Model.PLAIN, Model.CURRENT)
            else -> listOf(Model.PLAIN, Model.PRIOR_PLUS_ONE, Model.CURRENT)
        }
    }

    /** What [model] does to [list] when asked to move [entry] to [index]; null if the server would fail. */
    fun simulate(model: Model, list: List<String>, entry: String, index: Int): List<String>? {
        val old = list.indexOf(entry)
        if (old < 0 || index < 0) return null
        if (old == index) return list
        val rest = list.toMutableList().apply { removeAt(old) }
        val at = when (model) {
            Model.PLAIN -> index
            Model.PRIOR_PLUS_ONE -> {
                val prior = if (index > old) index else maxOf(index - 1, 0)
                if (prior >= list.size) return null
                list.indexOf(list[prior]) + 1
            }
            Model.CURRENT -> {
                val prior = maxOf(index - 1, 0)
                if (prior >= list.size) return null
                val priorAt = list.indexOf(list[prior])
                if (index == 0) (if (priorAt > 0) priorAt - 1 else 0) else priorAt + 1
            }
        }
        if (index >= rest.size) {
            rest.add(entry)
        } else {
            if (at > rest.size) return null
            rest.add(at, entry)
        }
        return rest
    }

    /**
     * The move (entry and index to ask for) that turns [from] into [to] under [model], trying the
     * entries that changed place; null if no single move does it.
     */
    fun moveFor(model: Model, from: List<String>, to: List<String>): Pair<String, Int>? {
        if (from == to || from.size != to.size) return null
        for (entry in changed(from, to)) {
            for (index in 0..from.size) {
                if (simulate(model, from, entry, index) == to) return entry to index
            }
        }
        return null
    }

    /**
     * The moves (one, or two when one cannot do it: the later 10.10 releases cannot swap the
     * first two songs in one go) that turn [from] into [to] under [model]; null if none found.
     */
    fun movesFor(model: Model, from: List<String>, to: List<String>): List<Pair<String, Int>>? {
        moveFor(model, from, to)?.let { return listOf(it) }
        if (from == to || from.size != to.size) return null
        val changedAt = from.indices.filter { from[it] != to[it] }
        // First a move to a few likely places (the ends, around the change), then one more.
        val places = (listOf(0, from.size - 1, from.size) + changedAt.flatMap { listOf(it - 1, it, it + 1) })
            .filter { it in 0..from.size }.distinct()
        for (entry in changed(from, to)) {
            for (index in places) {
                val middle = simulate(model, from, entry, index) ?: continue
                if (middle == from) continue
                val second = moveFor(model, middle, to) ?: continue
                return listOf(entry to index, second)
            }
        }
        return null
    }

    /** The entries at the first and last places where [from] and [to] differ. */
    private fun changed(from: List<String>, to: List<String>): Set<String> {
        val first = from.indices.first { from[it] != to[it] }
        val last = from.indices.last { from[it] != to[it] }
        return linkedSetOf(to[first], from[first], to[last], from[last])
    }
}
