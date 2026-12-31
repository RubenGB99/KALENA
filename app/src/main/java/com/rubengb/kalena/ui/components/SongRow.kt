package com.rubengb.kalena.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import com.rubengb.kalena.data.settings.SwipeAction
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person

/**
 * Song row used in every list. Swipe right → add to queue, swipe left → favourite (with haptic
 * feedback); the same actions are available in the "…" menu and as TalkBack custom actions so
 * gestures are never the only way to reach them.
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    isFavorite: Boolean = song.isFavorite,
    showArtwork: Boolean = true,
    leadingNumber: Int? = null,
    subtitle: String = song.artistLine,
    onQueue: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    /** Denser row (smaller artwork, less padding) for the "compact list" view mode. */
    compact: Boolean = false,
    /** The row's own background (it covers what a swipe reveals): the page's colour on tinted pages. */
    background: Color = if (Sonora.visual.galaxyNew) Color.Transparent else Sonora.colors.background,
    /** Only the title, the line under it and «⋮» (no duration, heart or download mark). */
    bare: Boolean = false,
    /** The check after «⋮» when the song is in some playlist (not inside a playlist itself). */
    showInPlaylist: Boolean = true,
    /** The ✓ / ✓✓ / number also on a [bare] row (an artist's songs, Jorge 10-nov). */
    marksWhenBare: Boolean = false,
    /** Titles that do not fit move instead of ending in «…» (an artist's songs, Jorge 10-nov). */
    marquee: Boolean = false,
) {
    // «Favoritos» off: no swipe or accessibility action to favourite.
    @Suppress("NAME_SHADOWING")
    val onToggleFavorite = onToggleFavorite.takeIf { Sonora.visual.favorites }
    val downloaded = song.id in LocalDownloadedIds.current
    val marks = showInPlaylist && (!bare || marksWhenBare)
    val inPlaylist = marks && song.id in LocalPlaylistSongIds.current
    val colors = Sonora.colors
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(background)
                .combinedClickable(onClick = onClick, onLongClick = onMore, onLongClickLabel = "Más opciones")
                .padding(horizontal = 20.dp, vertical = if (compact) 4.dp else 8.dp)
                .semantics(mergeDescendants = true) {
                    customActions = listOfNotNull(
                        onQueue?.let { CustomAccessibilityAction("Añadir a la cola") { it(); true } },
                        onToggleFavorite?.let {
                            CustomAccessibilityAction(if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos") { it(); true }
                        },
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Galaxy over the aurora (Jorge, 31-dic: «textos ilegibles»): the number, the time and the marks as the
            // line under the title, not the faint grey, which did not read on a light aurora.
            val gNew = Sonora.visual.galaxyNew
            val faint = if (gNew) colors.textSecondary else colors.textTertiary
            val markTint = if (gNew) colors.textPrimary else colors.accent
            val markSize = if (gNew) 18.dp else 16.dp
            when {
                showArtwork -> Box(Modifier.size(if (compact) 40.dp else 52.dp)) {
                    Artwork(song.artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.SMALL, shape = KalenaShapes.art)
                    if (isCurrent) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) { PlayingIndicator(isPlaying, color = Color.White) }
                    }
                }
                leadingNumber != null -> Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                    if (isCurrent) PlayingIndicator(isPlaying, color = colors.accent)
                    else Text(leadingNumber.toString(), style = MaterialTheme.typography.bodyMedium, color = faint)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                val titleStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                val titleColor = if (isCurrent) colors.accent else colors.textPrimary
                // In long lists only the row that plays moves (Jorge, 30-dic), its two lines together.
                if (marquee || (isCurrent && (Sonora.visual.galaxy || Sonora.visual.material) && !Sonora.visual.car)) SyncedLines(song.id) {
                    MarqueeText(song.title, titleStyle, titleColor)
                    MarqueeText(subtitle, MaterialTheme.typography.bodySmall, colors.textSecondary)
                } else {
                    Text(song.title, style = titleStyle, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (downloaded && !bare) {
                Icon(Icons.Rounded.DownloadDone, contentDescription = "Disponible sin conexión", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            if (isFavorite && Sonora.visual.favorites && !bare) {
                Icon(Icons.Rounded.Favorite, contentDescription = "Favorito", tint = colors.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            if (song.durationMs > 0 && !bare) {
                if (gNew) Spacer(Modifier.width(10.dp))
                Text(formatDuration(song.durationMs), style = MaterialTheme.typography.bodySmall, color = faint)
            }
            IconButton(onClick = onMore) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones para ${song.title}", tint = colors.textSecondary)
            }
            // After «⋮»: in some playlist (Jorge's review of 2.57.0); it only tells. Its room is
            // kept in every row, so «⋮» stays in line from one row to the next.
            if (marks) {
                Box(Modifier.width(markSize), contentAlignment = Alignment.Center) {
                    // ✓ in one, ✓✓ in two, the number from three (Jorge's list of 8-nov).
                    val n = if (!inPlaylist) 0 else LocalPlaylistSongCounts.current[song.id] ?: 1
                    when {
                        n >= 3 -> Text("$n", style = MaterialTheme.typography.labelMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = markTint, maxLines = 1, modifier = Modifier.semantics { contentDescription = inPlaylistsLabel(n) })
                        n == 2 -> Icon(Icons.Rounded.DoneAll, contentDescription = inPlaylistsLabel(n), tint = markTint, modifier = Modifier.size(markSize))
                        n == 1 -> Icon(Icons.Rounded.Check, contentDescription = inPlaylistsLabel(n), tint = markTint, modifier = Modifier.size(markSize))
                    }
                }
            }
        }
    }

    // Galaxy (Jorge, 31-dic: the lists sat on a black block): no ground of its own over the aurora and glass, so the
    // swipe's colour shows only in the room the row leaves.
    SongSwipe(song, isFavorite, onQueue, onToggleFavorite, modifier, reveal = background.alpha < 1f, content = content)
}

/**
 * What swiping a song sideways does (chosen in Ajustes; Jorge's note of 16-oct, point 9), around
 * any song row: Kalena's and Galaxy's [SongRow] and Material's rows (Jorge, 17-nov: «las opciones
 * al deslizar no funcionan en Material»). With [reveal] the action's colour shows only in the
 * room the row leaves as it moves, in [shape] (Material's rows have no background of their own:
 * a full-row colour would show through them).
 */
@Composable
fun SongSwipe(
    song: Song,
    isFavorite: Boolean,
    onQueue: (() -> Unit)?,
    onToggleFavorite: (() -> Unit)?,
    modifier: Modifier = Modifier,
    reveal: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape = androidx.compose.ui.graphics.RectangleShape,
    /** Off, it stays as it is but does not move (while choosing several songs). */
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    @Suppress("NAME_SHADOWING")
    val onToggleFavorite = onToggleFavorite.takeIf { Sonora.visual.favorites }
    val haptics = LocalHapticFeedback.current
    val colors = Sonora.colors
    if (onQueue == null && onToggleFavorite == null) {
        Box(modifier) { content() }
        return
    }
    // What each side does is chosen in Ajustes (Jorge's note of 16-oct, point 9).
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
    val look by container.settings.settings.collectAsStateWithLifecycle()
    var addingToPlaylist by remember { mutableStateOf(false) }
    if (addingToPlaylist) AddToPlaylistSheet(listOf(song.id), onDismiss = { addingToPlaylist = false })
    val artistId = song.artists.firstOrNull { it.id != null }?.id
    fun usable(a: SwipeAction): Boolean = when (a) {
        SwipeAction.QUEUE, SwipeAction.PLAY_NEXT, SwipeAction.ADD_TO_PLAYLIST -> true
        SwipeAction.FAVORITE -> onToggleFavorite != null
        SwipeAction.GO_TO_ALBUM -> song.albumId != null
        SwipeAction.GO_TO_ARTIST -> artistId != null
        SwipeAction.NONE -> false
    }
    val right = look.swipeRight.takeIf(::usable)
    val left = look.swipeLeft.takeIf(::usable)
    fun perform(a: SwipeAction?) {
        when (a) {
            SwipeAction.QUEUE -> onQueue?.invoke() ?: container.player.addToQueue(listOf(song))
            SwipeAction.PLAY_NEXT -> container.player.playNext(listOf(song))
            SwipeAction.FAVORITE -> onToggleFavorite?.invoke()
            SwipeAction.ADD_TO_PLAYLIST -> addingToPlaylist = true
            SwipeAction.GO_TO_ALBUM -> song.albumId?.let(navigator::openAlbum)
            SwipeAction.GO_TO_ARTIST -> artistId?.let(navigator::openArtist)
            SwipeAction.NONE, null -> Unit
        }
    }
    if (right == null && left == null) {
        Box(modifier) { content() }
        return
    }

    var rowWidth by remember { mutableIntStateOf(0) }
    // 3.8.0 (Rubén's video of 17-dic: one swipe put Golden in the queue dozens of times): Material
    // 1.5.0 asks confirmValueChange again on every frame while the row goes back, so the action
    // would run each time. It runs once per swipe; the row back in place allows the next one.
    var done by remember { mutableStateOf(false) }
    lateinit var state: SwipeToDismissBoxState
    state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            // Only a deliberate swipe counts: the row has to be let go of past the threshold. A
            // quick flick that barely moves it (fast enough for the box to want to settle) or a
            // scroll drifting sideways does nothing.
            val dragged = runCatching { abs(state.requireOffset()) }.getOrDefault(0f)
            if (!done && rowWidth > 0 && dragged >= rowWidth * SWIPE_FRACTION) {
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> { done = true; perform(right) }
                    SwipeToDismissBoxValue.EndToStart -> { done = true; perform(left) }
                    SwipeToDismissBoxValue.Settled -> Unit
                }
            }
            false // always snap back: these are actions, not dismissals
        },
        positionalThreshold = { distance -> distance * SWIPE_FRACTION },
    )
    // Back in place (nearly): the next swipe may act again.
    LaunchedEffect(state) {
        snapshotFlow { runCatching { abs(state.requireOffset()) }.getOrDefault(0f) < 1f }
            .distinctUntilChanged()
            .collect { home -> if (home) done = false }
    }
    // A tick when the swipe goes past the point where letting go does the action.
    LaunchedEffect(state) {
        snapshotFlow { rowWidth > 0 && runCatching { abs(state.requireOffset()) }.getOrDefault(0f) >= rowWidth * SWIPE_FRACTION }
            .distinctUntilChanged()
            .collect { armed -> if (armed) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    SwipeToDismissBox(
        state = state,
        modifier = modifier.onSizeChanged { rowWidth = it.width },
        enableDismissFromStartToEnd = enabled && right != null,
        enableDismissFromEndToStart = enabled && left != null,
        backgroundContent = {
            val direction = state.dismissDirection
            fun look(a: SwipeAction?, alignment: Alignment): Quad = when (a) {
                SwipeAction.QUEUE -> Quad(colors.accentSecondary, Icons.AutoMirrored.Rounded.PlaylistAdd, "A la cola", alignment)
                SwipeAction.PLAY_NEXT -> Quad(colors.accentTertiary, Icons.AutoMirrored.Rounded.PlaylistPlay, "A continuación", alignment)
                SwipeAction.FAVORITE -> Quad(
                    colors.accent,
                    if (isFavorite) Icons.Rounded.FavoriteBorder else Icons.Rounded.Favorite,
                    if (isFavorite) "Quitar" else "Favorito",
                    alignment,
                )
                SwipeAction.ADD_TO_PLAYLIST -> Quad(Color(0xFF3B7BDB), Icons.AutoMirrored.Rounded.QueueMusic, "A una playlist", alignment)
                SwipeAction.GO_TO_ALBUM -> Quad(Color(0xFF4A505C), Icons.Rounded.Album, "Ir al álbum", alignment)
                SwipeAction.GO_TO_ARTIST -> Quad(Color(0xFF4A505C), Icons.Rounded.Person, "Ir al artista", alignment)
                SwipeAction.NONE, null -> Quad(Color.Transparent, null, "", Alignment.Center)
            }
            val (bg, icon, label, alignment) = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> look(right, Alignment.CenterStart)
                SwipeToDismissBoxValue.EndToStart -> look(left, Alignment.CenterEnd)
                else -> Quad(Color.Transparent, null, "", Alignment.Center)
            }
            // (Its width read while laying out, not composing: no recomposition on every frame of the drag.)
            val strip = if (!reveal) Modifier.fillMaxSize() else Modifier.fillMaxHeight().layout { m, c ->
                val w = runCatching { abs(state.requireOffset()) }.getOrDefault(0f).toInt().coerceIn(0, c.maxWidth)
                val p = m.measure(c.copy(minWidth = w, maxWidth = w))
                layout(w, p.height) { p.place(0, 0) }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = alignment) {
            Box(
                strip
                    .clip(shape)
                    .background(bg)
                    .padding(horizontal = if (reveal) 16.dp else 24.dp),
                contentAlignment = alignment,
            ) {
                if (icon != null) {
                    Row(Modifier.wrapContentWidth(if (alignment == Alignment.CenterEnd) Alignment.End else Alignment.Start, unbounded = true), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(icon, contentDescription = null, tint = Color.White)
                        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
            }
            }
        },
    ) { content() }
}

/** How far (of the row's width) a song has to be swiped for «A la cola» / «Favorito». */
private const val SWIPE_FRACTION = 0.4f

private data class Quad(val a: Color, val b: ImageVector?, val c: String, val d: Alignment)

/** Animated equalizer bars shown next to the song that is playing. */
@Composable
fun PlayingIndicator(isPlaying: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "bars")
    val reduce = Sonora.visual.reduceMotion
    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(420, 300, 520).forEachIndexed { i, duration ->
            val fraction by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(duration + i * 40), RepeatMode.Reverse),
                label = "bar$i",
            )
            val h = if (isPlaying && !reduce) fraction else 0.35f + 0.2f * i
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight(h.coerceIn(0.1f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}
