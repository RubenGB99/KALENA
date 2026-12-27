package com.rubengb.kalena.ui.material

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The bar and the mini of 3.18.5 at rest: a song, a long title, the radio, stopped, folded, on an album, nothing playing. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class BarStillShots : LibraryListShots() {
    override val coverColours = true
    override val only: String? = "zstills"
    protected open val name = "movil"
    private fun take(what: String) { settle(35); shot("quieta_${name}_$what") }

    @Test fun zstills() {
        assumeTrue(System.getProperty("shots") != null)
        app(); take("1cancion")
        val s = container.player.state.value.current!!
        playing(song("Una canción con un título larguísimo que no cabe entero (Taylor’s Version)", "Tate McRae, Dua Lipa y Camila Cabello").copy(id = "larga", artwork = s.artwork), isPlaying = false); take("2larga")
        playing(song("Los 40", "En directo").copy(id = "radio:1", artwork = null), isPlaying = true, durationMs = 0); take("3radio")
        playing(s); settle(20)
        compose.onAllNodesWithText("Radical Optimism").onFirst().performClick(); take("4album")
        if (!tablet) {
            val h = compose.onRoot().fetchSemanticsNode().size
            compose.onRoot().performTouchInput { val p = Offset(h.width * 0.4f, h.height * 0.6f); down(p); repeat(12) { moveBy(Offset(0f, -40f)) }; up() }
            take("5plegada")
        }
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>).value = com.rubengb.kalena.player.PlayerUiState(connected = true)
        take("6nada")
    }
}
class BarStillLightShots : BarStillShots() { override val lightTheme = true; override val name = "claro" }
@org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.5f)
class BarStillBigShots : BarStillShots() { override val name = "grande" }
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-hdpi")
class BarStillPortraitShots : BarStillShots() { override val tablet = true; override val name = "vertical" }
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-hdpi")
class BarStillTabletShots : BarStillShots() { override val tablet = true; override val name = "tablet" }
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-hdpi")
class BarStillTabletLightShots : BarStillShots() { override val tablet = true; override val lightTheme = true; override val name = "tabclaro" }
