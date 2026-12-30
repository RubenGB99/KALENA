package com.rubengb.kalena.desktop.player

import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * The orders to [real] (mpv), one after the other on a thread of their own (Rubén, 30-dic: «al pulsar con
 * el ratón tiene como retraso de respuesta o a veces no hace caso»). mpv answers each order when it can —
 * opening a song or the headphones it may take a good while — and until then the window was stopped: no
 * click, no animation. Now who asks goes on at once, and the window says what was asked.
 *
 * What a newer order makes useless is not sent (five times «siguiente» opens only the last song; a bar
 * dragged sends where it is now), and what mpv says of before an order still on its way is not listened to
 * (the second of the song left, a pause already undone).
 */
class Orders(private val real: Engine) : Engine {
    private enum class Kind { SONG, NEXT, PAUSE, SEEK, VOLUME, OTHER }
    private class Order(val kind: Kind, val run: () -> Unit)

    private val lock = Object()
    private val waiting = ArrayDeque<Order>()
    /** Asked and not done yet, of each kind (the one mpv is doing now too). */
    private val asked = IntArray(Kind.entries.size)
    private var closed = false

    @Volatile override var listener: (Engine.Event) -> Unit = {}

    init {
        real.listener = { e -> if (heard(e)) listener(e) }
        Thread(::work, "kalena-orders").apply { isDaemon = true }.start()
    }

    private fun heard(e: Engine.Event): Boolean = synchronized(lock) {
        fun on(vararg k: Kind) = k.any { asked[it.ordinal] > 0 }
        when (e) {
            is Engine.Event.Time -> !on(Kind.SONG, Kind.SEEK)
            is Engine.Event.Paused -> !on(Kind.SONG, Kind.PAUSE)
            Engine.Event.Next, Engine.Event.Previous, is Engine.Event.Outputs -> true
            else -> !on(Kind.SONG)
        }
    }

    private fun work() {
        while (true) {
            val o = synchronized(lock) {
                while (waiting.isEmpty()) { if (closed) return; lock.wait() }
                waiting.removeFirst()
            }
            // (mpv gone: nothing sounds, but the window goes on.)
            runCatching { o.run() }
            synchronized(lock) { asked[o.kind.ordinal]-- }
        }
    }

    private fun ask(kind: Kind, run: () -> Unit) = synchronized(lock) {
        if (closed) return@synchronized
        // What this one leaves without use.
        val useless = when (kind) {
            Kind.SONG -> setOf(Kind.SONG, Kind.NEXT, Kind.PAUSE, Kind.SEEK)
            Kind.OTHER -> emptySet()
            else -> setOf(kind)
        }
        if (useless.isNotEmpty()) waiting.removeAll { o -> (o.kind in useless).also { if (it) asked[o.kind.ordinal]-- } }
        asked[kind.ordinal]++
        waiting.addLast(Order(kind, run))
        lock.notifyAll()
    }

    /** Asked in its turn, waiting for the answer: never from the window's thread. */
    private fun <T> answer(run: () -> T): T {
        val f = CompletableFuture<T>()
        ask(Kind.OTHER) { runCatching(run).onSuccess(f::complete).onFailure(f::completeExceptionally) }
        return f.get(10, TimeUnit.SECONDS)
    }

    override fun load(url: String, replace: Boolean) = load(url, replace, null)
    override fun load(url: String, replace: Boolean, cover: String?) = if (replace) ask(Kind.SONG) { real.load(url, true, cover) } else ask(Kind.NEXT) { real.load(url, false, cover) }
    override fun loadOutside(url: String) = ask(Kind.SONG) { real.loadOutside(url) }
    override fun loadAt(url: String, seconds: Double) = loadAt(url, seconds, null)
    override fun loadAt(url: String, seconds: Double, cover: String?) = ask(Kind.SONG) { real.loadAt(url, seconds, cover) }
    override fun follow(url: String?, cover: String?) = ask(Kind.NEXT) { real.follow(url, cover) }
    override fun stop() = ask(Kind.SONG) { real.stop() }

    override fun setPause(paused: Boolean) = ask(Kind.PAUSE) { real.setPause(paused) }
    override fun seek(seconds: Double) = ask(Kind.SEEK) { real.seek(seconds) }
    override fun setVolume(percent: Int) = ask(Kind.VOLUME) { real.setVolume(percent) }

    override fun removeFromPlaylist(index: Int) = ask(Kind.OTHER) { real.removeFromPlaylist(index) }
    override fun setHeaders(headers: List<String>) = ask(Kind.OTHER) { real.setHeaders(headers) }
    override fun setOption(name: String, value: String) = ask(Kind.OTHER) { real.setOption(name, value) }

    // (Too long without an answer: «it cannot say», and Kalena goes on.)
    override fun playlistCount(): Int = runCatching { answer(real::playlistCount) }.getOrDefault(0)
    override fun playlistPos(): Int? = runCatching { answer(real::playlistPos) }.getOrNull()
    override fun path(): String? = runCatching { answer(real::path) }.getOrNull()
    override fun idle(): Boolean? = runCatching { answer(real::idle) }.getOrNull()
    override fun outputs(): List<Engine.Output>? = runCatching { answer(real::outputs) }.getOrNull()

    /** Kalena closes: what was waiting is no longer worth it, and mpv does not hold it for long. */
    override fun close() {
        val done = CompletableFuture<Unit>()
        synchronized(lock) { waiting.clear(); ask(Kind.OTHER) { try { real.close() } finally { done.complete(Unit) } }; closed = true }
        runCatching { done.get(1_500, TimeUnit.MILLISECONDS) }
    }
}
