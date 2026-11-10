package com.rubengb.kalena.ui.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.recap.ListeningStats
import com.rubengb.kalena.data.recap.StatsPeriod
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The lists of a period (the cards of the summary open them). */
enum class StatsSection { MINUTES, SONGS, ARTISTS, ALBUMS }

/** What tapping a song, an artist or an album of the lists does, the same in both styles. */
class StatsActions(
    private val scope: CoroutineScope,
    private val container: com.rubengb.kalena.di.AppContainer,
    private val navigator: com.rubengb.kalena.ui.navigation.Navigator,
    private val messenger: com.rubengb.kalena.ui.navigation.Messenger,
) {
    /** Plays the list's songs from [index] (the ones still in the library). */
    fun play(songs: List<ListeningStats.Ranked>, index: Int, title: String) = scope.launch {
        val ids = songs.mapNotNull { it.entry.id }
        val wanted = songs.getOrNull(index)?.entry?.id ?: return@launch
        val found = try {
            container.library.songsByIds(ids).associateBy { it.id }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            messenger.show("No se pudo reproducir: sin conexión con el servidor"); return@launch
        }
        val list = ids.mapNotNull { found[it] }
        val start = list.indexOfFirst { it.id == wanted }
        if (start < 0) { messenger.show("Esta canción ya no está en tu biblioteca"); return@launch }
        container.player.play(list, start, PlaybackContext(ContextType.MIX, title = title))
    }

    /** The artist's page (found by name when the history has no id for them). */
    fun openArtist(entry: com.rubengb.kalena.data.recap.RecapStats.Entry) {
        entry.id?.let { navigator.openArtist(it); return }
        scope.launch {
            val found = try {
                container.library.search(entry.name).artists.firstOrNull { it.name.equals(entry.name, ignoreCase = true) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
            if (found != null) navigator.openArtist(found.id) else messenger.show("No se encontró a ${entry.name} en tu biblioteca")
        }
    }

    fun openAlbum(entry: com.rubengb.kalena.data.recap.RecapStats.Entry) {
        val id = entry.id
        if (id != null) navigator.openAlbum(id) else messenger.show("No se encontró este álbum en tu biblioteca")
    }

    fun openList(section: StatsSection, period: StatsPeriod) = navigator.openStatsList(section.name, period.kind.name, period.start.toString())

    fun openPeriod(period: StatsPeriod) = navigator.openStats(period.kind.name, period.start.toString())
}

@Composable
fun rememberStatsActions(): StatsActions {
    val scope = rememberCoroutineScope()
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    return remember(scope, container, navigator, messenger) { StatsActions(scope, container, navigator, messenger) }
}

/**
 * The page's model, kept by its own entry of the back stack: [start] null, the current period
 * (week, month or year can be chosen, [kind] first); otherwise the period of [kind] from [start].
 */
@Composable
fun statsViewModel(kind: String, start: String?): ListeningStatsViewModel {
    val history = LocalAppContainer.current.listeningHistory
    val k = runCatching { StatsPeriod.Kind.valueOf(kind) }.getOrDefault(StatsPeriod.Kind.WEEK)
    val fixed = start?.let { runCatching { StatsPeriod.of(k, LocalDate.parse(it)) }.getOrNull() }
    return viewModel(key = "stats_${kind}_$start") { ListeningStatsViewModel(history, fixed, k) }
}
