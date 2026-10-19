package com.rubengb.kalena.data.repository

import android.util.LruCache
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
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
    suspend fun onDevice(song: Song): Lyrics? =
        ((memory.get(song.id)?.result as? LyricsResult.Found)?.lyrics
            ?: (if (settings.current.onlineLyrics) onlineStored(song.id)?.lyrics else null)
            ?: stored(song.id))?.cleaned()

    /**
     * The lyrics of [song] as Jellyfin has them now, so a lyric edited on another device shows here
     * too (lyrics saved on the device were shown as they were, without asking again). Without
     * connection, the copy on the device. Better ones from the internet: [better].
     */
    suspend fun lyricsFor(song: Song): LyricsResult {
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
    suspend fun better(song: Song, current: Lyrics?): Lyrics? {
        val s = settings.current
        if (!s.onlineLyrics) return null
        // Edited by the user: kept as they are; on the device that edited them, with their syllables.
        if (current?.edited == true) {
            return onlineStored(song.id)?.lyrics?.takeIf { it.edited && it.lines.map { l -> l.text } == current.lines.map { l -> l.text } }
        }
        val base = current?.level ?: -1
        if (base >= Lyrics.SYLLABLE_LEVEL && current?.fromApple == true) return null
        val entry = onlineFor(song) ?: return null
        val found = entry.lyrics?.cleaned() ?: return null
        if (found.edited) return found
        // By syllables first (Rubén, 16-oct): a better level replaces; Apple Music's replaces
        // another version of the same song only when it is as well timed.
        val apple = found.appleTimed && found.level >= base && current?.fromApple != true && current?.let { !Lyrics.sameText(it, found) } != false
        if (found.level <= base && !apple) return null
        if (current != null && !Lyrics.sameSong(current, found)) return null
        memory.put(song.id, Entry(LyricsResult.Found(found), System.currentTimeMillis()))
        val saved = minOf(found.level, Lyrics.WORD_LEVEL)
        val server = serverLevels[song.id]
        // In Jellyfin too, so every device and app gets Apple's; once (savedLevel marks it saved).
        val replaceWithApple = apple && current != null && entry.savedLevel == null
        if (s.saveOnlineLyrics && server != null && ((saved > server && (entry.savedLevel ?: -1) < saved) || replaceWithApple) && scope != null) {
            serverLevels[song.id] = saved
            scope.launch { saveInJellyfin(song, found, server) }
        }
        return found
    }

    /**
     * Looks for better lyrics for a song that is playing (or about to), so they are ready, and
     * saved in Jellyfin, before the lyrics are opened.
     */
    suspend fun improve(song: Song) {
        if (!settings.current.onlineLyrics) return
        val current = when (val r = lyricsFor(song)) {
            is LyricsResult.Found -> r.lyrics
            LyricsResult.NotFound -> null
            is LyricsResult.Error -> return
        }
        better(song, current)
    }

    /** What the internet has for [song]: kept 30 days (3 when it had nothing); without connection, the last answer. */
    private suspend fun onlineFor(song: Song): OnlineEntry? = onlineLock.withLock {
        val now = System.currentTimeMillis()
        val known = onlineStored(song.id)
        // Lyrics the user edited are never looked for again.
        if (known?.lyrics?.edited == true) return@withLock known
        if (known != null && known.format >= ONLINE_FORMAT &&
            now - known.at < (if (known.lyrics != null) FOUND_KEEP_MS else NOT_FOUND_KEEP_MS)
        ) return@withLock known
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
                if (auto != null && upload(song, userId, auto)) {
                    serverLevels[song.id] = minOf(auto.level, Lyrics.WORD_LEVEL)
                    writeEditedMark(song.id, userId, null)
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
     * Lyrics without times cannot carry the «edited» mark in their file (it would show as a
     * line): edited ones are remembered in the user's Jellyfin storage instead, by their text, so
     * they are never replaced by lyrics from the internet, on any device (Rubén's note of 19-oct,
     * point 5: edited lyrics came back unedited).
     */
    private suspend fun withEditedMark(songId: String, lyrics: Lyrics): Lyrics {
        if (lyrics.edited || lyrics.sync != LyricsSync.NONE) return lyrics
        val text = textMark(lyrics)
        val mine = onlineStored(songId)?.lyrics?.takeIf { it.edited }
        if (mine != null && textMark(mine) == text) return lyrics.copy(edited = true)
        val marked = editedMarks.getOrPut(songId) { readEditedMark(songId) }
        return if (marked == text) lyrics.copy(edited = true) else lyrics
    }

    /** Edited lyrics without times, by song: the text's mark kept in Jellyfin ("" none), as last read. */
    private val editedMarks = ConcurrentHashMap<String, String>()

    private fun textMark(lyrics: Lyrics): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(lyrics.lines.joinToString("\n") { it.text.trim() }.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private suspend fun readEditedMark(songId: String): String = try {
        val userId = session?.activeSession()?.userId
        if (userId == null) "" else {
            val custom = api.displayPreferences(editedPrefsId(songId), userId, PREFS_CLIENT)["CustomPrefs"] as? kotlinx.serialization.json.JsonObject
            (custom?.get("text") as? JsonPrimitive)?.content.orEmpty()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        ""
    }

    /** Remembers (or with null forgets) that the lyrics without times of [songId] were edited. */
    private suspend fun writeEditedMark(songId: String, userId: String, lyrics: Lyrics?) {
        val text = lyrics?.takeIf { it.sync == LyricsSync.NONE }?.let(::textMark).orEmpty()
        if (editedMarks[songId] == text) return
        try {
            val prefs = api.displayPreferences(editedPrefsId(songId), userId, PREFS_CLIENT)
            val custom = kotlinx.serialization.json.JsonObject(mapOf("text" to JsonPrimitive(text)))
            api.updateDisplayPreferences(editedPrefsId(songId), userId, PREFS_CLIENT, kotlinx.serialization.json.JsonObject(prefs + ("CustomPrefs" to custom)))
            editedMarks[songId] = text
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // This device still knows it (its own copy is marked as edited).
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
    private suspend fun saveInJellyfin(song: Song, lyrics: Lyrics, previous: Int) {
        try {
            val userId = session?.activeSession()?.userId
            if (userId == null || !mayManageLyrics(userId)) {
                serverLevels[song.id] = previous
                return
            }
            if (upload(song, userId, lyrics)) {
                // Marked as saved (what is kept is the answer before cleaning; [lyrics] is cleaned).
                onlineStored(song.id)?.takeIf { it.lyrics == lyrics || it.lyrics?.cleaned() == lyrics }
                    ?.let { remember(song.id, it.copy(savedLevel = minOf(lyrics.level, Lyrics.WORD_LEVEL))) }
            } else {
                serverLevels[song.id] = previous
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Not saved this time (no connection, server error): tried again next time it plays.
            serverLevels[song.id] = previous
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
        private const val JELLYFIN = "Jellyfin"
        /** Where Kalena keeps its own things in the user's Jellyfin storage. */
        private const val PREFS_CLIENT = "kalena"
        /** Lyrics edited on this device are shown over Jellyfin's unedited ones for this long after (Jellyfin may take a while). */
        private const val EDIT_SETTLE_MS = 60 * 60_000L

        /** 2: Apple Music's karaoke timed by whole words also counts as karaoke (2.16.1); 3: without credits (2.16.2). */
        // 4 (2.21.1): LyricsPlus is also asked without the duration; what was found before is looked for again.
        const val ONLINE_FORMAT = 4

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
            Lyrics.fromJellyfin(api.lyrics(song.id))?.let { LyricsResult.Found(withEditedMark(song.id, it)) } ?: LyricsResult.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 404) LyricsResult.NotFound else LyricsResult.Error(AppError.from(e))
        } catch (e: Exception) {
            LyricsResult.Error(AppError.from(e))
        }
    }
}
