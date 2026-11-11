package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.rubengb.kalena.data.lyrics.LyricsUpgrade.Status
import org.junit.Assert.assertEquals
import org.junit.Test

/** «Mejorar todas las letras» in Ajustes → Letras: the button, its progress, paused, and gone at the end. */
class LyricsUpgradeShots : com.rubengb.kalena.ui.material.MaterialShots() {
    private fun show(status: Status) = setMaterial(0xFF26A69A.toInt()) {
        val nav = androidx.navigation.compose.rememberNavController()
        val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
        androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                LyricsUpgradeGroup(status) { null }
            }
        }
    }

    @Test fun theButton() {
        show(Status())
        compose.onNodeWithText("Mejorar todas las letras").assertIsDisplayed()
        shot("lyrics_upgrade_button")
    }

    @Test fun itsProgress() {
        show(Status(started = true, total = 3_412, done = 1_234, saved = 812))
        compose.onNodeWithText("1.234 de 3.412 canciones · 812 mejoradas", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Pausar").assertIsDisplayed()
        shot("lyrics_upgrade_running")
    }

    @Test fun paused() {
        show(Status(started = true, paused = true, total = 3_412, done = 1_234, saved = 812))
        compose.onNodeWithText("Continuar").assertIsDisplayed()
        shot("lyrics_upgrade_paused")
    }

    @Test fun goneWhenEverySongIsDone() {
        show(Status(started = true, total = 3_412, done = 3_412, saved = 2_010, finishedAt = 1L))
        assertEquals(0, compose.onAllNodesWithText("Mejora", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Toda la biblioteca").fetchSemanticsNodes().size)
    }

    @Test fun theOnesThatCouldNotBeReviewed() {
        show(Status(started = true, total = 153, done = 153, saved = 51, finishedAt = 1L, gaveUp = 2, gaveUpIds = listOf("a", "b")))
        compose.onNodeWithText("2 canciones").assertIsDisplayed()
        shot("lyrics_upgrade_review_row")
    }

    @Test fun theirPage() {
        setMaterial(0xFF26A69A.toInt()) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) {
                LyricsReviewPage(androidx.compose.foundation.layout.PaddingValues(), shown = listOf(song("Te Felicito", "Shakira"), song("LA GRACIOSA", "Quevedo")))
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Te Felicito").assertIsDisplayed()
        compose.onNodeWithText("Intentar otra vez").assertExists()
        shot("lyrics_review_page")
    }
}
