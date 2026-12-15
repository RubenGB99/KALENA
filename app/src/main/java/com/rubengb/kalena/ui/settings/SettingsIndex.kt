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
        SettingsEntry(SOUND, "Calidad", "Con Wi-Fi", "«Original» es el archivo tal cual, sin pérdida."),
        SettingsEntry(SOUND, "Calidad", "Con datos móviles", "Menos calidad gasta menos datos."),
        SettingsEntry(SOUND, "Volumen y paso entre canciones", "Igualar volumen", "Que todas las canciones suenen igual de fuerte."),
        SettingsEntry(SOUND, "Volumen y paso entre canciones", "Crossfade", "Funde el final de una canción con la siguiente."),
        SettingsEntry(SOUND, "Volumen y paso entre canciones", "Respetar álbumes continuos", "Sin fundido en álbumes sin pausas y conciertos."),
        SettingsEntry(SOUND, "Para expertos", "Ecualizador", "Ajusta graves, medios y agudos."),
        SettingsEntry(SOUND, "Para expertos", "Bit-perfect USB", "El sonido sin tocar en un DAC USB. Apaga ecualizador, volumen igualado y crossfade.", shown = { it.sdk >= 34 }),
        SettingsEntry(SOUND, "Para expertos", "Registro del sonido", "Qué pasó con el sonido de cada canción: cortes, silencios y por dónde salió. Sirve para encontrar fallos."),
        // Reproducción
        SettingsEntry(PLAYBACK, "Al acabar", "Reproducción automática", "Cuando se acaba lo que escuchas, sigue con música parecida de tu biblioteca."),
        SettingsEntry(PLAYBACK, "Auriculares", "Reanudar al reconectar", "Si se desconectan, la música vuelve sola al conectarlos (hasta 30 min)."),
        SettingsEntry(PLAYBACK, "Auriculares", "Seguir la música con los auriculares", "Al pasarlos desde otro dispositivo con Kalena, la música sigue aquí."),
        SettingsEntry(PLAYBACK, "Coche", "Kalena Connect en el coche", "Apagado, mientras estás en Coche este aparato queda fuera de Connect: no trae la música de los otros, no sigue a los auriculares y no se le ve ni se le controla desde ellos.", shown = { it.car }),
        SettingsEntry(PLAYBACK, "Gestos en las listas", "Deslizar a la derecha", "Al deslizar una canción hacia la derecha."),
        SettingsEntry(PLAYBACK, "Gestos en las listas", "Deslizar a la izquierda", "Al deslizar una canción hacia la izquierda."),
        SettingsEntry(PLAYBACK, "Favoritos", "Favoritos", "El corazón y las secciones de favoritos. Apagado se ocultan, sin borrarlos."),
        // Letras
        SettingsEntry(LYRICS, "Cómo se ven", "Mostrar letras", "El botón de la letra en el reproductor y su panel en la tablet."),
        SettingsEntry(LYRICS, "Cómo se ven", "Tamaño de la letra", "Lo grande que se ve el texto.", shown = notMaterial),
        SettingsEntry(LYRICS, "Cómo se ven", "Tipografía de las letras", "Solo para las letras; el resto de Kalena usa la de Diseño.", shown = notMaterial),
        SettingsEntry(LYRICS, "Cómo se ven", "Posición de las letras", "En la tablet o en horizontal, a qué lado de los controles va.", shown = notMaterial),
        SettingsEntry(LYRICS, "Cómo se ven", "Resaltar la línea actual", "La línea que suena, más brillante que las demás."),
        SettingsEntry(LYRICS, "Cómo se ven", "Modo karaoke", "Ilumina la letra palabra a palabra cuando la letra lo permite.", shown = { !it.galaxy }),
        SettingsEntry(LYRICS, "Cómo se ven", "Desplazamiento suave", "Anima el paso de una línea a otra."),
        SettingsEntry(LYRICS, "De dónde salen", "Buscar letras en lrc.red", "Busca la letra en lrc.red y la pone en lugar de la de Jellyfin. Solo envía título y artista."),
        SettingsEntry(LYRICS, "De dónde salen", "Guardar en Jellyfin", "Si la encontrada es mejor, se guarda allí para todos tus dispositivos.", shown = { it.settings.onlineLyrics }),
        SettingsEntry(LYRICS, "Toda la biblioteca", "Mejorar todas las letras", "Pone a cada canción la letra de lrc.red y la guarda en Jellyfin, poco a poco y con Wi-Fi.", shown = { it.settings.onlineLyrics && it.settings.saveOnlineLyrics }),
        // Descargas y espacio
        SettingsEntry(CACHE, "Descargas", "Calidad de descarga", "Para las canciones que descargues a partir de ahora."),
        SettingsEntry(CACHE, "Descargas", "Descargar solo con Wi-Fi", "Las descargas esperan al Wi-Fi para no gastar datos."),
        SettingsEntry(CACHE, "Descargas", "Eliminar todas las descargas", "Las borra del móvil; siguen en Jellyfin."),
        SettingsEntry(CACHE, "Caché de canciones", "Caché automática", "Guarda lo que escuchas para no volver a gastar datos."),
        SettingsEntry(CACHE, "Caché de canciones", "Límite de la caché", "Al llenarse borra lo más antiguo; nunca tus descargas."),
        SettingsEntry(CACHE, "Caché de canciones", "Precargar la siguiente canción", "Descarga la siguiente de la cola para que empiece al instante."),
        SettingsEntry(CACHE, "Caché de canciones", "Precargar también con datos", "Apagado, la precarga solo se hace con Wi-Fi."),
        SettingsEntry(CACHE, "Caché de canciones", "Vaciar caché de canciones", "Borra las canciones guardadas solas; no tus descargas."),
        SettingsEntry(CACHE, "Portadas y datos", "Borrar caché", "Vuelve a leer de Jellyfin las portadas y los datos."),
        SettingsEntry(CACHE, "Letras sin conexión", "Guardar letras en el dispositivo", "Guarda las letras que ves para tenerlas sin conexión."),
        SettingsEntry(CACHE, "Letras sin conexión", "Guardar la letra de lo que suena", "Guarda la letra de cada canción que suena, aunque no la abras."),
        SettingsEntry(CACHE, "Letras sin conexión", "Borrar letras guardadas", "Las de tus descargas no se borran."),
        // Diseño
        SettingsEntry(APPEARANCE, "Apariencia", "Estilo", "Cómo se ven el reproductor y las páginas de álbum, artista y playlist en el móvil y la tablet."),
        SettingsEntry(APPEARANCE, "Apariencia", "Tema", "Claro, oscuro o como el sistema."),
        SettingsEntry(APPEARANCE, "Apariencia", "Paleta de colores", "Colores de acento, degradados y fondos animados; en Material, el color de las pantallas sin portada propia."),
        SettingsEntry(APPEARANCE, "Apariencia", "Tipografía", "La letra de toda la app; también fuentes importadas."),
        SettingsEntry(APPEARANCE, "Pantalla y movimiento", "Modo de pantalla", "Móvil, Tablet o Coche."),
        SettingsEntry(APPEARANCE, "Pantalla y movimiento", "Portadas animadas", "Las portadas animadas se mueven en el reproductor, el álbum y la Biblioteca."),
        SettingsEntry(APPEARANCE, "Pantalla y movimiento", "Portadas animadas de Apple Music", "Las de los álbumes que la tienen en Apple Music, en el reproductor."),
        SettingsEntry(APPEARANCE, "Pantalla y movimiento", "Reducir movimiento", "Menos animaciones en toda la app."),
        SettingsEntry(APPEARANCE, "Páginas de artista", "Vídeo del artista en el móvil", "Su vídeo de Apple Music arriba de la página, sin sonido. En la tablet sale siempre.", shown = immersive),
        // Reproductor
        SettingsEntry(PLAYER, "Opciones del reproductor", "Tamaño de la portada", "Lo grande que se ve en el reproductor.", shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Bordes de la portada", "Esquinas más o menos redondeadas.", shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Sombra de la portada", "Una sombra suave bajo la portada.", shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Animación de la portada", "Cómo se mueve mientras suena.", shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Tamaño de los controles", "Reproducir, siguiente y anterior.", shown = notMaterial),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Controles con el color de la portada", "Aleatorio, repetir y la barra con el color más característico de la portada.", shown = { immersive(it) && !it.car }),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Botones aleatorio y repetir", "Junto a los controles del reproductor."),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Botón de favorito", "El corazón junto al nombre de la canción."),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Salida de audio", "Por dónde suena: altavoz, auriculares, Bluetooth o USB."),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Información técnica", "Formato y calidad de lo que suena (p. ej. FLAC • 24-bit/96 kHz)."),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Barra de progreso", "Por dónde va la canción y cuánto le queda."),
        SettingsEntry(PLAYER, "Opciones del reproductor", "Estilo de la barra de progreso", "Recta, ondulada u otras formas.", shown = { immersive(it) && it.car }),
        // Inicio y barra
        SettingsEntry(HOME, "Inicio", "Logo de Kalena", "Cómo se ve arriba de Inicio."),
    ) + HomeSection.entries.map { section ->
        SettingsEntry(HOME, "Inicio", section.title, section.description ?: "Una sección de Inicio.", shown = { it.settings.favorites || section != HomeSection.FAVORITES })
    } + listOf(
        SettingsEntry(HOME, "Barra de abajo", "Identificar canción", "Dónde está: en Buscar o en la barra."),
        SettingsEntry(HOME, "Barra de abajo", "Posición 1 · página 1", "Las secciones de la barra de abajo y su orden."),
        SettingsEntry(HOME, "Barra de abajo", "Compactar barras al desplazar", "Al bajar por una lista, las barras de abajo se encogen. Desactivado, se quedan siempre enteras."),
        SettingsEntry(HOME, "Barra de abajo", "Botón de la izquierda al compactar", "Con la barra compactada: el icono de la página en la que estás, o siempre una sección que eliges.", shown = { it.settings.collapseBars }),
        SettingsEntry(HOME, "Playlists", "Nombre de las playlists", "Sobre la portada, debajo o en los dos sitios."),
    ) + LibrarySection.entries.map { section ->
        SettingsEntry(LIBRARY, "Pestañas", section.title, section.description ?: "Una pestaña de la Biblioteca.", shown = { !section.materialOnly || it.settings.playerStyle == PlayerStyle.IMMERSIVE || it.settings.playerStyle == PlayerStyle.GALAXY })
    } + listOf(
        SettingsEntry(LIBRARY, "Revisar", "Revisar la biblioteca", "Busca en toda tu biblioteca lo que no sale bien y lo deja en un informe para enviar.", shown = { immersive(it) || it.settings.playerStyle == PlayerStyle.GALAXY }),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Fotos y logos de Apple Music", "Pone en Jellyfin las fotos y logos de tus artistas de Apple Music.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Portadas animadas de Apple Music", "Pone en Jellyfin las portadas animadas de tus álbumes.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Mantener al día con Apple Music", "Cada semana, con Wi-Fi, pone lo que falte o haya cambiado en Apple Music.", shown = admin),
        SettingsEntry(LIBRARY, "Apple Music y colaboraciones", "Separar colaboraciones", "Un artista por nombre en las canciones con varios juntos, cada uno con su página.", shown = admin),
        // Servidor
        SettingsEntry(CONNECTION, "Servidor", "Estado", "Si Kalena está conectada a Jellyfin. Toca para volver a comprobar."),
        SettingsEntry(CONNECTION, "Servidor", "Direcciones del servidor", "La dirección de casa y la exterior."),
        SettingsEntry(CONNECTION, "Servidor", "Elegir dirección", "Cuál usar: la de casa, la exterior o la que responda."),
        SettingsEntry(CONNECTION, "Servidor", "Servidor", "El nombre de tu servidor de Jellyfin."),
        SettingsEntry(CONNECTION, "Servidor", "Últimos intentos de conexión", "Qué dirección se probó, qué pasó y cuánto tardó. Sirve para ver por qué no conecta."),
        SettingsEntry(CONNECTION, "Reproducciones", "Reiniciar todas las reproducciones", "Pone a 0 las reproducciones de canciones y artistas y borra el historial de Kalena (estadísticas y Kalena Recap)."),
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
