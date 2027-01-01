package com.rubengb.kalena.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Kalena's widget in WindLion (Jorge, 1-ene, approved mock-up `docs/bocetos/widget-windlion.html`): what Windows'
 * media panel cannot carry goes here, straight to WindLion on this computer: Kalena's style (Galaxy or PC) and the
 * cover's colour, whether the song is a favourite, the line of the lyrics that sounds, the station. WindLion asks
 * back: favourite, open the lyrics, open Kalena, and (1.13.2, Jorge: «los botones no funcionan» through Windows' panel)
 * the player's buttons: toggle, next, previous, seek (ms), shuffle (true/false) and repeat (0 off, 1 one, 2 all).
 *
 * A connection on this computer only (127.0.0.1, a port of the moment), one JSON object per line. The port and a
 * key made now are written to `%LOCALAPPDATA%\Kalena\widget.json`, readable only by this user; a program that does
 * not send that key first is dropped. Nothing of the session (no token, no server address) ever goes through it.
 */
object WidgetLink {
    /** What the widget shows from Kalena (beyond Windows' panel). */
    data class State(
        val galaxy: Boolean,
        /** The cover's colour, as #RRGGBB (null: none yet). */
        val accent: String?,
        val favorite: Boolean,
        val canFavorite: Boolean,
        val lyric: String?,
        val radio: Boolean,
        /**
         * Material (Jorge, 1-ene: «si yo estoy en Material el widget tiene que tener el aspecto del minirreproductor de
         * Material»): the cover's Material colours, as #RRGGBB, by name (surface, primary, onPrimary, onSurface,
         * onSurfaceVariant, track). Empty in Galaxy.
         */
        val scheme: Map<String, String> = emptyMap(),
    )

    interface Orders {
        fun toggle()
        fun favorite()
        fun lyrics()
        fun open()
    }

    @Volatile var orders: Orders? = null
    /** WindLion's widget is listening (so its island is Kalena's floating player). */
    val connected: Boolean get() = clients.isNotEmpty()
    private val sender = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "kalena-widget-send").apply { isDaemon = true } }
    private val clients = CopyOnWriteArrayList<Socket>()
    @Volatile private var last: String? = null
    private var server: ServerSocket? = null
    private val json = Json { ignoreUnknownKeys = true }

    /** Opens the door for WindLion (once; nothing happens off Windows or if it cannot). */
    fun start() {
        if (server != null || !System.getProperty("os.name").orEmpty().startsWith("Windows")) return
        runCatching {
            val s = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
            val key = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val dir = File(System.getenv("LOCALAPPDATA") ?: return, "Kalena").apply { mkdirs() }
            val file = File(dir, "widget.json")
            // Written whole (a temporary file moved over it), never half.
            val tmp = File(dir, "widget.json.tmp")
            tmp.writeText(buildJsonObject { put("port", s.localPort); put("key", key); put("pid", ProcessHandle.current().pid()) }.toString())
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            file.deleteOnExit()
            server = s
            Thread({ accept(s, key) }, "kalena-widget-link").apply { isDaemon = true }.start()
        }
    }

    /** What the widget should show now; sent only when it changed. */
    fun show(state: State) {
        val line = buildJsonObject {
            put("style", if (state.galaxy) "galaxy" else "pc")
            state.accent?.let { put("accent", it) }
            put("favorite", state.favorite)
            put("canFavorite", state.canFavorite)
            state.lyric?.let { put("lyric", it) }
            put("radio", state.radio)
            if (state.scheme.isNotEmpty()) put("scheme", buildJsonObject { state.scheme.forEach { (k, v) -> put(k, v) } })
        }.toString()
        sender.execute {
            if (line == last) return@execute
            last = line
            clients.forEach { send(it, line) }
        }
    }

    /** Asks the widget to come over the windows now (Kalena's mini player is WindLion's widget; Jorge, 1-ene). */
    fun raise() {
        sender.execute { clients.forEach { send(it, """{"raise":true}""") } }
    }

    private fun accept(s: ServerSocket, key: String) {
        while (!s.isClosed) {
            val c = runCatching { s.accept() }.getOrNull() ?: continue
            Thread({ serve(c, key) }, "kalena-widget-client").apply { isDaemon = true }.start()
        }
    }

    private fun serve(c: Socket, key: String) {
        runCatching {
            val reader = BufferedReader(InputStreamReader(c.getInputStream(), Charsets.UTF_8))
            c.soTimeout = 5_000
            if (reader.readLine()?.trim() != key) { c.close(); return }
            c.soTimeout = 0
            // On the sender's thread: the state it gets first is never older than one sent meanwhile.
            sender.execute { clients += c; last?.let { send(c, it) } }
            while (true) {
                val line = reader.readLine() ?: break
                val msg = runCatching { json.parseToJsonElement(line) as? JsonObject }.getOrNull()
                val order = (msg?.get("cmd") as? kotlinx.serialization.json.JsonPrimitive)?.content
                val arg = (msg?.get("arg") as? kotlinx.serialization.json.JsonPrimitive)?.content
                // The player's buttons straight to Kalena (Jorge, 1-ene: «los botones no funcionan» going through
                // Windows' media panel), with the same orders as that panel.
                val media = WindowsMedia.handler
                when (order) {
                    "toggle" -> java.awt.EventQueue.invokeLater { orders?.toggle() }
                    "next" -> media?.next()
                    "previous" -> media?.previous()
                    "seek" -> arg?.toLongOrNull()?.let { media?.seek(it) }
                    "shuffle" -> arg?.toBooleanStrictOrNull()?.let { media?.shuffle(it) }
                    "repeat" -> arg?.toIntOrNull()?.let { media?.repeat(it) }
                    else -> java.awt.EventQueue.invokeLater {
                        when (order) {
                            "favorite" -> orders?.favorite()
                            "lyrics" -> orders?.lyrics()
                            "open" -> orders?.open()
                        }
                    }
                }
            }
        }
        clients -= c
        runCatching { c.close() }
    }

    private fun send(c: Socket, line: String) {
        runCatching {
            synchronized(c) {
                val w = OutputStreamWriter(c.getOutputStream(), Charsets.UTF_8)
                w.write(line); w.write("\n"); w.flush()
            }
        }.onFailure { clients -= c; runCatching { c.close() } }
    }

}
