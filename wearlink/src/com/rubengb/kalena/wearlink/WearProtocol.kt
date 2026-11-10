package com.rubengb.kalena.wearlink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the watch and the phone say to each other (Kalena for Galaxy Watch, phase 1, 2.18.0).
 * One file for both apps, so they always speak the same language. The watch asks; the phone
 * answers with a [WearResponse] (JSON), or the cover's bytes for [WearPaths.ART]. Only names and
 * Jellyfin ids travel; nothing secret (no addresses, no tokens), except in [WearPaths.HANDOFF]
 * (watch 1.7.0): the music passes to the watch's speaker, so the watch gets the server's address
 * and the session's header to ask Jellyfin itself. Wear OS's channel between the two is encrypted;
 * the watch keeps them only in memory while it plays and never writes them anywhere.
 */
object WearPaths {
    const val PREFIX = "/kalena"
    const val PLAYLISTS = "/kalena/playlists"
    const val SEARCH = "/kalena/search"
    const val PLAY = "/kalena/play"
    const val CONTROL = "/kalena/control"
    const val STATE = "/kalena/state"
    const val ART = "/kalena/art"
    /** A playlist's songs, a page at a time (1.1.0). */
    const val PLAYLIST = "/kalena/playlist"
    /**
     * An artist's songs, a page at a time ([WearPageRequest] with the artist's id): every song,
     * also where they only take part, by album from the newest (watch 1.4.0).
     */
    const val ARTIST = "/kalena/artist"
    /**
     * An album's songs in the album's order, a page at a time ([WearPageRequest] with the album's
     * id), each with its track and disc number (watch 1.5.0).
     */
    const val ALBUM = "/kalena/album"
    /**
     * The phone's queue: the song playing, then the next ones in order, a page at a time
     * ([WearPageRequest], id unused), each with its [WearItem.queueIndex] (watch 1.5.0).
     */
    const val QUEUE = "/kalena/queue"
    /** The cover of a playlist, album, artist or song, small (1.1.0). */
    const val COVER = "/kalena/cover"

    /**
     * The phone tells the watch when music starts or stops ([WearNowPlaying], watch 1.2.0): the
     * watch then shows Kalena's icon on its face while it plays. The only message that goes
     * from the phone to the watch without being asked.
     */
    const val NOW_PLAYING = "/kalena/nowplaying"

    /**
     * The phone sends the whole [WearState] the moment something changes (song, play/pause,
     * shuffle, repeat, heart, volume…: watch 1.3.0, Jorge's note): a direct message, so it
     * arrives at once instead of when the watch next asks.
     */
    const val STATE_NOW = "/kalena/statenow"

    /**
     * The music passes to the watch's own speaker (watch 1.7.0): the phone pauses and answers with
     * a [WearHandoff] (what plays and what comes next, where it was, and how to ask Jellyfin).
     */
    const val HANDOFF = "/kalena/handoff"

    /**
     * The watch's start by sections (watch 1.8.0, Rubén, 21-oct): the phone's playlists, mixes,
     * moods and what played lately, each with its title ([WearHome]).
     */
    const val HOME = "/kalena/home"

    /**
     * «Añadir a lista» (watch 1.8.0): where the song [WearSongRequest.songId] is now (favourites
     * and each playlist, [WearSaved]).
     */
    const val SAVED = "/kalena/saved"

    /** «Añadir a lista» → «Hecho» (watch 1.8.0): the song in and out of favourites and playlists ([WearSave]). */
    const val SAVE = "/kalena/save"

    /**
     * «Reproducir en…» (watch 1.8.0, Jorge's note of 21-oct, 2B): the phone and the other devices
     * Kalena can play on (Kalena Connect: tablet, TV or PC with Jellyfin…), [WearDevice].
     */
    const val DEVICES = "/kalena/devices"

    /** The music moves to the device [WearPlayOn.id] ([WearDevice.PHONE]: back to the phone itself). */
    const val PLAY_ON = "/kalena/playon"

    /**
     * The watch's own session in Jellyfin (watch 1.8.0, Jorge's note of 21-oct, 2A): the
     * addresses of the server ([WearServers], nothing secret), so the watch can ask for a «Quick
     * Connect» code itself.
     */
    const val SERVERS = "/kalena/servers"

    /**
     * The phone approves the watch's «Quick Connect» code ([WearAuthorize]) with its own session:
     * the watch then gets its own access, with no password ever on it.
     */
    const val AUTHORIZE = "/kalena/authorize"

    /**
     * «Tu biblioteca» on the watch (1.8.0): the artists or the albums A–Z, a page at a time
     * ([WearPageRequest] with id [LIBRARY_ARTISTS] or [LIBRARY_ALBUMS]; the page's songs are the items).
     */
    const val LIBRARY = "/kalena/library"
    const val LIBRARY_ARTISTS = "artists"
    const val LIBRARY_ALBUMS = "albums"

    /** Declared by the phone app (res/values/wear.xml): where the watch finds Kalena. */
    const val PHONE_CAPABILITY = "kalena_phone"

    /** Declared by the watch app (wear/res/values/wear.xml): where the phone finds Kalena on the watch. */
    const val WATCH_CAPABILITY = "kalena_watch"
}

/** Kinds of things the watch can play. */
object WearKind {
    const val PLAYLIST = "playlist"
    const val ALBUM = "album"
    const val ARTIST = "artist"
    const val SONG = "song"
    /** One of the phone's mixes of Inicio (watch 1.8.0): played at once, built by the phone. */
    const val MIX = "mix"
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
    /** The phone's music volume, a step up or down (the watch's bezel, 1.1.0). */
    const val VOLUME_UP = "volumeUp"
    const val VOLUME_DOWN = "volumeDown"
    /** To [WearControl.positionMs] in the song (dragging the ring around play, 1.3.0). */
    const val SEEK = "seek"
    /** With nothing loaded: the last song, where it was and with the same queue (1.3.0). */
    const val RESUME = "resume"
    /** To the song at [WearControl.queueIndex] of the queue (the watch's queue, 1.5.0). */
    const val SKIP_TO = "skipTo"
    /** The phone's music volume to [WearControl.volumeStep] at once (the volume's arc, watch 1.6.0). */
    const val VOLUME_SET = "volumeSet"
    /**
     * Back to the phone from the watch's speaker (watch 1.7.0): the song at
     * [WearControl.queueIndex] of the phone's queue, from [WearControl.positionMs], playing.
     */
    const val PLAY_AT = "playAt"
}

/** How the watch looks, the same as the phone's player ([WearState.style], watch 1.6.0). */
object WearStyle {
    const val IMMERSIVE = "IMMERSIVE"
    const val GALAXY = "GALAXY"
}

@Serializable
data class WearPlaylist(val id: String, val name: String, val songCount: Int? = null)

/**
 * A search result or something to play: [kind] from [WearKind]. A song of an album has its
 * [track] and [disc] numbers; a song of the queue its [queueIndex] (1.5.0).
 */
@Serializable
data class WearItem(
    val kind: String,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val queueIndex: Int? = null,
)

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

/**
 * Plays [item]; a playlist from its song [startIndex], or shuffled. An artist with [newestFirst]:
 * in the order of their screen on the watch (by album, the newest first), from [startIndex].
 */
@Serializable
data class WearPlayRequest(val item: WearItem, val startIndex: Int = 0, val shuffle: Boolean = false, val newestFirst: Boolean = false)

/** A page of the songs of the playlist [id]. */
@Serializable
data class WearPageRequest(val id: String, val start: Int = 0, val limit: Int = 40)

/** Songs [start]… of the playlist [id], in its order in Jellyfin; [total] songs, [durationMs] in all. */
@Serializable
data class WearSongPage(
    val id: String,
    val start: Int,
    val total: Int,
    val durationMs: Long = 0,
    val songs: List<WearItem> = emptyList(),
)

/** The cover of a [WearItem] ([kind], [id]) about [size] pixels wide. */
@Serializable
data class WearCoverRequest(val kind: String, val id: String, val size: Int = 120)

@Serializable
data class WearControl(
    val action: String,
    val minutes: Int? = null,
    val positionMs: Long? = null,
    val queueIndex: Int? = null,
    val volumeStep: Int? = null,
)

/** The last song that played, kept by the phone (and the watch) for when nothing is loaded (1.3.0). */
@Serializable
data class WearLast(
    val songId: String,
    val title: String? = null,
    val artist: String? = null,
    val artKey: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val contextTitle: String? = null,
)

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
    /** Where the song is and how long it is, when the phone answered (the watch moves on from it). */
    val positionMs: Long = 0,
    /**
     * When the phone read [positionMs] (its clock, ms since 1970): the watch counts on from that
     * moment, not from when the message arrived (Jorge's note of 16-oct, point 13; watch 1.6.0).
     */
    val positionAt: Long = 0,
    val durationMs: Long = 0,
    /** The phone's music volume, 0 to 1. */
    val volume: Float? = null,
    /** The volume in the phone's own steps, 0 to [volumeMax] (so the watch knows the ends exactly, 1.3.0). */
    val volumeStep: Int? = null,
    val volumeMax: Int? = null,
    /** The Bluetooth speaker or headphones the music comes out of, when one is (1.3.0). */
    val output: String? = null,
    /** Nothing loaded ([songId] null): the last song, to show it paused and resume it (1.3.0). */
    val last: WearLast? = null,
    /** The cover's colour (ARGB), once the phone knows it: shown while the cover arrives (1.5.0). */
    val artColor: Int? = null,
    /**
     * The colour of the phone's progress bar for this cover (ARGB, its palette's first bar), so the
     * watch's ring has the same (Jorge, 10-nov). Older phones send none: the watch makes its own.
     */
    val accentColor: Int? = null,
    /**
     * The phone's «Paleta de colores» (ARGB, its first colour; with «Según la portada», the cover's),
     * for the watch's accent (Jorge, 10-nov). None: Kalena's own teal.
     */
    val appAccent: Int? = null,
    /**
     * The phone's player style ([WearStyle]): the watch looks the same (Jorge's note of 16-oct,
     * point 12; watch 1.6.0). Older phones send none: the watch keeps the last it knew.
     */
    val style: String? = null,
    /**
     * The phone controls another device where the music plays (Kalena Connect, watch 1.8.0): its
     * name and kind ([WearDevice.kind]); null: it plays on the phone itself.
     */
    val device: String? = null,
    val deviceKind: String? = null,
)

/** A song of a [WearHandoff]: [queueIndex] is its place in the phone's queue (to come back). */
@Serializable
data class WearHandoffSong(
    val id: String,
    val title: String,
    val artist: String? = null,
    val artKey: String? = null,
    val durationMs: Long = 0,
    val queueIndex: Int = 0,
)

/**
 * What the watch needs to go on with the music on its own speaker (watch 1.7.0): the song playing
 * and the next ones ([songs], the first one playing, from [positionMs]), the server's [server]
 * address and the [authorization] header of the phone's session, and the [deviceId] it uses. Kept
 * by the watch only in memory.
 */
@Serializable
data class WearHandoff(
    val server: String,
    val authorization: String,
    val deviceId: String,
    val songs: List<WearHandoffSong>,
    val positionMs: Long = 0,
    val contextTitle: String? = null,
    val shuffle: Boolean = false,
    val repeat: Int = 0,
)

/** A section of the watch's start (watch 1.8.0): its [title] and what is in it. */
@Serializable
data class WearSection(val title: String, val items: List<WearItem> = emptyList())

/** The watch's start by sections (watch 1.8.0). */
@Serializable
data class WearHome(val sections: List<WearSection> = emptyList())

@Serializable
data class WearSongRequest(val songId: String)

/** A playlist the song can go in, and whether it is there now. */
@Serializable
data class WearSavedIn(val id: String, val name: String, val inside: Boolean = false)

/** Where the song [songId] is: favourites ([favorite]) and each playlist, in the phone's order. */
@Serializable
data class WearSaved(
    val songId: String,
    val favorite: Boolean = false,
    val playlists: List<WearSavedIn> = emptyList(),
    /** The person turned favourites off on the phone: the row is not offered. */
    val favoritesOn: Boolean = true,
)

/** The song [songId] in favourites or not ([favorite], null: unchanged), into [add] and out of [remove]. */
@Serializable
data class WearSave(
    val songId: String,
    val favorite: Boolean? = null,
    val add: List<String> = emptyList(),
    val remove: List<String> = emptyList(),
)

/**
 * A device the music can play on (watch 1.8.0): its [id] (the phone is [PHONE]), its name, what it
 * is ([kind]: phone, tablet, tv, computer, speaker or other, for its icon) and whether the music
 * plays there now ([active]).
 */
@Serializable
data class WearDevice(val id: String, val name: String, val kind: String = "other", val active: Boolean = false) {
    companion object {
        const val PHONE = "phone"
    }
}

@Serializable
data class WearPlayOn(val id: String)

/** The server's addresses, the one at home first (watch 1.8.0); the user's name to show. */
@Serializable
data class WearServers(val urls: List<String> = emptyList(), val userName: String? = null)

@Serializable
data class WearAuthorize(val code: String)

/** Whether music plays on the phone now, and what (for the watch face's icon). */
@Serializable
data class WearNowPlaying(val playing: Boolean, val title: String? = null, val artist: String? = null)

@Serializable
data class WearResponse(
    /** Something the person can read on the watch when the phone could not do it. */
    val error: String? = null,
    val playlists: List<WearPlaylist>? = null,
    val results: WearSearchResults? = null,
    val state: WearState? = null,
    val page: WearSongPage? = null,
    /** [WearPaths.HANDOFF]'s answer (watch 1.7.0). */
    val handoff: WearHandoff? = null,
    /** [WearPaths.HOME]'s answer (watch 1.8.0). */
    val home: WearHome? = null,
    /** [WearPaths.SERVERS]'s answer (watch 1.8.0). */
    val servers: WearServers? = null,
    /** [WearPaths.DEVICES]'s answer (watch 1.8.0). */
    val devices: List<WearDevice>? = null,
    /** [WearPaths.SAVED]'s answer (watch 1.8.0). */
    val saved: WearSaved? = null,
)

/** The JSON both sides use. */
val WearJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
