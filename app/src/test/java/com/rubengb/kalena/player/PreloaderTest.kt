package com.rubengb.kalena.player

import android.app.Application
import android.os.Looper
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.network.NetworkStatus
import com.rubengb.kalena.data.network.NetworkStatusSource
import com.rubengb.kalena.data.network.NetworkType
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.player.cache.CachingDataSources
import com.rubengb.kalena.player.cache.MediaCaches
import com.rubengb.kalena.player.cache.Preloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** 3.19.15: the three songs coming up are kept ahead, in order, also converted ones and after a cut. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PreloaderTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    private val body = ByteArray(200_000) { (it % 251).toByte() }
    @Volatile private var cutOnce = false
    /** Whether it says its length (an original) or not (converted). */
    @Volatile private var whole = true
    private lateinit var server: MockWebServer
    private lateinit var exo: ExoPlayer
    private lateinit var player: Player
    private lateinit var caches: MediaCaches
    private lateinit var settings: SettingsRepository
    private val status = MutableStateFlow(NetworkStatus(NetworkType.WIFI, true, false, 1L))
    private val network = object : NetworkStatusSource { override val status = this@PreloaderTest.status }
    private val swapped = mutableListOf<Pair<MediaItem, MediaItem>>()

    @Before
    fun setUp() {
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    asked += request.path.orEmpty()
                    // Converted: Jellyfin does not say how long it is, and gives it whole again after a cut.
                    if (cutOnce) {
                        cutOnce = false
                        return (if (whole) MockResponse().setBody(Buffer().write(body)) else MockResponse().setChunkedBody(Buffer().write(body), 8_192)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                    }
                    return MockResponse().setChunkedBody(Buffer().write(body), 8_192)
                }
            }
            start()
        }
        settings = SettingsRepository(app, scope, JellyfinJson.instance)
        caches = MediaCaches(app, settings, scope)
        exo = ExoPlayer.Builder(app).build()
        player = object : ForwardingPlayer(exo) {
            override fun getPlaybackState() = Player.STATE_READY
            override fun getDuration() = 200_000L
            override fun getCurrentPosition() = 0L
            override fun getBufferedPosition() = 60_000L
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
        exo.release()
        caches.autoCache.release()
        caches.offlineCache.release()
        server.shutdown()
    }

    private fun original(id: String) = MediaItem.Builder().setMediaId(id).setUri(server.url("/$id").toString()).setCustomCacheKey("orig:$id").build()
    private fun parts(id: String) = MediaItem.Builder().setMediaId(id).setUri(server.url("/hls/$id").toString()).setCustomCacheKey("aac256000:$id").build()

    private fun preloader() = Preloader(
        player, caches, CachingDataSources(caches, settings, OkHttpDataSource.Factory(okhttp3.OkHttpClient())), settings, network, scope,
        converted = { it.takeIf { i -> i.localConfiguration!!.customCacheKey!!.startsWith("aac") }?.buildUpon()?.setUri(server.url("/mp3/${it.mediaId}").toString())?.setCustomCacheKey("dl256000:${it.mediaId}")?.build() },
        onConverted = { from, to ->
            // Asked again for one already in its place: nothing to do, as PlaybackService.
            (0 until exo.mediaItemCount).firstOrNull { exo.getMediaItemAt(it).localConfiguration?.uri == from.localConfiguration?.uri }?.let { at ->
                swapped += from to to
                replaceKeepingOrder(exo, at, to)
            }
        },
    )

    private fun until(ms: Long = 20_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!done() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            Thread.sleep(10)
        }
        assertTrue(done())
    }

    @Test
    fun theThreeComingUpAreKeptInOrderAndNoMore() {
        exo.setMediaItems(listOf("a", "b", "c", "d", "e").map(::original))
        preloader().update()
        until { caches.isAvailableLocally("orig:d") }
        repeat(30) { shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS); Thread.sleep(5) }
        assertEquals(listOf("/b", "/c", "/d"), asked.toList())
        assertFalse(caches.isAvailableLocally("orig:e"))
    }

    @Test
    fun aCutHalfwayGoesOnByItself() = cut(true)

    @Test
    fun aCutHalfwayOfAConvertedOneIsNeverTakenForItsEnd() = cut(false)

    private fun cut(length: Boolean) {
        whole = length
        cutOnce = true
        exo.setMediaItems(listOf("a", "b").map(::original))
        preloader().update()
        until { caches.isAvailableLocally("orig:b") }
        assertTrue(asked.size >= 2)
        assertEquals(body.size.toLong(), caches.autoLength("orig:b"))
        val kept = java.io.ByteArrayOutputStream()
        caches.autoCache.getCachedSpans("orig:b").sortedBy { it.position }.forEach { kept.write(it.file!!.readBytes()) }
        assertTrue(kept.toByteArray().contentEquals(body))
    }

    @Test
    fun aConvertedOneTakesItsPlaceAlsoShuffled() {
        exo.setMediaItems(listOf("a", "b", "c", "d", "e", "f").map(::parts))
        exo.shuffleModeEnabled = true
        exo.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(intArrayOf(0, 4, 2, 5, 1, 3), 7))
        val before = shuffledIndices(exo)
        preloader().update()
        until { swapped.size == 3 }
        assertEquals(before, shuffledIndices(exo))
        assertEquals(listOf("/mp3/e", "/mp3/c", "/mp3/f"), asked.toList())
        assertEquals("dl256000:e", exo.getMediaItemAt(4).localConfiguration!!.customCacheKey)
        assertEquals("aac256000:b", exo.getMediaItemAt(1).localConfiguration!!.customCacheKey)
    }

    @Test
    fun withMobileDataItKeepsToTheSetting() {
        status.value = NetworkStatus(NetworkType.CELLULAR, true, true, 2L)
        kotlinx.coroutines.runBlocking { settings.update { it.copy(preloadOnMobile = false) } }
        until { !settings.current.preloadOnMobile }
        exo.setMediaItems(listOf("a", "b").map(::original))
        preloader().update()
        repeat(20) { shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS); Thread.sleep(5) }
        assertTrue(asked.isEmpty())
    }

    @Test
    fun bigFilesDoNotPushEachOtherOut() {
        val mb = 1024L * 1024
        assertTrue(Preloader.fits(emptyList(), 128 * mb))
        assertFalse(Preloader.fits(listOf(50 * mb), 128 * mb))
        assertTrue(Preloader.fits(listOf(50 * mb, 60 * mb), 2048 * mb))
    }
}
