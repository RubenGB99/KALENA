package com.rubengb.kalena.data.artwork

import android.content.Context
import android.graphics.Bitmap
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.inspector.frame.FrameExtractor
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The pictures of Apple Music's moving cover (an HLS video with no sound), one by one, for
 * [MotionCovers] (3.6.0). The version taken is the one nearest above [MotionCovers.SIDE] in H.264
 * and standard range (not HDR), so every phone decodes it and colours come out as in the cover.
 */
object MotionFrames {

    /** One version of the video in Apple's list: its address, size, codecs and range. */
    data class Variant(val url: String, val width: Int, val height: Int, val codecs: String, val hdr: Boolean)

    /** The versions of an HLS master list ([master], its text, read from [baseUrl]). */
    fun variants(master: String, baseUrl: String): List<Variant> {
        val lines = master.lines().map { it.trim() }
        val out = ArrayList<Variant>()
        for (i in lines.indices) {
            val line = lines[i]
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue
            val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: continue
            val attrs = attributes(line.substringAfter(':'))
            val res = attrs["RESOLUTION"]?.split('x')
            val w = res?.getOrNull(0)?.toIntOrNull() ?: continue
            val h = res.getOrNull(1)?.toIntOrNull() ?: continue
            val range = attrs["VIDEO-RANGE"].orEmpty()
            out += Variant(resolve(baseUrl, uri), w, h, attrs["CODECS"].orEmpty(), range == "PQ" || range == "HLG")
        }
        return out
    }

    /**
     * The version to take for a cover of [side] px: H.264 and standard range when there is one
     * (else any standard range one, else any), the smallest at least [side] wide, or the biggest.
     */
    fun pick(variants: List<Variant>, side: Int): Variant? {
        val sdr = variants.filter { !it.hdr }.ifEmpty { variants }
        val avc = sdr.filter { it.codecs.contains("avc1") }.ifEmpty { sdr }
        return avc.filter { minOf(it.width, it.height) >= side }.minByOrNull { it.width * it.height }
            ?: avc.maxByOrNull { it.width * it.height }
    }

    /**
     * The first [count] pictures of the video at [masterUrl], at [fps] a second, as a
     * square of [side] px, given to [onFrame] in order (it may stop early by returning false). The
     * bitmap is only good during the call. Returns how many were given: fewer when the video is
     * shorter. The pieces of the video are read through [sources] (kept on the phone), so the exact
     * seek of each picture does not download them again.
     */
    suspend fun extract(
        context: Context,
        client: OkHttpClient,
        sources: androidx.media3.datasource.DataSource.Factory,
        masterUrl: String,
        side: Int,
        fps: Int,
        count: Int,
        onFrame: suspend (index: Int, bitmap: Bitmap) -> Boolean,
    ): Int {
        val master = withContext(kotlinx.coroutines.Dispatchers.IO) {
            client.newCall(Request.Builder().url(masterUrl).build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        }
        // A list of versions, or already one version (its own list of pieces).
        val url = if (master.contains("#EXT-X-STREAM-INF")) pick(variants(master, masterUrl), side)?.url ?: error("no version") else masterUrl
        // FrameExtractor wants every call from the same thread.
        val executor = Executors.newSingleThreadExecutor()
        var given = 0
        try {
            withContext(executor.asCoroutineDispatcher()) {
                val item = MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build()
                FrameExtractor.Builder(context, item)
                    .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(sources))
                    // The phone's own decoder: faster, and right colours for Apple's BT.709 videos
                    // (FrameExtractor's notes; its software default can wash them out).
                    .setMediaCodecSelector(androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT)
                    .setEffects(listOf(Presentation.createForWidthAndHeight(side, side, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)))
                    .build().use { extractor ->
                        for (i in 0 until count) {
                            val atMs = Math.round(i * 1000.0 / fps)
                            val future = extractor.getFrame(atMs)
                            val frame = try {
                                future.get(FRAME_TIMEOUT_S, TimeUnit.SECONDS)
                            } catch (e: java.util.concurrent.TimeoutException) {
                                // Let go, or every album after this one would wait behind it.
                                future.cancel(true)
                                throw e
                            } catch (e: java.util.concurrent.ExecutionException) {
                                // Past the end of a shorter video: what there is.
                                if (i > 0) break else throw e
                            }
                            // Past the end FrameExtractor gives the last picture again (Media3's tests:
                            // 200 s asked, 17.029 s given): the video ended, not more of the same picture.
                            if (i > 0 && atMs - frame.presentationTimeMs > END_GAP_MS) {
                                frame.bitmap.recycle()
                                break
                            }
                            // Exactly [side] × [side] (each frame of the file must have the file's size).
                            val picture = if (frame.bitmap.width == side && frame.bitmap.height == side) frame.bitmap
                            else Bitmap.createScaledBitmap(frame.bitmap, side, side, true)
                            val keepOn = try {
                                onFrame(i, picture)
                            } finally {
                                if (picture !== frame.bitmap) picture.recycle()
                                frame.bitmap.recycle()
                            }
                            given = i + 1
                            if (!keepOn) break
                        }
                    }
            }
        } finally {
            executor.shutdown()
        }
        return given
    }

    private const val FRAME_TIMEOUT_S = 30L
    /** More than a picture of a 15 fps video between the time asked and the one given: the end. */
    private const val END_GAP_MS = 70L

    /** «A=1,B="x,y",C=z» → map (quoted values keep their commas). */
    private fun attributes(text: String): Map<String, String> {
        val out = HashMap<String, String>()
        var i = 0
        while (i < text.length) {
            val eq = text.indexOf('=', i).takeIf { it >= 0 } ?: break
            val key = text.substring(i, eq).trim()
            var j = eq + 1
            val value: String
            if (j < text.length && text[j] == '"') {
                val end = text.indexOf('"', j + 1).let { if (it < 0) text.length else it }
                value = text.substring(j + 1, end)
                j = end + 1
            } else {
                val end = text.indexOf(',', j).let { if (it < 0) text.length else it }
                value = text.substring(j, end)
                j = end
            }
            out[key] = value
            i = if (j < text.length && text[j] == ',') j + 1 else j
        }
        return out
    }

    private fun resolve(base: String, uri: String): String =
        if (uri.startsWith("http://") || uri.startsWith("https://")) uri else java.net.URI(base).resolve(uri).toString()
}
