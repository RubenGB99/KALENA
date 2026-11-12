package com.rubengb.kalena.data.repository

import android.util.LruCache
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.util.concurrent.ConcurrentHashMap

/** The versions of a song's lyrics to pick from, the one [shown] now and whether it was picked by hand. */
data class LyricsVersions(val all: List<Lyrics>, val shown: Lyrics?, val chosen: Boolean)

/**
 * Lyrics found on the internet for a song (null: none), when they were looked for, and how
 * finely timed they were saved in Jellyfin (null: not saved), so they are saved only once.
 */
@Serializable
data class OnlineEntry(
    val lyrics: Lyrics?,
    val at: Long,
    val savedLevel: Int? = null,
    /** How Kalena read the answer ([LyricsRepository.ONLINE_FORMAT]): older ones are looked for again. */
    val format: Int = 1,
)

sealed interface LyricsResult {
    data class Found(val lyrics: Lyrics) : LyricsResult
    data object NotFound : LyricsResult
    data class Error(val error: AppError) : LyricsResult
}

/**
 * Lyrics come from Jellyfin (`GET /Audio/{id}/Lyrics`: embedded tags, .lrc/.txt sidecar files or
 * server lyric plugins). Since 2.16.0 better ones are also looked for on the internet
 * ([OnlineLyrics]: by syllables, word by word, by line) and, when Jellyfin's are worse, saved
 * there. The internet services never receive the Jellyfin address or token.
 */
class LyricsRepository(
    private val api: JellyfinApi,
    externalClient: OkHttpClient,
    json: Json,
    private val settings: SettingsRepository,
    /** Lyrics already loaded, kept for offline use (limited; cleared from Settings → Letras). */
    private val cacheStore: JsonDiskCache? = null,
    /** Lyrics of downloaded songs: kept until the download is removed. */
    private val offlineStore: JsonDiskCache? = null,
    /** What the internet gave for each song (kept so it is not asked again, and for offline use). */
    private val onlineStore: JsonDiskCache? = null,
    private val session: com.rubengb.kalena.data.session.SessionManager? = null,
    /** Where lyrics are saved in Jellyfin (it outlives the screen that found them). */
    private val scope: CoroutineScope? = null,
) {
    private val online = OnlineLyrics(externalClient, json)
    private val onlineMemory = LruCache<String, OnlineEntry>(60)
    private val onlineLock = Mutex()

    /** How finely Jellyfin has each song's lyrics timed ([Lyrics.level]; -1 none), as last asked. */
    private val serverLevels = ConcurrentHashMap<String, Int>()

    /** Whether this user may change lyrics in Jellyfin (user id → answer), asked once. */
    @Volatile private var lyricsPermission: Pair<String, Boolean>? = null

    /** What was shown recently, with when it was read (checked with Jellyfin again after [FRESH_MS]). */
    private class Entry(val result: LyricsResult, val at: Long)

    private val memory = LruCache<String, Entry>(40)

    /** Songs whose lyrics were already checked with Jellyfin in this session (see [prefetch]). */
    private val checked = java.util.Collections.synchronizedSet(HashSet<String>())

    private val cacheEnabled: Boolean get() = settings.current.lyricsCacheEnabled

    private fun recent(songId: String): LyricsResult? =
        memory.get(songId)?.takeIf { System.currentTimeMillis() - it.at < FRESH_MS }?.result

    /**
     * The lyrics of [song] already on this device (null: none), without asking anyone: shown at
     * once while [lyricsFor] checks them with Jellyfin.
     */
    suspend fun onDevice(song: Song): Lyrics? {
        (memory.get(song.id)?.result as? LyricsResult.Found)?.lyrics?.let { return it.cleaned() }
        val online = if (settings.current.onlineLyrics) onlineStored(song.id)?.lyrics else null
        val stored = stored(song.id)
        // Edited by hand: never the internet's for a moment first (Rubén, 20-oct).
        val pick = if (stored?.edited == true && online?.edited != true) stored else online ?: stored
        return pick?.cleaned()
    }

    /**
     * The lyrics of [song] as Jellyfin has them now, so a lyric edited on another device shows here
     * too (lyrics saved on the device were shown as they were, without asking again). Without
     * connection, the copy on the device. Better ones from the internet: [better].
     */
    suspend fun lyricsFor(song: Song): LyricsResult {
        // A radio station has no lyrics (and Jellyfin knows nothing about it).
        if (com.rubengb.kalena.data.radio.Radio.isRadio(song.id)) return LyricsResult.NotFound
        recent(song.id)?.let { return it }
        val stored = stored(song.id)
        checked += song.id
        val server = fromJellyfin(song)
        if (server !is LyricsResult.Error) serverLevels[song.id] = (server as? LyricsResult.Found)?.lyrics?.level ?: -1
        // Just edited here and Jellyfin still has the old ones (it can take a moment): the edited.
        val mine = onlineStored(song.id)?.takeIf { it.lyrics?.edited == true && System.currentTimeMillis() - it.at < EDIT_SETTLE_MS }?.lyrics
        val result = when (server) {
            is LyricsResult.Found -> if (mine != null && !server.lyrics.edited) LyricsResult.Found(mine.cleaned()) else server
            // No connection (or the server failed): what is on the device.
            is LyricsResult.Error -> stored?.let { LyricsResult.Found(it.cleaned()) } ?: server
            LyricsResult.NotFound -> when {
                // Found in LRCLIB by an older Kalena: kept.
                stored != null && stored.source != JELLYFIN -> LyricsResult.Found(stored.cleaned())
                else -> LyricsResult.NotFound
            }
        }
        if (result !is LyricsResult.Error) memory.put(song.id, Entry(result, System.currentTimeMillis()))
        if (server !is LyricsResult.Error) keep(song.id, stored, (result as? LyricsResult.Found)?.lyrics)
        return result
    }

    /**
     * Better lyrics from the internet than [current] (Jellyfin's or the device's), if there are:
     * by syllables, word by word or by line, in that order, and only when they are clearly the
     * same song (same title and duration, and the same words as [current] if there is one). Null
     * when [current] is as good or nothing better was found.
     *
     * When Jellyfin's are worse and this user may manage lyrics there, the found ones are saved
     * in Jellyfin («Guardar en Jellyfin», on by default), so every device and app gets them.
     * Syllables are saved as words (what an LRC file can keep in Jellyfin); Kalena keeps the
     * syllables on the device.
     */
    suspend fun better(song: Song, current: Lyrics?): Lyrics? = betterOrNot(song, current, wait = false)?.first

    /**
     * [better], and with [wait] the saving in Jellyfin is waited for: the lyrics found (or null)
     * and whether they were saved there. Null: the internet could not be asked (nothing known).
     */
    private suspend fun betterOrNot(song: Song, current: Lyrics?, wait: Boolean): Pair<Lyrics?, Boolean>? {
        val s = settings.current
        if (!s.onlineLyrics) return null to false
        // Edited (or picked) by the user: lrc.red's by syllables go over them (Rubén, 11-nov, 23:59:
        // «prioriza lrc.red para todas las canciones, incluso las editadas por mí, y luego van el
        // resto de proveedores»); the other places never do.
        if (current?.edited == true) {
            redOverEdited(song, wait)?.let { return it }
            return onlineStored(song.id)?.lyrics?.takeIf { it.edited && it.lines.map { l -> l.text } == current.lines.map { l -> l.text } } to false
        }
        // Whether they were edited could not be read from Jellyfin: nothing is replaced, nor saved.
        if (current != null && song.id in unknownMarks) return null to false
        val base = current?.level ?: -1
        // lrc.red's by syllables: nothing better (Rubén, 10-nov, 15:38: lrc.red first). Apple
        // Music's are no longer final: lrc.red's take their place.
        if (base >= Lyrics.SYLLABLE_LEVEL && current?.source == OnlineLyrics.LRC_RED) return null to false
        val entry = onlineFor(song) ?: return null
        val found = entry.lyrics?.cleaned() ?: return null to false
        if (found.edited) return found to false
        val choice = choose(current, found, entry.savedLevel, serverLevels[song.id], s.saveOnlineLyrics)
        if (!choice.use) return null to false
        memory.put(song.id, Entry(LyricsResult.Found(found), System.currentTimeMillis()))
        val server = serverLevels[song.id]
        var saved = false
        if (choice.save && server != null && (scope != null || wait)) {
            serverLevels[song.id] = minOf(found.level, Lyrics.WORD_LEVEL)
            if (wait) saved = saveInJellyfin(song, found, server)
            else scope!!.launch { saveInJellyfin(song, found, server) }
        }
        return found to saved
    }

    /**
     * Looks for better lyrics for a song that is playing (or about to), so they are ready, and
     * saved in Jellyfin, before the lyrics are opened.
     */
    suspend fun improve(song: Song) {
        if (com.rubengb.kalena.data.radio.Radio.isRadio(song.id)) return
        if (!settings.current.onlineLyrics) return
        val current = when (val r = lyricsFor(song)) {
            is LyricsResult.Found -> r.lyrics
            LyricsResult.NotFound -> null
            is LyricsResult.Error -> return
        }
        better(song, current)
    }

    /**
     * lrc.red's lyrics by syllables in place of lyrics edited or picked by hand (3.1.4): the edit's
     * mark in Jellyfin goes first (with it there, the edited copy would be put back), then lrc.red's
     * are saved there; if Jellyfin does not take them, the mark comes back. Without permission (or
     * with «Guardar en Jellyfin» off) only on this device. Null: lrc.red has none (asked once per
     * session and song), or the internet could not be asked.
     */
    private suspend fun redOverEdited(song: Song, wait: Boolean): Pair<Lyrics?, Boolean>? {
        val now = System.currentTimeMillis()
        redAsked[song.id]?.let { at -> if (now - at < NOT_FOUND_KEEP_MS) return null }
        // Already taken on this device (Jellyfin kept the edit: no permission, or not saved yet).
        onlineStored(song.id)?.takeIf { it.lyrics?.source == OnlineLyrics.LRC_RED && it.lyrics.edited != true && now - it.at < FOUND_KEEP_MS }
            ?.let { kept -> if (kept.savedLevel != null || !wait) return kept.lyrics!!.cleaned() to false }
        internetAsked.incrementAndGet()
        val red = when (val r = online.findRed(song)) {
            is OnlineResult.Found -> r.lyrics.cleaned()
            OnlineResult.NotFound -> { redAsked[song.id] = now; return null }
            OnlineResult.Failed -> return null
        }
        val take: suspend () -> Boolean = take@{
            try {
                val userId = session?.activeSession()?.userId ?: return@take false
                if (!settings.current.saveOnlineLyrics || !mayManageLyrics(userId)) return@take false
                val before = readEditedMark(song.id) ?: return@take false
                if (!writeEditedMark(song.id, userId, null, force = true)) return@take false
                if (upload(song, userId, red)) {
                    serverLevels[song.id] = minOf(red.level, Lyrics.WORD_LEVEL)
                    unknownMarks -= song.id
                    true
                } else {
                    // Jellyfin did not take them: the edit's mark (and its copy) back.
                    before.lrc?.let(LrcParser::fromFile)?.let { writeEditedMark(song.id, userId, it, force = true) }
                    false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
        // On this device from now on, edited or not in Jellyfin.
        remember(song.id, OnlineEntry(red, now, null, ONLINE_FORMAT))
        replace(song.id, red)
        _revision.value++
        val saved = if (wait) take() else { scope?.launch { if (take()) remember(song.id, OnlineEntry(red, now, minOf(red.level, Lyrics.WORD_LEVEL), ONLINE_FORMAT)) }; false }
        if (saved) remember(song.id, OnlineEntry(red, now, minOf(red.level, Lyrics.WORD_LEVEL), ONLINE_FORMAT))
        return red to saved
    }

    /** Times the internet was asked for lyrics (the library's upgrade waits between songs only after those). */
    val internetAsked = java.util.concurrent.atomic.AtomicLong()

    /** Songs with edited lyrics that lrc.red was asked for and did not have, and when. */
    private val redAsked = ConcurrentHashMap<String, Long>()

    /** What [upgrade] did with a song. */
    enum class Upgrade {
        /** Better lyrics found and saved in Jellyfin. */
        SAVED,
        /** Nothing to do: none better, already the best, or chosen or edited by hand. */
        KEPT,
        /** Jellyfin or the internet could not be asked: to be tried again. */
        FAILED,
    }

    /**
     * «Mejorar todas las letras» (3.1.3, Rubén, 10-nov, 18:51): [improve] for a song of the
     * library that may not be playing, waiting until it is saved in Jellyfin. Jellyfin's lyrics
     * are asked for directly, so the lyrics kept for reading (and those of downloads) are left as
     * they were. The same rules as when a song plays: only better ones, never over lyrics chosen
     * or edited by hand.
     */
    suspend fun upgrade(song: Song): Upgrade {
        if (com.rubengb.kalena.data.radio.Radio.isRadio(song.id)) return Upgrade.KEPT
        val current = when (val r = fromJellyfin(song)) {
            is LyricsResult.Found -> r.lyrics
            LyricsResult.NotFound -> null
            is LyricsResult.Error -> return Upgrade.FAILED
        }
        serverLevels[song.id] = current?.level ?: -1
        val (_, saved) = betterOrNot(song, current, wait = true) ?: return Upgrade.FAILED
        if (saved) {
            memory.remove(song.id)
            _revision.value++
        }
        return if (saved) Upgrade.SAVED else Upgrade.KEPT
    }

    /** Whether lyrics can be saved in Jellyfin by this user (an administrator, or allowed to manage lyrics); null: unknown now. */
    suspend fun maySaveInJellyfin(): Boolean? = try {
        session?.activeSession()?.userId?.let { mayManageLyrics(it) } ?: false
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** What the internet has for [song]: kept 30 days (3 when it had nothing); without connection, the last answer. */
    private suspend fun onlineFor(song: Song): OnlineEntry? = onlineLock.withLock {
        val now = System.currentTimeMillis()
        val known = onlineStored(song.id)
        // Lyrics the user edited are never looked for again.
        if (known?.lyrics?.edited == true) return@withLock known
        // Kept from before lrc.red came first (format 6): looked for again, unless already lrc.red's.
        val finest = (known?.lyrics?.level ?: -1) >= Lyrics.SYLLABLE_LEVEL
        val upToDate = known != null && (known.format >= ONLINE_FORMAT || (known.lyrics?.source == OnlineLyrics.LRC_RED && finest))
        // By syllables: kept 30 days. Less (by word, by line) or nothing: asked again after 3, so
        // a song with lyrics by line gets them by syllables as soon as they appear somewhere.
        if (known != null && upToDate &&
            now - known.at < (if (finest) FOUND_KEEP_MS else NOT_FOUND_KEEP_MS)
        ) return@withLock known
        internetAsked.incrementAndGet()
        val entry = when (val r = online.find(song)) {
            is OnlineResult.Found -> OnlineEntry(r.lyrics, now, known?.savedLevel?.takeIf { known.lyrics?.lines == r.lyrics.lines }, ONLINE_FORMAT)
            OnlineResult.NotFound -> OnlineEntry(null, now, format = ONLINE_FORMAT)
            OnlineResult.Failed -> return@withLock known
        }
        remember(song.id, entry)
        entry
    }

    private suspend fun remember(songId: String, entry: OnlineEntry) {
        onlineMemory.put(songId, entry)
        onlineStore?.put(songId, OnlineEntry.serializer(), entry)
    }

    private suspend fun onlineStored(songId: String): OnlineEntry? =
        onlineMemory.get(songId) ?: onlineStore?.get(songId, OnlineEntry.serializer())?.also { onlineMemory.put(songId, it) }

    /**
     * «Editar letra»: saves [lyrics] (lines removed or corrected by the user, the times as they
     * were) in Jellyfin, marked as edited so lyrics from the internet never replace them, on any
     * device. This device keeps them with their syllables. Null when saved; otherwise why not.
     */
    suspend fun saveEdited(song: Song, lyrics: Lyrics): String? {
        val edited = lyrics.copy(edited = true)
        val userId = session?.activeSession()?.userId ?: return "No hay ninguna sesión abierta."
        return try {
            if (!mayManageLyrics(userId)) return "Tu usuario de Jellyfin no puede cambiar letras. Hace falta el permiso para gestionar letras."
            if (!upload(song, userId, edited)) return "Jellyfin no ha aceptado la letra. Inténtalo otra vez."
            writeEditedMark(song.id, userId, edited)
            val level = minOf(edited.level, Lyrics.WORD_LEVEL)
            serverLevels[song.id] = level
            remember(song.id, OnlineEntry(edited, System.currentTimeMillis(), level, ONLINE_FORMAT))
            replace(song.id, edited)
            _revision.value++
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppError.from(e).message
        }
    }

    /**
     * «Subir archivo de letra» (Rubén, 14-oct): the lyrics in [text] (an .lrc or plain text file
     * from the device) saved in Jellyfin as [song]'s lyrics, marked as edited so the internet never
     * replaces them. Null when saved; otherwise what went wrong, in words for the person.
     */
    suspend fun saveFile(song: Song, text: String): String? {
        val lyrics = LrcParser.fromFile(text) ?: return "El archivo no tiene ninguna letra."
        return saveEdited(song, lyrics)
    }

    /** Goes up by one when lyrics change by hand (chosen or edited): the screens showing them load them again. */
    val revision: kotlinx.coroutines.flow.StateFlow<Int> get() = _revision
    private val _revision = kotlinx.coroutines.flow.MutableStateFlow(0)

    /**
     * «Versión de la letra» (Rubén, 13-oct): every version of [song] the person can pick from (each
     * place on the internet, and the one in Jellyfin when it is another), and the one shown now.
     */
    suspend fun versions(song: Song): LyricsVersions {
        val jellyfin = (fromJellyfin(song) as? LyricsResult.Found)?.lyrics?.cleaned()
        val found = online.all(song)
        val list = found + listOfNotNull(jellyfin?.takeIf { j -> found.none { Lyrics.sameText(it, j) } })
        val shown = onDevice(song) ?: jellyfin
        val chosen = shown?.edited == true
        return LyricsVersions(list, shown, chosen)
    }

    /**
     * The person picks [lyrics] for [song]: shown from now on and never replaced by what Kalena
     * finds by itself. In Jellyfin too when this user may manage lyrics (marked like an edit, so
     * every device keeps it); otherwise only on this device. Null when saved in Jellyfin; otherwise
     * a sentence saying it stays on this device.
     */
    suspend fun choose(song: Song, lyrics: Lyrics): String? {
        val picked = lyrics.copy(edited = true)
        val problem = saveEdited(song, picked)
        if (problem != null) {
            remember(song.id, OnlineEntry(picked, System.currentTimeMillis(), null, ONLINE_FORMAT))
            replace(song.id, picked)
        }
        _revision.value++
        return problem?.let { "Elegida en este móvil (Jellyfin no la ha guardado: $it)" }
    }

    /** Back to the version Kalena picks by itself for [song] (also in Jellyfin, when it had the picked one). */
    suspend fun chooseAutomatic(song: Song) {
        onlineMemory.remove(song.id)
        onlineStore?.remove(song.id)
        memory.remove(song.id)
        cacheStore?.remove(song.id)
        try {
            val userId = session?.activeSession()?.userId
            val server = (fromJellyfin(song) as? LyricsResult.Found)?.lyrics
            if (userId != null && server?.edited == true && mayManageLyrics(userId)) {
                val auto = (online.find(song) as? OnlineResult.Found)?.lyrics?.cleaned()
                // The mark goes first: with it still there, the edited copy would be put back. If the
                // automatic one is then not taken, the mark (and its copy) of the edited one comes back.
                if (auto != null && writeEditedMark(song.id, userId, null, force = true)) {
                    if (upload(song, userId, auto)) serverLevels[song.id] = minOf(auto.level, Lyrics.WORD_LEVEL)
                    else writeEditedMark(song.id, userId, server, force = true)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Jellyfin keeps the picked one for now; this device goes back to the automatic one.
        }
        memory.remove(song.id)
        _revision.value++
    }

    /**
     * Edited lyrics are also kept in the user's Jellyfin storage: a mark of their words and a
     * whole copy (Rubén, 20-oct: edited lyrics still came back as they were). The mark tells them
     * apart on any device, also lyrics without times, which cannot carry it in their file, and
     * timed ones whose `[by:]` Jellyfin does not give back. If Jellyfin itself replaced them (a
     * library scan reading the lyrics inside the audio file, a lyrics plugin), the copy is shown
     * and saved there again. If the mark cannot be read, the song goes to [unknownMarks] and
     * nothing replaces its lyrics until it can.
     */
    private suspend fun withEditedMark(song: Song, lyrics: Lyrics?): Lyrics? {
        val songId = song.id
        if (lyrics?.edited == true) {
            unknownMarks -= songId
            return lyrics
        }
        val text = lyrics?.let(::textMark)
        val mine = onlineStored(songId)?.lyrics?.takeIf { it.edited }
        if (lyrics != null && mine != null && textMark(mine) == text) return lyrics.copy(edited = true)
        var mark = freshMark(songId)
        if (mark == null) {
            unknownMarks += songId
            return lyrics
        }
        fun matches(m: EditMark) = lyrics != null && (m.text == text || m.text == legacyTextMark(lyrics))
        // The mark kept here may be old (another device edited since): read it again before acting on it.
        if (mark.text.isNotEmpty() && !matches(mark)) {
            mark = readEditedMark(songId)?.also { editedMarks[songId] = it; markReadAt[songId] = System.currentTimeMillis() } ?: run {
                unknownMarks += songId
                return lyrics
            }
        }
        unknownMarks -= songId
        if (mark.text.isEmpty()) return lyrics
        if (matches(mark)) return lyrics?.copy(edited = true)
        // Edited, but Jellyfin has others (or none) now: the copy, and saved there again.
        val copy = mark.lrc?.let(LrcParser::fromFile)?.copy(edited = true, source = JELLYFIN)?.cleaned() ?: return lyrics
        scope?.launch { restore(song, copy) }
        return copy
    }

    /** Saves the kept copy of edited lyrics in Jellyfin again (once per session). */
    private suspend fun restore(song: Song, lyrics: Lyrics) {
        if (!restored.add(song.id)) return
        try {
            val userId = session?.activeSession()?.userId ?: return
            if (mayManageLyrics(userId) && upload(song, userId, lyrics)) serverLevels[song.id] = minOf(lyrics.level, Lyrics.WORD_LEVEL)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            restored -= song.id
        }
    }

    private val restored: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** What Jellyfin keeps of a song's edited lyrics: the mark of their words ("" none) and a whole copy (LRC). */
    private data class EditMark(val text: String, val lrc: String?)

    /** Edited lyrics, by song, as last read from Jellyfin, and when. */
    private val editedMarks = ConcurrentHashMap<String, EditMark>()
    private val markReadAt = ConcurrentHashMap<String, Long>()

    /**
     * The mark of [songId], read again from Jellyfin when the one kept here is a few minutes old
     * (another device may have edited the lyrics since); null when it cannot be read.
     */
    private suspend fun freshMark(songId: String): EditMark? {
        val kept = editedMarks[songId]
        if (kept != null && System.currentTimeMillis() - (markReadAt[songId] ?: 0L) < MARK_FRESH_MS) return kept
        return readEditedMark(songId)?.also {
            editedMarks[songId] = it
            markReadAt[songId] = System.currentTimeMillis()
        } ?: kept
    }

    /** Songs whose mark could not be read (no connection, server error): their lyrics are left alone. */
    private val unknownMarks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun textMark(lyrics: Lyrics): String = wordsMark(lyrics)

    private fun legacyTextMark(lyrics: Lyrics): String = legacyWordsMark(lyrics)

    /** The mark kept in Jellyfin for [songId] (text "" none), or null when it could not be read. */
    private suspend fun readEditedMark(songId: String): EditMark? = try {
        val userId = session?.activeSession()?.userId
        if (userId == null) null else {
            val custom = api.displayPreferences(editedPrefsId(songId), userId, PREFS_CLIENT)["CustomPrefs"] as? kotlinx.serialization.json.JsonObject
            EditMark((custom?.get("text") as? JsonPrimitive)?.content.orEmpty(), (custom?.get("lrc") as? JsonPrimitive)?.content)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        // Never saved for this song: Jellyfin may answer «not found».
        if (e.code() == 404) EditMark("", null) else null
    } catch (_: Exception) {
        null
    }

    /**
     * Remembers (or with null forgets) that the lyrics of [songId] were edited, with a whole copy.
     * False when Jellyfin did not keep it.
     */
    private suspend fun writeEditedMark(songId: String, userId: String, lyrics: Lyrics?, force: Boolean = false): Boolean {
        val mark = EditMark(lyrics?.let(::textMark).orEmpty(), lyrics?.let(LrcWriter::write))
        // The one kept here may be old (another device may have marked it since): [force] writes anyway.
        if (!force && editedMarks[songId] == mark) return true
        return try {
            val prefs = api.displayPreferences(editedPrefsId(songId), userId, PREFS_CLIENT)
            val custom = kotlinx.serialization.json.JsonObject(
                mapOf("text" to JsonPrimitive(mark.text)) + (mark.lrc?.let { mapOf("lrc" to JsonPrimitive(it)) } ?: emptyMap()),
            )
            api.updateDisplayPreferences(editedPrefsId(songId), userId, PREFS_CLIENT, kotlinx.serialization.json.JsonObject(prefs + ("CustomPrefs" to custom)))
            editedMarks[songId] = mark
            markReadAt[songId] = System.currentTimeMillis()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // This device still knows it (its own copy is marked as edited).
            false
        }
    }

    private fun editedPrefsId(songId: String) = "kalena-ed-" + songId.replace("-", "")

    /** Uploads [lyrics] as the song's lyrics file (named like the audio file, as Jellyfin does). */
    private suspend fun upload(song: Song, userId: String, lyrics: Lyrics): Boolean {
        val base = try {
            (api.itemJson(song.id, userId)["Path"] as? JsonPrimitive)?.content
                ?.substringAfterLast('/')?.substringAfterLast('\\')?.substringBeforeLast('.')
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val name = (base?.takeIf { it.isNotBlank() } ?: "lyrics") + ".lrc"
        val body = LrcWriter.write(lyrics).toRequestBody("text/plain; charset=utf-8".toMediaType())
        return api.uploadLyrics(song.id, name, body).isSuccessful
    }

    /** Saves [lyrics] found on the internet as the song's lyrics in Jellyfin. */
    private suspend fun saveInJellyfin(song: Song, lyrics: Lyrics, previous: Int): Boolean {
        return try {
            // Never over lyrics edited by hand: the mark read again from Jellyfin just before.
            val mark = readEditedMark(song.id)
            if (mark == null || mark.text.isNotEmpty()) {
                serverLevels[song.id] = previous
                return false
            }
            val userId = session?.activeSession()?.userId
            if (userId == null || !mayManageLyrics(userId)) {
                serverLevels[song.id] = previous
                return false
            }
            if (upload(song, userId, lyrics)) {
                // Marked as saved (what is kept is the answer before cleaning; [lyrics] is cleaned).
                onlineStored(song.id)?.takeIf { it.lyrics == lyrics || it.lyrics?.cleaned() == lyrics }
                    ?.let { remember(song.id, it.copy(savedLevel = minOf(lyrics.level, Lyrics.WORD_LEVEL))) }
                true
            } else {
                serverLevels[song.id] = previous
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Not saved this time (no connection, server error): tried again next time it plays.
            serverLevels[song.id] = previous
            false
        }
    }

    private suspend fun mayManageLyrics(userId: String): Boolean {
        lyricsPermission?.takeIf { it.first == userId }?.let { return it.second }
        val policy = api.me().policy
        val may = policy?.isAdministrator == true || policy?.enableLyricManagement == true
        lyricsPermission = userId to may
        return may
    }

    /** The copies on the device follow Jellyfin: changed when they changed there, removed when removed. */
    private suspend fun keep(songId: String, stored: Lyrics?, now: Lyrics?) {
        if (now == stored) return
        if (now == null) {
            if (stored?.source == JELLYFIN) {
                cacheStore?.remove(songId)
                if (offlineStore?.contains(songId) == true) offlineStore.remove(songId)
            }
            return
        }
        if (offlineStore?.contains(songId) == true) offlineStore.put(songId, Lyrics.serializer(), now)
        if (cacheEnabled) cacheStore?.put(songId, Lyrics.serializer(), now)
    }

    private suspend fun stored(id: String): Lyrics? =
        offlineStore?.get(id, Lyrics.serializer()) ?: if (cacheEnabled) cacheStore?.get(id, Lyrics.serializer()) else null

    /**
     * Saves the lyrics of a song that is playing (or about to) so they are available later
     * without connection. Only Jellyfin is asked (the external source is used only when the
     * user opens the lyrics), only when Jellyfin reports that the song has lyrics, and once per
     * session for lyrics already stored (to catch edits made on another device).
     */
    suspend fun prefetch(song: Song) {
        val s = settings.current
        if (!s.lyricsCacheEnabled || !s.lyricsAutoSave || song.hasLyrics != true || cacheStore == null) return
        if (recent(song.id) != null || !checked.add(song.id)) return
        val stored = stored(song.id)
        val result = fromJellyfin(song)
        if (result is LyricsResult.Error) {
            checked -= song.id
            return
        }
        serverLevels[song.id] = (result as? LyricsResult.Found)?.lyrics?.level ?: -1
        memory.put(song.id, Entry(result, System.currentTimeMillis()))
        keep(song.id, stored, (result as? LyricsResult.Found)?.lyrics)
    }

    /** Keeps the lyrics of a downloaded song available without connection. */
    suspend fun pinForOffline(song: Song) {
        if (offlineStore == null) return
        val result = lyricsFor(song)
        if (result is LyricsResult.Found) offlineStore.put(song.id, Lyrics.serializer(), result.lyrics)
    }

    suspend fun unpinOffline(songId: String) {
        offlineStore?.remove(songId)
    }

    /** Edited lyrics of [songId]: shown at once, and kept wherever the old ones were saved. */
    suspend fun replace(songId: String, lyrics: Lyrics) {
        memory.put(songId, Entry(LyricsResult.Found(lyrics), System.currentTimeMillis()))
        if (offlineStore?.contains(songId) == true) offlineStore.put(songId, Lyrics.serializer(), lyrics)
        if (cacheEnabled && cacheStore != null) cacheStore.put(songId, Lyrics.serializer(), lyrics)
    }

    /** Forgets every saved copy of the lyrics of [songId] (they are read from Jellyfin again). */
    suspend fun forget(songId: String) {
        memory.remove(songId)
        onlineMemory.remove(songId)
        onlineStore?.remove(songId)
        cacheStore?.remove(songId)
        if (offlineStore?.contains(songId) == true) offlineStore.remove(songId)
    }

    fun invalidate(songId: String? = null) {
        if (songId == null) memory.evictAll() else memory.remove(songId)
    }

    /** Forgets what the internet said (looked for again next time). */
    suspend fun forgetOnline() {
        memory.evictAll()
        onlineMemory.evictAll()
        onlineStore?.clear()
    }

    companion object {
        /**
         * The mark of [lyrics]' words: only the words, in order (background vocals included), so it is
         * the same however Jellyfin gives back the spaces, blank lines, times and background vocals of
         * the file Kalena saved.
         */
        internal fun wordsMark(lyrics: Lyrics): String =
            hash(
                lyrics.lines.flatMap { listOfNotNull(it.text, it.background?.text) }
                    // Background vocals come back from the file as a line of their own, in parentheses.
                    .flatMap { it.replace("(", " ").replace(")", " ").split(Regex("\\s+")) }
                    .filter { it.isNotEmpty() }
                    .joinToString(" "),
            )

        /** The mark as Kalena wrote it before 2.36.0 (lyrics without times only), still recognised. */
        internal fun legacyWordsMark(lyrics: Lyrics): String = hash(lyrics.lines.joinToString("\n") { it.text.trim() })

        private fun hash(text: String): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            return digest.take(8).joinToString("") { "%02x".format(it) }
        }

        private const val JELLYFIN = "Jellyfin"
        /** Where Kalena keeps its own things in the user's Jellyfin storage. */
        private const val PREFS_CLIENT = "kalena"
        /** Lyrics edited on this device are shown over Jellyfin's unedited ones for this long after (Jellyfin may take a while). */
        private const val EDIT_SETTLE_MS = 60 * 60_000L
        /** A song's edited mark is read again from Jellyfin after this long. */
        private const val MARK_FRESH_MS = 5 * 60_000L

        /** 2: Apple Music's karaoke timed by whole words also counts as karaoke (2.16.1); 3: without credits (2.16.2). */
        // 4 (2.21.1): LyricsPlus is also asked without the duration; what was found before is looked for again.
        // 5 (3.0.8): lrc.red; what was not by syllables is looked for again (each song, next time it plays).
        /** Whether [found] (from the internet) is shown instead of [current], and saved in Jellyfin. */
        internal data class Choice(val use: Boolean, val save: Boolean)

        /**
         * [current]: Jellyfin's lyrics (or the device's); [savedLevel]: the level [found] was
         * already saved in Jellyfin at, if it was; [server]: the level of Jellyfin's, when this
         * user may save there; [saveOn]: «Guardar en Jellyfin».
         */
        internal fun choose(current: Lyrics?, found: Lyrics, savedLevel: Int?, server: Int?, saveOn: Boolean): Choice {
            val base = current?.level ?: -1
            // By syllables first (Rubén, 16-oct): a better level replaces; Apple Music's replaces
            // another version of the same song only when it is as well timed.
            val apple = found.appleTimed && found.level >= base && current?.fromApple != true && current?.source != OnlineLyrics.LRC_RED && current?.let { !Lyrics.sameText(it, found) } != false
            // lrc.red's by syllables (Rubén, 10-nov, 15:38 and 15:42: first, «incluso en las que
            // ya están guardadas en Jellyfin, todas»): they replace any other version of the same
            // song, Jellyfin's included, and are saved there.
            val red = found.source == OnlineLyrics.LRC_RED && found.level >= Lyrics.SYLLABLE_LEVEL && current?.source != OnlineLyrics.LRC_RED
            val preferred = apple || red
            if (found.level <= base && !preferred) return Choice(false, false)
            if (current != null && !Lyrics.sameSong(current, found)) return Choice(false, false)
            val saved = minOf(found.level, Lyrics.WORD_LEVEL)
            // In Jellyfin too, so every device and app gets them; once (savedLevel marks it saved).
            val replace = preferred && current != null && savedLevel == null
            val save = saveOn && server != null && ((saved > server && (savedLevel ?: -1) < saved) || replace)
            return Choice(true, save)
        }

        /**
         * 6 (3.1.2): lrc.red first; older answers are looked for again. 7 (3.1.10): by line too
         * when nothing is by syllables or by word; what was not by syllables is looked for again.
         */
        const val ONLINE_FORMAT = 7

        /** Lyrics shown in the last two minutes are not asked again (changing songs back and forth). */
        private const val FRESH_MS = 2 * 60_000L

        /** Lyrics found on the internet are looked for again after 30 days; «nothing found», after 3. */
        private const val FOUND_KEEP_MS = 30L * 24 * 3_600_000
        private const val NOT_FOUND_KEEP_MS = 3L * 24 * 3_600_000
    }

    /** Forgets the saved lyrics but keeps those of downloaded songs. */
    suspend fun clearCache() {
        memory.evictAll()
        cacheStore?.clear()
        onlineMemory.evictAll()
        onlineStore?.clear()
    }

    /** Saved lyrics (count, bytes; with those from the internet) and lyrics kept for downloads (count, bytes). */
    suspend fun usage(): Pair<Pair<Int, Long>, Pair<Int, Long>> {
        val (c, cb) = cacheStore?.usage() ?: (0 to 0L)
        val (o, ob) = onlineStore?.usage() ?: (0 to 0L)
        return (c + o to cb + ob) to (offlineStore?.usage() ?: (0 to 0L))
    }

    private suspend fun fromJellyfin(song: Song): LyricsResult {
        // Edited here: Jellyfin is asked even if the song said it had none.
        if (song.hasLyrics == false && onlineStored(song.id)?.lyrics?.edited != true) return LyricsResult.NotFound
        return try {
            withEditedMark(song, Lyrics.fromJellyfin(api.lyrics(song.id)))?.let { LyricsResult.Found(it) } ?: LyricsResult.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            // None in Jellyfin: the copy of edited ones, if Jellyfin lost them.
            if (e.code() == 404) withEditedMark(song, null)?.let { LyricsResult.Found(it) } ?: LyricsResult.NotFound
            else LyricsResult.Error(AppError.from(e))
        } catch (e: Exception) {
            LyricsResult.Error(AppError.from(e))
        }
    }
}
