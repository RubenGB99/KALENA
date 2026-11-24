package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.artworkRetryDelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 10-nov: «que cargue las imágenes bien por todos lados, que a veces me sale la típica
 * imagen con las iniciales de los artistas». An artist's picture while it is asked for, and once
 * it is known that there is none (here there is no server: every question fails).
 */
class ArtistInitialsShots : MaterialShots() {
    private fun initials() = compose.onAllNodesWithText("CC").fetchSemanticsNodes().size

    /** A picture loader whose server never answers (the photo «on its way»), or always fails. */
    private fun server(fails: Boolean) {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.intercept.Interceptor { chain ->
                    if (!fails) kotlinx.coroutines.awaitCancellation()
                    coil3.request.ErrorResult(null, chain.request, java.io.IOException("no server"))
                })
            }.build(),
        )
    }

    private fun show() = setMaterial(null) {
        Artwork(ArtworkRef("ar-camila", null), contentDescription = null, modifier = Modifier.size(96.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = "Camila Cabello")
    }

    @Test fun noInitialsWhileThePhotoIsComing() {
        server(fails = false)
        compose.mainClock.autoAdvance = false
        show()
        // Before, the initials were there from the first frame while the photo came.
        val seen = (1..30).map { compose.mainClock.advanceTimeBy(16); Thread.sleep(5); initials() }
        println("initials while the photo comes, frame by frame: $seen")
        assertTrue("no initials while the photo is on its way: $seen", seen.all { it == 0 })
    }

    @Test fun initialsOnceThereIsNoPhoto() {
        server(fails = true)
        compose.mainClock.autoAdvance = false
        show()
        var shown = false
        for (i in 0 until 200) {
            compose.mainClock.advanceTimeBy(50)
            Thread.sleep(10)
            if (initials() > 0) { shown = true; println("initials after ${(i + 1) * 50} ms of clock"); break }
        }
        assertTrue("once it failed, the initials", shown)
    }

    @Test fun picturesThatFailAreAskedAgainLessAndLessOften() {
        assertEquals(listOf(4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), (0..5).map { artworkRetryDelay(it) })
    }

    /** Rubén's capture of 10-nov, 14:41: Céline Dion's pill on Inicio, an artist whose card has no photo (no reference at all). */
    @Test fun artistWithNoPictureAtAll() {
        server(fails = true)
        compose.mainClock.autoAdvance = false
        setMaterial(null) {
            Artwork(null, contentDescription = null, modifier = Modifier.size(44.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = "Camila Cabello")
        }
        val seen = (1..60).map { compose.mainClock.advanceTimeBy(50); Thread.sleep(10); initials() }
        println("no reference, frame by frame: $seen")
        assertTrue("its initials, not an empty square: $seen", seen.last() > 0)
    }

    /**
     * The same pill when the artist's card does have a picture in Jellyfin but it does not load. In
     * 3.1.0 the last failure only asked by name, never said that everything had failed: the
     * square stayed empty for good.
     */
    @Test fun artistWhosePictureFails() {
        server(fails = true)
        compose.mainClock.autoAdvance = false
        setMaterial(null) {
            Artwork(ArtworkRef("ar-celine", "t1"), contentDescription = null, modifier = Modifier.size(44.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = "Camila Cabello")
        }
        val seen = (1..100).map { compose.mainClock.advanceTimeBy(50); Thread.sleep(20); initials() }
        println("a picture that fails, frame by frame: $seen")
        assertTrue("its initials in the end, not an empty square: $seen", seen.takeLast(10).all { it > 0 })
    }

    /** Apple Music's photo of the artist, when Jellyfin has none that loads (and, since 15:01, before Jellyfin's). */
    @Test fun applesPhotoWhenJellyfinHasNone() = applesPhoto(jellyfinWorks = false)

    /** Rubén, 10-nov, 15:01: «prioriza las imágenes de Apple Music sobre las de Jellyfin». */
    @Test fun applesPhotoBeforeJellyfins() = applesPhoto(jellyfinWorks = true)

    private fun applesPhoto(jellyfinWorks: Boolean) {
        // «Apple Music» here: a red picture kept as if it had been looked up already.
        val redFile = java.io.File(out, "covers/apple-red.png").also { f ->
            f.parentFile!!.mkdirs()
            val b = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
            b.eraseColor(android.graphics.Color.RED)
            f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val looks = container.appleLooks
        val memory = looks.javaClass.getDeclaredField("memory").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (memory.get(looks) as MutableMap<String, Any?>)["artist3.2:name:camila cabello"] =
            com.rubengb.kalena.data.artwork.ArtistLook(photo = com.rubengb.kalena.data.artwork.AppleArt(redFile.absolutePath, 120, 120))
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        // Jellyfin's pictures (a green one) fail or load; files (Apple's, here) load.
        val green = java.io.File(out, "covers/jellyfin-green.png").also { f ->
            val b = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
            b.eraseColor(android.graphics.Color.GREEN)
            f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.intercept.Interceptor { chain ->
                    if ((chain.request.data as? String)?.startsWith("http") == true) {
                        if (jellyfinWorks) chain.withRequest(chain.request.newBuilder().data(green).build()).proceed()
                        else coil3.request.ErrorResult(null, chain.request, java.io.IOException("no server"))
                    } else chain.proceed()
                })
            }.build(),
        )
        compose.mainClock.autoAdvance = false
        setMaterial(null) {
            Artwork(ArtworkRef("ar-celine", "t1"), contentDescription = null, modifier = Modifier.size(44.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = "Camila Cabello")
        }
        var red = 0
        for (i in 0 until 100) {
            compose.mainClock.advanceTimeBy(50); Thread.sleep(20)
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            red = (0 until bmp.width step 3).sumOf { x -> (0 until bmp.height step 3).count { y -> bmp.getPixel(x, y) == android.graphics.Color.RED } }
            bmp.recycle()
            if (red > 50) { println("Apple's photo after ${(i + 1) * 50} ms of clock"); break }
        }
        assertTrue("Apple's photo shows: $red red pixels", red > 50)
    }

    /**
     * Rubén's «Artistas top» of 10-nov, 15:51 (Aitana, Quevedo, Julie Bergan, Becky G as empty
     * circles): an artist known by their id in Jellyfin takes the photo their page found in Apple
     * Music (kept under that id), with no question by name.
     */
    @Test fun theirPagesApplePhoto() {
        val blue = java.io.File(out, "covers/apple-blue.png").also { f ->
            f.parentFile!!.mkdirs()
            val b = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
            b.eraseColor(android.graphics.Color.BLUE)
            f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val looks = container.appleLooks
        val memory = looks.javaClass.getDeclaredField("memory").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (memory.get(looks) as MutableMap<String, Any?>)["artist3.2:ar-aitana"] =
            com.rubengb.kalena.data.artwork.ArtistLook(photo = com.rubengb.kalena.data.artwork.AppleArt(blue.absolutePath, 120, 120))
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.intercept.Interceptor { chain ->
                    if ((chain.request.data as? String)?.startsWith("http") == true) coil3.request.ErrorResult(null, chain.request, java.io.IOException("no server"))
                    else chain.proceed()
                })
            }.build(),
        )
        compose.mainClock.autoAdvance = false
        setMaterial(null) {
            Artwork(ArtworkRef("ar-aitana", null), contentDescription = null, modifier = Modifier.size(64.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = "Aitana")
        }
        var blueSeen = 0
        for (i in 0 until 100) {
            compose.mainClock.advanceTimeBy(50); Thread.sleep(20)
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            blueSeen = (0 until bmp.width step 3).sumOf { x -> (0 until bmp.height step 3).count { y -> bmp.getPixel(x, y) == android.graphics.Color.BLUE } }
            bmp.recycle()
            if (blueSeen > 50) { println("their page's Apple photo after ${(i + 1) * 50} ms of clock"); break }
        }
        assertTrue("their page's Apple photo shows: $blueSeen", blueSeen > 50)
    }
}
