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

    private fun trial(k: Int) {
        val dir = System.getenv("KALENA_REAL_COVERS"); assumeTrue(System.getProperty("shots") != null && dir != null)
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).components {
            add(coil3.intercept.Interceptor { c -> val n = (c.request.data as? String)?.substringAfter("Items/zz_", "")?.substringBefore('/')?.takeIf { it.isNotEmpty() }; if (n != null) c.withRequest(c.request.newBuilder().data(java.io.File(dir!!, "$n.png")).build()).proceed() else c.proceed() }) }.build())
        val d = ProfileTrialData("Rubén", "ruben", "Jellyfin de casa", listOf("42 h" to "este mes", "12,3 mil" to "canciones", "1.180" to "álbumes", "640" to "artistas"), listOf("LOOM", "Showgirl", "futurenostalgia", "tpwk", "reputation").map { com.rubengb.kalena.domain.model.ArtworkRef("zz_$it", "t") }, "3.16.0")
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) { when (k) { 1 -> ProfileStageTrial(d, tablet); 2 -> ProfileMusicTrial(d, tablet); 4 -> ProfileCardMusicTrial(d, tablet, inside = true, row = false); 5 -> ProfileCardMusicTrial(d, tablet, inside = false, row = true); else -> ProfileCardTrial(d, tablet) } }
        repeat(25) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("perfil_prueba_$k")
    }
    @Test fun trial1() = trial(1); @Test fun trial2() = trial(2); @Test fun trial3() = trial(3); @Test fun card4() = trial(4); @Test fun card5() = trial(5)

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
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class ProfileShotsTall : ProfileShots()
