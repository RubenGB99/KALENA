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

    /** 3.6.10 (Jorge, 30-nov): a list reloaded by a library change reaches where it was looked at. */
    @Test
    fun aReloadReachesWhereTheListWas() = runBlocking {
        val all = (0 until 300).map { "x$it" }
        val place = com.rubengb.kalena.data.repository.ListPlace()
        fun source(keepPlace: Boolean = true) = ItemsPagingSource(
            fetch = { start, limit -> ItemsResult(all.drop(start).take(limit).map { BaseItemDto(id = it) }, totalRecordCount = all.size) },
            map = { it.id },
            place = place,
            keepPlace = keepPlace,
        )
        val old = source()
        val pages = mutableListOf(old.load(PagingSource.LoadParams.Refresh(null, 60, false)) as PagingSource.LoadResult.Page)
        repeat(4) { pages += old.load(PagingSource.LoadParams.Append(pages.last().nextKey!!, 60, false)) as PagingSource.LoadResult.Page }
        val config = androidx.paging.PagingConfig(pageSize = 60, initialLoadSize = 60, enablePlaceholders = false)
        // Looking at item 250 (the J row): Paging asks the new source; it starts at the top, as
        // always, but brings everything down to 310 (the 300) in one go, and goes on from there.
        val fresh = source()
        assertEquals(null, fresh.getRefreshKey(androidx.paging.PagingState(pages, 250, config, 0)))
        val first = fresh.load(PagingSource.LoadParams.Refresh(null, 60, false)) as PagingSource.LoadResult.Page
        assertEquals(all, first.data)
        assertEquals(null, first.nextKey)
        // Only once: the next reload without a known place is one page again.
        val again = source().load(PagingSource.LoadParams.Refresh(null, 60, false)) as PagingSource.LoadResult.Page
        assertEquals(60, again.data.size)
        // «Aleatorio» (a new order each time): one page, as before.
        val random = source(keepPlace = false)
        random.getRefreshKey(androidx.paging.PagingState(pages, 250, config, 0))
        assertEquals(60, (random.load(PagingSource.LoadParams.Refresh(null, 60, false)) as PagingSource.LoadResult.Page).data.size)
    }
}
