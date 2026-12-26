package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Ajustes in style Material (the categories and one of them). */
open class SettingsShots : MaterialShots() {
    private fun render(name: String, category: String?) {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { androidx.compose.foundation.layout.Box(width?.let { androidx.compose.ui.Modifier.requiredWidth(it) } ?: androidx.compose.ui.Modifier) { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), category) } }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot(name + suffix)
    }
    protected open val suffix = ""
    protected open val width: androidx.compose.ui.unit.Dp? = null

    @Test fun list() = render("settings", null)

    @Test fun appearance() = render("settings_appearance", "APPEARANCE")

    @Test fun library() = render("settings_library", "LIBRARY")
    @Test fun radio() = render("settings_radio", "RADIO")
    @Test fun about() = render("settings_about", "ABOUT")
    @Test fun sound() = render("settings_sound", "SOUND")


    @Test fun lyrics() = render("settings_lyrics", "LYRICS")

    /** 3.9.0: the longest title («Descargas y espacio») in Kalena's bigger titles. */
    @Test fun downloads() = render("settings_downloads", "CACHE")

    /** 3.12.5: «Guardar géneros en Jellyfin» (only for an administrator). */
    @org.robolectric.annotation.Config(qualifiers = "w411dp-h2600dp-xhdpi")
    @Test fun genresInJellyfin() {
        assumeTrue(System.getProperty("shots") != null)
        val f = container.users.javaClass.getDeclaredField("_profile").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(container.users) as kotlinx.coroutines.flow.MutableStateFlow<Any?>).value =
            com.rubengb.kalena.domain.model.UserProfile("u", "Prueba", null, isAdministrator = true, lastLogin = null)
        render("settings_generos", "LIBRARY")
    }

    @Test fun styleSheet() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) { MaterialStyleSheet(onDismiss = {}) }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("settings_style")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsShotsTablet : SettingsShots() {
    override val tablet = true
}
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class SettingsShotsTall : SettingsShots()

/** The first page with big letters on a narrow phone. */
@org.robolectric.annotation.Config(qualifiers = "w360dp-h800dp-xhdpi", fontScale = 1.5f)
class SettingsShotsBig : SettingsShots() {
    override val suffix = "_grande"
}

/** What is left of the page with the player open beside it. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsShotsBeside : SettingsShots() {
    override val tablet = true
    override val suffix = "_panel"
    override val width = androidx.compose.ui.unit.Dp(824f)
}

/** The tablet standing up: the list alone. */
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class SettingsShotsStanding : SettingsShots() {
    override val tablet = true
    override val suffix = "_vertical"
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsShotsLight : SettingsShots() {
    override val tablet = true
    override val lightTheme = true
}

@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class SettingsShotsLightPhone : SettingsShots() { override val lightTheme = true }
