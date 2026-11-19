package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 19-nov: «que no salga 2 segundos la foto estándar y de golpe salga el vídeo o la foto
 * ancha». The artist's wide picture comes over the usual photo in a fade of several frames, never
 * from one frame to the next; and the photo under it does not jump while it fades.
 */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ArtistWideFadeShots : MaterialShots() {
    override val tablet = true

    @Test fun wideFadesIn() {
        // Pictures drawn and read back: with the shots only (in GitHub's runs the picture does not
        // load, as for the other picture tests).
        org.junit.Assume.assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val photo = art("wide_photo", 200f)
        val wideFile = java.io.File(out, "wide_test.png")
        run {
            val b = android.graphics.Bitmap.createBitmap(1600, 900, android.graphics.Bitmap.Config.ARGB_8888)
            b.eraseColor(android.graphics.Color.rgb(250, 210, 30))
            wideFile.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3060C0.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialArtistPage(
                    name = "Ana Mena", photo = photo, face = photo, topSongs = emptyList(), albums = emptyList(), favorite = false,
                    onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                    contentPadding = PaddingValues(bottom = 160.dp),
                    wide = android.net.Uri.fromFile(wideFile).toString(),
                )
            }
        }
        // How yellow the band is, frame by frame (16 ms): 0 the photo, 1 the wide picture.
        // (Up to 10 s for the picture to load on a busy machine — the whole suite at once; then 60
        // frames from the first one it shows in.)
        val trace = ArrayList<Float>()
        var started = -1
        var i = 0
        while (i < 600 && (started < 0 || i - started < 60)) {
            Thread.sleep(if (started < 0) 15 else 25)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeBy(16)
            val px = compose.onRoot().captureToImage().toPixelMap()
            val c = px[px.width / 2, (px.height * 0.30f).toInt()]
            val v = ((c.red + c.green) / 2f - c.blue).coerceIn(0f, 1f)
            if (started < 0 && trace.isNotEmpty() && v - trace.first() > 0.01f) started = i
            trace += v
            if (started >= 0 && (i - started) in listOf(0, 2, 4, 7, 12, 59)) shot("artista_ancha_${i - started}")
            i++
        }
        java.io.File(out, "artist_wide_fade.txt").writeText(trace.joinToString(",") { "%.2f".format(it) })
        val from = trace.first()
        val to = trace.last()
        assertTrue("the wide picture came: ${trace.joinToString()}", to - from > 0.3f)
        val maxStep = trace.zipWithNext { a, b -> kotlin.math.abs(b - a) }.max()
        assertTrue("a fade, not a jump (largest step $maxStep of ${to - from}): ${trace.joinToString()}", maxStep < (to - from) * 0.45f)
    }
}
