package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe

/** The album page's collapsing header, step by step. */
open class PageShots : MaterialShots() {
    @Test fun album() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val cover = art("romance", 350f)
        val songs = listOf("Shameless", "Living Proof", "Should've Said It", "My Oh My (feat. DaBaby)", "Liar", "Easy", "Señorita", "Cry for Me", "Bad Kind of Butterflies", "First Man")
            .mapIndexed { i, t -> song(t, "Camila Cabello").copy(id = "r$i", durationMs = 180_000L + i * 7_000) }
        val page = androidx.compose.foundation.lazy.LazyListState()
        setMaterial(0xFFB0485C.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialCollectionPage(
                    title = "Romance", who = "Camila Cabello", meta = "Álbum · 2019 · 14 canciones", cover = cover, localCover = null, songs = songs,
                    onBack = {}, onPlay = {}, onShuffle = {}, onWho = {}, menu = listOf(MenuEntry("push_pin", "Fijar arriba") {}), contentPadding = PaddingValues(bottom = 184.dp),
                    listState = page,
                )
            }
        }
        compose.waitForIdle()
        repeat(15) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        var done = 0f
        for ((name, to) in listOf("page_0" to 0f, "page_1" to 60f, "page_2" to 150f, "page_3" to 260f, "page_4" to 400f, "page_5" to 900f)) {
            val px = to * 3f - done
            compose.runOnIdle { page.dispatchRawDelta(px) }
            done += px
            compose.waitForIdle()
            shot(name)
        }
    }

    /** Let go half-way (a short, slow drag and a quick flick): the header settles open or collapsed. */
    @Test fun albumSettles() {
        assumeTrue(System.getProperty("shots") != null)
        val songs = (1..14).map { song("Song $it", "Camila Cabello").copy(id = "s$it", durationMs = 180_000L) }
        val page = androidx.compose.foundation.lazy.LazyListState()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB0485C.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialCollectionPage(
                    title = "Romance", who = "Camila Cabello", meta = "Álbum · 2019 · 14 canciones", cover = null, localCover = null, songs = songs,
                    onBack = {}, onPlay = {}, onShuffle = {}, onWho = {}, menu = emptyList(), contentPadding = PaddingValues(bottom = 184.dp), listState = page,
                )
            }
        }
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        val out = StringBuilder()
        for ((label, dy, ms) in listOf(Triple("slow", 150f, 600L), Triple("flick", 220f, 80L), Triple("back", -120f, 500L))) {
            compose.onRoot().performTouchInput { swipe(center, center.copy(y = center.y - dy), ms) }
            val trace = ArrayList<Int>()
            repeat(40) { compose.mainClock.advanceTimeBy(16); trace += if (page.firstVisibleItemIndex == 0) page.firstVisibleItemScrollOffset else -page.firstVisibleItemIndex }
            out.append(label).append(": ").append(trace.joinToString(",")).append('\n')
        }
        java.io.File(System.getProperty("shots.dir") ?: "build/material-shots", "settle.txt").writeText(out.toString())
    }

    @Test fun artist() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val photo = art("camila_photo", 330f)
        val top = listOf("I LUV IT (feat. Playboi Carti)", "Shameless", "Havana", "HE KNOWS (feat. Lil Nas X)", "pretty when i cry", "Should've Said It", "My Oh My", "Liar")
            .mapIndexed { i, t -> song(t, "Camila Cabello").copy(id = "c$i", album = if (i % 2 == 0) "C,XOXO" else "Romance", artwork = art("ca$i", (i * 40f + 180f) % 360)) }
        val albums = listOf("C,XOXO" to 2024, "Romance" to 2019, "Camila" to 2018).mapIndexed { i, (t, y) ->
            com.rubengb.kalena.domain.model.Album("al$i", t, listOf(com.rubengb.kalena.domain.model.ArtistRef("c", "Camila Cabello")), y, 10, null, art("al$i", i * 90f), false, null)
        }
        // A logo as Apple Music's are: a white wordmark on a transparent PNG, wider than tall.
        val logoFile = java.io.File(out, "logo_camila.png")
        run {
            val bmp = android.graphics.Bitmap.createBitmap(1200, 300, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 190f; typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD_ITALIC); textAlign = android.graphics.Paint.Align.CENTER }
            c.drawText("CAMILA", 600f, 225f, paint)
            logoFile.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val page = androidx.compose.foundation.lazy.LazyListState()
        setMaterial(0xFFB0485C.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { ArtistColours(photo) {
                MaterialArtistPage(
                    logo = android.net.Uri.fromFile(logoFile).toString(),
                    name = "Camila Cabello", photo = photo, face = photo, topSongs = top, albums = albums, favorite = true,
                    onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = listOf(MenuEntry("push_pin", "Fijar arriba") {}),
                    contentPadding = PaddingValues(bottom = 184.dp), listState = page,
                )
            } }
        }
        compose.waitForIdle()
        repeat(15) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        var done = 0f
        for ((name, to) in listOf("artist_0" to 0f, "artist_1" to 60f, "artist_2" to 150f, "artist_3" to 260f, "artist_4" to 400f, "artist_5" to 900f)) {
            val px = to * 3f - done
            compose.runOnIdle { page.dispatchRawDelta(px) }
            done += px
            compose.waitForIdle()
            shot(name)
        }
    }

    /**
     * Rubén's video of 9-nov: a light line between the photo (or video) and the page, still and
     * while the header folds. The page folding 10 by 10 dp; at each step, no row one pixel lighter
     * than the page's colour around it (the photo leaking through the scrim's last row).
     */
    @Test fun artistEdge() {
        fakeServerCovers()
        val photo = art("edge_photo", 60f)
        val page = androidx.compose.foundation.lazy.LazyListState()
        setMaterial(0xFFB0485C.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialArtistPage(
                    name = "Céline Dion", photo = photo, face = photo, topSongs = emptyList(), albums = emptyList(), favorite = false,
                    onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                    contentPadding = PaddingValues(bottom = 1200.dp), listState = page,
                )
            }
        }
        compose.waitForIdle()
        repeat(10) { Thread.sleep(80); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        val lines = ArrayList<String>()
        val density = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.density
        for (step in 0..30) {
            if (step > 0) { compose.runOnIdle { page.dispatchRawDelta(10f * density) }; compose.waitForIdle() }
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            // The left edge, where there is only the picture or the page (no text, no buttons).
            val row = FloatArray(bmp.height / 2) { y -> var t = 0f; for (x in 4 until 140 step 4) { val c = bmp.getPixel(x, y); t += ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF) }; t / (34 * 3) }
            for (y in 3 until row.size - 3) {
                val around = maxOf(row[y - 2], row[y + 2], row[y - 3], row[y + 3])
                if (around < 40f && row[y] - around > 5f) lines += "fold ${step * 10} dp: row $y is ${row[y].toInt()} over ${around.toInt()}"
            }
            bmp.recycle()
        }
        org.junit.Assert.assertTrue(lines.joinToString("\n"), lines.isEmpty())
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PageShotsTablet : PageShots() {
    override val tablet = true
}
