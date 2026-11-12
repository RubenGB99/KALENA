package com.rubengb.kalena.data.repository

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** What a search on the internet gave: lyrics, nothing, or no answer (no connection, a service down). */
sealed interface OnlineResult {
    data class Found(val lyrics: Lyrics) : OnlineResult
    data object NotFound : OnlineResult
    data object Failed : OnlineResult
}

/**
 * Lyrics found on the internet (2.16.0, Rubén): the most finely timed there are, by syllables
 * (karaoke) first, then word by word, then by line. From 9-nov (3.0.8) to 12-nov only by syllables;
 * Rubén, 12-nov, 02:06 (3.1.10): «la que no tenga por sílabas o palabras, pónmelas línea por línea,
 * pero sin letra no se puede quedar una canción». LRCLIB came back for that, last.
 *
 * - **LyricsPlus**: Apple Music (syllables and background vocals), QQ Music, Musixmatch…
 * - **Apple Music through PaxSenix** (2.22.0): Apple's own lyrics again, as a backup when
 *   LyricsPlus does not give them (the song found in Apple's public catalogue search).
 * - **lrc.red** (3.0.8, Rubén, 9-nov): a free catalogue of lyrics timed by syllables or words,
 *   Apple Music's own format (TTML) with background vocals; Better Lyrics and many apps take
 *   theirs from it. Asked at the same time as LyricsPlus (both were down on 9-nov). Its terms:
 *   each request names the app with a link and an e-mail ([LRC_RED_AGENT]), and its lyrics are
 *   credited where they show (the source, «lrc.red», in the song's information and in «Versión
 *   de la letra»).
 * - **AMLL TTML DB** (2.22.0): lyrics made by hand by syllables by a community, for the same
 *   Apple Music song, when no source has Apple's own.
 * - **LRCLIB** (3.1.10, again): by line, or without times, only when none of the others has the
 *   song timed at all.
 *
 * Only the title, artist, album and duration are sent, never the Jellyfin address or token. A
 * result is only taken when it is clearly that song: same title and the same duration (± 3 s).
 */
class OnlineLyrics(client: OkHttpClient, private val json: Json) {

    private val client = client.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()

    suspend fun find(song: Song): OnlineResult = kotlinx.coroutines.coroutineScope {
        // lrc.red first (Rubén, 10-nov, 15:38: «prioriza en las lyrics que el proveedor sea
        // lrc.red»): asked at the same time as LyricsPlus, and if it has the song by syllables it
        // is the one, whatever the others have; LyricsPlus is not waited for.
        val red = async { attempt { lrcRed(song) } }
        val plus = async { attempt { lyricsPlus(song) } }
        val fromRed = red.await()
        if (fromRed is OnlineResult.Found && bySyllables(fromRed.lyrics)) {
            plus.cancel()
            return@coroutineScope OnlineResult.Found(fromRed.lyrics.cleaned())
        }
        var failed = false
        var best: Lyrics? = null
        fun consider(r: OnlineResult) {
            when (r) {
                // The most finely timed: by syllables, word by word, by line (Rubén, 12-nov, 02:06:
                // «la que no tenga por sílabas o palabras, pónmelas línea por línea, pero sin
                // letra no se puede quedar una canción»; from 9-nov to then, by syllables only).
                is OnlineResult.Found -> if (wanted(r.lyrics) && Lyrics.preference(r.lyrics) > Lyrics.preference(best)) best = r.lyrics
                OnlineResult.Failed -> failed = true
                OnlineResult.NotFound -> Unit
            }
        }
        consider(fromRed)
        consider(plus.await())
        // Apple's lyrics from a second place when LyricsPlus did not give their karaoke (Rubén,
        // 13-oct), and then the community's by syllables for that same Apple Music song.
        if (best?.appleTimed != true || best!!.level < Lyrics.SYLLABLE_LEVEL) {
            val id = try {
                appleTrackId(song)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
                null
            }
            if (id != null) {
                consider(attempt { appleViaPaxSenix(id, song) })
                if ((best?.level ?: -1) < Lyrics.SYLLABLE_LEVEL) consider(attempt { amllTtmlDb(id) })
            }
        }
        // Nothing timed anywhere: LRCLIB's by line (or its words without times), rather than none.
        if ((best?.level ?: -1) < Lyrics.LINE_LEVEL) consider(attempt { lrcLib(song) })
        best?.let { OnlineResult.Found(it.cleaned()) } ?: if (failed) OnlineResult.Failed else OnlineResult.NotFound
    }

    /** lrc.red's lyrics of [song] by syllables only (for lyrics edited by hand, which only lrc.red's replace). */
    suspend fun findRed(song: Song): OnlineResult = when (val r = attempt { lrcRed(song) }) {
        is OnlineResult.Found -> if (bySyllables(r.lyrics)) OnlineResult.Found(r.lyrics.cleaned()) else OnlineResult.NotFound
        else -> r
    }

    /**
     * Every version the internet has of [song], one per place (for «Versión de la letra», where
     * the person picks one). Asked all at once; a place that fails is just left out.
     */
    suspend fun all(song: Song): List<Lyrics> = kotlinx.coroutines.coroutineScope {
        fun found(r: OnlineResult) = (r as? OnlineResult.Found)?.lyrics
        val apple = async { runCatching { appleTrackId(song) }.getOrNull() }
        val plus = async { found(attempt { lyricsPlus(song) }) }
        val red = async { found(attempt { lrcRed(song) }) }
        val id = apple.await()
        val pax = id?.let { async { found(attempt { appleViaPaxSenix(it, song) }) } }
        val amll = id?.let { async { found(attempt { amllTtmlDb(it) }) } }
        val lrclib = async { found(attempt { lrcLib(song) }) }
        // lrc.red's first (Rubén, 10-nov); LRCLIB's, by line, last.
        listOfNotNull(red.await(), plus.await(), pax?.await(), amll?.await(), lrclib.await())
            .filter { wanted(it) }
            .map { it.cleaned() }
            .distinctBy { it.source to it.lines.map { l -> l.text } }
    }

    private suspend fun attempt(block: suspend () -> OnlineResult): OnlineResult = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        OnlineResult.Failed
    }

    // ------------------------------------------------------------------------------ LyricsPlus

    /**
     * LyricsPlus does not always answer the same: how the apostrophe is written (’ or ') and the
     * duration change whether it finds Apple Music's karaoke, QQ Music's or only the text. When
     * the first answer is not karaoke, other ways of asking are tried and the best is kept.
     */
    private suspend fun lyricsPlus(song: Song): OnlineResult {
        val variants = lyricsPlusVariants(song.title, song.durationMs)
        var best: Lyrics? = null
        var failure: Exception? = null
        for ((title, duration) in variants) {
            val found = try {
                lyricsPlusOnce(song, title, duration)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
                null
            }
            if (found != null && Lyrics.preference(found) > Lyrics.preference(best)) best = found
            // Apple Music's karaoke: nothing better to ask for. Another source's: Apple's may still come.
            if (best?.appleTimed == true && best!!.level >= Lyrics.SYLLABLE_LEVEL) break
        }
        best?.let { return OnlineResult.Found(it) }
        failure?.let { throw it }
        return OnlineResult.NotFound
    }

    private suspend fun lyricsPlusOnce(song: Song, title: String, duration: String?): Lyrics? {
        val url = "https://lyricsplus.prjktla.my.id/v2/lyrics/get".toHttpUrl().newBuilder()
            .addQueryParameter("title", title)
            .addQueryParameter("artist", artistOf(song))
            .apply { song.album?.let { addQueryParameter("album", it) } }
            .apply { duration?.let { addQueryParameter("duration", it) } }
            .build()
        val body = get(url) ?: return null
        val parsed = parseLyricsPlus(json.parseToJsonElement(body).jsonObject) ?: return null
        if (!sameTitle(parsed.title, song.title) || !sameDuration(parsed.durationMs, song.durationMs)) return null
        return parsed.lyrics
    }

    // ------------------------------------------------------------------------------ Apple Music (PaxSenix)

    /**
     * Apple Music's own lyrics through PaxSenix's free service: the song is looked up in Apple's
     * public catalogue search (iTunes: same title, artist and duration) and PaxSenix gives that
     * song's lyrics as Apple has them, often by syllables. Only the title, artist and duration
     * are sent; no key is needed.
     */
    private suspend fun appleViaPaxSenix(id: Long, song: Song): OnlineResult {
        val url = "https://lyrics.paxsenix.org/apple-music/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("id", id.toString())
            .build()
        val body = getOnceMore(url) ?: return OnlineResult.NotFound
        val parsed = parsePaxSenixApple(json.parseToJsonElement(body).jsonObject) ?: return OnlineResult.NotFound
        if (!sameDuration(parsed.durationMs, song.durationMs)) return OnlineResult.NotFound
        return OnlineResult.Found(parsed.lyrics)
    }

    /**
     * AMLL TTML DB: lyrics by syllables made by a community (active: songs added every month),
     * kept by the song's Apple Music id; most are Chinese, Japanese or Korean, a few hundred
     * are from everywhere else. Only the id is asked for; nothing else is sent.
     */
    private suspend fun amllTtmlDb(appleId: Long): OnlineResult {
        val url = "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/am-lyrics/$appleId.ttml".toHttpUrl()
        val body = get(url) ?: return OnlineResult.NotFound
        return parseTtml(body, "AMLL TTML DB")?.let { OnlineResult.Found(it) } ?: OnlineResult.NotFound
    }

    /** The song's id in Apple Music: Spain's catalogue first, then the United States'. */
    private suspend fun appleTrackId(song: Song): Long? {
        for (country in listOf("es", "us")) {
            val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", "${artistOf(song)} ${song.title}")
                .addQueryParameter("entity", "song")
                .addQueryParameter("limit", "15")
                .addQueryParameter("country", country)
                .build()
            val results = (json.parseToJsonElement(get(url) ?: continue).jsonObject["results"] as? JsonArray)
                .orEmpty().mapNotNull { it as? JsonObject }
            pickAppleTrack(results, song.title, artistOf(song), song.durationMs)?.let { return it }
        }
        return null
    }

    /** [get], asked once more after a moment when the service is briefly unavailable (PaxSenix sometimes is). */
    private suspend fun getOnceMore(url: HttpUrl): String? = try {
        get(url)
    } catch (e: java.io.IOException) {
        kotlinx.coroutines.delay(1_500)
        get(url)
    }

    // ------------------------------------------------------------------------------ lrc.red

    /**
     * lrc.red: the song looked up by its title and artist (same title, artist and duration, the
     * closest), then its lyrics in TTML by its ISRC. Only the title and artist are sent.
     */
    private suspend fun lrcRed(song: Song): OnlineResult {
        val search = "https://lrc.red/search.json".toHttpUrl().newBuilder()
            .addQueryParameter("q", "${artistOf(song)} ${song.title}")
            .build()
        val hits = (json.parseToJsonElement(get(search, LRC_RED_AGENT) ?: return OnlineResult.NotFound).jsonObject["hits"] as? JsonArray)
            .orEmpty().mapNotNull { it as? JsonObject }
        val isrc = pickLrcRed(hits, song.title, artistOf(song), song.durationMs) ?: return OnlineResult.NotFound
        val body = get("https://lrc.red/s/$isrc.ttml".toHttpUrl(), LRC_RED_AGENT) ?: return OnlineResult.NotFound
        return parseTtml(body, LRC_RED)?.let { OnlineResult.Found(it) } ?: OnlineResult.NotFound
    }

    // ------------------------------------------------------------------------------ LRCLIB

    /** LRCLIB (https://lrclib.net): the same song by title, artist, album and duration (it allows ± 2 s). */
    private suspend fun lrcLib(song: Song): OnlineResult {
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", song.title)
            .addQueryParameter("artist_name", artistOf(song))
            .apply { song.album?.let { addQueryParameter("album_name", it) } }
            .apply { if (song.durationMs > 0) addQueryParameter("duration", (song.durationMs / 1000).toString()) }
            .build()
        val obj = json.parseToJsonElement(get(url) ?: return OnlineResult.NotFound).jsonObject
        if ((obj["instrumental"] as? JsonPrimitive)?.booleanOrNull == true) return OnlineResult.NotFound
        val lyrics = obj.str("syncedLyrics")?.let { LrcParser.parse(it, LRCLIB) }
            ?: obj.str("plainLyrics")?.let { LrcParser.plain(it, LRCLIB) }
        return lyrics?.let { OnlineResult.Found(it) } ?: OnlineResult.NotFound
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

    internal data class Parsed(val lyrics: Lyrics, val title: String?, val durationMs: Long?)

    companion object {
        private const val USER_AGENT = "Kalena (personal Jellyfin music player)"

        /**
         * Whether lyrics from the internet are taken: only by syllables (Rubén, 9-nov: «las fuentes
         * que sean palabra por palabra y línea por línea fuera»). Apple Music's karaoke timed by
         * whole words counts as by syllables, as it always has (it is the same karaoke).
         */
        /** Lyrics worth showing: any with their words (by line, or even untimed, rather than none: Rubén, 12-nov). */
        const val LRCLIB = "LRCLIB"

        internal fun wanted(l: Lyrics): Boolean = l.lines.any { it.text.isNotBlank() }

        /** lrc.red's that go first, over the rest and over lyrics edited by hand: by syllables only. */
        internal fun bySyllables(l: Lyrics): Boolean = l.level >= Lyrics.SYLLABLE_LEVEL

        /** The name lrc.red's lyrics are credited with (the lyrics' source). */
        internal const val LRC_RED = "lrc.red"

        /**
         * How Kalena introduces itself to lrc.red, as its terms ask: the app, a link and an e-mail
         * to reach whoever runs it (Rubén's, with his OK of 9-nov).
         */
        internal val LRC_RED_AGENT = "Kalena/${com.rubengb.kalena.BuildConfig.VERSION_NAME} (+https://github.com/RubenGB99/KALENA; rb1813.rb@gmail.com)"

        /**
         * The song among lrc.red's search [hits]: same title, artist and duration; the same title
         * exactly before one that only contains it (a remix), then the closest duration.
         */
        internal fun pickLrcRed(hits: List<JsonObject>, title: String, artist: String, durationMs: Long): String? =
            hits
                .filter { h ->
                    val name = h.str("title") ?: return@filter false
                    val ms = (h["duration"] as? JsonPrimitive)?.doubleOrNull?.let { kotlin.math.round(it * 1000).toLong() }
                    !h.str("isrc").isNullOrBlank() && sameTitle(name, title) && sameArtist(h.str("artist"), artist) && sameDuration(ms, durationMs)
                }
                .sortedWith(
                    compareBy<JsonObject>(
                        { if (normalized(it.str("title").orEmpty().withoutExtras()) == normalized(title.withoutExtras())) 0 else 1 },
                        { kotlin.math.abs(((it["duration"] as? JsonPrimitive)?.doubleOrNull ?: 0.0) * 1000 - durationMs) },
                    ),
                )
                .firstOrNull()
                ?.str("isrc")


        /** LyricsPlus's answer (its V2 format) as Kalena's lyrics, with the song it says it found. */
        internal fun parseLyricsPlus(obj: JsonObject): Parsed? {
            val items = (obj["lyrics"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            if (items.isEmpty()) return null
            val lines = items.map { item ->
                val syllables = (item["syllabus"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                val main = syllables.filter { it.bool("isBackground") != true }
                val back = syllables.filter { it.bool("isBackground") == true }
                val start = item.long("time")
                when {
                    // Only background vocals in this line: they are the line.
                    main.isEmpty() && back.isNotEmpty() -> timedLine(back, start)
                    main.isEmpty() -> LyricLine(item.str("text").orEmpty().trim(), start, emptyList())
                    back.isEmpty() -> timedLine(main, start)
                    else -> timedLine(main, start).copy(background = timedLine(back, back.first().long("time")))
                }
            }
            val timed = lines.count { it.startMs != null } >= lines.size / 2 && lines.any { it.startMs != null }
            val sync = when {
                !timed -> LyricsSync.NONE
                lines.any { it.cues.size >= 2 } -> LyricsSync.WORD
                else -> LyricsSync.LINE
            }
            val source = when (val s = (obj["metadata"] as? JsonObject)?.str("source").orEmpty()) {
                "Apple" -> "Apple Music"
                "" -> "LyricsPlus"
                else -> s
            }
            val chosen = ((obj["processingTime"] as? JsonObject)?.get("selectedSongMetadata") as? JsonObject)
            val lyrics = Lyrics(
                if (sync == LyricsSync.NONE) lines.map { it.copy(startMs = null, cues = emptyList(), background = null) } else lines,
                sync,
                "$source · LyricsPlus",
                // Apple Music's karaoke, even when its pieces are whole words (many songs are timed
                // like that): the same karaoke, with real ends for every piece.
                syllables = sync == LyricsSync.WORD && ("Apple" in source || lines.any { splitsWords(it) }),
            )
            val seconds = chosen?.get("duration")?.let { (it as? JsonPrimitive)?.doubleOrNull ?: it.toString().trim('"').toDoubleOrNull() }
            return Parsed(lyrics, chosen?.str("title"), seconds?.let { kotlin.math.round(it * 1000).toLong() })
        }

        /** The Apple Music song among iTunes search [results]: same title, artist and duration (the closest). */
        internal fun pickAppleTrack(results: List<JsonObject>, title: String, artist: String, durationMs: Long): Long? =
            results
                .filter { r ->
                    val name = r.str("trackName") ?: return@filter false
                    sameTitle(name, title) && sameArtist(r.str("artistName"), artist) &&
                        r.long("trackTimeMillis")?.let { sameDuration(it, durationMs) } == true
                }
                .minByOrNull { kotlin.math.abs((it.long("trackTimeMillis") ?: 0L) - durationMs) }
                ?.long("trackId")

        /** The same artist, allowing for the other names a song lists («A & B», «A feat. B»). */
        internal fun sameArtist(found: String?, wanted: String): Boolean {
            if (found.isNullOrBlank() || wanted.isBlank()) return true
            val a = normalized(found)
            val b = normalized(wanted)
            return a.isNotEmpty() && b.isNotEmpty() && (a.contains(b) || b.contains(a))
        }

        /**
         * Apple Music's lyrics as PaxSenix gives them: lines with their pieces (syllables or
         * words, `part` when the next piece is the rest of the same word) and background vocals.
         */
        internal fun parsePaxSenixApple(obj: JsonObject): Parsed? {
            val content = (obj["content"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            if (content.isEmpty()) return null
            val lines = content.map { item ->
                val main = (item["text"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                val back = (item["backgroundText"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                val line = paxLine(main, item.long("timestamp"))
                if (back.isEmpty()) line else line.copy(background = paxLine(back, back.first().long("timestamp")))
            }.filter { it.text.isNotBlank() || it.background != null }
            if (lines.isEmpty()) return null
            val timed = lines.any { it.startMs != null }
            val sync = when {
                !timed -> LyricsSync.NONE
                lines.any { it.cues.size >= 2 } -> LyricsSync.WORD
                else -> LyricsSync.LINE
            }
            val lyrics = Lyrics(
                if (sync == LyricsSync.NONE) lines.map { it.copy(startMs = null, cues = emptyList(), background = null) } else lines,
                sync,
                "Apple Music · PaxSenix",
                syllables = sync == LyricsSync.WORD,
            )
            val duration = (obj["metadata"] as? JsonObject)?.long("duration")
            return Parsed(lyrics, null, duration)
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
                val line = main.line(ttmlTime(p.getAttribute("begin")))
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
                if (sync == LyricsSync.NONE) lines.map { it.copy(startMs = null, cues = emptyList(), background = null) } else lines,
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

        /** A line from PaxSenix's pieces: a space after each one unless it is part of a word. */
        private fun paxLine(pieces: List<JsonObject>, start: Long?): LyricLine {
            val text = StringBuilder()
            val cues = ArrayList<LyricCue>()
            for ((i, p) in pieces.withIndex()) {
                val piece = p.str("text").orEmpty().trim()
                if (piece.isNotEmpty()) {
                    val from = text.length
                    text.append(piece)
                    p.long("timestamp")?.let { cues += LyricCue(from, text.length, it, p.long("endtime")) }
                }
                if (p.bool("part") != true && i < pieces.lastIndex && text.isNotEmpty() && !text.endsWith(" ")) text.append(' ')
            }
            val trimmed = text.toString().trimEnd()
            return LyricLine(trimmed, start ?: cues.firstOrNull()?.startMs, cues.filter { it.endChar <= trimmed.length })
        }

        /** A line from timed pieces (syllables or words, each with its own spaces). */
        private fun timedLine(pieces: List<JsonObject>, start: Long?): LyricLine {
            val text = StringBuilder()
            val cues = ArrayList<LyricCue>()
            for (p in pieces) {
                val piece = p.str("text").orEmpty()
                val from = text.length + (piece.length - piece.trimStart().length)
                text.append(piece)
                val to = text.length - (piece.length - piece.trimEnd().length)
                val time = p.long("time") ?: continue
                if (to > from) cues += LyricCue(from, to, time, p.long("duration")?.let { time + it })
            }
            val lead = text.length - text.trimStart().length
            val trimmed = text.toString().trim()
            return LyricLine(
                trimmed,
                start ?: cues.firstOrNull()?.startMs,
                cues.map { it.copy(startChar = it.startChar - lead, endChar = it.endChar - lead) }
                    .filter { it.startChar >= 0 && it.endChar <= trimmed.length },
            )
        }

        /** Some word of [line] is timed in more than one piece (syllables). */
        internal fun splitsWords(line: LyricLine): Boolean = Lyrics.splitsWords(line)

        /** [title] with the other apostrophe (’ ↔ '), or null when it has none. */
        internal fun otherApostrophe(title: String): String? = when {
            '\u2019' in title -> title.replace('\u2019', '\'')
            '\'' in title -> title.replace('\'', '\u2019')
            else -> null
        }

        /** The same song name, without what comes in brackets («(Remastered)», «[feat. …]»), accents or symbols. */
        /**
         * The ways of asking LyricsPlus, in order. Also without the duration: LyricsPlus turns
         * a song down when the file is a few seconds longer than Apple's version (Rubén's
         * «Midnight Sun»: 193 s in Jellyfin, 189,9 s in Apple; only KuGou's version was found).
         * Kalena checks the duration itself afterwards (± 3 s or 3 %).
         */
        internal fun lyricsPlusVariants(title: String, durationMs: Long): List<Pair<String, String?>> {
            val whole = (durationMs / 1000).takeIf { it > 0 }?.toString()
            val exact = (durationMs / 1000.0).takeIf { it > 0 }?.let { String.format(java.util.Locale.ROOT, "%.2f", it) }
            val other = otherApostrophe(title)
            return listOfNotNull(
                title to whole,
                title to null,
                other?.let { it to whole },
                other?.let { it to null },
                (title to exact).takeIf { exact != null },
            ).distinct()
        }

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

        private fun String.withoutExtras(): String =
            replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ").substringBefore(" - ").replace(Regex("""\b(feat|ft)\..*$""", RegexOption.IGNORE_CASE), " ")

        private fun normalized(s: String): String =
            java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("""\p{M}+"""), "")
                .filter { it.isLetterOrDigit() }

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString || it.content != "null" }?.content
        private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
        private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
    }
}
