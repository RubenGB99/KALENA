package com.rubengb.kalena.ui.settings

import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.data.settings.LibrarySection
import com.rubengb.kalena.data.settings.PlayerStyle
import java.text.Normalizer

/**
 * The search of «Ajustes» (3.6.20, Jorge, 5-dic: «hay que añadir un buscador en Ajustes»; he chose
 * «Lleva a la opción»). Every option of every section, with the group it is in and its
 * explanation, so the search finds it without opening the sections. [SettingsIndexTest] reads the
 * settings' code and fails if an option is missing here, so a new option is never left out.
 *
 * [shown]: only the options that the section shows now (the style, an administrator, the car…).
 */
data class SettingsEntry(
    val category: SettingsCategory,
    val group: String,
    val title: String,
    val summary: String? = null,
    val shown: (SettingsSearchContext) -> Boolean = { true },
) {
    /** «Sonido › Calidad», under the option's name in the results. */
    val path: String get() = if (group.isBlank() || group == category.title) category.title else "${category.title} › $group"
}

/** What decides which options a section shows. */
data class SettingsSearchContext(
    val settings: AppSettings,
    val material: Boolean,
    val galaxy: Boolean,
    val admin: Boolean,
    val car: Boolean,
    val sdk: Int,
)

object SettingsIndex {
    private val SOUND = SettingsCategory.SOUND
    private val PLAYBACK = SettingsCategory.PLAYBACK
    private val LYRICS = SettingsCategory.LYRICS
    private val CACHE = SettingsCategory.CACHE
    private val APPEARANCE = SettingsCategory.APPEARANCE
    private val PLAYER = SettingsCategory.PLAYER
    private val HOME = SettingsCategory.HOME
    private val LIBRARY = SettingsCategory.LIBRARY
    private val CONNECTION = SettingsCategory.CONNECTION
    private val ABOUT = SettingsCategory.ABOUT

    private val notMaterial: (SettingsSearchContext) -> Boolean = { !it.material }
    private val immersive: (SettingsSearchContext) -> Boolean = { it.settings.playerStyle == PlayerStyle.IMMERSIVE }
    private val admin: (SettingsSearchContext) -> Boolean = { it.admin }

    val entries: List<SettingsEntry> = listOf(
        // Sonido
        SettingsEntry(SOUND, "Calidad", "Con Wi-Fi", "«Original»: el archivo sin recomprimir."),
        SettingsEntry(SOUND, "Calidad", "Con datos móviles", null),
        SettingsEntry(SOUND, "Volumen y paso entre canciones", "Igualar volumen", "Normaliza el volumen entre canciones."),
        SettingsEntry(SOUND, "Volumen y paso entre canciones", "Crossfade", null),
        SettingsEntry(SOUND, "Volumen y paso entre canciones", "Respetar álbumes continuos", "Sin fundido en álbumes sin pausas y directos."),
        SettingsEntry(SOUND, "Para expertos", "Ecualizador", null),
        SettingsEntry(SOUND, "Para expertos", "Bit-perfect USB", "Salida sin procesar a un DAC USB. Desactiva ecualizador, normalización y crossfade.", shown = { it.sdk >= 34 }),
        SettingsEntry(SOUND, "Para expertos", "Registro del sonido", "Diagnóstico de cortes y silencios."),
        // Reproducción
        SettingsEntry(PLAYBACK, "Al acabar", "Reproducción automática", "Al terminar la cola, continúa con música similar."),
        SettingsEntry(PLAYBACK, "Auriculares", "Reanudar al reconectar", "Reanuda al reconectar los auriculares (hasta 30 min)."),
        SettingsEntry(PLAYBACK, "Auriculares", "Seguir la música con los auriculares", "Continúa aquí lo que sonaba en otro dispositivo al cambiar los auriculares."),
        SettingsEntry(PLAYBACK, "Coche", "Kalena Connect en el coche", "Desactivado, en modo Coche este dispositivo no aparece en Connect.", shown = { it.car }),
        SettingsEntry(PLAYBACK, "Gestos en las listas", "Deslizar a la derecha", null),
        SettingsEntry(PLAYBACK, "Gestos en las listas", "Deslizar a la izquierda", null),
        // Letras
        SettingsEntry(LYRICS, "Cómo se ven", "Mostrar letras", null),
        SettingsEntry(LYRICS, "Cómo se ven", "Tamaño de la letra", null, shown = notMaterial),
        SettingsEntry(LYRICS, "Cómo se ven", "Tipografía de las letras", null, shown = notMaterial),
        SettingsEntry(LYRICS, "Cómo se ven", "Posición de las letras", "En tablet u horizontal.", shown = notMaterial),
        SettingsEntry(LYRICS, "Cómo se ven", "Aspecto de la letra", "Apple Music: lo que no suena, difuminado. Spotify: el resto en el tono de la portada."),
        SettingsEntry(LYRICS, "Cómo se ven", "Resaltar la línea actual", null),
        SettingsEntry(LYRICS, "Cómo se ven", "Modo karaoke", "Palabra a palabra, si la letra lo incluye.", shown = { !it.galaxy }),
        SettingsEntry(LYRICS, "Cómo se ven", "Desplazamiento suave", null),
        SettingsEntry(LYRICS, "De dónde salen", "Buscar letras en lrc.red", "Letras mejor sincronizadas. Solo se envían título y artista.", shown = notMaterial),
        SettingsEntry(LYRICS, "De dónde salen", "Guardar en Jellyfin", "Guarda en el servidor las letras mejoradas.", shown = { it.settings.lyricsFromInternet }),
        SettingsEntry(LYRICS, "Toda la biblioteca", "Mejorar todas las letras", "Pone a cada canción la letra de lrc.red y la guarda en Jellyfin, poco a poco y con Wi-Fi.", shown = { it.settings.lyricsFromInternet && it.settings.saveOnlineLyrics }),
        SettingsEntry(LYRICS, "Letras sin conexión", "Guardar letras en el dispositivo", "Para verlas sin conexión."),
        SettingsEntry(LYRICS, "Letras sin conexión", "Guardar la letra de lo que suena", "Aunque no abras la letra."),
        SettingsEntry(LYRICS, "Letras sin conexión", "Borrar letras guardadas", "No afecta a las descargas."),
        // Descargas y espacio
        SettingsEntry(CACHE, "Descargas", "Calidad de descarga", "Se aplica a las nuevas descargas."),
        SettingsEntry(CACHE, "Descargas", "Descargar solo con Wi-Fi", null),
        SettingsEntry(CACHE, "Descargas", "Eliminar todas las descargas", "Se mantienen en el servidor."),
        SettingsEntry(CACHE, "Caché de canciones", "Caché automática", "Guarda lo que escuchas para ahorrar datos."),
        SettingsEntry(CACHE, "Caché de canciones", "Límite de la caché", "Al llenarse se borra lo más antiguo. No afecta a las descargas."),
        SettingsEntry(CACHE, "Caché de canciones", "Precargar la siguiente canción", "Para que empiece sin espera."),
        SettingsEntry(CACHE, "Caché de canciones", "Precargar también con datos", null),
        SettingsEntry(CACHE, "Caché de canciones", "Vaciar caché de canciones", "No afecta a las descargas."),
        SettingsEntry(CACHE, "Portadas y datos", "Borrar caché", "Portadas, fotos y datos. No afecta a descargas ni letras."),
        // Diseño
        SettingsEntry(APPEARANCE, "Apariencia", "Estilo", null),
        SettingsEntry(APPEARANCE, "Apariencia", "Tema", null),
        SettingsEntry(APPEARANCE, "Apariencia", "Paleta de colores", "En Material, para las pantallas sin portada propia."),
        SettingsEntry(APPEARANCE, "Apariencia", "Colores de Galaxy", "Sobrio, un solo tono o neutro y acento.", shown = { it.galaxy && !it.car }),
        SettingsEntry(APPEARANCE, "Apariencia", "Tipografía", "Incluye fuentes importadas."),
        SettingsEntry(APPEARANCE, "Pantalla y movimiento", "Modo de pantalla", null),
        SettingsEntry(APPEARANCE, "Portadas y vídeos", "Portadas animadas", null),
        SettingsEntry(APPEARANCE, "Portadas y vídeos", "Portadas animadas de Apple Music", "Las de Apple Music, en el reproductor."),
        SettingsEntry(APPEARANCE, "Pantalla y movimiento", "Reducir movimiento", null),
        SettingsEntry(APPEARANCE, "Portadas y vídeos", "Vídeo del artista en el móvil", "Sin sonido. En tablet se muestra siempre.", shown = immersive),
        // Reproductor
        SettingsEntry(PLAYER, "Opciones del reproductor", "Tamaño de la portada", null, shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Bordes de la portada", null, shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Sombra de la portada", null, shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Animación de la portada", null, shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Tamaño de los controles", null, shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Botones aleatorio y repetir", null),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Botón de favorito", null),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Salida de audio", null),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Información técnica", "Formato y calidad (p. ej. FLAC · 24-bit/96 kHz)."),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Barra de progreso", null),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Estilo de la barra de progreso", null, shown = { immersive(it) && it.car }),
        // Inicio y barra
        SettingsEntry(HOME, "Inicio", "Logo de Kalena", null),
    ) + HomeSection.entries.map { section ->
        SettingsEntry(HOME, "Inicio", section.title, section.description ?: "Una sección de Inicio.", shown = { it.settings.favorites || section != HomeSection.FAVORITES })
    } + listOf(
        SettingsEntry(HOME, "Barra de abajo", "Identificar canción", "Dónde está: en Buscar o en la barra."),
        SettingsEntry(HOME, "Barra de abajo", "Posición 1 · página 1", null),
        SettingsEntry(HOME, "Barra de abajo", "Compactar barras al desplazar", null),
        SettingsEntry(HOME, "Barra de abajo", "Botón de la izquierda al compactar", null, shown = { it.settings.collapseBars }),
    ) + LibrarySection.entries.map { section ->
        SettingsEntry(LIBRARY, "Pestañas", section.title, section.description ?: "Una pestaña de la Biblioteca.", shown = { !section.materialOnly || it.settings.playerStyle == PlayerStyle.IMMERSIVE || it.settings.playerStyle == PlayerStyle.GALAXY })
    } + listOf(
        SettingsEntry(LIBRARY, "Favoritos y playlists", "Favoritos", "Desactivado, se ocultan sin borrarse."),
        SettingsEntry(LIBRARY, "Favoritos y playlists", "Nombre de las playlists", null),
        SettingsEntry(LIBRARY, "Revisar", "Revisar la biblioteca", "Detecta problemas en álbumes, portadas, fotos, logos y letras y genera un informe (solo incluye nombres).", shown = { immersive(it) || it.settings.playerStyle == PlayerStyle.GALAXY }),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Fotos y logos de Apple Music", "Guarda en el servidor las fotos y logos de Apple Music de tus artistas.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Guardar portadas animadas en Jellyfin", "Guarda en el servidor las portadas animadas de Apple Music.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Mantener al día con Apple Music", "Semanalmente, con Wi-Fi.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Guardar géneros en Jellyfin", "Sustituye el género de cada canción por el de Apple Music. No modifica los archivos y se puede deshacer en este dispositivo.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Restaurar géneros originales", "Géneros que tenían las canciones en Jellyfin.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Separar colaboraciones", "Un artista por nombre en las canciones con varios juntos, cada uno con su página.", shown = admin),
        SettingsEntry(LIBRARY, "Reproducciones", "Reiniciar todas las reproducciones", "Pone a 0 las reproducciones y borra el historial de Kalena."),
        // Servidor
        SettingsEntry(CONNECTION, "Servidor", "Estado", "Toca para comprobar."),
        SettingsEntry(CONNECTION, "Servidor", "Direcciones del servidor", "La dirección de casa y la exterior."),
        SettingsEntry(CONNECTION, "Servidor", "Elegir dirección", "Casa, exterior o automática."),
        SettingsEntry(CONNECTION, "Servidor", "Nombre del servidor", "El nombre de tu servidor de Jellyfin."),
        SettingsEntry(CONNECTION, "Servidor", "Últimos intentos de conexión", "Diagnóstico de conexión."),
        // Acerca de Kalena
        SettingsEntry(ABOUT, "Kalena", "Versión", "La versión de Kalena que tienes."),
        SettingsEntry(ABOUT, "Kalena", "Créditos", "RubenGB y JorgeLion"),
        SettingsEntry(ABOUT, "Kalena", "Licencias", "Bibliotecas de código abierto"),
    )

    /**
     * The options whose name, explanation or group has every word of [query] (case and accents
     * aside), those found by name first. Empty for a blank query.
     */
    fun search(query: String, context: SettingsSearchContext): List<SettingsEntry> {
        val words = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return entries
            .asSequence()
            .filter { it.shown(context) }
            .mapNotNull { entry ->
                val title = normalize(entry.title)
                val all = title + " " + normalize(entry.summary.orEmpty()) + " " + normalize(entry.group) + " " + normalize(entry.category.title)
                if (words.any { it !in all }) return@mapNotNull null
                val rank = when {
                    words.all { w -> title.split(' ').any { it.startsWith(w) } } -> 0
                    words.all { it in title } -> 1
                    else -> 2
                }
                rank to entry
            }
            .sortedBy { it.first }
            .map { it.second }
            // The same option once (the index never lists one twice in a section, but be safe).
            .distinctBy { it.category to it.title }
            .toList()
    }

    internal fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .lowercase()
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
}
