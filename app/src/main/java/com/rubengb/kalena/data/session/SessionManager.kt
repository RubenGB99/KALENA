package com.rubengb.kalena.data.session

import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.AppException
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.jellyfin.DeviceIdentity
import com.rubengb.kalena.data.jellyfin.dto.AuthenticateByNameRequest
import com.rubengb.kalena.data.jellyfin.dto.AuthenticationResult
import com.rubengb.kalena.data.network.EndpointPolicy
import com.rubengb.kalena.data.network.EndpointProber
import com.rubengb.kalena.data.network.NetworkStatusSource
import com.rubengb.kalena.data.network.NetworkType
import com.rubengb.kalena.data.network.ProbeResult
import com.rubengb.kalena.data.network.VirtualHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

sealed interface SessionState {
    data object Loading : SessionState
    data object LoggedOut : SessionState
    data class Active(val session: StoredSession) : SessionState
    /** Token rejected by the server: ask only for the password again. */
    data class Expired(val session: StoredSession) : SessionState
}

data class LoginResult(val warning: String?)

/**
 * Owns authentication. The password is used once to obtain a token and is then discarded;
 * the token is kept in memory and persisted encrypted by [SessionStore].
 */
class SessionManager(
    private val scope: CoroutineScope,
    private val store: SessionStore,
    private val identity: DeviceIdentity,
    private val prober: EndpointProber,
    private val network: NetworkStatusSource,
    private val bareClient: OkHttpClient,
    private val json: Json,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    @Volatile
    var token: String? = null
        private set

    private val logoutListeners = mutableListOf<suspend () -> Unit>()

    init {
        scope.launch {
            val stored = store.current()
            token = stored?.token
            _state.value = when {
                stored == null -> SessionState.LoggedOut
                stored.token == null -> SessionState.Expired(stored)
                else -> SessionState.Active(stored)
            }
        }
    }

    fun authorizationHeader(): String = identity.authorizationHeader(token)

    fun addLogoutListener(listener: suspend () -> Unit) {
        logoutListeners += listener
    }

    fun activeSession(): StoredSession? = (state.value as? SessionState.Active)?.session

    @Volatile private var checking = false

    /**
     * Called by the HTTP layer on 401. Not every 401 means the session is over (Jorge, 8-dic: a
     * song only in 360 Reality Audio, asked converted, logged him out): Jellyfin is asked who we
     * are first, and only a 401 to that ends the session. No answer (no network) keeps it.
     */
    fun onUnauthorized() {
        if (state.value !is SessionState.Active || checking) return
        checking = true
        scope.launch(Dispatchers.IO) {
            try {
                if (tokenRejected() == true) expire()
            } finally {
                checking = false
            }
        }
    }

    private fun expire() {
        val current = state.value as? SessionState.Active ?: return
        token = null
        _state.value = SessionState.Expired(current.session.copy(token = null))
        scope.launch { store.invalidateToken() }
    }

    /** True when Jellyfin says the token is no good (401 to «Users/Me»), false when it is, null when unknown. */
    private fun tokenRejected(): Boolean? {
        val session = activeSession() ?: return null
        for (base in listOfNotNull(session.lanUrl, session.wanUrl)) {
            val url = runCatching { (base.trimEnd('/') + "/Users/Me").toHttpUrl() }.getOrNull() ?: continue
            val request = Request.Builder().url(url).header("Authorization", authorizationHeader()).get().build()
            val code = runCatching {
                bareClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build().newCall(request).execute().use { it.code }
            }.getOrNull() ?: continue
            if (code == 401) return true
            if (code in 200..299) return false
        }
        return null
    }

    suspend fun login(lanInput: String, wanInput: String, username: String, password: String): Outcome<LoginResult> =
        withContext(Dispatchers.IO) {
            try {
                val lan = parseOptional(lanInput)
                val wan = parseOptional(wanInput)
                if (lan == null && wan == null) throw AppException(AppError.InvalidUrl)
                if (username.isBlank()) throw AppException(AppError.InvalidCredentials)

                val (lanProbe, wanProbe) = probeBoth(lan, wan)
                val lanId = (lanProbe as? ProbeResult.Reachable)?.info?.id
                val wanId = (wanProbe as? ProbeResult.Reachable)?.info?.id
                if (lanId != null && wanId != null && !EndpointPolicy.sameServer(lanId, wanId)) {
                    throw AppException(AppError.WrongServer)
                }

                val preferWan = network.status.value.type == NetworkType.CELLULAR
                val ordered = if (preferWan) listOf(wan to wanProbe, lan to lanProbe) else listOf(lan to lanProbe, wan to wanProbe)
                val (endpoint, probe) = ordered.firstOrNull { it.first != null && it.second is ProbeResult.Reachable }
                    ?: throw AppException(
                        (ordered.firstNotNullOfOrNull { it.second as? ProbeResult.Failed })?.error ?: AppError.ServerUnreachable
                    )
                val info = (probe as ProbeResult.Reachable).info

                val auth = authenticate(endpoint!!, username.trim(), password)
                val accessToken = auth.accessToken ?: throw AppException(AppError.InvalidCredentials)
                val user = auth.user ?: throw AppException(AppError.InvalidCredentials)
                val serverId = auth.serverId ?: info.id ?: throw AppException(AppError.NotJellyfin)

                val session = StoredSession(
                    serverId = serverId,
                    serverName = info.serverName,
                    userId = user.id,
                    userName = user.name ?: username.trim(),
                    lanUrl = lan?.let(VirtualHost::display),
                    wanUrl = wan?.let(VirtualHost::display),
                    token = accessToken,
                )
                store.save(session)
                token = accessToken
                _state.value = SessionState.Active(session)

                val unverified = listOfNotNull(
                    if (lan != null && lanProbe !is ProbeResult.Reachable) "LAN" else null,
                    if (wan != null && wanProbe !is ProbeResult.Reachable) "WAN" else null,
                )
                val warning = if (unverified.isEmpty()) null
                else "No se ha podido comprobar la dirección ${unverified.joinToString(" y ")} desde esta red. " +
                    "Se volverá a comprobar automáticamente al cambiar de red."
                Outcome.Success(LoginResult(warning))
            } catch (e: AppException) {
                Outcome.Failure(e.error)
            } catch (e: Exception) {
                Outcome.Failure(AppError.from(e))
            }
        }

    /** Re-login after the token expired, keeping server and user. */
    suspend fun reauthenticate(password: String): Outcome<LoginResult> {
        val expired = (state.value as? SessionState.Expired)?.session ?: return Outcome.Failure(AppError.Unknown)
        return login(expired.lanUrl.orEmpty(), expired.wanUrl.orEmpty(), expired.userName, password)
    }

    /** Changes LAN/WAN addresses, verifying that reachable ones belong to the same server. */
    suspend fun updateEndpoints(lanInput: String, wanInput: String): Outcome<String?> = withContext(Dispatchers.IO) {
        val session = activeSession() ?: return@withContext Outcome.Failure(AppError.SessionExpired)
        try {
            val lan = parseOptional(lanInput)
            val wan = parseOptional(wanInput)
            if (lan == null && wan == null) throw AppException(AppError.InvalidUrl)
            val (lanProbe, wanProbe) = probeBoth(lan, wan)
            for (probe in listOf(lanProbe, wanProbe)) {
                if (probe is ProbeResult.Reachable && !EndpointPolicy.sameServer(probe.info.id, session.serverId)) {
                    throw AppException(AppError.WrongServer)
                }
            }
            val lanText = lan?.let(VirtualHost::display)
            val wanText = wan?.let(VirtualHost::display)
            store.updateEndpoints(lanText, wanText)
            val updated = session.copy(lanUrl = lanText, wanUrl = wanText)
            _state.value = SessionState.Active(updated)
            val unverified = listOfNotNull(
                if (lan != null && lanProbe !is ProbeResult.Reachable) "LAN" else null,
                if (wan != null && wanProbe !is ProbeResult.Reachable) "WAN" else null,
            )
            Outcome.Success(
                if (unverified.isEmpty()) null
                else "Guardado. No se ha podido comprobar ${unverified.joinToString(" y ")} desde la red actual."
            )
        } catch (e: AppException) {
            Outcome.Failure(e.error)
        } catch (e: Exception) {
            Outcome.Failure(AppError.from(e))
        }
    }

    /** Best-effort server logout, then wipes all local session data. */
    suspend fun logout(serverLogout: suspend () -> Unit) {
        try {
            serverLogout()
        } catch (_: Exception) {
            // Server unreachable: the local session is removed anyway.
        }
        for (listener in logoutListeners) {
            try { listener() } catch (_: Exception) { }
        }
        token = null
        store.clear()
        _state.value = SessionState.LoggedOut
    }

    /** Forgets an expired session entirely (to log in as someone else / another server). */
    suspend fun forget() {
        for (listener in logoutListeners) {
            try { listener() } catch (_: Exception) { }
        }
        token = null
        store.clear()
        _state.value = SessionState.LoggedOut
    }

    private fun parseOptional(input: String): HttpUrl? {
        if (input.isBlank()) return null
        return VirtualHost.normalizeUserUrl(input) ?: throw AppException(AppError.InvalidUrl)
    }

    private suspend fun probeBoth(lan: HttpUrl?, wan: HttpUrl?): Pair<ProbeResult?, ProbeResult?> = coroutineScope {
        val l = lan?.let { async { prober.probe(it, 4_000) } }
        val w = wan?.let { async { prober.probe(it, 8_000) } }
        l?.await() to w?.await()
    }

    private fun authenticate(endpoint: HttpUrl, username: String, password: String): AuthenticationResult {
        val url = VirtualHost.rewrite("${VirtualHost.BASE_URL}Users/AuthenticateByName".toHttpUrl(), endpoint)
        val body = json.encodeToString(AuthenticateByNameRequest.serializer(), AuthenticateByNameRequest(username, password))
        val request = Request.Builder()
            .url(url)
            .header("Authorization", identity.authorizationHeader(null))
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val client = bareClient.newBuilder().callTimeout(20, TimeUnit.SECONDS).build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 401 || response.code == 403 -> throw AppException(AppError.InvalidCredentials)
                !response.isSuccessful -> throw AppException(AppError.Server(response.code))
            }
            val text = response.body?.string().orEmpty()
            return try {
                json.decodeFromString(AuthenticationResult.serializer(), text)
            } catch (_: Exception) {
                throw AppException(AppError.NotJellyfin)
            }
        }
    }
}
