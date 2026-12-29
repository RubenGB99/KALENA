package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Radio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The covers that move (GIF or animated WebP put in Jellyfin), as on the phone: only in the album's own
 * page and in the player over the whole window; in the lists they stay still. Its first bytes say
 * whether it moves; only then the whole file is read, and kept.
 */
class Moving(private val jellyfin: Jellyfin, private val dir: File) {
    private val known = ConcurrentHashMap<String, Boolean>()

    suspend fun file(art: Art): File? = withContext(Dispatchers.IO) {
        if (Radio.isRadio(art.itemId)) return@withContext null
        val key = "${art.itemId}_${art.tag}".replace(Regex("[^A-Za-z0-9_-]"), "_")
        val f = File(dir, "$key.mov")
        if (f.exists()) return@withContext f
        if (known[key] == false) return@withContext null
        try {
            if (known[key] == null) {
                val head = jellyfin.httpClient.newCall(jellyfin.originalRequest(art, HEAD)).execute().use { r ->
                    if (!r.isSuccessful) return@withContext null
                    val s = r.body?.source() ?: return@withContext null
                    s.request(HEAD.toLong()); s.buffer.snapshot().toByteArray().let { it.copyOf(minOf(it.size, HEAD)) }
                }
                known[key] = moves(head)
                if (known[key] == false) return@withContext null
            }
            jellyfin.httpClient.newCall(jellyfin.originalRequest(art)).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val part = File(dir, "$key.part")
                dir.mkdirs()
                r.body?.byteStream()?.use { i -> part.outputStream().use { i.copyTo(it) } }
                part.renameTo(f)
            }
            f.takeIf { it.exists() }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    companion object {
        private const val HEAD = 32

        /** (The phone's AnimatedCovers: a GIF, or a WebP that says it is animated.) */
        fun moves(head: ByteArray): Boolean {
            fun text(at: Int, value: String) = head.size >= at + value.length && value.indices.all { head[at + it] == value[it].code.toByte() }
            if (text(0, "GIF8")) return true
            return text(0, "RIFF") && text(8, "WEBP") && text(12, "VP8X") && head.size > 20 && (head[20].toInt() and 0x02) != 0
        }
    }
}

/**
 * [art] moving over its still cover, once its first picture is ready: nothing blinks, and with nothing
 * that moves it draws nothing. One picture in memory at a time, read off the window's thread.
 */
@Composable
internal fun MovingCover(app: AppState, art: Art?, modifier: Modifier, shape: Shape) {
    if (art == null || app.look.reduceMotion) return
    var now by remember(art) { mutableStateOf<Image?>(null) }
    LaunchedEffect(art) {
        val file = app.moving.file(art) ?: return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val codec = runCatching { Codec.makeFromData(Data.makeFromBytes(file.readBytes())) }.getOrNull() ?: return@withContext
            val work = Bitmap().apply { allocPixels(codec.imageInfo) }
            try {
                val frames = codec.frameCount
                if (frames < 2) return@withContext
                val lengths = codec.framesInfo.map { it.duration.toLong().let { d -> if (d < 20) 100L else d } }
                var next = System.nanoTime()
                while (true) for (i in 0 until frames) {
                    // Each picture is drawn over the one before, as its file asks.
                    if (i == 0) work.erase(0)
                    codec.readPixels(work, i, if (i == 0) -1 else i - 1)
                    val image = Image.makeFromBitmap(work)
                    withContext(Dispatchers.Main) { val old = now; now = image; old?.close() }
                    next += lengths[i] * 1_000_000
                    val wait = (next - System.nanoTime()) / 1_000_000
                    if (wait > 0) delay(wait) else { next = System.nanoTime(); delay(1) }
                }
            } finally { work.close(); codec.close() }
        }
    }
    DisposableEffect(art) { onDispose { now?.close(); now = null } }
    if (now != null) Canvas(modifier.clip(shape)) {
        val i = now?.takeIf { !it.isClosed } ?: return@Canvas
        // The middle of it, filling its square, as the still one.
        val side = minOf(i.width, i.height).toFloat(); val x = (i.width - side) / 2; val y = (i.height - side) / 2
        drawIntoCanvas { it.nativeCanvas.drawImageRect(i, Rect.makeXYWH(x, y, side, side), Rect.makeWH(size.width, size.height), SamplingMode.LINEAR, null, true) }
    }
}
