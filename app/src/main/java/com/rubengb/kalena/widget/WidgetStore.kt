package com.rubengb.kalena.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What the home-screen widget shows (Jorge's note of 16-oct, point 14), kept on the device so it
 * is there even when Kalena is not running: the song (or the last one heard), whether it plays,
 * the cover's colour and the last playlists used. Pictures are small files next to it.
 */
internal object WidgetStore {
    @Serializable
    data class Song(
        val id: String,
        val title: String,
        val artist: String,
        val playing: Boolean,
        val colour: Int,
        /** What it plays from (a playlist or an album): shown and opened by the widget (Rubén, 19-oct). */
        val contextKind: String? = null,
        val contextId: String? = null,
        val contextName: String? = null,
        /** The cover saved for it ([coverFile]): saved again when it changes in Jellyfin. */
        val art: String? = null,
    )

    @Serializable
    data class Playlist(val id: String, val name: String)

    private val json = Json { ignoreUnknownKeys = true }
    private fun dir(context: Context) = File(context.filesDir, "widget").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun song(context: Context): Song? = runCatching {
        prefs(context).getString("song", null)?.let { json.decodeFromString(Song.serializer(), it) }
    }.getOrNull()

    fun saveSong(context: Context, song: Song) {
        prefs(context).edit().putString("song", json.encodeToString(Song.serializer(), song)).apply()
        changes.update { it + 1 }
    }

    /**
     * Goes up on every change of the song (playing or paused too) or the playlists. Glance keeps a
     * widget it has just drawn alive for a while and, then, asking it to update only re-reads its
     * own state, not this: it stayed on «pause» after a pause (Rubén, 21-oct). The widget watches
     * this and draws itself again.
     */
    val changes = kotlinx.coroutines.flow.MutableStateFlow(0L)

    fun playlists(context: Context): List<Playlist> = runCatching {
        prefs(context).getString("playlists", null)?.let { json.decodeFromString(ListSerializer(Playlist.serializer()), it) }
    }.getOrNull().orEmpty()

    fun savePlaylists(context: Context, list: List<Playlist>) {
        prefs(context).edit().putString("playlists", json.encodeToString(ListSerializer(Playlist.serializer()), list)).apply()
        changes.update { it + 1 }
    }

    /** The playlists played from lately, newest first. */
    fun recentPlaylistIds(context: Context): List<String> =
        prefs(context).getString("recent", null)?.split(',')?.filter { it.isNotBlank() }.orEmpty()

    fun usedPlaylist(context: Context, id: String) {
        val list = (listOf(id) + recentPlaylistIds(context).filter { it != id }).take(MAX_PLAYLISTS)
        prefs(context).edit().putString("recent", list.joinToString(",")).apply()
    }

    fun coverFile(context: Context) = File(dir(context), "cover.png")
    /** The cover of the playlist or album it plays from. */
    fun contextCoverFile(context: Context) = File(dir(context), "context.png")
    fun playlistCoverFile(context: Context, id: String) = File(dir(context), "pl-${id.take(40)}.png")

    /**
     * The picture in [file], decoded once while unchanged: the same Bitmap for every size the
     * widget is drawn at, so Android sends it once and not once per size (it has a memory limit).
     */
    fun bitmap(file: File): Bitmap? {
        if (!file.exists()) {
            decoded.remove(file.path)
            return null
        }
        val stamp = file.lastModified() to file.length()
        decoded[file.path]?.let { (at, bmp) -> if (at == stamp) return bmp }
        val bmp = runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() ?: return null
        decoded[file.path] = stamp to bmp
        return bmp
    }

    private val decoded = java.util.concurrent.ConcurrentHashMap<String, Pair<Pair<Long, Long>, Bitmap>>()

    fun saveBitmap(file: File, bitmap: Bitmap) {
        decoded.remove(file.path)
        runCatching { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    const val MAX_PLAYLISTS = 10
}
