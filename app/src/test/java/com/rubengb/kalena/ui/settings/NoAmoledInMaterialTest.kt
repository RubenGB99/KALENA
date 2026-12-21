package com.rubengb.kalena.ui.settings

import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.PlayerStyle
import com.rubengb.kalena.data.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 3.8.17 (Rubén, 21-dic: «el modo amoled quítalo»): Material has no «Negro (AMOLED)»; Galaxy keeps it. */
class NoAmoledInMaterialTest {
    @Test fun savedBlackReadsAsDarkInMaterial() {
        val material = AppSettings().copy(playerStyle = PlayerStyle.IMMERSIVE, theme = ThemeMode.BLACK)
        assertEquals(ThemeMode.DARK, material.shownTheme())
        assertEquals(ThemeMode.LIGHT, material.copy(theme = ThemeMode.LIGHT).shownTheme())
        val other = PlayerStyle.entries.first { it != PlayerStyle.IMMERSIVE }
        assertEquals(ThemeMode.BLACK, material.copy(playerStyle = other).shownTheme())
        // Coche keeps its black (not Material's look; the review of 21-dic).
        assertEquals(ThemeMode.BLACK, material.shownTheme(car = true))
    }
}
