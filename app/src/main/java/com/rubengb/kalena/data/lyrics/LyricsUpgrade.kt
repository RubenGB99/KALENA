package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * «Mejorar todas las letras» (3.1.3, Rubén, 10-nov, 18:51: «un botón para aplicar las letras de
 * lrc.red o la más exacta a todas las canciones de la biblioteca, y que una vez hecho desaparezca»).
 *
 * Goes through every song of the library, the most played first, and does with each what Kalena
 * already did with a song when it played ([LyricsRepository.upgrade]): lrc.red's (3.1.10: the only
 * place), by syllables, word by word or by line, saved in Jellyfin in place of what it has (3.1.11);
 * never over lyrics chosen or edited by hand (3.6.10; until then lrc.red's went over them). One
 * song at a time with a pause ([PAUSE_MS]): lrc.red is small and free.
 *
 * From 3.1.10 it starts by itself, the first time Kalena opens after the update (Rubén, 12-nov).
 *
 * What is done is kept on the device ([dir]), so it goes on where it was left. Once every song is
 * done the button is gone; the songs added later are done by themselves ([LyricsUpgradeWorker]).
 */
class LyricsUpgrade(
    private val dir: File,
    private val json: Json,
    /** A page of the library's songs, the most played first ([LibraryRepository.songsByPlays]). */
    private val songsPage: suspend (start: Int, limit: Int) -> List<Song>,
    /** [LyricsRepository.upgrade]. */
    private val upgradeSong: suspend (Song) -> LyricsRepository.Upgrade,
    /** How many times the internet has been asked so far: the pause is only after a song that asked it. */
    private val internetAsked: () -> Long = { 0L },
    /** Whether it may go on (not in Material, nor with lrc.red or «Guardar en Jellyfin» off): looked at before each song. */
    private val allowed: () -> Boolean = { true },
    /** For the tests: the pause between songs. */
    private val pauseMs: Long = PAUSE_MS,
) {
    @Serializable
    data class Status(
        /** The button was pressed (until then nothing is done). */
        val started: Boolean = false,
        val paused: Boolean = false,
        /** Songs in the library the last time they were counted. */
        val total: Int = 0,
        /** Songs done (each once). */
        val done: Int = 0,
        /** Of those, how many got better lyrics in Jellyfin. */
        val saved: Int = 0,
        /** When every song was done for the first time (then the button is gone for good). */
        val finishedAt: Long? = null,
        /** Songs that could not be asked yet, and how many times they failed. */
        val tries: Map<String, Int> = emptyMap(),
        /** Songs left as they were after failing [MAX_TRIES] times. */
        val gaveUp: Int = 0,
        /**
         * Which they are, to review them by hand (Rubén, 11-nov, 10:50: «las canciones que no se
         * han podido revisar, mostrarlas para poder revisarlas yo a mano»). Until marked reviewed.
         */
        val gaveUpIds: List<String> = emptyList(),
        /**
         * The rules the songs done were done with. When they change, every song is looked at
         * again (most from what is kept, without asking the internet). 2: lrc.red over lyrics
         * edited by hand (3.1.4). 3: which songs could not be reviewed is kept (3.1.7; before, only
         * how many). 4: lrc.red only, by syllables, word by word or by line, also over the lyrics
         * already in Jellyfin (3.1.10); and it starts by itself. 5: lrc.red's always, also over
         * more finely timed ones and over those edited before (3.1.11). 6: lrc.red searched without
         * what comes in brackets («(feat. …)»), so songs it had not found are looked for again (3.1.12).
         */
        val rules: Int = 1,
    ) {
        val finished: Boolean get() = finishedAt != null
    }

    private val stateFile = File(dir, "status.json")
    private val doneFile = File(dir, "done.txt")
    private val loadLock = Mutex()
    private val writeLock = Mutex()
    private val runLock = Mutex()
    private val doneIds = HashSet<String>()
    private var loaded = false

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    /** Reads what was done (once). */
    suspend fun load() = loadLock.withLock {
        if (loaded) return@withLock
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            runCatching { _status.value = json.decodeFromString(Status.serializer(), stateFile.readText()) }
            runCatching { doneFile.forEachLine { if (it.isNotBlank()) doneIds += it.trim() } }
        }
        loaded = true
        // Done with older rules: all again (the button shows its progress again meanwhile). From
        // rules 4 (3.1.10) it starts by itself, button pressed or not (Rubén, 12-nov, 02:24: «al
        // entrar después de actualizar que se ponga a buscar todas las letras usando lrc.red»).
        val st = _status.value
        if (st.rules < RULES) {
            doneIds.clear()
            withContext(Dispatchers.IO) { runCatching { doneFile.delete() } }
            update {
                it.copy(
                    started = true, paused = false,
                    rules = RULES, done = 0, saved = 0, gaveUp = 0, gaveUpIds = emptyList(), tries = emptyMap(), finishedAt = null,
                )
            }
        }
    }

    /** Changes the status (from the work and from Ajustes at the same time) and keeps it. */
    private suspend fun update(change: (Status) -> Status) = writeLock.withLock {
        val status = change(_status.value)
        _status.value = status
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            runCatching { stateFile.writeText(json.encodeToString(Status.serializer(), status)) }
        }
    }

    suspend fun start() { load(); update { it.copy(started = true, paused = false, rules = RULES) } }

    suspend fun pause(paused: Boolean) { load(); update { it.copy(paused = paused) } }

    /** [id] reviewed by hand: out of the list. */
    suspend fun reviewed(id: String) {
        load()
        update { if (id in it.gaveUpIds) it.copy(gaveUpIds = it.gaveUpIds - id, gaveUp = (it.gaveUp - 1).coerceAtLeast(0)) else it }
    }

    /** The songs that could not be reviewed, asked again (in the next turn of [run]). */
    suspend fun retry() {
        load()
        runLock.withLock {
            val ids = _status.value.gaveUpIds.toSet()
            if (ids.isEmpty()) return
            doneIds.removeAll(ids)
            withContext(Dispatchers.IO) { runCatching { doneFile.writeText(doneIds.joinToString("") { "$it\n" }) } }
            update { it.copy(gaveUpIds = emptyList(), gaveUp = 0, done = doneIds.size, tries = it.tries - ids, paused = false) }
        }
    }

    /** How a turn of [run] ended. */
    enum class Outcome {
        /** Every song done. */
        FINISHED,
        /** Time's up: more to do now. */
        MORE,
        /** Several songs failed in a row (no connection, Jellyfin down): to try again in a while. */
        STALLED,
        /** Not started, or paused. */
        OFF,
        /** Another turn is running (the work and the daily one at the same time). */
        BUSY,
    }

    /**
     * Goes on with the songs not done yet until all are, [budgetMs] has passed or it is paused.
     *
     * A song that cannot be done is passed over and asked again in later turns; after
     * [MAX_TRIES] it counts as done without changes, so one song never holds back the rest
     * (3.1.3, Rubén, 21:02: «lleva más de 5 minutos ahí parado»). [MAX_FAILURES] in a row are
     * songs never tried before are the connection, not the songs: the turn stops and those tries
     * do not count.
     */
    suspend fun run(budgetMs: Long, now: () -> Long = System::currentTimeMillis): Outcome {
        if (!runLock.tryLock()) return Outcome.BUSY
        try {
            load()
            if (!_status.value.started || _status.value.paused) return Outcome.OFF
            val since = now()
            val songs = try {
                allSongs()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return Outcome.STALLED
            }
            val ids = songs.mapTo(HashSet()) { it.id }
            // Songs that left the library no longer count.
            doneIds.retainAll(ids)
            update { it.copy(total = songs.size, done = doneIds.size, tries = it.tries.filterKeys { k -> k in ids }) }
            // The ones never tried first; those that failed before, at the end.
            val pending = songs.filter { it.id !in doneIds }.sortedBy { _status.value.tries[it.id] ?: 0 }
            val streak = ArrayList<String>()
            for (song in pending) {
                if (now() - since >= budgetMs) return Outcome.MORE
                // (Changed to Material, or turned off, half way: the rest are left for when it is back.)
                if (_status.value.paused || !allowed()) return Outcome.OFF
                val askedBefore = internetAsked()
                val result = withTimeoutOrNull(SONG_TIMEOUT_MS) { upgradeSong(song) } ?: LyricsRepository.Upgrade.FAILED
                if (result == LyricsRepository.Upgrade.FAILED) {
                    if ((_status.value.tries[song.id] ?: 0) > 0) {
                        // It failed before too: the song (when only those are left, they are not taken for the connection).
                        countFailures(mutableListOf(song.id))
                    } else {
                        streak += song.id
                        // So many new ones in a row: the connection, and none of them counts against its song.
                        if (streak.size >= MAX_FAILURES) return Outcome.STALLED
                    }
                } else {
                    // The ones that failed just before were not the connection after all: they count.
                    countFailures(streak)
                    markDone(song.id, saved = result == LyricsRepository.Upgrade.SAVED, gaveUp = false)
                }
                // A pause only after asking the internet (what is kept is not asked again).
                if (internetAsked() != askedBefore) delay(pauseMs)
            }
            countFailures(streak)
            val all = doneIds.containsAll(ids)
            if (all && _status.value.finishedAt == null) { val at = now(); update { it.copy(finishedAt = at) } }
            return if (all) Outcome.FINISHED else Outcome.MORE
        } finally {
            runLock.unlock()
        }
    }

    /** A try more for each of [ids]; left as they were at [MAX_TRIES]. */
    private suspend fun countFailures(ids: MutableList<String>) {
        for (id in ids) {
            val tries = (_status.value.tries[id] ?: 0) + 1
            if (tries >= MAX_TRIES) markDone(id, saved = false, gaveUp = true)
            else update { it.copy(tries = it.tries + (id to tries)) }
        }
        ids.clear()
    }

    private suspend fun markDone(id: String, saved: Boolean, gaveUp: Boolean) {
        doneIds += id
        withContext(Dispatchers.IO) { runCatching { doneFile.appendText(id + "\n") } }
        val done = doneIds.size
        update {
            it.copy(
                done = done, saved = it.saved + (if (saved) 1 else 0), gaveUp = it.gaveUp + (if (gaveUp) 1 else 0), tries = it.tries - id,
                gaveUpIds = if (gaveUp) (it.gaveUpIds - id) + id else it.gaveUpIds,
            )
        }
    }

    private suspend fun allSongs(): List<Song> {
        val out = ArrayList<Song>()
        var start = 0
        while (true) {
            val page = songsPage(start, PAGE)
            out += page
            if (page.size < PAGE) return out.distinctBy { it.id }
            start += PAGE
        }
    }

    companion object {
        /** Between songs: ~1 song every 3–4 s, some 1.000 an hour. */
        const val PAUSE_MS = 3_000L
        private const val PAGE = 500
        private const val MAX_FAILURES = 5
        /** A song that fails this many times (in different turns or not) is left as it was. */
        const val MAX_TRIES = 3
        /** See [Status.rules]. */
        const val RULES = 6
        /** No song takes more (each question to the internet gives up at 12 s; Jellyfin's at 10). */
        const val SONG_TIMEOUT_MS = 90_000L
    }
}
