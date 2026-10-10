package com.rubengb.kalena.lyricsai

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AiPendingResultTest {
    @Test
    fun pendingResultsTellWhereTheyCameFromAndOldOnesStillRead() {
        // Saved by an earlier version: read as asked in the editor, with no known base.
        val old = """{"songId":"x","lines":[],"timedLines":1,"totalLines":2,"seconds":3}"""
        val r = Json.decodeFromString(AiSyncResult.serializer(), old)
        assertFalse(r.fromLibrary)
        assertEquals(null, r.base)
        val prepared = r.copy(fromLibrary = true, base = "[00:01.00]Hola")
        assertEquals(prepared, Json.decodeFromString(AiSyncResult.serializer(), Json.encodeToString(AiSyncResult.serializer(), prepared)))
    }
}
