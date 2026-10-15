package com.rubengb.kalena.data.repository

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.ItemsResult
import kotlinx.coroutines.CancellationException

/** Generic offset-based paging over Jellyfin `QueryResult` endpoints. */
class ItemsPagingSource<T : Any>(
    private val fetch: suspend (startIndex: Int, limit: Int) -> ItemsResult,
    private val map: (BaseItemDto) -> T,
) : PagingSource<Int, T>() {

    /**
     * What this list already holds: a page never brings it again. With «Aleatorio» each page is
     * a new random order, so later pages repeat earlier items, and a list that holds the same key
     * twice closes the app (the same if the library changes while scrolling).
     */
    private val seen = java.util.Collections.synchronizedSet(HashSet<String>())

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val start = params.key ?: 0
        return try {
            val result = fetch(start, params.loadSize)
            val items = result.items.filter { seen.add(it.id) }.map(map)
            val next = start + result.items.size
            LoadResult.Page(
                data = items,
                prevKey = null,
                nextKey = if (result.items.isEmpty() || next >= result.totalRecordCount) null else next,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    // Lists always refresh from the top: offsets can shift when the library changes.
    override fun getRefreshKey(state: PagingState<Int, T>): Int? = null
}
