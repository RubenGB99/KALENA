package com.rubengb.kalena.data.genres

import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Saves Apple Music's genre of each song in Jellyfin (3.12.5, Rubén, 23-dic: «que al encontrar de
 * Apple Music el género que lo cambie en la canción en Jellyfin»). Only for administrators and with
 * the setting on. The rest of the song is sent back exactly as Jellyfin has it (it replaces every
 * field), and only its genres are locked, so a scan does not bring the file's back and everything else
 * goes on being updated. The audio file is never written. What each song had is kept on the phone,
 * per server, to put it back ([restore]).
 */
class GenreWriter(
    private val api: JellyfinApi,
    private val server: () -> String?,
    private val user: () -> String?,
    private val store: JsonDiskCache?,
    private val wanted: suspend () -> Boolean,
) {
    @Serializable
    data class Original(val genres: List<String>, /** Kalena locked the genres (false: they already were). */ val locked: Boolean)

    @Serializable
    data class Originals(val songs: Map<String, Original> = emptyMap())

    private val lock = Mutex()
    private var admin: Pair<String, Boolean>? = null

    private fun key(): String? = server()?.let { "$it:genres-before-apple" }

    suspend fun on(): Boolean = wanted() && isAdmin()

    private suspend fun isAdmin(): Boolean {
        val user = user() ?: return false
        admin?.takeIf { it.first == user }?.let { return it.second }
        return try {
            (api.me().policy?.isAdministrator == true).also { admin = user to it }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    }

    /** How many songs have their genre changed by Kalena on this server. */
    suspend fun changed(): Int = key()?.let { store?.get(it, Originals.serializer())?.songs?.size } ?: 0

    /** Puts each song's genre; true when all of them are as wanted. A song that has just that genre is not touched. */
    suspend fun save(songs: List<Pair<GenreSong, String>>): Boolean = lock.withLock {
        val todo = songs.filter { (s, genre) -> s.genres != listOf(genre) }
        if (todo.isEmpty()) return true
        val k = key() ?: return false
        val user = user() ?: return false
        val before = HashMap(store?.get(k, Originals.serializer())?.songs.orEmpty())
        var all = true
        for ((song, genre) in todo) {
            try {
                val item = api.itemJson(song.id, user)
                // Kept before it is changed: if Kalena is closed half-way, it can still be put back.
                if (song.id !in before) {
                    before[song.id] = Original(item.genres(), GENRES !in item.lockedFields())
                    store?.put(k, Originals.serializer(), Originals(before))
                }
                if (!api.updateItem(song.id, item.withGenres(listOf(genre), lock = true)).isSuccessful) all = false
            } catch (e: CancellationException) { throw e } catch (_: Exception) { all = false }
        }
        all
    }

    /** Every song's genres as they were before Kalena; how many were put back. */
    suspend fun restore(): Int = lock.withLock {
        val k = key() ?: return 0
        val user = user() ?: return 0
        val left = HashMap(store?.get(k, Originals.serializer())?.songs.orEmpty())
        var n = 0
        for ((id, was) in left.toMap()) {
            try {
                val item = api.itemJson(id, user)
                if (api.updateItem(id, item.withGenres(was.genres, lock = !was.locked)).isSuccessful) { left.remove(id); n++ }
            } catch (e: CancellationException) { throw e } catch (e: retrofit2.HttpException) {
                if (e.code() == 404) left.remove(id) // No longer in the library.
            } catch (_: Exception) { }
            if (n % 25 == 0) store?.put(k, Originals.serializer(), Originals(left))
        }
        store?.put(k, Originals.serializer(), Originals(left))
        n
    }

    companion object {
        private const val GENRES = "Genres"

        internal fun JsonObject.genres(): List<String> = (this["Genres"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        internal fun JsonObject.lockedFields(): List<String> = (this["LockedFields"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

        /** The song with [genres] and nothing else changed; [lock]: only the genres are locked. */
        internal fun JsonObject.withGenres(genres: List<String>, lock: Boolean): JsonObject {
            val locked = lockedFields().filter { it != GENRES } + (if (lock) listOf(GENRES) else emptyList())
            return JsonObject(
                this + mapOf(
                    "Genres" to JsonArray(genres.map { JsonPrimitive(it) }),
                    "GenreItems" to JsonArray(genres.map { buildJsonObject { put("Name", it) } }),
                    "LockedFields" to JsonArray(locked.map { JsonPrimitive(it) }),
                ),
            )
        }
    }
}
