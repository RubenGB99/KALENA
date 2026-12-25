package com.rubengb.kalena.domain.model

import com.rubengb.kalena.core.ticksToMs
import com.rubengb.kalena.data.jellyfin.dto.LyricDto
import kotlinx.serialization.Serializable

@Serializable
enum class LyricsSync { NONE, LINE, WORD }

@Serializable
data class LyricCue(val startChar: Int, val endChar: Int, val startMs: Long, val endMs: Long?)

@Serializable
data class LyricLine(
    val text: String,
    val startMs: Long?,
    val cues: List<LyricCue>,
    /** Background vocals sung over this line (Apple Music marks them apart), with their own times. */
    val background: LyricLine? = null,
    /**
     * Who sings it: 1, the main singer (and the whole group); 2, any other singer of a duet (Apple
     * Music's lyrics say so with `ttm:agent`), shown on the right as Apple Music does (Rubén, 15-dic, with his video of
     * «Treat People With Kindness»; Señorita: Shawn Mendes' lines).
     */
    val voice: Int = 1,
)

/** Instrumental pause from [startMs] to [endMs], shown just before line [beforeLine]. */
data class LyricGap(val beforeLine: Int, val startMs: Long, val endMs: Long)

/** A word of a lyric line and when it is sung. */
data class KaraokeWord(
    val startChar: Int,
    val endChar: Int,
    val startMs: Long,
    val endMs: Long,
    /** False when the end is a guess (estimated words, or a last word with no end time). */
    val endKnown: Boolean = true,
)

@Serializable
data class Lyrics(
    val lines: List<LyricLine>,
    val sync: LyricsSync,
    /** e.g. "Jellyfin" or "LRCLIB" — shown to the user. */
    val source: String,
    /** The cues are syllables (parts of words with their own times), not whole words. */
    val syllables: Boolean = false,
    /** Edited by the user in Kalena («Editar letra»): never replaced by lyrics found on the internet. */
    val edited: Boolean = false,
) {
    /**
     * Without the credit lines some services put in the lyrics («Produced by：…», «Letra: …»,
     * «作词：…»). Only lines that start like a credit and have a colon: a sung «written by» stays.
     */
    fun withoutCredits(): Lyrics {
        val kept = lines.filterNot { isCredit(it.text) }
        return if (kept.size == lines.size) this else copy(lines = kept)
    }

    /** As Kalena shows them: without credits, and with the background vocals under their line. */
    fun cleaned(): Lyrics = inTimeOrder().withoutCredits().withBackgroundLines()

    /**
     * 3.8.15 (Rubén, 21-dic: «gestiona… marcas temporales duplicadas»; «una letra incompleta o
     * incorrecta» must not break anything): lines in the order they are sung. Finding the line being
     * sung walks the lines until one starts later, so a line out of order (an LRC with a verse written
     * out of place) stopped the lyrics there. A stable sort: lines with the same time keep their order;
     * an untimed line goes with the line before it.
     */
    fun inTimeOrder(): Lyrics {
        if (sync == LyricsSync.NONE || lines.size < 2) return this
        var previous = Long.MIN_VALUE // the key of the line before (an untimed line goes with it)
        var most = Long.MIN_VALUE // the latest start so far (to see the lyrics are out of order)
        var ordered = true
        val keys = LongArray(lines.size) { i ->
            val k = lines[i].startMs ?: previous
            if (k < most) ordered = false
            most = maxOf(most, k)
            previous = k
            k
        }
        if (ordered) return this
        return copy(lines = lines.indices.sortedBy { keys[it] }.map { lines[it] })
    }

    /** Apple Music's own lyrics (through LyricsPlus): Rubén always prefers them (13-oct). */
    val fromApple: Boolean get() = source.startsWith("Apple Music")

    /** Apple Music's lyrics with times: preferred to any other version, whatever its level. */
    val appleTimed: Boolean get() = fromApple && sync != LyricsSync.NONE

    /**
     * Background vocals written as lines of their own (2.17.1, Rubén): a timed line wholly in
     * parentheses, «(ooh, ooh)», right after a sung line, is that line's background vocals: shown
     * under it, smaller, while it is sung (as Apple Music). This is how Kalena saves them in an
     * LRC, and how many lyrics already write them. Section names («(Chorus)», «(Coro)»…) stay lines.
     */
    fun withBackgroundLines(): Lyrics {
        if (sync == LyricsSync.NONE || lines.none { isBackgroundText(it.text) }) return this
        val out = ArrayList<LyricLine>(lines.size)
        for (line in lines) {
            val previous = out.lastOrNull()
            if (previous != null && previous.background == null && previous.text.isNotBlank() && !isBackgroundText(previous.text) &&
                line.background == null && isBackgroundText(line.text) && line.startMs != null &&
                (previous.startMs == null || line.startMs >= previous.startMs)
            ) {
                out[out.lastIndex] = previous.copy(background = line)
            } else {
                out += line
            }
        }
        return if (out.size == lines.size) this else copy(lines = out)
    }

    /**
     * Every time moved by [ms] (3.6.8, «Sincronizar letra»: Jorge, 26-nov, lyrics half a second to a
     * second early or late depending on the song). Negative: they show earlier. Never before 0.
     */
    fun shifted(ms: Long): Lyrics {
        if (ms == 0L || sync == LyricsSync.NONE) return this
        fun t(v: Long) = (v + ms).coerceAtLeast(0L)
        fun line(l: LyricLine): LyricLine = l.copy(
            startMs = l.startMs?.let(::t),
            cues = l.cues.map { c -> c.copy(startMs = t(c.startMs), endMs = c.endMs?.let(::t)) },
            background = l.background?.let(::line),
        )
        return copy(lines = lines.map(::line))
    }

    /** How finely the lyrics are timed: [TEXT], [LINE_LEVEL], [WORD_LEVEL] or [SYLLABLE_LEVEL]. */
    val level: Int
        get() = when {
            sync == LyricsSync.NONE -> TEXT
            sync == LyricsSync.LINE -> LINE_LEVEL
            syllables -> SYLLABLE_LEVEL
            else -> WORD_LEVEL
        }

    /** Index of the line active at [positionMs], or -1 before the first line. */
    fun activeLineIndex(positionMs: Long): Int {
        if (sync == LyricsSync.NONE) return -1
        var result = -1
        for (i in lines.indices) {
            val start = lines[i].startMs ?: continue
            if (start <= positionMs) result = i else break
        }
        return result
    }

    /**
     * The line to show alone (the preview under the cover): the one being sung, and never one left
     * out (3.14.0; Rubén, 25-dic: «no es que arregles solo esa frase sino todas»). Usually the last
     * one timed ([activeLineIndex]), except:
     * - it is timed but its own words have not started, and one before it is still sung (Housewife:
     *   the backing «You you you» timed 10 ms after its line and sung 7 s later): the one sung. When
     *   the lyric does not say where that one ends (Jellyfin loses the last word's end), it stays
     *   until the next words start, up to [HOLD_MS] past the end worked out;
     * - both started practically together (two voices, or a line with its backing one): the first,
     *   while it is sung; the other is under it, and alone after it. If not, it never showed.
     * A line that starts well into another takes its place, as always (3.8.6). The turns are worked out
     * once for the whole lyric ([previewTurns]): each line has one, and they only go forward.
     */
    fun previewLineIndex(positionMs: Long): Int {
        val active = activeLineIndex(positionMs)
        if (active <= 0 || sync == LyricsSync.NONE) return active
        var on = -1
        for ((line, from) in previewTurns) if (from <= positionMs) on = line else break
        // An empty line (a pause) after the one on: as always, the empty one.
        if (!hasWords(lines[active].text) && (on + 1 until active).none { hasWords(lines[it].text) }) return active
        return if (on < 0) active else on
    }

    /**
     * The line the whole lyrics are at: the last one timed, or the one before while it is still sung
     * and the last one's words have not started. (Not the preview's turns: there two voices are lit
     * at once, Rubén, 17-dic.)
     */
    fun leadLineIndex(positionMs: Long): Int {
        val active = activeLineIndex(positionMs)
        if (active <= 0 || sync != LyricsSync.WORD) return active
        val firstWord = karaokeWords(active).firstOrNull()?.startMs ?: return active
        if (firstWord <= positionMs) return active
        val before = (active - 1 downTo maxOf(0, active - 3)).firstOrNull { hasWords(lines[it].text) && lines[it].startMs != null } ?: return active
        val end = karaokeWords(before).lastOrNull()?.endMs ?: return active
        return if (end > positionMs) before else active
    }

    /** Each line with words and when the preview goes to it, in order. */
    private val previewTurns: List<Pair<Int, Long>> by lazy {
        val out = ArrayList<Pair<Int, Long>>()
        var before = -1; var beforeSound = 0L
        for (k in lines.indices) {
            val start = lines[k].startMs ?: continue
            if (!hasWords(lines[k].text)) { before = -1; continue }
            val sound = maxOf(soundStart(k) ?: start, start)
            var from = start
            if (before >= 0) {
                val (end, known) = previewEnd(before, beforeSound)
                val together = if (lines[before].cues.isEmpty()) TOGETHER_LINES_MS else TOGETHER_MS
                from = when {
                    // Timed before its own words: the one before, while it is sung.
                    sound > start && sound - beforeSound >= together -> minOf(if (known) end else end + HOLD_MS, sound)
                    sound - beforeSound >= together -> start
                    // Together: after the first one, with a moment for this one before the next.
                    else -> minOf(end, (lines.drop(k + 1).firstOrNull { it.startMs != null }?.startMs ?: Long.MAX_VALUE) - SEEN_TOGETHER_MS)
                }
                from = maxOf(from, start)
            }
            // Never on top of another: the one before is seen for a moment, however fast they go.
            out.lastOrNull()?.let { from = maxOf(from, if (before < 0) it.second else minOf(it.second + SEEN_MS, sound + LATE_MS)) }
            out += k to from
            before = k; beforeSound = sound
        }
        out
    }

    /** When a line's voice starts: its first word, or its own time without word timings. */
    private fun soundStart(index: Int): Long? = lines[index].let { l -> l.cues.minByOrNull { it.startChar }?.startMs ?: l.startMs }

    /** When a line stops being sung, and whether the lyric says so or it is worked out. */
    private fun previewEnd(index: Int, start: Long): Pair<Long, Boolean> {
        val line = lines[index]
        if (sync == LyricsSync.WORD && line.cues.isNotEmpty()) return karaokeWords(index).last().let { it.endMs to it.endKnown }
        // Only the line's time: by its syllables, up to the next line not timed together with it.
        val words = Regex("""\S+""").findAll(line.text).toList()
        val sung = start + (words.sumOf { syllables(it.value) + WORD_BEATS } * BEAT_MS).toLong() + 400L
        val next = lines.drop(index + 1).firstOrNull { (it.startMs ?: 0L) >= start + TOGETHER_LINES_MS }?.startMs
        return (if (next != null) minOf(sung, next) else sung) to false
    }

    /**
     * Instrumental pauses, shown as "•••" while they last: before the first sung line when it
     * starts late, where the lyrics have empty (instrumental) lines, and — when the end of the
     * last word is known — in long silences between two lines.
     */
    fun gaps(): List<LyricGap> {
        if (sync == LyricsSync.NONE) return emptyList()
        val sung = lines.indices.filter { hasWords(lines[it].text) && lines[it].startMs != null }
        if (sung.isEmpty()) return emptyList()
        val out = ArrayList<LyricGap>()
        val first = sung.first()
        val firstStart = lines[first].startMs!!
        if (firstStart >= INTRO_GAP_MS) out += LyricGap(first, 0L, firstStart)
        for ((a, b) in sung.zipWithNext()) {
            val nextStart = lines[b].startMs!!
            val blankStart = (a + 1 until b).firstNotNullOfOrNull { i -> lines[i].takeIf { !hasWords(it.text) }?.startMs }
            val start: Long
            val minimum: Long
            if (blankStart != null) {
                start = blankStart
                minimum = BLANK_GAP_MS
            } else {
                val end = karaokeWords(a).lastOrNull()?.takeIf { it.endKnown }?.endMs ?: continue
                // A longer line it started over may still be sung (a short backing one): no «•••» on it.
                start = maxOf(end, (maxOf(0, a - 6) until a).maxOfOrNull { karaokeWords(it).lastOrNull()?.endMs ?: 0L } ?: 0L)
                minimum = SILENT_GAP_MS
            }
            if (start >= lines[a].startMs!! && nextStart - start >= minimum) out += LyricGap(b, start, nextStart)
        }
        return out
    }

    /** True when karaoke timings have to be estimated (lyrics synced by line only). */
    val karaokeIsApproximate: Boolean get() = sync == LyricsSync.LINE

    /**
     * Words of line [index] with the time each one is sung, for the karaoke fill. Real per-word
     * cues are used when the lyrics have them; with line sync only, the words are spread over
     * the line by length (an estimate, see [karaokeIsApproximate]). Empty for unsynced lyrics.
     */
    fun karaokeWords(index: Int): List<KaraokeWord> {
        val line = lines.getOrNull(index) ?: return emptyList()
        val start = line.startMs ?: return emptyList()
        val text = line.text
        val nextStart = lines.drop(index + 1).firstNotNullOfOrNull { it.startMs }
        if (sync == LyricsSync.WORD && line.cues.isNotEmpty()) {
            val cues = line.cues.sortedBy { it.startChar }
            return cues.mapIndexed { i, c ->
                // When the lyric does not say where the last word ends, Jellyfin gives it the next
                // line's start (its LRC parser): that is not when it is sung, so it is unknown.
                val ownEnd = c.endMs?.takeUnless { i == cues.lastIndex && it == nextStart }
                val end = ownEnd ?: cues.getOrNull(i + 1)?.startMs ?: lastWordEnd(cues, c, nextStart)
                val known = ownEnd != null || i + 1 < cues.size
                KaraokeWord(c.startChar, c.endChar.coerceAtMost(text.length), c.startMs, end.coerceAtLeast(c.startMs + 1), known)
            }
        }
        if (sync == LyricsSync.NONE) return emptyList()
        val words = Regex("""\S+""").findAll(text).toList()
        if (words.isEmpty()) return emptyList()
        // Sung like this: a syllable takes about the same time whatever its letters ("tres" and
        // "a" are one each), and after a comma or a full stop there is a breath.
        val beats = words.map { syllables(it.value) + WORD_BEATS }
        val breaths = words.map { if (it.value.last() in BREATH_MARKS) BREATH_BEATS else 0.0 }
        val total = beats.sum() + breaths.dropLast(1).sum()
        // Estimated singing time of the line: by its syllables, never beyond the next line.
        val gap = (nextStart ?: (start + 6_000)) - start
        val duration = minOf((gap * 0.92).toLong(), (total * BEAT_MS).toLong() + 400L).coerceAtLeast(minOf(gap, 800L)).coerceAtLeast(1)
        val perBeat = duration / total
        var t = start.toDouble()
        return words.mapIndexed { i, w ->
            val d = beats[i] * perBeat
            KaraokeWord(w.range.first, w.range.last + 1, t.toLong(), (t + d).toLong(), endKnown = false).also { t += d + breaths[i] * perBeat }
        }
    }

    /**
     * The background vocals of line [index] word by word (2.17.0), from their own times; empty
     * when the line has none or they are not timed by words.
     */
    fun backgroundWords(index: Int): List<KaraokeWord> {
        val back = lines.getOrNull(index)?.background ?: return emptyList()
        if (sync != LyricsSync.WORD || back.cues.isEmpty()) return emptyList()
        val cues = back.cues.sortedBy { it.startChar }
        return cues.mapIndexed { i, c ->
            val end = c.endMs ?: cues.getOrNull(i + 1)?.startMs ?: (c.startMs + BACKGROUND_LAST_MS)
            KaraokeWord(c.startChar, c.endChar.coerceAtMost(back.text.length), c.startMs, end.coerceAtLeast(c.startMs + 1), c.endMs != null || i + 1 < cues.size)
        }
    }

    /**
     * When each line is really over: the end of its last word (or of its background vocals) when
     * the lyric says it, null when it does not (line-synced lyrics, guessed ends).
     */
    fun sungEnds(): List<Long?> = lines.indices.map { i ->
        if (sync != LyricsSync.WORD) null
        else (karaokeWords(i) + backgroundWords(i)).filter { it.endKnown }.maxOfOrNull { it.endMs }
    }

    /**
     * When the lyric does not say where the last word of a line ends, it is sung about as fast as
     * the words before it (per letter), not stretched until the next line: that filled it slowly,
     * letter by letter, while the singer had already finished it. Never past the next line.
     */
    private fun lastWordEnd(cues: List<LyricCue>, last: LyricCue, nextStart: Long?): Long {
        val perLetter = cues.zipWithNext()
            .map { (a, b) -> (b.startMs - a.startMs).toDouble() / (a.endChar - a.startChar).coerceAtLeast(1) }
            .filter { it > 0 }
            .sorted()
            .let { if (it.isEmpty()) LAST_WORD_MS_PER_LETTER else it[it.size / 2] }
        val sung = (perLetter * (last.endChar - last.startChar).coerceAtLeast(1)).toLong().coerceIn(LAST_WORD_MIN_MS, LAST_WORD_MAX_MS)
        val end = last.startMs + sung
        return if (nextStart != null && nextStart > last.startMs) minOf(end, nextStart) else end
    }

    companion object {
        /** Two lines whose voices start closer than this are sung together (words' times; lines' times). */
        private const val TOGETHER_MS = 1_000L
        private const val TOGETHER_LINES_MS = 300L
        /** How long the preview keeps a line past its end when that end is only worked out. */
        private const val HOLD_MS = 2_500L
        /** The least a line is on in the preview. */
        private const val SEEN_MS = 500L
        private const val SEEN_TOGETHER_MS = 800L
        /** Many short lines one after another: never this far behind the voice. */
        private const val LATE_MS = 700L

        private val CREDIT = Regex(
            """^\s*(produced|producer|producers|co-produced|co-producer|executive producer|written|writer|writers|composed|composer|composers|""" +
                """lyrics|lyricist|lyricists|music|arranged|arranger|arrangement|mixed|mixing|mixer|mastered|mastering|recorded|recording|""" +
                """engineer|engineered|engineers|vocal production|vocal producer|programming|programmed|additional production|""" +
                """letra|letras|música|musica|compositor|compositora|compositores|productor|productora|productores|producido|producida|""" +
                """compuesto|compuesta|escrito|escrita|arreglos|arreglo|mezcla|masterización|grabación|""" +
                """作词|作曲|编曲|词|曲|制作人|制作|监制|混音|母带|和声|吉他|贝斯|鼓|录音|出品|演唱|原唱|OP|SP)""" +
                """(\s+(by|por|de))?\s*[:：]""",
            RegexOption.IGNORE_CASE,
        )

        /** A credit line: «Produced by：…», «Letra: …», «作词：…». */
        fun isCredit(text: String): Boolean = CREDIT.containsMatchIn(text)

        /** Wholly in parentheses: «(ooh)», «(every day)», «(ooh) (aah)»; not «(I) want you (now)» nor «(Chorus)». */
        /**
         * Background vocals as Apple Music shows them (Rubén's videos of 13-oct): without the
         * parentheses around them, «(Mi próximo error)» → «Mi próximo error». [words] (positions in
         * [text]) move with the text, so the karaoke still fills the right letters.
         */
        fun unwrapBackground(text: String, words: List<KaraokeWord>): Pair<String, List<KaraokeWord>> {
            if (!isBackgroundText(text)) return text to words
            val start = text.indexOf('(') + 1
            val end = text.lastIndexOf(')')
            var a = start
            var b = end
            while (a < b && text[a].isWhitespace()) a++
            while (b > a && text[b - 1].isWhitespace()) b--
            if (a >= b) return text to words
            val shown = text.substring(a, b)
            val moved = words.mapNotNull { w ->
                val s = (w.startChar - a).coerceIn(0, shown.length)
                val e = (w.endChar - a).coerceIn(0, shown.length)
                if (e > s) w.copy(startChar = s, endChar = e) else null
            }
            return shown to moved
        }

        fun isBackgroundText(text: String): Boolean {
            val t = text.trim()
            if (t.length < 3 || t.first() != '(' || t.last() != ')') return false
            // Every word between parentheses: outside them only spaces and punctuation.
            var depth = 0
            for (c in t) {
                when {
                    c == '(' -> depth++
                    c == ')' -> depth = (depth - 1).coerceAtLeast(0)
                    depth == 0 && c.isLetterOrDigit() -> return false
                }
            }
            return !SECTION.containsMatchIn(t)
        }

        private val SECTION = Regex(
            """^\(\s*(chorus|pre-chorus|coro|estribillo|pre-estribillo|verse|verso|bridge|puente|intro|outro|hook|instrumental|interludio|interlude|refrain|solo)\b""",
            RegexOption.IGNORE_CASE,
        )

        /** [level]: text without times, by line, word by word, by syllables (karaoke). */
        const val TEXT = 0
        const val LINE_LEVEL = 1
        const val WORD_LEVEL = 2
        const val SYLLABLE_LEVEL = 3

        /**
         * Whether [a] and [b] are the lyrics of the same song: most of the words of the shorter
         * one are in the other (other spellings and a few changed lines are fine; another song,
         * another language or another version are not).
         */
        fun sameSong(a: Lyrics, b: Lyrics): Boolean {
            val x = a.wordSet()
            val y = b.wordSet()
            if (x.size < 5 || y.size < 5) return true
            return x.intersect(y).size.toDouble() / minOf(x.size, y.size) >= SAME_SONG_SHARE
        }

        private const val SAME_SONG_SHARE = 0.6

        /**
         * [a] with who sings each line taken from [b], the same words (3.6.95): Jellyfin keeps no
         * such thing (its LRC file, and Kalena writes none there), while Apple Music's copy on the
         * device (lrc.red's) says it. [a] as it is when unsynced, the words differ or [b] has one voice.
         */
        fun withVoicesOf(a: Lyrics, b: Lyrics?): Lyrics {
            if (b == null || a.sync == LyricsSync.NONE || b.lines.none { it.voice != 1 } || a.lines.any { it.voice != 1 }) return a
            fun key(t: String) = t.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")
            // Background vocals counted as lines of their own, with their line's voice: Jellyfin's copy
            // has them apart («(ooh…)» after its line, LrcWriter) and lrc.red's inside the line.
            fun flat(l: Lyrics) = l.lines.flatMap { line ->
                listOf(line.text to line.voice) + listOfNotNull(line.background?.let { it.text to line.voice })
            }.filter { key(it.first).isNotEmpty() }
            val theirs = flat(b)
            if (flat(a).map { key(it.first) } != theirs.map { key(it.first) }) return a
            val voices = theirs.map { it.second }.iterator()
            return a.copy(lines = a.lines.map { line ->
                var voice = line.voice
                if (key(line.text).isNotEmpty() && voices.hasNext()) voice = voices.next()
                if (line.background?.let { key(it.text).isNotEmpty() } == true && voices.hasNext()) voices.next()
                line.copy(voice = voice)
            })
        }

        /** Whether [a] and [b] say exactly the same (line by line, ignoring case, spaces and punctuation). */
        fun sameText(a: Lyrics, b: Lyrics): Boolean {
            fun words(l: Lyrics) = l.lines.map { line -> line.text.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "") }.filter { it.isNotEmpty() }
            return words(a) == words(b)
        }

        /**
         * How much a version is wanted: by level first, so by syllables above all (Rubén, 16-oct:
         * before, Apple Music's above all); Apple Music's only wins at the same level.
         */
        fun preference(l: Lyrics?): Int = when {
            l == null -> -1
            else -> l.level * 2 + if (l.appleTimed) 1 else 0
        }

        private fun Lyrics.wordSet(): Set<String> = lines.flatMap { line ->
            java.text.Normalizer.normalize(line.text.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("""\p{M}+"""), "")
                .split(Regex("""[^\p{L}\p{N}']+"""))
                .filter { it.length >= 2 }
        }.toSet()

        /** Last word of a line without its end time: its length, as the line's pace says, within these limits. */
        private const val LAST_WORD_MS_PER_LETTER = 80.0
        private const val LAST_WORD_MIN_MS = 250L
        private const val LAST_WORD_MAX_MS = 1_200L

        /** Estimated karaoke: time of a syllable, a word's own share and a breath at punctuation (in syllables). */
        private const val BEAT_MS = 230.0
        private const val WORD_BEATS = 0.25
        /** How long the last background word lasts when the lyric does not say. */
        private const val BACKGROUND_LAST_MS = 600L
        private const val BREATH_BEATS = 0.8
        private const val BREATH_MARKS = ",;:.!?…"
        private const val VOWELS = "aeiouyáéíóúàèìòùâêîôûäëïöüåæøœ"

        /**
         * Syllables of a sung word, counted by its groups of vowels (Spanish and English alike:
         * "canción" 2, "love" 2 → close enough, "tres" 1). Words without vowels ("mmm", "17")
         * count as one.
         */
        internal fun syllables(word: String): Int {
            var count = 0
            var inVowel = false
            for (c in word.lowercase()) {
                val vowel = c in VOWELS
                if (vowel && !inVowel) count++
                inVowel = vowel
            }
            return count.coerceAtLeast(1)
        }

        /** Shortest pauses shown as "•••": before the first line, at empty lines, in silences. */
        const val INTRO_GAP_MS = 4_000L
        const val BLANK_GAP_MS = 3_000L
        const val SILENT_GAP_MS = 4_000L

        /** The pause playing at [positionMs], if any. */
        /**
         * First line still being sung at [positionMs], counting back from [active]: a line whose
         * last word is held while the next one starts stays lit with it (Apple Music keeps both
         * lit and waits for the held word to end before moving on). [ends] from [sungEnds].
         */
        fun heldFrom(ends: List<Long?>, active: Int, positionMs: Long): Int =
            heldLines(ends, active, positionMs).firstOrNull() ?: active

        /**
         * The earlier lines still being sung at [positionMs] (at most [MAX_HELD_LINES] back from
         * [active]), oldest first. A line in between that has already ended does not stop the search
         * (Rubén, 17-dic, «Treat People With Kindness»: the choir's «Maybe we can find a place to feel
         * good» goes on under «All together, now» and «One more time», which ends first; the old
         * search stopped at the ended one and left «Maybe…» half filled, marked as sung).
         */
        fun heldLines(ends: List<Long?>, active: Int, positionMs: Long): List<Int> =
            (maxOf(0, active - MAX_HELD_LINES) until active).filter { i -> ends.getOrNull(i)?.let { it > positionMs } == true }

        /** At most this many earlier lines stay lit with the current one. */
        private const val MAX_HELD_LINES = 2

        /**
         * A line with something to read: at least one letter or digit. Empty lines often come with an
         * invisible character (a zero-width space) instead of nothing, and Kotlin's isBlank() takes them
         * for text (Jorge, 11-dic, «Oh Na Na» on the tablet: the preview went blank for 4 s and never
         * showed the next line, both being such an «empty» line).
         */
        fun hasWords(text: String): Boolean = text.codePoints().anyMatch { Character.isLetterOrDigit(it) }

        fun gapAt(gaps: List<LyricGap>, positionMs: Long): LyricGap? =
            gaps.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }

        /**
         * How far into the line the singing is, in characters (fractional): every character
         * before it is "sung". Used to paint the karaoke fill smoothly inside the current word.
         */
        fun sungChars(words: List<KaraokeWord>, textLength: Int, positionMs: Long): Float {
            if (words.isEmpty()) return 0f
            var sung = 0f
            for (w in words) {
                when {
                    positionMs >= w.endMs -> sung = w.endChar.toFloat()
                    positionMs < w.startMs -> return sung
                    else -> {
                        val p = (positionMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1)
                        return w.startChar + p.coerceIn(0f, 1f) * (w.endChar - w.startChar)
                    }
                }
            }
            return if (positionMs >= words.last().endMs) textLength.toFloat() else sung
        }

        /**
         * Word-level sync is only claimed when the server actually returned per-word timings,
         * i.e. at least one line has two or more cues. A single cue per line spans the whole
         * line and is equivalent to line sync.
         */
        /** Some word of [line] is timed in more than one piece (syllables), nothing between them. */
        fun splitsWords(line: LyricLine): Boolean =
            line.cues.sortedBy { it.startChar }.zipWithNext().any { (a, b) ->
                b.startChar >= a.endChar && a.endChar > a.startChar && b.startChar < line.text.length &&
                    line.text.substring(a.endChar, b.startChar).none { it.isWhitespace() } &&
                    !line.text[a.endChar - 1].isWhitespace() && !line.text[b.startChar].isWhitespace()
            }

        fun fromJellyfin(dto: LyricDto): Lyrics? {
            if (dto.lyrics.isEmpty()) return null
            val lines = dto.lyrics.map { line ->
                val cues = line.cues.orEmpty()
                    .filter { it.endPosition > it.position && it.position >= 0 && it.endPosition <= line.text.length }
                    .sortedBy { it.position }
                    .map { LyricCue(it.position, it.endPosition, it.start.ticksToMs(), it.end?.ticksToMs()) }
                respace(LyricLine(text = line.text, startMs = line.start?.ticksToMs(), cues = cues))
            }
            val hasLineTimes = lines.count { it.startMs != null } >= lines.size / 2 && lines.any { it.startMs != null } &&
                dto.metadata?.isSynced != false
            val hasWordTimes = hasLineTimes && lines.any { it.cues.size >= 2 }
            val sync = when {
                hasWordTimes -> LyricsSync.WORD
                hasLineTimes -> LyricsSync.LINE
                else -> LyricsSync.NONE
            }
            val edited = dto.metadata?.by?.contains(EDITED_MARK, ignoreCase = true) == true
            return Lyrics(
                if (sync == LyricsSync.NONE) lines.map { it.copy(startMs = null, cues = emptyList()) } else lines,
                sync,
                "Jellyfin",
                // By syllables: held notes glow (Rubén, 16-oct: syllable lyrics kept in Jellyfin did not).
                syllables = sync == LyricsSync.WORD && lines.any { splitsWords(it) },
                edited = edited,
            ).cleaned()
        }

        /** Written as `[by:…]` in the lyrics files Kalena saves after «Editar letra». */
        const val EDITED_MARK = "Kalena · editada"

        /**
         * Jellyfin's enhanced-LRC parser trims every timed segment, so a line such as
         * `<00:01>Gemstones <00:02>in <00:03>the` arrives as "Gemstonesinthe" with cues pointing
         * into the glued text. When no cue boundary of a line touches whitespace (the tell-tale
         * sign of that trimming) a space is inserted between consecutive cues and the cue
         * offsets are shifted accordingly. Scripts written without spaces (CJK, Thai) are left
         * untouched.
         */
        internal fun respace(line: LyricLine): LyricLine {
            val text = line.text
            val cues = line.cues
            if (cues.size < 2 || text.any { it.isNoSpaceScript() }) return line
            val boundaries = (1 until cues.size).map { cues[it].startChar }
            val glued = boundaries.none { b ->
                b <= 0 || b >= text.length || text[b - 1].isWhitespace() || text[b].isWhitespace()
            }
            if (!glued) return line
            val out = StringBuilder(text.length + cues.size)
            val shifted = ArrayList<LyricCue>(cues.size)
            var copied = 0
            var shift = 0
            cues.forEachIndexed { i, cue ->
                out.append(text, copied, cue.startChar)
                if (i > 0 && out.isNotEmpty() && !out.last().isWhitespace()) {
                    out.append(' ')
                    shift++
                }
                out.append(text, cue.startChar, cue.endChar)
                copied = cue.endChar
                shifted += cue.copy(startChar = cue.startChar + shift, endChar = cue.endChar + shift)
            }
            out.append(text.substring(copied))
            return line.copy(text = out.toString(), cues = shifted)
        }

        private fun Char.isNoSpaceScript(): Boolean = when (Character.UnicodeScript.of(code)) {
            Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
            Character.UnicodeScript.MYANMAR -> true
            else -> false
        }
    }
}
