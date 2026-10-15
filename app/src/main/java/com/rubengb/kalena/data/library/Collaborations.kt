package com.rubengb.kalena.data.library

/**
 * How Jellyfin (10.10 and later) splits a song's artists when its music library has «Usar
 * delimitador de etiquetas personalizado» on: each name in the «lista blanca» found in the tag is
 * kept whole (and taken out), and what is left is cut at every delimiter (single characters).
 * Kalena uses it to show beforehand what each artist will become (Rubén, 15-oct: collaborations
 * like «KAROL G, Judeline, rusowsky» were one artist with one page).
 */
object Collaborations {
    /** Jellyfin's own delimiters (the ones it suggests). */
    val JELLYFIN_DEFAULTS = listOf("/", "|", ";", "\\")
    const val COMMA = ","

    /** The delimiters to use: the library's own (or Jellyfin's) and the comma, one character each. */
    fun delimiters(current: List<String>?): List<String> =
        ((current?.takeIf { it.isNotEmpty() } ?: JELLYFIN_DEFAULTS) + COMMA).filter { it.length == 1 }.distinct()

    /** The artists Jellyfin will make of [value], as `SplitWithCustomDelimiter` does. */
    fun split(value: String, delimiters: List<String>, whitelist: Collection<String>): List<String> {
        val kept = mutableListOf<String>()
        var rest = value
        for (item in whitelist) {
            if (item.isBlank()) continue
            val before = rest
            rest = rest.replace(item, "", ignoreCase = true)
            if (!rest.equals(before, ignoreCase = true)) kept += item
        }
        val cut = delimiters.mapNotNull { it.singleOrNull() }.toCharArray()
        val parts = rest.split(*cut).map { it.trim() }.filter { it.isNotEmpty() }
        return (kept + parts).distinctBy { it.lowercase() }
    }

    /** Whether [name] has any of the delimiters (so Jellyfin may cut it). */
    fun hasDelimiter(name: String, delimiters: List<String>): Boolean = name.any { it.toString() in delimiters }

    /** Well-known artists with a delimiter in their own name: offered as «un solo artista». */
    fun knownSingle(name: String): Boolean = KNOWN_SINGLE.any { it.equals(name.trim(), ignoreCase = true) }

    private val KNOWN_SINGLE = listOf(
        "Tyler, The Creator", "Earth, Wind & Fire", "Crosby, Stills, Nash & Young", "Crosby, Stills & Nash",
        "Emerson, Lake & Palmer", "Blood, Sweat & Tears", "Peter, Paul and Mary", "AC/DC", "Now, Now",
    )
}
