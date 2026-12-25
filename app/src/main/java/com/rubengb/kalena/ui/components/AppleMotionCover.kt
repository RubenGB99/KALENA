package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.Box
import coil3.request.allowHardware
import coil3.toBitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.isRadio
import com.rubengb.kalena.data.settings.AppleMotion
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/**
 * The album's moving cover from Apple Music over [song]'s cover (Jorge, 12-nov: «que busque las
 * portadas animadas y las ponga»), when the album has one and «Portadas animadas de Apple Music»
 * allows it (on wifi by default). Silent, looping, fading in once its first frame is there; until
 * then (or without one) the cover under it shows. Not over a cover of the user's own that already
 * moves, nor with «Portadas animadas» or «Reducir movimiento».
 */
@Composable
fun AppleMotionCover(song: Song?, modifier: Modifier = Modifier) {
    if (song == null || song.isRadio) return
    val title = song.album?.takeIf { it.isNotBlank() } ?: return
    val artist = (song.albumArtist ?: song.artists.firstOrNull()?.name)?.takeIf { it.isNotBlank() } ?: return
    AppleAlbumMotion(song.albumId ?: "$artist|$title", title, artist, song.artwork, modifier)
}

/**
 * The same over an album's own cover, on its page (Rubén, 13-nov, 20:54: «y quiero que se muevan
 * también en la página del álbum en cuestión»): the album [key] (its id, as the songs' albumId, so
 * the player and the page ask Apple once), its [title], [artist] and [cover].
 */
@Composable
fun AppleAlbumMotion(key: String, title: String, artist: String, cover: com.rubengb.kalena.domain.model.ArtworkRef?, modifier: Modifier = Modifier) {
    if (title.isBlank() || artist.isBlank()) return
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    if (!settings.animatedCovers || Sonora.visual.reduceMotion || settings.appleMotion == AppleMotion.NEVER) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val allowed = settings.appleMotion == AppleMotion.ALWAYS || runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        cm?.isActiveNetworkMetered == false
    }.getOrDefault(false)
    if (!allowed) return
    // A moving cover of the user's own (uploaded to Jellyfin) goes first.
    if (cover?.let { container.animatedCovers.isKnownAnimated(it) } == true) return
    val url by produceState<String?>(null, key, cover) {
        // Asked again while the cover is on screen when Apple did not answer (too many questions at
        // once, the connection just back; 3.15.0, Rubén, 25-dic: «hay portadas animadas que no cargan […]
        // se queda la estática»): before, it stayed still until the page was opened again.
        for (pause in RETRIES_MS) {
            kotlinx.coroutines.delay(pause)
            var known = true
            val found = try {
                val video = container.appleLooks.albumVideo(key, title, artist, failed = { known = false })
                // Only if it is the same picture as the cover (Rubén, 13-nov: Short n' Sweet (Deluxe)
                // moved with the normal edition's cover, another picture; «no tener 2 portadas en 1
                // misma canción»). Without the cover to compare with, not.
                val k = "$key|${cover?.itemId}|${cover?.tag}"
                // A picture that could not be read (no connection) is not kept as «another picture»:
                // it is looked at again (independent review, 15-nov).
                val same = if (video == null) null else sameCovers[k] ?: video.isOf { sameCover(context, it, cover) }.also { if (it == null) known = false else sameCovers[k] = it }
                video?.url?.takeIf { same == true }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { known = false; null }
            value = found
            if (known) break
        }
    }
    val shown = url ?: return
    // 768 px on a phone (its cover is about 900 px wide; 6–7 MB kept), 960 on a tablet.
    // Style Material (3.13.15): 1080, for the album's page has it from edge to edge (the player the
    // same one, so it is brought and kept once).
    val side = if (Sonora.visual.material) 1080 else if (com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) 768 else 960
    Box(modifier) { com.rubengb.kalena.ui.artist.HeroVideo(shown, aspect = 1f, keepTop = 0f, maxSide = side) }
}

/** When Apple is asked for a moving cover: at once and, while it does not answer, after these. */
private val RETRIES_MS = longArrayOf(0L, 6_000L, 20_000L, 45_000L, 90_000L)

/** What [sameCover] found, per album and cover (worked out once while Kalena is open). */
private val sameCovers = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/**
 * Whether Apple's moving cover, by its [preview] (its first picture), is the same picture as the
 * album's cover in Jellyfin ([cover]): [com.rubengb.kalena.data.artwork.CoverMatch]. No when either
 * cannot be had.
 */
internal suspend fun sameCover(
    context: android.content.Context,
    preview: com.rubengb.kalena.data.artwork.AppleArt,
    cover: com.rubengb.kalena.domain.model.ArtworkRef?,
): Boolean? {
    // Null: one of the two pictures could not be read, so it is not known.
    if (cover == null) return false
    val loader = coil3.SingletonImageLoader.get(context)
    suspend fun load(url: String): android.graphics.Bitmap? {
        val request = coil3.request.ImageRequest.Builder(context).data(url).size(128).allowHardware(false).build()
        val result = loader.execute(request) as? coil3.request.SuccessResult ?: return null
        return result.image.toBitmap()
    }
    val mine = load(com.rubengb.kalena.data.jellyfin.JellyfinUrls.image(cover.itemId, cover.tag, ArtSize.SMALL.px, cover.type)) ?: return null
    val theirs = load(preview.url(128)) ?: return null
    return com.rubengb.kalena.data.artwork.CoverMatch.same(mine, theirs)
}
