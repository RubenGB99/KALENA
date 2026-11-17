package com.rubengb.kalena.data.artwork

import android.content.Context
import coil3.ImageLoader
import coil3.decode.BitmapFactoryDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Rubén, 10-nov: «que salga la foto rápido… al abrir Kalena, en Inicio, en las píldoras». As
 * Kalena opens, the covers Inicio shows first (its pills) are read from the phone (disk cache)
 * into memory while the screen is still being built, so they are there the moment it draws: no
 * blank square, no fade. Only what is already on the phone; the server is never asked from here.
 */
object ArtworkPrefetch {
    /** The address [com.rubengb.kalena.ui.components.Artwork] asks for [ref] at [px]: the same string, or the memory cache would not match. */
    fun url(ref: ArtworkRef, px: Int): String {
        val still = ref.still()
        return JellyfinUrls.image(still.itemId, still.tag, px, still.type)
    }

    /**
     * Puts [refs] (asked at [px]) from the disk into memory; returns how many were there. [software]:
     * the ones Artwork reads the pixels of (artists' photos, to spot Jellyfin's «no photo» figure),
     * which a hardware copy in memory would not serve.
     */
    suspend fun warm(context: Context, loader: ImageLoader, refs: List<ArtworkRef>, px: Int, software: Set<ArtworkRef> = emptySet()): Int = coroutineScope {
        refs.filter { it.tag != null && it.type != com.rubengb.kalena.data.radio.Radio.URL_PICTURE && com.rubengb.kalena.offline.OfflineArtwork.pathFor(it) == null }
            .distinct()
            .map { ref ->
                async {
                    val r = loader.execute(
                        ImageRequest.Builder(context)
                            .data(url(ref, px))
                            .networkCachePolicy(CachePolicy.DISABLED)
                            // Decoded as Artwork decodes a still cover.
                            .decoderFactory(BitmapFactoryDecoder.Factory())
                            .apply { if (ref in software) allowHardware(false) }
                            .build(),
                    )
                    // And its colours (the new Material's pills are tinted with them), from the phone too.
                    try { com.rubengb.kalena.ui.theme.warmArtworkColors(context, loader, ref) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
                    r is coil3.request.SuccessResult
                }
            }.awaitAll().count { it }
    }
}
