package com.rubengb.kalena.ui.settings

import com.rubengb.kalena.data.settings.HomeSection

/** The symbol of each option of «Ajustes» in style Material, by its name (SettingSymbolsTest: all of them, and all in the font). */
internal val settingSymbols: Map<String, String> = mapOf(
    // Sonido
    "Con Wi-Fi" to "wifi", "Con datos móviles" to "phone_android", "Igualar volumen" to "volume_up", "Crossfade" to "blur_linear",
    "Respetar álbumes continuos" to "album", "Ecualizador" to "tune", "Bit-perfect USB" to "graphic_eq", "Registro del sonido" to "description",
    // Reproducción
    "Reproducción automática" to "all_inclusive", "Reanudar al reconectar" to "headphones", "Seguir la música con los auriculares" to "devices",
    "Kalena Connect en el coche" to "directions_car", "Deslizar a la derecha" to "arrow_forward", "Deslizar a la izquierda" to "arrow_back",
    // Letras
    "Mostrar letras" to "lyrics", "Aspecto de la letra" to "style", "Resaltar la línea actual" to "segment", "Modo karaoke" to "mic",
    "Desplazamiento suave" to "swap_vert", "Buscar letras en lrc.red" to "public", "Guardar en Jellyfin" to "backup", "Mejorar todas las letras" to "auto_awesome",
    "Guardar letras en el dispositivo" to "download", "Guardar la letra de lo que suena" to "music_note", "Borrar letras guardadas" to "delete",
    // Descargas y espacio
    "Calidad de descarga" to "high_quality", "Descargar solo con Wi-Fi" to "wifi", "Eliminar todas las descargas" to "delete_sweep", "Caché automática" to "cached",
    "Límite de la caché" to "storage", "Precargar la siguiente canción" to "skip_next", "Precargar también con datos" to "phone_android",
    "Vaciar caché de canciones" to "cleaning_services", "Borrar caché" to "delete",
    // Diseño
    "Estilo" to "widgets", "Tema" to "contrast", "Paleta de colores" to "palette", "Tipografía" to "text_fields", "Modo de pantalla" to "devices",
    "Reducir movimiento" to "animation", "Portadas animadas" to "play_circle", "Portadas animadas de Apple Music" to "album", "Vídeo del artista en el móvil" to "artist",
    // Reproductor
    "Botones aleatorio y repetir" to "shuffle", "Botón de favorito" to "favorite", "Salida de audio" to "speaker", "Información técnica" to "info",
    "Barra de progreso" to "timer", "Estilo de la barra de progreso" to "waves",
    // Inicio y barra
    "Logo de Kalena" to "image", "Identificar canción" to "music_note", "Compactar barras al desplazar" to "unfold_less", "Botón de la izquierda al compactar" to "dock",
    // Biblioteca
    "Fijados" to "push_pin", "Todo" to "grid_view", "Playlists" to "queue_music", "Artistas" to "person", "Álbumes" to "album", "Canciones" to "music_note",
    "Favoritos" to "favorite", "Nombre de las playlists" to "text_fields", "Revisar la biblioteca" to "manage_search", "Revisar otra vez" to "refresh",
    "Fotos y logos de Apple Music" to "photo_camera", "Guardar portadas animadas en Jellyfin" to "play_circle", "Mantener al día con Apple Music" to "sync",
    "Guardar géneros en Jellyfin" to "category", "Restaurar géneros originales" to "restore", "Separar colaboraciones" to "group",
    "Reiniciar todas las reproducciones" to "restart_alt",
    // Servidor
    "Estado" to "sensors", "Direcciones del servidor" to "link", "Elegir dirección" to "swap_horiz", "Nombre del servidor" to "dns", "Últimos intentos de conexión" to "history",
    // Acerca de Kalena
    "Versión" to "info", "Créditos" to "people", "Licencias" to "article",
) + HomeSection.entries.associate {
    it.title to when (it) {
        HomeSection.QUICK_ACCESS -> "grid_view"
        HomeSection.SMART_MIXES -> "auto_awesome"
        HomeSection.DISCOVER -> "explore"
        HomeSection.NEW_FOR_YOU -> "new_releases"
        HomeSection.ESSENTIALS -> "star"
        HomeSection.RADIOS -> "podcasts"
        HomeSection.WEEK -> "calendar_month"
        HomeSection.FORGOTTEN_FAVORITES, HomeSection.FAVORITES -> "favorite"
        HomeSection.ON_THIS_DAY -> "today"
        HomeSection.PLAYLISTS -> "queue_music"
        HomeSection.STATIONS -> "radio"
        HomeSection.RECENT_ALBUMS -> "replay"
        HomeSection.FORGOTTEN -> "hourglass_empty"
        HomeSection.UNDISCOVERED -> "hearing"
        HomeSection.DECADE -> "history"
        HomeSection.RECENTLY_ADDED -> "library_add"
        HomeSection.RECENT_ARTISTS -> "group"
        HomeSection.MOST_PLAYED -> "trending_up"
        HomeSection.REDISCOVER -> "casino"
        HomeSection.RECENT_PLAYED -> "music_note"
        HomeSection.ARTIST_OF_DAY -> "artist"
    }
}
