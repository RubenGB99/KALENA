package com.rubengb.sonora.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkType { WIFI, ETHERNET, CELLULAR, VPN, OTHER, NONE }

data class NetworkStatus(
    val type: NetworkType,
    /** Android verified Internet access on this network. LAN may work even when false. */
    val validated: Boolean,
    val metered: Boolean,
    /** Changes whenever the default network changes (e.g. Wi-Fi A -> Wi-Fi B). */
    val networkHandle: Long,
) {
    val isConnected: Boolean get() = type != NetworkType.NONE

    companion object {
        val NONE = NetworkStatus(NetworkType.NONE, validated = false, metered = false, networkHandle = 0)
    }
}

/** Source of connectivity changes. Abstracted so endpoint logic can be unit tested. */
interface NetworkStatusSource {
    val status: StateFlow<NetworkStatus>
}

/**
 * Follows Android's *default* network (the one apps actually use) through
 * [ConnectivityManager.registerDefaultNetworkCallback]. It only reports the transport; it never
 * assumes that Wi-Fi means the home server is reachable — [EndpointManager] verifies that.
 */
class NetworkMonitor(context: Context) : NetworkStatusSource {

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val _status = MutableStateFlow(initialStatus())
    override val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val caps = connectivity.getNetworkCapabilities(network)
            _status.value = toStatus(network, caps)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _status.value = toStatus(network, networkCapabilities)
        }

        override fun onLost(network: Network) {
            if (_status.value.networkHandle == network.networkHandle) {
                _status.value = NetworkStatus.NONE
            }
        }
    }

    init {
        try {
            connectivity.registerDefaultNetworkCallback(callback)
        } catch (_: RuntimeException) {
            // Extremely rare (too many callbacks). The initial status is still usable.
        }
    }

    private fun initialStatus(): NetworkStatus {
        val network = connectivity.activeNetwork ?: return NetworkStatus.NONE
        return toStatus(network, connectivity.getNetworkCapabilities(network))
    }

    private fun toStatus(network: Network, caps: NetworkCapabilities?): NetworkStatus {
        if (caps == null) return NetworkStatus.NONE
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkType.VPN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            else -> NetworkType.OTHER
        }
        return NetworkStatus(
            type = type,
            validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            networkHandle = network.networkHandle,
        )
    }
}
