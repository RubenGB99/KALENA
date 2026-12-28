package com.rubengb.kalena.data.jellyfin

import com.rubengb.kalena.data.jellyfin.dto.AuthenticateByNameRequest
import com.rubengb.kalena.data.jellyfin.dto.AuthenticationResult
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.ClientCapabilitiesDto
import com.rubengb.kalena.data.jellyfin.dto.CreatePlaylistRequest
import com.rubengb.kalena.data.jellyfin.dto.ItemCountsDto
import com.rubengb.kalena.data.jellyfin.dto.ItemsResult
import com.rubengb.kalena.data.jellyfin.dto.LyricDto
import com.rubengb.kalena.data.jellyfin.dto.PlaybackProgressInfoDto
import com.rubengb.kalena.data.jellyfin.dto.PlaybackStopInfoDto
import com.rubengb.kalena.data.jellyfin.dto.PlaylistCreationResult
import com.rubengb.kalena.data.jellyfin.dto.PublicSystemInfo
import com.rubengb.kalena.data.jellyfin.dto.UpdatePlaylistRequest
import com.rubengb.kalena.data.jellyfin.dto.UserDto
import com.rubengb.kalena.data.jellyfin.dto.UserItemDataDto
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

/**
 * Jellyfin REST API (routes available since 10.9, verified against 12.1).
 * Base URL is the virtual host; [com.rubengb.kalena.data.network.EndpointInterceptor]
 * rewrites every call to the currently active LAN/WAN endpoint.
 */
interface JellyfinApi {

    @GET("System/Info/Public")
    suspend fun publicInfo(): PublicSystemInfo

    @POST("Users/AuthenticateByName")
    suspend fun authenticateByName(@Body body: AuthenticateByNameRequest): AuthenticationResult

    @GET("Users/Me")
    suspend fun me(): UserDto

    /** Approves another device's «Quick Connect» code with this session (the watch, 1.8.0). */
    @POST("QuickConnect/Authorize")
    suspend fun quickConnectAuthorize(@Query("code") code: String, @Query("userId") userId: String): Response<Unit>

    @POST("Sessions/Logout")
    suspend fun logout(): Response<Unit>

    @POST("Sessions/Capabilities/Full")
    suspend fun reportCapabilities(@Body body: ClientCapabilitiesDto): Response<Unit>

    @GET("Items")
    suspend fun items(@QueryMap query: Map<String, String>): ItemsResult

    @GET("Items/{id}")
    suspend fun item(
        @Path("id") id: String,
        @Query("userId") userId: String,
    ): BaseItemDto

    @GET("Items/Counts")
    suspend fun itemCounts(@Query("userId") userId: String): ItemCountsDto

    @GET("Artists/AlbumArtists")
    suspend fun albumArtists(@QueryMap query: Map<String, String>): ItemsResult

    @GET("Artists")
    suspend fun artists(@QueryMap query: Map<String, String>): ItemsResult

    /** The artist Jellyfin finds by [name] (the card with a photo if any of theirs has one). */
    @GET("Artists/{name}")
    suspend fun artistByName(@Path("name") name: String, @Query("userId") userId: String): BaseItemDto

    @GET("MusicGenres")
    suspend fun musicGenres(@QueryMap query: Map<String, String>): ItemsResult

    @GET("Items/{id}/Similar")
    suspend fun similar(
        @Path("id") id: String,
        @QueryMap query: Map<String, String>,
    ): ItemsResult

    @GET("Items/{id}/InstantMix")
    suspend fun instantMix(
        @Path("id") id: String,
        @QueryMap query: Map<String, String>,
    ): ItemsResult

    @POST("UserFavoriteItems/{id}")
    suspend fun markFavorite(@Path("id") id: String, @Query("userId") userId: String): UserItemDataDto

    @DELETE("UserFavoriteItems/{id}")
    suspend fun unmarkFavorite(@Path("id") id: String, @Query("userId") userId: String): UserItemDataDto

    /** Played at [datePlayed] (ISO, UTC): with a date, Jellyfin adds one play and keeps it as the last one. */
    @POST("UserPlayedItems/{id}")
    suspend fun markPlayed(@Path("id") id: String, @Query("userId") userId: String, @Query("datePlayed") datePlayed: String): Response<Unit>

    /** Not played: Jellyfin also puts its play count back to 0 and forgets when it was last played. */
    @DELETE("UserPlayedItems/{id}")
    suspend fun markUnplayed(@Path("id") id: String, @Query("userId") userId: String): Response<Unit>

    // ---- Playlists ----

    @GET("Playlists/{id}/Items")
    suspend fun playlistItems(
        @Path("id") id: String,
        @QueryMap query: Map<String, String>,
    ): ItemsResult

    @POST("Playlists")
    suspend fun createPlaylist(@Body body: CreatePlaylistRequest): PlaylistCreationResult

    @POST("Playlists/{id}")
    suspend fun updatePlaylist(@Path("id") id: String, @Body body: UpdatePlaylistRequest): Response<Unit>

    @POST("Playlists/{id}/Items")
    suspend fun addToPlaylist(
        @Path("id") id: String,
        @Query("ids") ids: String,
        @Query("userId") userId: String,
    ): Response<Unit>

    @DELETE("Playlists/{id}/Items")
    suspend fun removeFromPlaylist(
        @Path("id") id: String,
        @Query("entryIds") entryIds: String,
    ): Response<Unit>

    @POST("Playlists/{id}/Items/{entryId}/Move/{newIndex}")
    suspend fun movePlaylistItem(
        @Path("id") id: String,
        @Path("entryId") entryId: String,
        @Path("newIndex") newIndex: Int,
    ): Response<Unit>

    @DELETE("Items/{id}")
    suspend fun deleteItem(@Path("id") id: String): Response<Unit>

    /** The libraries [userId] can open. */
    @GET("UserViews")
    suspend fun userViews(@Query("userId") userId: String): ItemsResult

    /** The server's libraries with their options. Requires administrator rights. */
    @GET("Library/VirtualFolders")
    suspend fun virtualFolders(): kotlinx.serialization.json.JsonArray

    /** Body: `{"Id": library id, "LibraryOptions": all of its options}`. Requires administrator rights. */
    @POST("Library/VirtualFolders/LibraryOptions")
    suspend fun updateLibraryOptions(@Body body: kotlinx.serialization.json.JsonObject): Response<Unit>

    /** Queues [id] to be read again (from its file and online). Requires administrator rights. */
    @POST("Items/{id}/Refresh")
    suspend fun refreshItem(
        @Path("id") id: String,
        @Query("metadataRefreshMode") metadataRefreshMode: String = "FullRefresh",
        @Query("imageRefreshMode") imageRefreshMode: String = "None",
        @Query("replaceAllMetadata") replaceAllMetadata: Boolean = false,
        @Query("replaceAllImages") replaceAllImages: Boolean = false,
    ): Response<Unit>

    /** «Escanear todas las bibliotecas». Requires administrator rights. */
    @POST("Library/Refresh")
    suspend fun scanLibraries(): Response<Unit>

    /** Requires administrator rights on the server. Body: base64 encoded image. */
    @POST("Items/{id}/Images/Primary")
    suspend fun uploadPrimaryImage(@Path("id") id: String, @Body base64Image: RequestBody): Response<Unit>

    /** Removes an item's own cover (administrators). */
    @DELETE("Items/{id}/Images/Primary")
    suspend fun deletePrimaryImage(@Path("id") id: String): Response<Unit>

    /** Removes an item's picture of [type] number [index] (administrators). */
    @DELETE("Items/{id}/Images/{type}/{index}")
    suspend fun deleteItemImage(@Path("id") id: String, @Path("type") type: String, @Path("index") index: Int): Response<Unit>

    /** An item's picture (administrators). Body: the image, base64 encoded, with its type. */
    @POST("Items/{id}/Images/{type}/{index}")
    suspend fun uploadItemImage(
        @Path("id") id: String,
        @Path("type") type: String,
        @Path("index") index: Int,
        @Body base64Image: RequestBody,
    ): Response<Unit>

    /** A user may update their own profile picture. Body: base64 encoded image. */
    @POST("UserImage")
    suspend fun uploadUserImage(@Query("userId") userId: String, @Body base64Image: RequestBody): Response<Unit>

    // ---- Lyrics ----

    // ---- Per-user storage of a client's own data (the identified-songs history)

    @GET("DisplayPreferences/{id}")
    suspend fun displayPreferences(
        @Path("id") id: String,
        @Query("userId") userId: String,
        @Query("client") client: String,
    ): kotlinx.serialization.json.JsonObject

    @POST("DisplayPreferences/{id}")
    suspend fun updateDisplayPreferences(
        @Path("id") id: String,
        @Query("userId") userId: String,
        @Query("client") client: String,
        @Body body: kotlinx.serialization.json.JsonObject,
    ): Response<Unit>

    @GET("Audio/{id}/Lyrics")
    suspend fun lyrics(@Path("id") id: String): LyricDto

    // ---- Editing a song (administrators; lyrics also with «Gestionar letras») ----

    /** The whole item as Jellyfin has it, to send it back changed (it replaces every field). */
    @GET("Items/{id}")
    suspend fun itemJson(@Path("id") id: String, @Query("userId") userId: String): kotlinx.serialization.json.JsonObject

    @POST("Items/{id}")
    suspend fun updateItem(@Path("id") id: String, @Body body: kotlinx.serialization.json.JsonObject): Response<Unit>

    /** Body: the lyrics file (LRC or plain text). Jellyfin keeps it as the song's lyrics. */
    @DELETE("Audio/{id}/Lyrics")
    suspend fun deleteLyrics(@Path("id") id: String): Response<Unit>

    @POST("Audio/{id}/Lyrics")
    suspend fun uploadLyrics(@Path("id") id: String, @Query("fileName") fileName: String, @Body lyrics: RequestBody): Response<Unit>

    // ---- Playstate ----

    @POST("Sessions/Playing")
    suspend fun reportPlaybackStart(@Body body: PlaybackProgressInfoDto): Response<Unit>

    @POST("Sessions/Playing/Progress")
    suspend fun reportPlaybackProgress(@Body body: PlaybackProgressInfoDto): Response<Unit>

    @POST("Sessions/Playing/Stopped")
    suspend fun reportPlaybackStopped(@Body body: PlaybackStopInfoDto): Response<Unit>

    // ---- Kalena Connect: other sessions of the same user ----

    @GET("Sessions")
    suspend fun sessions(
        @Query("controllableByUserId") userId: String,
        /** Null: every session, also inactive ones (like the ones Jellyfin pushes). */
        @Query("activeWithinSeconds") activeWithinSeconds: Int? = null,
    ): List<com.rubengb.kalena.data.jellyfin.dto.SessionInfoDto>

    /** Plays [itemIds] on another session ([playCommand] PlayNow, PlayNext, PlayLast). */
    @POST("Sessions/{id}/Playing")
    suspend fun playOnSession(
        @Path("id") sessionId: String,
        @Query("playCommand") playCommand: String,
        @Query("itemIds") itemIds: String,
        @Query("startIndex") startIndex: Int,
        @Query("startPositionTicks") startPositionTicks: Long,
    ): Response<Unit>

    /** Stop, Pause, Unpause, PlayPause, NextTrack, PreviousTrack, Seek… on another session. */
    @POST("Sessions/{id}/Playing/{command}")
    suspend fun sessionPlaystate(
        @Path("id") sessionId: String,
        @Path("command") command: String,
        @Query("seekPositionTicks") seekPositionTicks: Long? = null,
    ): Response<Unit>

    /** A general command (SetVolume…) to another session. */
    @POST("Sessions/{id}/Command")
    suspend fun sessionCommand(
        @Path("id") sessionId: String,
        @Body body: com.rubengb.kalena.data.jellyfin.dto.GeneralCommandDto,
    ): Response<Unit>
}
