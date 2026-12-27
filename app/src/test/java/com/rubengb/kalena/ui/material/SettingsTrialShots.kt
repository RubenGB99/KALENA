package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsScreen
import org.junit.Test

@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class SettingsTrialShots : MaterialShots() {
    private fun one(n: Int, c: String) {
        com.rubengb.kalena.ui.settings.settingsTrial = n
        try {
            compose.mainClock.autoAdvance = false
            setMaterial(0xFF3D7F7E.toInt()) { val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }; CompositionLocalProvider(LocalNavigator provides navigator) { SettingsScreen(PaddingValues(), c) } }
            repeat(20) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
            shot("dentro_${c}_$n")
        } finally { com.rubengb.kalena.ui.settings.settingsTrial = 0 }
    }
    @Test fun s4() = one(4, "SOUND")
    @Test fun l4() {
        kotlinx.coroutines.runBlocking { container.settings.update { it.copy(librarySections = it.librarySections - com.rubengb.kalena.data.settings.LibrarySection.SONGS) } }
        one(4, "LIBRARY")
    }
    @Test fun s0() = one(0, "SOUND")
    @Test fun s1() = one(1, "SOUND")
    @Test fun s2() = one(2, "SOUND")
    @Test fun s3() = one(3, "SOUND")
    @Test fun l0() = one(0, "LIBRARY")
    @Test fun l1() = one(1, "LIBRARY")
    @Test fun l2() = one(2, "LIBRARY")
    @Test fun l3() = one(3, "LIBRARY")
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsTrialTabletShots : SettingsTrialShots() { override val tablet = true }
