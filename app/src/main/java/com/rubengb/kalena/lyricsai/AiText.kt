package com.rubengb.kalena.lyricsai

import java.text.Normalizer

/**
 * A word of a lyric line for «Sincronizar palabras con IA»: where it is in the line, whether it
 * is sung by the backing vocals (it is between brackets) and the letters the aligner listens for.
 */
class AiWord(
    val text: String,
    val startChar: Int,
    val endChar: Int,
    val backing: Boolean,
    /** Letters the alignment model knows («¿Qué?» -> «que», «2» -> «dos»); empty for «—». */
    val tokens: String,
) {
    var startMs: Int? = null
    var endMs: Int? = null
    var confidence: Double = 0.0
}

/** A lyric line being synced: its text, its line time (if it has one) and its words. */
class AiLine(
    val text: String,
    val startMs: Int?,
    /** The line already had word times (kept when the AI is not sure of it). */
    val hadWordTimes: Boolean = false,
    /** The lyric is in English (numbers written with digits are said in English). */
    val english: Boolean = false,
) {
    val words: List<AiWord> = splitWords(text, english)
    var confidence: Double = 0.0
    /** The AI gave it word times. */
    var timed: Boolean = false

    val leadWords: List<AiWord> get() = words.filter { !it.backing && it.tokens.isNotEmpty() }
    val backingWords: List<AiWord> get() = words.filter { it.backing && it.tokens.isNotEmpty() }

    fun copy(): AiLine = AiLine(text, startMs, hadWordTimes, english).also { c ->
        c.confidence = confidence
        c.timed = timed
        words.forEachIndexed { i, w ->
            c.words[i].startMs = w.startMs
            c.words[i].endMs = w.endMs
            c.words[i].confidence = w.confidence
        }
    }

    /** Takes the times found for [other] (a copy of this line). */
    fun takeFrom(other: AiLine) {
        confidence = other.confidence
        timed = other.timed
        other.words.forEachIndexed { i, w ->
            words[i].startMs = w.startMs
            words[i].endMs = w.endMs
            words[i].confidence = w.confidence
        }
    }
}

/** Letters of the alignment model (MMS): a-z and the apostrophe. */
private const val ALIGN_CHARS = "abcdefghijklmnopqrstuvwxyz'"

/** «Canción» -> «cancion», «¿Qué?» -> «que», «I’m» -> «i'm». */
fun toTokens(word: String, english: Boolean = false): String {
    val text = Normalizer.normalize(Numbers.spell(word, english), Normalizer.Form.NFKC).replace('’', '\'').replace('`', '\'')
    val ascii = Normalizer.normalize(text, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "")
        .replace("ß", "ss").replace("æ", "ae").replace("Æ", "ae").replace("ø", "o").replace("Ø", "o")
        .replace("œ", "oe").replace("Œ", "oe").replace("ł", "l").replace("Ł", "l").replace("đ", "d").replace("Đ", "d")
        .lowercase()
    return ascii.filter { it in ALIGN_CHARS }.trim('\'')
}

/** Words of a line, marking the ones between brackets (the backing vocals). */
fun splitWords(text: String, english: Boolean = false): List<AiWord> {
    val words = ArrayList<AiWord>()
    var depth = 0
    for (m in Regex("\\S+").findAll(text)) {
        val raw = m.value
        val opens = raw.count { it == '(' || it == '[' }
        val closes = raw.count { it == ')' || it == ']' }
        val backing = depth > 0 || opens > 0
        depth = maxOf(0, depth + opens - closes)
        words += AiWord(raw, m.range.first, m.range.last + 1, backing, toTokens(raw, english))
    }
    return words
}
