package com.rubengb.sonora.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SearchRoute
@Serializable data class LibraryRoute(val search: String? = null)
@Serializable data object ProfileRoute
/** [category] = a [com.rubengb.sonora.ui.settings.SettingsCategory] name, or null for the list of categories. */
@Serializable data class SettingsRoute(val category: String? = null)
@Serializable data object EqualizerRoute
@Serializable data class AlbumRoute(val id: String)
@Serializable data class ArtistRoute(val id: String)
@Serializable data class PlaylistRoute(val id: String)
@Serializable data class GenreRoute(val id: String, val name: String)
@Serializable data class SongRoute(val id: String)

// Library sections that can be pinned to the tab bar.
@Serializable data object SongsRoute
@Serializable data object AlbumsRoute
@Serializable data object ArtistsRoute
@Serializable data object GenresRoute
@Serializable data object PlaylistsRoute
@Serializable data object FavoritesRoute
@Serializable data object OfflineRoute

/** Main screen of the car mode (playlists). */
@Serializable data object CarHomeRoute
