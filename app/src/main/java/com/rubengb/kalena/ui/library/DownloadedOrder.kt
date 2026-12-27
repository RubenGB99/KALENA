package com.rubengb.kalena.ui.library

import com.rubengb.kalena.data.repository.AlbumSort
import com.rubengb.kalena.data.repository.SongSort
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.offline.OfflineCollection

/* «Descargadas», in both styles (3.17.0): searched and ordered with what the phone knows. */

/** Names in their order, as Biblioteca's «Todo»: case and accents aside. */
internal val spanish: Comparator<String> = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("es")).apply { strength = java.text.Collator.PRIMARY }.let { c -> Comparator { a, b -> c.compare(a, b) } }

internal fun Song.matches(query: String) = query.isEmpty() || title.contains(query, ignoreCase = true) || artistLine.contains(query, ignoreCase = true) || album.orEmpty().contains(query, ignoreCase = true)

/** The order «Descargadas» follows for the one chosen: the same when the phone knows enough for it. */
internal fun downloadedOrder(sort: SongSort): SongSort = when (sort) {
    SongSort.TITLE, SongSort.ARTIST, SongSort.ALBUM, SongSort.YEAR, SongSort.DURATION -> sort
    else -> SongSort.ARTIST
}

internal fun downloadedOrder(sort: AlbumSort): AlbumSort = if (sort == AlbumSort.ARTIST) sort else AlbumSort.TITLE

/** [songs] (by artist, album and track, as they come) in the order chosen. */
internal fun downloadedInOrder(songs: List<Song>, sort: SongSort): List<Song> = when (downloadedOrder(sort)) {
    SongSort.TITLE -> songs.sortedWith(compareBy(spanish) { it.title.trim() })
    SongSort.ALBUM -> songs.sortedWith(compareBy<Song, String>(spanish) { it.album.orEmpty().trim() }.thenBy { it.discNumber ?: 1 }.thenBy { it.trackNumber ?: 0 })
    SongSort.YEAR -> songs.sortedByDescending { it.year ?: 0 }
    SongSort.DURATION -> songs.sortedByDescending { it.durationMs }
    else -> songs
}

/** The [type] ones downloaded that match [query], in the order chosen (albums) or as given (playlists). */
internal fun List<OfflineCollection>.found(type: OfflineCollection.Type, query: String, sort: AlbumSort): List<OfflineCollection> {
    val l = filter { it.type == type && (it.title.contains(query, ignoreCase = true) || (type == OfflineCollection.Type.ALBUM && it.subtitle.orEmpty().contains(query, ignoreCase = true))) }
    if (type != OfflineCollection.Type.ALBUM) return l
    val byName = compareBy<OfflineCollection, String>(spanish) { it.title.trim() }
    return l.sortedWith(if (downloadedOrder(sort) == AlbumSort.ARTIST) compareBy<OfflineCollection, String>(spanish) { it.subtitle.orEmpty().trim() }.then(byName) else byName)
}
