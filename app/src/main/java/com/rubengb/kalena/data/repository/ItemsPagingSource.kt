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

    /** Where in the whole list each page given out starts (for [getRefreshKey]). */
    private val starts = java.util.Collections.synchronizedMap(java.util.IdentityHashMap<LoadResult.Page<Int, T>, Int>())

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val start = params.key ?: 0
        return try {
            val result = fetch(start, params.loadSize)
            val items = result.items.filter { seen.add(it.id) }.map(map)
            val next = start + result.items.size
            LoadResult.Page(
                data = items,
                // A list reloaded where it was (3.6.10) may start further down: the pages before it
                // load as the list goes up (one reaching 0 may bring some again: [seen] drops them).
                prevKey = if (start > 0) (start - params.loadSize).coerceAtLeast(0) else null,
                nextKey = if (result.items.isEmpty() || next >= result.totalRecordCount) null else next,
            ).also { starts[it] = start }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    /**
     * A list reloaded because the library changed (an artist's photo, a scan in Jellyfin) starts
     * a little before where it was being looked at (3.6.10, Jorge, 30-nov: the artists jumped from
     * J back to B in the middle of scrolling: the list started again from the top, with only its
     * first page, and the grid was left at that page's end). The items keep their keys, so the
     * grid stays on the same ones. Null (from the top) when that place is not known.
     */
    override fun getRefreshKey(state: PagingState<Int, T>): Int? {
        val anchor = state.anchorPosition ?: return null
        var before = 0
        for (page in state.pages) {
            val start = starts[page] ?: return null
            if (anchor < before + page.data.size) return (start + (anchor - before) - state.config.initialLoadSize / 2).coerceAtLeast(0)
            before += page.data.size
        }
        return null
    }
}

/**
 * Reloads the paged lists given to it where they are (their sources get [ItemsPagingSource.getRefreshKey]),
 * instead of making new lists that start at the top (3.6.10).
 */
class PagingReloader {
    private val sources = java.util.Collections.synchronizedList(mutableListOf<java.lang.ref.WeakReference<PagingSource<*, *>>>())

    fun <S : PagingSource<*, *>> track(source: S): S {
        synchronized(sources) {
            sources.removeAll { it.get()?.invalid != false }
            sources += java.lang.ref.WeakReference(source)
        }
        return source
    }

    fun reload() {
        val now = synchronized(sources) { sources.mapNotNull { it.get() }.also { sources.clear() } }
        now.forEach { it.invalidate() }
    }
}
