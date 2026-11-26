package com.rubengb.kalena.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.6.8: Android's own audio decoders go first (the S26 Ultra's saturated FLAC). */
class GoogleDecoderTest {
    @Test fun androidsOwnDecodersAreRecognised() {
        assertTrue(isGoogleDecoder("c2.android.flac.decoder"))
        assertTrue(isGoogleDecoder("OMX.google.flac.decoder"))
        assertFalse(isGoogleDecoder("c2.sec.flac.decoder"))
        assertFalse(isGoogleDecoder("c2.qti.flac.sw.decoder"))
    }
}
