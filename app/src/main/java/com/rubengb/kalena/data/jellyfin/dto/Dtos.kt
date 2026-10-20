package com.rubengb.kalena.data.jellyfin.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/*
 * Subset of the Jellyfin REST models (verified against the Jellyfin 10.11 and 12.1 server
 * sources). Unknown fields are ignored, so newer servers stay compatible.
 */

@Serializable
data class PublicSystemInfo(
    @SerialName("LocalAddress") val localAddress: String? = null,
    @SerialName("ServerName") val serverName: String? = null,
    @SerialName("Version") val version: String? = null,
    @SerialName("ProductName") val productName: String? = null,
    @SerialName("Id") val id: String? = null,
    @SerialName("StartupWizardCompleted") val startupWizardCompleted: Boolean? = null,
)

@Serializable
data class AuthenticateByNameRequest(
    @SerialName("Username") val username: String,
    @SerialName("Pw") val pw: String,
)

@Serializable
data class AuthenticationResult(
    @SerialName("User") val user: UserDto? = null,
    @SerialName("AccessToken") val accessToken: String? = null,
    @SerialName("ServerId") val serverId: String? = null,
)

@Serializable
data class UserDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("ServerId") val serverId: String? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
    @SerialName("LastLoginDate") val lastLoginDate: String? = null,
    @SerialName("LastActivityDate") val lastActivityDate: String? = null,
    @SerialName("Policy") val policy: UserPolicyDto? = null,
)

@Serializable
data class UserPolicyDto(
    @SerialName("IsAdministrator") val isAdministrator: Boolean = false,
    @SerialName("EnableLyricManagement") val enableLyricManagement: Boolean = false,
)

@Serializable
data class NameGuidPair(
    @SerialName("Name") val name: String? = null,
    @SerialName("Id") val id: String? = null,
)

@Serializable
data class UserItemDataDto(
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
    @SerialName("PlayCount") val playCount: Int = 0,
    @SerialName("LastPlayedDate") val lastPlayedDate: String? = null,
    @SerialName("Played") val played: Boolean = false,
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0,
    @SerialName("ItemId") val itemId: String? = null,
    @SerialName("Key") val key: String? = null,
)

@Serializable
data class MediaStreamDto(
    @SerialName("Codec") val codec: String? = null,
    @SerialName("CodecTag") val codecTag: String? = null,
    @SerialName("Profile") val profile: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("BitRate") val bitRate: Int? = null,
    @SerialName("BitDepth") val bitDepth: Int? = null,
    @SerialName("SampleRate") val sampleRate: Int? = null,
    @SerialName("Channels") val channels: Int? = null,
    @SerialName("ChannelLayout") val channelLayout: String? = null,
    @SerialName("AudioSpatialFormat") val audioSpatialFormat: String? = null,
    @SerialName("DisplayTitle") val displayTitle: String? = null,
    @SerialName("Index") val index: Int = 0,
    @SerialName("IsExternal") val isExternal: Boolean = false,
)

@Serializable
data class MediaSourceDto(
    @SerialName("Id") val id: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Size") val size: Long? = null,
    @SerialName("Bitrate") val bitrate: Int? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("SupportsDirectPlay") val supportsDirectPlay: Boolean = false,
    @SerialName("SupportsDirectStream") val supportsDirectStream: Boolean = false,
    @SerialName("SupportsTranscoding") val supportsTranscoding: Boolean = false,
    @SerialName("MediaStreams") val mediaStreams: List<MediaStreamDto>? = null,
)

@Serializable
data class BaseItemDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("SortName") val sortName: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("AlbumId") val albumId: String? = null,
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("AlbumArtists") val albumArtists: List<NameGuidPair>? = null,
    @SerialName("ArtistItems") val artistItems: List<NameGuidPair>? = null,
    @SerialName("Artists") val artists: List<String>? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("CumulativeRunTimeTicks") val cumulativeRunTimeTicks: Long? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    /** Only asked for the moods' mixes (2.35.0): to leave out songs that also have an opposite genre. */
    @SerialName("Genres") val genres: List<String>? = null,
    @SerialName("PremiereDate") val premiereDate: String? = null,
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String>? = null,
    @SerialName("BackdropImageTags") val backdropImageTags: List<String>? = null,
    @SerialName("AlbumPrimaryImageTag") val albumPrimaryImageTag: String? = null,
    /** The «Miniatura» a song takes from its album (or, without one, from a further parent). */
    @SerialName("ParentThumbItemId") val parentThumbItemId: String? = null,
    @SerialName("ParentThumbImageTag") val parentThumbImageTag: String? = null,
    @SerialName("UserData") val userData: UserItemDataDto? = null,
    @SerialName("MediaSources") val mediaSources: List<MediaSourceDto>? = null,
    @SerialName("MediaStreams") val mediaStreams: List<MediaStreamDto>? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Overview") val overview: String? = null,
    @SerialName("ChildCount") val childCount: Int? = null,
    @SerialName("SongCount") val songCount: Int? = null,
    @SerialName("AlbumCount") val albumCount: Int? = null,
    @SerialName("NormalizationGain") val normalizationGain: Float? = null,
    @SerialName("AlbumNormalizationGain") val albumNormalizationGain: Float? = null,
    @SerialName("HasLyrics") val hasLyrics: Boolean? = null,
    @SerialName("PlaylistItemId") val playlistItemId: String? = null,
    @SerialName("MediaType") val mediaType: String? = null,
    @SerialName("IsFolder") val isFolder: Boolean? = null,
    @SerialName("CollectionType") val collectionType: String? = null,
    @SerialName("CanDelete") val canDelete: Boolean? = null,
)

@Serializable
data class ItemsResult(
    @SerialName("Items") val items: List<BaseItemDto> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
    @SerialName("StartIndex") val startIndex: Int = 0,
)

@Serializable
data class ItemCountsDto(
    @SerialName("ArtistCount") val artistCount: Int = 0,
    @SerialName("SongCount") val songCount: Int = 0,
    @SerialName("AlbumCount") val albumCount: Int = 0,
)

// ---- Lyrics (GET /Audio/{itemId}/Lyrics) ----

@Serializable
data class LyricDto(
    @SerialName("Metadata") val metadata: LyricMetadataDto? = null,
    @SerialName("Lyrics") val lyrics: List<LyricLineDto> = emptyList(),
)

@Serializable
data class LyricMetadataDto(
    @SerialName("Artist") val artist: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("Offset") val offset: Long? = null,
    /** The LRC file's `[by:…]`: Kalena writes [com.rubengb.kalena.domain.model.Lyrics.EDITED_MARK] there after «Editar letra». */
    @SerialName("By") val by: String? = null,
    @SerialName("IsSynced") val isSynced: Boolean? = null,
)

@Serializable
data class LyricLineDto(
    @SerialName("Text") val text: String = "",
    /** Start of the line in ticks, only present for synced lyrics. */
    @SerialName("Start") val start: Long? = null,
    /** Word/syllable cues (Jellyfin 10.11+, enhanced LRC). Positions are character offsets. */
    @SerialName("Cues") val cues: List<LyricCueDto>? = null,
)

@Serializable
data class LyricCueDto(
    @SerialName("Position") val position: Int,
    @SerialName("EndPosition") val endPosition: Int,
    @SerialName("Start") val start: Long,
    @SerialName("End") val end: Long? = null,
)

// ---- Playlists ----

@Serializable
data class CreatePlaylistRequest(
    @SerialName("Name") val name: String,
    @SerialName("Ids") val ids: List<String> = emptyList(),
    @SerialName("UserId") val userId: String,
    @SerialName("MediaType") val mediaType: String = "Audio",
    @SerialName("IsPublic") val isPublic: Boolean = false,
)

@Serializable
data class UpdatePlaylistRequest(
    @SerialName("Name") val name: String? = null,
)

@Serializable
data class PlaylistCreationResult(
    @SerialName("Id") val id: String,
)

// ---- Playback reporting ----

@Serializable
data class PlaybackProgressInfoDto(
    @SerialName("ItemId") val itemId: String,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null,
    @SerialName("PositionTicks") val positionTicks: Long? = null,
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("IsMuted") val isMuted: Boolean = false,
    @SerialName("CanSeek") val canSeek: Boolean = true,
    @SerialName("PlayMethod") val playMethod: String = "DirectPlay",
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("RepeatMode") val repeatMode: String = "RepeatNone",
    @SerialName("PlaybackOrder") val playbackOrder: String = "Default",
    @SerialName("NowPlayingQueue") val nowPlayingQueue: List<QueueItemDto> = emptyList(),
)

@Serializable
data class PlaybackStopInfoDto(
    @SerialName("ItemId") val itemId: String,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null,
    @SerialName("PositionTicks") val positionTicks: Long? = null,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("Failed") val failed: Boolean = false,
)

@Serializable
data class ClientCapabilitiesDto(
    @SerialName("PlayableMediaTypes") val playableMediaTypes: List<String> = listOf("Audio"),
    /** Kalena Connect: other devices may change the volume of this one. */
    @SerialName("SupportedCommands") val supportedCommands: List<String> = listOf("SetVolume", "VolumeUp", "VolumeDown", "ToggleMute", "Mute", "Unmute", "SetRepeatMode", "SetShuffleQueue", "DisplayMessage"),
    /** Kalena Connect: other devices (Kalena or any Jellyfin app) may control playback here. */
    @SerialName("SupportsMediaControl") val supportsMediaControl: Boolean = true,
    @SerialName("SupportsPersistentIdentifier") val supportsPersistentIdentifier: Boolean = true,
)

// ---- Kalena Connect (sessions) ----

@Serializable
data class SessionInfoDto(
    @SerialName("Id") val id: String,
    @SerialName("UserId") val userId: String? = null,
    @SerialName("Client") val client: String? = null,
    @SerialName("DeviceId") val deviceId: String? = null,
    @SerialName("DeviceName") val deviceName: String? = null,
    @SerialName("SupportsRemoteControl") val supportsRemoteControl: Boolean = false,
    @SerialName("PlayableMediaTypes") val playableMediaTypes: List<String> = emptyList(),
    @SerialName("NowPlayingItem") val nowPlayingItem: BaseItemDto? = null,
    @SerialName("PlayState") val playState: SessionPlayStateDto? = null,
    @SerialName("NowPlayingQueue") val nowPlayingQueue: List<QueueItemDto> = emptyList(),
    @SerialName("LastActivityDate") val lastActivityDate: String? = null,
    /** When that session last reported its playback (Kalena Connect: position and freshness). */
    @SerialName("LastPlaybackCheckIn") val lastPlaybackCheckIn: String? = null,
)

@Serializable
data class SessionPlayStateDto(
    @SerialName("PositionTicks") val positionTicks: Long? = null,
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("VolumeLevel") val volumeLevel: Int? = null,
    @SerialName("IsMuted") val isMuted: Boolean = false,
    @SerialName("RepeatMode") val repeatMode: String? = null,
    @SerialName("PlaybackOrder") val playbackOrder: String? = null,
)

@Serializable
data class QueueItemDto(
    @SerialName("Id") val id: String,
    @SerialName("PlaylistItemId") val playlistItemId: String? = null,
)

@Serializable
data class GeneralCommandDto(
    @SerialName("Name") val name: String,
    @SerialName("Arguments") val arguments: Map<String, String> = emptyMap(),
)

/** «Play» pushed through the socket by another session. */
@Serializable
data class PlayRequestDto(
    @SerialName("ItemIds") val itemIds: List<String> = emptyList(),
    @SerialName("StartPositionTicks") val startPositionTicks: Long? = null,
    @SerialName("PlayCommand") val playCommand: String? = null,
    @SerialName("StartIndex") val startIndex: Int? = null,
)

/** «Playstate» pushed through the socket by another session. */
@Serializable
data class PlaystateRequestDto(
    @SerialName("Command") val command: String,
    @SerialName("SeekPositionTicks") val seekPositionTicks: Long? = null,
)

// ---- WebSocket ----

@Serializable
data class SocketMessage(
    @SerialName("MessageType") val messageType: String,
    @SerialName("Data") val data: JsonElement? = null,
    @SerialName("MessageId") val messageId: String? = null,
)

@Serializable
data class OutgoingSocketMessage(
    @SerialName("MessageType") val messageType: String,
    @SerialName("Data") val data: String? = null,
)

@Serializable
data class LibraryUpdateInfoDto(
    @SerialName("FoldersAddedTo") val foldersAddedTo: List<String> = emptyList(),
    @SerialName("FoldersRemovedFrom") val foldersRemovedFrom: List<String> = emptyList(),
    @SerialName("ItemsAdded") val itemsAdded: List<String> = emptyList(),
    @SerialName("ItemsRemoved") val itemsRemoved: List<String> = emptyList(),
    @SerialName("ItemsUpdated") val itemsUpdated: List<String> = emptyList(),
)

@Serializable
data class UserDataChangeInfoDto(
    @SerialName("UserId") val userId: String? = null,
    @SerialName("UserDataList") val userDataList: List<UserItemDataDto> = emptyList(),
)
