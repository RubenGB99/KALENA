package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Radio in style Material. */
open class RadioShots : MaterialShots() {
    /** With a station on and a real cover (never in the repository); 0: its song known, 1: not, 2: stopped, 3: half way to the next. */
    private fun trial(k: Int) {
        val dir = System.getenv("KALENA_REAL_COVERS"); assumeTrue(System.getProperty("shots") != null && dir != null)
        val f = java.io.File(out, "covers/zz_LOOM.png").also { it.parentFile!!.mkdirs() }; java.io.File(dir!!, "LOOM.png").copyTo(f, overwrite = true)
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).components {
            add(coil3.intercept.Interceptor { chain -> val u = chain.request.data as? String
                val to: Any? = if (u?.contains("zz_LOOM") == true) f else com.rubengb.kalena.data.radio.Radio.bundledLogoName(u)?.let { "file:///android_asset/radio/$it" }
                if (to != null) chain.withRequest(chain.request.newBuilder().data(to).build()).proceed() else chain.proceed() })
        }.build())
        val all = container.radio.kalena.value; val mine = all.take(6); mine.forEach { container.radio.add(it) }
        val cover = com.rubengb.kalena.domain.model.ArtworkRef("zz_LOOM", "t")
        val live = container.liveCovers; val map = live.javaClass.getDeclaredField("found").apply { isAccessible = true }.get(live) as MutableMap<Any?, Any?>
        val r = Class.forName("com.rubengb.kalena.data.radio.LiveCover\$Result").declaredConstructors.first { it.parameterCount == 1 }.apply { isAccessible = true }
        map["imaginedragons|eyesclosed"] = r.newInstance(cover)
        playing(com.rubengb.kalena.data.radio.Radio.song(mine[2]))
        val st = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>
        st.value = if (k == 2) com.rubengb.kalena.player.PlayerUiState(connected = true) else st.value.copy(liveTitle = if (k == 1) null else "Imagine Dragons - Eyes Closed")
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) {
            val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { Box(androidx.compose.ui.Modifier.fillMaxSize()) { MaterialRadioScreen(androidx.compose.foundation.layout.PaddingValues(bottom = 90.dp)) } }
        }
        repeat(30) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        if (k == 3) { compose.onRoot().performTouchInput { down(center.copy(y = height * 0.25f)); repeat(8) { moveBy(androidx.compose.ui.geometry.Offset(-14.dp.toPx(), 0f)); advanceEventTime(16) } }; repeat(4) { compose.mainClock.advanceTimeBy(16) } }
        shot("radio_dial_$k")
        if (k == 3) { compose.onRoot().performTouchInput { up() }; repeat(20) { compose.mainClock.advanceTimeBy(100) }; shot("radio_dial_4") }
    }
    /** The page where it lives: with its bar, its clock's room and the tablet's sides. */
    @Test fun inTheApp() {
        assumeTrue(System.getProperty("shots") != null); val all = container.radio.kalena.value; all.take(6).forEach { container.radio.add(it) }
        playing(com.rubengb.kalena.data.radio.Radio.song(all[2])); val open = kotlinx.coroutines.flow.MutableStateFlow(0); compose.mainClock.autoAdvance = false
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).components {
            add(coil3.intercept.Interceptor { c -> val to = com.rubengb.kalena.data.radio.Radio.bundledLogoName(c.request.data as? String)?.let { "file:///android_asset/radio/$it" }; if (to != null) c.withRequest(c.request.newBuilder().data(to).build()).proceed() else c.proceed() }) }.build())
        setMaterial(0xFF8D6E63.toInt()) { com.rubengb.kalena.ui.navigation.MainScaffold(if (tablet) com.rubengb.kalena.ui.navigation.LayoutClass.EXPANDED else com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE) }
        fun settle() = repeat(20) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        settle(); compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Radio")).get(0).performTouchInput { down(center); up() }; settle(); shot("radio_app")
        compose.onRoot().performTouchInput { down(center.copy(y = height * 0.75f)); repeat(8) { moveBy(androidx.compose.ui.geometry.Offset(0f, -40.dp.toPx())); advanceEventTime(16) }; up() }; settle(); shot("radio_app_abajo")
    }
    @Test fun dial0() = trial(0); @Test fun dial1() = trial(1); @Test fun dial2() = trial(2); @Test fun dial3() = trial(3)
    @Test fun radio() {
        assumeTrue(System.getProperty("shots") != null)
        val kalena = container.radio.kalena.value
        println("kalena stations: " + kalena.size)
        kalena.take(5).forEach { container.radio.add(it) }
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { AsTab { MaterialRadioScreen(androidx.compose.foundation.layout.PaddingValues()) } }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("radio")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class RadioShotsTablet : RadioShots() {
    override val tablet = true
}
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class RadioShotsTall : RadioShots()
@org.robolectric.annotation.Config(qualifiers = "w412dp-h1300dp-xhdpi")
class RadioShotsLight : RadioShots() { override val lightTheme = true }
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class RadioShotsPortrait : RadioShots() { override val tablet = true }
@org.robolectric.annotation.Config(qualifiers = "w360dp-h640dp-xhdpi")
class RadioShotsSmall : RadioShots() { @org.junit.Before fun big() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f) } }
