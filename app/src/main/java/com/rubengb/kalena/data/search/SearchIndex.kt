package com.rubengb.kalena.data.search

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Buscar that forgives mistakes (3.19.20, Rubén 29-dic: «similar a Spotify o Apple Music»). Jellyfin
 * only finds names that contain exactly what was written: «Roslia» found nothing, nor did «Motomami
 * Rosalía», artist and album together. This looks for it among all the names of the library, kept in
 * memory, and says how good each one is, so the likeliest goes first: what was written whole, then the
 * beginning of a name, then a slip of the fingers; between two alike, the one heard more.
 *
 * Pure (no Android, no server). Every different word is compared only once with each word written, so
 * a library of tens of thousands of songs is looked through while typing.
 */
class SearchIndex(items: List<Item>) {
    /** Something to find: its [name], and who it is by or where it is from ([extra], worth less). */
    class Item(val id: String, val name: String, val extra: String = "", val plays: Int = 0)

    class Hit(val id: String, val score: Double, /** Only by forgiving a mistake. */ val guessed: Boolean)

    private class Entry(val id: String, val name: String, val joined: String, val words: IntArray, val extra: IntArray, val plays: Int)

    private val vocabulary = HashMap<String, Int>()
    private val entries: List<Entry> = items.map { i ->
        val name = fold(i.name)
        val nameWords = name.split(' ').filter { it.isNotEmpty() }
        Entry(i.id, name, name.replace(" ", ""), ids(nameWords), ids(fold(i.extra).split(' ').filter { it.isNotEmpty() }), i.plays)
    }
    private val words: Array<String> = arrayOfNulls<String>(vocabulary.size).also { a -> vocabulary.forEach { (w, i) -> a[i] = w } }.requireNoNulls()
    private val mostPlays = max(1, entries.maxOfOrNull { it.plays } ?: 1)

    private fun ids(list: List<String>) = IntArray(list.size) { i -> vocabulary.getOrPut(list[i]) { vocabulary.size } }

    /** The best [limit] for what was written, best first. */
    fun search(text: String, limit: Int): List<Hit> {
        val query = fold(text)
        val asked = query.split(' ').filter { it.isNotEmpty() }.distinct().take(8)
        if (asked.isEmpty()) return emptyList()
        val joined = query.replace(" ", "")
        // How well each word of the library answers to each word written.
        val worth = Array(asked.size) { q -> DoubleArray(words.size) { w -> alike(asked[q], words[w]) } }
        val hits = ArrayList<Hit>()
        for (e in entries) {
            var sum = 0.0
            var guessed = false
            var missing = false
            for (q in asked.indices) {
                val row = worth[q]
                var best = 0.0
                var exact = 0.0
                for (w in e.words) { best = max(best, row[w]); if (row[w] >= WHOLE_PART) exact = max(exact, row[w]) }
                for (w in e.extra) { best = max(best, row[w] * EXTRA); if (row[w] >= WHOLE_PART) exact = max(exact, row[w] * EXTRA) }
                if (best <= 0.0) { missing = true; break }
                if (exact <= 0.0) guessed = true
                sum += if (exact > 0.0) exact else best
            }
            // «badbunny», «ac dc»: the same letters with the spaces elsewhere.
            val together = joined.length >= 4 && e.joined.startsWith(joined)
            if (missing && !together) continue
            var score = if (missing) 0.85 else sum / asked.size
            if (missing) guessed = false
            if (e.joined == joined) score += 1.0 else if (e.name.startsWith(query) || together) score += 0.4
            else if (e.words.size == asked.size && !guessed) score += 0.2
            // A slip in a short name is still that name whole («roslia» → Rosalía).
            if (guessed && e.words.size == asked.size) score += 0.3
            score += PLAYS * ln(1.0 + e.plays) / ln(1.0 + mostPlays)
            hits += Hit(e.id, score, guessed)
        }
        // With enough of what was really written, the guesses only get in the way.
        val sure = hits.count { !it.guessed }
        val kept = if (sure >= ENOUGH) hits.filter { !it.guessed } else hits
        return kept.sortedWith(compareBy<Hit> { it.guessed }.thenByDescending { it.score }).take(limit)
    }

    companion object {
        private const val EXTRA = 0.6
        private const val PLAYS = 0.3
        const val ENOUGH = 3
        /** From here on, the word has what was written in it as it was written. */
        const val WHOLE_PART = 0.6
        /** From here on, scripts written without spaces between words (Japanese, Chinese, Korean). */
        private const val NO_SPACES = '\u2E80'

        /** Small letters, without accents or signs: «Beyoncé» → «beyonce», «AC/DC» → «ac dc», «Don't» → «dont». */
        fun fold(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(MARKS, "").replace(APOSTROPHES, "").replace(SIGNS, " ").trim()

        private val MARKS = Regex("\\p{Mn}+")
        private val APOSTROPHES = Regex("['’`´]")
        private val SIGNS = Regex("[^\\p{L}\\p{N}]+")

        /** How well [word] answers to [asked]: 1 the same, less for its beginning, a part of it or a slip; 0 no. */
        fun alike(asked: String, word: String): Double {
            if (asked == word) return 1.0
            if (word.startsWith(asked)) return 0.8 + 0.1 * asked.length / word.length
            if ((asked.length >= 3 || asked.any { it >= NO_SPACES }) && word.contains(asked)) return WHOLE_PART
            val slips = when {
                asked.length < 4 -> return 0.0
                asked.length < 8 -> 1
                else -> 2
            }
            if (abs(asked.length - word.length) <= slips) {
                val d = distance(asked, word, slips)
                if (d <= slips) return 0.58 - 0.1 * d
            }
            // Still being written: a slip in the beginning of a longer word («rosla» → Rosalía).
            if (asked.length >= 5 && word.length > asked.length) {
                for (n in asked.length - 1..min(word.length, asked.length + 1)) {
                    if (distance(asked, word.substring(0, n), 1) <= 1) return 0.4
                }
            }
            return 0.0
        }

        /** Letters to change, add, take away or swap with the next; more than [most]: [most] + 1. */
        fun distance(a: String, b: String, most: Int): Int {
            var before = IntArray(b.length + 1)
            var last = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val row = IntArray(b.length + 1)
                row[0] = i
                var least = i
                for (j in 1..b.length) {
                    val change = if (a[i - 1] == b[j - 1]) 0 else 1
                    var d = min(min(last[j] + 1, row[j - 1] + 1), last[j - 1] + change)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d = min(d, before[j - 2] + 1)
                    row[j] = d
                    least = min(least, d)
                }
                if (least > most) return most + 1
                before = last
                last = row
            }
            return min(last[b.length], most + 1)
        }
    }
}
