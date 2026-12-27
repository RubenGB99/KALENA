package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsScreen
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Every section of «Ajustes», whole, as an administrator sees it (Rubén, 27-dic: the clean list and the tiles). */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h2000dp-xhdpi")
open class SettingSectionShots : MaterialShots() {
    protected open val suffix = ""
    private fun one(c: String) {
        assumeTrue(System.getProperty("shots") != null)
        val f = container.users.javaClass.getDeclaredField("_profile").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(container.users) as kotlinx.coroutines.flow.MutableStateFlow<Any?>).value =
            com.rubengb.kalena.domain.model.UserProfile("u", "Prueba", null, isAdministrator = true, lastLogin = null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB5483A.toInt()) { val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }; CompositionLocalProvider(LocalNavigator provides navigator) { SettingsScreen(PaddingValues(), c) } }
        repeat(20) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("seccion_$c$suffix")
    }
    @Test fun sound() = one("SOUND")
    @Test fun playback() = one("PLAYBACK")
    @Test fun lyrics() = one("LYRICS")
    @Test fun cache() = one("CACHE")
    @Test fun appearance() = one("APPEARANCE")
    @Test fun player() = one("PLAYER")
    @Test fun home() = one("HOME")
    @Test fun radio() = one("RADIO")
    @Test fun library() = one("LIBRARY")
    @Test fun connection() = one("CONNECTION")
    @Test fun about() = one("ABOUT")
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h1500dp-land-xhdpi")
class SettingSectionTabletShots : SettingSectionShots() { override val tablet = true }

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1700dp-port-xhdpi")
class SettingSectionStandingShots : SettingSectionShots() { override val tablet = true; override val suffix = "_vertical" }

@org.robolectric.annotation.Config(qualifiers = "w360dp-h2600dp-xhdpi", fontScale = 1.5f)
class SettingSectionBigShots : SettingSectionShots() { override val suffix = "_grande" }

@org.robolectric.annotation.Config(qualifiers = "w412dp-h2000dp-xhdpi")
class SettingSectionLightShots : SettingSectionShots() { override val lightTheme = true }
