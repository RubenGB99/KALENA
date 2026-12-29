package com.rubengb.kalena.ui.material

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.pluralEs
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.AddToPlaylistSheet
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.components.downloadStartedMessage
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Expressive
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Choosing several songs at once (3.19.25; Rubén, 29-dic: «Si y vamos con lo siguiente», and «3» of three
 * looks): «Seleccionar» in a song's menu, a circle on the left of each song, how many above and, in the
 * place of the bar and the mini, a big «Añadir a playlist» and the rest beside it.
 *
 * One at a time in the whole app ([owner]: the list it is in); [MainScaffold] hides the bar meanwhile.
 */
class SongSelection {
    internal var owner by mutableStateOf<PickScope?>(null)
    val active: Boolean get() = owner != null
    fun end() { owner = null }
}

val LocalSongSelection = staticCompositionLocalOf<SongSelection?> { null }

/** The list a song is in, if its songs can be chosen; null: they cannot (no «Seleccionar» in their menu). */
val LocalPickScope = staticCompositionLocalOf<PickScope?> { null }

class PickScope internal constructor(private val selection: SongSelection) {
    /** The list's songs, for «Todas» and the order; null: not all of them are known (Biblioteca reads them as it goes). */
    internal var songs: List<Song>? = null
    internal var onRemove: ((List<Song>) -> Unit)? = null
    private var chosen by mutableStateOf<Map<String, Song>>(emptyMap())
    /** 0 the list as always, 1 its circles in place: read only while laying out and drawing. */
    internal val shown = Animatable(0f)

    val picking: Boolean get() = selection.owner === this
    val count: Int get() = chosen.size
    /** In the list's order, or as they were touched. */
    val picked: List<Song> get() = songs?.filter { key(it) in chosen }?.takeIf { it.size == chosen.size } ?: chosen.values.toList()
    val all: Boolean get() = songs.let { s -> !s.isNullOrEmpty() && s.all { key(it) in chosen } }

    fun isPicked(song: Song) = key(song) in chosen
    fun start(song: Song) { chosen = mapOf(key(song) to song); selection.owner = this }
    fun toggle(song: Song) { val k = key(song); chosen = if (k in chosen) chosen - k else chosen + (k to song) }
    fun toggleAll() { chosen = if (all) emptyMap() else songs.orEmpty().associateBy(::key) }
    fun end() { if (picking) selection.owner = null }

    /** What is no longer in the list is not chosen either. */
    internal fun keepOnly(now: List<Song>) {
        if (chosen.isEmpty()) return
        val here = now.mapTo(HashSet(), ::key)
        if (chosen.keys.any { it !in here }) chosen = chosen.filterKeys { it in here }
    }

    /** The same song twice in a playlist are two. */
    private fun key(song: Song) = song.playlistItemId ?: song.id
}

@Composable
internal fun rememberPickScope(songs: List<Song>?, onRemove: ((List<Song>) -> Unit)? = null): PickScope? {
    val selection = LocalSongSelection.current ?: return null
    val scope = remember(selection) { PickScope(selection) }
    SideEffect { scope.songs = songs; scope.onRemove = onRemove }
    LaunchedEffect(songs) { songs?.let(scope::keepOnly) }
    val still = Sonora.visual.reduceMotion
    LaunchedEffect(scope.picking, still) {
        val to = if (scope.picking) 1f else 0f
        if (still) scope.shown.snapTo(to) else scope.shown.animateTo(to, Expressive.effects())
    }
    // The page is left: the bar comes back.
    DisposableEffect(scope) { onDispose { scope.end() } }
    return scope
}

/** A page whose songs can be chosen: [content] with, over it, how many and what to do with them. */
@Composable
internal fun PickableSongs(songs: List<Song>?, onRemove: ((List<Song>) -> Unit)? = null, content: @Composable () -> Unit) {
    val scope = rememberPickScope(songs, onRemove)
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalPickScope provides scope) { content() }
        if (scope != null) PickOverlay(scope, Modifier.fillMaxSize())
    }
}

/** A row's touch: it is chosen while choosing, else [normal]. */
@Composable
internal fun Modifier.pickClicks(song: Song, normal: Modifier): Modifier {
    val scope = LocalPickScope.current
    return if (scope?.picking == true) toggleable(value = scope.isPicked(song), role = Role.Checkbox, onValueChange = { scope.toggle(song) }) else then(normal)
}

/** How much of the chosen row's colour shows, 0 to 1. */
@Composable
internal fun pickedAlpha(song: Song): Float {
    val scope = LocalPickScope.current
    val on = scope?.picking == true && scope.isPicked(song)
    return if (Sonora.visual.reduceMotion) (if (on) 1f else 0f) else animateFloatAsState(if (on) 1f else 0f, Expressive.fastEffects(), label = "picked").value
}

/** Whether [PickLead] takes any room now. */
@Composable
internal fun pickLeadHere(): Boolean {
    val scope = LocalPickScope.current ?: return false
    return remember(scope) { derivedStateOf { scope.picking || scope.shown.value > 0f } }.value
}

/** The circle on the left of a song: it makes its room as it comes. */
@Composable
internal fun PickLead(song: Song) {
    val scope = LocalPickScope.current ?: return
    if (!pickLeadHere()) return
    val s = MaterialTheme.colorScheme
    val k = pickedAlpha(song)
    Box(
        Modifier.layout { m, _ ->
            val side = MARK.roundToPx()
            val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(side, side))
            val w = ((side + GAP.roundToPx()) * scope.shown.value).roundToInt()
            layout(w, side) { p.placeWithLayer(w - side - GAP.roundToPx(), 0) { alpha = scope.shown.value } }
        }.clip(CircleShape).border(2.dp, s.outline.copy(alpha = 1f - k), CircleShape).background(s.primary.copy(alpha = k), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (k > 0f) MSym("check", size = 18.dp, weight = 700, tint = s.onPrimary, modifier = Modifier.graphicsLayer { alpha = k; scaleX = 0.6f + 0.4f * k; scaleY = scaleX }) }
}

/** A song's ⋮, which goes while choosing, leaving [end] of margin. */
@Composable
internal fun PickTail(menu: SongMenu, open: Boolean, onOpenChange: (Boolean) -> Unit) {
    val scope = LocalPickScope.current
    if (scope == null) { SongMenuButton(menu, open, onOpenChange); return }
    // (Until it is gone, so that its menu closes with its own animation.)
    val gone by remember(scope) { derivedStateOf { scope.picking && scope.shown.value >= 1f } }
    Box(
        Modifier.layout { m, c ->
            val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
            val full = 48.dp.roundToPx()
            val w = (full + (16.dp.roundToPx() - full) * scope.shown.value).roundToInt()
            layout(w, p.height) { p.placeWithLayer(0, 0) { alpha = 1f - scope.shown.value } }
        },
    ) {
        if (!gone) SongMenuButton(menu, open) { if (!it || !scope.picking) onOpenChange(it) }
    }
}

/** Over the list: how many are chosen, above; what to do with them, below. */
@Composable
internal fun PickOverlay(scope: PickScope, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val work = rememberCoroutineScope()
    val still = Sonora.visual.reduceMotion
    var adding by remember { mutableStateOf<List<Song>?>(null) }
    var removing by remember { mutableStateOf<List<Song>?>(null) }
    var more by remember { mutableStateOf(false) }
    BackHandler(enabled = scope.picking) { scope.end() }
    if (scope.picking) ThemeStatusIcons()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(scope.picking) { if (scope.picking) focus.clearFocus() } // The keyboard, over a search.
    adding?.let { list -> AddToPlaylistSheet(list.map { it.id }.distinct(), onDismiss = { adding = null }, onAdded = { scope.end() }) }
    removing?.let { list ->
        ConfirmDialog(
            title = "Quitar de la playlist",
            message = if (list.size == 1) "«${list.first().title}» dejará de estar en esta playlist." else "${list.size} canciones dejarán de estar en esta playlist.",
            confirmLabel = "Quitar",
            onConfirm = { removing = null; scope.onRemove?.invoke(list); scope.end() },
            onDismiss = { removing = null },
        )
    }
    /** Does it with the songs chosen and ends. */
    // (Only while choosing: the buttons are still there for a moment as they go, and a second tap did it twice.)
    fun act(what: (List<Song>) -> Unit) { val list = scope.picked; if (scope.picking && list.isNotEmpty()) { what(list); scope.end() } }

    Box(modifier) {
        val inset = with(LocalDensity.current) { com.rubengb.kalena.ui.navigation.pageStatusTop(this).toDp() }
        AnimatedVisibility(
            scope.picking, Modifier.align(Alignment.TopCenter),
            enter = if (still) androidx.compose.animation.EnterTransition.None else fadeIn(Expressive.effects()) + slideInVertically(Expressive.offset()) { -it / 3 },
            exit = if (still) androidx.compose.animation.ExitTransition.None else fadeOut(Expressive.fastEffects()) + slideOutVertically(Expressive.offset()) { -it / 3 },
            label = "pickTop",
        ) {
            Row(
                // (Its touches stay in it: under it are the page's own buttons.)
                Modifier.fillMaxWidth().background(s.surfaceContainerHigh).pointerInput(Unit) { detectTapGestures { } }.padding(top = inset + 6.dp, bottom = 6.dp, start = 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton48("close", "Dejar de seleccionar", tint = s.onSurface) { scope.end() }
                // (Big letters on a small phone: smaller, never cut.)
                androidx.compose.foundation.text.BasicText(
                    when (val n = scope.count) { 0 -> "Elige canciones"; 1 -> "1 seleccionada"; else -> "$n seleccionadas" },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(700), color = s.onSurface), maxLines = 1, overflow = TextOverflow.Clip,
                    autoSize = MaterialTheme.typography.titleLarge.fontSize.let { androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = it * 0.5f, maxFontSize = it) },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
                )
                if (!scope.songs.isNullOrEmpty()) Text(
                    if (scope.all) "Ninguna" else "Todas", style = MaterialTheme.typography.labelLarge, color = s.primary, maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (scope.all) "No seleccionar ninguna" else "Seleccionar todas") { scope.toggleAll() }.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
        AnimatedVisibility(
            scope.picking, Modifier.align(Alignment.BottomCenter),
            enter = if (still) androidx.compose.animation.EnterTransition.None else fadeIn(Expressive.effects()) + slideInVertically(Expressive.offset()) { it / 2 },
            exit = if (still) androidx.compose.animation.ExitTransition.None else fadeOut(Expressive.fastEffects()) + slideOutVertically(Expressive.offset()) { it / 2 },
            label = "pickBottom",
        ) {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to s.surface.copy(alpha = 0f), 0.55f to s.surface.copy(alpha = 0.86f), 1f to s.surface)), contentAlignment = Alignment.Center) {
                Row(
                    // (The gaps between the buttons too: a touch there chose the song under them.)
                    Modifier.navigationBarsPadding().padding(top = 24.dp).pointerInput(Unit) { detectTapGestures { } }.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp).widthIn(max = 560.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    val some = scope.count > 0
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
                        // Its whole words, or its short name where they do not fit (never cut).
                        val whole = materialButtonWidth("Añadir a playlist") - 16.dp <= maxWidth
                        MaterialButton(if (whole) "Añadir a playlist" else "Playlist", "playlist_add", filled = true, enabled = some, onClick = { if (scope.picking) adding = scope.picked }, modifier = Modifier.fillMaxWidth(), height = 64.dp, sides = 16.dp)
                    }
                    Row(Modifier.height(64.dp).barCard(CircleShape).padding(horizontal = 6.dp).graphicsLayer { alpha = if (some) 1f else 0.38f }.then(if (some) Modifier else Modifier.clearAndSetSemantics { }), verticalAlignment = Alignment.CenterVertically) {
                        IconButton48("queue_music", "Añadir a la cola", tint = s.onSurface) {
                            act { l -> container.player.addToQueue(l); messenger.show(if (l.size == 1) "«${l.first().title}» añadida a la cola" else "${l.size} canciones añadidas a la cola") }
                        }
                        IconButton48("download", "Descargar", tint = s.onSurface) {
                            act { l ->
                                // One that failed is asked for again.
                                val have = container.offline.songs.value.filterValues { !it.failed }
                                val list = l.filter { it.id !in have }.distinctBy { it.id }
                                if (list.isEmpty()) messenger.show(if (l.any { have[it.id]?.pending == true }) "Ya se están descargando" else "Ya están descargadas")
                                else container.appScope.launch { container.offline.downloadSongs(list); messenger.show(downloadStartedMessage(container.settings.current.downloadWifiOnly)) }
                            }
                        }
                        Box {
                            IconButton48("more_vert", "Más opciones", tint = s.onSurface) { if (some) more = true }
                            val likes = Sonora.visual.favorites
                            val liked = container.favorites.overrides.value
                            val allLiked = more && scope.picked.all { liked[it.id] ?: it.isFavorite }
                            val anyDown = more && scope.picked.any { it.id in container.offline.songs.value }
                            MaterialMenu(more, { more = false }, listOfNotNull(
                                MenuEntry("playlist_play", "Reproducir a continuación") {
                                    act { l -> container.player.playNext(l); messenger.show(if (l.size == 1) "«${l.first().title}» sonará a continuación" else "${l.size} canciones sonarán a continuación") }
                                },
                                if (likes) MenuEntry("favorite", if (allLiked) "Quitar de Me gusta" else "Me gusta", checked = allLiked) {
                                    act { l -> container.appScope.launch { like(container, l, !allLiked) { messenger.show(it) } } }
                                } else null,
                                scope.onRemove?.let { MenuEntry("playlist_remove", "Quitar de esta playlist") { if (scope.picking) removing = scope.picked } },
                                if (anyDown) MenuEntry("delete", "Quitar descargas") {
                                    act { l ->
                                        val have = container.offline.songs.value
                                        val list = l.map { it.id }.distinct().filter { it in have }
                                        container.appScope.launch { list.forEach { container.offline.removeSong(it) }; messenger.show("${pluralEs(list.size, "descarga eliminada", "descargas eliminadas")}") }
                                    }
                                } else null,
                            ), look = MenuLook.GROUPED)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun like(container: com.rubengb.kalena.di.AppContainer, songs: List<Song>, on: Boolean, say: (String) -> Unit) {
    val list = songs.distinctBy { it.id }.filter { (container.favorites.overrides.value[it.id] ?: it.isFavorite) != on }
    // At the first that fails it stops: without connection each one would take its seconds to say so.
    val failed = list.firstNotNullOfOrNull { (container.library.setFavorite(it.id, on) as? Outcome.Failure)?.error?.message }
    say(failed ?: when { !on -> "Quitadas de Me gusta"; else -> "Añadidas a Me gusta" })
}

private val MARK = 26.dp
private val GAP = 14.dp
