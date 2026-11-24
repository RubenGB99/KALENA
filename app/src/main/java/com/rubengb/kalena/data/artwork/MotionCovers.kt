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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream

/**
 * «Portadas animadas de Apple Music» in Jellyfin (3.6.0). Jorge, 24-nov: «me refiero a lo de que
 * se busque y se ponga automáticamente» and «esa que mencionas la puse a mano, y es el mejor
 * método»; he chose «1» (as he does by hand) and «Recortadas a ~8 s».
 *
 * For each album whose cover in Jellyfin is still and is the same picture as Apple Music's moving
 * cover (its first picture, [CoverMatch], as the player checks it), Kalena takes the first
 * [SECONDS] seconds of Apple's video, makes an animated WebP of [SIDE] px at [FPS] pictures a second
 * under [MAX_BYTES] ([AnimatedWebp]) and saves it as the album's cover («Primaria»), with its first
 * picture as the still one («Miniatura»), as the recommended way of putting them by hand
 * (`docs/CONTEXTO.md`, «Portadas animadas»). Once per album: what was done is remembered. Needs an
 * administrator. The others (no moving cover in Apple, another picture, already animated) stay.
 */
class MotionCovers(
    private val api: JellyfinApi,
    private val library: LibraryRepository,
    private val looks: AppleLooks,
    private val animated: AnimatedCovers,
    private val store: JsonDiskCache?,
    private val scope: CoroutineScope,
    /** Whether Apple's moving cover (by its first picture) is the same picture as the album's cover. */
    private val sameCover: suspend (AppleArt, ArtworkRef?) -> Boolean?,
    /** The video's pictures ([MotionFrames.extract]): url, side, fps, seconds, each picture. */
    private val frames: suspend (String, Int, Int, Int, suspend (Int, Bitmap) -> Boolean) -> Unit,
) {
    /** What happened with one album. */
    enum class Result { MADE, NO_VIDEO, OTHER_PICTURE, ALREADY_ANIMATED, NO_COVER, FAILED }

    data class Progress(
        val running: Boolean,
        val done: Int,
        val total: Int,
        val made: Int = 0,
        /** The trial: looking for one album to show. */
        val trial: Boolean = false,
        /** The album being made now, or the last one made (the trial's). */
        val album: String? = null,
        val error: String? = null,
    )

    @Serializable
    internal data class Done(val result: String, val at: Long)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()
    private var job: Job? = null
    private val lock = Mutex()

    /** [trial]: stops at the first album made, to see how it looks before doing the rest. */
    fun start(trial: Boolean) {
        if (job?.isActive == true) return
        job = scope.launch { runAll(trial = trial, weekly = false) }
    }

    fun stop() {
        job?.cancel()
        _progress.value = _progress.value?.copy(running = false)
    }

    /** With «Mantener al día», once a week: the albums added since, only if the whole library was done once. */
    suspend fun runWeekly() {
        if (job?.isActive == true) return
        if (store?.contains(ALL_DONE) != true) return
        runAll(trial = false, weekly = true)
    }

    private suspend fun runAll(trial: Boolean, weekly: Boolean) {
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
        var last: String? = null
        for ((i, album) in albums.withIndex()) {
            val result = try {
                one(album) { name -> _progress.value = Progress(true, i, albums.size, made, trial, name) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Result.FAILED
            }
            if (result == Result.MADE) {
                made++
                last = album.title
            }
            _progress.value = Progress(running = true, done = i + 1, total = albums.size, made = made, trial = trial, album = last)
            if (trial && result == Result.MADE) break
            // Gently with Apple's pages when nothing was made (made ones take a while anyway).
            if (result != Result.MADE) delay(if (weekly) 500 else 200)
        }
        if (made > 0) library.invalidate()
        if (!trial) store?.put(ALL_DONE, Done.serializer(), Done("all", System.currentTimeMillis()))
        val p = _progress.value
        _progress.value = Progress(running = false, done = p?.done ?: albums.size, total = albums.size, made = made, trial = trial, album = last)
    }

    /** One album, unless it was done before ([Done]: anything but «no video yet», kept a month). */
    private suspend fun one(album: Album, making: (String) -> Unit): Result = lock.withLock {
        val key = "album:${album.id}"
        val before = store?.get(key, Done.serializer())
        if (before != null && !shouldRetry(before, System.currentTimeMillis())) return Result.valueOf(before.result)
        val result = make(album, making)
        if (result != Result.FAILED) store?.put(key, Done.serializer(), Done(result.name, System.currentTimeMillis()))
        result
    }

    private suspend fun make(album: Album, making: (String) -> Unit): Result {
        val cover = album.artwork ?: return Result.NO_COVER
        val artist = album.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: return Result.NO_VIDEO
        if (animated.animatedUrl(cover) != null) return Result.ALREADY_ANIMATED
        val video = looks.albumVideo(album.id, album.title, artist) ?: return Result.NO_VIDEO
        // Square covers only (Apple's tall ones do not fit a cover).
        if (!isSquare(video.preview.width, video.preview.height)) return Result.OTHER_PICTURE
        when (sameCover(video.preview, cover)) {
            true -> Unit
            false -> return Result.OTHER_PICTURE
            null -> return Result.FAILED
        }
        making(album.title)
        val made = encode(video.url) ?: return Result.FAILED
        val webp = made.first.toBase64Body("image/webp")
        if (!api.uploadItemImage(album.id, "Primary", 0, webp).isSuccessful) return Result.FAILED
        // The still one, the video's first picture (the same as the cover).
        api.uploadItemImage(album.id, ArtworkRef.THUMB, 0, made.second.toBase64Body("image/jpeg"))
        return Result.MADE
    }

    /**
     * The animated WebP and the first picture as JPEG, or null. At [SIDE] px and quality [QUALITIES]
     * one after another while the file would go over [MAX_BYTES] (worked out from the first
     * pictures), then at [SMALL_SIDE].
     */
    private suspend fun encode(url: String): Pair<ByteArray, ByteArray>? {
        val total = FPS * SECONDS
        val durations = AnimatedWebp.durations(total, FPS)
        for (side in listOf(SIDE, SMALL_SIDE)) {
            for (quality in QUALITIES) {
                val webp = AnimatedWebp(side, side)
                var first: ByteArray? = null
                var tooBig = false
                frames(url, side, FPS, SECONDS) { i, bitmap ->
                    val still = withContext(Dispatchers.Default) { bitmap.compressed(webpFormat(), quality) }
                    if (i == 0) first = withContext(Dispatchers.Default) { bitmap.compressed(Bitmap.CompressFormat.JPEG, 92) }
                    webp.add(still, durations[i])
                    // After a few pictures it is known whether the whole will fit.
                    if (i + 1 >= PROBE_FRAMES && webp.size.toLong() * total / (i + 1) > MAX_BYTES) tooBig = true
                    !tooBig
                }
                if (tooBig) continue
                if (webp.count < total / 2) return null // The video was shorter or failed half way.
                val file = webp.finish()
                if (file.size > MAX_BYTES) continue
                return file to (first ?: return null)
            }
        }
        return null
    }

    companion object {
        const val SIDE = 800
        const val SMALL_SIDE = 600
        const val FPS = 24
        const val SECONDS = 8
        /** Under 5 MB, the most recommended (CONTEXTO, «Portadas animadas»). */
        const val MAX_BYTES = 4_800_000L
        private val QUALITIES = listOf(80, 70, 60)
        private const val PROBE_FRAMES = 24
        private const val ALL_DONE = "all-done"
        /** An album with no moving cover is looked at again after a month (Apple may add one). */
        private const val RETRY_NO_VIDEO_MS = 30L * 24 * 60 * 60 * 1000

        internal fun shouldRetry(done: Done, now: Long): Boolean = when (done.result) {
            Result.NO_VIDEO.name -> now - done.at > RETRY_NO_VIDEO_MS
            Result.MADE.name, Result.ALREADY_ANIMATED.name, Result.OTHER_PICTURE.name, Result.NO_COVER.name -> false
            else -> true
        }

        internal fun isSquare(w: Int, h: Int): Boolean = w > 0 && h > 0 && kotlin.math.abs(w - h) <= maxOf(w, h) / 50

        @Suppress("DEPRECATION")
        private fun webpFormat(): Bitmap.CompressFormat =
            if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

        private fun Bitmap.compressed(format: Bitmap.CompressFormat, quality: Int): ByteArray {
            // Opaque: no transparency layer in the file (a cover has none).
            val opaque = if (hasAlpha()) copy(Bitmap.Config.ARGB_8888, true).also { it.setHasAlpha(false) } else this
            val out = ByteArrayOutputStream()
            opaque.compress(format, quality, out)
            if (opaque !== this) opaque.recycle()
            return out.toByteArray()
        }

        private fun ByteArray.toBase64Body(mime: String) =
            android.util.Base64.encodeToString(this, android.util.Base64.NO_WRAP).toRequestBody(mime.toMediaType())
    }
}
