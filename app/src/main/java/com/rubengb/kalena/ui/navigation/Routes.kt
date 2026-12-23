package com.rubengb.kalena.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SearchRoute
@Serializable data class LibraryRoute(val search: String? = null)
@Serializable data object ProfileRoute
/** [category] = a [com.rubengb.kalena.ui.settings.SettingsCategory] name, or null for the list of categories. */
/** [focus]: the option a search of «Ajustes» led to (3.6.20): the section scrolls to it and lights it up. */
@Serializable data class SettingsRoute(val category: String? = null, val focus: String? = null)
@Serializable data object EqualizerRoute
/** Perfil → «Actualizaciones»: state of the app and history of versions. */
@Serializable data object UpdatesRoute
/**
 * Perfil → «Estadísticas de escucha» (3.1.0). [start] null: the current period, whose week, month
 * or year can be chosen ([kind] the one shown first); otherwise the earlier period of [kind] that
 * begins on [start] (ISO date).
 */
@Serializable data class StatsRoute(val kind: String = "WEEK", val start: String? = null)
/** One of its lists: [section] MINUTES, SONGS, ARTISTS or ALBUMS, of the period of [kind] from [start]. */
@Serializable data class StatsListRoute(val section: String, val kind: String, val start: String)
@Serializable data class AlbumRoute(val id: String)
@Serializable data class ArtistRoute(val id: String)
@Serializable data class PlaylistRoute(val id: String)
@Serializable data class SongRoute(val id: String)
/** Buscar (22-dic): a genre or decade of the library ([kind] «genre» or «decade», [id] its id or first year). */
@Serializable data class ExploreRoute(val kind: String, val id: String, val title: String)
/** Every song of a genre or decade («Ver todas», 3.12.5). */
@Serializable data class ExploreSongsRoute(val kind: String, val id: String, val title: String)

// Library sections that can be pinned to the tab bar.
@Serializable data object SongsRoute
@Serializable data object AlbumsRoute
@Serializable data object ArtistsRoute
@Serializable data object PlaylistsRoute
@Serializable data object FavoritesRoute
/** Material's «Favoritas» playlist (its card and pin in Biblioteca): the favourite songs as a page. */
@Serializable data object FavoriteSongsRoute
@Serializable data object OfflineRoute
/** Radio (Jorge's list of 26-oct): the stations added in Ajustes → Radio. */
@Serializable data object RadioRoute

/** "Identificar canción" (song identification), opened as a page from its fixed tab. */
@Serializable data object IdentifyRoute

/** Main screen of the car mode (playlists). */
@Serializable data object CarHomeRoute

/** Car mode (3.6.30): «Sonando», the song playing with big buttons. */
@Serializable data object CarNowPlayingRoute

/** Car mode (3.6.30): «Recientes», the albums heard last. */
@Serializable data object CarRecentRoute

/** The car's «Biblioteca»: albums and artists (Jorge, 8-dic). */
@Serializable data object CarLibraryRoute
