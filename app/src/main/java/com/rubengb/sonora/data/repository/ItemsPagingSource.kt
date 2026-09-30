package com.rubengb.sonora.data.repository

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.rubengb.sonora.data.jellyfin.dto.BaseItemDto
import com.rubengb.sonora.data.jellyfin.dto.ItemsResult
import kotlinx.coroutines.CancellationException

/** Generic offset-based paging over Jellyfin `QueryResult` endpoints. */
class ItemsPagingSource<T : Any>(
    private val fetch: suspend (startIndex: Int, limit: Int) -> ItemsResult,
    private val map: (BaseItemDto) -> T,
) : PagingSource<Int, T>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val start = params.key ?: 0
        return try {
            val result = fetch(start, params.loadSize)
            val items = result.items.map(map)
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
