package com.rubengb.sonora.network

import com.rubengb.sonora.core.AppError
import com.rubengb.sonora.data.jellyfin.dto.PublicSystemInfo
import com.rubengb.sonora.data.network.EndpointProber
import com.rubengb.sonora.data.network.NetworkStatus
import com.rubengb.sonora.data.network.NetworkStatusSource
import com.rubengb.sonora.data.network.NetworkType
import com.rubengb.sonora.data.network.ProbeResult
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/** Simulated connectivity: tests switch between Wi-Fi, mobile data and no network. */
class FakeNetwork(initial: NetworkType) : NetworkStatusSource {
    private var handle = 1L
    override val status = MutableStateFlow(NetworkStatus(initial, validated = true, metered = false, networkHandle = handle))

    fun switchTo(type: NetworkType) {
        handle++
        status.value = if (type == NetworkType.NONE) NetworkStatus.NONE
        else NetworkStatus(type, validated = true, metered = type == NetworkType.CELLULAR, networkHandle = handle)
    }
}

/** Server reachability per endpoint, with the server id each one answers. */
class FakeProber : EndpointProber {
    val reachable = ConcurrentHashMap<String, String>() // url -> serverId
    val probes = mutableListOf<String>()

    fun up(url: HttpUrl, serverId: String = SERVER_ID) {
        reachable[url.toString()] = serverId
    }

    fun down(url: HttpUrl) {
        reachable.remove(url.toString())
    }

    override suspend fun probe(endpoint: HttpUrl, timeoutMs: Long): ProbeResult {
        synchronized(probes) { probes += endpoint.toString() }
        val id = reachable[endpoint.toString()] ?: return ProbeResult.Failed(AppError.ServerUnreachable)
        return ProbeResult.Reachable(PublicSystemInfo(serverName = "Casa", version = "12.1.0", id = id), latencyMs = 5)
    }

    companion object {
        const val SERVER_ID = "0123abcd000011112222333344445555"
    }
}
