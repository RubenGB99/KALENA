package com.rubengb.kalena.ui.material

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.repository.LibraryEntry
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.sync.LibraryEvent
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.Navigator
import com.rubengb.kalena.ui.theme.Expressive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/*
 * Biblioteca as one list (3.13.0). Rubén, 23-dic, of three designs: «el 2 creo que queda mejor si le haces
 * un diseño inteligente y que quede bien en todos los aspectos». Playlists, artists and albums
 * together, what is pinned first; the sections are chips; on the tablet what is touched opens beside the
 * list ([LibraryPane]).
 */

/** The orders of «Todo». */
enum class AllSort(val label: String, val icon: String) { RECENT("Recientes", "schedule"), NAME("Nombre", "sort_by_alpha"), ADDED("Añadidos", "library_add") }

/** Everything in the library, light, for «Todo»: what was kept on the phone at once, then Jellyfin's. */
class LibraryAllViewModel(private val library: LibraryRepository, sync: SyncManager, playlistChanges: kotlinx.coroutines.flow.Flow<String>) : ViewModel() {
    var entries by mutableStateOf<List<LibraryEntry>?>(null); private set
    var error by mutableStateOf<AppError?>(null); private set
    private var job: kotlinx.coroutines.Job? = null

    init {
        load()
        viewModelScope.launch {
            // A burst of changes is one reading, a moment after the last.
            merge(sync.events.filter { it is LibraryEvent.Changed || it is LibraryEvent.FullRefresh }.map { }, playlistChanges.map { }).collectLatest {
                delay(1_200); job?.join(); load()
            }
        }
    }

    fun load() {
        job = viewModelScope.launch {
            error = null
            if (entries == null) library.keptLibraryEntries()?.let { entries = it }
            when (val r = outcome { library.libraryEntries() }) {
                is Outcome.Success -> entries = r.value
                is Outcome.Failure -> if (entries == null) error = r.error
            }
        }
    }
}

/** The sections as chips: the chosen one in the page's own ink; «Descargadas», apart, is a filter of whichever is chosen. */
@Composable
internal fun SectionChips(labels: List<String>, index: Int, onSelect: (Int) -> Unit, downloaded: Boolean, onDownloaded: () -> Unit, side: androidx.compose.ui.unit.Dp) {
    val list = rememberLazyListState()
    // The chosen one is always seen whole, with a bit of the one before it.
    LaunchedEffect(index) {
        val v = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        if (v == null || v.offset < 0 || v.offset + v.size > list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding) list.animateScrollToItem((index - 1).coerceAtLeast(0))
    }
    LazyRow(
        Modifier.fillMaxWidth().rowFade(list).selectableGroup(), state = list,
        contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        items(labels.size, key = { labels[it] }) { i ->
            val on = i == index
            Chip(labels[i], on, Modifier.selectable(selected = on, role = Role.Tab) { onSelect(i) }.semantics { contentDescription = labels[i] + if (on) ", seleccionada" else "" })
        }
        item(key = "down") {
            Chip("Descargadas", downloaded, Modifier.toggleable(downloaded, role = Role.Checkbox) { onDownloaded() }.semantics { contentDescription = "Descargadas" + if (downloaded) ", activado" else "" }, icon = if (downloaded) "download_done" else "download")
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, touch: Modifier, icon: String? = null) {
    val s = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) s.onSurface else s.surfaceContainerHigh, Expressive.effects(), label = "chipBg")
    val fg by animateColorAsState(if (on) s.surface else s.onSurface, Expressive.effects(), label = "chipFg")
    Row(Modifier.height(40.dp).clip(CircleShape).background(bg).then(touch).padding(start = if (icon != null) 12.dp else 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) MSym(icon, size = 18.dp, tint = fg)
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(650)), color = fg, maxLines = 1)
    }
}

/**
 * One thing of the library: its cover (64; an artist's round), its name, what it is and its marks
 * (pinned, downloaded). [chosen]: open beside the list; [playing]: what sounds comes from it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryRow(
    title: String, by: String, cover: @Composable (Modifier) -> Unit,
    pinned: Boolean, downloaded: Boolean, chosen: Boolean, playing: Boolean,
    onOpen: () -> Unit, onLong: (() -> Unit)?, longLabel: String?, entries: List<MenuEntry>,
    modifier: Modifier = Modifier,
) {
    val s = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (chosen) s.surfaceContainerHighest else Color.Transparent, Expressive.effects(), label = "rowBg")
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg)
            .combinedClickable(role = Role.Button, onClick = onOpen, onLongClick = onLong, onLongClickLabel = longLabel)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover(Modifier.size(64.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(600), fontSize = 17.sp), color = if (playing) s.primary else s.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (pinned) MSym("push_pin", Modifier.semantics { contentDescription = "Fijado" }, size = 15.dp, fill = true, tint = s.primary)
                if (downloaded) MSym("download_done", Modifier.semantics { contentDescription = "Descargado" }, size = 16.dp, tint = s.primary)
                Text(by, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (entries.isNotEmpty()) Box {
            IconButton48("more_vert", "Opciones de $title") { menu = true }
            MaterialMenu(menu, { menu = false }, look = MenuLook.GROUPED, entries = entries)
        }
    }
}

/** What opens beside the list: «album:id», «artist:id», «playlist:id»; the last is the one shown. */
internal fun libraryPaneKind(key: String) = key.substringBefore(':')
internal fun libraryPaneId(key: String) = key.substringAfter(':')

/** The page is beside Biblioteca's list (tablet): its header lies down, and its ground is the panel's. */
val LocalLibraryPane = staticCompositionLocalOf { false }

/** The page is the first one beside Biblioteca's list: there is nowhere to go back to, so no arrow. */
val LocalPaneRoot = staticCompositionLocalOf { false }

/**
 * The tablet's right side: the album, artist or playlist touched in the list, its own page of
 * always. What is opened from it (another album of the artist…) stays here, and back returns.
 */
@Composable
internal fun LibraryPane(stack: List<String>, onStack: (List<String>) -> Unit, navigator: Navigator, contentPadding: PaddingValues, modifier: Modifier) {
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    BackHandler(enabled = stack.size > 1) { onStack(stack.dropLast(1)) }
    val inside = remember(stack, navigator) {
        object : Navigator by navigator {
            private fun go(key: String) { if (stack.lastOrNull() != key) onStack(stack + key) }
            override fun openAlbum(id: String) = go("album:$id")
            override fun openArtist(id: String) = go("artist:$id")
            override fun openPlaylist(id: String) = go("playlist:$id")
            override fun back() = onStack(stack.dropLast(1))
        }
    }
    // The album's page in one column here: with its cover and songs side by side there were three.
    val trial = com.rubengb.kalena.ui.navigation.LocalCiderTrial.current.copy(album = com.rubengb.kalena.ui.navigation.CiderAlbumTablet.COLUMN)
    val outer = MaterialTheme.colorScheme
    MaterialTheme(outer.copy(surface = outer.surfaceContainerLow), shapes = MaterialTheme.shapes, typography = MaterialTheme.typography) {
    Box(modifier.clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)).background(MaterialTheme.colorScheme.surface)) {
        CompositionLocalProvider(
            LocalLibraryPane provides true,
            LocalNavigator provides inside,
            // Its covers do not fly: nothing goes from one page to another here.
            com.rubengb.kalena.ui.navigation.LocalArtSpots provides null,
            com.rubengb.kalena.ui.navigation.LocalCiderTrial provides trial,
        ) {
            AnimatedContent(
                stack.size to stack.lastOrNull(),
                transitionSpec = {
                    if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                    else {
                        val deeper = targetState.first > initialState.first && initialState.first > 0
                        val back = targetState.first < initialState.first
                        val dir = if (deeper) 1 else if (back) -1 else 0
                        // Another of the list: a short rise in place. Deeper or back: it comes from its side.
                        (fadeIn(tween(220, delayMillis = 70)) + if (dir == 0) scaleIn(tween(300), initialScale = 0.985f) else slideInHorizontally(tween(320)) { dir * it / 14 }) togetherWith
                            (fadeOut(tween(110)) + slideOutHorizontally(tween(220)) { -dir * it / 14 })
                    }
                },
                contentKey = { it.second }, label = "libraryPane",
            ) { (depth, key) ->
                Box(Modifier.fillMaxSize()) {
                    if (key == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { MaterialPaneEmpty("library_music", "Elige algo de tu biblioteca", "Se abre aquí, junto a la lista.") }
                    else CompositionLocalProvider(LocalPaneRoot provides (depth <= 1)) {
                        when (libraryPaneKind(key)) {
                            "album" -> MaterialAlbumScreen(libraryPaneId(key), contentPadding)
                            "artist" -> MaterialArtistScreen(libraryPaneId(key), contentPadding)
                            else -> if (libraryPaneId(key) == LIBRARY_FAVORITES) MaterialFavoritesScreen(contentPadding) else MaterialPlaylistScreen(libraryPaneId(key), contentPadding)
                        }
                    }
                }
            }
        }
    }
    }
}

/** «Favoritas»' id in Biblioteca. */
internal const val LIBRARY_FAVORITES = "kalena:favoritas"

/** The letter over the first of each, in a list by name. */
@Composable
internal fun LetterHead(letter: String, side: androidx.compose.ui.unit.Dp) {
    Text(letter, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(750)), color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = side, top = 12.dp, bottom = 2.dp))
}

/** «Ángel» under A, «2Pac» and «¿Y tú?» under #. */
internal fun letterOf(name: String): String {
    val c = name.trim().firstOrNull() ?: return "#"
    val plain = java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD).first().uppercaseChar()
    return if (plain.isLetter()) (if (c == 'ñ' || c == 'Ñ') "Ñ" else plain.toString()) else "#"
}
