package com.rubengb.kalena.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Something pinned to the top of Biblioteca (Inmersivo, as Apple Music's «Pins»). Any mix and any
 * number: two playlists and an artist, three playlists… (Rubén, 27-oct). Its name and picture are
 * kept with it, so the row of pins shows at once, without asking Jellyfin.
 */
@Serializable
data class Pin(
    val kind: Kind,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val artwork: ArtworkRef? = null,
    /** A playlist's own cover chosen on this phone. */
    val localCover: String? = null,
) {
    @Serializable
    enum class Kind { ALBUM, PLAYLIST, ARTIST }
}

/** The pins in the order they were pinned (the first pinned, first), each once. */
object Pins {
    fun has(pins: List<Pin>, kind: Pin.Kind, id: String): Boolean = pins.any { it.kind == kind && it.id == id }

    /** Pinned already: it goes; otherwise it is added at the end. */
    fun toggled(pins: List<Pin>, pin: Pin): List<Pin> =
        if (has(pins, pin.kind, pin.id)) removed(pins, pin.kind, pin.id) else pins + pin

    fun removed(pins: List<Pin>, kind: Pin.Kind, id: String): List<Pin> = pins.filterNot { it.kind == kind && it.id == id }

    /** Its name or picture changed in Jellyfin: the pin takes them, in the same place. Unpinned: nothing. */
    fun refreshed(pins: List<Pin>, pin: Pin): List<Pin> = pins.map { if (it.kind == pin.kind && it.id == pin.id) pin else it }

    /** Moved to [to] (an index of the list as it is), the others closing up. */
    fun moved(pins: List<Pin>, from: Int, to: Int): List<Pin> {
        if (from !in pins.indices || to !in pins.indices || from == to) return pins
        return pins.toMutableList().apply { add(to, removeAt(from)) }
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(pins: List<Pin>): String = json.encodeToString(pins)

    /** Unreadable (written by a newer Kalena, cut short…): no pins rather than an error. */
    fun decode(text: String?): List<Pin> =
        text?.let { runCatching { json.decodeFromString<List<Pin>>(it) }.getOrNull() }.orEmpty()
}

private val Context.pinStore: DataStore<Preferences> by preferencesDataStore(name = "library_pins")

/** Biblioteca's pins, kept on this phone. */
class PinStore(context: Context) {

    private val dataStore = context.applicationContext.pinStore
    private val key = stringPreferencesKey("pins")

    val pins: Flow<List<Pin>> = dataStore.data.map { Pins.decode(it[key]) }

    suspend fun toggle(pin: Pin) = change { Pins.toggled(it, pin) }
    suspend fun remove(kind: Pin.Kind, id: String) = change { Pins.removed(it, kind, id) }
    suspend fun refresh(pin: Pin) = change { Pins.refreshed(it, pin) }
    suspend fun move(from: Int, to: Int) = change { Pins.moved(it, from, to) }

    private suspend fun change(how: (List<Pin>) -> List<Pin>) {
        dataStore.edit { prefs ->
            val before = Pins.decode(prefs[key])
            val after = how(before)
            if (after != before) prefs[key] = Pins.encode(after)
        }
    }
}
