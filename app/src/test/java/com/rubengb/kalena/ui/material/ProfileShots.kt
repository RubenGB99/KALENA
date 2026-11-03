package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.YearMonth

/** Perfil and «Tu mes en Kalena» in style Material. */
class ProfileShots : MaterialShots() {
    private fun seed() = runBlocking {
        val now = YearMonth.now()
        val base = now.atDay(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        listOf("Shameless" to "Camila Cabello", "Believer" to "Imagine Dragons", "SUPERESTRELLA" to "Aitana", "Shameless" to "Camila Cabello", "Night Changes" to "One Direction").forEachIndexed { i, (t, a) ->
            repeat(6 - i) { k -> container.listeningLog.record(ListeningLog.Play(base + (i * 3 + k) * 86_400_000L / 2, "id-$t", t, listOf(a), album = "A-$a", albumId = "al-$a", ms = 200_000, dur = 200_000)) }
        }
    }

    @Test fun profile() {
        assumeTrue(System.getProperty("shots") != null)
        seed()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { MaterialProfileScreen(androidx.compose.foundation.layout.PaddingValues()) {} }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("profile")
    }

    @Test fun story() {
        assumeTrue(System.getProperty("shots") != null)
        seed()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) { MaterialMonthStory(YearMonth.now()) {} }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("story_0")
        for (k in 1..6) { compose.mainClock.advanceTimeBy(STORY_MS.toLong() + 200); repeat(5) { compose.mainClock.advanceTimeBy(100) }; shot("story_$k") }
    }
}
