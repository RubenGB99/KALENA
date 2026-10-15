package com.rubengb.kalena.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollaborationsTest {
    private val delimiters = Collaborations.delimiters(null)

    @Test
    fun theCommaIsAddedToJellyfinsOwnDelimiters() {
        assertEquals(listOf("/", "|", ";", "\\", ","), delimiters)
        assertEquals(listOf(";", ","), Collaborations.delimiters(listOf(";", ",")))
        // Jellyfin only takes single characters.
        assertEquals(listOf("&", ","), Collaborations.delimiters(listOf("&", " feat. ")))
    }

    @Test
    fun aCollaborationBecomesOneArtistPerName() {
        assertEquals(listOf("KAROL G", "Judeline", "rusowsky"), Collaborations.split("KAROL G, Judeline, rusowsky", delimiters, emptyList()))
        assertEquals(listOf("Bad Bunny", "Jhay Cortez"), Collaborations.split("Bad Bunny; Jhay Cortez", delimiters, emptyList()))
        assertEquals(listOf("Rosalía"), Collaborations.split("Rosalía", delimiters, emptyList()))
    }

    @Test
    fun aNameInTheWhitelistStaysWholeAndGoesFirst() {
        val whitelist = listOf("Tyler, The Creator")
        assertEquals(listOf("Tyler, The Creator"), Collaborations.split("Tyler, The Creator", delimiters, whitelist))
        assertEquals(listOf("Tyler, The Creator", "Kali Uchis"), Collaborations.split("Kali Uchis, Tyler, The Creator", delimiters, whitelist))
        assertEquals(listOf("AC/DC"), Collaborations.split("ac/dc", delimiters, listOf("AC/DC")))
    }

    @Test
    fun repeatedNamesCountOnce() {
        assertEquals(listOf("Aitana", "Sebastián Yatra"), Collaborations.split("Aitana, Sebastián Yatra, aitana", delimiters, emptyList()))
    }

    @Test
    fun wellKnownNamesWithACommaAreOfferedWhole() {
        assertTrue(Collaborations.knownSingle("tyler, the creator"))
        assertTrue(Collaborations.knownSingle("Earth, Wind & Fire"))
        assertFalse(Collaborations.knownSingle("KAROL G, Judeline, rusowsky"))
        assertTrue(Collaborations.hasDelimiter("KAROL G, Judeline", delimiters))
        assertFalse(Collaborations.hasDelimiter("Simon & Garfunkel", delimiters))
    }
}

class WhitelistTest {
    @Test
    fun untickingANameTakesItOutOfTheWhitelist() {
        val ready = CollaborationSplitter.State.Ready(
            listOf(CollaborationSplitter.Candidate("1", "Tyler, The Creator", true), CollaborationSplitter.Candidate("2", "Ana, Luis", true)),
            Collaborations.delimiters(null),
            listOf("Ana, Luis", "Simon/Garfunkel"),
        )
        assertEquals(listOf("Simon/Garfunkel", "Tyler, The Creator"), ready.whitelistWith(setOf("Tyler, The Creator")))
        assertEquals(listOf("Ana, Luis", "Simon/Garfunkel", "Tyler, The Creator"), ready.whitelistWith(setOf("Tyler, The Creator", "Ana, Luis")))
    }
}
