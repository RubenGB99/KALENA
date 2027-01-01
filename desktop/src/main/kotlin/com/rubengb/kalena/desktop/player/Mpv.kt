package com.rubengb.kalena.desktop.player

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.net.UnixDomainSocketAddress
import java.util.concurrent.atomic.AtomicInteger

/** What plays the sound: mpv here; a fake one in the tests. */
interface Engine {
    /** Plays [url] now ([replace]) or puts it next in line, ready to follow without a gap. */
    fun load(url: String, replace: Boolean)
    /**
     * Plays [url] now without Jellyfin's header (a radio station, Windows list 3, point 9): the
     * session's token never goes to anyone but Jellyfin.
     */
    fun loadOutside(url: String) = load(url, replace = true)
    /** Plays [url] now from [seconds] in (Kalena Connect: the music brought here at the same second). */
    fun loadAt(url: String, seconds: Double) = load(url, replace = true)
    /**
     * As [load] and [loadAt], with the address of the song's [cover] (Jellyfin's picture, which needs no
     * token): Windows' media panel and anything that reads it (WindLion's island, the lock screen) show it.
     */
    fun load(url: String, replace: Boolean, cover: String?) = load(url, replace)
    fun loadAt(url: String, seconds: Double, cover: String?) = loadAt(url, seconds)
    fun removeFromPlaylist(index: Int)
    /** What waits behind the song that sounds is now [url], and only it (null: nothing). */
    fun follow(url: String?, cover: String?) {
        for (i in playlistCount() - 1 downTo (playlistPos() ?: 0) + 1) removeFromPlaylist(i)
        if (url != null) load(url, replace = false, cover = cover)
    }
    fun playlistCount(): Int
    /** Which one mpv is on now (0 or 1); null when it cannot say. */
    fun playlistPos(): Int? = null
    /** The address of what sounds now; null when it cannot say. */
    fun path(): String? = null
    /** Nothing is open in it; null when it cannot say. */
    fun idle(): Boolean? = null
    fun setPause(paused: Boolean)
    fun seek(seconds: Double)
    fun setVolume(percent: Int)
    fun setHeaders(headers: List<String>)
    /** An mpv option at run time (Ajustes → Sonido: «replaygain», «audio-exclusive»). */
    fun setOption(name: String, value: String) {}
    /** The computer's outputs (speakers, headphones…), as mpv names them; null when it cannot say. */
    fun outputs(): List<Output>? = emptyList()
    data class Output(val name: String, val label: String)
    fun stop()
    fun close()
    /** Changes reported by the engine (time, length, pause, playlist position, idle). */
    var listener: (Event) -> Unit

    sealed interface Event {
        data class Time(val seconds: Double) : Event
        data class Length(val seconds: Double) : Event
        data class Paused(val paused: Boolean) : Event
        data class PlaylistPos(val pos: Int) : Event
        data class Idle(val idle: Boolean) : Event
        data class Failed(val message: String, /** The output could not be opened (not the song). */ val output: Boolean = false) : Event
        /** What a radio station says is on now (ICY «StreamTitle»); null when it says nothing. */
        data class LiveTitle(val text: String?) : Event
        /** Next or previous asked outside Kalena's window (media keys, Windows' media panel). */
        data object Next : Event
        data object Previous : Event
        /** An output came or went (headphones plugged in): the ones there are now. */
        data class Outputs(val list: List<Output>) : Event
    }
}

/**
 * mpv, the player inside Kalena for Windows (it plays FLAC, Hi-Res, ALAC, Opus… as they are),
 * driven through its JSON control channel: a named pipe on Windows, a local socket elsewhere. Two
 * connections: one only for orders (its events are turned off, so each answer is read right
 * after), one only for the changes it reports. It runs with no configuration of its own, no
 * window and no log, so nothing (the song addresses, the session's header) is written anywhere.
 */
class MpvEngine(mpvPath: File, volume: Int, /** mpv tells Windows' media panel (false: Kalena does, [com.rubengb.kalena.desktop.WindowsMedia]). */ mediaPanel: Boolean = true) : Engine {
    private val json = Json { ignoreUnknownKeys = true }
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")
    private val ipc = if (windows) "\\\\.\\pipe\\kalena-mpv-${ProcessHandle.current().pid()}"
    else File(System.getProperty("java.io.tmpdir"), "kalena-mpv-${ProcessHandle.current().pid()}.sock").path
    private var process: Process
    private val orders: Channel
    private val events: Channel
    /** Third connection, only for the covers (Windows): its slow answers never hold the orders. */
    private val extras: Channel?
    private val ids = AtomicInteger(1)
    @Volatile override var listener: (Engine.Event) -> Unit = {}

    init {
        if (!windows) File(ipc).delete()
        val base = listOf(
            mpvPath.path, "--no-config", "--idle=yes", "--no-video", "--audio-display=no", "--no-terminal",
            "--msg-level=all=no", "--input-ipc-server=$ipc", "--gapless-audio=weak", "--prefetch-playlist=yes",
            "--cache=yes", "--demuxer-max-bytes=64MiB", "--volume=$volume", "--keep-open=no",
            // Dolby Atmos and other multichannel songs mixed to two channels (Jorge's note: the
            // computer's headphones and speakers are stereo).
            "--audio-channels=stereo",
        )
        // Windows' media panel (the song with its cover over the volume) and the keyboard's media
        // keys, through mpv's own support of them; an older mpv without it starts without it.
        // (Kalena tells it itself when it can: Jorge, 1-ene, WindLion's island with Kalena's names and controls.)
        val media = if (windows) listOf(if (mediaPanel) "--media-controls=yes" else "--media-controls=no") else emptyList()
        process = start(base + media)
        val first = runCatching { connect() }
        orders = first.getOrElse {
            if (media.isEmpty()) throw it
            process.destroy()
            process = start(base)
            connect()
        }
        events = connect()
        extras = if (windows) runCatching { connect() }.getOrNull() else null
        // The orders' connection only answers; the events' one reports what is observed.
        command("disable_event", "all")
        extras?.let { x -> synchronized(x) { readReply(x, writeOrder(x, listOf(JsonPrimitive("disable_event"), JsonPrimitive("all")), async = false)) } }
        // Next and previous (keys or the media panel) are Kalena's: its queue decides.
        listOf("NEXT", "MEDIA_NEXT", "MBTN_FORWARD").forEach { runCatching { command("keybind", it, "script-message kalena-next") } }
        listOf("PREV", "MEDIA_PREV", "MBTN_BACK").forEach { runCatching { command("keybind", it, "script-message kalena-previous") } }
        listOf("time-pos", "duration", "pause", "playlist-pos", "idle-active", "metadata/by-key/icy-title", "audio-device-list").forEachIndexed { i, p ->
            events.write(buildJsonObject {
                put("command", JsonArray(listOf(JsonPrimitive("observe_property"), JsonPrimitive(i + 1), JsonPrimitive(p))))
            }.toString())
        }
        // However Kalena ends, mpv goes with it (never music from a Kalena that is not there).
        Runtime.getRuntime().addShutdownHook(Thread { process.destroyForcibly() })
        Thread({ readEvents() }, "kalena-mpv-events").apply { isDaemon = true }.start()
    }

    private fun start(args: List<String>): Process =
        ProcessBuilder(args).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()

    override fun load(url: String, replace: Boolean) = load(url, replace, null)

    override fun loadAt(url: String, seconds: Double) = loadAt(url, seconds, null)

    // The cover reaches Windows' media panel as an extra picture track of the song (mpv's panel shows the
    // first one it finds; with --no-video it is never drawn). It is added once the song has started
    // («file-loaded»), asynchronously and from the events' connection, so a slow picture never delays the
    // song nor blocks the orders: songs keep following without a gap. Only on Windows.
    private val covers = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun remember(url: String, cover: String?) {
        if (!windows || cover == null) return
        if (covers.size > 300) covers.clear()
        covers[url] = cover
    }

    override fun load(url: String, replace: Boolean, cover: String?) {
        remember(url, cover)
        command("loadfile", JsonPrimitive(url), JsonPrimitive(if (replace) "replace" else "append"))
    }

    override fun loadAt(url: String, seconds: Double, cover: String?) {
        remember(url, cover)
        command("loadfile", JsonPrimitive(url), JsonPrimitive("replace"), JsonPrimitive(-1), JsonPrimitive("start=${"%.3f".format(java.util.Locale.ROOT, seconds)}"))
    }

    private fun addCover() {
        val x = extras ?: return
        if (covers.isEmpty()) return
        Thread({
            runCatching {
                val path = (request(orders, JsonPrimitive("get_property"), JsonPrimitive("path")) as? JsonPrimitive)?.contentOrNull ?: return@Thread
                val cover = covers[path] ?: return@Thread
                // Order and answer one after the other on its own connection (a pipe does one thing at a time).
                synchronized(x) { readReply(x, writeOrder(x, listOf(JsonPrimitive("video-add"), JsonPrimitive(cover), JsonPrimitive("auto")), async = true)) }
            }
        }, "kalena-mpv-cover").apply { isDaemon = true }.start()
    }

    private fun writeOrder(c: Channel, args: List<JsonElement>, async: Boolean): Int {
        val id = ids.getAndIncrement()
        c.write(buildJsonObject {
            put("command", JsonArray(args))
            put("request_id", id)
            if (async) put("async", true)
        }.toString())
        return id
    }

    private fun readReply(c: Channel, id: Int) {
        while (true) {
            val line = c.readLine() ?: return
            val o = runCatching { json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: continue
            if ((o["request_id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() == id) return
        }
    }

    override fun removeFromPlaylist(index: Int) {
        command("playlist-remove", JsonPrimitive(index))
    }

    override fun playlistCount(): Int =
        (request(orders, JsonPrimitive("get_property"), JsonPrimitive("playlist-count")) as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0

    override fun playlistPos(): Int? =
        (request(orders, JsonPrimitive("get_property"), JsonPrimitive("playlist-pos")) as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    override fun path(): String? = (request(orders, JsonPrimitive("get_property"), JsonPrimitive("path")) as? JsonPrimitive)?.contentOrNull
    override fun idle(): Boolean? = (request(orders, JsonPrimitive("get_property"), JsonPrimitive("idle-active")) as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

    override fun setPause(paused: Boolean) = setProperty("pause", JsonPrimitive(paused))
    override fun seek(seconds: Double) = command("seek", JsonPrimitive(seconds), JsonPrimitive("absolute"))
    override fun setVolume(percent: Int) = setProperty("volume", JsonPrimitive(percent.coerceIn(0, 100)))

    override fun setOption(name: String, value: String) = setProperty(name, JsonPrimitive(value))

    override fun outputs(): List<Engine.Output>? = request(orders, JsonPrimitive("get_property"), JsonPrimitive("audio-device-list"))?.let(::parseOutputs)

    override fun setHeaders(headers: List<String>) {
        // One by one with «append»: a header has commas, which a whole list would split.
        command("change-list", JsonPrimitive("http-header-fields"), JsonPrimitive("clr"), JsonPrimitive(""))
        headers.forEach { command("change-list", JsonPrimitive("http-header-fields"), JsonPrimitive("append"), JsonPrimitive(it)) }
    }

    override fun stop() = command("stop")

    override fun close() {
        runCatching { command("quit") }
        runCatching { orders.close(); events.close(); extras?.close() }
        process.destroy()
    }

    private fun setProperty(name: String, value: JsonElement) = command("set_property", JsonPrimitive(name), value)
    private fun command(vararg args: Any) {
        request(orders, *args.map { if (it is JsonElement) it else JsonPrimitive(it.toString()) }.toTypedArray())
    }

    /** Sends one order and reads its answer (the orders' connection carries nothing else). */
    @Synchronized
    private fun request(c: Channel, vararg args: JsonElement): JsonElement? {
        val id = ids.getAndIncrement()
        c.write(buildJsonObject {
            put("command", JsonArray(args.toList()))
            put("request_id", id)
        }.toString())
        while (true) {
            val line = c.readLine() ?: return null
            val o = runCatching { json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: continue
            if ((o["request_id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() != id) continue
            return o["data"]?.takeIf { it !is JsonNull }
        }
    }

    private fun readEvents() {
        while (true) {
            val line = runCatching { events.readLine() }.getOrNull() ?: break
            val o = runCatching { json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: continue
            val event = (o["event"] as? JsonPrimitive)?.contentOrNull ?: continue
            val e: Engine.Event? = when (event) {
                "property-change" -> if ((o["name"] as? JsonPrimitive)?.contentOrNull == "audio-device-list") (o["data"] as? JsonArray)?.let { Engine.Event.Outputs(parseOutputs(it)) } else {
                    val data = o["data"] as? JsonPrimitive
                    when ((o["name"] as? JsonPrimitive)?.contentOrNull) {
                        "time-pos" -> data?.contentOrNull?.toDoubleOrNull()?.let { Engine.Event.Time(it) }
                        "duration" -> data?.contentOrNull?.toDoubleOrNull()?.let { Engine.Event.Length(it) }
                        "pause" -> data?.contentOrNull?.toBooleanStrictOrNull()?.let { Engine.Event.Paused(it) }
                        "playlist-pos" -> data?.contentOrNull?.toIntOrNull()?.let { Engine.Event.PlaylistPos(it) }
                        "idle-active" -> data?.contentOrNull?.toBooleanStrictOrNull()?.let { Engine.Event.Idle(it) }
                        "metadata/by-key/icy-title" -> Engine.Event.LiveTitle(data?.contentOrNull)
                        else -> null
                    }
                }
                "client-message" -> when ((o["args"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull }) {
                    "kalena-next" -> Engine.Event.Next
                    "kalena-previous" -> Engine.Event.Previous
                    else -> null
                }
                "file-loaded" -> { addCover(); null }
                "end-file" -> if ((o["reason"] as? JsonPrimitive)?.contentOrNull == "error") Engine.Event.Failed("No se ha podido reproducir la canción.", output = (o["file_error"] as? JsonPrimitive)?.contentOrNull?.contains("audio output") == true) else null
                else -> null
            }
            e?.let { runCatching { listener(it) } }
        }
    }

    private fun connect(): Channel {
        val until = System.currentTimeMillis() + 8_000
        var last: Exception? = null
        while (System.currentTimeMillis() < until) {
            if (!process.isAlive) throw IllegalStateException("mpv se ha cerrado al arrancar")
            try {
                return if (windows) PipeChannel(RandomAccessFile(ipc, "rw")) else SocketChannelWrap(SocketChannel.open(UnixDomainSocketAddress.of(ipc)))
            } catch (e: Exception) {
                last = e
                Thread.sleep(50)
            }
        }
        throw IllegalStateException("No se ha podido hablar con mpv", last)
    }

    private interface Channel {
        fun write(line: String)
        fun readLine(): String?
        fun close()
    }

    private class PipeChannel(private val file: RandomAccessFile) : Channel {
        private val reader = BufferedReader(InputStreamReader(object : InputStream() {
            override fun read(): Int = file.read()
            override fun read(b: ByteArray, off: Int, len: Int): Int = file.read(b, off, len)
        }, Charsets.UTF_8))
        override fun write(line: String) = file.write((line + "\n").toByteArray(Charsets.UTF_8))
        override fun readLine(): String? = reader.readLine()
        override fun close() = file.close()
    }

    private class SocketChannelWrap(private val ch: SocketChannel) : Channel {
        private val out: OutputStream = Channels.newOutputStream(ch)
        private val reader = BufferedReader(InputStreamReader(Channels.newInputStream(ch), Charsets.UTF_8))
        override fun write(line: String) { out.write((line + "\n").toByteArray(Charsets.UTF_8)); out.flush() }
        override fun readLine(): String? = reader.readLine()
        override fun close() = ch.close()
    }

    companion object {
        /** mpv's list: its own «auto» goes apart; only Windows' outputs (WASAPI), each once. */
        internal fun parseOutputs(e: JsonElement?): List<Engine.Output> {
            val all = (e as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { o ->
                val name = (o["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                Engine.Output(name, (o["description"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: name)
            }.filter { it.name != "auto" && "/" in it.name }
            return all.filter { it.name.startsWith("wasapi/") }.ifEmpty { all }.distinctBy { it.name }
        }

        /** mpv next to the app (the installer puts it there), or on the PATH while developing. */
        fun find(): File? {
            val resources = System.getProperty("compose.application.resources.dir")?.let(::File)
            val candidates = listOfNotNull(
                resources?.let { File(it, "mpv.exe") },
                resources?.let { File(it, "mpv/mpv.exe") },
                File("resources/windows/mpv.exe"),
            )
            candidates.firstOrNull { it.isFile }?.let { return it }
            val path = System.getenv("PATH").orEmpty().split(File.pathSeparator)
            for (dir in path) {
                listOf("mpv.exe", "mpv").map { File(dir, it) }.firstOrNull { it.isFile && it.canExecute() }?.let { return it }
            }
            return null
        }
    }
}
