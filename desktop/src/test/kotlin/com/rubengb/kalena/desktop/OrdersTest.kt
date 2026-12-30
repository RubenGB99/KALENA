package com.rubengb.kalena.desktop

import com.rubengb.kalena.desktop.player.Engine
import com.rubengb.kalena.desktop.player.Orders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/** Rubén, 30-dic: «al pulsar con el ratón tiene como retraso de respuesta». The window never waits for mpv. */
class OrdersTest {
    /** An mpv that takes [slow] ms with each order, as with headphones waking up. */
    private class Slow(val slow: Long) : Engine {
        override var listener: (Engine.Event) -> Unit = {}
        val did: MutableList<String> = Collections.synchronizedList(ArrayList())
        private fun say(s: String) { Thread.sleep(slow); did += s }
        override fun load(url: String, replace: Boolean) = say((if (replace) "pone " else "detrás ") + url)
        override fun removeFromPlaylist(index: Int) = say("quita $index")
        override fun playlistCount() = 1
        override fun setPause(paused: Boolean) = say("pausa $paused")
        override fun seek(seconds: Double) = say("va a $seconds")
        override fun setVolume(percent: Int) = say("volumen $percent")
        override fun setHeaders(headers: List<String>) = say("cabecera")
        override fun stop() = say("para")
        override fun close() = say("cierra")
    }

    private fun until(what: () -> Boolean) { val end = System.currentTimeMillis() + 5_000; while (!what() && System.currentTimeMillis() < end) Thread.sleep(5); assertTrue(what()) }

    @Test
    fun whoAsksDoesNotWait() {
        val mpv = Slow(200); val o = Orders(mpv)
        val from = System.nanoTime()
        o.setHeaders(listOf("x")); o.setVolume(50); o.load("a", true); o.setPause(false); o.follow("b", null)
        val took = (System.nanoTime() - from) / 1_000_000
        assertTrue("$took ms", took < 60)
        until { mpv.did.size == 5 }
        assertEquals(listOf("cabecera", "volumen 50", "pone a", "pausa false", "detrás b"), mpv.did)
    }

    /** Next pressed quickly: only the last song is opened; a bar dragged: only where it was left. */
    @Test
    fun onlyTheLastCounts() {
        val mpv = Slow(80); val o = Orders(mpv)
        o.setHeaders(emptyList()); Thread.sleep(20)
        for (s in listOf("1", "2", "3", "4")) { o.load(s, true); o.setPause(false); o.follow("$s+", null) }
        for (v in 1..30) o.setVolume(v)
        until { mpv.did.size == 5 }
        assertEquals(listOf("cabecera", "pone 4", "pausa false", "detrás 4+", "volumen 30"), mpv.did)
        Thread.sleep(200); assertEquals(5, mpv.did.size)
    }

    /** What mpv says of the song left, while the next one is on its way, is not heard. */
    @Test
    fun theSongLeftIsNotHeard() {
        val mpv = Slow(100); val o = Orders(mpv); val heard = Collections.synchronizedList(ArrayList<Engine.Event>())
        o.listener = { heard += it }
        o.load("a", true)
        mpv.listener(Engine.Event.Time(99.0)); mpv.listener(Engine.Event.Idle(true)); mpv.listener(Engine.Event.Next)
        until { mpv.did.size == 1 }; Thread.sleep(20)
        mpv.listener(Engine.Event.Time(0.5))
        assertEquals(listOf(Engine.Event.Next, Engine.Event.Time(0.5)), heard)
        // A bar let go: the second it was at before does not take it back.
        o.seek(60.0); mpv.listener(Engine.Event.Time(0.7)); until { mpv.did.size == 2 }; Thread.sleep(20)
        assertEquals(2, heard.size)
        o.close(); assertEquals("cierra", mpv.did.last())
    }
}
