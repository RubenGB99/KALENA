package com.rubengb.kalena.desktop

import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.Assert.assertEquals

/**
 * Windows' media panel told by Kalena (Jorge, 1-ene, WindLion's island): on Windows (the installer's machine in
 * GitHub), every piece of Windows it uses answers with the ids and places written in [WindowsMedia]. A wrong id
 * would leave the panel to mpv without saying anything; here it fails.
 */
class WindowsMediaTest {
    @Test
    fun windowsPiecesAnswer() {
        assumeTrue(System.getProperty("os.name").orEmpty().startsWith("Windows"))
        val check = WindowsMedia.selfCheck()
        println("KALENA media panel: $check")
        assertEquals(mapOf("interop" to true, "uri" to true, "streams" to true, "timeline" to true), check)
    }
}
