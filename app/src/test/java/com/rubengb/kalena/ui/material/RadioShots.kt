package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Radio in style Material. */
open class RadioShots : MaterialShots() {
    /** The three trials (26-dic) and today's, with a station on and a real cover (never in the repository). */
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
        map["imagine dragons|eyes closed"] = r.newInstance(cover)
        playing(com.rubengb.kalena.data.radio.Radio.song(mine[2]))
        val st = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>
        st.value = st.value.copy(liveTitle = "Imagine Dragons - Eyes Closed")
        val d = RadioTrialData(mine, all.drop(6), 2, "Eyes Closed", "Imagine Dragons", cover)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) {
            val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { when (k) { 0 -> MaterialRadioScreen(androidx.compose.foundation.layout.PaddingValues()); 1 -> RadioStageTrial(d, tablet); 2 -> RadioDialTrial(d, tablet); 3 -> RadioListTrial(d, tablet); 4 -> RadioMixTrial(d, tablet); 5 -> RadioMixTrial(d, tablet, 0.45f); else -> RadioMixTrial(RadioTrialData(mine, all.drop(6), 1, "", "", null), tablet) } }
        }
        repeat(30) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("radio_prueba_$k")
    }
    @Test fun trial0() = trial(0); @Test fun trial1() = trial(1); @Test fun trial2() = trial(2); @Test fun trial3() = trial(3); @Test fun mix4() = trial(4); @Test fun mix5() = trial(5); @Test fun mix6() = trial(6)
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
