package com.rubengb.kalena.desktop

import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.player.Engine
import com.rubengb.kalena.desktop.player.Player
import com.rubengb.kalena.desktop.player.Repeat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The queue of Kalena for Windows: what follows, shuffle, repeat, moving songs. */
class PlayerTest {
    private val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
    private val engine = Recorder()
    private val player = Player(engine, scope, urlOf = { "u:${it.id}" })
    private val songs = (1..5).map { Song("s$it", "Canción $it", listOf("A"), "Álbum", "al", 180_000, it, 1, null, false, 2025) }

    @After
    fun end() = scope.cancel()

    @Test
    fun theNextSongWaitsBehindTheCurrentOne() {
        player.play(songs, 1)
        assertEquals(listOf("u:s2", "u:s3"), engine.playlist)
        // The engine moves on by itself: the queue follows, and the one after is put behind.
        engine.listener(Engine.Event.PlaylistPos(1))
        assertEquals("s3", player.state.value.current?.id)
        assertEquals(listOf("u:s3", "u:s4"), engine.playlist)
    }

    @Test
    fun theLastSongEndsTheQueueUnlessRepeating() {
        player.play(songs, 4)
        assertEquals(listOf("u:s5"), engine.playlist)
        player.cycleRepeat()
        assertEquals(Repeat.ALL, player.state.value.repeat)
        assertEquals(listOf("u:s5", "u:s1"), engine.playlist)
        player.cycleRepeat()
        assertEquals(listOf("u:s5", "u:s5"), engine.playlist)
    }

    @Test
    fun shuffleKeepsTheSongPlayingAndGoesBackToTheOrder() {
        player.play(songs, 2)
        player.toggleShuffle()
        val s = player.state.value
        assertEquals("s3", s.current?.id)
        assertEquals(0, s.index)
        assertEquals(songs.map { it.id }.toSet(), s.queue.map { it.id }.toSet())
        player.toggleShuffle()
        assertEquals(songs, player.state.value.queue)
        assertEquals(2, player.state.value.index)
    }

    @Test
    fun previousRestartsASongAlreadyGoing() {
        player.play(songs, 2)
        engine.listener(Engine.Event.Time(10.0))
        player.previous()
        assertEquals("s3", player.state.value.current?.id)
        assertEquals(0.0, engine.lastSeek, 0.01)
        player.previous()
        assertEquals("s2", player.state.value.current?.id)
    }

    @Test
    fun movingASongChangesWhatFollows() {
        player.play(songs, 0)
        player.move(4, 1)
        assertEquals(listOf("s1", "s5", "s2", "s3", "s4"), player.state.value.queue.map { it.id })
        assertEquals("u:s5", engine.playlist.last())
    }

    @Test
    fun theEndOfTheQueueStops() {
        player.play(songs, 4)
        engine.listener(Engine.Event.Idle(true))
        assertFalse(player.state.value.playing)
        // Play starts the last one again (mpv has nothing open: taking the pause off did nothing).
        engine.playlist.clear()
        player.togglePause()
        assertTrue(player.state.value.playing)
        assertEquals(listOf("u:s5"), engine.playlist)
    }

    /** The queue changed at the very moment the next one started: what is shown is what sounds. */
    @Test
    fun whatSoundsIsWhatIsShown() {
        player.play(songs, 0)
        engine.now = "u:s2"
        player.playNext(listOf(songs[4]))
        engine.listener(Engine.Event.PlaylistPos(1))
        assertEquals("s2", player.state.value.current?.id)
    }

    @Test
    fun onlySafeServers() {
        assertTrue(Jellyfin.allowed(Jellyfin.normalizeServer("jellyfin.casa.com")!!))
        assertEquals("https", Jellyfin.normalizeServer("jellyfin.casa.com")!!.scheme)
        assertTrue(Jellyfin.allowed(Jellyfin.normalizeServer("http://192.168.1.20:8096")!!))
        assertFalse(Jellyfin.allowed(Jellyfin.normalizeServer("http://jellyfin.casa.com")!!))
        assertNull(Jellyfin.normalizeServer(" "))
    }

    @Test
    fun theTokenNeverGoesInTheSongsAddress() {
        val j = Jellyfin("dev", "Equipo", "1.0.0")
        j.session = com.rubengb.kalena.desktop.data.Session("https://j.example", "u", "R", "secreto")
        assertFalse("secreto" in j.streamUrl("s1"))
        assertTrue(j.streamHeaders().single().contains("Token=\"secreto\""))
    }

    /** Windows list 3, point 9: stations, without Jellyfin's header, nothing waiting behind, never skipped. */
    @Test
    fun radioStationsPlayAlone() {
        val stations = (1..3).map { com.rubengb.kalena.desktop.data.Radio.song(com.rubengb.kalena.desktop.data.RadioStation("u$it", "Emisora $it", "https://r$it")) }
        player.play(stations, 1)
        assertEquals(listOf("u:radio:u2"), engine.playlist)
        assertEquals(listOf("u:radio:u2"), engine.outside)
        // «Anterior»: the station before, never «the start» of a live one.
        engine.listener(Engine.Event.Time(30.0))
        player.previous()
        assertEquals("radio:u1", player.state.value.current?.id)
        assertEquals(-1.0, engine.lastSeek, 0.0)
        // What the station says is on.
        engine.listener(Engine.Event.LiveTitle("Aitana - Mon Amour"))
        assertEquals("Aitana - Mon Amour", player.state.value.liveTitle)
        assertEquals("Mon Amour", com.rubengb.kalena.desktop.data.Radio.shown(player.state.value.current!!, player.state.value.liveTitle).title)
        // It fails: it stays on it (tries again by itself), never the next one.
        engine.listener(Engine.Event.Failed("x"))
        assertEquals("radio:u1", player.state.value.current?.id)
    }

    /** Review of Windows 1.4.0: a station's button is Stop; playing again opens it live, never a cut to retry. */
    @Test
    fun aStationStopsAndComesBackLive() {
        val stations = (1..2).map { com.rubengb.kalena.desktop.data.Radio.song(com.rubengb.kalena.desktop.data.RadioStation("u$it", "Emisora $it", "https://r$it")) }
        player.play(stations, 0)
        player.togglePause()
        assertEquals(false, player.state.value.playing)
        assertEquals(emptyList<String>(), engine.playlist)
        // mpv says it is idle after stopping: it is not taken for a cut.
        engine.listener(Engine.Event.Idle(true))
        assertEquals(null, player.state.value.error)
        player.togglePause()
        assertEquals(true, player.state.value.playing)
        assertEquals(listOf("u:radio:u1"), engine.playlist)
    }

    private class Recorder : Engine {
        override var listener: (Engine.Event) -> Unit = {}
        val playlist = mutableListOf<String>()
        var lastSeek = -1.0
        var now: String? = null
        override fun path() = now
        val outside = mutableListOf<String>()
        override fun load(url: String, replace: Boolean) {
            if (replace) playlist.clear()
            playlist += url
        }
        override fun loadOutside(url: String) {
            outside += url
            load(url, replace = true)
        }
        override fun removeFromPlaylist(index: Int) { playlist.removeAt(index) }
        override fun playlistCount() = playlist.size
        override fun setPause(paused: Boolean) {}
        override fun seek(seconds: Double) { lastSeek = seconds }
        override fun setVolume(percent: Int) {}
        override fun setHeaders(headers: List<String>) {}
        override fun stop() { playlist.clear() }
        override fun close() {}
    }
}
