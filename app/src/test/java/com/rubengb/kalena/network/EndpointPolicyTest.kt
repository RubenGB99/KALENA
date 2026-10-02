package com.rubengb.kalena.network

import com.rubengb.kalena.data.network.EndpointConfig
import com.rubengb.kalena.data.network.EndpointKind
import com.rubengb.kalena.data.network.EndpointPolicy
import com.rubengb.kalena.data.network.NetworkMode
import com.rubengb.kalena.data.network.NetworkType
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointPolicyTest {
    private val lan = "http://192.168.1.100:8096".toHttpUrl()
    private val wan = "https://music.example.com/jellyfin".toHttpUrl()
    private fun config(mode: NetworkMode = NetworkMode.AUTO, lan: Boolean = true, wan: Boolean = true) =
        EndpointConfig("abc", if (lan) this.lan else null, if (wan) this.wan else null, mode)

    @Test
    fun wifiPrefersLanThenWan() {
        val c = EndpointPolicy.candidates(config(), NetworkType.WIFI).map { it.kind }
        assertEquals(listOf(EndpointKind.LAN, EndpointKind.WAN), c)
    }

    @Test
    fun mobileDataPrefersWanThenLan() {
        val c = EndpointPolicy.candidates(config(), NetworkType.CELLULAR).map { it.kind }
        assertEquals(listOf(EndpointKind.WAN, EndpointKind.LAN), c)
    }

    @Test
    fun forcedModesUseOnlyThatEndpoint() {
        assertEquals(listOf(EndpointKind.LAN), EndpointPolicy.candidates(config(NetworkMode.FORCE_LAN), NetworkType.CELLULAR).map { it.kind })
        assertEquals(listOf(EndpointKind.WAN), EndpointPolicy.candidates(config(NetworkMode.FORCE_WAN), NetworkType.WIFI).map { it.kind })
    }

    @Test
    fun noNetworkMeansNoCandidates() {
        assertTrue(EndpointPolicy.candidates(config(), NetworkType.NONE).isEmpty())
    }

    @Test
    fun onlyLanConfigured() {
        assertEquals(listOf(EndpointKind.LAN), EndpointPolicy.candidates(config(wan = false), NetworkType.CELLULAR).map { it.kind })
    }

    @Test
    fun availableModesHideImpossibleOptions() {
        assertEquals(listOf(NetworkMode.FORCE_LAN), EndpointPolicy.availableModes(lan, null))
        assertEquals(listOf(NetworkMode.AUTO, NetworkMode.FORCE_LAN, NetworkMode.FORCE_WAN), EndpointPolicy.availableModes(lan, wan))
        assertEquals(NetworkMode.AUTO, EndpointPolicy.effectiveMode(NetworkMode.FORCE_WAN, lan, null))
    }

    @Test
    fun serverIdComparisonIgnoresDashesAndCase() {
        assertTrue(EndpointPolicy.sameServer("0123ABCD-0000-1111-2222-333344445555", "0123abcd000011112222333344445555"))
        assertFalse(EndpointPolicy.sameServer("aaa", "bbb"))
        assertFalse(EndpointPolicy.sameServer(null, "bbb"))
    }

    @Test
    fun upgradeToLanOnlyWhenItMakesSense() {
        assertTrue(EndpointPolicy.shouldTryUpgradeToLan(config(), NetworkType.WIFI, EndpointKind.WAN))
        assertFalse(EndpointPolicy.shouldTryUpgradeToLan(config(), NetworkType.CELLULAR, EndpointKind.WAN))
        assertFalse(EndpointPolicy.shouldTryUpgradeToLan(config(NetworkMode.FORCE_WAN), NetworkType.WIFI, EndpointKind.WAN))
    }
}
