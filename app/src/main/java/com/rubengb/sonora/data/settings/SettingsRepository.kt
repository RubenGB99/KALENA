package com.rubengb.sonora.data.settings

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
import com.rubengb.sonora.data.network.NetworkMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context, scope: CoroutineScope, private val json: Json) {

    private val dataStore = context.applicationContext.settingsDataStore
    private val coversSerializer = MapSerializer(String.serializer(), String.serializer())

    val settings: StateFlow<AppSettings> = dataStore.data
        .map { it.toSettings() }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    val current: AppSettings get() = settings.value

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
            dynamicBackground = this[DYNAMIC_BG] ?: d.dynamicBackground,
            glassIntensity = this[GLASS] ?: d.glassIntensity,
            reduceMotion = this[REDUCE_MOTION] ?: d.reduceMotion,
            homeSections = this[HOME_HIDDEN]?.let { hidden -> HomeSection.entries.filter { it.name !in hidden }.toSet() }
                ?: d.homeSections,
            palette = enumOr(this[PALETTE], d.palette),
            customColors = this[CUSTOM_COLORS]?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.takeIf { it.isNotEmpty() }
                ?: d.customColors,
            font = enumOr(this[FONT], d.font),
            externalLyrics = this[EXTERNAL_LYRICS] ?: d.externalLyrics,
            lyricsTextScale = this[LYRICS_SCALE] ?: d.lyricsTextScale,
            continueWithInstantMix = this[INSTANT_MIX] ?: d.continueWithInstantMix,
            resumeOnHeadsetReconnect = this[RESUME_RECONNECT] ?: d.resumeOnHeadsetReconnect,
            localDisplayName = this[LOCAL_NAME],
            localAvatarPath = this[LOCAL_AVATAR],
            localPlaylistCovers = this[PLAYLIST_COVERS]?.let {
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
        this[DYNAMIC_BG] = s.dynamicBackground
        this[GLASS] = s.glassIntensity
        this[REDUCE_MOTION] = s.reduceMotion
        remove(LEGACY_HOME_SECTIONS)
        this[HOME_HIDDEN] = HomeSection.entries.filter { it !in s.homeSections }.map { it.name }.toSet()
        this[PALETTE] = s.palette.name
        this[CUSTOM_COLORS] = s.customColors.joinToString(",")
        this[FONT] = s.font.name
        this[EXTERNAL_LYRICS] = s.externalLyrics
        this[LYRICS_SCALE] = s.lyricsTextScale
        this[INSTANT_MIX] = s.continueWithInstantMix
        this[RESUME_RECONNECT] = s.resumeOnHeadsetReconnect
        val name = s.localDisplayName
        if (name.isNullOrBlank()) remove(LOCAL_NAME) else this[LOCAL_NAME] = name
        val avatar = s.localAvatarPath
        if (avatar.isNullOrBlank()) remove(LOCAL_AVATAR) else this[LOCAL_AVATAR] = avatar
        this[PLAYLIST_COVERS] = json.encodeToString(coversSerializer, s.localPlaylistCovers)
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
        val GLASS = floatPreferencesKey("glass_intensity")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        /** Old format (enabled sections); replaced by HOME_HIDDEN so new sections appear by default. */
        val LEGACY_HOME_SECTIONS = stringSetPreferencesKey("home_sections")
        val HOME_HIDDEN = stringSetPreferencesKey("home_hidden")
        val PALETTE = stringPreferencesKey("accent_palette")
        val CUSTOM_COLORS = stringPreferencesKey("custom_colors")
        val FONT = stringPreferencesKey("font")
        val EXTERNAL_LYRICS = booleanPreferencesKey("external_lyrics")
        val LYRICS_SCALE = floatPreferencesKey("lyrics_scale")
        val INSTANT_MIX = booleanPreferencesKey("instant_mix")
        val RESUME_RECONNECT = booleanPreferencesKey("resume_on_reconnect")
        val LOCAL_NAME = stringPreferencesKey("local_display_name")
        val LOCAL_AVATAR = stringPreferencesKey("local_avatar_path")
        val PLAYLIST_COVERS = stringPreferencesKey("playlist_covers")
        val EQ_CAPS = stringPreferencesKey("eq_caps")
    }
}
