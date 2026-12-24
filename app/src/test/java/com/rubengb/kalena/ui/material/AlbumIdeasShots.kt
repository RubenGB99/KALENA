package com.rubengb.kalena.ui.material

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import org.junit.Assume.assumeTrue
import org.junit.Test

open class AlbumIdeasShots : MaterialShots() {
    @Test fun ideas() = run(false)
    @Test fun flight() = run(true)
    private fun run(flight: Boolean) {
        val dir = System.getenv("KALENA_REAL_COVERS"); assumeTrue(System.getProperty("shots") != null && dir != null)
        val songs = listOf("Miss possessive" to "2:18", "2 hands" to "3:12", "Revolving door" to "3:00", "bloodonmyhands" to "2:57", "Dear god" to "2:29", "Purple lace bra" to "2:50", "Sports car" to "2:45", "Signs" to "2:45", "I know love" to "2:27", "Like I do" to "2:52", "It's ok I'm ok" to "2:36", "No I'm not in love" to "2:32", "Means I care" to "2:36", "Greenlight" to "3:22", "Nostalgia" to "3:01")
        val a = AlbumIdea("So Close To What", "Tate McRae", "Álbum · 2025 · 15 canciones · 41 min", "$dir/soclosetowhat.png", Color(0xFF3D2F30), songs, 6, listOf("THINK LATER" to "$dir/thinklater.png", "i used to think i could fly" to "$dir/iusedtothink.png", "So Close To What (Deluxe)" to "$dir/soclosedeluxe.png"))
        if (flight) {
            val covers = listOf("THINK LATER" to "thinklater", "So Close To What" to "soclosetowhat", "Future Nostalgia" to "futurenostalgia", "Fine Line" to "tpwk", "i used to think i could fly" to "iusedtothink", "F1 The Album" to "justkeepwatching", "So Close To What (Deluxe)" to "soclosedeluxe").map { (t, f) -> t to "$dir/$f.png" }
            var st by androidx.compose.runtime.mutableStateOf(Triple(0f, 0f, null as androidx.compose.ui.geometry.Offset?))
            setMaterial(0xFF8D6E63.toInt()) { AlbumFlight(a, covers, st.first, st.second, st.third) }
            val t = if (tablet) "_tab" else ""
            fun f(name: String, p: Float, hold: Float = 0f, finger: androidx.compose.ui.geometry.Offset? = null) {
                compose.runOnIdle { st = Triple(p, hold, finger) }; compose.waitForIdle()
                val b = compose.onRoot().captureToImage().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                java.io.File(out, "vuelo_$name$t.jpg").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle()
            }
            // 500 ms, as now: every 1/60 for the slow part of the video.
            for (i in 0..30) f("p_%02d".format(i), i / 30f)
            for (i in 0..20) f("g_%02d".format(i), 1f, i / 20f, androidx.compose.ui.geometry.Offset(0.02f + 0.45f * i / 20f, 0.55f))
            for (i in 0..24) f("s_%02d".format(i), 1f - i / 24f, 1f - (i / 24f).let { x -> x * x * (3 - 2 * x) })
            return
        }
        var k by mutableIntStateOf(1)
        setMaterial(0xFF8D6E63.toInt()) { AlbumIdeaPage(k, a) }
        for (i in 1..3) { compose.runOnIdle { k = i }; compose.waitForIdle(); shot("album_idea$i") }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AlbumIdeasTabletShots : AlbumIdeasShots() { override val tablet = true }
