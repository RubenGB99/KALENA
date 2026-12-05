package com.rubengb.kalena.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.di.AppContainer
import kotlinx.coroutines.launch

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/** Navigation actions available to every screen (contextual navigation from anywhere). */
interface Navigator {
    fun openAlbum(id: String)
    fun openArtist(id: String)
    fun openPlaylist(id: String)
    fun openSong(id: String)
    fun openSettings(category: String? = null)
    /** A section of «Ajustes» at one of its options ([title]), from the search of «Ajustes» (3.6.20). */
    fun openSetting(category: String, title: String) = openSettings(category)
    fun openEqualizer()
    fun openUpdates() {}
    /** «Estadísticas de escucha»: the current period ([start] null) or an earlier one. */
    fun openStats(kind: String = "WEEK", start: String? = null) {}
    /** One of its lists (MINUTES, SONGS, ARTISTS, ALBUMS) of a period. */
    fun openStatsList(section: String, kind: String, start: String) {}
    fun openPlayer()
    fun openLibrary(search: String? = null)
    fun openOffline()
    /** Radio, from where it is not a tab (car mode). */
    fun openRadio() {}
    fun back()
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator not provided") }

/** Shows short messages (snackbars). */
fun interface Messenger {
    fun show(message: String)
}

val LocalMessenger = staticCompositionLocalOf { Messenger { } }

enum class LayoutClass { COMPACT, MEDIUM, EXPANDED }

val LocalLayoutClass = staticCompositionLocalOf { LayoutClass.COMPACT }

/** Favourite state = server value overlaid with local/real-time changes. */
@Composable
fun rememberIsFavorite(itemId: String, serverValue: Boolean): Boolean {
    val overrides by LocalAppContainer.current.favorites.overrides.collectAsState()
    return overrides[itemId] ?: serverValue
}

/** Returns a function that toggles a favourite in Jellyfin with optimistic UI and error reporting. */
@Composable
fun rememberFavoriteToggler(): (itemId: String, currentlyFavorite: Boolean) -> Unit {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    return { id, current ->
        scope.launch {
            when (val r = container.library.setFavorite(id, !current)) {
                is Outcome.Success -> messenger.show(if (current) "Quitado de favoritos" else "Añadido a favoritos")
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
}
