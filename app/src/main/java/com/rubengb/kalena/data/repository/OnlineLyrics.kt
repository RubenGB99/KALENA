package com.rubengb.kalena.data.repository

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** What a search on the internet gave: lyrics, nothing, or no answer (no connection, a service down). */
/**
 * A lyrics found by «Buscar en internet» in «Editar letra» (3.6.80, Jorge, 14-dic): one of several
 * to choose from. [key] is lrc.red's ISRC; LRCLIB's come with their [text] already.
 */
data class LyricsCandidate(
    val source: String,
    val title: String,
    val artist: String,
    val durationMs: Long?,
    val timed: Boolean,
    val key: String,
    val text: String? = null,
)

sealed interface OnlineResult {
    data class Found(val lyrics: Lyrics) : OnlineResult
    data object NotFound : OnlineResult
    data object Failed : OnlineResult
}

/**
 * Lyrics found on the internet (2.16.0, Rubén): only from lrc.red (Rubén, 12-nov, 02:20: «solo
 * quiero lrc.red y si no está por sílabas, vas por palabra y si no está tampoco vas línea por línea
 * y ya»). lrc.red has one version of each song, as finely timed as there is: by syllables, word by
 * word or by line. LyricsPlus, Apple Music through PaxSenix, AMLL TTML DB and LRCLIB were taken
 * out, and with them «Versión de la letra» (one place, one version).
 *
 * **lrc.red** (3.0.8, Rubén, 9-nov): a free catalogue of lyrics in Apple Music's own format (TTML)
 * with background vocals; Better Lyrics and many apps take theirs from it. Its terms: each request
 * names the app with a link and an e-mail ([LRC_RED_AGENT]), and its lyrics are credited where they
 * show (the source, «lrc.red», in the song's information).
 *
 * Only the title and artist are sent, never the Jellyfin address or token. A result is only taken
 * when it is clearly that song: same title, artist and duration (± 3 s).
 */
class OnlineLyrics(client: OkHttpClient, private val json: Json) {

    private val client = client.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()

    /** lrc.red's lyrics for [song], whatever their timing (by syllables, word by word or by line). */
    suspend fun find(song: Song): OnlineResult = when (val r = attempt { lrcRed(song) }) {
        is OnlineResult.Found -> if (wanted(r.lyrics)) OnlineResult.Found(r.lyrics.cleaned()) else OnlineResult.NotFound
        else -> r
    }

    /** lrc.red's, only by syllables (until 3.6.10 they went over lyrics edited by hand; now nothing does). */
    suspend fun findRed(song: Song): OnlineResult = when (val r = find(song)) {
        is OnlineResult.Found -> if (bySyllables(r.lyrics)) r else OnlineResult.NotFound
        else -> r
    }

    /**
     * «Buscar en internet» (3.6.80): what lrc.red and LRCLIB have for [query] (the person's words,
     * the song's artist and title by default), to choose from; never the Jellyfin address or token.
     * Null when neither could be reached.
     */
    suspend fun search(query: String): List<LyricsCandidate>? {
        val q = query.trim().ifEmpty { return emptyList() }
        var reached = false
        val red = runCatching {
            val url = "https://lrc.red/search.json".toHttpUrl().newBuilder().addQueryParameter("q", q).build()
            val body = get(url, LRC_RED_AGENT)
            reached = true
            (body?.let { json.parseToJsonElement(it).jsonObject["hits"] as? JsonArray }).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { h ->
                val isrc = h.str("isrc")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                LyricsCandidate(LRC_RED, h.str("title").orEmpty(), h.str("artist").orEmpty(), (h["duration"] as? JsonPrimitive)?.doubleOrNull?.let { kotlin.math.round(it * 1000).toLong() }, timed = true, key = isrc)
            }
        }.getOrElse { if (it is CancellationException) throw it; emptyList() }
        val lib = runCatching {
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().addQueryParameter("q", q).build()
            val body = get(url, LRC_RED_AGENT)
            reached = true
            (body?.let { json.parseToJsonElement(it) as? JsonArray }).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { h ->
                val synced = h.str("syncedLyrics")?.takeIf { it.isNotBlank() }
                val text = synced ?: h.str("plainLyrics")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                LyricsCandidate(LRCLIB, h.str("trackName").orEmpty(), h.str("artistName").orEmpty(), (h["duration"] as? JsonPrimitive)?.doubleOrNull?.let { kotlin.math.round(it * 1000).toLong() }, timed = synced != null, key = h["id"]?.toString().orEmpty(), text = text)
            }
        }.getOrElse { if (it is CancellationException) throw it; emptyList() }
        if (!reached) return null
        // Timed ones first, lrc.red's (word by word) before LRCLIB's; never twice the same.
        return (red.take(MAX_CANDIDATES) + lib.take(MAX_CANDIDATES)).distinctBy { it.source + it.key }.sortedBy { if (it.timed) 0 else 1 }
    }

    /** The lyrics of a [candidate] from [search]; null when they cannot be had. */
    suspend fun fetch(candidate: LyricsCandidate): Lyrics? = try {
        when (candidate.source) {
            LRC_RED -> get("https://lrc.red/s/${candidate.key}.ttml".toHttpUrl(), LRC_RED_AGENT)?.let { parseTtml(it, LRC_RED) }?.cleaned()
            else -> candidate.text?.let { LrcParser.fromFile(it) }?.copy(source = LRCLIB)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun attempt(block: suspend () -> OnlineResult): OnlineResult = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        OnlineResult.Failed
    }

    // ------------------------------------------------------------------------------ lrc.red

    /**
     * lrc.red: the song looked up by its title and artist (same title, artist and duration, the
     * closest), then its lyrics in TTML by its ISRC. Only the title and artist are sent.
     */
    private suspend fun lrcRed(song: Song): OnlineResult {
        // lrc.red's search finds nothing with what comes in brackets (Rubén, 12-nov, 17:55: Hasta
        // Los Dientes kept another place's lyrics: «Camila Cabello Hasta los Dientes (feat. María
        // Becerra)» gave no hits, «Camila Cabello Hasta los Dientes» gave the song). The title
        // without it first; the whole one if that finds nothing.
        // Nor with an apostrophe («Don't Start Now»: none; «Dont Start Now»: the song), nor with
        // the artist when lrc.red has them in another script («TQG» is «カロルG, شاكيرا», «Me Porto
        // Bonito» «バッド・バニー, Chencho Corleone»): then by the title alone (measured, 12-nov).
        val names = song.artists.map { it.name }.filter { it.isNotBlank() }.ifEmpty { listOfNotNull(song.albumArtist) }
        val isrc = searchQueries(artistOf(song), song.title).firstNotNullOfOrNull { q ->
            val search = "https://lrc.red/search.json".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .build()
            val hits = (json.parseToJsonElement(get(search, LRC_RED_AGENT) ?: return@firstNotNullOfOrNull null).jsonObject["hits"] as? JsonArray)
                .orEmpty().mapNotNull { it as? JsonObject }
            pickLrcRed(hits, song.title, names, song.durationMs, song.album)
        } ?: return OnlineResult.NotFound
        val body = get("https://lrc.red/s/$isrc.ttml".toHttpUrl(), LRC_RED_AGENT) ?: return OnlineResult.NotFound
        return parseTtml(body, LRC_RED)?.let { OnlineResult.Found(it) } ?: OnlineResult.NotFound
    }

    /** The body of a successful answer; null when the service says it has nothing (404). */
    private suspend fun get(url: HttpUrl, agent: String = USER_AGENT): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", agent).build()
        client.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> response.body?.string()
                response.code == 404 -> null
                else -> throw java.io.IOException("HTTP ${response.code}")
            }
        }
    }

    private fun artistOf(song: Song): String = song.primaryArtist?.name ?: song.albumArtist.orEmpty()

    companion object {
        private const val USER_AGENT = "Kalena (personal Jellyfin music player)"

        /** Lyrics worth showing: any with their words, whatever their timing (Rubén, 12-nov). */
        internal fun wanted(l: Lyrics): Boolean = l.lines.any { it.text.isNotBlank() }

        /** By syllables: lrc.red's that go over lyrics edited by hand, and are kept 30 days. */
        internal fun bySyllables(l: Lyrics): Boolean = l.level >= Lyrics.SYLLABLE_LEVEL

        /** LRCLIB (lrclib.net), the second place «Buscar en internet» looks in (3.6.80). */
        internal const val LRCLIB = "LRCLIB"
        private const val MAX_CANDIDATES = 12

        /** The name lrc.red's lyrics are credited with (the lyrics' source). */
        internal const val LRC_RED = "lrc.red"

        /**
         * How Kalena introduces itself to lrc.red, as its terms ask: the app and a link to it.
         * Without Rubén's e-mail since 16-nov (it went inside every copy of the app and in every
         * request; his e-mail is private, CLAUDE.md §0 and §5).
         */
        internal val LRC_RED_AGENT = "Kalena/${com.rubengb.kalena.BuildConfig.VERSION_NAME} (+https://github.com/RubenGB99/KALENA)"

        /**
         * The song among lrc.red's search [hits]: same title, artist and duration; the same title
         * exactly before one that only contains it (a remix), then the closest duration.
         */
        internal fun pickLrcRed(hits: List<JsonObject>, title: String, artist: String, durationMs: Long): String? =
            pickLrcRed(hits, title, listOf(artist), durationMs, null)

        /**
         * The hit that is [title] by [artists] (any of them: «Chencho Corleone» in «バッド・バニー,
         * Chencho Corleone») of [durationMs]; or, with lrc.red's artist in another script (it cannot
         * be compared), of the same album, [album] («MAÑANA SERÁ BONITO»), so not another «TQG».
         */
        internal fun pickLrcRed(hits: List<JsonObject>, title: String, artists: List<String>, durationMs: Long, album: String?): String? =
            hits
                .filter { h ->
                    val name = h.str("title") ?: return@filter false
                    val ms = (h["duration"] as? JsonPrimitive)?.doubleOrNull?.let { kotlin.math.round(it * 1000).toLong() }
                    val artistOk = artists.any { sameArtist(h.str("artist"), it) } ||
                        (otherScript(h.str("artist")) && durationMs > 0 && ms != null && sameAlbum(h.str("album"), album))
                    !h.str("isrc").isNullOrBlank() && sameTitle(name, title) && artistOk && sameDuration(ms, durationMs)
                }
                .sortedWith(
                    compareBy<JsonObject>(
                        // The whole title the same («Bohemian Rhapsody - Remastered 2011» is «… (Remastered
                        // 2011)»), then not another version (Live, Remix…) of a song that is not: by the
                        // duration alone, «Queen Bohemian Rhapsody» of 354 s took the live one of 352 s
                        // over the remastered one of 356 s (measured on lrc.red, 12-nov).
                        { if (normalized(it.str("title").orEmpty()) == normalized(title)) 0 else 1 },
                        { if ((versionWords(it.str("title").orEmpty()) - versionWords(title)).isEmpty()) 0 else 1 },
                        { if (normalized(it.str("title").orEmpty().withoutExtras()) == normalized(title.withoutExtras())) 0 else 1 },
                        { kotlin.math.abs(((it["duration"] as? JsonPrimitive)?.doubleOrNull ?: 0.0) * 1000 - durationMs) },
                    ),
                )
                .firstOrNull()
                ?.str("isrc")


        /** The same artist, allowing for the other names a song lists («A & B», «A feat. B»). */
        internal fun sameArtist(found: String?, wanted: String): Boolean {
            if (found.isNullOrBlank() || wanted.isBlank()) return true
            val a = normalized(found)
            val b = normalized(wanted)
            return a.isNotEmpty() && b.isNotEmpty() && (a.contains(b) || b.contains(a))
        }

        /**
         * Lyrics in TTML, Apple Music's own format: lines (`p`) of timed pieces (`span`); a space
         * between two pieces ends a word, none joins syllables. Background vocals (`x-bg`) go
         * under their line; translations and romanisations are left out.
         */
        internal fun parseTtml(xml: String, source: String): Lyrics? {
            val doc = try {
                javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
                    .newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(xml)))
            } catch (_: Exception) {
                return null
            }
            val ps = doc.getElementsByTagNameNS("*", "p")
            // Who sings each line: the people Apple names (`ttm:agent type="person"`), in order; the
            // first is the main singer, the others' lines go on the right. A group («v1000»,
            // everyone) goes with the main voice.
            val people = doc.getElementsByTagNameNS("*", "agent").let { a ->
                (0 until a.length).mapNotNull { a.item(it) as? org.w3c.dom.Element }
                    .filter { it.getAttribute("type") == "person" }
                    .map { it.getAttributeNS("http://www.w3.org/XML/1998/namespace", "id").ifEmpty { it.getAttribute("xml:id") } }
            }
            val lines = ArrayList<LyricLine>()
            for (i in 0 until ps.length) {
                val p = ps.item(i) as? org.w3c.dom.Element ?: continue
                val main = TtmlLine()
                var back: TtmlLine? = null
                val children = p.childNodes
                for (j in 0 until children.length) {
                    when (val n = children.item(j)) {
                        is org.w3c.dom.Element -> when (n.getAttributeNS(TTML_METADATA, "role").ifEmpty { n.getAttribute("ttm:role") }) {
                            "x-translation", "x-roman", "x-romanization" -> Unit
                            "x-bg" -> {
                                val b = back ?: TtmlLine().also { back = it }
                                val inner = n.childNodes
                                for (k in 0 until inner.length) {
                                    when (val m = inner.item(k)) {
                                        is org.w3c.dom.Element -> b.piece(m.textContent, ttmlTime(m.getAttribute("begin")), ttmlTime(m.getAttribute("end")))
                                        is org.w3c.dom.Text -> if (m.data.isBlank()) b.space()
                                    }
                                }
                            }
                            else -> main.piece(n.textContent, ttmlTime(n.getAttribute("begin")), ttmlTime(n.getAttribute("end")))
                        }
                        is org.w3c.dom.Text -> if (n.data.isBlank()) main.space() else main.piece(n.data, null, null)
                    }
                }
                val agent = p.getAttributeNS(TTML_METADATA, "agent").ifEmpty { p.getAttribute("ttm:agent") }
                // The main singer (the first person) on the left; every other one on the right
                // (Rubén, 15-dic: «el artista principal a la izquierda y los secundarios a la derecha»).
                val voice = if (people.size >= 2 && agent in people.drop(1)) 2 else 1
                val line = main.line(ttmlTime(p.getAttribute("begin"))).copy(voice = voice)
                val background = back?.line(null)?.takeIf { it.text.isNotBlank() }
                if (line.text.isNotBlank() || background != null) lines += if (background != null) line.copy(background = background) else line
            }
            if (lines.isEmpty()) return null
            val sync = when {
                lines.none { it.startMs != null } -> LyricsSync.NONE
                lines.any { it.cues.size >= 2 } -> LyricsSync.WORD
                else -> LyricsSync.LINE
            }
            return Lyrics(
                if (sync == LyricsSync.NONE) lines.map { it.copy(startMs = null, cues = emptyList(), background = null, voice = 1) } else lines,
                sync,
                source,
                syllables = sync == LyricsSync.WORD,
            )
        }

        private const val TTML_METADATA = "http://www.w3.org/ns/ttml#metadata"

        /** A TTML time: «13.129», «1:05.2», «0:01:05.200» or «13.129s», in milliseconds. */
        internal fun ttmlTime(value: String?): Long? {
            val v = value?.trim()?.removeSuffix("s")?.takeIf { it.isNotEmpty() } ?: return null
            val parts = v.split(':')
            return try {
                var seconds = 0.0
                for (part in parts) seconds = seconds * 60 + part.toDouble()
                kotlin.math.round(seconds * 1000).toLong()
            } catch (_: NumberFormatException) {
                null
            }
        }

        /** Builds a line from timed pieces, a word ending where the TTML has a space. */
        private class TtmlLine {
            private val text = StringBuilder()
            private val cues = ArrayList<LyricCue>()
            fun piece(raw: String, start: Long?, end: Long?) {
                val piece = raw.trim()
                if (piece.isEmpty()) return
                val from = text.length
                text.append(piece)
                if (start != null) cues += LyricCue(from, text.length, start, end)
                if (raw.last().isWhitespace()) space()
            }
            fun space() {
                if (text.isNotEmpty() && !text.endsWith(" ")) text.append(' ')
            }
            fun line(start: Long?): LyricLine {
                val trimmed = text.toString().trimEnd()
                return LyricLine(trimmed, start ?: cues.firstOrNull()?.startMs, cues.filter { it.endChar <= trimmed.length })
            }
        }

        /** Some word of [line] is timed in more than one piece (syllables). */
        internal fun splitsWords(line: LyricLine): Boolean = Lyrics.splitsWords(line)

        /** The same song name, without what comes in brackets («(Remastered)», «[feat. …]»), accents or symbols. */
        internal fun sameTitle(found: String?, wanted: String): Boolean {
            if (found == null) return true
            val a = normalized(found.withoutExtras())
            val b = normalized(wanted.withoutExtras())
            if (a.isEmpty() || b.isEmpty()) return normalized(found) == normalized(wanted)
            return a == b || a.contains(b) || b.contains(a)
        }

        /** Within 3 seconds (or 3 %, for long songs); unknown durations do not rule a result out. */
        internal fun sameDuration(foundMs: Long?, wantedMs: Long): Boolean {
            if (foundMs == null || foundMs <= 0 || wantedMs <= 0) return true
            return kotlin.math.abs(foundMs - wantedMs) <= maxOf(3_000L, wantedMs * 3 / 100)
        }

        /** What lrc.red is searched with: the title without brackets, «feat.» or « - …», then the whole one. */
        internal fun searchTitles(title: String): List<String> =
            listOf(title.withoutExtras().replace(Regex("""\s+"""), " ").trim(), title.trim()).filter { it.isNotEmpty() }.distinct()

        /**
         * The searches, in order: artist and title (without brackets nor apostrophes), the title
         * alone, then artist and the whole title.
         */
        internal fun searchQueries(artist: String, title: String): List<String> {
            fun plain(s: String) = s.replace(Regex("""['’‘`´]"""), "").replace(Regex("""\s+"""), " ").trim()
            val short = plain(searchTitles(title).first())
            return listOf("$artist $short", short, "$artist ${title.trim()}").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }

        /**
         * The same album, whole (without what comes in brackets: «Un Verano Sin Ti» and «Un Verano
         * Sin Ti (Deluxe)»): not one name inside another, as titles are compared («A» is in many).
         */
        internal fun sameAlbum(found: String?, wanted: String?): Boolean {
            if (found.isNullOrBlank() || wanted.isNullOrBlank()) return false
            val a = normalized(found.withoutExtras()).ifEmpty { normalized(found) }
            val b = normalized(wanted.withoutExtras()).ifEmpty { normalized(wanted) }
            return a.length >= 2 && a == b
        }

        /** The words of [title] that say it is another version of a song: «Live», «Remix», «Acoustic»… */
        internal fun versionWords(title: String): Set<String> =
            java.text.Normalizer.normalize(title.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "")
                .split(Regex("""[^\p{L}\p{N}]+""")).filter { it in VERSION_WORDS }.toSet()

        private val VERSION_WORDS = setOf(
            "live", "directo", "vivo", "remix", "mix", "acoustic", "acustica", "acustico", "instrumental", "cappella",
            "karaoke", "sped", "slowed", "demo", "unplugged", "orchestral", "version", "cover", "rehearsal",
        )

        /** Whether [name] is written (mostly) in another script than Latin: Japanese, Arabic, Korean… */
        internal fun otherScript(name: String?): Boolean {
            val letters = name.orEmpty().filter { it.isLetter() }
            if (letters.isEmpty()) return false
            val latin = letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
            return latin * 2 < letters.length
        }

        private fun String.withoutExtras(): String =
            replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ").substringBefore(" - ").replace(Regex("""\b(feat|ft)\..*$""", RegexOption.IGNORE_CASE), " ")

        private fun normalized(s: String): String =
            java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("""\p{M}+"""), "")
                .filter { it.isLetterOrDigit() }

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString || it.content != "null" }?.content
    }
}
