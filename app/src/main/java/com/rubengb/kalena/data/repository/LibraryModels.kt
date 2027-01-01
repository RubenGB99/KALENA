package com.rubengb.kalena.data.repository

import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song

enum class SongSort(val label: String, val sortBy: Array<String>, val descending: Boolean = false) {
    TITLE("Título", arrayOf(ItemQuery.NAME)),
    ARTIST("Artista", arrayOf(ItemQuery.ARTIST, ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX)),
    ALBUM("Álbum", arrayOf(ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX)),
    YEAR("Año", arrayOf(ItemQuery.PRODUCTION_YEAR, ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX), true),
    ADDED("Añadido recientemente", arrayOf(ItemQuery.DATE_CREATED, ItemQuery.NAME), true),
    DURATION("Duración", arrayOf(ItemQuery.RUNTIME, ItemQuery.NAME), true),
    PLAYS("Más escuchadas", arrayOf(ItemQuery.PLAY_COUNT, ItemQuery.NAME), true),
    RANDOM("Aleatorio", arrayOf(ItemQuery.RANDOM)),
    /** Style Material's «Recientes»: the last one heard first (not in Galaxy's menu). */
    RECENT("Recientes", arrayOf(ItemQuery.DATE_PLAYED, ItemQuery.NAME), true),
}

enum class AlbumSort(val label: String, val sortBy: Array<String>, val descending: Boolean = false) {
    TITLE("Título", arrayOf(ItemQuery.SORT_NAME)),
    ARTIST("Artista", arrayOf(ItemQuery.ALBUM_ARTIST, ItemQuery.SORT_NAME)),
    YEAR("Año", arrayOf(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME), true),
    ADDED("Añadido recientemente", arrayOf(ItemQuery.DATE_CREATED, ItemQuery.SORT_NAME), true),
    PLAYS("Más escuchados", arrayOf(ItemQuery.PLAY_COUNT, ItemQuery.SORT_NAME), true),
    RANDOM("Aleatorio", arrayOf(ItemQuery.RANDOM)),
    /** Style Material's «Recientes» (not in Galaxy's menu). */
    RECENT("Recientes", arrayOf(ItemQuery.DATE_PLAYED, ItemQuery.SORT_NAME), true),
}

enum class ArtistSort(val label: String, val sortBy: Array<String>, val descending: Boolean = false) {
    NAME("Nombre", arrayOf(ItemQuery.SORT_NAME)),
    ADDED("Añadido recientemente", arrayOf(ItemQuery.DATE_CREATED, ItemQuery.SORT_NAME), true),
    RANDOM("Aleatorio", arrayOf(ItemQuery.RANDOM)),
    /** Style Material's «Recientes» (not in Galaxy's menu). */
    RECENT("Recientes", arrayOf(ItemQuery.DATE_PLAYED, ItemQuery.SORT_NAME), true),
}

data class LibraryFilter(
    val search: String = "",
    val favoritesOnly: Boolean = false,
    val year: Int? = null,
) {
    val isActive: Boolean get() = favoritesOnly || year != null
}

/** One thing of the library for Biblioteca's «Todo» (3.13.0): [kind] «album», «artist» or «playlist». */
@kotlinx.serialization.Serializable
data class LibraryEntry(
    val kind: String, val id: String, val title: String, val by: String, val artwork: ArtworkRef?, val localCover: String? = null,
    /** When it came into the library and when a song of it was last heard (ms; 0: not known). */
    val added: Long = 0L, val heard: Long = 0L,
)

/** A shortcut in the home "quick access" grid. */
data class QuickItem(
    val id: String,
    val kind: ContextType,
    val title: String,
    val subtitle: String?,
    val artwork: ArtworkRef?,
    val localCover: String? = null,
)

/** Where the songs of a Sonora mix come from. Every source is a plain Jellyfin query. */
sealed interface MixSource {
    /** Random songs from the whole library. */
    data object Daily : MixSource
    /** Random songs among the user's favourites. */
    data object Favorites : MixSource
    /** Random songs from one or more genres (OR). */
    data class Genres(val ids: List<String>, val mood: Mood? = null) : MixSource
    /** Random songs released in a decade. */
    data class Decade(val startYear: Int) : MixSource
    /** «Tus mezclas» (22-dic): songs of a group of the user's artists of one style, and music like theirs. */
    data class Style(val artistIds: List<String>) : MixSource
    /** «Esenciales de…» (22-dic): an artist's most heard songs first, then the rest of theirs. */
    data class Essentials(val artistId: String) : MixSource
    /** «Radios para ti» (22-dic): Jellyfin's own Instant Mix from an artist or a song. */
    data class Radio(val itemId: String, val fromArtist: Boolean = false) : MixSource
    /** A genre of the library (Buscar, 22-dic): its songs at random. */
    data class Genre(val genreId: String) : MixSource
    /** Songs already chosen («Descubre en tu biblioteca»), in this order. */
    data class Songs(val ids: List<String>) : MixSource
}

/** A station of «Radios para ti»: an artist or a song the music starts from. */
data class RadioPick(
    val itemId: String,
    val title: String,
    val subtitle: String,
    val artwork: ArtworkRef?,
    val fromArtist: Boolean,
) {
    val mix: SmartMix get() = SmartMix("radio_$itemId", title, subtitle, MixSource.Radio(itemId, fromArtist), listOfNotNull(artwork))
}

/** A mix built on the fly from the user's own library (no invented recommendations). */
data class SmartMix(
    val key: String,
    val title: String,
    val subtitle: String,
    val source: MixSource,
    val covers: List<ArtworkRef> = emptyList(),
    val mood: Mood? = null,
)

/**
 * Moods are a transparent mapping of the genre tags found in the library; a mood only appears
 * when the library has matching genres, and it plays random songs from those genres. Since 2.35.0
 * (Rubén, 20-oct: «No Control» of One Direction in «Relax») a word of a genre has to be a whole
 * word («pop» is not in «k-pop»'s mood by chance), and a song that also has a genre of an
 * [opposites] mood stays out (a «Pop» song tagged «Acoustic» too is not for «Relax»).
 */
enum class Mood(val title: String, val keywords: List<String>) {
    ENERGY("Con energía", listOf("rock", "metal", "punk", "hardcore", "grunge", "drum and bass", "drum & bass", "dnb", "techno", "trance", "edm", "electro", "dubstep", "hip hop", "rap", "trap", "hard rock", "hardstyle")),
    PARTY("Fiesta", listOf("dance", "pop", "house", "disco", "reggaeton", "reggaetón", "latin", "latino", "urbano", "funk", "salsa", "cumbia", "bachata", "merengue", "dembow", "k-pop", "eurodance", "electropop")),
    CHILL("Relax", listOf("ambient", "chill", "chillout", "chill out", "lo-fi", "lofi", "downtempo", "acoustic", "acústico", "acústica", "new age", "bossa nova", "bossa", "easy listening", "trip hop", "meditation", "relaxing")),
    FOCUS("Concentración", listOf("classical", "clásica", "clasica", "instrumental", "soundtrack", "banda sonora", "score", "piano", "post-rock", "post rock", "minimal", "neoclassical", "neoclásica")),
    NOSTALGIA("Nostalgia", listOf("oldies", "60s", "70s", "80s", "90s", "classic rock", "rock clásico", "motown", "doo wop", "rock and roll", "rock & roll", "retro", "synthpop", "synth-pop", "new wave")),
    MELANCHOLY("Melancolía", listOf("blues", "folk", "singer-songwriter", "singer/songwriter", "cantautor", "emo", "slowcore", "shoegaze", "dream pop", "sadcore", "sad")),
    ROMANTIC("Romántico", listOf("r&b", "rnb", "soul", "romantic", "romántica", "romántico", "balada", "ballad", "baladas", "ballads", "bolero", "love songs")),
    NIGHT("De noche", listOf("jazz", "lounge", "neo soul", "synthwave", "darkwave", "deep house", "nu jazz", "trip hop"));

    /** Whether [genre] names this mood: one of its words or phrases, whole. */
    fun matches(genre: String): Boolean {
        val g = " ${words(genre)} "
        return keywords.any { g.contains(" ${words(it)} ") }
    }

    /**
     * Genres that never fit this mood: a song that also has one of them stays out of its mix. A
     * pop ballad is still romantic or sad, so for those only the loud and dancing genres count.
     */
    private val opposites: List<String>
        get() = when (this) {
            CHILL, FOCUS, NIGHT -> ENERGY.keywords + PARTY.keywords
            ROMANTIC, MELANCHOLY -> ENERGY.keywords + DANCING
            ENERGY -> CHILL.keywords + FOCUS.keywords
            PARTY -> CHILL.keywords + FOCUS.keywords + MELANCHOLY.keywords
            NOSTALGIA -> emptyList()
        }

    /** Whether a song with these [genres] belongs in this mood's mix. */
    fun fits(genres: List<String>): Boolean {
        val all = genres.map { " ${words(it)} " }
        return genres.any(::matches) && all.none { g -> opposites.any { g.contains(" ${words(it)} ") } }
    }

    private companion object {
        /** The party genres that are only for dancing (not pop or latin, which also have ballads). */
        val DANCING = listOf("dance", "house", "disco", "reggaeton", "reggaetón", "dembow", "eurodance", "edm", "techno", "trance")

        /** «Hip-Hop / R&B» → «hip hop r b»: words only, for whole-word matching. */
        fun words(text: String): String =
            text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    }
}

data class DecadePick(val startYear: Int, val albums: List<Album>) {
    val label: String get() = if (startYear >= 2000) "Los ${startYear}" else "Los ${startYear % 100}"
}

data class HomeFeed(
    val quickAccess: List<QuickItem> = emptyList(),
    val smartMixes: List<SmartMix> = emptyList(),
    val forgotten: List<Album> = emptyList(),
    val undiscovered: List<Album> = emptyList(),
    val decade: DecadePick? = null,
    val recentSongs: List<Song> = emptyList(),
    val recentAlbums: List<Album> = emptyList(),
    val recentArtists: List<Artist> = emptyList(),
    val recentlyAdded: List<Album> = emptyList(),
    val favoriteSongs: List<Song> = emptyList(),
    val favoriteAlbums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val mostPlayed: List<Song> = emptyList(),
    val rediscover: List<Album> = emptyList(),
    /** 22-dic, Inicio «tipo app de streaming» (see [ForYou]). */
    val newForYou: List<Album> = emptyList(),
    val essentials: List<Artist> = emptyList(),
    val radios: List<RadioPick> = emptyList(),
    val forgottenFavorites: List<Song> = emptyList(),
    val discover: SmartMix? = null,
) {
    val isEmpty: Boolean
        get() = recentSongs.isEmpty() && recentlyAdded.isEmpty() && playlists.isEmpty() && rediscover.isEmpty() &&
            favoriteAlbums.isEmpty() && favoriteSongs.isEmpty()
}

/** Summary of the verified technical quality of an album's tracks. */
data class AlbumQuality(
    val label: String,
    val detail: String?,
    /** At least one of its songs is in Dolby Atmos. */
    val atmos: Boolean = false,
    /** All its songs alike: one of them, for the quality tag ([com.rubengb.kalena.ui.components.QualityTag]). */
    val file: FileAudioInfo? = null,
    /** Not all alike, but all Hi-Res / all lossless (the tag's logo or disc). */
    val allHiRes: Boolean = false,
    val allLossless: Boolean = false,
)

data class AlbumDetail(
    val album: Album,
    val songs: List<Song>,
    val discCount: Int,
    val quality: AlbumQuality?,
    val moreFromArtist: List<Album>,
    /** The file of each song (by its id), for «Calidad mixta» (Rubén, 15-oct). */
    val songFiles: Map<String, FileAudioInfo> = emptyMap(),
    /** Albums like this one, only for short albums with little «Más de» (Jorge, 1-ene: the empty card on the tablet). */
    val similar: List<Album> = emptyList(),
)

data class ArtistDetail(
    val artist: Artist,
    val topSongs: List<Song>,
    val albums: List<Album>,
    val singlesAndEps: List<Album>,
    val appearsOn: List<Album>,
    val similar: List<Artist>,
    /** The artist's song added last to Jellyfin, for the card under the photo. */
    val latest: Song? = null,
    /** The artist's album (not a single or EP) added last, for the card beside the song's. */
    val latestAlbum: Album? = null,
)

data class PlaylistDetail(val playlist: Playlist, val songs: List<Song>)

data class SongDetail(val song: Song, val file: FileAudioInfo?, val album: Album?, val sizeBytes: Long?)

data class SearchResults(
    val query: String,
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    /** The artist it was most likely about, for the best match (3.19.20); null: a song, or not known. */
    val topArtist: Artist? = null,
    /** Whether [topArtist] was looked for: the best match is a song when there is none. */
    val ranked: Boolean = false,
) {
    /** The artist of the best match, else its first song. */
    fun bestArtist(): Artist? = topArtist ?: if (ranked && songs.isNotEmpty()) null
        else artists.firstOrNull { it.name.lowercase().startsWith(query.trim().lowercase()) }

    val isEmpty: Boolean
        get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}


/**
 * Buscar «tipo app de streaming» (Rubén, 22-dic): a genre or a decade of the library, with up to
 * four covers of what is heard most in it and how many songs it has. [kind] «genre» or «decade»
 * ([id] the genre's id, or the decade's first year).
 */
data class ExploreItem(val kind: String, val id: String, val title: String, val covers: List<ArtworkRef?>, val count: Int = 0) {
    val key: String get() = "explore:$kind:$id"
}

/** A genre's or decade's page: what is heard most in it, its albums and its artists. */
data class ExplorePage(
    val songs: List<Song>, val albums: List<Album>, val artists: List<Artist>, val count: Int,
    /** What «Reproducir» plays, in order: the most heard (up to 60). */
    val all: List<Song> = songs,
)
