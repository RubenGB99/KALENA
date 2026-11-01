package com.rubengb.kalena.network

import com.rubengb.kalena.data.network.ConnectionState
import com.rubengb.kalena.data.network.EndpointConfig
import com.rubengb.kalena.data.network.EndpointKind
import com.rubengb.kalena.data.network.EndpointManager
import com.rubengb.kalena.data.network.NetworkMode
import com.rubengb.kalena.data.network.NetworkType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Network change scenarios (virtual time): Wi-Fi ⇄ mobile data, server unreachable, a different
 * network with the same address, loss and recovery of connectivity.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EndpointManagerTest {
    private val lan = "http://192.168.1.100:8096".toHttpUrl()
    private val wan = "https://music.example.com/jellyfin".toHttpUrl()

    private fun TestScope.manager(
        network: FakeNetwork,
        prober: FakeProber,
        mode: NetworkMode = NetworkMode.AUTO,
    ): EndpointManager {
        val config = MutableStateFlow<EndpointConfig?>(EndpointConfig(FakeProber.SERVER_ID, lan, wan, mode))
        return EndpointManager(backgroundScope, network, prober, config, debounceMs = 100)
    }

    private fun TestScope.settle(ms: Long = 200) {
        runCurrent()
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun EndpointManager.connectedKind(): EndpointKind? = (state.value as? ConnectionState.Connected)?.endpoint?.kind

    @Test
    fun wifiAtHomeUsesLan() = runTest {
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())
    }

    @Test
    fun wifiWithoutServerFallsBackToWan() = runTest {
        val prober = FakeProber().apply { up(wan) } // Wi-Fi away from home / server off
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())
    }

    @Test
    fun theLogSaysWhichAddressFailedWithoutTheAddress() = runTest {
        // Jorge's review of 2.57.0: «Últimos intentos de conexión» in Ajustes.
        val prober = FakeProber().apply { up(wan) }
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle()
        val lines = m.log.entries.value.map { it.text }
        assertTrue(lines.any { it.startsWith("La de casa no responde") })
        assertTrue(lines.first().startsWith("Conectado por la de exterior"))
        assertTrue(lines.none { "192.168" in it || "example.com" in it })
    }

    @Test
    fun anotherServerAtTheSameLanAddressIsRejected() = runTest {
        val prober = FakeProber().apply {
            up(lan, serverId = "ffffffffffffffffffffffffffffffff")
            up(wan)
        }
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())
    }

    @Test
    fun wifiToMobileDataSwitchesToWan() = runTest {
        val network = FakeNetwork(NetworkType.WIFI)
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(network, prober)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())

        // Leaving home: Wi-Fi drops, mobile data takes over, LAN is no longer reachable.
        prober.down(lan)
        network.switchTo(NetworkType.CELLULAR)
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())
    }

    @Test
    fun mobileDataToWifiSwitchesToLan() = runTest {
        val network = FakeNetwork(NetworkType.CELLULAR)
        val prober = FakeProber().apply { up(wan) }
        val m = manager(network, prober)
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())

        prober.up(lan)
        network.switchTo(NetworkType.WIFI)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())
    }

    @Test
    fun lossAndRecoveryOfConnectivity() = runTest {
        val network = FakeNetwork(NetworkType.WIFI)
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(network, prober)
        settle()
        network.switchTo(NetworkType.NONE)
        settle()
        assertTrue(m.state.value is ConnectionState.Offline)

        network.switchTo(NetworkType.WIFI)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())
    }

    @Test
    fun unreachableServerIsRetriedUntilItComesBack() = runTest {
        val prober = FakeProber()
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle(2_000) // two probe rounds (the second after a short pause)
        assertTrue(m.state.value is ConnectionState.Unreachable)

        prober.up(lan)
        settle(6_000) // next retry after 4 s
        assertEquals(EndpointKind.LAN, m.connectedKind())
    }

    @Test
    fun momentaryFailureIsNotReportedAsUnreachable() = runTest {
        val prober = FakeProber() // e.g. the server answers late for a moment
        val m = manager(FakeNetwork(NetworkType.CELLULAR), prober)
        settle(500)
        assertTrue("still resolving, not offline: ${m.state.value}", m.state.value is ConnectionState.Resolving)

        prober.up(wan)
        settle(2_000)
        assertEquals(EndpointKind.WAN, m.connectedKind())
    }

    @Test
    fun slowRequestKeepsTheConnection() = runTest {
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle()
        val generation = m.currentGeneration()

        m.reportFailure(lan, hard = false) // a timeout: the server may only be slow
        runCurrent()
        assertTrue("stays connected while re-checking", m.state.value is ConnectionState.Connected)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())
        assertTrue(m.currentGeneration() > generation)
    }

    @Test
    fun requestFailureTriggersReResolution() = runTest {
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())
        val generation = m.currentGeneration()

        prober.down(lan) // e.g. the home server became unreachable mid-song
        m.reportFailure(lan)
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())
        assertTrue(m.currentGeneration() > generation)
    }

    @Test
    fun backOnLanWhenItBecomesReachableAgain() = runTest {
        val prober = FakeProber().apply { up(wan) }
        val m = manager(FakeNetwork(NetworkType.WIFI), prober)
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())

        prober.up(lan)
        settle(61_000)
        assertEquals(EndpointKind.LAN, m.connectedKind())
    }

    @Test
    fun refreshReprobesEndpointsWithoutANetworkChange() = runTest {
        val network = FakeNetwork(NetworkType.WIFI)
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(network, prober)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())

        // Simulate the endpoint going stale while Android still reports the same Wi-Fi.
        prober.down(lan)
        m.refresh()
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())
    }

    @Test
    fun resumeRefreshKeepsConnectionDuringTransientProbeFailureAndRecovers() = runTest {
        val network = FakeNetwork(NetworkType.WIFI)
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(network, prober)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())

        // The network is waking up after backgrounding: neither probe answers briefly.
        prober.down(lan)
        prober.down(wan)
        m.refreshPreservingCurrent()
        settle(500)
        assertEquals(
            "a transient resume probe failure must not flash the app into Unreachable",
            EndpointKind.LAN,
            m.connectedKind(),
        )

        // The WAN recovers while the LAN remains unreachable; resolution must switch normally.
        prober.up(wan)
        settle(6_000)
        assertEquals(EndpointKind.WAN, m.connectedKind())
    }

    @Test
    fun refreshWhenLanIsStillHealthyKeepsTheSameEndpoint() = runTest {
        val network = FakeNetwork(NetworkType.WIFI)
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(network, prober)
        settle()
        val endpointBeforeRefresh = m.currentEndpoint()
        assertEquals(lan, endpointBeforeRefresh)

        // Returning from background does not necessarily mean the route changed.
        // If LAN is still healthy, re-resolution must keep the same selected URL.
        m.refresh()
        settle()
        assertEquals(endpointBeforeRefresh, m.currentEndpoint())
        assertEquals(EndpointKind.LAN, m.connectedKind())
    }

    @Test
    fun resumeRefreshReportsUnreachableWhenTheServerStaysDown() = runTest {
        val network = FakeNetwork(NetworkType.WIFI)
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(network, prober)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())

        // The server went down while the app was in the background and does not come back:
        // only the first round keeps the old connection; after the retry it is reported.
        prober.down(lan)
        prober.down(wan)
        m.refreshPreservingCurrent()
        settle(30_000)
        assertTrue(
            "a server that stays down must not be shown as connected forever",
            m.state.value is ConnectionState.Unreachable,
        )
    }

    @Test
    fun resumeRefreshDoesNotKeepAnEndpointARequestAlreadyFailedOn() = runTest {
        val network = FakeNetwork(NetworkType.WIFI)
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(network, prober)
        settle()
        assertEquals(EndpointKind.LAN, m.connectedKind())

        // A request timed out (soft failure: still Connected), then the app comes back to the
        // foreground before that re-check ends: the resume re-check must not keep the suspect LAN.
        prober.down(lan)
        m.reportFailure(lan, hard = false)
        m.refreshPreservingCurrent()
        settle(6_000)
        assertEquals(EndpointKind.WAN, m.connectedKind())

        prober.down(wan)
        m.reportFailure(wan, hard = false)
        m.refreshPreservingCurrent()
        settle(30_000)
        assertTrue(m.state.value is ConnectionState.Unreachable)
    }

    @Test
    fun forcedWanIgnoresLan() = runTest {
        val prober = FakeProber().apply { up(lan); up(wan) }
        val m = manager(FakeNetwork(NetworkType.WIFI), prober, NetworkMode.FORCE_WAN)
        settle()
        assertEquals(EndpointKind.WAN, m.connectedKind())
    }
}
