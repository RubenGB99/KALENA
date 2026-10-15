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
}
