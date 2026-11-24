package com.rubengb.kalena.data.artwork

import android.graphics.Bitmap
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.ByteArrayOutputStream

/**
 * «Portadas animadas de Apple Music» in Jellyfin (3.6.0). Jorge, 24-nov: «me refiero a lo de que
 * se busque y se ponga automáticamente» and «esa que mencionas la puse a mano, y es el mejor
 * método»; he chose «1» (as he does by hand) and «Recortadas a ~8 s».
 *
 * For each album whose cover in Jellyfin is known to be still and is the same picture as Apple
 * Music's moving cover (its first picture, [CoverMatch], as the player checks it), Kalena takes the
 * first [SECONDS] seconds of Apple's video, makes an animated WebP of [SIDE] px at [FPS] pictures a
 * second under [MAX_BYTES] ([AnimatedWebp]) and saves it as the album's cover («Primaria»), with its
 * first picture as the still one («Miniatura»), as the recommended way of putting them by hand
 * (`docs/CONTEXTO.md`, «Portadas animadas»). Once per album and cover: what was done is
 * remembered, per server. Needs an administrator. Anything not known for sure (Jellyfin or Apple
 * not answering) is left for the next time, never taken as «still» or «no moving cover».
 */
class MotionCovers(
    private val api: JellyfinApi,
    private val library: LibraryRepository,
    private val looks: AppleLooks,
    private val animated: AnimatedCovers,
    private val store: JsonDiskCache?,
    private val scope: CoroutineScope,
    /** The server's id, so what was done on one server is not taken for another. */
    private val server: () -> String?,
    /** Whether Apple's moving cover (by its first picture) is the same picture as the album's cover. */
    private val sameCover: suspend (AppleArt, ArtworkRef?) -> Boolean?,
    /** The video's pictures ([MotionFrames.extract]): url, side, fps, seconds, each picture → how many. */
    private val frames: suspend (String, Int, Int, Int, suspend (Int, Bitmap) -> Boolean) -> Int,
) {
    /** What happened with one album. */
    enum class Result { MADE, NO_VIDEO, OTHER_PICTURE, ALREADY_ANIMATED, NO_COVER, TOO_SHORT, TOO_BIG, FAILED }

    data class Progress(
        val running: Boolean,
        val done: Int,
        val total: Int,
        /** Put in this run. */
        val made: Int = 0,
        /** Albums that could not be checked this time (no answer from Apple or Jellyfin). */
        val failed: Int = 0,
        /** The trial: looking for one album to show. */
        val trial: Boolean = false,
        /** The album being made now, or the last one made (the trial's). */
        val album: String? = null,
        val error: String? = null,
    )

    /** What was done with an album, and with which of its covers ([tag]). */
    @Serializable
    internal data class Done(val result: String, val at: Long, val tag: String? = null)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()
    private var job: Job? = null
    /** One run at a time: by hand or the weekly one. */
    private val running = Mutex()

    /** [trial]: stops at the first album made now, to see how it looks before doing the rest. */
    fun start(trial: Boolean) {
        if (job?.isActive == true || running.isLocked) return
        job = scope.launch { runAll(trial = trial, daily = false) }
    }

    fun stop() {
        job?.cancel()
        _progress.value = _progress.value?.copy(running = false)
    }

    /**
     * With «Mantener al día» ([MotionCoversWorker], daily): the albums added since and those that
     * could not be checked, only once the whole library was gone through by hand.
     */
    suspend fun runNew() {
        if (job?.isActive == true || running.isLocked) return
        if (store?.contains(key(ALL_DONE)) != true) return
        runAll(trial = false, daily = true)
    }

    private fun key(name: String) = "${server().orEmpty()}:$name"

    private suspend fun runAll(trial: Boolean, daily: Boolean) {
        if (!running.tryLock()) return
        try {
            _progress.value = Progress(running = true, done = 0, total = 0, trial = trial)
            val albums = try {
                // The newest first: a trial finds a recent album (more likely to have one) sooner.
                library.allAlbums().sortedByDescending { it.dateAdded.orEmpty() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _progress.value = Progress(running = false, done = 0, total = 0, trial = trial, error = "No se pudo leer la lista de álbumes de Jellyfin.")
                return
            }
            var made = 0
            var failed = 0
            var last: String? = null
            for ((i, album) in albums.withIndex()) {
                val (result, asked) = try {
                    one(album) { name -> _progress.value = Progress(true, i, albums.size, made, failed, trial, name) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Result.FAILED to true
                } catch (_: OutOfMemoryError) {
                    // A phone short of memory: this album is left for another time.
                    Result.FAILED to true
                }
                // Only what was done now counts (a trial run again finds another).
                if (result == Result.MADE && asked) {
                    made++
                    last = album.title
                }
                if (result == Result.FAILED) failed++
                _progress.value = Progress(running = true, done = i + 1, total = albums.size, made = made, failed = failed, trial = trial, album = last)
                if (trial && made > 0) break
                // Gently with Apple's pages, only when they were asked.
                if (asked && result != Result.MADE) delay(if (daily) 500 else 200)
            }
            if (made > 0) withContext(NonCancellable) { runCatching { library.invalidate() } }
            // The whole library gone through: from now on, the daily run (it also tries again the
            // albums that could not be checked).
            if (!trial) store?.put(key(ALL_DONE), Done.serializer(), Done("all", System.currentTimeMillis()))
            val p = _progress.value
            _progress.value = Progress(running = false, done = p?.done ?: albums.size, total = albums.size, made = made, failed = failed, trial = trial, album = last)
        } finally {
            // Stopped (by hand or by the system): not shown as running any more.
            _progress.value = _progress.value?.let { if (it.running) it.copy(running = false) else it }
            running.unlock()
        }
    }

    /**
     * One album, unless it was done before ([Done]) with the same cover: the result, and whether
     * Apple or Jellyfin were asked now (false: known from before).
     */
    private suspend fun one(album: Album, making: (String) -> Unit): Pair<Result, Boolean> {
        val key = key("album:${album.id}")
        val tag = album.artwork?.tag
        val before = store?.get(key, Done.serializer())
        if (before != null && !shouldRetry(before, tag, System.currentTimeMillis())) {
            return (runCatching { Result.valueOf(before.result) }.getOrDefault(Result.FAILED)) to false
        }
        val result = make(album, making)
        if (result != Result.FAILED) store?.put(key, Done.serializer(), Done(result.name, System.currentTimeMillis(), tag))
        return result to true
    }

    private suspend fun make(album: Album, making: (String) -> Unit): Result {
        val cover = album.artwork ?: return Result.NO_COVER
        val artist = album.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: return Result.NO_VIDEO
        // Known for sure to be still: a moving one (put by hand) is never replaced.
        when (animated.checkAnimated(cover)) {
            false -> Unit
            true -> return Result.ALREADY_ANIMATED
            null -> return Result.FAILED
        }
        var appleFailed = false
        val video = looks.albumVideo(album.id, album.title, artist, failed = { appleFailed = true })
            ?: return if (appleFailed) Result.FAILED else Result.NO_VIDEO
        // Square covers only (Apple's tall ones do not fit a cover).
        if (!isSquare(video.preview.width, video.preview.height)) return Result.OTHER_PICTURE
        when (sameCover(video.preview, cover)) {
            true -> Unit
            false -> return Result.OTHER_PICTURE
            null -> return Result.FAILED
        }
        making(album.title)
        val made = encode(video.url)
        val file = made.file ?: return made.result
        val first = made.first ?: return Result.FAILED
        // The still one first (the same picture as the cover, so it does no harm alone), then the
        // moving one; both or the album is tried again (the old «Miniatura» is often another picture).
        if (!api.uploadItemImage(album.id, ArtworkRef.THUMB, 0, Base64Body(first, JPEG)).isSuccessful) return Result.FAILED
        if (!api.uploadItemImage(album.id, "Primary", 0, Base64Body(file, WEBP)).isSuccessful) return Result.FAILED
        return Result.MADE
    }

    private class Made(val result: Result, val file: ByteArray? = null, val first: ByteArray? = null)

    /** One way of writing the file being tried: its side and quality. */
    private class Way(val side: Int, val quality: Int) {
        val webp = AnimatedWebp(side, side)
        var first: ByteArray? = null
    }

    /**
     * The animated WebP and the first picture as JPEG, from one reading of the video. The first
     * [PROBE_FRAMES] pictures are written in every way ([WAYS], best first); then only the best one
     * whose whole file would fit [MAX_BYTES] goes on.
     */
    private suspend fun encode(url: String): Made {
        val total = FPS * SECONDS
        val durations = AnimatedWebp.durations(total, FPS)
        var ways = WAYS.map { (side, quality) -> Way(side, quality) }
        val count = frames(url, SIDE, FPS, SECONDS) { i, bitmap ->
            withContext(Dispatchers.Default) {
                bitmap.setHasAlpha(false) // Opaque: no transparency layer (a cover has none).
                var small: Bitmap? = null
                for (way in ways) {
                    val picture = if (way.side == bitmap.width) bitmap
                    else small?.takeIf { it.width == way.side } ?: Bitmap.createScaledBitmap(bitmap, way.side, way.side, true).also { it.setHasAlpha(false); small?.recycle(); small = it }
                    way.webp.add(picture.compressed(webpFormat(), way.quality), durations[i])
                    if (i == 0) way.first = picture.compressed(Bitmap.CompressFormat.JPEG, 92)
                }
                small?.recycle()
            }
            if (i + 1 == PROBE_FRAMES && ways.size > 1) {
                // The best way whose whole file would fit, with some room.
                val fits = ways.firstOrNull { it.webp.size.toLong() * total / (i + 1) <= MAX_BYTES * 9 / 10 }
                ways = listOfNotNull(fits)
            }
            ways.isNotEmpty()
        }
        val way = ways.singleOrNull() ?: ways.firstOrNull()
        return when {
            way == null -> Made(Result.TOO_BIG)
            count < FPS * MIN_SECONDS -> Made(Result.TOO_SHORT)
            else -> {
                val file = way.webp.finish()
                if (file.size > MAX_BYTES) Made(Result.TOO_BIG) else Made(Result.MADE, file, way.first)
            }
        }
    }

    /** The image sent as base64, as Jellyfin wants it, written straight into the request (no big copies). */
    private class Base64Body(private val bytes: ByteArray, private val type: MediaType) : RequestBody() {
        override fun contentType() = type
        override fun contentLength() = ((bytes.size + 2) / 3 * 4).toLong()
        override fun writeTo(sink: BufferedSink) {
            val out = android.util.Base64OutputStream(object : java.io.OutputStream() {
                override fun write(b: Int) = sink.writeByte(b).let { }
                override fun write(b: ByteArray, off: Int, len: Int) = sink.write(b, off, len).let { }
            }, android.util.Base64.NO_WRAP or android.util.Base64.NO_CLOSE)
            out.write(bytes)
            out.close()
        }
    }

    companion object {
        const val SIDE = 800
        const val FPS = 24
        const val SECONDS = 8
        /** A video shorter than this is not made into a cover (too short a loop). */
        private const val MIN_SECONDS = 3
        /** Under 5 MB, the most recommended (CONTEXTO, «Portadas animadas»). */
        const val MAX_BYTES = 4_800_000L
        /** The ways tried, best first: side and quality. */
        private val WAYS = listOf(800 to 80, 800 to 70, 800 to 60, 600 to 70, 600 to 60)
        private const val PROBE_FRAMES = 24
        private const val ALL_DONE = "all-done"
        private val JPEG = "image/jpeg".toMediaType()
        private val WEBP = "image/webp".toMediaType()
        /** An album with no moving cover is looked at again after a month (Apple may add one). */
        private const val RETRY_NO_VIDEO_MS = 30L * 24 * 60 * 60 * 1000

        /** Whether an album done before ([done]) is looked at again, its cover now being [tagNow]. */
        internal fun shouldRetry(done: Done, tagNow: String?, now: Long): Boolean = when {
            done.result == Result.MADE.name -> false
            // Its cover changed since (put by hand, maybe now Apple's): looked at again.
            done.tag != tagNow -> true
            done.result == Result.NO_VIDEO.name -> now - done.at > RETRY_NO_VIDEO_MS
            done.result in FINAL -> false
            else -> true
        }

        private val FINAL = setOf(Result.ALREADY_ANIMATED, Result.OTHER_PICTURE, Result.NO_COVER, Result.TOO_SHORT, Result.TOO_BIG).map { it.name }.toSet()

        internal fun isSquare(w: Int, h: Int): Boolean = w > 0 && h > 0 && kotlin.math.abs(w - h) <= maxOf(w, h) / 50

        @Suppress("DEPRECATION")
        private fun webpFormat(): Bitmap.CompressFormat =
            if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

        private fun Bitmap.compressed(format: Bitmap.CompressFormat, quality: Int): ByteArray {
            val out = ByteArrayOutputStream(64 * 1024)
            compress(format, quality, out)
            return out.toByteArray()
        }
    }
}
