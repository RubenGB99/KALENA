package com.rubengb.kalena.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rubengb.kalena.data.network.NetworkMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.coroutines.launch

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context, scope: CoroutineScope, private val json: Json) {

    private val dataStore = context.applicationContext.settingsDataStore
    private val coversSerializer = MapSerializer(String.serializer(), String.serializer())

    val settings: StateFlow<AppSettings> = dataStore.data
        .map { it.toSettings() }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    val current: AppSettings get() = settings.value

    /** The settings as saved (not the defaults while they are still being read: the phone just started). */
    suspend fun load(): AppSettings = dataStore.data.first().toSettings()

    init {
        // Once: the new default palette (Kalena) replaces the old default (Atardecer) for anyone
        // who still had it; any other palette chosen by the user is kept.
        scope.launch {
            dataStore.edit { prefs ->
                if (prefs[PALETTE_DEFAULT_KALENA] == null) {
                    if (prefs[PALETTE] == null || prefs[PALETTE] == AccentPalette.SUNSET.name) prefs[PALETTE] = AccentPalette.KALENA.name
                    prefs[PALETTE_DEFAULT_KALENA] = true
                }
                // «ZunekiKalena en toda la app» is gone (Jorge's note of 13-oct): the saved choice too.
                prefs.remove(LEGACY_KALENA_FONT_EVERYWHERE)
                // Switches gone with the two styles (Jorge's note of 16-oct, points 3, 4 and 6).
                listOf(DYNAMIC_BG, PLAYER_BG, BG_BLUR, APPLE_LOOKS, IMMERSIVE_MODE).forEach { prefs.remove(it) }
            }
        }
    }

    /** Only real stored values (no placeholder default before the first read). */
    val stored: kotlinx.coroutines.flow.Flow<AppSettings> = dataStore.data.map { it.toSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs.write(updated)
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            networkMode = enumOr(this[NETWORK_MODE], d.networkMode),
            wifiQuality = enumOr(this[WIFI_QUALITY], d.wifiQuality),
            mobileQuality = enumOr(this[MOBILE_QUALITY], d.mobileQuality),
            normalization = enumOr(this[NORMALIZATION], d.normalization),
            crossfadeSeconds = this[CROSSFADE] ?: d.crossfadeSeconds,
            crossfadeSkipContinuousAlbums = this[CROSSFADE_SKIP_ALBUMS] ?: d.crossfadeSkipContinuousAlbums,
            eqEnabled = this[EQ_ENABLED] ?: d.eqEnabled,
            eqPreset = this[EQ_PRESET] ?: d.eqPreset,
            eqBandLevels = this[EQ_BANDS]?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: d.eqBandLevels,
            bitPerfect = this[BIT_PERFECT] ?: d.bitPerfect,
            theme = enumOr(this[THEME], d.theme),
            animatedCovers = this[ANIMATED_COVERS] ?: d.animatedCovers,
            appleMotion = this[APPLE_MOTION]?.let { n -> AppleMotion.entries.firstOrNull { it.name == n } } ?: d.appleMotion,
            favorites = this[FAVORITES_ON] ?: d.favorites,
            identifyInSearch = this[IDENTIFY_IN_SEARCH],
            collapseBars = this[COLLAPSE_BARS] ?: d.collapseBars,
            compactLeft = this[COMPACT_LEFT]?.let { n -> NavSection.entries.firstOrNull { it.name == n && it != NavSection.NONE && it != NavSection.OFFLINE } },
            swipeRight = enumOr(this[SWIPE_RIGHT], d.swipeRight),
            swipeLeft = enumOr(this[SWIPE_LEFT], d.swipeLeft),
            recapSeen = this[RECAP_SEEN]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: d.recapSeen,
            recapPlaylists = this[RECAP_PLAYLISTS]?.split(',')?.mapNotNull { e ->
                e.split('=').takeIf { it.size == 2 }?.let { (y, id) -> y.toIntOrNull()?.let { it to id } }
            }?.toMap() ?: d.recapPlaylists,
            // Up to 1.9.0 a switch: on = name on the cover (and under it), off = only under it.
            playlistNames = enumOr(
                this[PLAYLIST_NAMES],
                when (this[LEGACY_PLAYLIST_COVER_NAME]) {
                    false -> PlaylistNameStyle.BELOW_ONLY
                    true -> PlaylistNameStyle.COVER_AND_BELOW
                    null -> d.playlistNames
                },
            ),
            glassIntensity = this[GLASS] ?: d.glassIntensity,
            reduceMotion = this[REDUCE_MOTION] ?: d.reduceMotion,
            librarySections = this[LIBRARY_HIDDEN]?.let { hidden -> LibrarySection.entries.filter { it.name !in hidden }.toSet() }
                ?: d.librarySections,
            // 22-dic, Inicio «tipo app de streaming»: the old sections go off once for everybody
            // (they can be turned on again in Ajustes); from then on, what the user chose.
            homeSections = (this[HOME_HIDDEN_2] ?: this[HOME_HIDDEN]?.let { it + HomeSection.OLD.map { s -> s.name } })
                ?.let { hidden -> HomeSection.entries.filter { it.name !in hidden }.toSet() }
                ?: d.homeSections,
            homeHeader = enumOr(this[HOME_HEADER], d.homeHeader),
            materialHomeHeader = enumOr(this[MATERIAL_HOME_HEADER], d.materialHomeHeader),
            screenMode = this[SCREEN_MODE]?.let { n -> ScreenMode.entries.firstOrNull { it.name == n } },
            tabletPlayerView = enumOr(this[TABLET_PLAYER_VIEW], d.tabletPlayerView),
            skippedUpdate = this[UPDATE_SKIPPED],
            palette = enumOr(this[PALETTE], d.palette),
            customColors = this[CUSTOM_COLORS]?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.takeIf { it.isNotEmpty() }
                ?: d.customColors,
            font = enumOr(this[FONT], d.font),
            materialPalette = enumOr(this[MATERIAL_PALETTE], d.materialPalette),
            materialFont = this[MATERIAL_FONT]?.let { n -> FontChoice.entries.firstOrNull { it.name == n } },
            navSlots = this[NAV_SLOTS]?.split(',')?.mapNotNull { n -> NavSection.entries.firstOrNull { it.name == n } }
                ?.let(NavSection::sanitize) ?: d.navSlots,
            viewConfigs = ViewConfigCodec.decode(this[VIEW_CONFIGS]),
            autoCacheEnabled = this[AUTO_CACHE] ?: d.autoCacheEnabled,
            autoCacheLimitMb = this[AUTO_CACHE_MB] ?: d.autoCacheLimitMb,
            preloadNext = this[PRELOAD] ?: d.preloadNext,
            preloadOnMobile = this[PRELOAD_MOBILE] ?: d.preloadOnMobile,
            downloadQuality = enumOr(this[DOWNLOAD_QUALITY], d.downloadQuality),
            downloadWifiOnly = this[DOWNLOAD_WIFI_ONLY] ?: d.downloadWifiOnly,
            artworkSize = enumOr(this[ART_SIZE], d.artworkSize),
            artworkShape = enumOr(this[ART_SHAPE], d.artworkShape),
            artworkShadow = this[ART_SHADOW] ?: d.artworkShadow,
            artworkMotion = enumOr(this[ART_MOTION], d.artworkMotion),
            controlsSize = enumOr(this[CONTROLS_SIZE], d.controlsSize),
            showShuffleRepeat = this[SHOW_SHUFFLE_REPEAT] ?: d.showShuffleRepeat,
            showFavoriteButton = this[SHOW_FAVORITE] ?: d.showFavoriteButton,
            coverColorControls = this[COVER_COLOR_CONTROLS] ?: d.coverColorControls,
            showOutputChip = this[SHOW_OUTPUT] ?: d.showOutputChip,
            showTechInfo = this[SHOW_TECH] ?: d.showTechInfo,
            showProgressBar = this[SHOW_PROGRESS] ?: d.showProgressBar,
            progressStyle = enumOr(this[PROGRESS_STYLE], d.progressStyle),
            showLyrics = this[SHOW_LYRICS] ?: d.showLyrics,
            lyricsPosition = enumOr(this[LYRICS_POSITION], d.lyricsPosition),
            lyricsHighlight = this[LYRICS_HIGHLIGHT] ?: d.lyricsHighlight,
            lyricsLook = enumOr(this[LYRICS_LOOK], d.lyricsLook),
            lyricsSmoothScroll = this[LYRICS_SMOOTH] ?: d.lyricsSmoothScroll,
            lyricsKaraoke = this[LYRICS_KARAOKE] ?: d.lyricsKaraoke,
            onlineLyrics = this[ONLINE_LYRICS] ?: d.onlineLyrics,
            artistVideoPhone = this[ARTIST_VIDEO_PHONE] ?: d.artistVideoPhone,
            playerStyle = enumOr(this[PLAYER_STYLE], d.playerStyle),
            playsResetDone = this[PLAYS_RESET_DONE] ?: d.playsResetDone,
            appleSync = this[APPLE_SYNC] ?: d.appleSync,
            applePictures = this[APPLE_PICTURES]?.mapNotNull { n -> ApplePicture.entries.firstOrNull { it.name == n } }?.toSet() ?: d.applePictures,
            saveOnlineLyrics = this[SAVE_ONLINE_LYRICS] ?: d.saveOnlineLyrics,
            lyricsCacheEnabled = this[LYRICS_CACHE] ?: d.lyricsCacheEnabled,
            lyricsAutoSave = this[LYRICS_AUTO_SAVE] ?: d.lyricsAutoSave,
            lyricsTextScale = this[LYRICS_SCALE] ?: d.lyricsTextScale,
            continueWithInstantMix = this[INSTANT_MIX] ?: d.continueWithInstantMix,
            resumeOnHeadsetReconnect = this[RESUME_RECONNECT] ?: d.resumeOnHeadsetReconnect,
            followHeadphones = this[FOLLOW_HEADPHONES] ?: d.followHeadphones,
            carConnect = this[CAR_CONNECT] ?: d.carConnect,
            localDisplayName = this[LOCAL_NAME],
            localAvatarPath = this[LOCAL_AVATAR],
            localPlaylistCovers = this[PLAYLIST_COVERS]?.let {
                try { json.decodeFromString(coversSerializer, it) } catch (_: Exception) { null }
            } ?: emptyMap(),
            playlistModes = this[PLAYLIST_MODES]?.let {
                try { json.decodeFromString(coversSerializer, it) } catch (_: Exception) { null }
            } ?: emptyMap(),
            equalizerCapabilitiesJson = this[EQ_CAPS],
        )
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[NETWORK_MODE] = s.networkMode.name
        this[WIFI_QUALITY] = s.wifiQuality.name
        this[MOBILE_QUALITY] = s.mobileQuality.name
        this[NORMALIZATION] = s.normalization.name
        this[CROSSFADE] = s.crossfadeSeconds
        this[CROSSFADE_SKIP_ALBUMS] = s.crossfadeSkipContinuousAlbums
        this[EQ_ENABLED] = s.eqEnabled
        this[EQ_PRESET] = s.eqPreset
        this[EQ_BANDS] = s.eqBandLevels.joinToString(",")
        this[BIT_PERFECT] = s.bitPerfect
        this[THEME] = s.theme.name
        remove(DYNAMIC_BG)
        this[ANIMATED_COVERS] = s.animatedCovers
        this[APPLE_MOTION] = s.appleMotion.name
        this[FAVORITES_ON] = s.favorites
        val identifyInSearch = s.identifyInSearch
        if (identifyInSearch == null) remove(IDENTIFY_IN_SEARCH) else this[IDENTIFY_IN_SEARCH] = identifyInSearch
        this[COLLAPSE_BARS] = s.collapseBars
        val compactLeft = s.compactLeft
        if (compactLeft == null) remove(COMPACT_LEFT) else this[COMPACT_LEFT] = compactLeft.name
        this[SWIPE_RIGHT] = s.swipeRight.name
        this[SWIPE_LEFT] = s.swipeLeft.name
        this[RECAP_SEEN] = s.recapSeen.map { it.toString() }.toSet()
        this[RECAP_PLAYLISTS] = s.recapPlaylists.entries.joinToString(",") { "${it.key}=${it.value}" }
        this[PLAYLIST_NAMES] = s.playlistNames.name
        this[GLASS] = s.glassIntensity
        this[REDUCE_MOTION] = s.reduceMotion
        remove(LEGACY_HOME_SECTIONS)
        this[LIBRARY_HIDDEN] = LibrarySection.entries.filter { it !in s.librarySections }.map { it.name }.toSet()
        remove(HOME_HIDDEN)
        this[HOME_HIDDEN_2] = HomeSection.entries.filter { it !in s.homeSections }.map { it.name }.toSet()
        this[HOME_HEADER] = s.homeHeader.name
        this[MATERIAL_HOME_HEADER] = s.materialHomeHeader.name
        val mode = s.screenMode
        if (mode == null) remove(SCREEN_MODE) else this[SCREEN_MODE] = mode.name
        this[TABLET_PLAYER_VIEW] = s.tabletPlayerView.name
        val skipped = s.skippedUpdate
        if (skipped == null) remove(UPDATE_SKIPPED) else this[UPDATE_SKIPPED] = skipped
        this[PALETTE] = s.palette.name
        this[CUSTOM_COLORS] = s.customColors.joinToString(",")
        this[FONT] = s.font.name
        this[MATERIAL_PALETTE] = s.materialPalette.name
        val materialFont = s.materialFont
        if (materialFont == null) remove(MATERIAL_FONT) else this[MATERIAL_FONT] = materialFont.name
        // «ZunekiKalena en toda la app» is gone (Jorge's note of 13-oct): whatever was saved is dropped.
        remove(LEGACY_KALENA_FONT_EVERYWHERE)
        this[NAV_SLOTS] = NavSection.sanitize(s.navSlots).joinToString(",") { it.name }
        this[VIEW_CONFIGS] = ViewConfigCodec.encode(s.viewConfigs)
        this[AUTO_CACHE] = s.autoCacheEnabled
        this[AUTO_CACHE_MB] = s.autoCacheLimitMb
        this[PRELOAD] = s.preloadNext
        this[PRELOAD_MOBILE] = s.preloadOnMobile
        this[DOWNLOAD_QUALITY] = s.downloadQuality.name
        this[DOWNLOAD_WIFI_ONLY] = s.downloadWifiOnly
        this[ART_SIZE] = s.artworkSize.name
        this[ART_SHAPE] = s.artworkShape.name
        this[ART_SHADOW] = s.artworkShadow
        this[ART_MOTION] = s.artworkMotion.name
        remove(PLAYER_BG)
        remove(BG_BLUR)
        this[CONTROLS_SIZE] = s.controlsSize.name
        this[SHOW_SHUFFLE_REPEAT] = s.showShuffleRepeat
        this[SHOW_FAVORITE] = s.showFavoriteButton
        this[COVER_COLOR_CONTROLS] = s.coverColorControls
        this[SHOW_OUTPUT] = s.showOutputChip
        this[SHOW_TECH] = s.showTechInfo
        this[SHOW_PROGRESS] = s.showProgressBar
        this[PROGRESS_STYLE] = s.progressStyle.name
        this[SHOW_LYRICS] = s.showLyrics
        this[LYRICS_POSITION] = s.lyricsPosition.name
        this[LYRICS_HIGHLIGHT] = s.lyricsHighlight
        this[LYRICS_LOOK] = s.lyricsLook.name
        this[LYRICS_SMOOTH] = s.lyricsSmoothScroll
        this[LYRICS_KARAOKE] = s.lyricsKaraoke
        this[ONLINE_LYRICS] = s.onlineLyrics
        remove(APPLE_LOOKS)
        this[ARTIST_VIDEO_PHONE] = s.artistVideoPhone
        remove(IMMERSIVE_MODE)
        this[PLAYER_STYLE] = s.playerStyle.name
        this[PLAYS_RESET_DONE] = s.playsResetDone
        this[APPLE_SYNC] = s.appleSync
        this[APPLE_PICTURES] = s.applePictures.map { it.name }.toSet()
        this[SAVE_ONLINE_LYRICS] = s.saveOnlineLyrics
        this[LYRICS_CACHE] = s.lyricsCacheEnabled
        this[LYRICS_AUTO_SAVE] = s.lyricsAutoSave
        this[LYRICS_SCALE] = s.lyricsTextScale
        this[INSTANT_MIX] = s.continueWithInstantMix
        this[RESUME_RECONNECT] = s.resumeOnHeadsetReconnect
        this[FOLLOW_HEADPHONES] = s.followHeadphones
        this[CAR_CONNECT] = s.carConnect
        val name = s.localDisplayName
        if (name.isNullOrBlank()) remove(LOCAL_NAME) else this[LOCAL_NAME] = name
        val avatar = s.localAvatarPath
        if (avatar.isNullOrBlank()) remove(LOCAL_AVATAR) else this[LOCAL_AVATAR] = avatar
        this[PLAYLIST_COVERS] = json.encodeToString(coversSerializer, s.localPlaylistCovers)
        this[PLAYLIST_MODES] = json.encodeToString(coversSerializer, s.playlistModes)
        val caps = s.equalizerCapabilitiesJson
        if (caps == null) remove(EQ_CAPS) else this[EQ_CAPS] = caps
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    private companion object {
        val NETWORK_MODE = stringPreferencesKey("network_mode")
        val WIFI_QUALITY = stringPreferencesKey("wifi_quality")
        val MOBILE_QUALITY = stringPreferencesKey("mobile_quality")
        val NORMALIZATION = stringPreferencesKey("normalization")
        val CROSSFADE = intPreferencesKey("crossfade_seconds")
        val CROSSFADE_SKIP_ALBUMS = booleanPreferencesKey("crossfade_skip_albums")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = intPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BIT_PERFECT = booleanPreferencesKey("bit_perfect")
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC_BG = booleanPreferencesKey("dynamic_background")
        val ANIMATED_COVERS = booleanPreferencesKey("animated_covers")
        val FAVORITES_ON = booleanPreferencesKey("favorites_on")
        val IDENTIFY_IN_SEARCH = booleanPreferencesKey("identify_in_search")
        val COLLAPSE_BARS = booleanPreferencesKey("collapse_bars")
        val COMPACT_LEFT = stringPreferencesKey("compact_left")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val RECAP_SEEN = stringSetPreferencesKey("recap_seen")
        val RECAP_PLAYLISTS = stringPreferencesKey("recap_playlists")
        val LEGACY_PLAYLIST_COVER_NAME = booleanPreferencesKey("playlist_cover_name")
        val PLAYLIST_NAMES = stringPreferencesKey("playlist_names")
        val GLASS = floatPreferencesKey("glass_intensity")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        /** Old format (enabled sections); replaced by HOME_HIDDEN so new sections appear by default. */
        val LEGACY_HOME_SECTIONS = stringSetPreferencesKey("home_sections")
        val HOME_HIDDEN = stringSetPreferencesKey("home_hidden")
        val HOME_HIDDEN_2 = stringSetPreferencesKey("home_hidden_2")
        val LIBRARY_HIDDEN = stringSetPreferencesKey("library_hidden")
        val HOME_HEADER = stringPreferencesKey("home_header")
        val MATERIAL_HOME_HEADER = stringPreferencesKey("material_home_header")
        val SCREEN_MODE = stringPreferencesKey("screen_mode")
        val TABLET_PLAYER_VIEW = stringPreferencesKey("tablet_player_view")
        val UPDATE_SKIPPED = stringPreferencesKey("update_skipped")
        val PALETTE = stringPreferencesKey("accent_palette")
        val PALETTE_DEFAULT_KALENA = booleanPreferencesKey("palette_default_kalena")
        val CUSTOM_COLORS = stringPreferencesKey("custom_colors")
        val FONT = stringPreferencesKey("font")
        val MATERIAL_PALETTE = stringPreferencesKey("material_palette")
        val MATERIAL_FONT = stringPreferencesKey("material_font")
        /** «ZunekiKalena en toda la app» (2.23.0–2.25.x), removed: only to delete it. */
        val LEGACY_KALENA_FONT_EVERYWHERE = booleanPreferencesKey("kalena_font_everywhere")
        val NAV_SLOTS = stringPreferencesKey("nav_slots")
        val VIEW_CONFIGS = stringPreferencesKey("view_configs")
        val AUTO_CACHE = booleanPreferencesKey("auto_cache")
        val AUTO_CACHE_MB = intPreferencesKey("auto_cache_mb")
        val PRELOAD = booleanPreferencesKey("preload_next")
        val PRELOAD_MOBILE = booleanPreferencesKey("preload_mobile")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val ART_SIZE = stringPreferencesKey("art_size")
        val ART_SHAPE = stringPreferencesKey("art_shape")
        val ART_SHADOW = booleanPreferencesKey("art_shadow")
        val ART_MOTION = stringPreferencesKey("art_motion")
        val PLAYER_BG = stringPreferencesKey("player_background")
        val BG_BLUR = floatPreferencesKey("background_blur")
        val CONTROLS_SIZE = stringPreferencesKey("controls_size")
        val SHOW_SHUFFLE_REPEAT = booleanPreferencesKey("show_shuffle_repeat")
        val SHOW_FAVORITE = booleanPreferencesKey("show_favorite")
        val COVER_COLOR_CONTROLS = booleanPreferencesKey("cover_color_controls")
        val SHOW_OUTPUT = booleanPreferencesKey("show_output")
        val SHOW_TECH = booleanPreferencesKey("show_tech")
        val SHOW_PROGRESS = booleanPreferencesKey("show_progress")
        val PROGRESS_STYLE = stringPreferencesKey("progress_style")
        val SHOW_LYRICS = booleanPreferencesKey("show_lyrics")
        val LYRICS_POSITION = stringPreferencesKey("lyrics_position")
        val LYRICS_HIGHLIGHT = booleanPreferencesKey("lyrics_highlight")
        val LYRICS_LOOK = stringPreferencesKey("lyrics_look")
        val LYRICS_SMOOTH = booleanPreferencesKey("lyrics_smooth")
        val LYRICS_KARAOKE = booleanPreferencesKey("lyrics_karaoke")
        val ONLINE_LYRICS = booleanPreferencesKey("online_lyrics")
        val APPLE_LOOKS = booleanPreferencesKey("apple_looks")
        val ARTIST_VIDEO_PHONE = booleanPreferencesKey("artist_video_phone")
        val APPLE_MOTION = stringPreferencesKey("apple_motion")
        val IMMERSIVE_MODE = booleanPreferencesKey("immersive_mode")
        val PLAYER_STYLE = stringPreferencesKey("player_style")
        val PLAYS_RESET_DONE = booleanPreferencesKey("plays_reset_done")
        val APPLE_SYNC = booleanPreferencesKey("apple_sync")
        val APPLE_PICTURES = stringSetPreferencesKey("apple_pictures")
        val SAVE_ONLINE_LYRICS = booleanPreferencesKey("save_online_lyrics")
        val LYRICS_CACHE = booleanPreferencesKey("lyrics_cache")
        val LYRICS_AUTO_SAVE = booleanPreferencesKey("lyrics_auto_save")
        val LYRICS_SCALE = floatPreferencesKey("lyrics_scale")
        val INSTANT_MIX = booleanPreferencesKey("instant_mix")
        // New key in 2.9.0: on for everyone (the old one was off by default).
        val RESUME_RECONNECT = booleanPreferencesKey("resume_on_reconnect_v2")
        val FOLLOW_HEADPHONES = booleanPreferencesKey("follow_headphones")
        val CAR_CONNECT = booleanPreferencesKey("car_connect")
        val LOCAL_NAME = stringPreferencesKey("local_display_name")
        val LOCAL_AVATAR = stringPreferencesKey("local_avatar_path")
        val PLAYLIST_COVERS = stringPreferencesKey("playlist_covers")
        val PLAYLIST_MODES = stringPreferencesKey("playlist_modes")
        val EQ_CAPS = stringPreferencesKey("eq_caps")
    }
}
