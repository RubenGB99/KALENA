package com.rubengb.kalena.data.recap

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * The user's whole listening history, for «Estadísticas de escucha» (3.1.0): first this device's
 * own listens (on the device, at once), then every device's ([ListeningLogSync.year], from the
 * account), kept in memory so moving between its pages never reads it again; it is read again
 * when it is older than [FRESH_MS].
 */
class ListeningHistory(
    private val own: suspend (Int) -> List<ListeningLog.Play>,
    private val everywhere: suspend (Int) -> List<ListeningLog.Play>,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Whose history it is (the signed-in user): another user's is never shown from memory. */
    private val owner: () -> String? = { null },
) {
    /** The listens read so far; [complete] once every device's are in. */
    data class Snapshot(val plays: List<ListeningLog.Play>, val complete: Boolean)

    private val _snapshot = MutableStateFlow<Snapshot?>(null)
    val snapshot: StateFlow<Snapshot?> = _snapshot.asStateFlow()

    private val mutex = Mutex()
    private var readAt = 0L
    private var readFor: String? = null

    /** Reads it if it was never read or is old; waits for a reading already under way. */
    suspend fun refresh() = mutex.withLock {
        val now = clock()
        val who = owner()
        if (who != readFor) { _snapshot.value = null; readFor = who }
        val s = _snapshot.value
        if (s != null && s.complete && now - readAt < FRESH_MS) return@withLock
        val years = FIRST_YEAR..today().year
        if (s == null) _snapshot.value = Snapshot(years.flatMap { y -> runCatching { own(y) }.getOrDefault(emptyList()) }, complete = false)
        val all = years.flatMap { y -> runCatching { everywhere(y) }.getOrElse { runCatching { own(y) }.getOrDefault(emptyList()) } }
        _snapshot.value = Snapshot(all, complete = true)
        readAt = now
    }

    /** Forgets what was read (after «Reiniciar reproducciones»: the stats must not show the old listens). */
    suspend fun forget() = mutex.withLock {
        _snapshot.value = null
        readAt = 0L
    }

    companion object {
        /** Kalena's listening history began in 2025 (as [ListeningLogSync]'s first month). */
        const val FIRST_YEAR = 2025
        const val FRESH_MS = 5 * 60_000L
    }
}
