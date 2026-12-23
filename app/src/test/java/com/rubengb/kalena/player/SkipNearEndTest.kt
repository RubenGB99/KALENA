package com.rubengb.kalena.player

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.scrobble.PlayEvent
import com.rubengb.kalena.player.scrobble.ScrobbleSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 3.10.0 (Rubén, 22-dic: «que al escuchar la canción al 90 %-100 % cuente como reproducción»): a
 * song skipped near its end is reported where it was left, not at the next song's position (0),
 * so it counts.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(application = android.app.Application::class)
class SkipNearEndTest {
    private fun song(id: String) = Song(id, "Canción $id", emptyList(), null, null, null, 200_000, null, null, null, null, false, 0, null, null, null, null)

    private fun item(id: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setExtras(Bundle().apply {
            putString(MediaItems.EXTRA_SONG, kotlinx.serialization.json.Json.encodeToString(Song.serializer(), song(id)))
        }).build()
    ).build()

    private var position = 0L
    private var currentItem: MediaItem? = null

    /** Only what [PlaybackReporter] reads from the player. */
    private val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, m, _ ->
        when (m.name) {
            "getCurrentPosition" -> position
            "getCurrentMediaItem" -> currentItem
            "isPlaying" -> false
            "getRepeatMode" -> Player.REPEAT_MODE_OFF
            "getShuffleModeEnabled" -> false
            "getCurrentTimeline" -> Timeline.EMPTY
            "getCurrentMediaItemIndex" -> 0
            else -> when (m.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                Float::class.javaPrimitiveType -> 0f
                else -> null
            }
        }
    } as Player

    private fun at(item: MediaItem, ms: Long) = Player.PositionInfo(null, 0, item, null, 0, ms, ms, -1, -1)

    @Test
    fun aSongSkippedAtNinetyFivePercentIsLeftThere() {
        val stops = CopyOnWriteArrayList<Pair<PlayEvent, Boolean>>()
        val sink = object : ScrobbleSink {
            override suspend fun onStop(event: PlayEvent, completed: Boolean) { stops += event to completed }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val a = item("a"); val b = item("b")
        currentItem = a
        val reporter = PlaybackReporter(player, scope, scope, listOf(sink))
        reporter.start()
        // «Siguiente» at 190 s of 200: the player is already on b (position 0) when it says so.
        currentItem = b; position = 0
        reporter.onPositionDiscontinuity(at(a, 190_000), at(b, 0), Player.DISCONTINUITY_REASON_SEEK)
        reporter.onMediaItemTransition(b, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        repeat(50) { if (stops.isEmpty()) Thread.sleep(20) }
        assertEquals(1, stops.size)
        assertEquals("a", stops[0].first.song.id)
        assertEquals(190_000L, stops[0].first.positionMs)
        assertEquals(false, stops[0].second)
        // 190 of 200 s is 95 %: a listen.
        assertEquals(true, com.rubengb.kalena.data.recap.ListeningLog.counts(stops[0].first.positionMs, 200_000))
    }

    /** 3.12.5: the queue ends and the same song is played again: a second listen, reported again. */
    @Test
    fun aSongPlayedAgainAfterTheQueueEndedIsReportedAgain() {
        val starts = CopyOnWriteArrayList<String>(); val stops = CopyOnWriteArrayList<String>()
        val sink = object : ScrobbleSink {
            override suspend fun onStart(event: PlayEvent) { starts += event.song.id }
            override suspend fun onStop(event: PlayEvent, completed: Boolean) { stops += event.song.id }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val a = item("a"); currentItem = a
        val reporter = PlaybackReporter(player, scope, scope, listOf(sink))
        reporter.start()
        reporter.onIsPlayingChanged(true) // Playing at first: only one start.
        position = 200_000
        reporter.onPlaybackStateChanged(Player.STATE_ENDED)
        reporter.onIsPlayingChanged(false)
        position = 0
        reporter.onPositionDiscontinuity(at(a, 200_000), at(a, 0), Player.DISCONTINUITY_REASON_SEEK)
        reporter.onIsPlayingChanged(true)
        position = 200_000
        reporter.onPlaybackStateChanged(Player.STATE_ENDED)
        repeat(50) { if (stops.size < 2) Thread.sleep(20) }
        reporter.stop()
        assertEquals(listOf("a", "a"), starts.toList())
        assertEquals(listOf("a", "a"), stops.toList())
    }

    /** Going back a little once the queue has ended is not another listen. */
    @Test
    fun goingBackALittleAfterTheEndIsNotAnotherListen() {
        val starts = CopyOnWriteArrayList<String>()
        val sink = object : ScrobbleSink { override suspend fun onStart(event: PlayEvent) { starts += event.song.id } }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        currentItem = item("a")
        val reporter = PlaybackReporter(player, scope, scope, listOf(sink))
        reporter.start()
        position = 200_000
        reporter.onPlaybackStateChanged(Player.STATE_ENDED)
        position = 180_000
        reporter.onIsPlayingChanged(true)
        Thread.sleep(100)
        reporter.stop()
        assertEquals(listOf("a"), starts.toList())
    }
}
