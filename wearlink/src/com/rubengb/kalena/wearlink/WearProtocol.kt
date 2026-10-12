package com.rubengb.kalena.wearlink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the watch and the phone say to each other (Kalena for Galaxy Watch, phase 1, 2.18.0).
 * One file for both apps, so they always speak the same language. The watch asks; the phone
 * answers with a [WearResponse] (JSON), or the cover's bytes for [WearPaths.ART]. Only names and
 * Jellyfin ids travel; nothing secret (no addresses, no tokens).
 */
object WearPaths {
    const val PREFIX = "/kalena"
    const val PLAYLISTS = "/kalena/playlists"
    const val SEARCH = "/kalena/search"
    const val PLAY = "/kalena/play"
    const val CONTROL = "/kalena/control"
    const val STATE = "/kalena/state"
    const val ART = "/kalena/art"

    /** Declared by the phone app (res/values/wear.xml): where the watch finds Kalena. */
    const val PHONE_CAPABILITY = "kalena_phone"
}

/** Kinds of things the watch can play. */
object WearKind {
    const val PLAYLIST = "playlist"
    const val ALBUM = "album"
    const val ARTIST = "artist"
    const val SONG = "song"
}

/** Controls from the watch. */
object WearAction {
    const val TOGGLE = "toggle"
    const val NEXT = "next"
    const val PREVIOUS = "previous"
    const val SHUFFLE = "shuffle"
    const val REPEAT = "repeat"
    const val FAVORITE = "favorite"
    const val SLEEP_MINUTES = "sleep"
    const val SLEEP_END_OF_SONG = "sleepEndOfSong"
    const val SLEEP_OFF = "sleepOff"
}

@Serializable
data class WearPlaylist(val id: String, val name: String)

/** A search result or something to play: [kind] from [WearKind]. */
@Serializable
data class WearItem(val kind: String, val id: String, val title: String, val subtitle: String? = null)

@Serializable
data class WearSearchResults(
    val query: String,
    val artists: List<WearItem> = emptyList(),
    val albums: List<WearItem> = emptyList(),
    val playlists: List<WearItem> = emptyList(),
    val songs: List<WearItem> = emptyList(),
)

@Serializable
data class WearSearchRequest(val query: String)

@Serializable
data class WearPlayRequest(val item: WearItem)

@Serializable
data class WearControl(val action: String, val minutes: Int? = null)

/** What is playing on the phone. [repeat]: 0 off, 1 the song, 2 all. */
@Serializable
data class WearState(
    val songId: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val isPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Int = 0,
    val favorite: Boolean = false,
    val contextKind: String? = null,
    val contextId: String? = null,
    val contextTitle: String? = null,
    /** «Temporizador de apagado»: minutes left, or at the end of the song. */
    val sleepMinutesLeft: Int? = null,
    val sleepEndOfSong: Boolean = false,
    /** Changes when the cover changes: the watch asks for it again only then. */
    val artKey: String? = null,
)

@Serializable
data class WearResponse(
    /** Something the person can read on the watch when the phone could not do it. */
    val error: String? = null,
    val playlists: List<WearPlaylist>? = null,
    val results: WearSearchResults? = null,
    val state: WearState? = null,
)

/** The JSON both sides use. */
val WearJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
