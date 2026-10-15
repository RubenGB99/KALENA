package com.rubengb.kalena.data.recap

import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/**
 * «Reiniciar reproducciones» (Rubén, 15-oct): once and for all, every song's play count back to 0
 * in Jellyfin (for this user: «Reproducciones», «Más escuchadas», «Escuchado recientemente») and
 * Kalena's own listening history (Kalena Recap) emptied on every device. Runs in the app's scope,
 * so leaving Ajustes does not stop it.
 */
class PlaysReset(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val log: ListeningLogSync,
    private val scope: CoroutineScope,
    /** Called once everything is done (Kalena's lists are read again). */
    private val onDone: () -> Unit,
) {
    /** Where it is: songs done of all, and how it ended (null while running). */
    data class Progress(val done: Int, val total: Int, val running: Boolean, val ok: Boolean = false, val error: String? = null)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()
    private var job: Job? = null

    /** Whether it was already done (on any of the user's devices): the button is gone then. */
    suspend fun done(): Boolean = log.resetMark() != null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { run() }
    }

    private suspend fun run() {
        _progress.value = Progress(0, 0, running = true)
        try {
            val userId = session.activeSession()?.userId ?: error("Sin sesión")
            val ids = playedSongs(userId)
            val done = AtomicInteger(0)
            val failed = AtomicInteger(0)
            _progress.value = Progress(0, ids.size, running = true)
            val gate = Semaphore(PARALLEL)
            coroutineScope {
                ids.map { id ->
                    async {
                        gate.withPermit {
                            val ok = try {
                                api.markUnplayed(id, userId).isSuccessful
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                false
                            }
                            if (!ok) failed.incrementAndGet()
                            _progress.value = Progress(done.incrementAndGet(), ids.size, running = true)
                        }
                    }
                }.awaitAll()
            }
            // Kalena's history only once Jellyfin is done: a failure leaves everything to try again.
            val error = when {
                failed.get() > 0 -> "No se han podido reiniciar ${failed.get()} canciones. Vuelve a intentarlo con conexión."
                !log.resetEverywhere(System.currentTimeMillis()) -> "No se ha podido borrar el historial de Kalena. Vuelve a intentarlo con conexión."
                else -> null
            }
            onDone()
            _progress.value = Progress(done.get(), ids.size, running = false, ok = error == null, error = error)
        } catch (e: CancellationException) {
            _progress.value = null
            throw e
        } catch (e: Exception) {
            _progress.value = Progress(0, 0, running = false, error = "No se ha podido conectar con Jellyfin. Vuelve a intentarlo.")
        }
    }

    /**
     * Every song this user has played: marked as played, or with a play count without the mark
     * (the most played first, until they reach 0).
     */
    private suspend fun playedSongs(userId: String): List<String> {
        val ids = LinkedHashSet<String>()
        var start = 0
        while (true) {
            val page = api.items(
                ItemQuery(userId).types(ItemQuery.AUDIO).recursive().filters("IsPlayed").userData().page(start, PAGE).build(),
            )
            page.items.forEach { ids += it.id }
            start += page.items.size
            if (page.items.isEmpty() || start >= page.totalRecordCount) break
        }
        start = 0
        while (true) {
            val page = api.items(
                ItemQuery(userId).types(ItemQuery.AUDIO).recursive().sort(ItemQuery.PLAY_COUNT, descending = true).userData().page(start, PAGE).build(),
            )
            val counted = page.items.filter { (it.userData?.playCount ?: 0) > 0 }
            counted.forEach { ids += it.id }
            start += page.items.size
            if (counted.size < page.items.size || page.items.isEmpty() || start >= page.totalRecordCount) break
        }
        return ids.toList()
    }

    private companion object {
        const val PAGE = 500
        const val PARALLEL = 6
    }
}
