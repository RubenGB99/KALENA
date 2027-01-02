package com.rubengb.kalena.data.settings

import com.rubengb.kalena.data.network.NetworkMode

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

/**
 * Galaxy's colours in the whole app (Jorge, 2-ene: «parece que ha vomitado un unicornio… lo digo en general»; he
 * liked the three of `docs/bocetos/galaxy-color.html`, so the three are offered).
 */
enum class GalaxyColors(val label: String, val description: String) {
    SOBRIO("Sobrio", "Aurora apagada; casi todo oscuro o de cristal y una sola tarjeta de color por pantalla"),
    TONO("Un solo tono", "Todo sale del color de lo que suena, en claros y oscuros"),
    NEUTRO("Neutro y acento", "Sin aurora: gris grafito y un único color en iconos, botones y bordes"),
}

enum class ThemeMode(val label: String) { SYSTEM("Según el sistema"), DARK("Oscuro"), BLACK("Negro (AMOLED)"), LIGHT("Claro") }

// ---- Full player look
enum class ArtworkSize(val label: String, val factor: Float) { SMALL("Pequeña", 0.72f), MEDIUM("Mediana", 0.86f), LARGE("Grande", 1f) }
enum class ArtworkShape(val label: String) { SQUARE("Rectangular"), ROUNDED("Redondeada"), CIRCLE("Circular") }
enum class ArtworkMotion(val label: String) { NONE("Sin animación"), PULSE("Encoger al pausar"), SPIN("Disco de vinilo girando") }
/**
 * «Estilo del reproductor» (Jorge's note of 14-oct): [GALAXY], the cover in a card on a dark,
 * slowly moving background of its colours (player, album, artist and playlist pages); [IMMERSIVE],
 * Kalena's own look as it is. Móvil and Tablet; Coche and the watch keep theirs.
 */
enum class PlayerStyle(val label: String, val description: String) {
    /**
     * Material (3.0.0, Rubén 2-nov): Material 3 Expressive, the colours of the cover that
     * plays. It takes Inmersivo's place; the constant keeps its old name because it is what saved
     * settings and the watch (WearProtocol.IMMERSIVE) already know.
     */
    IMMERSIVE("Material", "Material 3 Expressive, con los colores de cada portada."),
    GALAXY("Galaxy", "La portada en una tarjeta sobre un fondo oscuro con brillos de sus colores."),
}
enum class PlayerBackground(val label: String) { BLURRED("Portada desenfocada"), GRADIENT("Degradado de la portada"), SOLID("Color liso") }
enum class ControlsSize(val label: String, val factor: Float) { SMALL("Pequeños", 0.82f), NORMAL("Normales", 1f), LARGE("Grandes", 1.16f) }
/** Look of the full player's progress bar (the behaviour is the same for every style). */
enum class ProgressStyle(val label: String, val description: String) {
    CLASSIC("Clásica", "Línea fina que se ensancha al arrastrarla."),
    CAPSULE("Cápsula", "Barra gruesa y redondeada, como los controles de One UI."),
    KNOB("Con punto", "Línea fina con un punto que marca la posición."),
    WAVE("Onda", "La parte reproducida ondula suavemente mientras suena."),
}
/**
 * Where a playlist's name goes: written on its cover by Kalena ([onCover]) and/or in the text
 * under the cover ([nameBelow], with the song count when [countBelow]). The K is always there.
 */
enum class PlaylistNameStyle(val label: String, val description: String, val onCover: Boolean, val nameBelow: Boolean, val countBelow: Boolean) {
    COVER_AND_BELOW("En la portada y debajo", "El nombre sobre la portada y, debajo, el nombre y el número de canciones.", true, true, true),
    COVER_COUNT_BELOW("En la portada, con las canciones debajo", "El nombre sobre la portada y, debajo, solo el número de canciones.", true, false, true),
    COVER_ONLY("Solo en la portada", "El nombre sobre la portada y nada debajo.", true, false, false),
    BELOW_ONLY("Solo debajo", "La portada sin nombre y, debajo, el nombre y el número de canciones.", false, true, true),
}

enum class LyricsSize(val label: String, val scale: Float) { SMALL("Pequeño", 0.8f), NORMAL("Normal", 1f), LARGE("Grande", 1.25f) }
enum class LyricsPosition(val label: String) { RIGHT("A la derecha"), LEFT("A la izquierda") }

/** How the lyrics look (Jorge, 21-dic, with videos of both): as Apple Music or as Spotify. */
enum class LyricsLook(val label: String) {
    /** Big, the line being sung lit, the others dimmer and blurred (Galaxy and Material until 3.9.0). */
    APPLE("Como Apple Music"),
    /** Only the text (Jorge, 21-dic): the line being sung bigger, the others in the cover's tone, all easy to read, no blur. */
    SPOTIFY("Como Spotify"),
}

/**
 * Screen mode. MOBILE is the classic interface locked in portrait; TABLET is landscape with the
 * mini-player and the tab bar side by side at the bottom; CAR is a simple landscape screen
 * (playlists, mini-player and profile) meant to be used while driving.
 */
enum class ScreenMode(val label: String, val description: String) {
    MOBILE("Móvil", "La interfaz de siempre, siempre en vertical."),
    TABLET("Tablet", "En horizontal: navegación a la izquierda y mini-reproductor a la derecha."),
    CAR("Coche", "En horizontal y muy sencilla: tus playlists, el reproductor y tu perfil."),
}

/** How the Kalena logo is shown at the top of Home. */
enum class HomeHeaderStyle(val label: String) {
    LOGO_ONLY("Solo logo"),
    LOGO_CENTERED("Logo centrado"),
    CENTERED("Logo + texto centrados"),
    LEFT("Logo + texto a la izquierda"),
}

/** Home sections, in display order. Every one is built from real Jellyfin data. */
enum class HomeSection(val title: String, val description: String? = null) {
    // 22-dic, Inicio «tipo app de streaming» (Rubén): this order is Inicio's, in both styles; the
    // ones after STATIONS are the old sections, hidden at first (they repeated «lo último»).
    QUICK_ACCESS("Accesos rápidos", "Lo último que has escuchado"),
    SMART_MIXES("Tus mezclas", "Mezclas por estilo, favoritas y décadas"),
    DISCOVER("Descubre en tu biblioteca", "Canciones sin escuchar, según tu estilo"),
    NEW_FOR_YOU("Novedades para ti", "Últimas incorporaciones de tus artistas"),
    ESSENTIALS("Esenciales de tus artistas", "Los éxitos de tus artistas más escuchados"),
    RADIOS("Radios para ti", "Emisoras basadas en tu música"),
    WEEK("Tu semana", "Lo más escuchado en los últimos 7 días"),
    FORGOTTEN_FAVORITES("Favoritos olvidados", "Canciones que hace tiempo que no escuchas"),
    ON_THIS_DAY("Un día como hoy", "Lo que escuchabas este día otro año"),
    PLAYLISTS("Tus playlists"),
    STATIONS("Tus emisoras", "Las emisoras que has añadido"),
    RECENT_ALBUMS("Vuelve a escuchar"),
    FORGOTTEN("Hace tiempo que no suenan", "Álbumes que escuchaste hace mucho"),
    UNDISCOVERED("Aún por descubrir", "Álbumes con canciones que nunca has puesto"),
    DECADE("Viaje en el tiempo", "Una década al azar de tu biblioteca"),
    RECENTLY_ADDED("Añadido recientemente"),
    RECENT_ARTISTS("Artistas recientes"),
    MOST_PLAYED("Lo que más escuchas"),
    FAVORITES("Tus favoritos"),
    REDISCOVER("Álbumes al azar"),
    RECENT_PLAYED("Canciones recientes"),
    // 3.3.0 (Jorge, 18-nov: lo mismo en Galaxy y Material): Material's own, now in both and switchable.
    ARTIST_OF_DAY("Artista del día", "Uno de tus artistas recientes, cada día otro"),
    ;

    companion object {
        /** The old sections, off at first since Inicio «tipo app de streaming» (22-dic). */
        val OLD = setOf(RECENT_ALBUMS, FORGOTTEN, UNDISCOVERED, DECADE, RECENTLY_ADDED, RECENT_ARTISTS, MOST_PLAYED, FAVORITES, REDISCOVER, RECENT_PLAYED, ARTIST_OF_DAY)
    }
}

/**
 * What the Biblioteca page shows (Jorge, 4-nov: «opción de desactivar apartados de la página de la
 * biblioteca», phone and tablet, both styles). [PINNED] is Material's row of what you pinned.
 */
enum class LibrarySection(val title: String, val description: String? = null, val materialOnly: Boolean = false) {
    PINNED("Fijados", "La fila de arriba con lo que fijas", materialOnly = true),
    /** «Todo» (Jorge, 29-dic: «aquí añade Todo»): Material's and Galaxy's first tab; on unless switched off. */
    ALL("Todo", "Playlists, artistas y álbumes juntos", materialOnly = true),
    PLAYLISTS("Playlists"),
    ARTISTS("Artistas"),
    ALBUMS("Álbumes"),
    SONGS("Canciones"),
}

/** Accent palettes. Each one has three colours used for accents, gradients and backgrounds. */
enum class AccentPalette(val label: String, val colors: List<Long>) {
    /** Kalena's own colour (the logo's teal); the default. */
    KALENA("Kalena", listOf(0xFF3D7F7E, 0xFF5FA8A6, 0xFF2F6E8E)),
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
    /** Material You colours from the wallpaper (Android 12+). */
    WALLPAPER("Color dinámico", listOf(0xFFFF4F7B, 0xFFFF9A62, 0xFFB04DFF)),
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

/**
 * Quality of offline downloads. Anything below "Original" is converted by Jellyfin itself to
 * MP3 at a constant bitrate (seekable everywhere); nothing is re-encoded on the phone.
 */
enum class DownloadQuality(val label: String, val bitrate: Int?) {
    ORIGINAL("Original (sin conversión)", null),
    K320("320 kbps", 320_000),
    K256("256 kbps", 256_000),
    K192("192 kbps", 192_000),
    K160("160 kbps", 160_000),
    K128("128 kbps", 128_000),
    K96("96 kbps", 96_000),
}

/**
 * Destinations that can be placed in the tab bar's positions (Profile is fixed, always last).
 * Jorge's review of 2.57.0: from 1 to 8 of them, four to a page; Radio and «Identificar canción»
 * are chosen like any other (until then they were fixed on the second page).
 */
enum class NavSection(val label: String) {
    HOME("Inicio"),
    SEARCH("Buscar"),
    LIBRARY("Biblioteca"),
    SONGS("Canciones"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favoritos"),
    /** Live radio stations (Jorge's list of 26-oct): they play also without Jellyfin. */
    RADIO("Radio"),
    /** «Identificar canción». */
    IDENTIFY("Identificar canción"),
    /** «Nada» (Jorge's note of 16-oct, point 15): the position stays empty, the bar has fewer buttons. */
    NONE("Nada"),
    /**
     * Not selectable: "Sin conexión" is contextual and replaces the tabs only while Jellyfin is
     * unreachable. Kept so older saved settings still load (it is dropped by [sanitize]).
     */
    OFFLINE("Sin conexión");

    companion object {
        /** How many positions there are, and how many tabs fit on one page of the bar. */
        const val POSITIONS = 8
        const val PER_PAGE = 4

        /** The first page as it always was and, on the second, Radio and «Identificar canción». */
        val DEFAULT: List<NavSection> = listOf(HOME, SEARCH, LIBRARY, RADIO, IDENTIFY, NONE, NONE, NONE)

        /** Sections the user can place in the tab bar. */
        val selectable: List<NavSection> get() = entries.filter { it != OFFLINE }

        /**
         * Always [POSITIONS] positions: different sections, or «Nada» (any number of them), but
         * never all «Nada». Invalid values are dropped and missing positions are «Nada».
         *
         * Settings saved until 2.57.0 had only the three positions of the first page, with Radio
         * and «Identificar canción» fixed apart: they keep both, after their three.
         */
        fun sanitize(slots: List<NavSection>): List<NavSection> {
            if (slots.isEmpty()) return DEFAULT
            val legacy = slots.size <= 3 && RADIO !in slots && IDENTIFY !in slots
            val wanted = if (legacy) slots + listOf(RADIO, IDENTIFY) else slots
            val out = mutableListOf<NavSection>()
            for (s in wanted) {
                if (out.size == POSITIONS) break
                if (s == OFFLINE || (s != NONE && s in out)) continue
                out += s
            }
            while (out.size < POSITIONS) out += NONE
            if (out.all { it == NONE }) out[0] = HOME
            return out
        }

        /** The sections in the bar, in order (the «Nada» positions left out). */
        fun shown(slots: List<NavSection>): List<NavSection> = sanitize(slots).filter { it != NONE }

        /**
         * The bar's pages by position (Jorge, 3-nov): positions 1–4 are the first page and 5–8
         * the second, each without its «Nada» and without what [keep] leaves out (Favoritos when
         * off, «Identificar canción» when it lives in Buscar). A page left with nothing is not
         * shown: with 5–8 all «Nada» there is only the first. Never no page at all: Inicio then.
         */
        fun pages(slots: List<NavSection>, keep: (NavSection) -> Boolean = { true }): List<List<NavSection>> =
            sanitize(slots).chunked(PER_PAGE)
                .map { page -> page.filter { it != NONE && keep(it) } }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf(listOf(HOME)) }
    }
}

/** Apple Music's pictures «Fotos y logos de Apple Music» puts in Jellyfin (Jorge's note of 16-oct, point 11). */
enum class ApplePicture(val label: String) {
    PHOTO("Foto del artista"),
    WIDE("Imagen ancha de fondo"),
    LOGO("Logo"),
}

/** What swiping a song does (Jorge's note of 16-oct, point 9), on each side. */
enum class SwipeAction(val label: String) {
    QUEUE("A la cola"),
    PLAY_NEXT("Reproducir a continuación"),
    FAVORITE("Favorito o quitar de favoritos"),
    ADD_TO_PLAYLIST("Añadir a playlist"),
    GO_TO_ALBUM("Ir al álbum"),
    GO_TO_ARTIST("Ir al artista"),
    NONE("Ninguna"),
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
    /** Animated covers (animated WebP / GIF in Jellyfin) move on the big covers. */
    val animatedCovers: Boolean = true,
    /** Apple Music's moving covers of the albums (Jorge, 12-nov): always, only on wifi or never. */
    val appleMotion: AppleMotion = AppleMotion.WIFI,
    /** Favourites shown (hearts, Home's section and mix, Library's filter…); off hides them, keeping them in Jellyfin. */
    val favorites: Boolean = true,
    /**
     * «Compactar barras al desplazar» (Jorge's list of 26-oct, point 2): on, the bars at the bottom
     * fold while a list scrolls (as until now); off, they always stay whole. Both styles.
     */
    val collapseBars: Boolean = true,
    /**
     * The button on the left of the folded bar (Jorge's list of 8-nov): null, the page you are in
     * (as until now); a section, always that one, and a touch takes you there («interactivo»).
     */
    val compactLeft: NavSection? = null,
    /** «Gestos de deslizamiento»: swiping a song to the right and to the left. */
    val swipeRight: SwipeAction = SwipeAction.QUEUE,
    val swipeLeft: SwipeAction = SwipeAction.FAVORITE,
    /** Years whose Kalena Recap was seen to the end (the Home icon's cover is no longer blurred). */
    val recapSeen: Set<Int> = emptySet(),
    /** The year's playlist already created from the Recap (year → playlist id), so it is made once. */
    val recapPlaylists: Map<Int, String> = emptyMap(),
    val glassIntensity: Float = 0.6f,
    val reduceMotion: Boolean = false,
    /** Where playlists show their name (the Kalena logo is always on the cover). */
    val playlistNames: PlaylistNameStyle = PlaylistNameStyle.COVER_AND_BELOW,
    /** What the Biblioteca page shows; all by default (hidden ones are saved, so new ones appear). */
    val librarySections: Set<LibrarySection> = LibrarySection.entries.toSet(),
    val homeSections: Set<HomeSection> = HomeSection.entries.toSet() - HomeSection.OLD,
    val homeHeader: HomeHeaderStyle = HomeHeaderStyle.LEFT,
    /** Inicio's header in style Material: its own, the K in the middle by default (Rubén's prototype). */
    val materialHomeHeader: HomeHeaderStyle = HomeHeaderStyle.LOGO_CENTERED,
    /** Chosen screen mode; null = not chosen yet (Móvil on phones, Tablet on large screens). */
    val screenMode: ScreenMode? = null,
    /** Version the user chose not to be reminded about ("No recordar"). */
    val skippedUpdate: String? = null,
    val palette: AccentPalette = AccentPalette.KALENA,
    /** ARGB colours of the CUSTOM palette (1–3). */
    val customColors: List<Long> = listOf(0xFFFF4F7B, 0xFF7C5CFF, 0xFF22D3EE),
    val font: FontChoice = FontChoice.FIGTREE,
    /**
     * Style Material's own palette (Jorge, 4-nov: «Paleta de colores y tipografía añádelo también
     * en Material»). Its own, so Galaxy's is kept: «Según la portada» by default, as Material was.
     */
    val materialPalette: AccentPalette = AccentPalette.ARTWORK,
    /** Style Material's typeface; null is Google Sans Flex, Material's own. */
    val materialFont: FontChoice? = null,
    /** The tab bar's positions, in order (see [NavSection.sanitize]). */
    val navSlots: List<NavSection> = NavSection.DEFAULT,
    /**
     * Where «Identificar canción» lives (Jorge, 3-nov): in Buscar, as a button in its search bar
     * (it then leaves the bar), or in the bar, as one of its positions. Null until chosen: then
     * Material has it in Buscar and Galaxy in the bar (see [identifyLivesInSearch]).
     */
    val identifyInSearch: Boolean? = null,
    /** Per-section view mode, columns and spacing (sections not present use their default). */
    val viewConfigs: Map<ViewSection, ViewConfig> = emptyMap(),
    // ---- Cache & offline
    /** Keep recently played songs on the device (evicted automatically, oldest first). */
    val autoCacheEnabled: Boolean = true,
    val autoCacheLimitMb: Int = 2048,
    /** Fetch the next song of the queue while the current one plays. */
    val preloadNext: Boolean = true,
    /** Allow the preload on mobile data (independent from "downloads only on Wi-Fi"). */
    val preloadOnMobile: Boolean = true,
    val downloadQuality: DownloadQuality = DownloadQuality.ORIGINAL,
    val downloadWifiOnly: Boolean = true,
    // ---- Player
    val artworkSize: ArtworkSize = ArtworkSize.LARGE,
    val artworkShape: ArtworkShape = ArtworkShape.ROUNDED,
    val artworkShadow: Boolean = true,
    val artworkMotion: ArtworkMotion = ArtworkMotion.PULSE,
    val controlsSize: ControlsSize = ControlsSize.NORMAL,
    val showShuffleRepeat: Boolean = true,
    val showFavoriteButton: Boolean = true,
    val showOutputChip: Boolean = true,
    val showTechInfo: Boolean = true,
    val showProgressBar: Boolean = true,
    val progressStyle: ProgressStyle = ProgressStyle.CLASSIC,
    // ---- Lyrics
    val showLyrics: Boolean = true,
    val lyricsPosition: LyricsPosition = LyricsPosition.RIGHT,
    val lyricsHighlight: Boolean = true,
    val lyricsLook: LyricsLook = LyricsLook.APPLE,
    /** Galaxy's colours (Ajustes → Apariencia, only with Galaxy). */
    val galaxyColors: GalaxyColors = GalaxyColors.SOBRIO,
    val lyricsSmoothScroll: Boolean = true,
    /** Karaoke: the line being sung lights up word by word (full lyrics and preview). */
    val lyricsKaraoke: Boolean = true,
    /**
     * Móvil: the artist's moving picture from Apple Music at the top of their page, as on tablets
     * (Rubén, 15-oct: for whoever wants it; off by default, it is video).
     */
    val artistVideoPhone: Boolean = false,
    /** «Estilo del reproductor»: Inmersivo by default, so nobody finds the screen changed. */
    val playerStyle: PlayerStyle = PlayerStyle.IMMERSIVE,
    /** Administrators: Apple Music's artist photos and logos kept up to date in Jellyfin (weekly and on each artist's page). */
    val appleSync: Boolean = true,
    /** «Guardar géneros en Jellyfin» (3.12.5): off until asked for, as it changes the server. */
    val genresToJellyfin: Boolean = false,
    /** Which of Apple's pictures are put in Jellyfin, by hand and by «Mantener al día» (point 11). */
    val applePictures: Set<ApplePicture> = ApplePicture.entries.toSet(),
    /** Look for lyrics on lrc.red: by syllables, word by word or by line, as it has them (3.1.10). */
    val onlineLyrics: Boolean = true,
    /** Save in Jellyfin the better lyrics found (when this user may manage lyrics there). */
    val saveOnlineLyrics: Boolean = true,
    /** Keep lyrics on the device once loaded, so they can be read without connection. */
    val lyricsCacheEnabled: Boolean = true,
    /** Save the lyrics (from Jellyfin) of each song that plays, even if the lyrics view is not opened. */
    val lyricsAutoSave: Boolean = true,
    val lyricsTextScale: Float = 1f,
    val continueWithInstantMix: Boolean = true,
    /** Music paused because the headphones left goes on when they come back. */
    val resumeOnHeadsetReconnect: Boolean = true,
    /** Kalena Connect: headphones moved to this device from another one bring its music along. */
    val followHeadphones: Boolean = true,
    /**
     * Kalena Connect in the car (Jorge, 4-dic): off, this device is out of Connect altogether while
     * in Coche — it brings nothing from the others, does not follow the headphones, is not listed
     * on the others nor controlled from them. Only in Coche: out of it, Connect works as always.
     */
    val carConnect: Boolean = true,
    val localDisplayName: String? = null,
    val localAvatarPath: String? = null,
    val localPlaylistCovers: Map<String, String> = emptyMap(),
    /**
     * In which modes each playlist shows (Jorge, 8-dic, «por playlist»): its id → the modes' names
     * (`MOBILE,TABLET,CAR`). A playlist not here shows in all of them.
     */
    val playlistModes: Map<String, String> = emptyMap(),
    val equalizerCapabilitiesJson: String? = null,
) {
    /** The modes [playlistId] shows in (all, unless chosen). */
    fun playlistModesOf(playlistId: String): Set<ScreenMode> =
        playlistModes[playlistId]?.split(',')?.mapNotNull { n -> ScreenMode.entries.firstOrNull { it.name == n } }?.toSet() ?: ScreenMode.entries.toSet()

    val crossfadeEnabled: Boolean get() = crossfadeSeconds > 0

    /**
     * Lyrics looked for on lrc.red by themselves: only in Galaxy, where it is chosen. Not in Material since
     * 3.19.40 (Rubén, 29-dic: «ya no quiero lrc.red, usaré letras puestas manualmente», «puedes dejarlo
     * porque otras personas que usan Galaxy si lo usan»): there, the lyrics are the ones in Jellyfin.
     */
    val lyricsFromInternet: Boolean get() = onlineLyrics && playerStyle != PlayerStyle.IMMERSIVE

    // Jorge's note of 16-oct, points 3, 4 and 6: these were switches, now each style decides.
    /** Artist and album pages as Apple Music shows them (logo, picture fading into the page, colours): Inmersivo. */
    // 3.0.0: Material takes Inmersivo's place and leaves Apple Music behind (Rubén, 28-oct): no
    // Apple looks in any style now.
    val appleLooks: Boolean get() = false
    /** Their latest looks (page colour from the picture, the artist's moving picture…): Inmersivo. */
    val immersiveMode: Boolean get() = false
    /** Colours and blurred backgrounds from the cover: always. */
    val dynamicBackground: Boolean get() = true
    /** The player's background: the blurred cover, as blurred as it looked best. */
    val playerBackground: PlayerBackground get() = PlayerBackground.BLURRED
    val backgroundBlur: Float get() = 0.5f

    fun effectiveScreenMode(largeScreen: Boolean): ScreenMode = screenMode ?: if (largeScreen) ScreenMode.TABLET else ScreenMode.MOBILE

    val lyricsSize: LyricsSize get() = LyricsSize.entries.minBy { kotlin.math.abs(it.scale - lyricsTextScale) }

    fun viewConfig(section: ViewSection): ViewConfig = section.sanitize(viewConfigs[section])
}

/** Where «Identificar canción» lives in this style: chosen in Ajustes, else Buscar in Material and the bar in Galaxy. */
fun AppSettings.identifyLivesInSearch(material: Boolean): Boolean = identifyInSearch ?: material

/** When Kalena shows the albums' moving covers from Apple Music. */
enum class AppleMotion(val label: String) { ALWAYS("Siempre"), WIFI("Solo con wifi"), NEVER("Nunca") }
