package com.rubengb.kalena.data.lyrics

import java.text.Normalizer

/** Words of a lyric line and how two lyrics are compared: without accents, case or punctuation. */
internal object LyricsText {
    private val wordRegex = Regex("""\S+""")
    private val marks = Regex("""\p{M}+""")

    /** A word of a line: its characters in the line and its comparable form (empty: only punctuation). */
    data class Word(val range: IntRange, val token: String)

    fun words(text: String): List<Word> = wordRegex.findAll(text).map { Word(it.range, token(it.value)) }.toList()

    /** «¡Corazón!» → «corazon», «must've» → «mustve», «(zón)» → «zon». */
    fun token(word: String): String =
        Normalizer.normalize(word, Normalizer.Form.NFKD).replace(marks, "").lowercase().filter { it.isLetterOrDigit() }

    /** A whole text in comparable form, for titles, artists and whole lines. */
    fun simple(text: String): String = words(text).map { it.token }.filter { it.isNotEmpty() }.joinToString(" ")

    /**
     * The timed pieces of [line] for each of its words (by index in [words]), found in the line's
     * text in order: a word sung in several pieces (syllables) gets them all. A piece that
     * spans two words counts for the first one. Null when the pieces are not the line's text.
     */
    fun piecesByWord(line: CandidateLine): List<List<TimedPiece>>? {
        val text = line.text
        val words = words(text)
        val out = List(words.size) { ArrayList<TimedPiece>() }
        var pos = 0
        for (piece in line.pieces) {
            val bit = piece.text.trim()
            if (bit.isEmpty()) continue
            val at = text.indexOf(bit, pos, ignoreCase = true)
            if (at < 0) return null
            val w = words.indexOfFirst { at in it.range }
            if (w < 0) return null
            out[w] += piece
            pos = at + bit.length
        }
        return out
    }
}
