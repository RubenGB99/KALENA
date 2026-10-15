package com.rubengb.kalena.data.recap

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.YearMonth

/**
 * Shares the listening history between the user's devices through their own Jellyfin account
 * (Kalena's display preferences, stored per user in the server's database — nothing leaves the
 * user's server). Each device writes only its own months, each in its own entry
 * (`kalena-listen-<device>-<yyyy-MM>`), so an upload carries one month and devices never
 * overwrite each other. An index entry lists the devices that have written something.
 */
class ListeningLogSync(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val log: ListeningLog,
    private val json: Json,
    deviceId: String,
) {
    private val device = deviceId.filter { it.isLetterOrDigit() }.take(16).ifEmpty { "device" }
    private val mutex = Mutex()
    private val serializer = ListSerializer(ListeningLog.Play.serializer())
    @Volatile private var lastUpload = 0L
    @Volatile private var indexed = false
    /** Months with listens not uploaded yet (offline, or waiting for the next upload). */
    private val pending = mutableSetOf<YearMonth>()
    @Volatile private var flushedSinceStart = false
    /** When the listens were last reset («Reiniciar reproducciones»), once read from the account. */
    @Volatile private var resetAt: Long? = null

    /** Uploads this device's [month] (at most every few minutes unless [force]). */
    suspend fun upload(month: YearMonth, force: Boolean = false): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            pending += month
            val now = System.currentTimeMillis()
            if (!force && now - lastUpload < UPLOAD_EVERY_MS) return@withContext true
            val plays = log.month(month)
            if (plays.isEmpty()) {
                pending -= month
                return@withContext true
            }
            safely {
                val userId = session.activeSession()?.userId ?: return@safely false
                if (!indexed) {
                    val index = api.displayPreferences(INDEX_ID, userId, CLIENT)
                    val custom = (index[CUSTOM] as? JsonObject) ?: JsonObject(emptyMap())
                    val devices = custom.text(KEY_DEVICES)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
                    if (device !in devices) {
                        val updated = JsonObject(custom + (KEY_DEVICES to JsonPrimitive((devices + device).joinToString(","))))
                        if (!api.updateDisplayPreferences(INDEX_ID, userId, CLIENT, JsonObject(index + (CUSTOM to updated))).isSuccessful) return@safely false
                    }
                    indexed = true
                }
                val id = entryId(device, month)
                val prefs = api.displayPreferences(id, userId, CLIENT)
                val parts = json.encodeToString(serializer, plays).chunked(PART_SIZE)
                val custom = mapOf(KEY_PARTS to JsonPrimitive(parts.size.toString())) +
                    parts.mapIndexed { i, p -> "$KEY_PART$i" to JsonPrimitive(p) }
                val ok = api.updateDisplayPreferences(id, userId, CLIENT, JsonObject(prefs + (CUSTOM to JsonObject(custom)))).isSuccessful
                if (ok) {
                    lastUpload = now
                    pending -= month
                }
                ok
            } ?: false
        }
    }

    /**
     * Uploads what is still waiting: listens heard without connection (e.g. downloads in the car)
     * or in the last minutes before the app closed. Called whenever the server becomes reachable;
     * the first time after start-up it also covers this month and the previous one.
     */
    suspend fun flush() {
        // A reset made on another device: this one forgets what it heard before it.
        resetMark()?.let { log.clearBefore(it) }
        val months = mutex.withLock {
            val now = YearMonth.now()
            pending.toSet() + if (flushedSinceStart) emptySet() else setOf(now, now.minusMonths(1))
        }
        flushedSinceStart = true
        months.forEach { upload(it, force = true) }
    }

    /**
     * Every listen of [year] on all the user's devices: this device's from its own files, the
     * others' from the account. Unreachable months are simply missing.
     */
    suspend fun year(year: Int): List<ListeningLog.Play> = withContext(Dispatchers.IO) {
        val own = log.year(year)
        val others = safely {
            val userId = session.activeSession()?.userId ?: return@safely emptyList()
            val index = api.displayPreferences(INDEX_ID, userId, CLIENT)
            val devices = ((index[CUSTOM] as? JsonObject)?.text(KEY_DEVICES)).orEmpty().split(',').filter { it.isNotBlank() && it != device }
            devices.flatMap { d ->
                (1..12).flatMap { m ->
                    safely {
                        val custom = (api.displayPreferences(entryId(d, YearMonth.of(year, m)), userId, CLIENT)[CUSTOM] as? JsonObject)
                            ?: return@safely emptyList()
                        val count = custom.text(KEY_PARTS)?.toIntOrNull() ?: 0
                        if (count == 0) emptyList()
                        else json.decodeFromString(serializer, (0 until count).joinToString("") { custom.text("$KEY_PART$it").orEmpty() })
                    } ?: emptyList()
                }
            }
        } ?: emptyList()
        val since = resetMark() ?: 0L
        (own + others).filter { it.t >= since }.sortedBy { it.t }
    }

    /**
     * When the user reset their listens («Reiniciar reproducciones», on any of their devices),
     * epoch ms, or null if never (or if the account cannot be read now: what was known before).
     */
    suspend fun resetMark(): Long? = withContext(Dispatchers.IO) {
        safely {
            val userId = session.activeSession()?.userId ?: return@safely null
            val custom = api.displayPreferences(INDEX_ID, userId, CLIENT)[CUSTOM] as? JsonObject
            custom?.text(KEY_RESET)?.toLongOrNull()
        }?.also { resetAt = it } ?: resetAt
    }

    /**
     * «Reiniciar reproducciones»: every listen of every device of the user is forgotten. The time
     * goes in the account (so the other devices forget theirs too, and the button is gone on all
     * of them), each month already shared is emptied, and this device's own are deleted. False if
     * the account could not be written (nothing is lost then: the button stays).
     */
    suspend fun resetEverywhere(at: Long): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val ok = safely {
                val userId = session.activeSession()?.userId ?: return@safely false
                val index = api.displayPreferences(INDEX_ID, userId, CLIENT)
                val custom = (index[CUSTOM] as? JsonObject) ?: JsonObject(emptyMap())
                val marked = JsonObject(custom + (KEY_RESET to JsonPrimitive(at.toString())))
                if (!api.updateDisplayPreferences(INDEX_ID, userId, CLIENT, JsonObject(index + (CUSTOM to marked))).isSuccessful) return@safely false
                val devices = (custom.text(KEY_DEVICES)?.split(',').orEmpty() + device).filter { it.isNotBlank() }.distinct()
                var month = FIRST_MONTH
                val last = YearMonth.now()
                while (!month.isAfter(last)) {
                    for (d in devices) {
                        val id = entryId(d, month)
                        val prefs = api.displayPreferences(id, userId, CLIENT)
                        val parts = ((prefs[CUSTOM] as? JsonObject)?.text(KEY_PARTS))?.toIntOrNull() ?: 0
                        if (parts > 0) {
                            api.updateDisplayPreferences(id, userId, CLIENT, JsonObject(prefs + (CUSTOM to JsonObject(mapOf(KEY_PARTS to JsonPrimitive("0"))))))
                        }
                    }
                    month = month.plusMonths(1)
                }
                true
            } ?: false
            if (ok) {
                resetAt = at
                pending.clear()
                log.clearBefore(at)
            }
            ok
        }
    }

    private fun entryId(device: String, month: YearMonth) = "kalena-listen-$device-$month"

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** Sharing is a convenience: a failure (offline, old server) never disturbs playback. */
    private suspend fun <T> safely(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        const val CLIENT = "kalena"
        private const val INDEX_ID = "kalena-listen-index"
        private const val CUSTOM = "CustomPrefs"
        private const val KEY_DEVICES = "devices"
        private const val KEY_RESET = "resetAt"
        /** Kalena's listening history began after this month: none to empty before it. */
        private val FIRST_MONTH: YearMonth = YearMonth.of(2025, 1)
        private const val KEY_PARTS = "parts"
        private const val KEY_PART = "part."
        private const val PART_SIZE = 4000
        private const val UPLOAD_EVERY_MS = 5 * 60_000L
    }
}
