package com.rubengb.kalena.ui.material

import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Rubén, 12-nov, 14:49: an album with an animated cover, «que no haya pantallazos al entrar al
 * álbum como de estar cargando». Its header has the card's small copy under the big one; the big
 * one first stands still and, once Kalena knows the cover moves, changes to the animated file.
 * The small copy is drawn here dark (and the big one bright) to see, frame by frame, whether the
 * big one ever goes away for a moment (the small one showing: a blurred flash).
 */
class AnimatedHeaderShots : MaterialShots() {
    private fun png(name: String, r: Int, g: Int, b: Int): File {
        val f = File(out, "anim/$name.png").also { it.parentFile!!.mkdirs() }
        val bmp = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(r, g, b))
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    @Test fun theHeaderNeverFlashesWhileTheAnimatedCoverComes() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val small = png("small", 0, 90, 50)       // the card's copy (MEDIUM): dark
        val big = png("big", 0, 230, 118)         // the big still one: the first frame
        val webp = File(out, "anim/anim.webp").also { f -> javaClass.classLoader!!.getResourceAsStream("anim.webp")!!.use { i -> f.outputStream().use { i.copyTo(it) } } }
        val requested = java.util.Collections.synchronizedList(mutableListOf<String>())
        // Pictures «from Jellyfin»: by the size asked for.
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.gif.AnimatedImageDecoder.Factory())
                add(coil3.intercept.Interceptor { chain ->
                    val url = chain.request.data as? String
                    if (url != null) requested += url
                    val f = when {
                        url == null || !url.contains("Items/zz_anim/") -> null
                        url.contains("maxWidth=400") || url.contains("maxWidth=160") -> small
                        url.contains("maxWidth=") -> big
                        else -> webp
                    }
                    if (f != null) chain.withRequest(chain.request.newBuilder().data(f).build()).proceed() else chain.proceed()
                })
            }.build(),
        )
        // Kalena does not know yet that it moves: it asks Jellyfin (the first bytes), which answers
        // a moment later.
        val asked = mutableListOf<Long>()
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            asked += System.currentTimeMillis()
            Thread.sleep(300)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(206).message("")
                .body(webp.readBytes().toResponseBody()).build()
        }.build()
        val f = com.rubengb.kalena.di.AppContainer::class.java.getDeclaredField("animatedCovers").apply { isAccessible = true }
        f.set(container, com.rubengb.kalena.data.artwork.AnimatedCovers(client, null))
        // The card's copy was seen before (in memory, as after a list).
        val cover = ArtworkRef("zz_anim", "t1")
        setMaterial(0xFF00E676.toInt()) {
            MaterialCollectionPage(
                title = "Animada", who = "Alguien", meta = "Álbum · 2026", cover = cover, localCover = null,
                songs = emptyList(), onBack = {}, onPlay = {}, onShuffle = {}, onWho = null,
                menu = emptyList(), contentPadding = PaddingValues(bottom = 120.dp), onAlbumPage = true,
            )
        }
        val d = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        val statusTop = 0f
        val cx = 200f * d
        val cy = (statusTop + com.rubengb.kalena.ui.navigation.COLLECTION_COVER_DP / 2f + 40f) * d
        val seen = ArrayList<String>()
        for (k in 0 until 120) {
            Thread.sleep(16)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeBy(16)
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            val c = bmp.getPixel(cx.toInt(), cy.toInt())
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            seen += when {
                g > 200 && r < 60 && b in 80..160 -> "big"
                g in 60..120 && r < 40 && b < 80 -> "small"
                b > 180 || r > 180 -> "moving"
                else -> "other($r,$g,$b)"
            }
            if (System.getProperty("shots") != null && k % 10 == 0) shot("anim_header_%03d".format(k))
            bmp.recycle()
        }
        File(out, "anim_header.txt").writeText(seen.joinToString("\n") + "\n---\n" + requested.joinToString("\n"))
        val firstBig = seen.indexOfFirst { it == "big" || it == "moving" }
        assertTrue("the big one shows: $seen", firstBig >= 0)
        // Once the big one (or the animation) shows, the small one never shows again.
        val back = seen.drop(firstBig).withIndex().filter { it.value == "small" || it.value.startsWith("other") }.map { it.index + firstBig }
        assertTrue("never back to the small copy or nothing after the big one: frames $back of ${seen.joinToString()}", back.isEmpty())
        assertTrue("Jellyfin was asked whether it moves: $asked", asked.isNotEmpty())
        // And the header did change to the animated file (asked without a size) on the way.
        assertTrue("the animated file was asked for: $requested", requested.any { it.contains("Items/zz_anim/") && !it.contains("maxWidth=") })
    }
}
