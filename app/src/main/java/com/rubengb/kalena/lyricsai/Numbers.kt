package com.rubengb.kalena.lyricsai

/**
 * Numbers written with digits, as they are sung («2020» -> «dos mil veinte», or «twenty twenty»
 * in English): the alignment model only knows letters, so a word with digits had no sound to
 * look for. Only the letters matter (they are not shown anywhere).
 */
object Numbers {
    private val ES_UNITS = listOf(
        "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve",
        "diez", "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve",
        "veinte", "veintiuno", "veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve",
    )
    private val ES_TENS = listOf("", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
    private val ES_HUNDREDS = listOf(
        "", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos",
    )

    private val EN_UNITS = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
        "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val EN_TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    /** [n] in Spanish words (up to 999 999 999). */
    fun spanish(n: Long): String = when {
        n < 30 -> ES_UNITS[n.toInt()]
        n < 100 -> ES_TENS[(n / 10).toInt()] + if (n % 10 != 0L) " y " + ES_UNITS[(n % 10).toInt()] else ""
        n == 100L -> "cien"
        n < 1_000 -> ES_HUNDREDS[(n / 100).toInt()] + if (n % 100 != 0L) " " + spanish(n % 100) else ""
        n < 1_000_000 -> {
            val k = n / 1_000
            (if (k == 1L) "mil" else spanish(k).replace(Regex("uno$"), "un") + " mil") +
                if (n % 1_000 != 0L) " " + spanish(n % 1_000) else ""
        }
        else -> {
            val m = n / 1_000_000
            (if (m == 1L) "un millon" else spanish(m).replace(Regex("uno$"), "un") + " millones") +
                if (n % 1_000_000 != 0L) " " + spanish(n % 1_000_000) else ""
        }
    }

    /** [n] in English words (up to 999 999 999). */
    fun english(n: Long): String = when {
        n < 20 -> EN_UNITS[n.toInt()]
        n < 100 -> EN_TENS[(n / 10).toInt()] + if (n % 10 != 0L) " " + EN_UNITS[(n % 10).toInt()] else ""
        n < 1_000 -> EN_UNITS[(n / 100).toInt()] + " hundred" + if (n % 100 != 0L) " " + english(n % 100) else ""
        n < 1_000_000 -> english(n / 1_000) + " thousand" + if (n % 1_000 != 0L) " " + english(n % 1_000) else ""
        else -> english(n / 1_000_000) + " million" + if (n % 1_000_000 != 0L) " " + english(n % 1_000_000) else ""
    }

    /** A year as it is said in English: 1999 -> «nineteen ninety nine», 2020 -> «twenty twenty». */
    private fun englishYear(n: Long): String? {
        if (n !in 1100..1999 && n !in 2010..2099) return null
        val hi = n / 100
        val lo = n % 100
        return english(hi) + when {
            lo == 0L -> " hundred"
            lo < 10 -> " oh " + english(lo)
            else -> " " + english(lo)
        }
    }

    /** Every run of digits in [word] in words («2x2» -> «dos x dos»). */
    fun spell(word: String, english: Boolean): String = Regex("\\d+").replace(word) { m ->
        val digits = m.value
        val n = digits.toLongOrNull()
        when {
            // Very long numbers (phone numbers, codes) are read digit by digit.
            n == null || digits.length > 9 -> digits.map { d -> if (english) english(d.digitToInt().toLong()) else spanish(d.digitToInt().toLong()) }.joinToString(" ")
            english -> (if (digits.length == 4) englishYear(n) else null) ?: english(n)
            else -> spanish(n)
        }.let { " $it " }
    }

    private val ENGLISH_WORDS = setOf(
        "the", "you", "and", "i", "i'm", "me", "my", "your", "to", "it", "is", "of", "on", "in", "love", "don't",
        "we", "be", "that", "what", "when", "all", "just", "can't", "baby", "oh", "know", "like", "never", "got",
    )
    private val SPANISH_WORDS = setOf(
        "el", "la", "que", "de", "y", "en", "me", "tu", "no", "mi", "por", "con", "un", "una", "es", "lo",
        "te", "se", "los", "las", "yo", "amor", "para", "pero", "si", "como", "mas", "cuando", "nada", "todo",
    )

    /** Whether the lyric is in English (by its most common words); Spanish otherwise. */
    fun isEnglish(lines: List<String>): Boolean {
        var en = 0
        var es = 0
        for (line in lines) for (w in Regex("[\\p{L}'’]+").findAll(line.lowercase())) {
            val word = w.value.replace('’', '\'')
            if (word in ENGLISH_WORDS) en++
            if (word in SPANISH_WORDS) es++
        }
        return en > es
    }
}
