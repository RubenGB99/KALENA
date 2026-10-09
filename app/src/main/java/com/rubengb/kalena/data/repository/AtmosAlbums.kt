package com.rubengb.kalena.data.repository

import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * Albums with songs in Dolby Atmos, marked with its logo in every list (as Tidal and Apple Music
 * do). Jellyfin cannot be asked for «albums in Atmos», so Kalena reads the audio stream of every
 * song once (in pages, nothing else of them) and remembers which albums have one in Atmos; after
 * that it only reads the songs added or changed since the last look, and everything again once a
 * week (songs replaced by others). An album's page corrects its own album at once ([note]).
 */
class AtmosAlbums(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val cache: JsonDiskCache,
) {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    /** Ids of the albums with at least one song in Dolby Atmos. */
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    private val lock = Mutex()
    private var loadedFor: String? = null

    @Serializable
    private data class Saved(val albums: Set<String>, val scannedAt: Long, val fullAt: Long)

    /** Shows what was known (at once) and then looks for new or changed songs. */
    suspend fun refresh() = lock.withLock {
        val userId = session.activeSession()?.userId ?: return@withLock
        val saved = cache.get(key(userId), Saved.serializer())
        if (loadedFor != userId) {
            _ids.value = saved?.albums.orEmpty()
            loadedFor = userId
        }
        val now = System.currentTimeMillis()
        if (saved != null && now - saved.scannedAt < MIN_GAP_MS) return@withLock
        val full = saved == null || now - saved.fullAt > FULL_EVERY_MS
        val found = if (full) HashSet() else HashSet(saved!!.albums)
        // A margin for the difference between this device's clock and the server's.
        val since = if (full) null else Instant.ofEpochMilli(saved!!.scannedAt - CLOCK_MARGIN_MS).toString()
        try {
            var start = 0
            while (true) {
                val query = ItemQuery(userId).types(ItemQuery.AUDIO).recursive()
                    .fields(ItemQuery.F_MEDIA_STREAMS)
                    .page(start, PAGE)
                    .userData(false)
                    .totalCount(false)
                    .set("enableImages", "false")
                if (since != null) query.set("minDateLastSaved", since)
                val items = api.items(query.build()).items
                items.forEach { dto ->
                    val album = dto.albumId ?: return@forEach
                    if (FileAudioInfo.from(dto)?.spatial == SpatialFormat.DOLBY_ATMOS) found += album
                }
                if (items.size < PAGE) break
                start += PAGE
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withLock
        }
        // Albums noted meanwhile by their pages are kept.
        val result = if (full) found else found + _ids.value
        _ids.value = result
        cache.put(key(userId), Saved.serializer(), Saved(result, now, if (full) now else saved!!.fullAt))
    }

    /** An album's page read all its songs: whether it has one in Atmos is now certain. */
    suspend fun note(albumId: String, atmos: Boolean) {
        if ((albumId in _ids.value) == atmos) return
        lock.withLock {
            val userId = session.activeSession()?.userId ?: return@withLock
            val updated = if (atmos) _ids.value + albumId else _ids.value - albumId
            _ids.value = updated
            val saved = cache.get(key(userId), Saved.serializer()) ?: return@withLock
            cache.put(key(userId), Saved.serializer(), saved.copy(albums = updated))
        }
    }

    private fun key(userId: String) = "atmos-albums:$userId"

    private companion object {
        const val PAGE = 300
        /** Not looked at again sooner than this (Kalena may be opened many times in a row). */
        const val MIN_GAP_MS = 15 * 60_000L
        const val FULL_EVERY_MS = 7 * 24 * 3600_000L
        const val CLOCK_MARGIN_MS = 24 * 3600_000L
    }
}
