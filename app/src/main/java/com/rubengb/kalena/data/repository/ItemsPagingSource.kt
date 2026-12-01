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
    /** Shared by every source of one list ([ListPlace]): how far a reload must reach. */
    private val place: ListPlace = ListPlace(),
    /** Reloaded where it was (false: as before, as for «Aleatorio», a new order each time). */
    private val keepPlace: Boolean = true,
) : PagingSource<Int, T>() {

    /**
     * What this list already holds: a page never brings it again. With «Aleatorio» each page is
     * a new random order, so later pages repeat earlier items, and a list that holds the same key
     * twice closes the app (the same if the library changes while scrolling).
     */
    private val seen = java.util.Collections.synchronizedSet(HashSet<String>())

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val start = params.key ?: 0
        // A reload (3.6.10): from the top as always, but in one go down to where it was looked at,
        // so the grid finds the same items there (by their keys) and stays on them.
        val limit = if (params is LoadParams.Refresh) maxOf(params.loadSize, place.take()) else params.loadSize
        return try {
            val result = fetch(start, limit)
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
            // Failed: the place is kept for the retry, so it does not start at the top with one page.
            if (limit > params.loadSize) place.reach(limit)
            LoadResult.Error(e)
        }
    }

    /**
     * Lists always refresh from the top (offsets can shift when the library changes). Since 3.6.10
     * a reload brings at once everything down to a little past where the list was looked at
     * (Jorge, 30-nov: the artists jumped from J back to B in the middle of scrolling: a library
     * change reloaded the list with only its first page, and the grid was left at that page's end).
     * The list's pages always start at the top, so its index is its place in the whole list.
     */
    override fun getRefreshKey(state: PagingState<Int, T>): Int? {
        if (keepPlace) state.anchorPosition?.let { place.reach(it + state.config.initialLoadSize) }
        return null
    }
}

/**
 * How far the next reload of one list must reach (3.6.10): set by [ItemsPagingSource.getRefreshKey],
 * used once by the reload. At most [MAX] items in one go (a list scrolled further starts at the top).
 */
class ListPlace {
    @Volatile private var until = 0

    fun reach(items: Int) {
        until = if (items <= MAX) items else 0
    }

    fun take(): Int = until.also { until = 0 }

    companion object {
        const val MAX = 3_000
    }
}

/**
 * Reloads the paged lists given to it where they are ([ItemsPagingSource.getRefreshKey]),
 * instead of making new lists that start at the top with one page (3.6.10).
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
