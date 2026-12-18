package com.rubengb.kalena.ui.car

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.radio.isRadio
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.SkeletonBox
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.theme.GalaxyBackdrop
import com.rubengb.kalena.ui.theme.GalaxyBlack
import com.rubengb.kalena.ui.theme.GalaxyLayout
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberArtworkColors

/**
 * «Sonando» in the car (3.6.30): the cover as big as the height allows, the song, the bar and
 * huge buttons; Galaxy behind it, the player's glows in the cover's colours. «Cola» opens the
 * usual player, without lyrics in the car (Jorge, 6-dic).
 */
@Composable
fun CarNowPlayingScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current
    val galaxy = Sonora.visual.galaxy
    val reduceMotion = Sonora.visual.reduceMotion
    val colors = Sonora.colors
    val cover = rememberArtworkColors(song?.artwork)
    Box(Modifier.fillMaxSize().background(if (galaxy) GalaxyBlack else colors.background)) {
        if (galaxy) GalaxyBackdrop(cover.glows, GalaxyLayout.TABLET, motion = !reduceMotion && state.isPlaying)
        if (song == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("No suena nada", "Elige una playlist, una emisora o algo de Recientes y sonará aquí.", plain = true)
            }
            return@Box
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(start = SIDE, end = SIDE, top = 16.dp, bottom = 16.dp + contentPadding.calculateBottomPadding()),
        ) {
            val art = minOf(maxHeight, maxWidth * 0.42f)
            // Measured, not guessed (independent review): on a phone across, the buttons as they
            // fit in what is left beside the cover, and less room between the lines.
            val k = ((maxWidth - art - 40.dp) / (SMALL * 2 + BIG * 2 + PLAY + 32.dp)).coerceIn(0.6f, 1f)
            val short = maxHeight < 400.dp
            val gap = if (short) 12.dp else 24.dp
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    ref = song.artwork,
                    contentDescription = "Portada de ${song.title}",
                    modifier = Modifier.size(art),
                    size = ArtSize.LARGE,
                    shape = KalenaShapes.art,
                )
                Spacer(Modifier.width(40.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    val titleStyle = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                    Text(
                        song.title,
                        style = if (galaxy) com.rubengb.kalena.ui.theme.headerStyle(titleStyle, song.title) else titleStyle,
                        color = colors.textPrimary,
                        maxLines = if (short) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(if (short) 2.dp else 6.dp))
                    Text(song.artistLine, style = MaterialTheme.typography.titleLarge, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    song.album?.takeIf { it.isNotBlank() && !song.isRadio && !short }?.let {
                        Text(it, style = MaterialTheme.typography.titleMedium, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!song.isRadio && state.durationMs > 0) {
                        Spacer(Modifier.height(gap))
                        CarProgress(state.durationMs, state.isPlaying, song.id, cover.bars.firstOrNull() ?: colors.accent)
                    }
                    Spacer(Modifier.height(gap))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        if (!song.isRadio) {
                            CarIconButton(Icons.Rounded.Shuffle, if (state.shuffle) "Aleatorio activado" else "Aleatorio", SMALL * k, lit = state.shuffle) {
                                container.player.setShuffle(!state.shuffle)
                            }
                        }
                        CarIconButton(Icons.Rounded.SkipPrevious, "Anterior", BIG * k, enabled = state.hasPrevious || !song.isRadio, primary = true) { container.player.previous() }
                        CarPlayButton(state.isPlaying, PLAY * k) { container.player.togglePlayPause() }
                        CarIconButton(Icons.Rounded.SkipNext, "Siguiente", BIG * k, enabled = state.hasNext, primary = true) { container.player.next() }
                        if (!song.isRadio) {
                            val one = state.repeatMode == Player.REPEAT_MODE_ONE
                            CarIconButton(
                                if (one) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                when (state.repeatMode) { Player.REPEAT_MODE_OFF -> "Repetir"; Player.REPEAT_MODE_ONE -> "Repetir una"; else -> "Repetir todo" },
                                SMALL * k,
                                lit = state.repeatMode != Player.REPEAT_MODE_OFF,
                            ) { container.player.cycleRepeat() }
                        }
                    }
                    Spacer(Modifier.height(gap))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!song.isRadio) {
                            val favorite = rememberIsFavorite(song.id, song.isFavorite)
                            val toggle = rememberFavoriteToggler()
                            CarPill(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) "En favoritos" else "Favorito") { toggle(song.id, favorite) }
                        }
                        CarPill(Icons.AutoMirrored.Rounded.QueueMusic, "Cola") {
                            com.rubengb.kalena.ui.player.PlayerOpening.ask(com.rubengb.kalena.ui.player.PlayerPanel.QUEUE)
                            navigator.openPlayer()
                        }
                    }
                }
            }
        }
    }
}

/** The bar with the time gone and the time left; the second moves on its own while it plays. */
@Composable
private fun CarProgress(durationMs: Long, playing: Boolean, songId: String, colour: Color) {
    val container = LocalAppContainer.current
    // The player's own position (four times a second, also for a device followed with Connect).
    val position by container.player.position.collectAsStateWithLifecycle()
    val fraction = (position.toFloat() / durationMs).coerceIn(0f, 1f)
    val colors = Sonora.colors
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.textPrimary.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(if (Sonora.visual.galaxy) colors.textPrimary else colour))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(time(position), style = MaterialTheme.typography.titleMedium, color = colors.textSecondary)
            Spacer(Modifier.weight(1f))
            Text("-" + time((durationMs - position).coerceAtLeast(0)), style = MaterialTheme.typography.titleMedium, color = colors.textSecondary)
        }
    }
}

private fun time(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** The play button: the biggest, a full circle (white in Galaxy, the accent in Kalena). */
@Composable
internal fun CarPlayButton(playing: Boolean, size: Dp, onClick: () -> Unit) {
    val galaxy = Sonora.visual.galaxy
    val colors = Sonora.colors
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (galaxy) Color.White else colors.accent)
            .clickable(role = Role.Button, onClickLabel = if (playing) "Pausar" else "Reproducir", onClick = onClick)
            .semantics(mergeDescendants = true) {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playing) "Pausar" else "Reproducir",
            tint = if (galaxy) GalaxyBlack else Color.White,
            modifier = Modifier.size(size * 0.56f),
        )
    }
}

/** A round button on a see-through pill; [lit] (shuffle or repeat on) a little brighter. */
@Composable
internal fun CarIconButton(icon: ImageVector, label: String, size: Dp, lit: Boolean = false, enabled: Boolean = true, primary: Boolean = false, onClick: () -> Unit) {
    val main = lit || primary
    val galaxy = Sonora.visual.galaxy
    val colors = Sonora.colors
    val tint = when {
        !enabled -> colors.textTertiary
        lit && !galaxy -> colors.accent
        main -> colors.textPrimary
        else -> colors.textSecondary
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (lit) 0.16f else 0.08f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

/** A see-through pill with an icon and a word (Galaxy's buttons, at the car's size). */
@Composable
internal fun CarPill(icon: ImageVector?, label: String, onClick: () -> Unit) {
    val colors = Sonora.colors
    Row(
        Modifier
            .height(PILL)
            .clip(RoundedCornerShape(PILL / 2))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1)
    }
}

/** «Recientes» in the car (3.6.30): the albums heard last, as big rows. */
@Composable
fun CarRecentScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    var albums by remember { mutableStateOf<List<Album>?>(null) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        container.library.homeFeed().collect { r ->
            when (r) {
                is Outcome.Success -> { albums = r.value.recentAlbums; error = null }
                is Outcome.Failure -> if (albums == null) error = r.error
            }
        }
    }
    CarListPage("Recientes", contentPadding) {
        val list = albums
        when {
            list == null && error != null -> item(key = "error") { ErrorState(error!!, onRetry = { reload++ }, plain = true) }
            list == null -> items(4, key = { "sk$it" }) { SkeletonBox(Modifier.fillMaxWidth().height(ROW), RoundedCornerShape(ROW_RADIUS)) }
            list.isEmpty() -> item(key = "empty") { EmptyState("Nada reciente", "Lo que escuches aparecerá aquí.", plain = true) }
            else -> items(list, key = { it.id }) { album ->
                CarRow(
                    album.artwork,
                    album.title,
                    album.artists.joinToString(", ") { it.name },
                    Icons.Rounded.Album,
                    onClick = { navigator.openAlbum(album.id) },
                )
            }
        }
    }
}

/** A car list's page: its title in the header font and big rows under it. */
@Composable
internal fun CarListPage(
    title: String,
    contentPadding: PaddingValues,
    state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    actions: @Composable RowScope.() -> Unit = {},
    rows: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val galaxy = Sonora.visual.galaxy
    Box(Modifier.fillMaxSize().background(if (galaxy) GalaxyBlack else Sonora.colors.background)) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SIDE, end = SIDE, bottom = contentPadding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(HEADER), verticalAlignment = Alignment.CenterVertically) {
                    val style = MaterialTheme.typography.headlineMedium
                    Text(
                        title,
                        style = if (galaxy) com.rubengb.kalena.ui.theme.headerStyle(style, title) else style.copy(fontWeight = FontWeight.Bold),
                        color = Sonora.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
            rows()
        }
    }
}

/** One big row: the cover, the name and a line under it; the whole row is the button. */
@Composable
internal fun CarRow(
    artwork: ArtworkRef?,
    title: String,
    subtitle: String?,
    placeholder: ImageVector,
    modifier: Modifier = Modifier,
    localCover: String? = null,
    mark: com.rubengb.kalena.ui.components.CoverMark? = null,
    onClick: () -> Unit,
) {
    val colors = Sonora.colors
    val galaxy = Sonora.visual.galaxy
    Row(
        modifier
            .fillMaxWidth()
            .height(ROW)
            .clip(RoundedCornerShape(ROW_RADIUS))
            .background(if (galaxy) Color.White.copy(alpha = 0.05f) else colors.backgroundElevated)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            ref = artwork,
            localPath = localCover,
            contentDescription = null,
            modifier = Modifier.size(ROW - 24.dp),
            size = ArtSize.MEDIUM,
            shape = KalenaShapes.art,
            placeholderIcon = placeholder,
            mark = mark,
        )
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            Text(
                title,
                style = if (galaxy) com.rubengb.kalena.ui.theme.headerStyle(style, title) else style,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.titleMedium, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal val SIDE = 28.dp
private val HEADER = 76.dp
internal val ROW = 104.dp
private val ROW_RADIUS = 22.dp
private val PILL = 56.dp
internal val PLAY = 120.dp
internal val BIG = 96.dp
private val SMALL = 68.dp
