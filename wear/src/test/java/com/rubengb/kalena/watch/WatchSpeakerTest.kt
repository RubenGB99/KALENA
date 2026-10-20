package com.rubengb.kalena.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WatchSpeakerTest {
    @Test
    fun theStreamAsksJellyfinForLightAacWithoutTheSessionInIt() {
        val url = WatchSpeaker.streamUrl("http://192.168.1.10:8096/", "abc", "id con espacios", "s1")
        assertEquals(
            "http://192.168.1.10:8096/Audio/abc/master.m3u8?mediaSourceId=abc&audioCodec=aac&audioBitRate=160000&maxAudioChannels=2" +
                "&transcodingMaxAudioChannels=2&segmentContainer=ts&playSessionId=s1&deviceId=id+con+espacios",
            url,
        )
        // The session travels in the request's header, never in the address.
        assertFalse(url.contains("api_key", ignoreCase = true))
        assertFalse(url.contains("token", ignoreCase = true))
    }
}
