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
 * video (a loop of [MIN_LOOP_SECONDS]–[MAX_LOOP_SECONDS] s with no jump, [encode]), makes an animated WebP of [SIDE] px at [FPS] pictures a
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
    /** The video's pictures ([MotionFrames.extract]): url, side, fps, most pictures, each picture → how many. */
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
    internal data class Done(val result: String, val at: Long, val tag: String? = null, val v: Int? = null)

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
        val result = make(album, making, remake = madeBefore(before))
        if (result != Result.FAILED) store?.put(key, Done.serializer(), Done(result.name, System.currentTimeMillis(), tag, VERSION))
        return result to true
    }

    /** [remake]: Kalena made this album's cover with 3.6.0; made again if it is still that one. */
    private suspend fun make(album: Album, making: (String) -> Unit, remake: Boolean = false): Result {
        val cover = album.artwork ?: return Result.NO_COVER
        val artist = album.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: return Result.NO_VIDEO
        // Known for sure to be still: a moving one (put by hand) is never replaced; only the one
        // 3.6.0 made (this album remembered as made by Kalena, and the file as Kalena writes it).
        when (animated.checkAnimated(cover)) {
            false -> Unit
            true -> if (!remake) return Result.ALREADY_ANIMATED else when (madeByKalena(animated.head(cover, HEAD_BYTES))) {
                true -> Unit
                false -> return Result.ALREADY_ANIMATED
                null -> return Result.FAILED
            }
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
        val uploaded = api.uploadItemImage(album.id, "Primary", 0, Base64Body(file, WEBP))
        // Too big for the server (a proxy before Jellyfin with a lower limit): not tried every day.
        if (uploaded.code() == 413) return Result.TOO_BIG
        if (!uploaded.isSuccessful) return Result.FAILED
        return Result.MADE
    }

    private suspend fun encode(url: String): Made = encodeCover(url, frames)

    internal class Made(val result: Result, val file: ByteArray? = null, val first: ByteArray? = null)

    /** One way of writing the file being tried: its side, quality and every picture written. */
    private class Way(val side: Int, val quality: Int) {
        val stills = ArrayList<ByteArray>()
        var bytes = 0L
        var first: ByteArray? = null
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
        /**
         * The animated WebP and the first picture as JPEG, from one reading of the video (3.6.1). The
         * first [PROBE_FRAMES] pictures are written in every way ([WAYS], best first); then only the best
         * one whose whole file would fit [MAX_BYTES] goes on. The loop: Apple's whole video when it is
         * short enough (it already loops with no seam); else cut where it best meets its beginning
         * ([loopCut]) and its first [BLEND] pictures faded from the ones after the cut, so it does not
         * jump when it starts again (Jorge, 25-nov, El Mal Querer: «Kalena vs Original»).
         */
        internal suspend fun encodeCover(url: String, frames: suspend (String, Int, Int, Int, suspend (Int, Bitmap) -> Boolean) -> Int): Made {
            val most = FPS * MAX_LOOP_SECONDS + BLEND
            var ways = WAYS.map { (side, quality) -> Way(side, quality) }
            val signs = ArrayList<IntArray>(most)
            val count = frames(url, SIDE, FPS, most) { i, bitmap ->
                withContext(Dispatchers.Default) {
                    bitmap.setHasAlpha(false) // Opaque: no transparency layer (a cover has none).
                    signs += signature(bitmap)
                    var small: Bitmap? = null
                    for (way in ways) {
                        val picture = if (way.side == bitmap.width) bitmap
                        else small?.takeIf { it.width == way.side } ?: Bitmap.createScaledBitmap(bitmap, way.side, way.side, true).also { it.setHasAlpha(false); small?.recycle(); small = it }
                        val still = picture.compressed(webpFormat(), way.quality)
                        way.stills += still
                        way.bytes += still.size
                        if (i == 0) way.first = picture.compressed(Bitmap.CompressFormat.JPEG, 92)
                    }
                    small?.recycle()
                }
                if (i + 1 == PROBE_FRAMES && ways.size > 1) {
                    // The best way whose whole file would fit, with some room.
                    val fits = ways.firstOrNull { it.bytes * (FPS * MAX_LOOP_SECONDS) / (i + 1) <= MAX_BYTES * 9 / 10 }
                    ways = listOfNotNull(fits)
                }
                ways.isNotEmpty()
            }
            val way = ways.firstOrNull() ?: return Made(Result.TOO_BIG)
            if (count < FPS * MIN_SECONDS) return Made(Result.TOO_SHORT)
            val (n, k) = loopCut(signs.take(count), FPS)
            val file = withContext(Dispatchers.Default) {
                val durations = AnimatedWebp.durations(n, FPS)
                val webp = AnimatedWebp(way.side, way.side)
                for (j in 0 until n) {
                    val still = if (j < k) faded(way, after = way.stills[n + j], start = way.stills[j], (j + 1f) / (k + 1)) else way.stills[j]
                    webp.add(still, durations[j])
                }
                way.stills.clear()
                webp.finish()
            }
            return if (file.size > MAX_BYTES) Made(Result.TOO_BIG) else Made(Result.MADE, file, way.first)
        }

        /** [after] with [start] over it at [amount] (0–1), written as the others of [way]. */
        private fun faded(way: Way, after: ByteArray, start: ByteArray, amount: Float): ByteArray {
            val read = android.graphics.BitmapFactory.decodeByteArray(after, 0, after.size) ?: error("picture not read")
            val base = if (read.isMutable && read.config == Bitmap.Config.ARGB_8888) read
            else read.copy(Bitmap.Config.ARGB_8888, true).also { read.recycle() }
            val top = android.graphics.BitmapFactory.decodeByteArray(start, 0, start.size) ?: error("picture not read")
            try {
                android.graphics.Canvas(base).drawBitmap(top, 0f, 0f, android.graphics.Paint().apply { alpha = Math.round(255 * amount).coerceIn(0, 255) })
                base.setHasAlpha(false)
                return base.compressed(webpFormat(), way.quality)
            } finally {
                base.recycle()
                top.recycle()
            }
        }

        /** 3.6.1: sharper than the 800 px of 3.6.0 (Jorge, 25-nov: «Nítida», even if it weighs double). */
        const val SIDE = 1000
        const val FPS = 24
        /** The loop is cut between these seconds where the video best meets its beginning ([loopCut]). */
        const val MIN_LOOP_SECONDS = 6
        const val MAX_LOOP_SECONDS = 10
        /** Pictures faded at the start of the loop (half a second), so it does not jump. */
        const val BLEND = 12
        /** A video shorter than this is not made into a cover (too short a loop). */
        private const val MIN_SECONDS = 3
        /** 3.6.1: up to 10 MB (Jorge chose sharp over light; 3.6.0 kept them under 5). */
        const val MAX_BYTES = 10_000_000L
        /** The ways tried, best first: side and quality. */
        private val WAYS = listOf(1000 to 85, 1000 to 78, 1000 to 70, 800 to 80, 800 to 70)
        private const val PROBE_FRAMES = 24
        /** The way covers are made now, kept with each album ([Done.v]). */
        const val VERSION = 2
        private const val ALL_DONE = "all-done"
        private val JPEG = "image/jpeg".toMediaType()
        private val WEBP = "image/webp".toMediaType()
        /** An album with no moving cover is looked at again after a month (Apple may add one). */
        private const val RETRY_NO_VIDEO_MS = 30L * 24 * 60 * 60 * 1000

        /** Whether an album done before ([done]) is looked at again, its cover now being [tagNow]. */
        internal fun shouldRetry(done: Done, tagNow: String?, now: Long): Boolean = when {
            // Made by 3.6.0: made again, the new way ([madeBefore]).
            done.result == Result.MADE.name -> done.v == null
            // Too big for 3.6.0's 5 MB: may fit now.
            done.result == Result.TOO_BIG.name && done.v == null -> true
            // Its cover changed since (put by hand, maybe now Apple's): looked at again.
            done.tag != tagNow -> true
            done.result == Result.NO_VIDEO.name -> now - done.at > RETRY_NO_VIDEO_MS
            done.result in FINAL -> false
            else -> true
        }

        private val FINAL = setOf(Result.ALREADY_ANIMATED, Result.OTHER_PICTURE, Result.NO_COVER, Result.TOO_SHORT, Result.TOO_BIG).map { it.name }.toSet()

        /**
         * Whether a cover file's first [HEAD_BYTES] bytes are as [AnimatedWebp] writes them (null: not
         * read): flags only «animated», black background looping forever, and a first picture shown
         * whole, square, 41–42 ms and not blended. Other tools write other backgrounds, flags or
         * offsets, so a moving cover put by hand is not taken for Kalena's.
         */
        internal fun madeByKalena(head: ByteArray?): Boolean? {
            head ?: return null
            if (head.size < HEAD_BYTES) return false
            fun text(at: Int, v: String) = v.indices.all { head[at + it] == v[it].code.toByte() }
            fun u8(at: Int) = head[at].toInt() and 0xFF
            fun u24(at: Int) = u8(at) or (u8(at + 1) shl 8) or (u8(at + 2) shl 16)
            if (!(text(0, "RIFF") && text(8, "WEBP") && text(12, "VP8X") && text(30, "ANIM") && text(44, "ANMF"))) return false
            if (u8(20) != 0x02 || u8(21) != 0 || u8(22) != 0 || u8(23) != 0) return false
            val anim = byteArrayOf(6, 0, 0, 0, 0, 0, 0, 0xFF.toByte(), 0, 0)
            if (!anim.indices.all { head[34 + it] == anim[it] }) return false
            val w = u24(24) + 1
            val h = u24(27) + 1
            val frame = 52
            return w == h && u24(frame) == 0 && u24(frame + 3) == 0 && u24(frame + 6) + 1 == w && u24(frame + 9) + 1 == h &&
                u24(frame + 12) in 41..42 && u8(frame + 15) == 0x02
        }

        internal const val HEAD_BYTES = 68

        /** Whether [done] is a cover made by 3.6.0, to be made again (cut with a jump) if it is still there ([madeByKalena]). */
        internal fun madeBefore(done: Done?): Boolean = done?.result == Result.MADE.name && done.v == null

        /**
         * Where the loop is cut, from each picture's [signature]: how many pictures it has and how many
         * of its first ones are faded from those after the cut. The whole video, unfaded, when it ends
         * before [MAX_LOOP_SECONDS] + [BLEND] (Apple's videos loop with no seam); else the cut between
         * [MIN_LOOP_SECONDS] and [MAX_LOOP_SECONDS] whose next [BLEND] pictures look most like the
         * first ones (the same moment of the movement, so the fade is not seen).
         */
        internal fun loopCut(signs: List<IntArray>, fps: Int): Pair<Int, Int> {
            val count = signs.size
            if (count < fps * MAX_LOOP_SECONDS + BLEND) return count to 0
            var best = fps * MAX_LOOP_SECONDS
            var bestScore = Long.MAX_VALUE
            for (n in fps * MIN_LOOP_SECONDS..fps * MAX_LOOP_SECONDS) {
                if (n + BLEND > count) break
                var score = 0L
                for (j in 0 until BLEND) score += distance(signs[n + j], signs[j])
                if (score < bestScore) {
                    bestScore = score
                    best = n
                }
            }
            return best to BLEND
        }

        private fun distance(a: IntArray, b: IntArray): Long {
            var d = 0L
            for (i in a.indices) {
                val x = a[i]
                val y = b[i]
                d += kotlin.math.abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF)) + kotlin.math.abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF)) + kotlin.math.abs((x and 0xFF) - (y and 0xFF))
            }
            return d
        }

        /** A tiny copy of a picture (its colours on a 24 × 24 grid), to compare moments of the video. */
        internal fun signature(bitmap: Bitmap): IntArray {
            // In steps: one big jump down only takes a few pixels (noise), not the average.
            var b = bitmap
            while (b.width > SIGN * 2) {
                val next = Bitmap.createScaledBitmap(b, maxOf(SIGN, b.width / 2), maxOf(SIGN, b.height / 2), true)
                if (b !== bitmap) b.recycle()
                b = next
            }
            val tiny = if (b.width == SIGN && b.height == SIGN) b else Bitmap.createScaledBitmap(b, SIGN, SIGN, true).also { if (b !== bitmap) b.recycle() }
            val out = IntArray(SIGN * SIGN)
            tiny.getPixels(out, 0, SIGN, 0, 0, SIGN, SIGN)
            if (tiny !== bitmap) tiny.recycle()
            return out
        }

        private const val SIGN = 24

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
