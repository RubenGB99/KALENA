package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.cache.JsonDiskCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * A picture of Apple Music's: an address with room for the size, its size, and the colours Apple
 * picked for it (background and text, `rrggbb`).
 */
@Serializable
data class AppleArt(
    val template: String,
    val width: Int,
    val height: Int,
    val crop: String = "bb",
    val bgColor: String? = null,
    val textColor: String? = null,
) {
    /** The picture at most [maxWidth] pixels wide, as JPEG ([png] keeps a transparent background). */
    fun url(maxWidth: Int, png: Boolean = false): String {
        val w = minOf(maxWidth, width).coerceAtLeast(1)
        val h = (w.toLong() * height / width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        return template.replace("{w}", w.toString()).replace("{h}", h.toString())
            .replace("{c}", crop).replace("{f}", if (png) "png" else "jpg")
    }
}

/**
 * A moving picture of Apple Music's (the loop some artists have at the top of their page): an HLS
 * stream with no sound, and its [preview] frame, shown while it loads or when it may not move.
 */
@Serializable
data class AppleVideo(
    val url: String, val preview: AppleArt,
    /** An album's: its still cover there. The video of the album with the user's own cover is the right one also when its first picture is another (3.15.0: MAÑANA SERÁ BONITO, Midnights). */
    val cover: AppleArt? = null,
    /** Found on another edition of the album asked for (the one asked for has none). */
    val otherEdition: Boolean = false,
) {
    /** Whether it is the moving version of the user's cover, told by [same] (null: a picture could not be read): by its first picture or by its album's. */
    suspend fun isOf(same: suspend (AppleArt) -> Boolean?): Boolean? {
        val byFirst = same(preview)
        if (byFirst == true) return true
        val byCover = cover?.let { same(it) }
        return if (byCover == true) true else if (byFirst == null || (cover != null && byCover == null)) null else false
    }
}

/** Without Apple's pictures and videos when the artist's photo was changed by hand (Jorge, 10-nov); the logo stays. */
fun ArtistLook.forArtist(artistId: String): ArtistLook =
    if (com.rubengb.kalena.data.edit.CustomArtistPhotos.has(artistId)) copy(photo = null, header = null, wide = null, wideVideo = null, squareVideo = null, keyColor = null) else this

/** How an artist looks in Apple Music: logo, header pictures and colours (null: not in Apple Music). */
@Serializable
data class ArtistLook(
    /** The artist's photo (the square one of its page). */
    val photo: AppleArt? = null,
    val logo: AppleArt? = null,
    /** The square picture of phones (the one Apple fades into the page). */
    val header: AppleArt? = null,
    /** The wide picture of tablets. */
    val wide: AppleArt? = null,
    /** The colour of the artist's buttons. */
    val keyColor: String? = null,
    /** Tablets: the artist's wide moving picture (16:9), when they have one (Rubén, 15-oct). */
    val wideVideo: AppleVideo? = null,
    /** Phones, when asked for («Vídeo del artista en el móvil»): the square one (1:1). */
    val squareVideo: AppleVideo? = null,
    /**
     * Other artists with the very same name in Apple Music (3.5.1): the one taken is the one with
     * the most of the user's albums and songs, but «Revisar la biblioteca» lists these to check.
     */
    val namesakes: Int = 0,
)

/** An album found in Apple Music: its name there and its id. */
@Serializable
data class AlbumMatch(val name: String, val id: String? = null)

/** How an album looks in Apple Music: its cover with Apple's colours. */
@Serializable
data class AlbumLook(val cover: AppleArt? = null)

/**
 * What Apple Music shows at the end of an album (Rubén, 23-oct): the day it came out
 * («2011-01-21T08:00:00Z»), its ℗ line and its record label.
 */
/** A song as Apple Music has it ([AppleLooks.songFacts]): [released] is a date («2025-01-24T08:00:00Z»). */
data class SongFacts(val album: String?, val released: String?, val genre: String?, val durationMs: Long?, val previewUrl: String?, val artworkUrl: String?)

/** An album's songs in Apple Music with their first genre ([AppleLooks.albumTracks]). */
data class AppleAlbumTracks(val genre: String?, val tracks: List<AppleTrack>)
data class AppleTrack(val disc: Int, val number: Int, val name: String, val genre: String?)

@Serializable
data class AlbumFooter(val releaseDate: String? = null, val copyright: String? = null, val label: String? = null)

@Serializable
private data class Kept<T>(val look: T?, val at: Long)

/**
 * The artist and album pages as Apple Music shows them (2.17.0, Rubén): the artist's logo, the
 * header picture that fades into the page and the colours of each artist and album. Read from
 * Apple Music's public web pages (found with Apple's public search); only names are sent. Kept
 * on the device for 30 days (7 when Apple Music did not have it).
 */
class AppleLooks(client: OkHttpClient, private val json: Json, private val store: JsonDiskCache?) {

    private val client = client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
    // One question at a time per artist or album, four to Apple at once (3.1.2: artists' cards
    // ask for their photo too, Rubén 10-nov; one lock for all held a grid of them in a queue).
    private val locks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    private val network = kotlinx.coroutines.sync.Semaphore(4)
    private val memory: MutableMap<String, Any?> = java.util.Collections.synchronizedMap(HashMap())

    /** Apple Music's country: the device's, or the US one. */
    private val country: String = Locale.getDefault().country.lowercase().takeIf { it.length == 2 } ?: "us"

    /**
     * [name] in Apple Music: an artist with that name and, when [albums] or [songs] (the names of
     * its albums and songs in Jellyfin) are known, one of them among its albums or songs there, so
     * another artist with the same name is not taken. An artist with no albums of its own (only
     * sung with others, 2.17.4) whose songs Apple lists under someone else is taken when Apple
     * has just one artist with exactly that name and the name is not a short, common one.
     */
    suspend fun artist(
        key: String,
        name: String,
        albums: List<String> = emptyList(),
        maxAgeMs: Long = FOUND_KEEP_MS,
        songs: List<String> = emptyList(),
    ): ArtistLook? = if (com.rubengb.kalena.data.edit.NoApplePictures.has(key)) null else cached("artist$MATCHING.$FIELDS:$key", ArtistLook.serializer(), maxAgeMs) {
        val candidates = searchAll(name, "musicArtist").filter { same(it.str("artistName"), name) }
        val verify = albums.isNotEmpty() || songs.isNotEmpty()
        // Several with that name (3.5.1, Jorge, 24-nov: Omega, the merengue singer, got the photo of
        // Omega, a Hungarian rock band, which shared one album name): the one with the most of the
        // user's albums and songs, not the first one with any.
        // Without albums or songs to tell them apart, none of several namesakes is taken (it would
        // be the first, any of them).
        if (!verify && candidates.distinctBy { it.str("artistId") }.size > 1) return@cached null
        val id = (if (verify && candidates.size > 1) {
            bestOf(candidates.distinctBy { it.str("artistId") }, albums, songs)
                // 3.6.6, Justice (22 artists of that name in Apple; in Jorge's library only one song
                // sung with others): the songs of the real one did not come among the 200 Apple
                // lists for it. The song searched with the name says whose it is.
                ?: bySongSearch(candidates, name, songs)
        } else candidates.firstOrNull { c ->
            !verify || sharesAnAlbum(c.str("artistId"), albums) || sharesASong(c.str("artistId"), songs)
        } ?: candidates.takeIf { verify }?.let { bySongSearch(it, name, songs) })?.str("artistId")
            ?: candidates.singleOrNull()?.takeIf { albums.isEmpty() && uniqueEnough(name) }?.str("artistId")
            ?: return@cached null
        val header = headerItem("artist/$id", "artistDetailHeader") ?: return@cached null
        ArtistLook(
            photo = header.art("artwork"),
            logo = header.art("artistLogo"),
            header = header.art("colorBackdropArtwork") ?: header.art("artwork"),
            wide = header.art("wideArtwork"),
            keyColor = header.str("keyColor"),
            wideVideo = header.video("wideVideoArtwork", "motionArtistWide16x9", "motionArtistFullscreen16x9"),
            squareVideo = header.video("videoArtwork", "motionArtistSquare1x1"),
            namesakes = (candidates.mapNotNull { it.str("artistId") }.distinct().size - 1).coerceAtLeast(0),
        )
    }

    /**
     * What is known of the artist kept under [key] (by [artist]'s page or an earlier question),
     * without asking Apple: null when nothing fresh is kept; [Known.look] null when Apple Music
     * does not have them.
     */
    suspend fun knownArtist(key: String): Known? {
        // Its Apple pictures taken away (3.6.9): known to have none.
        if (com.rubengb.kalena.data.edit.NoApplePictures.has(key)) return Known(null)
        val k = "artist$MATCHING.$FIELDS:$key"
        return locks.getOrPut(k) { Mutex() }.withLock {
            val kept = store?.get(k, Kept.serializer(ArtistLook.serializer()))
            val now = System.currentTimeMillis()
            val fresh = kept != null && now - kept.at < if (kept.look != null) FOUND_KEEP_MS else MISSING_KEEP_MS
            when {
                memory.containsKey(k) && (fresh || kept == null) -> Known(memory[k] as ArtistLook?)
                kept != null && fresh -> Known(kept.look)
                else -> null
            }
        }
    }

    data class Known(val look: ArtistLook?)

    /**
     * What is already in memory of the artist kept under [key], at once (no disk, no Apple): so a
     * page opened again knows from its first frame that a wide picture or a video is coming
     * (Rubén, 19-nov: the usual photo showed about 2 seconds and then the wide one, all at once).
     */
    fun peekArtist(key: String): ArtistLook? = if (com.rubengb.kalena.data.edit.NoApplePictures.has(key)) null else memory["artist$MATCHING.$FIELDS:$key"] as? ArtistLook

    /**
     * The album's moving cover in Apple Music (Jorge, 12-nov), when it has one: the square HLS
     * video of its page's header. Null: not in Apple Music, or no moving cover.
     */
    suspend fun albumVideo(
        key: String,
        title: String,
        artist: String,
        /** Told when Apple could not be asked (3.6.0: not «no moving cover» for a month). */
        failed: (() -> Unit)? = null,
    ): AppleVideo? = cached("albumvideo4:$key", AppleVideo.serializer(), failed = failed) {
        // The same edition first: «Short n' Sweet (Deluxe)» took the first «Short n' Sweet», the
        // normal one, and its moving cover, another picture (Rubén, 13-nov). Whether it is the
        // same picture is still looked at before showing it (AppleMotionCover, CoverMatch).
        // (3: found by [findAlbum]; what the old search did not find is looked for again now.)
        val album = findAlbum(title, artist) ?: return@cached null
        val id = album.str("collectionId") ?: return@cached null
        videoOf(id)?.let { return@cached it }
        // (4, 3.15.0: Apple has the same album several times, with its very same name, and only some
        // move: So Close To What, C,XOXO, GUTS (spilled)…, measured 25-dic: 11 of 79. Its other
        // editions, the ones of the same name first, among all the artist's: a question per artist, as
        // the search's ten often leave out the one that moves.)
        album.str("artistId")?.let { albumsOf(it) }
        for (other in editions(title, artist).mapNotNull { it.str("collectionId") }.filter { it != id }.distinct().take(OTHER_EDITIONS))
            videoOf(other)?.let { return@cached it.copy(otherEdition = true) }
        null
    }

    private suspend fun videoOf(id: String): AppleVideo? {
        val header = headerItem("album/$id", "containerDetailHeaderLockup") ?: return null
        return header.video("videoArtwork", "motionDetailSquare", "motionSquareVideo1x1", "motionDetailTall", "motionTallVideo3x4")?.copy(cover = header.art("artwork"))
    }

    /** Every album seen while looking for [title] that is it or an edition of it, the ones with exactly its name first. */
    private fun editions(title: String, artist: String): List<JsonObject> = synchronized(answers) { answers.values.toList() }.flatten()
        .filter { it.str("wrapperType") == "collection" && same(it.str("artistName"), artist, loose = true) && same(it.str("collectionName")?.withoutExtras(), title.withoutExtras()) }
        .distinctBy { it.str("collectionId") }.sortedBy { if (same(it.str("collectionName"), title)) 0 else 1 }

    /**
     * The album as Apple Music has it, for «Revisar la biblioteca» (Rubén, 13-nov, 22:21: «quiero
     * que lo mires todo»): its name there, or null when it is not found.
     */
    suspend fun albumMatch(
        key: String,
        title: String,
        artist: String,
        failed: (() -> Unit)? = null,
    ): AlbumMatch? = cached("albummatch:$key", AlbumMatch.serializer(), failed = failed) {
        val found = findAlbum(title, artist) ?: return@cached null
        AlbumMatch(name = found.str("collectionName") ?: title, id = found.str("collectionId"))
    }

    suspend fun album(key: String, title: String, artist: String): AlbumLook? = cached("album:$key", AlbumLook.serializer()) {
        val id = findAlbum(title, artist)?.str("collectionId") ?: return@cached null
        val header = headerItem("album/$id", "containerDetailHeaderLockup") ?: return@cached null
        AlbumLook(cover = header.art("artwork"))
    }

    /**
     * The end of the album's page in Apple Music ([AlbumFooter]): the date and ℗ from Apple's
     * public search, the label from the album's page. Null: not in Apple Music.
     */
    suspend fun albumFooter(key: String, title: String, artist: String): AlbumFooter? = cached("albumfooter:$key", AlbumFooter.serializer()) {
        val found = findAlbum(title, artist) ?: return@cached null
        val label = runCatching {
            found.str("collectionId")?.let { id -> footerLabel(headerItem("album/$id", "containerDetailTracklistFooterLockup")) }
        }.getOrNull()
        AlbumFooter(releaseDate = found.str("releaseDate"), copyright = found.str("copyright"), label = label)
    }

    /**
     * The songs of the album [title] by [artist] as Apple Music has them, each with its first
     * genre (3.12.0, Rubén, 22-dic: «el primer género que asigne Apple Music a cada canción»; the
     * files' genres are often wrong). Null: the album is not in Apple Music. Throws when Apple could
     * not be asked (no connection, too many questions): that is not «not found».
     */
    suspend fun albumTracks(title: String, artist: String): AppleAlbumTracks? = withContext(Background) {
        val found = findAlbum(title, artist) ?: return@withContext null
        val id = found.str("collectionId") ?: return@withContext null
        val tracks = tracksOf(listOf(id))[id].orEmpty()
        // An album Apple has, with no songs: Apple did not really answer (too many questions). Not «found».
        if (tracks.isEmpty()) throw java.io.IOException("Apple: album without songs")
        AppleAlbumTracks(found.str("primaryGenreName"), tracks)
    }

    /**
     * [albumTracks] for the albums of several artists at once (3.12.5; artist → titles): a question per
     * artist for its number at Apple, one for the albums of all of them, and one for the songs of every
     * twenty albums (measured 23-dic: the limit of 200 is per artist and per album: 24 albums, 491 songs).
     * Before, two to six questions per album: 500 albums were hours. Searching albums by the
     * artist's name does not do: Apple fills the 200 with others' versions (MOTOMAMI was not there).
     *
     * In the answer: the album's songs, or null when the artist is at Apple and has no such album.
     * Not in the answer: not known (the artist was not found, or Apple brought no songs): to be asked
     * for alone. Throws when Apple could not be asked.
     */
    suspend fun artistsAlbumTracks(wanted: Map<String, List<String>>): Map<Pair<String, String>, AppleAlbumTracks?> = withContext(Background) {
        val ids = LinkedHashMap<String, List<String>>()
        // More namesakes or albums than were brought: an album not among them may still be at Apple.
        val partly = HashSet<String>()
        for (artist in wanted.keys.filter { it.isNotBlank() }) {
            val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", artist).addQueryParameter("entity", "musicArtist")
                .addQueryParameter("limit", "10").addQueryParameter("country", country)
                .build()
            // Namesakes too (three at most): which one is it is told by its albums.
            val theirs = getPatiently(url.toString())?.let(::results).orEmpty().filter { same(it.str("artistName"), artist) }.mapNotNull { it.str("artistId") }.distinct()
            if (theirs.size > 3) partly += artist
            if (theirs.isNotEmpty()) ids[artist] = theirs.take(3)
        }
        if (ids.isEmpty()) return@withContext emptyMap()
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", ids.values.flatten().distinct().joinToString(",")).addQueryParameter("entity", "album")
            .addQueryParameter("limit", "200").addQueryParameter("country", country)
            .build()
        val albums = getPatiently(url.toString())?.let(::results).orEmpty().filter { it.str("wrapperType") == "collection" }
        // An artist with no album at all: Apple did not really answer.
        if (albums.isEmpty()) throw java.io.IOException("Apple: artists without albums")
        val out = HashMap<Pair<String, String>, AppleAlbumTracks?>()
        val chosen = LinkedHashMap<Pair<String, String>, JsonObject>()
        for ((artist, theirIds) in ids) {
            val theirs = albums.filter { it.str("artistId") in theirIds || same(it.str("artistName"), artist, loose = true) }
            if (theirs.isEmpty()) continue
            if (theirIds.any { id -> albums.count { it.str("artistId") == id } >= 199 }) partly += artist
            wanted[artist].orEmpty().forEach { t ->
                val album = pickAlbum(theirs, t, artist)
                if (album != null) chosen[artist to t] = album else if (artist !in partly) out[artist to t] = null
            }
        }
        chosen.entries.chunked(ALBUMS_PER_QUESTION).forEach { part ->
            val songs = tracksOf(part.mapNotNull { it.value.str("collectionId") }.distinct(), patient = true)
            part.forEach { (which, album) -> songs[album.str("collectionId")]?.let { out[which] = AppleAlbumTracks(album.str("primaryGenreName"), it) } }
        }
        out
    }

    /**
     * What Apple Music says of the song [title] by [artist] (3.13.5, an identified song's window):
     * one question. The one on [album] when it is among them. Null: it does not have it. Throws
     * when Apple could not be asked.
     */
    suspend fun songFacts(title: String, artist: String, album: String?): SongFacts? {
        val wanted = com.rubengb.kalena.data.recognition.RecognizedSong(title, artist)
        val songs = searchAll("$title $artist", "song", 25).filter {
            it.str("kind") == "song" && com.rubengb.kalena.data.recognition.SpotifyLinks.sameTitleAndArtist(wanted, it.str("trackName").orEmpty(), it.str("artistName").orEmpty())
        }
        val s = songs.firstOrNull { album != null && same(it.str("collectionName"), album) } ?: songs.firstOrNull() ?: return null
        return SongFacts(
            // («- Single» is Apple's way of saying that it has no album.)
            s.str("collectionName")?.removeSuffix(" - Single")?.removeSuffix(" - EP"), s.str("releaseDate"), s.str("primaryGenreName"),
            s.str("trackTimeMillis")?.toLongOrNull(), s.str("previewUrl")?.takeIf { it.startsWith("https://") }, s.str("artworkUrl100")?.takeIf { it.startsWith("https://") },
        )
    }

    private fun results(body: String): List<JsonObject> =
        (json.parseToJsonElement(body).jsonObject["results"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    /** The songs of the albums [ids] (Apple's), by album: one question. */
    private suspend fun tracksOf(ids: List<String>, patient: Boolean = false): Map<String, List<AppleTrack>> {
        if (ids.isEmpty()) return emptyMap()
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", ids.joinToString(",")).addQueryParameter("entity", "song")
            .addQueryParameter("limit", "200").addQueryParameter("country", country)
            .build()
        return (if (patient) getPatiently(url.toString()) else get(url.toString()))?.let(::results).orEmpty()
            // Songs only (Apple lists the album's music videos as tracks too).
            .filter { it.str("wrapperType") == "track" && it.str("kind") == "song" }
            .groupBy({ it.str("collectionId").orEmpty() }, { t ->
                AppleTrack(
                    disc = t.str("discNumber")?.toIntOrNull() ?: 1, number = t.str("trackNumber")?.toIntOrNull() ?: 0,
                    name = t.str("trackName").orEmpty(), genre = t.str("primaryGenreName"),
                )
            })
    }

    /**
     * Apple's public search answers «too many» after some twenty questions a minute (measured
     * 22-dic). Every question is counted ([asked], the last minute's); one asked for something
     * in the background ([Background], the genres of 3.12.0) waits while the minute has [BACKGROUND_SHARE]
     * already, so what is being looked at (moving covers, logos…) keeps the rest.
     */
    private val asked = java.util.ArrayDeque<Long>()

    /** Between two questions of the background (shorter in the tests). */
    internal var backgroundGapMs = 6_000L

    /** When Apple's search was asked (not its pages, which it does not count). */
    private val questions = java.util.ArrayDeque<Long>()

    /** Three questions to the search every four seconds at most: the fourth is refused (403). */
    private suspend fun paceSearch() {
        val span = backgroundGapMs * 2 / 3
        while (true) {
            val wait = synchronized(questions) {
                val now = System.nanoTime() / 1_000_000L
                while (questions.isNotEmpty() && now - questions.first() >= span) questions.removeFirst()
                if (questions.size < 3) { questions.addLast(now); 0L } else span - (now - questions.first())
            }
            if (wait <= 0L) return
            kotlinx.coroutines.delay(wait)
        }
    }

    private suspend fun pace() {
        val background = kotlin.coroutines.coroutineContext[Background.Key] != null
        while (true) {
            val wait = synchronized(asked) {
                // Not the clock of the phone: set back an hour, it would wait that hour.
                val now = System.nanoTime() / 1_000_000L
                while (asked.isNotEmpty() && now - asked.first() > 60_000L) asked.removeFirst()
                // In the background, one every six seconds and never in a burst: Apple refuses (403) the
                // fourth in three seconds, long before twenty a minute (measured 23-dic).
                val since = asked.lastOrNull()?.let { now - it } ?: Long.MAX_VALUE
                when {
                    !background -> { asked.addLast(now); 0L }
                    since < backgroundGapMs -> backgroundGapMs - since
                    asked.size >= BACKGROUND_SHARE -> 60_000L - (now - asked.first()) + 250L
                    else -> { asked.addLast(now); 0L }
                }
            }
            if (wait <= 0L) return
            kotlinx.coroutines.delay(wait)
        }
    }

    /** Marks the questions to Apple asked in the background ([pace]). */
    object Background : kotlin.coroutines.AbstractCoroutineContextElement(Key) {
        object Key : kotlin.coroutines.CoroutineContext.Key<Background>
    }

    // ------------------------------------------------------------------------------ Cache

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> cached(
        key: String,
        serializer: kotlinx.serialization.KSerializer<T>,
        maxAgeMs: Long = FOUND_KEEP_MS,
        /** Told when Apple could not be asked (no connection, too many questions): not «not found». */
        failed: (() -> Unit)? = null,
        load: suspend () -> T?,
    ): T? = locks.getOrPut(key) { Mutex() }.withLock {
        val kept = store?.get(key, Kept.serializer(serializer))
        val now = System.currentTimeMillis()
        val fresh = kept != null && now - kept.at < if (kept.look != null) maxAgeMs else MISSING_KEEP_MS
        if (memory.containsKey(key) && (fresh || kept == null)) return@withLock memory[key] as T?
        if (kept != null && fresh) {
            memory[key] = kept.look
            return@withLock kept.look
        }
        val loaded = try {
            network.withPermit { load() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // No connection, or Apple changed its pages: what was known before (if anything).
            if (kept == null) failed?.invoke()
            return@withLock kept?.look
        }
        memory[key] = loaded
        store?.put(key, Kept.serializer(serializer), Kept(loaded, now))
        loaded
    }

    // ------------------------------------------------------------------------------ Apple

    /**
     * The album [title] by [artist] in Apple Music (Rubén, 13-nov, 20:53: «hay portadas animadas
     * que no salen automáticamente, yo creo que eso no busca del todo bien»). Apple's search by
     * «artist title» gives its ten best guesses, and with artists of many songs the album was often
     * not among them: of 40 albums tried (13-nov, Spain), 15 were not found (MOTOMAMI, Un verano sin
     * ti, MAYHEM, BRAT, Short n' Sweet (Deluxe)…) and one was taken for its single. So, when that
     * search does not give it with exactly its name: among all the albums of the artist (by its
     * id in Apple); then the search's nearest (same name without what is between brackets); then
     * a search by the title alone. With this, the 40 were found.
     */
    private suspend fun findAlbum(title: String, artist: String): JsonObject? {
        // Once per album while the app is open (independent review, 15-nov): the moving cover, the
        // footer, the page's cover and «Revisar la biblioteca» each asked again, up to five
        // questions each, and Apple's public search answers «too many» after some twenty a
        // minute. Only what was answered is kept: a failure is asked again next time.
        val k = "findalbum:${artist.lowercase()}|${title.lowercase()}"
        return locks.getOrPut(k) { Mutex() }.withLock {
            (memory[k] as? FoundAlbum)?.let { return@withLock it.album }
            searchAlbum(title, artist).also { memory[k] = FoundAlbum(it) }
        }
    }

    private class FoundAlbum(val album: JsonObject?)

    private suspend fun searchAlbum(title: String, artist: String): JsonObject? {
        // No artist in Jellyfin: nothing to tell the album from others of the same name.
        if (artist.isBlank()) return null
        val found = searchAll("$artist $title", "album")
        val near = pickAlbum(found, title, artist)
        if (near != null && same(near.str("collectionName"), title)) return near
        for (id in artistIds(artist, found)) {
            val theirs = albumsOf(id)
            val mine = pickAlbum(theirs, title, artist) ?: continue
            if (same(mine.str("collectionName"), title) || near == null) return mine
        }
        return near ?: pickAlbum(searchAll(title, "album", limit = 50), title, artist)
    }

    /** Apple's ids of the artist named exactly [artist]: from [found], then Apple's artists (two at most). */
    private suspend fun artistIds(artist: String, found: List<JsonObject>): List<String> {
        val ids = LinkedHashSet<String>()
        found.filter { same(it.str("artistName"), artist) }.mapNotNullTo(ids) { it.str("artistId") }
        if (ids.size < 2) searchAll(artist, "musicArtist").filter { same(it.str("artistName"), artist) }.mapNotNullTo(ids) { it.str("artistId") }
        return ids.take(2)
    }

    /** The albums of Apple's artist [id] (up to 200). */
    private suspend fun albumsOf(id: String): List<JsonObject> {
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", id).addQueryParameter("entity", "album")
            .addQueryParameter("limit", "200").addQueryParameter("country", country)
            .build()
        return answered(url.toString()).filter { it.str("wrapperType") == "collection" }
    }

    private suspend fun searchAll(term: String, entity: String, limit: Int = 10): List<JsonObject> {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term).addQueryParameter("entity", entity)
            .addQueryParameter("limit", limit.toString()).addQueryParameter("country", country)
            .build()
        return answered(url.toString())
    }

    /**
     * What Apple's search answered lately, by question (3.15.0). It refuses the fourth in a few
     * seconds, and an album hard to find takes up to five: refused half way, the next try started
     * again from the first and was refused again, so its cover never moved. Now it goes on from where
     * it was; and the list of an artist's albums does for all of them.
     */
    private val answers = object : LinkedHashMap<String, List<JsonObject>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<JsonObject>>) = size > 24
    }

    private suspend fun answered(url: String): List<JsonObject> {
        synchronized(answers) { answers[url] }?.let { return it }
        val found = get(url)?.let(::results) ?: return emptyList()
        synchronized(answers) { answers[url] = found }
        return found
    }

    /**
     * Among namesakes, the one sharing the most of [albums] (one question each); only on a tie
     * (or none sharing any) the songs too, for those tied. Null when none shares anything.
     */
    private suspend fun bestOf(candidates: List<JsonObject>, albums: List<String>, songs: List<String>): JsonObject? {
        fun counted(by: List<Pair<JsonObject, Int>>): List<JsonObject>? {
            val top = by.maxOfOrNull { it.second } ?: return null
            return if (top > 0) by.filter { it.second == top }.map { it.first } else null
        }
        val byAlbums = if (albums.isEmpty()) emptyList() else candidates.map { c -> c to sharedNames(c.str("artistId"), "album", "collectionName", albums) }
        val tied = counted(byAlbums)
        if (tied != null && tied.size == 1) return tied.single()
        if (songs.isEmpty()) return tied?.firstOrNull()
        val bySongs = (tied ?: candidates).map { c -> c to sharedNames(c.str("artistId"), "song", "trackName", songs) }
        return counted(bySongs)?.firstOrNull() ?: tied?.firstOrNull()
    }

    /**
     * The one of [candidates] that sings one of [songs] (the first three), searched as «song name»
     * in Apple Music: the artist of a result with that song's name and [name] among its artists.
     */
    private suspend fun bySongSearch(candidates: List<JsonObject>, name: String, songs: List<String>): JsonObject? {
        val ids = candidates.mapNotNull { it.str("artistId") }.toSet()
        for (song in songs.distinct().take(3)) {
            val found = searchAll("${song.withoutExtras()} $name", "song", 25)
            val id = found.firstOrNull { r ->
                r.str("artistId") in ids && same(r.str("trackName")?.withoutExtras(), song.withoutExtras())
            }?.str("artistId") ?: continue
            return candidates.first { it.str("artistId") == id }
        }
        return null
    }

    /** How many of [mine] are among the [entity] names of the artist [appleId] in Apple Music. */
    private suspend fun sharedNames(appleId: String?, entity: String, field: String, mine: List<String>): Int {
        if (appleId == null || mine.isEmpty()) return 0
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", appleId).addQueryParameter("entity", entity)
            .addQueryParameter("limit", "200").addQueryParameter("country", country)
            .build()
        val body = get(url.toString()) ?: return 0
        val theirs = (json.parseToJsonElement(body).jsonObject["results"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str(field)?.withoutExtras() }
        return mine.count { m -> theirs.any { same(it, m.withoutExtras(), loose = true) } }
    }

    /** Whether one of [songs] is among the Apple Music songs of the artist [appleId]. */
    private suspend fun sharesASong(appleId: String?, songs: List<String>): Boolean {
        if (appleId == null || songs.isEmpty()) return false
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", appleId).addQueryParameter("entity", "song")
            .addQueryParameter("limit", "200").addQueryParameter("country", country)
            .build()
        val body = get(url.toString()) ?: return false
        val theirs = (json.parseToJsonElement(body).jsonObject["results"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("trackName")?.withoutExtras() }
        return songs.any { mine -> theirs.any { same(it, mine.withoutExtras(), loose = true) } }
    }

    /** Whether one of [albums] is among the Apple Music albums of the artist [appleId]. */
    private suspend fun sharesAnAlbum(appleId: String?, albums: List<String>): Boolean {
        if (appleId == null || albums.isEmpty()) return false
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", appleId).addQueryParameter("entity", "album")
            .addQueryParameter("limit", "200").addQueryParameter("country", country)
            .build()
        val body = get(url.toString()) ?: return false
        val theirs = (json.parseToJsonElement(body).jsonObject["results"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("collectionName")?.withoutExtras() }
        return albums.any { mine -> theirs.any { same(it, mine.withoutExtras(), loose = true) } }
    }

    /** The header of an Apple Music page (`artist/123`, `album/456`), from the data the page carries. */
    private suspend fun headerItem(path: String, kind: String): JsonObject? {
        val html = get("https://music.apple.com/$country/$path") ?: return null
        return headerFrom(html, kind, json)
    }

    /**
     * [get] for the background: refused (too many questions, no connection), the same one is asked
     * again after a rest, so what a round had already found is not lost; after the third, it fails.
     */
    private suspend fun getPatiently(url: String): String? {
        repeat(2) { n ->
            try { return get(url) } catch (e: CancellationException) { throw e } catch (_: java.io.IOException) {
                kotlinx.coroutines.delay(backgroundGapMs * 5 * (n + 1))
            }
        }
        return get(url)
    }

    private suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        pace()
        if (url.startsWith("https://itunes.apple.com/")) paceSearch()
        val request = Request.Builder().url(url).header("User-Agent", BROWSER).build()
        client.newCall(request).execute().use { r ->
            when {
                // An empty answer is Apple's «too many questions», never «nothing found».
                r.isSuccessful -> r.body?.string()?.takeIf { it.isNotBlank() } ?: throw java.io.IOException("Apple: empty answer")
                r.code == 404 -> null
                else -> throw java.io.IOException("HTTP ${r.code}")
            }
        }
    }

    companion object {
        const val FOUND_KEEP_MS = 30L * 24 * 3_600_000
        /** Of the some twenty questions a minute Apple allows, those the background may take. */
        const val BACKGROUND_SHARE = 10
        /** Albums whose songs are asked for together ([artistsAlbumTracks]). */
        const val ALBUMS_PER_QUESTION = 20
        /** Other editions of an album whose page is looked at for its moving cover. */
        private const val OTHER_EDITIONS = 3
        /** «Mantener al día con Apple Music»: what Apple has is looked at again after a week. */
        const val WEEK_MS = 7L * 24 * 3_600_000
        /** Not in Apple Music: looked for again after two days (an artist can arrive, or the match improve). */
        private const val MISSING_KEEP_MS = 2L * 24 * 3_600_000
        /**
         * How artists are recognised, in the keys of what is kept: when it changes, what an older
         * way did not find is looked for again (2.17.5: artists who only sing on others' songs,
         * Rubén: «Young Thug sí tiene imagen y logo en Apple Music y no carga»; 3, 3.5.1: among
         * namesakes the one sharing the most, Omega).
         */
        private const val MATCHING = 3
        /** What is read of an artist, in the keys of what is kept: 2 added the moving picture (2.31.2). */
        private const val FIELDS = 2
        private const val BROWSER = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
        private val DATA = Regex("""<script[^>]*id="serialized-server-data"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)

        /** The header item of the page's data (the section of [kind]). */
        internal fun headerFrom(html: String, kind: String, json: Json): JsonObject? {
            val raw = DATA.find(html)?.groupValues?.get(1) ?: return null
            val root = json.parseToJsonElement(raw)
            val pages = (root as? JsonObject)?.get("data") as? JsonArray ?: (root as? JsonArray) ?: return null
            for (page in pages) {
                val sections = ((page as? JsonObject)?.get("data") as? JsonObject)?.get("sections") as? JsonArray ?: continue
                val section = sections.mapNotNull { it as? JsonObject }.firstOrNull { it.str("itemKind") == kind } ?: continue
                return (section["items"] as? JsonArray)?.firstOrNull() as? JsonObject
            }
            return null
        }

        /** The record label in the footer of an album's page (`linkSection.link.title`). */
        internal fun footerLabel(footer: JsonObject?): String? =
            ((footer?.get("linkSection") as? JsonObject)?.get("link") as? JsonObject)?.str("title")?.takeIf { it.isNotBlank() }

        /** An Apple picture in the header (`{dictionary: {url, width, height, bgColor…}, cropStyle}`). */
        internal fun JsonObject.art(key: String): AppleArt? {
            val obj = this[key] as? JsonObject ?: return null
            val d = obj["dictionary"] as? JsonObject ?: return null
            val url = d.str("url") ?: return null
            return AppleArt(
                template = url,
                width = (d["width"] as? JsonPrimitive)?.intOrNull ?: return null,
                height = (d["height"] as? JsonPrimitive)?.intOrNull ?: return null,
                crop = obj.str("cropStyle") ?: "bb",
                bgColor = d.str("bgColor"),
                textColor = d.str("textColor1"),
            )
        }

        /**
         * An Apple moving picture in the header (`{dictionary: {<kind>: {previewFrame, video}}}`),
         * the first of [kinds] it has; only a secure (https) HLS address.
         */
        internal fun JsonObject.video(key: String, vararg kinds: String): AppleVideo? {
            val d = (this[key] as? JsonObject)?.get("dictionary") as? JsonObject ?: return null
            for (kind in kinds) {
                val v = d[kind] as? JsonObject ?: continue
                val url = v.str("video")?.takeIf { it.startsWith("https://") && it.substringBefore('?').endsWith(".m3u8") } ?: continue
                val frame = v["previewFrame"] as? JsonObject ?: continue
                val preview = JsonObject(mapOf("p" to JsonObject(mapOf("dictionary" to frame)))).art("p") ?: continue
                return AppleVideo(url, preview)
            }
            return null
        }

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        /** The same name, without accents, symbols or case; [loose]: one contains the other («Adele» in «Adele & …»). */
        /**
         * The album [title] by [artist] among Apple's [found]: the same edition first (with its
         * «(Deluxe)»…), else one with the same title without what is between brackets.
         */
        internal fun pickAlbum(found: List<JsonObject>, title: String, artist: String): JsonObject? {
            val theArtist = found.filter { same(it.str("artistName"), artist, loose = true) }
            return theArtist.firstOrNull { same(it.str("collectionName"), title) }
                ?: theArtist.firstOrNull { same(it.str("collectionName")?.withoutExtras(), title.withoutExtras()) }
        }

        internal fun same(found: String?, wanted: String, loose: Boolean = false): Boolean {
            if (found == null) return false
            val a = normalized(found)
            val b = normalized(wanted)
            if (a.isEmpty() || b.isEmpty()) return false
            // Containment only with names long enough not to match by chance («1» in «21»).
            return a == b || (loose && minOf(a.length, b.length) >= 4 && (a.contains(b) || b.contains(a)))
        }

        /** A name unlikely to be shared by chance: at least 6 letters or digits, or two words. */
        internal fun uniqueEnough(name: String): Boolean =
            normalized(name).length >= 6 || name.trim().split(Regex("\\s+")).size >= 2

        private fun String.withoutExtras(): String =
            replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ").substringBefore(" - ")

        private fun normalized(s: String): String =
            java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("""\p{M}+"""), "")
                .filter { it.isLetterOrDigit() }
    }
}
