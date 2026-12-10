package com.rubengb.kalena.network

import com.rubengb.kalena.data.network.AuthInterceptor
import com.rubengb.kalena.data.network.ConnectionState
import com.rubengb.kalena.data.network.EndpointConfig
import com.rubengb.kalena.data.network.EndpointInterceptor
import com.rubengb.kalena.data.network.EndpointKind
import com.rubengb.kalena.data.network.EndpointManager
import com.rubengb.kalena.data.network.NetworkMode
import com.rubengb.kalena.data.network.NetworkType
import com.rubengb.kalena.data.network.VirtualHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real HTTP (MockWebServer): a request that fails on the LAN endpoint in the middle of playback
 * is transparently retried on the WAN endpoint, with the path prefix and auth header applied.
 */
class InterceptorFailoverTest {
    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var deadLan: HttpUrl
    private lateinit var wan: HttpUrl
    private val unauthorized = AtomicInteger(0)

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val closedPort = ServerSocket(0).use { it.localPort }
        deadLan = HttpUrl.Builder().scheme("http").host("127.0.0.1").port(closedPort).build()
        wan = server.url("/jellyfin")
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.shutdown()
    }

    private fun waitFor(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("condition not met in time", condition())
    }

    private fun client(manager: EndpointManager) = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor({ "MediaBrowser Client=\"Sonora\", Token=\"secret\"" }, { unauthorized.incrementAndGet() }))
        .addInterceptor(EndpointInterceptor(manager, waitForEndpointMs = 4_000))
        .connectTimeout(1, TimeUnit.SECONDS)
        .build()

    @Test
    fun failedLanRequestIsRetriedOnWan() {
        val prober = FakeProber().apply { up(deadLan); up(wan) } // LAN "looked" reachable
        val network = FakeNetwork(NetworkType.WIFI)
        val config = MutableStateFlow<EndpointConfig?>(EndpointConfig(FakeProber.SERVER_ID, deadLan, wan, NetworkMode.AUTO))
        val manager = EndpointManager(scope, network, prober, config, debounceMs = 10)
        waitFor { (manager.state.value as? ConnectionState.Connected)?.endpoint?.kind == EndpointKind.LAN }

        prober.down(deadLan) // the LAN connection dies (e.g. walking out of Wi-Fi range)
        server.enqueue(MockResponse().setBody("""{"Items":[],"TotalRecordCount":0}"""))

        val response = client(manager).newCall(Request.Builder().url("${VirtualHost.BASE_URL}Items?limit=1").build()).execute()
        assertEquals(200, response.code)
        response.close()

        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/jellyfin/Items?limit=1", recorded.path)
        assertEquals("MediaBrowser Client=\"Sonora\", Token=\"secret\"", recorded.getHeader("Authorization"))
        assertEquals(EndpointKind.WAN, (manager.state.value as ConnectionState.Connected).endpoint.kind)
    }

    @Test
    fun tokenIsNeverSentToOtherHosts() {
        val prober = FakeProber().apply { up(wan) }
        val config = MutableStateFlow<EndpointConfig?>(EndpointConfig(FakeProber.SERVER_ID, null, wan, NetworkMode.AUTO))
        val manager = EndpointManager(scope, FakeNetwork(NetworkType.CELLULAR), prober, config, debounceMs = 10)
        server.enqueue(MockResponse().setBody("ok"))
        client(manager).newCall(Request.Builder().url(server.url("/external")).build()).execute().close()
        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertNull(recorded.getHeader("Authorization"))
    }

    /** 3.6.70: a converted song's parts come relative to the server's real address (HLS). */
    @Test
    fun tokenGoesToTheActiveEndpointsOwnAddress() {
        val prober = FakeProber().apply { up(wan) }
        val config = MutableStateFlow<EndpointConfig?>(EndpointConfig(FakeProber.SERVER_ID, null, wan, NetworkMode.AUTO))
        val manager = EndpointManager(scope, FakeNetwork(NetworkType.CELLULAR), prober, config, debounceMs = 10)
        waitFor { manager.state.value is ConnectionState.Connected }
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor({ "MediaBrowser Client=\"Sonora\", Token=\"secret\"" }, { unauthorized.incrementAndGet() }, { manager.currentEndpoint() }))
            .addInterceptor(EndpointInterceptor(manager, waitForEndpointMs = 4_000))
            .build()
        server.enqueue(MockResponse().setBody("ok"))
        server.enqueue(MockResponse().setBody("ok"))
        client.newCall(Request.Builder().url(server.url("/jellyfin/Audio/1/hls1/main/0.ts")).build()).execute().close()
        assertEquals("MediaBrowser Client=\"Sonora\", Token=\"secret\"", server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Authorization"))
        // Same host and port, outside the server's path: not ours.
        client.newCall(Request.Builder().url(server.url("/external")).build()).execute().close()
        assertNull(server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Authorization"))
    }

    @Test
    fun unauthorizedResponseIsReported() {
        val prober = FakeProber().apply { up(wan) }
        val config = MutableStateFlow<EndpointConfig?>(EndpointConfig(FakeProber.SERVER_ID, null, wan, NetworkMode.AUTO))
        val manager = EndpointManager(scope, FakeNetwork(NetworkType.CELLULAR), prober, config, debounceMs = 10)
        waitFor { manager.state.value is ConnectionState.Connected }
        server.enqueue(MockResponse().setResponseCode(401))
        client(manager).newCall(Request.Builder().url("${VirtualHost.BASE_URL}Users/Me").build()).execute().close()
        assertEquals(1, unauthorized.get())
    }
}
