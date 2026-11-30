package com.rubengb.kalena.data

import androidx.paging.PagingSource
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.ItemsResult
import com.rubengb.kalena.data.repository.ItemsPagingSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ItemsPagingSourceTest {
    @Test
    fun aLaterPageNeverRepeatsWhatTheListHolds() = runBlocking {
        // «Aleatorio»: each page is a new random order, so the second one repeats «b».
        val pages = mapOf(0 to listOf("a", "b"), 2 to listOf("b", "c"))
        val source = ItemsPagingSource(
            fetch = { start, _ -> ItemsResult(pages.getValue(start).map { BaseItemDto(id = it) }, totalRecordCount = 6) },
            map = { it.id },
        )
        val first = source.load(PagingSource.LoadParams.Refresh(null, 2, false)) as PagingSource.LoadResult.Page
        val second = source.load(PagingSource.LoadParams.Append(first.nextKey!!, 2, false)) as PagingSource.LoadResult.Page
        assertEquals(listOf("a", "b"), first.data)
        assertEquals(listOf("c"), second.data)
        // The next page still starts after everything Jellyfin sent.
        assertEquals(4, second.nextKey)
    }

    /** 3.6.10 (Jorge, 30-nov): a list reloaded by a library change starts where it was looked at. */
    @Test
    fun aReloadStartsWhereTheListWasAndLoadsTheRestUpwards() = runBlocking {
        val all = (0 until 300).map { "x$it" }
        fun source() = ItemsPagingSource(
            fetch = { start, limit -> ItemsResult(all.drop(start).take(limit).map { BaseItemDto(id = it) }, totalRecordCount = all.size) },
            map = { it.id },
        )
        val old = source()
        val pages = mutableListOf(old.load(PagingSource.LoadParams.Refresh(null, 60, false)) as PagingSource.LoadResult.Page)
        repeat(4) { pages += old.load(PagingSource.LoadParams.Append(pages.last().nextKey!!, 60, false)) as PagingSource.LoadResult.Page }
        assertEquals(null, pages.first().prevKey)
        // Looking at item 250 (the J row): the new list starts 30 before it.
        val config = androidx.paging.PagingConfig(pageSize = 60, initialLoadSize = 60, enablePlaceholders = false)
        val key = old.getRefreshKey(androidx.paging.PagingState(pages, 250, config, 0))
        assertEquals(220, key)
        val fresh = source()
        val first = fresh.load(PagingSource.LoadParams.Refresh(key, 60, false)) as PagingSource.LoadResult.Page
        assertEquals("x220", first.data.first())
        assertEquals(160, first.prevKey)
        // Up to the top, without repeating what the list holds.
        var up = first.prevKey
        val above = mutableListOf<String>()
        while (up != null) {
            val p = fresh.load(PagingSource.LoadParams.Prepend(up, 60, false)) as PagingSource.LoadResult.Page
            above.addAll(0, p.data)
            up = p.prevKey
        }
        assertEquals(all.take(220), above)
        // Not known where: from the top, as before.
        assertEquals(null, old.getRefreshKey(androidx.paging.PagingState(pages, null, config, 0)))
    }
}
