package com.rubengb.kalena.watch

import android.content.Context
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearLast
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.builtins.serializer
import java.io.File

/**
 * What the phone pushes the moment it changes (1.3.0, Jorge's note 9), from the listener to the
 * screen while Kalena is open on the watch.
 */
object LiveState {
    /** A state and when it arrived. */
    class Pushed(val state: WearState, val at: Long)

    private val _states = MutableSharedFlow<Pushed>(replay = 1, extraBufferCapacity = 4)
    val states: SharedFlow<Pushed> = _states.asSharedFlow()

    fun publish(state: WearState) {
        _states.tryEmit(Pushed(state, System.currentTimeMillis()))
    }

    /** One kept from before Kalena opened is only used if recent (the phone is asked at once anyway). */
    const val FRESH_MS = 10_000L
}

/**
 * The last song the watch saw playing and its cover, kept on the watch (1.3.0, Jorge's note 7):
 * shown paused when nothing is loaded, even with the phone out of reach. Only the title, the
 * artist, ids and the small cover, in Kalena's own files on the watch.
 */
object LastSong {
    private const val FILE = "last_song.json"
    private const val ART = "last_song.jpg"
    private const val ART_KEY = "last_song_art.key"

    fun remember(context: Context, state: WearState) {
        val id = state.songId ?: return
        val last = WearLast(id, state.title, state.artist, state.artKey, state.positionMs, state.durationMs, state.contextTitle)
        runCatching { File(context.filesDir, FILE).writeText(WearJson.encodeToString(WearLast.serializer(), last)) }
    }

    /**
     * The cover [bytes] of the song whose cover key is [key], kept with it: before 1.6.1 the cover
     * was kept alone, and when a song changed before its cover arrived the watch later filed the
     * previous song's cover under the new song (Jorge's note of 19-oct, point 2).
     */
    fun rememberArt(context: Context, bytes: ByteArray?, key: String?) {
        runCatching {
            val file = File(context.filesDir, ART)
            val keyFile = File(context.filesDir, ART_KEY)
            if (bytes == null || bytes.isEmpty() || key == null) {
                file.delete()
                keyFile.delete()
            } else {
                file.writeBytes(bytes)
                keyFile.writeText(key)
            }
        }
    }

    /** The key of the song [art] belongs to (null: unknown, kept by an older watch app). */
    fun artKey(context: Context): String? = runCatching { File(context.filesDir, ART_KEY).takeIf { it.exists() }?.readText() }.getOrNull()

    fun read(context: Context): WearLast? = runCatching {
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()?.let { WearJson.decodeFromString(WearLast.serializer(), it) }
    }.getOrNull()

    fun art(context: Context): ByteArray? = runCatching { File(context.filesDir, ART).takeIf { it.exists() }?.readBytes() }.getOrNull()

    /** After signing out on the phone, or when the phone has nothing either: nothing to show. */
    fun forget(context: Context) {
        runCatching {
            File(context.filesDir, FILE).delete()
            File(context.filesDir, ART).delete()
        }
    }
}

/**
 * The covers the watch has shown, kept on the watch by their key (1.5.0, Jorge's note of 13-oct,
 * night): a song that plays again shows its cover at once, also with the phone away.
 */
object ArtCache {
    /** A new folder (1.6.0): the old one may hold covers kept under the wrong song (point 13). */
    private const val DIR = "art3"
    private const val MAX = 40

    /** The covers kept by 1.5.0 and before, some under the wrong song: gone. */
    fun dropOld(context: Context) {
        // 1.6.1: art2 too, which could hold a cover under another song (Jorge's note of 19-oct, point 2).
        listOf("art", "art2").forEach { runCatching { File(context.filesDir, it).takeIf { f -> f.exists() }?.deleteRecursively() } }
    }

    fun read(context: Context, key: String): ByteArray? =
        runCatching { File(File(context.filesDir, DIR), name(key)).takeIf { it.exists() }?.readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun write(context: Context, key: String, bytes: ByteArray) {
        runCatching {
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            File(dir, name(key)).writeBytes(bytes)
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX)?.forEach { it.delete() }
        }
    }

    private fun name(key: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".jpg"
}

/** «Reducir movimiento» on the watch: animations off in its accessibility settings. */
fun reduceMotion(context: Context): Boolean =
    runCatching { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
        .getOrDefault(false)

/** The last few searches, newest first, kept only on the watch (1.3.0, Jorge's note 12). */
object RecentSearches {
    private const val PREFS = "kalena"
    private const val KEY = "recentSearches"
    private const val MAX = 5
    private val LIST = kotlinx.serialization.builtins.ListSerializer(String.serializer())

    fun read(context: Context): List<String> = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?.let { WearJson.decodeFromString(LIST, it) }
    }.getOrNull().orEmpty()

    /** Adds [query] at the top (once) and returns the new list. */
    fun add(context: Context, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return read(context)
        val list = (listOf(q) + read(context).filterNot { it.equals(q, ignoreCase = true) }).take(MAX)
        save(context, list)
        return list
    }

    fun clear(context: Context) = save(context, emptyList())

    private fun save(context: Context, list: List<String>) {
        runCatching {
            val json = WearJson.encodeToString(LIST, list)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json).apply()
        }
    }
}

/**
 * The phone says what plays again every 20 s while it plays (WearStatePusher on the phone). When
 * the watch shows it playing and hears nothing for a while (Kalena closed on the phone, the link
 * lost: Jorge, 30-nov, «el reloj va por libre y sale como que sigue reproduciendo»), it asks the
 * phone; with no answer, it is shown stopped (the face's icon, «Sesión de música» and Kalena's
 * screen), as nothing the watch can reach is playing (3.6.10, watch 1.16.3). A WorkManager job,
 * not a timer in memory: with Kalena closed on the watch its process may go at any moment.
 */
object PhoneWatchdog {
    /** Silence after which the phone is asked (with the job moved on at most every [MOVE_EVERY_MS]). */
    const val QUIET_MS = 90_000L
    private const val MOVE_EVERY_MS = 30_000L
    private const val WORK = "kalena-phone-watchdog"

    @Volatile private var last: WearState? = null
    @Volatile private var movedAt = 0L

    /** The phone's state was heard (pushed or answered). */
    fun heard(context: Context, state: WearState) {
        val app = context.applicationContext
        last = state
        val work = androidx.work.WorkManager.getInstance(app)
        if (state.isPlaying && state.songId != null && !WatchSpeaker.active) {
            val now = System.currentTimeMillis()
            if (now - movedAt < MOVE_EVERY_MS) return
            movedAt = now
            work.enqueueUniqueWork(
                WORK, androidx.work.ExistingWorkPolicy.REPLACE,
                androidx.work.OneTimeWorkRequestBuilder<PhoneWatchdogWorker>()
                    .setInitialDelay(QUIET_MS, java.util.concurrent.TimeUnit.MILLISECONDS).build(),
            )
        } else {
            movedAt = 0L
            work.cancelUniqueWork(WORK)
        }
    }

    /** Asks the phone what plays; with no answer, what was shown playing is shown stopped. */
    internal suspend fun ask(app: Context) {
        movedAt = 0L
        if (WatchSpeaker.active) return
        val answer = try {
            PhoneLink(app).state().state
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (WatchSpeaker.active) return
        if (answer != null) {
            // Through the same way as a push: Kalena's screen, the face's icon, «Sesión de música».
            LiveState.publish(answer)
            NowPlayingIcon.sync(app, answer.isPlaying && answer.songId != null, answer.title, answer.artist)
            NowPlayingIcon.state(app, answer)
            heard(app, answer)
        } else {
            last?.takeIf { it.isPlaying }?.copy(isPlaying = false)?.let { stopped ->
                LiveState.publish(stopped)
                NowPlayingIcon.state(app, stopped)
            }
            last = last?.copy(isPlaying = false)
            // Kalena's icon on the face and «Sesión de música» go (they only show while playing).
            NowPlayingIcon.sync(app, false, null, null)
        }
    }
}

/** [PhoneWatchdog]'s job. */
class PhoneWatchdogWorker(context: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        PhoneWatchdog.ask(applicationContext)
        return Result.success()
    }
}
