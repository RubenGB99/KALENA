package com.rubengb.kalena.data.repository

import android.content.Context
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.Playlist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** How the list of playlists is ordered (Playlists → Visualización → Orden). */
enum class PlaylistSort(val label: String) {
    NAME_ASC("Nombre (A-Z)"),
    NAME_DESC("Nombre (Z-A)"),
    LAST_PLAYED("Última escuchada"),
    CREATED("Fecha de creación"),
    SONGS("Número de canciones"),
    CUSTOM("Personalizado"),
}

/**
 * The order of the playlists: the chosen criterion, the order placed by hand («Personalizado»)
 * and when each playlist was last played from Kalena. [modified] decides which copy wins when
 * two devices changed it.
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
        val collator = java.text.Collator.getInstance(java.util.Locale("es", "ES")).apply { strength = java.text.Collator.PRIMARY }
        val byName = compareBy<Playlist, String>(collator) { it.name }
        return when (sort) {
            PlaylistSort.NAME_ASC -> playlists.sortedWith(byName)
            PlaylistSort.NAME_DESC -> playlists.sortedWith(byName.reversed())
            PlaylistSort.LAST_PLAYED -> playlists.sortedWith(compareByDescending<Playlist> { lastPlayed[it.id] ?: 0L }.then(byName))
            PlaylistSort.CREATED -> playlists.sortedWith(compareByDescending<Playlist> { it.dateCreated ?: "" }.then(byName))
            PlaylistSort.SONGS -> playlists.sortedWith(compareByDescending<Playlist> { it.songCount ?: 0 }.then(byName))
            PlaylistSort.CUSTOM -> {
                val index = custom.withIndex().associate { (i, id) -> id to i }
                playlists.sortedWith(compareBy<Playlist> { index[it.id] ?: Int.MAX_VALUE }.then(byName))
            }
        }
    }
}

/**
 * Keeps [PlaylistOrder] on the device and shares it between the user's devices through their own
 * Jellyfin account, among Kalena's display preferences (like the identified-songs history).
 * Failures (offline, old server) are silent: it works on the device and catches up later.
 */
class PlaylistOrderStore(
    context: Context,
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val json: Json,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("playlist_order", Context.MODE_PRIVATE)
    private val _order = MutableStateFlow(load())
    val order: StateFlow<PlaylistOrder> = _order.asStateFlow()
    private val mutex = Mutex()

    private fun load(): PlaylistOrder =
        runCatching { json.decodeFromString(PlaylistOrder.serializer(), prefs.getString(KEY, null)!!) }.getOrDefault(PlaylistOrder())

    private fun set(order: PlaylistOrder, share: Boolean = true) {
        _order.value = order
        prefs.edit().putString(KEY, json.encodeToString(PlaylistOrder.serializer(), order)).apply()
        if (share) scope.launch { sync() }
    }

    /** The playlists last shown in full, in their order (where «Personalizado» starts from). */
    private var shown: List<String> = emptyList()

    fun shown(ids: List<String>) {
        shown = ids
    }

    fun setSort(sort: PlaylistSort) {
        val o = _order.value
        // Choosing «Personalizado» the first time starts from the order on screen.
        val custom = if (sort == PlaylistSort.CUSTOM && o.custom.isEmpty()) shown else o.custom
        set(o.copy(sort = sort, custom = custom, modified = System.currentTimeMillis()))
    }

    /** The order placed by hand (all the playlists, in order). */
    fun setCustom(ids: List<String>) = set(_order.value.copy(sort = PlaylistSort.CUSTOM, custom = mergeOrder(_order.value.custom.ifEmpty { shown }, ids), modified = System.currentTimeMillis()))

    /** A playlist started playing in Kalena («Última escuchada»). */
    fun markPlayed(playlistId: String) =
        set(_order.value.copy(lastPlayed = _order.value.lastPlayed + (playlistId to System.currentTimeMillis())))

    /** Joins this device's order with the one in Jellyfin and keeps both the same. */
    suspend fun sync(): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val userId = session.activeSession()?.userId ?: return@withContext false
                val prefsJson = api.displayPreferences(PREFS_ID, userId, CLIENT)
                val custom = (prefsJson[CUSTOM_PREFS] as? JsonObject) ?: JsonObject(emptyMap())
                val remote = decode(custom)
                val local = _order.value
                // The newest choice wins; «last played» keeps the latest time of each playlist.
                val base = if (remote != null && remote.modified > local.modified) remote else local
                val played = (remote?.lastPlayed.orEmpty().keys + local.lastPlayed.keys).associateWith { id ->
                    maxOf(remote?.lastPlayed?.get(id) ?: 0L, local.lastPlayed[id] ?: 0L)
                }
                val merged = base.copy(lastPlayed = played)
                if (merged != local) set(merged, share = false)
                if (merged == remote) return@withContext true
                val updated = JsonObject(prefsJson + (CUSTOM_PREFS to JsonObject(encode(custom, merged))))
                api.updateDisplayPreferences(PREFS_ID, userId, CLIENT, updated).isSuccessful
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
        }
    }

    private fun decode(custom: JsonObject): PlaylistOrder? = try {
        val count = (custom[KEY_COUNT] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        if (count <= 0) null
        else json.decodeFromString(
            PlaylistOrder.serializer(),
            (0 until count).joinToString("") { (custom["$KEY_PART$it"] as JsonPrimitive).content },
        )
    } catch (e: Exception) {
        null
    }

    private fun encode(custom: JsonObject, order: PlaylistOrder): Map<String, JsonPrimitive> {
        val parts = json.encodeToString(PlaylistOrder.serializer(), order).chunked(PART_SIZE)
        val kept = custom.filterKeys { it != KEY_COUNT && !it.startsWith(KEY_PART) }
            .mapNotNull { (k, v) -> (v as? JsonPrimitive)?.let { k to it } }
        return kept.toMap() + (KEY_COUNT to JsonPrimitive(parts.size.toString())) +
            parts.mapIndexed { i, part -> "$KEY_PART$i" to JsonPrimitive(part) }
    }

    companion object {
        /**
         * [visible] placed by hand into the whole order [old]: the ones hidden in this mode («Dónde
         * aparece», 3.6.50) keep their places, the visible ones fill the places they had, in their
         * new order; new ones go at the end.
         */
        fun mergeOrder(old: List<String>, visible: List<String>): List<String> {
            if (old.isEmpty()) return visible
            val seen = visible.toHashSet()
            val queue = ArrayDeque(visible)
            val out = ArrayList<String>(old.size + visible.size)
            for (id in old) out += if (id in seen) (queue.removeFirstOrNull() ?: continue) else id
            out += queue
            return out.distinct()
        }

        private const val KEY = "order"
        private const val CLIENT = "kalena"
        private const val PREFS_ID = "kalena-playlist-order"
        private const val CUSTOM_PREFS = "CustomPrefs"
        private const val KEY_COUNT = "playlistOrder.parts"
        private const val KEY_PART = "playlistOrder.part."
        private const val PART_SIZE = 4000
    }
}
