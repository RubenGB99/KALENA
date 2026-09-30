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

/** Home sections, in display order. Every one is built from real Jellyfin data. */
enum class HomeSection(val title: String, val description: String? = null) {
    QUICK_ACCESS("Accesos rápidos", "Lo último que has escuchado, en una rejilla"),
    SMART_MIXES("Tus mezclas", "Mezcla del día, favoritas, tus géneros y una década"),
    MOODS("Según tu estado de ánimo", "Agrupa los géneros de tu biblioteca por ambiente"),
    RECENT_ALBUMS("Vuelve a escuchar"),
    FORGOTTEN("Hace tiempo que no suenan", "Álbumes que escuchaste hace mucho"),
    UNDISCOVERED("Aún por descubrir", "Álbumes con canciones que nunca has puesto"),
    DECADE("Viaje en el tiempo", "Una década al azar de tu biblioteca"),
    RECENTLY_ADDED("Añadido recientemente"),
    MIXES("Mezclas de Jellyfin", "Mezclas instantáneas del servidor"),
    RECENT_ARTISTS("Artistas recientes"),
    MOST_PLAYED("Lo que más escuchas"),
    FAVORITES("Tus favoritos"),
    PLAYLISTS("Tus playlists"),
    REDISCOVER("Álbumes al azar"),
    RECENT_PLAYED("Canciones recientes"),
}

/** Accent palettes. Each one has three colours used for accents, gradients and backgrounds. */
enum class AccentPalette(val label: String, val colors: List<Long>) {
    SUNSET("Atardecer", listOf(0xFFFF4F7B, 0xFFFF9A62, 0xFFB04DFF)),
    AURORA("Aurora", listOf(0xFF34D399, 0xFF22B8F0, 0xFF7C5CFF)),
    OCEAN("Océano", listOf(0xFF3B82F6, 0xFF22D3EE, 0xFF6366F1)),
    VIOLET("Violeta", listOf(0xFFA855F7, 0xFFEC4899, 0xFF6366F1)),
    AMBER("Ámbar", listOf(0xFFFFB020, 0xFFFF6B3D, 0xFFF43F5E)),
    LIME("Lima", listOf(0xFF84CC16, 0xFF22C55E, 0xFF14B8A6)),
    CHERRY("Cereza", listOf(0xFFEF4444, 0xFFF97316, 0xFFDB2777)),
    GRAPHITE("Grafito", listOf(0xFFD4D4DC, 0xFF8E8E98, 0xFF5E5E6A)),
    /** Colours of the cover that is playing. */
    ARTWORK("Según la portada", listOf(0xFFFF4F7B, 0xFFFF9A62, 0xFFB04DFF)),
    /** Colours chosen by the user. */
    CUSTOM("Personalizada", emptyList()),
}

/** Typefaces. The bundled ones are open-source (SIL OFL); CUSTOM uses font files imported by the user. */
enum class FontChoice(val label: String, val description: String) {
    FIGTREE("Figtree", "Geométrica y limpia (predeterminada)"),
    JAKARTA("Plus Jakarta Sans", "Moderna, algo más ancha"),
    OUTFIT("Outfit", "Geométrica y redondeada"),
    MANROPE("Manrope", "Semi-condensada y técnica"),
    SYSTEM("Del sistema", "La fuente de tu dispositivo"),
    CUSTOM("Importada", "Tus propios archivos de fuente (p. ej. TT Norms Pro)"),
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
    val homeSections: Set<HomeSection> = HomeSection.entries.toSet() - HomeSection.RECENT_PLAYED,
    val palette: AccentPalette = AccentPalette.SUNSET,
    /** ARGB colours of the CUSTOM palette (1–3). */
    val customColors: List<Long> = listOf(0xFFFF4F7B, 0xFF7C5CFF, 0xFF22D3EE),
    val font: FontChoice = FontChoice.FIGTREE,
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
