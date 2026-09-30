package com.rubengb.sonora.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SearchRoute
@Serializable data class LibraryRoute(val search: String? = null)
@Serializable data object ProfileRoute
@Serializable data object SettingsRoute
@Serializable data object EqualizerRoute
@Serializable data class AlbumRoute(val id: String)
@Serializable data class ArtistRoute(val id: String)
@Serializable data class PlaylistRoute(val id: String)
@Serializable data class GenreRoute(val id: String, val name: String)
@Serializable data class SongRoute(val id: String)
