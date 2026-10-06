package com.rubengb.kalena.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.Collator
import java.util.Locale

/** How the songs of a playlist are shown (and played from the list). */
enum class PlaylistSort(val label: String) {
    /** The playlist's own order (the one saved in Jellyfin). */
    CUSTOM("Orden personalizado"),
    TITLE("Título"),
    ARTIST("Artista"),
    ALBUM("Álbum"),
    /** Newest entries first: songs are added at the end of a playlist, so its order reversed. */
    RECENT("Añadidas recientemente");

    fun apply(songs: List<Song>): List<Song> {
        val text = Collator.getInstance(Locale("es", "ES")).apply { strength = Collator.PRIMARY }
        val byAlbumOrder = compareBy<Song> { it.discNumber ?: 0 }.thenBy { it.trackNumber ?: 0 }
        return when (this) {
            CUSTOM -> songs
            TITLE -> songs.sortedWith(compareBy(text) { it.title })
            ARTIST -> songs.sortedWith(compareBy<Song, String>(text) { it.artistLine }.thenBy(text) { it.album.orEmpty() }.then(byAlbumOrder))
            ALBUM -> songs.sortedWith(compareBy<Song, String>(text) { it.album.orEmpty() }.then(byAlbumOrder))
            RECENT -> songs.reversed()
        }
    }
}

private val Context.playlistSortStore: DataStore<Preferences> by preferencesDataStore(name = "playlist_sort")

/** The order chosen for each playlist, kept until another one is chosen. */
class PlaylistSortStore(context: Context) {

    private val dataStore = context.applicationContext.playlistSortStore

    fun sort(playlistId: String): Flow<PlaylistSort> = dataStore.data.map { prefs ->
        prefs[key(playlistId)]?.let { name -> PlaylistSort.entries.firstOrNull { it.name == name } } ?: PlaylistSort.CUSTOM
    }

    suspend fun set(playlistId: String, sort: PlaylistSort) {
        dataStore.edit { prefs ->
            if (sort == PlaylistSort.CUSTOM) prefs.remove(key(playlistId)) else prefs[key(playlistId)] = sort.name
        }
    }

    private fun key(playlistId: String) = stringPreferencesKey("sort_$playlistId")
}
