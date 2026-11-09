package com.rubengb.kalena.data.artwork

import android.content.Context
import android.net.ConnectivityManager
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Jorge's video of 9-nov (Biblioteca → Artistas): scrolling, many circles showed the artist's
 * initials for a while (Charlie Puth's «CP» four seconds) while their photos came from the server.
 * Once a run, on Wi-Fi (not metered), the photos of every artist are brought into the disk cache,
 * at the size the grid asks ([GRID_PX], as ArtSize.MEDIUM), the ones already there skipped; the
 * grid then has them at once. Only the bytes are kept (no memory cache, a tiny decode).
 */
object ArtistPhotoWarmer {
    private const val GRID_PX = 400
    private const val PAGE = 200
    private const val AT_ONCE = 4
    @Volatile private var done = false

    suspend fun warm(context: Context, library: LibraryRepository, loader: ImageLoader) = withContext(Dispatchers.IO) {
        if (done) return@withContext
        delay(8_000)
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null || cm.isActiveNetworkMetered) return@withContext
        val disk = loader.diskCache
        var start = 0
        while (true) {
            val (artists, total) = runCatching { library.albumArtistsPage(start, PAGE) }.getOrNull() ?: return@withContext
            done = true
            val urls = artists.mapNotNull { a -> a.artwork?.takeIf { it.tag != null }?.let { JellyfinUrls.image(it.itemId, it.tag, GRID_PX, it.type) } }
                .filter { url -> disk?.openSnapshot(url)?.use { false } ?: true }
            urls.chunked(AT_ONCE).forEach { batch ->
                if (cm.isActiveNetworkMetered) return@withContext
                coroutineScope {
                    batch.map { url ->
                        async {
                            runCatching {
                                loader.execute(
                                    ImageRequest.Builder(context).data(url)
                                        .memoryCachePolicy(CachePolicy.DISABLED)
                                        .size(8, 8)
                                        .build(),
                                )
                            }
                        }
                    }.awaitAll()
                }
            }
            start += artists.size
            if (artists.isEmpty() || start >= total) break
        }
    }
}
