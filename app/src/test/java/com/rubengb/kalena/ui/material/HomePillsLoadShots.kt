package com.rubengb.kalena.ui.material

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.data.network.VirtualHost
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.di.kalenaImageLoader
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.home.QuickAccessGrid
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * Rubén, 10-nov: «que salga la foto rápido… al abrir Kalena, en Inicio, en las píldoras… siempre,
 * aunque ya lo haya visto». Inicio's pills drawn by the real code with Kalena's real picture loader
 * (`kalenaImageLoader`), against a «Jellyfin» that takes [SERVER_MS] for each picture. Twice: the
 * first time ever, and again as on opening Kalena once more (a new loader: empty memory, the same
 * disk). Measured: how many pictures are asked of the server and how long until every pill has
 * its cover.
 */
class HomePillsLoadShots : MaterialShots() {
    private val server = MockWebServer()
    private val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val hues = listOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f)

    @After fun stop() = server.close()

    private fun png(hue: Float, side: Int = 160): ByteArray {
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        b.eraseColor(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun startServer() {
        val bodies = hues.mapIndexed { i, h -> "al$i" to png(h) }.toMap()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath + "?" + request.url.encodedQuery
                asked += path
                val id = request.url.encodedPath.substringAfter("/Items/").substringBefore('/')
                val body = bodies[id] ?: return MockResponse.Builder().code(404).build()
                return MockResponse.Builder().code(200).addHeader("Content-Type", "image/png")
                    .body(Buffer().write(body)).headersDelay(SERVER_MS, TimeUnit.MILLISECONDS).build()
            }
        }
        server.start()
    }

    private fun loader(dir: File): coil3.ImageLoader {
        val base = server.url("/")
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val r = chain.request()
            chain.proceed(if (VirtualHost.isVirtual(r.url)) r.newBuilder().url(VirtualHost.rewrite(r.url, base)).build() else r)
        }.build()
        return kalenaImageLoader(ApplicationProvider.getApplicationContext<Application>(), { client }, dir)
    }

    /** As Inicio builds them: albums first, then an artist and a playlist (LibraryRepository.homeFeed). */
    private val items = hues.indices.map { i ->
        when (i) {
            6 -> QuickItem("al$i", ContextType.ARTIST, "Artista $i", "Artista", ArtworkRef("al$i", "tag$i"))
            7 -> QuickItem("al$i", ContextType.PLAYLIST, "Playlist $i", "Playlist", ArtworkRef("al$i", "tag$i"))
            else -> QuickItem("al$i", ContextType.ALBUM, "Álbum $i", "Artista", ArtworkRef("al$i", "tag$i"))
        }
    }

    /** How many pills show their own colour now. */
    private fun shown(): Int {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val found = BooleanArray(hues.size)
        for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
            val c = bmp.getPixel(x, y)
            val hsv = FloatArray(3); android.graphics.Color.colorToHSV(c, hsv)
            if (hsv[1] > 0.9f && hsv[2] > 0.9f) {
                val i = hues.indexOfFirst { kotlin.math.abs(it - hsv[0]) < 4f || kotlin.math.abs(it - hsv[0]) > 356f }
                if (i >= 0) found[i] = true
            }
        }
        return found.count { it }
    }

    /**
     * Frames (16 ms each, the clock moved by hand) until every pill has its whole cover, and the
     * real time that took. Pictures in memory are drawn by Coil within the frames; pictures read
     * from disk or the server arrive from other threads in real time.
     */
    private fun untilAllShown(label: String): Long {
        compose.mainClock.autoAdvance = false
        val t0 = System.nanoTime()
        var last = -1
        var frame = 0
        while (true) {
            frame++
            compose.mainClock.advanceTimeBy(16)
            val n = shown()
            val ms = (System.nanoTime() - t0) / 1_000_000
            if (n != last) { println("$label: $n/${hues.size} covers at frame $frame ($ms ms)"); last = n }
            if (n == hues.size || ms > 15_000) { compose.mainClock.autoAdvance = true; return frame.toLong() }
            Thread.sleep(16)
        }
    }

    /**
     * A while on Inicio once the covers are there, for the pills' colours to be read too (the new
     * Material, 16-nov: each pill in its cover's colour, from its small picture, a request of its
     * own). Leaving at once, a colour not yet read is asked again next time; on a phone Inicio stays
     * longer than the 0 ms the test waited.
     */
    private fun coloursRead() = repeat(60) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(16) }

    @Test fun pillsOnOpeningKalenaAgain() {
        startServer()
        val disk = File(out, "image-cache-test").also { it.deleteRecursively() }
        var run by mutableStateOf(0)
        coil3.SingletonImageLoader.setUnsafe(loader(disk))
        setMaterial(0xFF3D7F7E.toInt()) {
            if (run % 2 == 1) QuickAccessGrid(items, 2, null) {}
        }
        // The first time ever.
        run = 1
        val first = untilAllShown("first time")
        coloursRead()
        val firstAsked = asked.size
        // Back to Inicio with Kalena still open (the same loader: in memory).
        run = 2
        compose.waitForIdle()
        run = 3
        untilAllShown("in memory")
        // Kalena opened again: nothing on screen, a new loader (empty memory), the same disk.
        run = 4
        compose.waitForIdle()
        coil3.SingletonImageLoader.setUnsafe(loader(disk))
        asked.clear()
        run = 5
        val again = untilAllShown("opened again")
        coloursRead()
        val againAsked = asked.size
        println("RESULT first: $firstAsked pictures asked, all shown at frame $first; opened again: ${asked.size} asked ${asked.take(3)}, all shown at frame $again")
        // Once more, now with Kalena reading the pills' covers ahead as it opens (KalenaApp).
        run = 6
        compose.waitForIdle()
        val warmed = loader(disk)
        coil3.SingletonImageLoader.setUnsafe(warmed)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val read = kotlinx.coroutines.runBlocking {
            com.rubengb.kalena.data.artwork.ArtworkPrefetch.warm(
                ctx, warmed, items.mapNotNull { it.artwork }, com.rubengb.kalena.ui.components.ArtSize.SMALL.px,
                software = items.filter { it.kind == ContextType.ARTIST }.mapNotNull { it.artwork }.toSet(),
            )
        }
        // Proof that they are served from memory: the disk copies are gone now.
        @OptIn(coil3.annotation.ExperimentalCoilApi::class)
        warmed.diskCache?.clear()
        asked.clear()
        run = 7
        val ahead = untilAllShown("read ahead")
        println("RESULT read ahead: $read covers read from the phone, ${asked.size} asked (disk emptied: all from memory), all shown at frame $ahead")
        org.junit.Assert.assertEquals("read ahead: nothing asked of the server", 0, asked.size)
        org.junit.Assert.assertEquals("opened again: nothing asked of the server", 0, againAsked)
        shot("pills_loaded")
    }

    companion object {
        /** What Jellyfin takes for a picture, here: a resized cover over the home connection. */
        const val SERVER_MS = 400L
    }
}
