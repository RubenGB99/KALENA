package com.rubengb.sonora.data.network

import okhttp3.HttpUrl

enum class EndpointKind { LAN, WAN }

enum class NetworkMode { AUTO, FORCE_LAN, FORCE_WAN }

data class EndpointCandidate(val kind: EndpointKind, val url: HttpUrl)

/** Everything needed to decide which endpoint to use. */
data class EndpointConfig(
    val serverId: String,
    val lan: HttpUrl?,
    val wan: HttpUrl?,
    val mode: NetworkMode,
)

/**
 * Pure decision logic (unit tested). Returns the endpoints to probe, in order of preference.
 *
 * - Wi-Fi / Ethernet: LAN first, WAN as fallback (Wi-Fi might be a friend's network, a hotel
 *   or a home network whose server is down).
 * - Mobile data: WAN first. LAN is still tried last because some people reach their LAN address
 *   through an always-on VPN (e.g. Tailscale); it simply times out quickly otherwise.
 * - VPN / unknown: LAN first, then WAN.
 * - Forced modes use only that endpoint.
 */
object EndpointPolicy {

    fun candidates(config: EndpointConfig, network: NetworkType): List<EndpointCandidate> {
        val lan = config.lan?.let { EndpointCandidate(EndpointKind.LAN, it) }
        val wan = config.wan?.let { EndpointCandidate(EndpointKind.WAN, it) }
        if (network == NetworkType.NONE) return emptyList()
        return when (config.mode) {
            NetworkMode.FORCE_LAN -> listOfNotNull(lan)
            NetworkMode.FORCE_WAN -> listOfNotNull(wan)
            NetworkMode.AUTO -> when (network) {
                NetworkType.CELLULAR -> listOfNotNull(wan, lan)
                NetworkType.WIFI, NetworkType.ETHERNET, NetworkType.VPN, NetworkType.OTHER -> listOfNotNull(lan, wan)
                NetworkType.NONE -> emptyList()
            }
        }
    }

    /** Probe timeout: LAN answers in milliseconds when reachable, so fail fast. */
    fun probeTimeoutMs(kind: EndpointKind): Long = when (kind) {
        EndpointKind.LAN -> 2_500L
        EndpointKind.WAN -> 6_000L
    }

    /** Whether the app should periodically retry LAN while connected through WAN. */
    fun shouldTryUpgradeToLan(config: EndpointConfig, network: NetworkType, current: EndpointKind): Boolean =
        config.mode == NetworkMode.AUTO && current == EndpointKind.WAN && config.lan != null &&
            (network == NetworkType.WIFI || network == NetworkType.ETHERNET || network == NetworkType.VPN)

    /** Server ids are GUIDs; Jellyfin prints them with and without dashes depending on the API. */
    fun sameServer(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        return a.replace("-", "").equals(b.replace("-", ""), ignoreCase = true)
    }

    /** Modes that make sense for the configured endpoints (hides impossible options). */
    fun availableModes(lan: HttpUrl?, wan: HttpUrl?): List<NetworkMode> = buildList {
        if (lan != null && wan != null) add(NetworkMode.AUTO)
        if (lan != null) add(NetworkMode.FORCE_LAN)
        if (wan != null) add(NetworkMode.FORCE_WAN)
        if (isEmpty()) add(NetworkMode.AUTO)
    }

    /** A forced mode whose endpoint was removed falls back to automatic. */
    fun effectiveMode(mode: NetworkMode, lan: HttpUrl?, wan: HttpUrl?): NetworkMode = when {
        mode == NetworkMode.FORCE_LAN && lan == null -> NetworkMode.AUTO
        mode == NetworkMode.FORCE_WAN && wan == null -> NetworkMode.AUTO
        else -> mode
    }
}
