package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.Box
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
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    if (!settings.animatedCovers || Sonora.visual.reduceMotion || settings.appleMotion == AppleMotion.NEVER) return
    val title = song.album?.takeIf { it.isNotBlank() } ?: return
    val artist = (song.albumArtist ?: song.artists.firstOrNull()?.name)?.takeIf { it.isNotBlank() } ?: return
    val key = song.albumId ?: "$artist|$title"
    val context = androidx.compose.ui.platform.LocalContext.current
    val allowed = settings.appleMotion == AppleMotion.ALWAYS || runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        cm?.isActiveNetworkMetered == false
    }.getOrDefault(false)
    if (!allowed) return
    // A moving cover of the user's own (uploaded to Jellyfin) goes first.
    if (song.artwork?.let { container.animatedCovers.isKnownAnimated(it) } == true) return
    val url by produceState<String?>(null, key) {
        value = runCatching { container.appleLooks.albumVideo(key, title, artist)?.url }.getOrNull()
    }
    val shown = url ?: return
    Box(modifier) { com.rubengb.kalena.ui.artist.HeroVideo(shown, aspect = 1f, keepTop = 0f) }
}
