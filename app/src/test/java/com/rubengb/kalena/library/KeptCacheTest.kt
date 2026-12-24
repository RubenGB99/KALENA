package com.rubengb.kalena.library

import com.rubengb.kalena.data.cache.JsonDiskCache
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 3.13.0: «Todo» survives an edit that empties the cache (without connection it would be blank), not the end of the session. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(application = android.app.Application::class, sdk = [34])
class KeptCacheTest {
    @get:Rule val tmp = TemporaryFolder()
    @Test fun whatIsKeptStays_andTheRestGoes() = runBlocking {
        val cache = JsonDiskCache(tmp.root, Json)
        cache.put("library-entries", String.serializer(), "todo"); cache.put("album:x", String.serializer(), "x")
        cache.clear(keep = setOf("library-entries"))
        assertEquals("todo", cache.get("library-entries", String.serializer())); assertNull(cache.get("album:x", String.serializer()))
        cache.clear()
        assertNull(cache.get("library-entries", String.serializer()))
    }
}
