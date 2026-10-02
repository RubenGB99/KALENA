package com.rubengb.kalena.data.settings

/** How a library section lays out its items. */
enum class ViewMode(val label: String, val isGrid: Boolean) {
    LIST("Lista", false),
    COMPACT_LIST("Lista compacta", false),
    TEXT("Solo texto", false),
    GRID("Cuadrícula", true),
    GRID_ROUND("Cuadrícula redonda", true),
    GRID_CARDS("Cuadrícula de tarjetas", true),
    GRID_IMAGES("Cuadrícula de imágenes", true),
    GRID_WIDE("Cuadrícula apaisada", true),
    GRID_WIDE_ROUND("Cuadrícula apaisada redonda", true),
    OVERLAY_WIDE("Superposición apaisada", true);

    /** Landscape tiles need more room, so they allow fewer columns. */
    val maxColumns: Int get() = when (this) {
        GRID_WIDE, GRID_WIDE_ROUND, OVERLAY_WIDE -> 3
        else -> 6
    }
}

enum class GridSpacing(val label: String, val dp: Int) {
    TIGHT("Compacto", 6),
    NORMAL("Normal", 14),
    WIDE("Amplio", 22),
}

/** View settings of one section. [columns] = 0 means "automatic" (depends on screen width). */
data class ViewConfig(
    val mode: ViewMode,
    val columns: Int = 0,
    val spacing: GridSpacing = GridSpacing.NORMAL,
)

/**
 * Sections with their own view settings and the modes that make sense for each one (for
 * example round tiles only for artists; songs are always lists).
 */
enum class ViewSection(val label: String, val modes: List<ViewMode>) {
    SONGS("Canciones", listOf(ViewMode.LIST, ViewMode.COMPACT_LIST, ViewMode.TEXT)),
    ALBUMS(
        "Álbumes",
        listOf(ViewMode.GRID, ViewMode.GRID_CARDS, ViewMode.GRID_IMAGES, ViewMode.GRID_WIDE, ViewMode.OVERLAY_WIDE, ViewMode.LIST, ViewMode.COMPACT_LIST, ViewMode.TEXT),
    ),
    ARTISTS(
        "Artistas",
        listOf(
            ViewMode.GRID_ROUND, ViewMode.GRID, ViewMode.GRID_CARDS, ViewMode.GRID_IMAGES, ViewMode.GRID_WIDE_ROUND,
            ViewMode.GRID_WIDE, ViewMode.LIST, ViewMode.COMPACT_LIST, ViewMode.TEXT,
        ),
    ),
    GENRES("Géneros", listOf(ViewMode.GRID_CARDS, ViewMode.OVERLAY_WIDE, ViewMode.LIST, ViewMode.TEXT)),
    PLAYLISTS(
        "Playlists",
        listOf(ViewMode.LIST, ViewMode.COMPACT_LIST, ViewMode.TEXT, ViewMode.GRID, ViewMode.GRID_CARDS, ViewMode.GRID_IMAGES, ViewMode.GRID_WIDE, ViewMode.OVERLAY_WIDE),
    );

    /** Defaults reproduce how each section looked before view modes existed. */
    val default: ViewConfig get() = ViewConfig(modes.first())

    fun sanitize(config: ViewConfig?): ViewConfig {
        if (config == null || config.mode !in modes) return default
        return config.copy(columns = config.columns.coerceIn(0, config.mode.maxColumns))
    }
}

object ViewConfigCodec {
    /** "ALBUMS=GRID:3:NORMAL;ARTISTS=GRID_ROUND:0:WIDE" */
    fun encode(map: Map<ViewSection, ViewConfig>): String =
        map.entries.joinToString(";") { (s, c) -> "${s.name}=${c.mode.name}:${c.columns}:${c.spacing.name}" }

    fun decode(raw: String?): Map<ViewSection, ViewConfig> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(';').mapNotNull { entry ->
            val (key, value) = entry.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            val section = ViewSection.entries.firstOrNull { it.name == key } ?: return@mapNotNull null
            val parts = value.split(':')
            val mode = ViewMode.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return@mapNotNull null
            val columns = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val spacing = GridSpacing.entries.firstOrNull { it.name == parts.getOrNull(2) } ?: GridSpacing.NORMAL
            section to section.sanitize(ViewConfig(mode, columns, spacing))
        }.toMap()
    }
}
