package com.rubengb.kalena.desktop.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** What Kalena keeps on this computer (never the password, never the token in plain text). */
@Serializable
data class Prefs(
    val deviceId: String = UUID.randomUUID().toString(),
    val server: String? = null,
    val userId: String? = null,
    val userName: String? = null,
    /** «Galaxy» or «Material», as on the phone. */
    val galaxy: Boolean = true,
    val volume: Int = 100,
    val reduceMotion: Boolean = false,
    /** Material's window: what is open at the right («COLA», «LETRA» or nothing). */
    val sidePanel: String = "COLA",
    /** Inicio's sections put away (names of [HomeSection]). */
    val homeHidden: Set<String> = emptySet(),
    /** Material's window: how «Canciones» is ordered (a [com.rubengb.kalena.desktop.ui.pc.Col] and «+» or «-»). */
    val songsOrder: String = "ADDED-",
    /** Material's window (29-dic): how wide its menu and its panel are (dp), dragged by their edges. */
    val sideWidth: Int = 228,
    val panelWidth: Int = 300,
    /** Its size, in %, over Windows' own scale. */
    val uiSize: Int = 100,
    /** Its lists: «COMPACT», «NORMAL» or «WIDE». */
    val rows: String = "NORMAL",
    /** Columns taken out of its lists ([com.rubengb.kalena.desktop.ui.pc.Col] names). */
    val hiddenColumns: Set<String> = emptySet(),
    /** Windows' notice with each new song while Kalena is not in front. */
    val songNotice: Boolean = false,
    /** Where it sounds (mpv's name of the output; «auto»: Windows' own choice). */
    val audioDevice: String = "auto",
    /** Ajustes → Sonido (as the phone's): «Calidad», a [StreamQuality] name. */
    val streamQuality: String = "ORIGINAL",
    /** Ajustes → Sonido: «Normalizar volumen» (the files' ReplayGain, through mpv). */
    val normalize: Boolean = false,
    /** Ajustes → Sonido: «Modo exclusivo» (WASAPI exclusive: the sound only for Kalena). */
    val exclusive: Boolean = false,
    /** Ajustes → Reproducción: «Reproducción automática» (when the queue ends, similar songs). */
    val autoplay: Boolean = false,
    /** Where the window was (screen pixels) and whether it was maximised; null the first time. */
    val windowBounds: WindowBounds? = null,
    val maximized: Boolean = true,
    /** When Kalena last asked whether there is a newer version (ms), for «Última comprobación». */
    val lastUpdateCheck: Long = 0,
    /** The version that opened last time: another one now has just been installed. */
    val lastVersion: String = "",
    /**
     * Ajustes → Inicio y barra (Jorge's Windows list 2, point 1): what each of the places of the bar
     * of sections shows ([NavSection] names; «NADA» leaves it empty), as on the phone. Four since
     * list 3, point 2 (the fourth, «Canciones», for those who had three: see [Store.prefs]).
     */
    val navPositions: List<String> = listOf("PLAYLISTS", "ARTISTAS", "ALBUMES", "CANCIONES"),
    /** «Nombre de las playlists» (point 2), as on the phone: a [PlaylistNames] name. */
    val playlistNames: String = "COVER_COUNT_BELOW",
    /** Ajustes → Minirreproductor (point 4): where it comes out, a [MiniCorner] name. */
    val miniCorner: String = "BOTTOM_RIGHT",
    /** «Siempre encima» of the mini player (point 3). */
    val miniOnTop: Boolean = true,
    /**
     * Closing the window leaves Kalena in the system tray (Windows 1.9.0, Jorge, 23-nov): the music
     * goes on and the other devices can send it here; «Salir» in the tray's menu closes it for real.
     */
    val keepInTray: Boolean = true,
    /** Where the mini player was left (screen pixels), for «Donde lo dejé». */
    val miniPlace: WindowBounds? = null,
    /** Material: the cover over other programs while Kalena is minimised, and where it was left. */
    val floating: Boolean = true,
    /** Material: the artists with Apple Music's picture, logo and moving picture. */
    val applePictures: Boolean = true,
    val floatingPlace: WindowBounds? = null,
    /** With WindLion open (its island is Kalena's mini player), no floating cover of Kalena's (Jorge, 1-ene). */
    val islandYield: Boolean = true,
    /** Galaxy's «Visualización» of each section (Windows list 2, G6), by the section's name. */
    val views: Map<String, ViewPref> = emptyMap(),
    /** The order of the playlists (Windows list 3, point 10), shared with the phone through Jellyfin. */
    val playlistOrder: PlaylistOrder = PlaylistOrder(),
    /** Ajustes → Radio (Windows list 3, point 9): the stations added, in their order (this computer's own). */
    val radio: List<RadioStation> = emptyList(),
    /** Jorge's four were already looked for once. */
    val radioSeeded: Boolean = false,
    /** The station heard last (its uuid), for Radio's «Escuchada recientemente» as on the tablet. */
    val lastRadio: String? = null,
    /**
     * Galaxy's sections in the bar at the top (Jorge's list of 8-nov: «añadir las demás categorías
     * y poderlas elegir en las pestañas»), four places of [GalaxyTab] names («NADA» leaves one
     * empty). Biblioteca and Radio as until now.
     */
    val galaxyTabs: List<String> = listOf("BIBLIOTECA", "RADIO", "NADA", "NADA"),
    /** Galaxy's «Biblioteca» rows that are off ([LibraryRow] names), as the phone's «Apartados». */
    val libraryHidden: Set<String> = emptySet(),
)

/** Ajustes → Sonido → Calidad: the phone's four (null bitrate: the original file). */
enum class StreamQuality(val label: String, val description: String, val bitrate: Int?) {
    ORIGINAL("Original", "El archivo tal cual, sin pérdida (FLAC, ALAC, MP3…).", null),
    AAC_320("AAC 320 kbps", "Jellyfin lo convierte a AAC: gasta menos.", 320_000),
    AAC_256("AAC 256 kbps", "Buena calidad con menos datos.", 256_000),
    AAC_128("AAC 128 kbps", "Para conexiones lentas.", 128_000),
}

/** What a place of Galaxy's bar at the top can open (Jorge's list of 8-nov). */
enum class GalaxyTab(val label: String) {
    BIBLIOTECA("Biblioteca"), RADIO("Radio"), PLAYLISTS("Playlists"), ARTISTAS("Artistas"), ALBUMES("Álbumes"), CANCIONES("Canciones"), NADA("Nada"),
}

/** The rows of Galaxy's «Biblioteca» (Jorge's list of 8-nov: chosen as on the phone). */
enum class LibraryRow(val label: String) {
    // The phone's tabs, in its order (Jorge, 13-nov: each tab its own page, as on Android).
    CANCIONES("Canciones"), ALBUMES("Álbumes"), ARTISTAS("Artistas"), PLAYLISTS("Playlists"),
}

/** How a section shows its things (Windows list 2, G6, as the phone's «Visualización»). */
@Serializable
data class ViewPref(
    /** «GRID» or «LIST». */
    val mode: String = "GRID",
    /** 0 = automatic. */
    val columns: Int = 0,
    /** «COMPACT», «NORMAL» or «WIDE». */
    val spacing: String = "NORMAL",
    /** Playlists only: «NAME», «NAME_DESC» or «SONGS». */
    val order: String = "NAME",
)

/** What a place of the bar of sections can show (Windows list 2, point 1). */
enum class NavSection(val label: String) { PLAYLISTS("Playlists"), ARTISTAS("Artistas"), ALBUMES("Álbumes"), CANCIONES("Canciones"), RADIO("Radio"), NADA("Nada") }

/** «Nombre de las playlists» (Windows list 2, point 2), the phone's four options. */
enum class PlaylistNames(val label: String, val description: String, val onCover: Boolean, val nameBelow: Boolean, val countBelow: Boolean) {
    COVER_AND_BELOW("En la portada y debajo", "El nombre sobre la portada y, debajo, el nombre y el número de canciones.", true, true, true),
    COVER_COUNT_BELOW("En la portada, con las canciones debajo", "El nombre sobre la portada y, debajo, solo el número de canciones.", true, false, true),
    COVER_ONLY("Solo en la portada", "El nombre sobre la portada y nada debajo.", true, false, false),
    BELOW_ONLY("Solo debajo", "La portada sin nombre y, debajo, el nombre y el número de canciones.", false, true, true),
}

/** Where the mini player comes out (Windows list 2, point 4). */
enum class MiniCorner(val label: String, val description: String?) {
    BOTTOM_RIGHT("Abajo a la derecha", "Justo encima de la barra de tareas, junto al reloj."),
    BOTTOM_LEFT("Abajo a la izquierda", null),
    TOP_RIGHT("Arriba a la derecha", null),
    TOP_LEFT("Arriba a la izquierda", null),
    LAST("Donde lo dejé", "Si lo mueves, la próxima vez sale en ese mismo sitio."),
}

@Serializable
data class WindowBounds(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * Kalena's folder on this computer (%APPDATA%\Kalena on Windows): the preferences in a JSON file
 * and the session's token encrypted with Windows' own protection for the signed-in Windows user
 * (DPAPI), so no other user, nor a copy of the file on another computer, can read it. Outside
 * Windows (only while developing) the token is not kept at all.
 */
class Store(val dir: File = defaultDir()) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val prefsFile get() = File(dir, "prefs.json")
    private val tokenFile get() = File(dir, "session.bin")

    /** The last ones: the disk is only read once, on opening. */
    @Volatile private var kept: Prefs? = null

    fun prefs(): Prefs = kept ?: (onTheWay[prefsFile.absoluteFile] ?: read() ?: Prefs().also(::save)).also { kept = it }

    /** What could not be read is not lost under the new ones: it stays beside them. */
    private fun aside(): Prefs? { runCatching { prefsFile.copyTo(File(dir, "prefs-anterior.json"), overwrite = true) }; return null }

    private fun read(): Prefs? {
        // (Held a moment by the antivirus or a backup: tried again, never taken for a first time, which would forget everything.)
        for (n in 0 until 6) {
            if (!prefsFile.exists()) return null
            val text = runCatching { prefsFile.readText() }.getOrNull()
            if (text == null) { Thread.sleep(80); continue }
            return runCatching { json.decodeFromString(Prefs.serializer(), text) }.getOrNull()?.let(::withFourPlaces) ?: aside()
        }
        return aside()
    }

    /**
     * Windows list 3, point 2: the bar has four places. Whoever had three gets «Canciones» in the
     * fourth (the sections no longer repeat inside, so it is how to reach it), or «Nada» if
     * «Canciones» was already in one of the three.
     */
    private fun withFourPlaces(p: Prefs): Prefs {
        if (p.navPositions.size >= NAV_PLACES) return p
        val fill = List(NAV_PLACES - p.navPositions.size) { i -> if (i == 0 && "CANCIONES" !in p.navPositions) "CANCIONES" else "NADA" }
        return p.copy(navPositions = p.navPositions + fill)
    }

    /**
     * Kept at once for who asks, and written apart: the disk (and Windows' antivirus, which looks at each
     * file) never holds the click that changed it. Several in a row are written once, the last one.
     */
    fun save(p: Prefs) {
        val file = prefsFile.absoluteFile
        kept = p
        onTheWay[file] = p
        apart {
            val last = onTheWay[file] ?: return@apart
            for (n in 0 until 6) if (runCatching {
                dir.mkdirs()
                val tmp = File(dir, "prefs.json.tmp")
                tmp.writeText(json.encodeToString(Prefs.serializer(), last))
                // The old one is there until the new one takes its place: never a moment without either.
                java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }.isSuccess) { onTheWay.remove(file, last); break } else Thread.sleep(80)
        }
    }


    fun update(change: (Prefs) -> Prefs): Prefs = change(prefs()).also(::save)

    /** The kept session, if there is one and this Windows user can open it. */
    fun session(): Session? {
        val p = prefs()
        val server = p.server ?: return null
        val userId = p.userId ?: return null
        val token = runCatching { Protect.unprotect(tokenFile.readBytes())?.toString(Charsets.UTF_8) }.getOrNull() ?: return null
        return Session(server, userId, p.userName ?: "", token)
    }

    fun keep(s: Session) {
        update { it.copy(server = s.server, userId = s.userId, userName = s.userName) }
        val sealed = Protect.protect(s.token.toByteArray(Charsets.UTF_8))
        if (sealed != null) tokenFile.writeBytes(sealed) else tokenFile.delete()
    }

    fun forget() {
        tokenFile.delete()
        update { it.copy(userId = null, userName = null) }
    }

    companion object {
        /** Places of the bar of sections (Windows list 3, point 2). */
        const val NAV_PLACES = 4

        /** The preferences not written yet, by their file. */
        private val onTheWay = java.util.concurrent.ConcurrentHashMap<File, Prefs>()
        private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "kalena-prefs").apply { isDaemon = true } }

        /** Something for the disk, in its turn and never in the window's thread. */
        internal fun apart(run: () -> Unit) { writer.execute { runCatching(run) } }

        /** Waits until everything asked to be kept is on the disk (before Kalena ends). */
        internal fun settle() { runCatching { writer.submit {}.get(3, java.util.concurrent.TimeUnit.SECONDS) } }

        init {
            Runtime.getRuntime().addShutdownHook(Thread(::settle))
        }

        fun defaultDir(): File {
            val appData = System.getenv("APPDATA")
            return if (appData != null) File(appData, "Kalena") else File(System.getProperty("user.home"), ".kalena")
        }
    }
}

/** Windows' DPAPI for the current user; null outside Windows (nothing is then kept). */
internal object Protect {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    fun protect(data: ByteArray): ByteArray? =
        if (!windows) null else runCatching { com.sun.jna.platform.win32.Crypt32Util.cryptProtectData(data) }.getOrNull()

    fun unprotect(data: ByteArray): ByteArray? =
        if (!windows) null else runCatching { com.sun.jna.platform.win32.Crypt32Util.cryptUnprotectData(data) }.getOrNull()
}
