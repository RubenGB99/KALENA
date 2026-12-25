package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Jorge's list of 17-nov (3.2.1), the player: the buttons «ocupan demasiado» (phone, the tablet's
 * panel and its whole screen) and the tablet's whole screen «con la misma distribución que Galaxy».
 * Each picture before (as published), with proposal A (the smaller buttons) and B (in between).
 */
open class PlayerLayoutShots : MaterialShots() {
    private val lines = listOf("Dime si te vas", "Dime si te quedas", "Que yo no sé qué hacer", "Si me miras así", "Brilla la ciudad", "Y tú no estás aquí", "Superestrella", "De mi propia vida")

    private fun inject(repo: LyricsRepository, id: String) {
        val lyrics = Lyrics(lines.mapIndexed { i, t -> LyricLine(t, i * 4_000L, emptyList()) }, LyricsSync.LINE, "Prueba")
        val entry = Class.forName("com.rubengb.kalena.data.repository.LyricsRepository\$Entry").getDeclaredConstructor(LyricsResult::class.java, Long::class.javaPrimitiveType).apply { isAccessible = true }
            .newInstance(LyricsResult.Found(lyrics), System.currentTimeMillis())
        val f = LyricsRepository::class.java.getDeclaredField("memory").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(repo) as android.util.LruCache<String, Any>).put(id, entry)
    }

    @After fun reset() { variant("B") }

    private fun variant(v: String) {
        val t = MaterialTransportSize
        when (v) {
            "antes" -> { t.height = 96f; t.side = 76f; t.play = 132f; t.sideIcon = 32f; t.playIcon = 40f; MaterialPlayerLayout.galaxyLike = false }
            "B" -> { t.height = 76f; t.side = 68f; t.play = 112f; t.sideIcon = 30f; t.playIcon = 36f; MaterialPlayerLayout.galaxyLike = true }
            else -> { t.height = 64f; t.side = 64f; t.play = 96f; t.sideIcon = 28f; t.playIcon = 32f; MaterialPlayerLayout.galaxyLike = true }
        }
    }

    protected fun render(name: String, v: String, panel: Boolean = false) {
        assumeTrue(System.getProperty("shots") != null)
        variant(v)
        fakeServerCovers()
        val cover = if (java.io.File(out, "covers/real_superestrella.png").exists()) com.rubengb.kalena.domain.model.ArtworkRef("real_superestrella", "t") else art("superestrella", 330f)
        real?.let { java.io.File(System.getenv("KALENA_REAL_COVERS")!!, "$it.png").copyTo(java.io.File(out, "covers/zz_$it.png"), overwrite = true) }
        val s = if (real == null) song("SUPERESTRELLA", "Aitana").copy(artwork = cover)
            else (if (real == "Showgirl") song("The Fate of Ophelia", "Taylor Swift") else if (real == "LOOM") song("Eyes Closed", "Imagine Dragons") else if (real == "Mercury") song("Enemy", "Imagine Dragons") else if (real == "OASIS") song("LA CANCIÓN", "J Balvin, Bad Bunny") else if (real == "reputation") song("Delicate", "Taylor Swift") else if (real == "tpwk") song("Watermelon Sugar", "Harry Styles") else song("Sports car", "Tate McRae")).copy(artwork = com.rubengb.kalena.domain.model.ArtworkRef("zz_$real", "t"))
        playing(s, isPlaying = true)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id); 0 }
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) {
                if (panel) Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f))
                    Box(Modifier.width(400.dp).fillMaxHeight()) { MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {}, onToggleFull = {}, isFull = { false }) }
                } else MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {}, onToggleFull = if (tablet) ({}) else null)
            }
        }
        repeat(25) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot(name)
    }

    // 3.15.0: the cover from edge to edge, with real covers (never in the repository).
    protected var real: String? = null
    protected fun withReal(name: String, cover: String, panel: Boolean = false) {
        assumeTrue(System.getenv("KALENA_REAL_COVERS") != null)
        real = cover; render(name, "B", panel)
    }
    @Test fun edge1() = withReal("borde_1", "soclosetowhat")
    @Test fun edge2() = withReal("borde_2", "tpwk")
    private fun ground(name: String, k: Int) {
        val f = java.io.File(System.getenv("KALENA_REAL_COVERS") ?: return, "$name.png"); val b = android.graphics.BitmapFactory.decodeFile(f.path)
        // The most frequent strong colour; a cover with hardly any stays grey.
        val h = FloatArray(3); val bins = FloatArray(24); val sat = FloatArray(24); val hue = FloatArray(24); var all = 0f; var n = 0
        for (x in 0 until b.width step 9) for (y in 0 until b.height step 9) { android.graphics.Color.colorToHSV(b.getPixel(x, y), h); val w = h[1] * h[2]; val i = (h[0] / 15f).toInt() % 24; bins[i] += w; sat[i] += h[1] * w; hue[i] += h[0] * w; all += w; n++ }
        val i = bins.indices.maxBy { bins[it] }; val grey = all / n < 0.06f
        CoverGroundTrial.tint = if (k == 0) null else androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor(floatArrayOf(hue[i] / bins[i], if (grey) 0f else (sat[i] / bins[i]).coerceIn(0.35f, 0.7f), 0.36f)))
        try { withReal("fondo_${name}_$k", name) } finally { CoverGroundTrial.tint = null }
    }
    @Test fun f1() = ground("Showgirl", 0); @Test fun f2() = ground("Showgirl", 1); @Test fun f3() = ground("LOOM", 1); @Test fun f4() = ground("OASIS", 1); @Test fun f5() = ground("reputation", 1); @Test fun f6() = ground("Mercury", 1)
    @Test fun before() = render("player_1_antes", "antes")
    @Test fun proposalA() = render("player_2_A", "A")
    @Test fun proposalB() = render("player_3_B", "B")
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerLayoutShotsTablet : PlayerLayoutShots() {
    override val tablet = true
    @Test fun edgePanel() = withReal("borde_panel", "soclosetowhat", panel = true)
    @Test fun panelBefore() = render("player_panel_1_antes", "antes", panel = true)
    @Test fun panelA() = render("player_panel_2_A", "A", panel = true)
    @Test fun panelB() = render("player_panel_3_B", "B", panel = true)
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class PlayerLayoutShotsUpright : PlayerLayoutShots() { override val tablet = true }
class PlayerLayoutShotsLight : PlayerLayoutShots() { override val lightTheme = true }
@org.robolectric.annotation.Config(qualifiers = "w360dp-h640dp-xhdpi")
class PlayerLayoutShotsSmall : PlayerLayoutShots() { @Test fun bigText() { androidx.test.platform.app.InstrumentationRegistry.getInstrumentation(); org.robolectric.RuntimeEnvironment.setFontScale(1.6f); withReal("borde_letra_grande", "soclosetowhat") } }
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerLayoutShotsTabletLight : PlayerLayoutShots() { override val tablet = true; override val lightTheme = true }
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class PlayerLayoutShotsTall : PlayerLayoutShots()
