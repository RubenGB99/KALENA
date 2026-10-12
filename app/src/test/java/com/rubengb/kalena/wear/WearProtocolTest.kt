package com.rubengb.kalena.wear

import com.rubengb.kalena.player.SleepTimer
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearKind
import com.rubengb.kalena.wearlink.WearPlaylist
import com.rubengb.kalena.wearlink.WearResponse
import com.rubengb.kalena.wearlink.WearSearchResults
import com.rubengb.kalena.wearlink.WearState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** 2.18.0: what the phone and the watch say to each other, and the sleep timer's minutes. */
class WearProtocolTest {

    @Test
    fun answersTravelWhole() {
        val response = WearResponse(
            playlists = listOf(WearPlaylist("p1", "ClassicFest")),
            results = WearSearchResults("inna", songs = listOf(WearItem(WearKind.SONG, "s1", "Morenito", "Inna"))),
            state = WearState(songId = "s1", title = "Morenito", isPlaying = true, repeat = 2, sleepMinutesLeft = 30, artKey = "a:t"),
        )
        val text = WearJson.encodeToString(WearResponse.serializer(), response)
        assertEquals(response, WearJson.decodeFromString(WearResponse.serializer(), text))
    }

    @Test
    fun anOlderWatchUnderstandsANewerPhone() {
        // Fields the watch does not know yet are ignored, not an error.
        val r = WearJson.decodeFromString(WearResponse.serializer(), """{"state":{"title":"X","somethingNew":1},"other":true}""")
        assertEquals("X", r.state?.title)
        assertNull(r.error)
        assertFalse(r.state!!.isPlaying)
    }

    @Test
    fun timerMinutesRoundUp() {
        val now = 1_000_000L
        assertEquals(30, SleepTimer.State(endsAt = now + 30 * 60_000L).minutesLeft(now))
        assertEquals(1, SleepTimer.State(endsAt = now + 10_000L).minutesLeft(now))
        assertEquals(0, SleepTimer.State(endsAt = now - 5_000L).minutesLeft(now))
        assertNull(SleepTimer.State(endOfSong = true).minutesLeft(now))
    }
}
