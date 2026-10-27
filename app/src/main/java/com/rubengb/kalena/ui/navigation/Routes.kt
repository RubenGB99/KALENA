package com.rubengb.kalena.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SearchRoute
@Serializable data class LibraryRoute(val search: String? = null)
@Serializable data object ProfileRoute
/** [category] = a [com.rubengb.kalena.ui.settings.SettingsCategory] name, or null for the list of categories. */
@Serializable data class SettingsRoute(val category: String? = null)
@Serializable data object EqualizerRoute
/** Perfil → «Actualizaciones»: state of the app and history of versions. */
@Serializable data object UpdatesRoute
@Serializable data class AlbumRoute(val id: String)
@Serializable data class ArtistRoute(val id: String)
@Serializable data class PlaylistRoute(val id: String)
@Serializable data class SongRoute(val id: String)

// Library sections that can be pinned to the tab bar.
@Serializable data object SongsRoute
@Serializable data object AlbumsRoute
@Serializable data object ArtistsRoute
@Serializable data object PlaylistsRoute
@Serializable data object FavoritesRoute
@Serializable data object OfflineRoute
/** Radio (Jorge's list of 26-oct): the stations added in Ajustes → Radio. */
@Serializable data object RadioRoute

/** Inmersivo's Biblioteca → one of its sections ([com.rubengb.kalena.ui.library.LibraryShelf]'s name), pushed over it. */
@Serializable data class LibrarySectionRoute(val shelf: String)
/** Inmersivo's Biblioteca → «Descargadas», pushed over it (the downloads page with a back button). */
@Serializable data object DownloadsRoute
/** Inmersivo's Buscar → a genre (its name as Apple Music has it), pushed over it. */
@Serializable data class GenreRoute(val genre: String)

/** "Identificar canción" (song identification), opened as a page from its fixed tab. */
@Serializable data object IdentifyRoute

/** Main screen of the car mode (playlists). */
@Serializable data object CarHomeRoute
