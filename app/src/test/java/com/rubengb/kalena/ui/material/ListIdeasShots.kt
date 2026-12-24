package com.rubengb.kalena.ui.material

import androidx.compose.runtime.*
import com.rubengb.kalena.domain.model.ArtworkRef
import org.junit.Assume.assumeTrue
import org.junit.Test

open class ListIdeasShots : MaterialShots() {
    private val dir = System.getenv("KALENA_REAL_COVERS")
    private fun real(name: String): ArtworkRef {
        val f = java.io.File(out, "covers/zz_$name.png").also { it.parentFile!!.mkdirs() }
        java.io.File(dir!!, "$name.png").copyTo(f, overwrite = true); return ArtworkRef("zz_$name", "t")
    }
    @Test fun ideas() {
        assumeTrue(System.getProperty("shots") != null && dir != null); fakeServerCovers()
        val a = real("soclosetowhat"); val b = real("futurenostalgia"); val c = real("tpwk"); val d = real("iusedtothink"); val e = real("justkeepwatching"); val f = real("thinklater"); val g = real("soclosedeluxe")
        val list = listOf(IdeaSong("Levitating", "Dua Lipa", "3:23", b), IdeaSong("Sports car", "Tate McRae", "2:45", a), IdeaSong("Watermelon Sugar", "Harry Styles", "2:54", c), IdeaSong("she's all i wanna be", "Tate McRae", "3:26", d), IdeaSong("Just Keep Watching", "Tate McRae", "2:22", e), IdeaSong("Don't Start Now", "Dua Lipa", "3:03", b), IdeaSong("greedy", "Tate McRae", "2:11", f), IdeaSong("Adore You", "Harry Styles", "3:27", c), IdeaSong("Physical", "Dua Lipa", "3:13", b), IdeaSong("TIT FOR TAT", "Tate McRae", "3:02", g))
        val tate = listOf(IdeaSong("greedy", "Tate McRae", "2:11", f), IdeaSong("Sports car", "Tate McRae", "2:45", a), IdeaSong("Just Keep Watching", "Tate McRae", "2:22", e), IdeaSong("she's all i wanna be", "Tate McRae", "3:26", d), IdeaSong("TIT FOR TAT", "Tate McRae", "3:02", g), IdeaSong("exes", "Tate McRae", "2:39", f), IdeaSong("Revolving door", "Tate McRae", "3:00", a), IdeaSong("run for the hills", "Tate McRae", "2:12", f))
        val albums = listOf(Triple("So Close To What", "2025", a), Triple("So Close To What (Deluxe)", "2025", g), Triple("THINK LATER", "2023", f), Triple("i used to think i could fly", "2022", d))
        var k by mutableIntStateOf(0)
        setMaterial(0xFF8D6E63.toInt()) { key(k) { when (k) {
            0 -> PlaylistIdea("GalaxyFest", "61 canciones · 3 h 24 min", b, list, tablet, false)
            1 -> PlaylistIdea("GalaxyFest", "61 canciones · 3 h 24 min", b, list, tablet, true)
            2 -> ArtistIdea("Tate McRae", "3 álbumes · 12 singles y EPs", g, g, tate, albums, tablet, true)
            else -> ArtistIdea("Tate McRae", "3 álbumes · 12 singles y EPs", g, g, tate, albums, tablet, false)
        } } }
        for (i in 0..(if (tablet) 3 else 2)) { compose.runOnIdle { k = i }; repeat(12) { Thread.sleep(50); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }; shot("lista_idea$i") }
    }
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ListIdeasTabletShots : ListIdeasShots() { override val tablet = true }
