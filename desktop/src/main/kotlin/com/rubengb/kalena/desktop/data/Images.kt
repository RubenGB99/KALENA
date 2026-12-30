package com.rubengb.kalena.desktop.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Covers from Jellyfin: kept in memory (the last ones) and on disk (%LOCALAPPDATA%\Kalena\covers),
 * so scrolling the library does not ask again. A few downloads at a time.
 */
class Images(private val jellyfin: Jellyfin, val dir: File = defaultDir()) {
    private val memory = object : LinkedHashMap<String, ImageBitmap>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 400
    }
    private val colours = HashMap<String, Color>()
    private val slots = Semaphore(6)
    /** For pictures that are not Jellyfin's: a client of its own, without Jellyfin's anything. */
    private val outside by lazy { okhttp3.OkHttpClient() }

    /** Ajustes → Almacenamiento: what the covers kept on this computer take (bytes). */
    fun diskBytes(): Long = runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)

    /** Ajustes → Almacenamiento: forgets the covers kept (they come back from Jellyfin when needed). */
    fun clearDisk() {
        synchronized(memory) { memory.clear() }
        runCatching { dir.walkTopDown().filter { it.isFile }.forEach { it.delete() } }
    }

    fun cached(art: Art, size: Int): ImageBitmap? = synchronized(memory) { memory[key(art, size)] }

    suspend fun load(art: Art, size: Int): ImageBitmap? {
        val k = key(art, size)
        synchronized(memory) { memory[k] }?.let { return it }
        val bytes = withContext(Dispatchers.IO) {
            val file = File(dir, k)
            if (file.exists()) file.readBytes() else slots.withPermit {
                runCatching {
                    // A radio station's logo (Windows list 3, point 9): from its own address, with
                    // nothing of Jellyfin's (no header: the session's token only goes to Jellyfin).
                    val request = if (foreign(art)) okhttp3.Request.Builder().url(art.tag).build()
                    else jellyfin.request(jellyfin.imageUrl(art, size))
                    val client = if (foreign(art)) outside else jellyfin.httpClient
                    client.newCall(request).execute().use { r ->
                        if (!r.isSuccessful) null else r.body?.bytes()
                    }
                }.getOrNull()?.also { b -> runCatching { dir.mkdirs(); file.writeBytes(b) } }
            }
        } ?: return null
        val image = withContext(Dispatchers.Default) {
            runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
        } ?: return null
        synchronized(memory) { memory[k] = image }
        return image
    }

    /**
     * The cover's colour for the glows (Galaxy) and the page (Material): the most vivid of its
     * common colours, toned so white text always reads over it.
     */
    suspend fun colour(art: Art?): Color? {
        art ?: return null
        synchronized(colours) { colours[art.tag] }?.let { return it }
        val image = load(art, 96) ?: return null
        val c = withContext(Dispatchers.Default) { dominant(image) }
        synchronized(colours) { colours[art.tag] = c }
        return c
    }

    /** A station's logo or a picture of Apple Music's: from its own address. */
    private fun foreign(art: Art) = Radio.isRadio(art.itemId) || art.itemId == APPLE

    private fun key(art: Art, size: Int): String {
        val d = MessageDigest.getInstance("SHA-1").digest("${art.itemId}/${art.tag}/$size".toByteArray())
        return d.take(12).joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun defaultDir(): File {
            val local = System.getenv("LOCALAPPDATA")
            return if (local != null) File(local, "Kalena/covers") else File(System.getProperty("user.home"), ".kalena/covers")
        }

        /** The most vivid common colour of [image] (by buckets of hue), toned down for white text. */
        internal fun dominant(image: ImageBitmap): Color {
            val px = IntArray(image.width * image.height)
            image.readPixels(px)
            val buckets = HashMap<Int, FloatArray>()
            val step = maxOf(1, px.size / 4000)
            var i = 0
            while (i < px.size) {
                val p = px[i]
                val r = (p shr 16 and 0xFF) / 255f
                val g = (p shr 8 and 0xFF) / 255f
                val b = (p and 0xFF) / 255f
                val max = maxOf(r, g, b)
                val min = minOf(r, g, b)
                val sat = if (max == 0f) 0f else (max - min) / max
                val hue = hue(r, g, b, max, min)
                val bucket = if (sat < 0.18f || max < 0.15f) -1 else (hue / 20f).toInt()
                val acc = buckets.getOrPut(bucket) { FloatArray(5) }
                val w = 0.2f + sat * max
                acc[0] += r * w; acc[1] += g * w; acc[2] += b * w; acc[3] += w; acc[4] += 1f
                i += step
            }
            val best = buckets.filterKeys { it >= 0 }.maxByOrNull { it.value[3] } ?: buckets[-1]?.let { -1 to it }?.let { mapOf(it).entries.first() }
            val a = best?.value ?: return Color(0xFF3A3F4A)
            val c = Color(a[0] / a[3], a[1] / a[3], a[2] / a[3])
            return tone(c)
        }

        private fun hue(r: Float, g: Float, b: Float, max: Float, min: Float): Float {
            val d = max - min
            if (d == 0f) return 0f
            val h = when (max) {
                r -> 60f * (((g - b) / d) % 6f)
                g -> 60f * ((b - r) / d + 2f)
                else -> 60f * ((r - g) / d + 4f)
            }
            return if (h < 0) h + 360f else h
        }

        /** Not brighter than white text allows. */
        private fun tone(c: Color): Color {
            val l = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
            val k = if (l > 0.45f) 0.45f / l else 1f
            return Color(c.red * k, c.green * k, c.blue * k)
        }
    }
}
