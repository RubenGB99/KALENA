package com.rubengb.kalena.data.genres

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Saves Apple Music's genre of each song in Jellyfin (3.12.5, Rubén, 23-dic: «que al encontrar de
 * Apple Music el género que lo cambie en la canción en Jellyfin»). Only for administrators and with
 * the setting on. The rest of the song is sent back as Jellyfin has it (it replaces every field),
 * its artists are not sent at all (Jellyfin then leaves them alone), and only its genres are locked,
 * so a scan does not bring the file's back and everything else goes on being updated. The audio
 * file is never written. What each song had is kept on the phone before it is changed
 * ([GenreOriginals]), to put it back ([restore]).
 */
class GenreWriter(
    private val api: JellyfinApi,
    private val server: () -> String?,
    private val user: () -> String?,
    private val originals: GenreOriginals,
    private val wanted: suspend () -> Boolean,
) {
    /** [done]: songs with their genre back; [left]: those that could not be reached, still to be restored. */
    data class Restored(val done: Int, val left: Int)

    private val lock = Mutex()
    private var admin: Pair<String, Boolean>? = null

    suspend fun on(): Boolean = wanted() && isAdmin()

    private suspend fun isAdmin(): Boolean {
        val user = user() ?: return false
        admin?.takeIf { it.first == user }?.let { return it.second }
        return try {
            (api.me().policy?.isAdministrator == true).also { admin = user to it }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    }

    /** How many songs have their genre changed by Kalena on this server. */
    suspend fun changed(): Int = withContext(Dispatchers.IO) { server()?.let { runCatching { originals.all(it).size }.getOrNull() } ?: 0 }

    /** Puts each song's genre; true when all of them are as wanted. A song that has just that genre is not touched. */
    suspend fun save(songs: List<Pair<GenreSong, String>>): Boolean = lock.withLock {
        val todo = songs.filter { (s, genre) -> s.genres != listOf(genre) }
        if (todo.isEmpty()) return true
        val server = server() ?: return false
        val user = user() ?: return false
        fun same() = server() == server && user() == user
        var all = true
        val items = todo.mapNotNull { (song, genre) ->
            if (!same()) return false
            try { Triple(song.id, api.itemJson(song.id, user), genre) } catch (e: CancellationException) { throw e } catch (_: Exception) { all = false; null }
        }
        // Kept, and on the disk, before any is changed: if it cannot be kept, none is.
        try {
            withContext(Dispatchers.IO) {
                originals.add(server, items.map { (id, item, genre) -> GenreOriginals.Note(id, item.genres(), GENRES !in item.lockedFields(), listOf(genre)) })
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { return false }
        for ((id, _, genre) in items) {
            if (!same()) return false
            try {
                // Read again right before sending it: it may have been edited in the last seconds.
                val item = api.itemJson(id, user)
                if (!api.updateItem(id, item.withGenres(listOf(genre), lock = true)).isSuccessful) all = false
            } catch (e: CancellationException) { throw e } catch (_: Exception) { all = false }
        }
        all
    }

    /**
     * Every song's genres as they were before Kalena. One whose genre was changed by hand since is
     * left as it is; one that Jellyfin does not give stays noted, unless Jellyfin answers and
     * it is really no longer there.
     */
    suspend fun restore(): Restored = lock.withLock {
        val server = server() ?: return Restored(0, 0)
        val user = user() ?: return Restored(0, 0)
        val notes = try { withContext(Dispatchers.IO) { originals.all(server) } } catch (e: CancellationException) { throw e } catch (_: Exception) { return Restored(0, 0) }
        var done = 0
        var left = notes.size
        for ((id, was) in notes) {
            if (server() != server || user() != user) break
            val back = try {
                val item = api.itemJson(id, user)
                val ours = item.genres().singleOrNull() in was.put
                if (!ours) true
                else api.updateItem(id, item.withGenres(was.genres, lock = !was.locked)).isSuccessful.also { if (it) done++ }
            } catch (e: CancellationException) { throw e } catch (e: retrofit2.HttpException) {
                e.code() == 404 && answers() && server() == server
            } catch (_: Exception) { false }
            if (back) {
                left--
                runCatching { withContext(Dispatchers.IO) { originals.add(server, listOf(GenreOriginals.Note(id, back = true))) } }
            }
        }
        Restored(done, left)
    }

    /** Jellyfin itself answers (a proxy says «not found» to everything while it restarts). */
    private suspend fun answers(): Boolean = try { api.me(); true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }

    companion object {
        private const val GENRES = "Genres"

        internal fun JsonObject.genres(): List<String> = (this["Genres"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        internal fun JsonObject.lockedFields(): List<String> = (this["LockedFields"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

        /**
         * The song with [genres] and nothing else changed; [lock]: only the genres are locked. The
         * artists go empty: Jellyfin then keeps the ones it has. Sent back as it gives them, 10.11 would
         * write them in another order and drop one without a page of its own (read in its code, 23-dic).
         */
        internal fun JsonObject.withGenres(genres: List<String>, lock: Boolean): JsonObject {
            val locked = lockedFields().filter { it != GENRES } + (if (lock) listOf(GENRES) else emptyList())
            return JsonObject(
                this + mapOf(
                    "Genres" to JsonArray(genres.map { JsonPrimitive(it) }),
                    "GenreItems" to JsonArray(genres.map { buildJsonObject { put("Name", it) } }),
                    "LockedFields" to JsonArray(locked.map { JsonPrimitive(it) }),
                    "ArtistItems" to JsonNull,
                    "AlbumArtists" to JsonNull,
                ),
            )
        }
    }
}
