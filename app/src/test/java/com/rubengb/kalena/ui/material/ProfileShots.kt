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
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

/** Perfil and «Tu mes en Kalena» in style Material. */
open class ProfileShots : MaterialShots() {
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
            CompositionLocalProvider(LocalNavigator provides navigator) { AsTab { MaterialProfileScreen(androidx.compose.foundation.layout.PaddingValues()) } }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("profile")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ProfileShotsTablet : ProfileShots() {
    override val tablet = true
}

/** 22-dic (Rubén): very big numbers shrink and the four boxes keep their size, phone and tablet. */
open class ProfileStatsShots : MaterialShots() {
    @Test fun bigNumbers() {
        setMaterial(0xFF3D7F7E.toInt()) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
                MaterialProfileStats("0,8 h", 178, 69, 36)
                MaterialProfileStats("12,5 h", 12_345, 1_234, 9_876)
                MaterialProfileStats("12,5 h", 1_234_567, 98_765, 12_345)
                MaterialProfileStats("120 h", 987_654_321, 1_234_567, 99_999)
            }
        }
        compose.waitForIdle()
        if (System.getProperty("shots") != null) shot("profile_stats")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ProfileStatsShotsTablet : ProfileStatsShots() {
    override val tablet = true
}
