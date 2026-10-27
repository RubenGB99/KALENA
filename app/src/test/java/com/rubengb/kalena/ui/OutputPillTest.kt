package com.rubengb.kalena.ui

import com.rubengb.kalena.player.audio.OutputKind
import com.rubengb.kalena.ui.player.outputShowsName
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Inmersivo's output pill (reform of 27-oct, §6): when the device's name shows beside the icon. */
class OutputPillTest {
    @Test
    fun speakerOnlyTheIcon() {
        assertFalse(outputShowsName(OutputKind.SPEAKER, remote = false))
        assertFalse(outputShowsName(null, remote = false))
    }

    @Test
    fun connectedDevicesShowTheirName() {
        for (kind in listOf(OutputKind.BLUETOOTH, OutputKind.WIRED, OutputKind.USB)) {
            assertTrue(kind.name, outputShowsName(kind, remote = false))
        }
    }

    @Test
    fun otherOutputsOnlyTheIcon() {
        for (kind in listOf(OutputKind.HDMI, OutputKind.CAST, OutputKind.OTHER)) {
            assertFalse(kind.name, outputShowsName(kind, remote = false))
        }
    }

    @Test
    fun playingElsewhereAlwaysShowsTheName() {
        for (kind in listOf(null) + OutputKind.entries) {
            assertTrue(outputShowsName(kind, remote = true))
        }
    }
}
