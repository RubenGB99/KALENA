package com.rubengb.kalena.desktop.data

import com.rubengb.kalena.data.artwork.AppleLooks
import com.rubengb.kalena.data.artwork.ArtistLook
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.edit.NoApplePictures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/** The [Art.itemId] of a picture of Apple Music's ([Art.tag] is its address). */
const val APPLE = "apple"

/** An artist as Apple Music has them (Rubén, 30-dic: «los artistas no me salen con el vídeo animado de Apple Music + la foto»): found by the phone's own rules. */
class ArtistLooks(private val jellyfin: Jellyfin, dir: File) {
    // (A client of its own: nothing of Jellyfin's goes to Apple, only names.)
    private val client by lazy { OkHttpClient() }
    private val apple by lazy { AppleLooks(client, Json { ignoreUnknownKeys = true }, JsonDiskCache(dir, Json { ignoreUnknownKeys = true })) }
    private val seen = java.util.concurrent.ConcurrentHashMap<String, ArtistLook>()
    private var marksOf: String? = null

    /** Whom to ask (the tests: nobody outside). */
    internal var ask: suspend (id: String, name: String, albums: List<String>, songs: List<String>) -> ArtistLook? = { id, name, albums, songs -> apple.artist(id, name, albums, songs = songs) }

    /** What is known already, at once: a page opened again has its picture from the first frame. */
    fun peek(id: String): ArtistLook? = seen[id]

    suspend fun of(id: String, name: String, albums: List<String>, songs: List<String>): ArtistLook? {
        seen[id]?.let { return it }
        readMarks()
        if (NoApplePictures.has(id)) return null
        return ask(id, name, albums, songs)?.also { seen[id] = it }
    }

    /** The ones the phone was told to leave without Apple's pictures, once for each account. */
    private suspend fun readMarks() {
        val user = jellyfin.session?.userId ?: return
        if (marksOf == user) return
        try {
            val prefs = jellyfin.displayPreferences("kalena-noapple", "kalena")
            NoApplePictures.ids = ((prefs["CustomPrefs"] as? JsonObject)?.get("ids") as? JsonPrimitive)?.content?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()
            marksOf = user
        } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }

    fun forget() { seen.clear(); marksOf = null; NoApplePictures.ids = emptySet() }
}

/** A moving picture kept on this computer: its file, its size and its pictures a second. */
class Clip(val file: File, val width: Int, val height: Int, val fps: Float)

/**
 * The moving pictures of the artists, read once from Apple (an HLS stream) and kept as one file: they
 * start at once the next time and go round without asking for anything. The least seen go when they pass [LIMIT].
 */
class Clips(private val dir: File, private val client: OkHttpClient = OkHttpClient()) {
    private val reading = Mutex()
    /** The ones that could not be shown: not read again until Kalena opens another day. */
    private val bad = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    suspend fun of(url: String): Clip? = withContext(Dispatchers.IO) {
        val name = MessageDigest.getInstance("SHA-1").digest(url.substringBefore('?').toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        if (name in bad) null else kept(name) ?: reading.withLock {
            kept(name) ?: try { save(url, name); kept(name) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }

    private fun kept(name: String): Clip? {
        val f = File(dir, "$name.mp4").takeIf { it.exists() } ?: return null
        val (w, h, r) = runCatching { File(dir, "$name.txt").readText().split(' ').map { it.toFloat() } }.getOrNull()?.takeIf { it.size == 3 } ?: return null
        f.setLastModified(System.currentTimeMillis())
        return Clip(f, w.toInt(), h.toInt(), r)
    }

    private suspend fun save(url: String, name: String) {
        val v = Hls.pick(Hls.versions(text(url), url), MAX_WIDTH) ?: return
        val parts = Hls.parts(text(v.url), v.url) ?: return
        dir.mkdirs()
        val part = File(dir, "$name.part")
        val job = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
        try {
            part.outputStream().use { out ->
                for (p in parts) {
                    val r = Request.Builder().url(p.url).apply { if (p.length > 0) header("Range", "bytes=${p.from}-${p.from + p.length - 1}") }.build()
                    client.newCall(r).execute().use { a ->
                        // (A server that gives it all when asked for a part: it would be put together wrong.)
                        if (!a.isSuccessful || (p.length > 0 && a.code != 206)) error("HTTP ${a.code}")
                        // (Leaving the artist stops it at once: the next one does not wait for it.)
                        val from = a.body!!.byteStream(); val some = ByteArray(64 * 1024)
                        while (true) { job?.ensureActive(); val n = from.read(some); if (n < 0) break; out.write(some, 0, n) }
                    }
                }
            }
            File(dir, "$name.txt").writeText("${v.width} ${v.height} ${v.fps}")
            // (One left without its data: Windows does not rename over it.)
            File(dir, "$name.mp4").delete()
            if (!part.renameTo(File(dir, "$name.mp4"))) error("sin guardar")
        } finally { part.delete() }
        trim()
    }

    private fun text(url: String): String = client.newCall(Request.Builder().url(url).build()).execute().use { r -> if (!r.isSuccessful) error("HTTP ${r.code}"); r.body!!.string() }

    private fun trim() {
        var left = LIMIT
        dir.listFiles { f -> f.name.endsWith(".mp4") }.orEmpty().sortedByDescending { it.lastModified() }.forEach { left -= it.length(); if (left < 0) { it.delete(); File(dir, it.nameWithoutExtension + ".txt").delete() } }
    }

    /** A clip that cannot be shown: the still picture stays. */
    fun drop(c: Clip) { bad += c.file.nameWithoutExtension; c.file.delete() }

    private companion object { const val MAX_WIDTH = 1920; const val LIMIT = 500L * 1024 * 1024 }
}

/** The little of HLS that Apple's silent loops use: their versions, and the pieces of one. */
internal object Hls {
    class Version(val url: String, val width: Int, val height: Int, val rate: Long, val fps: Float, val codecs: String)
    /** [length] 0: the whole address. */
    class Part(val url: String, val from: Long, val length: Long)

    private val ATTRIBUTE = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")
    private fun attributes(line: String) = ATTRIBUTE.findAll(line.substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].trim('"') }

    fun versions(list: String, base: String): List<Version> {
        val lines = list.lines().map { it.trim() }
        return lines.mapIndexedNotNull { i, l ->
            if (!l.startsWith("#EXT-X-STREAM-INF:")) return@mapIndexedNotNull null
            val at = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@mapIndexedNotNull null
            val a = attributes(l)
            val (w, h) = a["RESOLUTION"]?.split('x')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 } ?: return@mapIndexedNotNull null
            Version(base.toHttpUrl().resolve(at).toString(), w, h, a["BANDWIDTH"]?.toLongOrNull() ?: 0, a["FRAME-RATE"]?.toFloatOrNull()?.takeIf { it in 5f..60f } ?: 25f, a["CODECS"].orEmpty())
        }
    }

    /** The biggest up to [maxWidth]; H.264 before the rest, the lightest to read. */
    fun pick(all: List<Version>, maxWidth: Int): Version? {
        val easy = all.filter { it.codecs.startsWith("avc") }.ifEmpty { all }
        return easy.filter { it.width <= maxWidth }.maxWithOrNull(compareBy({ it.width }, { it.rate })) ?: easy.minByOrNull { it.width }
    }

    /** What to read, in order, pieces that follow one another in one go. Null: closed with a key. */
    fun parts(list: String, base: String): List<Part>? {
        val out = ArrayList<Part>()
        val ends = HashMap<String, Long>()
        var range: String? = null
        fun add(at: String, r: String?) {
            val url = base.toHttpUrl().resolve(at).toString()
            if (r == null) { out += Part(url, 0, 0); return }
            val length = r.substringBefore('@').toLong()
            val from = r.substringAfter('@', "").toLongOrNull() ?: ends[url] ?: 0L
            ends[url] = from + length
            val last = out.lastOrNull()
            if (last != null && last.url == url && last.length > 0 && last.from + last.length == from) out[out.size - 1] = Part(url, last.from, last.length + length) else out += Part(url, from, length)
        }
        for (l in list.lines().map { it.trim() }) when {
            l.startsWith("#EXT-X-KEY:") -> if (attributes(l)["METHOD"] != "NONE") return null
            l.startsWith("#EXT-X-MAP:") -> attributes(l).let { a -> add(a["URI"] ?: return null, a["BYTERANGE"]) }
            l.startsWith("#EXT-X-BYTERANGE:") -> range = l.substringAfter(':')
            l.isNotEmpty() && !l.startsWith("#") -> { add(l, range); range = null }
        }
        return out.ifEmpty { null }
    }
}
