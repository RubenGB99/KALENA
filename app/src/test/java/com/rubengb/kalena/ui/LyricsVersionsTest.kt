package com.rubengb.kalena.ui

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.ui.player.levelName
import com.rubengb.kalena.ui.player.providerName
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsVersionsTest {
    private fun from(source: String) = LrcParser.parse("[00:01.00]Hola", source)!!

    @Test
    fun eachVersionSaysWhereItComesFrom() {
        assertEquals("Apple Music", providerName(from("Apple Music · LyricsPlus")))
        assertEquals("Apple Music (otra copia)", providerName(from("Apple Music · PaxSenix")))
        assertEquals("Comunidad AMLL (por sílabas)", providerName(from("AMLL TTML DB")))
        assertEquals("QQ Music", providerName(from("QQ Music · LyricsPlus")))
        assertEquals("KuGou", providerName(from("KuGou")))
        assertEquals("La guardada en Jellyfin", providerName(from("Jellyfin")))
        assertEquals("Por líneas", levelName(from("LRCLIB")))
    }
}
