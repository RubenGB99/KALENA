package com.rubengb.kalena.network

import com.rubengb.kalena.data.network.ConnectionLog
import org.junit.Assert.assertEquals
import org.junit.Test

/** The last attempts to reach Jellyfin (Jorge's review of 2.57.0). */
class ConnectionLogTest {
    @Test
    fun newestFirstAndOnlyTheLastOnes() {
        var now = 0L
        val log = ConnectionLog(capacity = 3, clock = { now++ })
        listOf("a", "b", "c", "d").forEach(log::add)
        assertEquals(listOf("d", "c", "b"), log.entries.value.map { it.text })
    }

    @Test
    fun errorsInWords() {
        assertEquals("sin respuesta a tiempo", ConnectionLog.describe("SocketTimeoutException"))
        assertEquals("conexión rechazada", ConnectionLog.describe("ConnectException"))
        assertEquals("no se encuentra el nombre (DNS)", ConnectionLog.describe("UnknownHostException"))
    }
}
