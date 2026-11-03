package com.rubengb.kalena.data.network

import com.rubengb.kalena.core.AppError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import java.util.concurrent.atomic.AtomicLong

data class ActiveEndpoint(
    val kind: EndpointKind,
    val url: HttpUrl,
    val latencyMs: Long,
    val serverName: String?,
    val serverVersion: String?,
)

sealed interface ConnectionState {
    /** No session yet. */
    data object NotConfigured : ConnectionState

    /** The phone has no network at all. */
    data object Offline : ConnectionState

    data class Resolving(val network: NetworkType) : ConnectionState

    data class Connected(
        val endpoint: ActiveEndpoint,
        val network: NetworkType,
        /** Increases on every successful resolution; used to wait for a *new* resolution. */
        val generation: Long,
    ) : ConnectionState

    data class Unreachable(
        val network: NetworkType,
        val tried: List<EndpointKind>,
        val error: AppError,
    ) : ConnectionState
}

/**
 * Chooses and continuously validates the endpoint (LAN or WAN) used for *all* traffic.
 *
 * Triggers a new resolution when: the configuration changes, the default network changes
 * (Wi-Fi <-> mobile data, Wi-Fi A -> Wi-Fi B), a request fails with a connectivity error
 * ([reportFailure]) or the user asks to reconnect ([refresh]). Every candidate is verified with
 * the server id so a different Jellyfin (or any other device) at the same address is rejected.
 */
class EndpointManager(
    private val scope: CoroutineScope,
    networkSource: NetworkStatusSource,
    private val prober: EndpointProber,
    configFlow: Flow<EndpointConfig?>,
    private val debounceMs: Long = 600,
    val log: ConnectionLog = ConnectionLog(),
) {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.NotConfigured)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private data class RefreshRequest(val id: Int, val preserveCurrentOnFailure: Boolean)

    private val refreshTick = MutableStateFlow(RefreshRequest(0, preserveCurrentOnFailure = false))
    private val generation = AtomicLong(0)
    @Volatile private var failureReportedForGeneration = -1L
    @Volatile private var lastConfig: EndpointConfig? = null

    /** Emits only when the active endpoint URL actually changes. */
    val activeEndpoint: Flow<ActiveEndpoint?> = state
        .map { (it as? ConnectionState.Connected)?.endpoint }
        .distinctUntilChanged { a, b -> a?.url == b?.url }

    init {
        val networkKey = networkSource.status
            .map { it.type to it.networkHandle }
            .distinctUntilChanged()
        scope.launch {
            var first = true
            var lastHandledRefreshId = 0
            combine(configFlow.distinctUntilChanged(), networkKey, refreshTick) { config, network, request ->
                Triple(config, network.first, request)
            }.collectLatest { (config, networkType, request) ->
                val preserveCurrentOnFailure =
                    request.id != lastHandledRefreshId && request.preserveCurrentOnFailure
                lastHandledRefreshId = request.id
                lastConfig = config
                if (!first) delay(debounceMs) // let the network settle (DHCP, captive portal…)
                first = false
                runResolutionLoop(config, networkType, preserveCurrentOnFailure)
            }
        }
    }

    private suspend fun runResolutionLoop(
        config: EndpointConfig?,
        network: NetworkType,
        preserveCurrentOnFailure: Boolean = false,
    ) {
        if (config == null) {
            _state.value = ConnectionState.NotConfigured
            return
        }
        if (network == NetworkType.NONE) {
            log.add("Sin red en el móvil")
            _state.value = ConnectionState.Offline
            return
        }
        var retryDelay = 4_000L
        // Only the first round of a resume re-check keeps the old connection on failure: if the
        // server still does not answer after the retry, it is reported as it is.
        var preserve = preserveCurrentOnFailure
        while (true) {
            val keepCurrent = (_state.value as? ConnectionState.Connected)
            if (keepCurrent == null) _state.value = ConnectionState.Resolving(network)
            val result = resolveTolerant(config, network)
            if (result is ConnectionState.Connected) {
                _state.value = result
                // While on WAN at home, keep checking whether the LAN endpoint came back.
                if (EndpointPolicy.shouldTryUpgradeToLan(config, network, result.endpoint.kind)) {
                    upgradeLoop(config, network)
                }
                return
            }
            // On a foreground resume, a failed probe alone is not proof that a previously
            // working endpoint is dead: Wi-Fi/DNS/radio may still be waking up. Keep the current
            // connection visible while retrying, but only for this explicit refresh and only
            // while Android reports the same network. Real request failures still use
            // reportFailure(), and network changes still follow the normal resolution path.
            if (!(preserve && keepCurrent != null && keepCurrent.network == network)) {
                _state.value = result
            }
            log.add("Ninguna dirección responde; otra vez en ${retryDelay / 1000} s")
            preserve = false
            delay(retryDelay)
            // Keep checking often: a server that was briefly busy should be back in seconds.
            retryDelay = (retryDelay * 2).coerceAtMost(20_000L)
        }
    }

    /**
     * One resolution that does not mistake a slow or momentary failure for "no connection":
     * if no address answers, it waits a moment and tries again with more generous timeouts
     * (a busy Raspberry Pi, a 5G cell handover, DNS warming up…) before reporting Unreachable.
     */
    private suspend fun resolveTolerant(config: EndpointConfig, network: NetworkType): ConnectionState {
        val first = resolveOnce(config, network, timeoutFactor = 1)
        if (first !is ConnectionState.Unreachable || first.tried.isEmpty()) return first
        delay(RETRY_PAUSE_MS)
        return resolveOnce(config, network, timeoutFactor = 2)
    }

    private suspend fun upgradeLoop(config: EndpointConfig, network: NetworkType) {
        val lan = config.lan ?: return
        // Just after joining a Wi-Fi the LAN often is not routable for a few seconds, so check
        // again soon, then back off to once a minute.
        var attempt = 0
        while (true) {
            delay(UPGRADE_DELAYS.getOrElse(attempt++) { 60_000L })
            val probe = prober.probe(lan, EndpointPolicy.probeTimeoutMs(EndpointKind.LAN))
            if (probe is ProbeResult.Reachable && EndpointPolicy.sameServer(probe.info.id, config.serverId)) {
                log.add("Vuelve la de casa (${probe.latencyMs} ms): se usa esa")
                _state.value = connected(EndpointKind.LAN, lan, probe, network)
                return
            }
        }
    }

    private suspend fun resolveOnce(config: EndpointConfig, network: NetworkType, timeoutFactor: Int = 1): ConnectionState {
        val candidates = EndpointPolicy.candidates(config, network)
        if (candidates.isEmpty()) {
            return ConnectionState.Unreachable(network, emptyList(), AppError.ServerUnreachable)
        }
        var lastError: AppError = AppError.ServerUnreachable
        for (candidate in candidates) {
            val wait = EndpointPolicy.probeTimeoutMs(candidate.kind) * timeoutFactor
            val place = ConnectionLog.place(candidate.kind)
            val started = System.nanoTime()
            when (val probe = prober.probe(candidate.url, wait)) {
                is ProbeResult.Reachable -> {
                    if (EndpointPolicy.sameServer(probe.info.id, config.serverId)) {
                        log.add("Conectado por la de $place (${probe.latencyMs} ms)")
                        return connected(candidate.kind, candidate.url, probe, network)
                    }
                    log.add("La de $place responde, pero es otro servidor")
                    lastError = AppError.WrongServer
                }
                is ProbeResult.Failed -> {
                    val ms = (System.nanoTime() - started) / 1_000_000
                    log.add("La de $place no responde: ${ConnectionLog.describe(probe.detail ?: probe.error.javaClass.simpleName)} tras $ms ms (espera máx. $wait ms)")
                    lastError = probe.error
                }
            }
        }
        return ConnectionState.Unreachable(network, candidates.map { it.kind }, lastError)
    }

    private fun connected(kind: EndpointKind, url: HttpUrl, probe: ProbeResult.Reachable, network: NetworkType) =
        ConnectionState.Connected(
            endpoint = ActiveEndpoint(kind, url, probe.latencyMs, probe.info.serverName, probe.info.version),
            network = network,
            generation = generation.incrementAndGet(),
        )

    fun currentEndpoint(): HttpUrl? = (state.value as? ConnectionState.Connected)?.endpoint?.url

    fun currentGeneration(): Long = (state.value as? ConnectionState.Connected)?.generation ?: -1L

    /** Manual "reconnect": report Unreachable if all configured endpoints fail. */
    fun refresh() {
        refreshTick.update { RefreshRequest(it.id + 1, preserveCurrentOnFailure = false) }
    }

    /**
     * Re-check endpoints after returning from a long background interval without briefly
     * dropping a known-good connection if the first probes fail on a waking network.
     * A different reachable endpoint can still replace the current one.
     */
    fun refreshPreservingCurrent() {
        log.add("Kalena vuelve al frente: se comprueba la conexión")
        // A request to the current endpoint has already failed: it is suspect, so this re-check
        // must not keep it (nor replace the plain re-check that failure started).
        val suspect = (state.value as? ConnectionState.Connected)?.generation == failureReportedForGeneration
        refreshTick.update { RefreshRequest(it.id + 1, preserveCurrentOnFailure = !suspect) }
    }

    /**
     * Called by the HTTP layer when a request to [url] failed with a connectivity error.
     * Re-resolves once per generation, so a burst of failures triggers a single probe round.
     * [hard] = the address refused the connection or does not exist (it is certainly not usable
     * from here, new requests wait for the new resolution). A timeout or reset is "soft": the
     * server may just be slow, so the app stays connected while it checks in the background.
     */
    fun reportFailure(url: HttpUrl, hard: Boolean = true) {
        val current = state.value as? ConnectionState.Connected ?: return
        if (current.endpoint.url != url) return
        if (failureReportedForGeneration == current.generation) return
        failureReportedForGeneration = current.generation
        log.add("Una petición por la de ${ConnectionLog.place(current.endpoint.kind)} falló (${if (hard) "sin conexión" else "sin respuesta a tiempo"}): se vuelve a comprobar")
        if (hard) _state.value = ConnectionState.Resolving(current.network)
        refresh()
    }

    /**
     * Waits (blocking, for OkHttp threads) until an endpoint is available. Without network, or
     * with the server not answering, it gives up after a short grace period instead of making
     * every request wait the whole [timeoutMs]: screens then fall back to what is saved on the
     * phone straight away. A Wi-Fi ⇄ mobile handover (a brief "offline" blip) is still covered.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun awaitEndpointBlocking(timeoutMs: Long): HttpUrl? {
        currentEndpoint()?.let { return it }
        return runBlocking {
            withTimeoutOrNull(timeoutMs) {
                state.transformLatest<ConnectionState, HttpUrl?> { st ->
                    when (st) {
                        is ConnectionState.Connected -> emit(st.endpoint.url)
                        // Just opened, the session is still being read from the phone: a moment for
                        // it (Jorge's note of 20-oct, point 4: the first request of a screen gave up
                        // at once and showed «No se puede contactar con tu servidor»).
                        ConnectionState.NotConfigured -> {
                            delay(NOT_CONFIGURED_GRACE_MS)
                            emit(null)
                        }
                        ConnectionState.Offline -> {
                            delay(OFFLINE_GIVE_UP_MS)
                            emit(null)
                        }
                        is ConnectionState.Unreachable -> {
                            delay(UNREACHABLE_GIVE_UP_MS)
                            emit(null)
                        }
                        else -> Unit
                    }
                }.first()
            }
        }
    }

    /** Waits for a resolution newer than [afterGeneration] (used to retry a failed request). */
    fun awaitNewerEndpointBlocking(afterGeneration: Long, timeoutMs: Long): HttpUrl? = runBlocking {
        withTimeoutOrNull(timeoutMs) {
            (state.first { it is ConnectionState.Connected && it.generation > afterGeneration }
                as ConnectionState.Connected).endpoint.url
        }
    }

    /** Suspending variant for coroutines (e.g. the player waiting to resume after a network change). */
    suspend fun awaitConnected(timeoutMs: Long): ConnectionState.Connected? = withTimeoutOrNull(timeoutMs) {
        state.first { it is ConnectionState.Connected } as ConnectionState.Connected
    }

    fun lastKnownConfig(): EndpointConfig? = lastConfig

    private companion object {
        /** No network at all for this long → requests fail at once (cached data is shown). */
        const val OFFLINE_GIVE_UP_MS = 1_500L
        /** Server not answering any address for this long → same. */
        const val UNREACHABLE_GIVE_UP_MS = 3_000L
        /** No session known yet (Kalena just opened) for this long → the request gives up. */
        const val NOT_CONFIGURED_GRACE_MS = 3_000L
        /** Pause before the second, more patient, probe round. */
        const val RETRY_PAUSE_MS = 1_500L

        val UPGRADE_DELAYS = listOf(8_000L, 15_000L, 30_000L)
    }
}
