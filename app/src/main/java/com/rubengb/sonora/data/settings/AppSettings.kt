package com.rubengb.sonora.data.settings

import com.rubengb.sonora.data.network.NetworkMode

enum class StreamQuality(val label: String, val description: String, val bitrate: Int?) {
    ORIGINAL("Original", "Archivo original sin transcodificar (FLAC, ALAC, MP3…). Máxima calidad, gapless.", null),
    AAC_320("AAC 320 kbps", "Jellyfin transcodifica a AAC. Ahorra datos; sin gapless garantizado.", 320_000),
    AAC_256("AAC 256 kbps", "Buena calidad con menos datos.", 256_000),
    AAC_128("AAC 128 kbps", "Para conexiones lentas.", 128_000),
}

enum class NormalizationMode(val label: String, val description: String) {
    OFF("Desactivada", "El volumen de cada pista se reproduce tal cual."),
    TRACK("Por pista", "Iguala el volumen percibido entre canciones."),
    ALBUM("Por álbum", "Mantiene las diferencias de volumen dentro de un álbum."),
    SMART("Inteligente", "Por álbum al escuchar un álbum en orden; por pista en el resto."),
}

enum class ThemeMode(val label: String) { SYSTEM("Según el sistema"), DARK("Oscuro"), LIGHT("Claro") }

enum class HomeSection(val title: String) {
    CONTINUE("Continuar escuchando"),
    RECENT_PLAYED("Reproducido recientemente"),
    RECENT_ALBUMS("Álbumes escuchados recientemente"),
    RECENT_ARTISTS("Artistas recientes"),
    RECENTLY_ADDED("Añadido recientemente"),
    MIXES("Mezclas de Jellyfin"),
    FAVORITES("Tus favoritos"),
    PLAYLISTS("Tus playlists"),
    MOST_PLAYED("Lo que más escuchas"),
    REDISCOVER("Redescubre tu biblioteca"),
}

data class AppSettings(
    val networkMode: NetworkMode = NetworkMode.AUTO,
    val wifiQuality: StreamQuality = StreamQuality.ORIGINAL,
    val mobileQuality: StreamQuality = StreamQuality.ORIGINAL,
    val normalization: NormalizationMode = NormalizationMode.OFF,
    val crossfadeSeconds: Int = 0,
    val crossfadeSkipContinuousAlbums: Boolean = true,
    val eqEnabled: Boolean = false,
    /** Device preset index, or -1 for custom band levels. */
    val eqPreset: Int = -1,
    val eqBandLevels: List<Int> = emptyList(),
    val bitPerfect: Boolean = false,
    val theme: ThemeMode = ThemeMode.DARK,
    val dynamicBackground: Boolean = true,
    val glassIntensity: Float = 0.6f,
    val reduceMotion: Boolean = false,
    val homeSections: Set<HomeSection> = HomeSection.entries.toSet(),
    val externalLyrics: Boolean = false,
    val lyricsTextScale: Float = 1f,
    val continueWithInstantMix: Boolean = true,
    val resumeOnHeadsetReconnect: Boolean = false,
    val localDisplayName: String? = null,
    val localAvatarPath: String? = null,
    val localPlaylistCovers: Map<String, String> = emptyMap(),
    val equalizerCapabilitiesJson: String? = null,
) {
    val crossfadeEnabled: Boolean get() = crossfadeSeconds > 0
}
