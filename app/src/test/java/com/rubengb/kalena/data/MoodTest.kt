package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.Mood
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoodTest {
    @Test
    fun aPopSongIsNotForRelaxEvenIfItIsAlsoAcoustic() {
        assertFalse(Mood.CHILL.fits(listOf("Pop")))
        assertFalse(Mood.CHILL.fits(listOf("Pop", "Acoustic")))
        assertFalse(Mood.CHILL.fits(listOf("Pop Rock", "Chill")))
        assertTrue(Mood.CHILL.fits(listOf("Acoustic")))
        assertTrue(Mood.CHILL.fits(listOf("Lo-Fi", "Ambient")))
    }

    @Test
    fun wordsMatchWhole() {
        assertTrue(Mood.ENERGY.matches("Hip-Hop/Rap"))
        assertTrue(Mood.ROMANTIC.matches("R&B"))
        // A word inside another one is not it.
        assertFalse(Mood.ENERGY.matches("Trapeze"))
        assertFalse(Mood.ENERGY.matches("Hardware"))
        assertFalse(Mood.PARTY.matches("Popular"))
    }

    @Test
    fun aPopBalladIsStillRomanticButNotADanceSong() {
        assertTrue(Mood.ROMANTIC.fits(listOf("Pop", "Balada")))
        assertFalse(Mood.ROMANTIC.fits(listOf("Reggaeton", "Romantic")))
        assertFalse(Mood.MELANCHOLY.fits(listOf("Folk", "Rock")))
    }
}
