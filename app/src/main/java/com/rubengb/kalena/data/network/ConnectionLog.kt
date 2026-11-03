package com.rubengb.kalena.data.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The last attempts to reach Jellyfin, newest first, only in memory (Jorge's review of 2.57.0:
 * «No se puede contactar con tu servidor» now and then on coming back to Kalena, with the
 * server working elsewhere). Which address (home or outside), what happened and how long it
 * took — never the addresses themselves, tokens nor anything else of the account.
 */
class ConnectionLog(private val capacity: Int = 40, private val clock: () -> Long = System::currentTimeMillis) {
    data class Entry(val at: Long, val text: String)

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun add(text: String) {
        _entries.update { (listOf(Entry(clock(), text)) + it).take(capacity) }
    }

    companion object {
        /** The kind of error, in words (the exception's class, never its message: it may carry the address). */
        fun describe(detail: String?): String = when (detail) {
            null -> "error"
            "SocketTimeoutException", "InterruptedIOException" -> "sin respuesta a tiempo"
            "ConnectException" -> "conexión rechazada"
            "NoRouteToHostException" -> "sin ruta hasta él"
            "UnknownHostException" -> "no se encuentra el nombre (DNS)"
            "SocketException" -> "conexión cortada"
            "SSLHandshakeException", "SSLException", "SSLPeerUnverifiedException" -> "error de certificado"
            else -> detail
        }

        fun place(kind: EndpointKind): String = when (kind) {
            EndpointKind.LAN -> "casa"
            EndpointKind.WAN -> "exterior"
        }
    }
}
