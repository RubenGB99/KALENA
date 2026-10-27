package com.rubengb.kalena.data.repository

import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pages opened before show at once (Rubén, 27-oct): the artist's page is kept on the phone and
 * read back whole, and clearing the cache (an edit, a change in Jellyfin) makes the copies kept
 * in memory stale.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class KeptPagesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun artistPageIsKeptWhole() = runBlocking {
        val cache = JsonDiskCache(folder.newFolder("metadata"), JellyfinJson.instance)
        val items = ArtistItems(
            artist = BaseItemDto(id = "a", name = "Adele", type = "MusicArtist"),
            top = listOf(BaseItemDto(id = "s1", name = "Hello", type = "Audio")),
            latest = BaseItemDto(id = "s2", name = "Easy On Me", type = "Audio"),
            newest = listOf(BaseItemDto(id = "al1", name = "30", type = "MusicAlbum")),
            own = listOf(BaseItemDto(id = "al1", name = "30", type = "MusicAlbum")),
            appears = emptyList(),
            similar = listOf(BaseItemDto(id = "b", name = "Sam Smith", type = "MusicArtist")),
        )
        cache.put("artist:a", ArtistItems.serializer(), items)
        assertEquals(items, cache.get("artist:a", ArtistItems.serializer()))
        // Read from the disk too, not only from the cache's memory.
        val again = JsonDiskCache(folder.root.resolve("metadata"), JellyfinJson.instance)
        assertEquals(items, again.get("artist:a", ArtistItems.serializer()))
    }

    @Test
    fun clearingMakesKeptCopiesStale() = runBlocking {
        val cache = JsonDiskCache(folder.newFolder("metadata"), JellyfinJson.instance)
        val before = cache.generation
        cache.put("album:x", ArtistItems.serializer(), ArtistItems(BaseItemDto(id = "x")))
        assertEquals("Saving does not make anything stale", before, cache.generation)
        cache.clear()
        val afterClear = cache.generation
        assertNotEquals(before, afterClear)
        cache.remove("album:x")
        assertNotEquals(afterClear, cache.generation)
    }
}
