package com.rubengb.kalena.desktop.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.Collator
import java.util.Locale

/**
 * How the list of playlists is ordered (Playlists → Visualización → Orden), the phone's options
 * (Windows list 3, point 10). The names are the phone's: the order is shared through Jellyfin.
 */
enum class PlaylistSort(val label: String) {
    NAME_ASC("Nombre (A-Z)"),
    NAME_DESC("Nombre (Z-A)"),
    LAST_PLAYED("Última escuchada"),
    CREATED("Fecha de creación"),
    SONGS("Número de canciones"),
    CUSTOM("Personalizado"),
}

/**
 * The order of the playlists, exactly as the phone keeps it (app: PlaylistOrder): the criterion,
 * the order placed by hand and when each was last played from Kalena; [modified] decides which
 * device's choice wins. Kept in the user's Jellyfin account, so the phone and Windows share it.
 */
@Serializable
data class PlaylistOrder(
    val sort: PlaylistSort = PlaylistSort.NAME_ASC,
    val custom: List<String> = emptyList(),
    val lastPlayed: Map<String, Long> = emptyMap(),
    val modified: Long = 0L,
) {
    /** [playlists] in this order. With «Personalizado», the ones not placed yet go at the end. */
    fun apply(playlists: List<Playlist>): List<Playlist> {
        // As a person would: «Ánimo» next to «Amor», capitals and accents not apart.
        val collator = Collator.getInstance(Locale.forLanguageTag("es-ES")).apply { strength = Collator.PRIMARY }
        val byName = compareBy<Playlist, String>(collator) { it.name }
        return when (sort) {
            PlaylistSort.NAME_ASC -> playlists.sortedWith(byName)
            PlaylistSort.NAME_DESC -> playlists.sortedWith(byName.reversed())
            PlaylistSort.LAST_PLAYED -> playlists.sortedWith(compareByDescending<Playlist> { lastPlayed[it.id] ?: 0L }.then(byName))
            PlaylistSort.CREATED -> playlists.sortedWith(compareByDescending<Playlist> { it.created ?: "" }.then(byName))
            PlaylistSort.SONGS -> playlists.sortedWith(compareByDescending<Playlist> { it.songCount ?: 0 }.then(byName))
            PlaylistSort.CUSTOM -> {
                val index = custom.withIndex().associate { (i, id) -> id to i }
                playlists.sortedWith(compareBy<Playlist> { index[it.id] ?: Int.MAX_VALUE }.then(byName))
            }
        }
    }

    companion object {
        /** Where the phone keeps it in Jellyfin (app: PlaylistOrderStore): the same place. */
        const val PREFS_ID = "kalena-playlist-order"
        const val CLIENT = "kalena"
        private const val CUSTOM_PREFS = "CustomPrefs"
        private const val KEY_COUNT = "playlistOrder.parts"
        private const val KEY_PART = "playlistOrder.part."
        private const val PART_SIZE = 4000
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /** The order kept in Jellyfin's display preferences [prefs], if there is one. */
        fun read(prefs: JsonObject): PlaylistOrder? = try {
            val custom = prefs[CUSTOM_PREFS] as? JsonObject ?: return null
            val count = (custom[KEY_COUNT] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
            if (count <= 0) null
            else json.decodeFromString(serializer(), (0 until count).joinToString("") { (custom["$KEY_PART$it"] as JsonPrimitive).content })
        } catch (e: Exception) {
            null
        }

        /** [prefs] with [order] in it (in parts, as the phone writes it), the rest as it was. */
        fun write(prefs: JsonObject, order: PlaylistOrder): JsonObject {
            val custom = prefs[CUSTOM_PREFS] as? JsonObject ?: JsonObject(emptyMap())
            val parts = json.encodeToString(serializer(), order).chunked(PART_SIZE)
            val kept = custom.filterKeys { it != KEY_COUNT && !it.startsWith(KEY_PART) }
            val updated = kept + (KEY_COUNT to JsonPrimitive(parts.size.toString())) + parts.mapIndexed { i, p -> "$KEY_PART$i" to JsonPrimitive(p) }
            return JsonObject(prefs + (CUSTOM_PREFS to JsonObject(updated)))
        }

        /** This computer's [local] and Jellyfin's [remote], joined as the phone does it. */
        fun merge(local: PlaylistOrder, remote: PlaylistOrder?): PlaylistOrder {
            val base = if (remote != null && remote.modified > local.modified) remote else local
            val played = (remote?.lastPlayed.orEmpty().keys + local.lastPlayed.keys).associateWith { id ->
                maxOf(remote?.lastPlayed?.get(id) ?: 0L, local.lastPlayed[id] ?: 0L)
            }
            return base.copy(lastPlayed = played)
        }
    }
}
