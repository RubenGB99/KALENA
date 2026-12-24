package com.rubengb.kalena.ui.material

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.ui.identify.IdentifyIdeas
import com.rubengb.kalena.ui.identify.IdentifyIdeas.Known
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Pictures of the three ideas for Identificar, inside the whole app (its real bar). */
open class IdentifyIdeasShots : MaterialShots() {
    private fun settle(n: Int = 20) = repeat(n) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    private fun run(galaxy: Boolean, windows: Boolean = false) {
        val dir = System.getenv("KALENA_REAL_COVERS"); assumeTrue(System.getProperty("shots") != null && dir != null)
        val t = "Tate McRae"; val red = Color(0xFF8A6A50)
        IdentifyIdeas.songs = listOf(
            Known("Sports car", t, "So Close To What", "$dir/soclosetowhat.png", "Hoy", true, red),
            Known("Just Keep Watching", t, "F1 The Album", "$dir/justkeepwatching.png", "Hoy", false, Color(0xFF6B8CB3)),
            Known("Levitating", "Dua Lipa", "Future Nostalgia", "$dir/futurenostalgia.png", "Ayer", true, Color(0xFF3E6E93)),
            Known("Treat People With Kindness", "Harry Styles", "Fine Line", "$dir/tpwk.png", "Ayer", true, Color(0xFF2B9CC4)),
            Known("greedy", t, "THINK LATER", "$dir/thinklater.png", "Esta semana", true, red),
        )
        IdentifyIdeas.more = listOf("THINK LATER" to "thinklater", "So Close To What" to "soclosetowhat", "i used to think i could fly" to "iusedtothink", "So Close To What (Deluxe)" to "soclosedeluxe").map { (a, f) -> Known(a, t, a, "$dir/$f.png", "", true, red) }
        kotlinx.coroutines.runBlocking { container.settings.update { it.copy(identifyInSearch = true) } }
        if (windows) {
            compose.mainClock.autoAdvance = false
            val body: @androidx.compose.runtime.Composable () -> Unit = { com.rubengb.kalena.ui.identify.SongWindowIdea(IdentifyIdeas.idea, androidx.compose.foundation.layout.PaddingValues()) }
            IdentifyIdeas.idea = 5
            if (galaxy) setGalaxy(body) else setMaterial(0xFF8D6E63.toInt(), body)
            try { for (i in 5..7) { Snapshot.withMutableSnapshot { IdentifyIdeas.idea = i }; settle(12); shot("${if (galaxy) "g" else "m"}_ventana$i") } } finally { IdentifyIdeas.idea = 0 }
            return
        }
        IdentifyIdeas.idea = 4
        compose.mainClock.autoAdvance = false
        val body: @androidx.compose.runtime.Composable () -> Unit = { MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, MutableStateFlow(0), if (tablet) ScreenMode.TABLET else ScreenMode.MOBILE) }
        if (galaxy) setGalaxy(body) else setMaterial(0xFF8D6E63.toInt(), body)
        settle()
        compose.onAllNodesWithContentDescription("Buscar").onFirst().performClick(); settle(30)
        compose.onAllNodesWithContentDescription("Identificar canción").onFirst().performClick(); settle(25)
        compose.onAllNodesWithText("Toca para identificar").onFirst().assertExists()
        try {
            for (i in 4..4) for (m in IdentifyIdeas.Moment.entries) {
                Snapshot.withMutableSnapshot { IdentifyIdeas.idea = i; IdentifyIdeas.moment = m }; settle(12)
                shot("${if (galaxy) "g" else "m"}_ident${i}_${m.name.lowercase()}")
            }
        } finally { IdentifyIdeas.idea = 0; IdentifyIdeas.moment = IdentifyIdeas.Moment.REST }
    }
    @Test fun material() = run(false)
    @Test fun windowMaterial() = run(false, true)
    @Test fun windowGalaxy() = run(true, true)
    @Test fun galaxy() = run(true)
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class IdentifyIdeasTabletShots : IdentifyIdeasShots() { override val tablet = true }
