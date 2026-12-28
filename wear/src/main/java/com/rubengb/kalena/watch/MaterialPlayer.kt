package com.rubengb.kalena.watch

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Icon
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearState

/** The colours of the song shown, from the phone or, without it, from the cover itself; they pass softly to the next song's. */
@Composable
internal fun songTones(ui: WatchUi, state: WearState): CoverTones {
    // Without the phone's word: the cover's own; while neither is here, the colours there were (never a flash of green).
    val own = state.artColor ?: ui.shownArt?.let { ui.clock?.vivid ?: GREY }
    val before = WatchLook.tones
    val to = remember(own, state.accentColor, before) { if (own == null && state.accentColor == null) before else tonesOf(own, state.accentColor) }
    val ms = if (LocalContext.current.let { c -> remember { reduceMotion(c) } }) 0 else TONES_MS
    val ground by animateColorAsState(to.ground, tween(ms), label = "ground")
    val deep by animateColorAsState(to.deep, tween(ms), label = "deep")
    val tone by animateColorAsState(to.tone, tween(ms), label = "tone")
    val ink by animateColorAsState(to.ink, tween(ms), label = "ink")
    return CoverTones(ground, deep, tone, ink)
}

/** The cover on the upper part, melting into its own colour below (Rubén's 2). Passes softly to the next song's. */
@Composable
internal fun MeltingCover(art: ImageBitmap?, tones: CoverTones, height: Dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(tones.ground)) {
        Crossfade(art, animationSpec = tween(TONES_MS), label = "cover") { a ->
            if (a != null) Image(a, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(height))
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                val end = height.toPx() / size.height
                // The time's shade on top; the cover is gone a little before its own lower edge.
                drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.32f), 0.2f to Color.Transparent))
                drawRect(Brush.verticalGradient(0f to tones.ground.copy(alpha = 0f), end * 0.4f to tones.ground.copy(alpha = 0f), end * 0.7f to tones.ground.copy(alpha = 0.86f), end * 0.88f to tones.ground, 1f to tones.deep))
            },
        )
    }
}

/**
 * The player: the cover, the song over its colour, previous, play inside the song's ring (dragged
 * round to move in the song) and next, and the queue, where «Dónde suena» and «Añadir a lista»
 * are too. Places in 226ths of the screen, whatever the watch's size.
 */
@Composable
internal fun MaterialControls(
    ui: WatchUi,
    state: WearState,
    resume: Boolean,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onQueue: () -> Unit,
    onDragging: (Long?) -> Unit,
) {
    val tones = songTones(ui, state)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = maxWidth / 226f
        fun Modifier.at(x: Float, y: Float) = this.align(Alignment.Center).offset(u * (x - 113f), u * (y - 113f))
        MeltingCover(ui.shownArt, tones, u * 172f)
        CoverClock(Modifier.at(113f, 18f), size = (u * 14f).text())
        FadingText(state.title.orEmpty(), materialStyle((u * 21f).text(), 800), Color.White, u * 190f, Modifier.at(113f, 107f))
        FadingText(state.artist.orEmpty(), materialStyle((u * 13f).text(), 500), Color.White.copy(alpha = 0.82f), u * 168f, Modifier.at(113f, 125f))
        Bare(Icons.Rounded.SkipPrevious, "Anterior", !resume, u, Modifier.at(49f, 165f)) { onControl(WearAction.PREVIOUS) }
        Bare(Icons.Rounded.SkipNext, "Siguiente", !resume, u, Modifier.at(177f, 165f)) { onControl(WearAction.NEXT) }
        SeekRing(
            state = state, stateAt = ui.stateAt, canSeek = !resume, onSeek = onSeek,
            modifier = Modifier.at(113f, 165f).size(u * 78f), ring = u * 62f, touch = u * 78f, stroke = u * 4f,
            onDragging = onDragging, accent = tones.tone, trackAlpha = 0.22f, inner = u * 27f,
        ) {
            val label = if (state.isPlaying) "Pausar" else if (resume) "Seguir con la última canción" else "Reproducir"
            Box(
                Modifier.size(u * 49f).clip(CircleShape).background(tones.tone)
                    .clickable(role = Role.Button, onClickLabel = label) { onControl(if (resume) WearAction.RESUME else WearAction.TOGGLE) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = tones.ink, modifier = Modifier.size(u * 30f)) }
        }
        Box(
            Modifier.at(113f, 214.5f).size(u * 84f, u * 23f).clickable(role = Role.Button, onClickLabel = "Cola, dónde suena y guardar", onClick = onQueue)
                .semantics { contentDescription = "Cola y opciones" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(u * 19f).offset(y = u * -2.5f)) }
    }
}

/** One line that moves when it does not fit [width], its letters fading at the sides instead of being cut. */
@Composable
internal fun FadingText(text: String, style: TextStyle, color: Color, width: Dp, modifier: Modifier, /** Only as wide as its text when that is less. */ wrap: Boolean = false) {
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) { width.roundToPx() }
    val long = remember(text, style, room) { measurer.measure(forKalenaFont(text), style, softWrap = false, maxLines = 1).size.width > room }
    MovingText(
        text, style, color,
        modifier.then(if (wrap) Modifier.widthIn(max = width) else Modifier.width(width)).then(
            if (!long) Modifier else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.07f to Color.Black, 0.9f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
        ),
    )
}

@Composable
private fun Bare(icon: ImageVector, label: String, enabled: Boolean, u: Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(u * 48f).clip(CircleShape).alpha(if (enabled) 1f else DIMMED)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(u * 35f)) }
}

@Composable
internal fun Dp.text(): androidx.compose.ui.unit.TextUnit = with(androidx.compose.ui.platform.LocalDensity.current) { this@text.toSp() }

/** How long a song's colours and cover take to become the next one's. */
internal const val TONES_MS = 450
