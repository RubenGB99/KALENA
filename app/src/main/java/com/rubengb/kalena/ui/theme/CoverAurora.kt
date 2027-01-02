package com.rubengb.kalena.ui.theme

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import kotlin.math.roundToInt

/**
 * Galaxy's aurora. Since 3.20.5 the cover of what plays, blurred (Jorge, 30-dic: «nos quedamos con la aurora
 * C»); since 3.21.0 the whole cover, not its centre (Jorge, 30-dic, with Sia's «This Is Acting»: «la imagen
 * que coge la aurora es esta del centro y un foco muy reducido»; approved moving in `docs/bocetos/aurora-nueva.html`):
 * - a ground: the whole cover, very blurred, over the whole screen (never a black corner);
 * - four pieces: each quarter of the cover in its corner of the screen, less blurred and more saturated,
 *   drifting and turning slowly, each at its own pace (as Apple Music's);
 * - (3.22.0, Jorge «parece LSD»: three slow pieces, far more blur, no patches of vivid colour; the veil darker over a light cover);
 * - a lighter veil than before.
 * It fades to the next cover when the song changes, once that cover's picture is there.
 *
 * One aurora for the whole window (Jorge, 30-dic: «que en el reproductor la aurora sea una continuación de la
 * biblioteca»): whatever part of the screen it fills, it draws its piece of one aurora laid over the whole
 * window, moving by the clock; so the page and the tablet's player panel beside it, or the player rising
 * over the page, meet with no seam.
 *
 * The blur is Android 12's; before it, only the ground (the cover's smallest size, soft by itself) and the
 * patches. Still with «Reducir movimiento», with [paused], and in the tests (an infinite animation's frames).
 */
@Composable
fun CoverAurora(
    art: ArtworkRef?,
    modifier: Modifier = Modifier,
    localPath: String? = null,
    /** Over a light page: a white veil instead of the dark one, so the page's dark text reads. */
    light: Boolean = false,
    paused: Boolean = false,
    /** Ajustes (Jorge, 31-dic, as his watch's settings): the aurora coming in from the left, fading to near black on the right. */
    side: Boolean = false,
    fallback: @Composable () -> Unit = { Box(Modifier.fillMaxSize().background(GalaxyBlack)) },
) {
    // Galaxy's colours (Jorge, 2-ene): «Neutro y acento», no aurora, graphite; «Un solo tono», every aurora from the
    // song that sounds; «Sobrio», the aurora dimmed.
    val colours = if (Sonora.visual.galaxyNew) Sonora.visual.galaxyColors else null
    if (colours == com.rubengb.kalena.data.settings.GalaxyColors.NEUTRO) {
        Box(modifier.fillMaxSize().background(if (light) Color(0xFFF2F2F4) else GalaxyGraphite))
        return
    }
    val playingArt = if (colours == com.rubengb.kalena.data.settings.GalaxyColors.TONO) galaxyPlayingArt() else null
    val shownArt = playingArt ?: art
    val shownPath = if (playingArt != null) null else localPath
    val motion = !Sonora.visual.reduceMotion && !paused
    // The clock every aurora reads (the same moment in all of them: the page's and the panel's match).
    val clock = remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    // Still: the same still moment in every aurora (their pieces meet at the seam all the same).
    val now: () -> Long = if (motion) ({ clock.longValue }) else ({ 0L })
    if (motion) LaunchedEffect(Unit) {
        while (true) androidx.compose.animation.core.withInfiniteAnimationFrameMillis { clock.longValue = android.os.SystemClock.uptimeMillis() }
    }
    // Where this aurora sits in the window, and the window's size: it draws its piece of the window's aurora.
    var at by remember { mutableStateOf(Offset.Zero) }
    // (Until it is placed, the screen's size: no first frame laid out at its own size.)
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val screen = with(LocalDensity.current) { IntSize(config.screenWidthDp.dp.roundToPx(), config.screenHeightDp.dp.roundToPx()) }
    var window by remember { mutableStateOf(IntSize.Zero) }
    // (Not cards to open an album from: the whole screen would be the cover the album flies from.)
    androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
    // Under it, until the picture is there, the cover's own dark tone when known (Jorge, 31-dic: opening an album
    // was black for a moment).
    val known = rememberKnownArtworkColors(shownArt, shownPath)
    Box(
        modifier.fillMaxSize().clipToBounds().background(if (light) Color.White else known?.dark ?: GalaxyBlack)
            .onPlaced { c -> at = c.positionInRoot(); window = c.findRootCoordinates().size },
    ) {
        Box(
            Modifier.layout { measurable, constraints ->
                val w = if (window.width > 0) window.width else maxOf(screen.width, constraints.maxWidth)
                val h = if (window.height > 0) window.height else maxOf(screen.height, constraints.maxHeight)
                val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(-at.x.roundToInt(), -at.y.roundToInt()) }
            },
        ) {
            // The cover on show stays whole; the next fades in over it only once its picture is there (never a
            // flash of the ground between two songs, nor the grey of a cover still loading).
            val want = shownArt to shownPath
            var base by remember { mutableStateOf(want) }
            CoverPieces(base, now, fallback, onPicture = {})
            if (want != base) key(want) {
                val fade = remember { Animatable(0f) }
                var loaded by remember { mutableStateOf(want.first == null && want.second == null) }
                LaunchedEffect(loaded) {
                    if (loaded) { fade.animateTo(1f, tween(1200)); base = want }
                }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) { CoverPieces(want, now, fallback, onPicture = { loaded = true }) }
            }
        }
        // The veil the text reads on, darker over a light cover (Jorge, 31-dic: white text on a light aurora did
        // not read): 0.24 → 0.52 at the top and 0.44 → 0.66 at the bottom, from a dark cover to a light one.
        val light01 = known?.brightness ?: 0.4f
        val k by androidx.compose.animation.core.animateFloatAsState(((light01 - 0.35f) / 0.35f).coerceIn(0f, 1f), tween(1200), label = "veil")
        Box(
            Modifier.fillMaxSize().drawBehind {
                if (side) drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.45f to Color.Black.copy(alpha = 0.78f), 0.75f to Color.Black.copy(alpha = 0.93f), 1f to Color.Black.copy(alpha = 0.93f)))
                else if (light) drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.5f), 1f to Color.White.copy(alpha = 0.66f)))
                else drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.24f + 0.28f * k), 1f to Color.Black.copy(alpha = 0.44f + 0.22f * k)))
                // «Sobrio»: much dimmer, towards graphite; «Un solo tono»: a little.
                if (!light) when (colours) {
                    com.rubengb.kalena.data.settings.GalaxyColors.SOBRIO -> drawRect(GalaxyGraphite.copy(alpha = 0.62f))
                    com.rubengb.kalena.data.settings.GalaxyColors.TONO -> drawRect(GalaxyGraphite.copy(alpha = 0.3f))
                    else -> Unit
                }
            },
        )
    }
    }
}

/** One drift of the aurora: back and forth over [ms], eased, read from the shared clock (0..1). */
private fun drift(now: Long, ms: Int): Float {
    val t = (now % (2L * ms)).toFloat() / ms
    val x = if (t <= 1f) t else 2f - t
    return androidx.compose.animation.core.FastOutSlowInEasing.transform(x)
}

/** How each quarter of the cover moves (as the approved sketch): where it goes (fractions of its size), how far it turns, its scale at both ends. */
private class Piece(val align: Alignment, val ms: Int, val dx: Float, val dy: Float, val turn: Float, val s0: Float, val s1: Float)

// 3.22.0 (Jorge, 31-dic: «parece LSD»; the approved «punto medio»): three pieces, slow.
private val Pieces = listOf(
    Piece(Alignment.TopStart, 46_000, 0.18f, 0.22f, 50f, 1f, 1.15f),
    Piece(Alignment.TopEnd, 52_000, -0.20f, 0.18f, -55f, 1.1f, 0.95f),
    Piece(Alignment.BottomEnd, 58_000, -0.18f, -0.24f, 50f, 1.15f, 1f),
)

/** The aurora of one cover over the whole window (or the fallback with none). */
@Composable
private fun CoverPieces(which: kotlin.Pair<ArtworkRef?, String?>, clock: () -> Long, fallback: @Composable () -> Unit, onPicture: () -> Unit) {
    val (ref, path) = which
    if (ref == null && path == null) { fallback(); return }
    val density = LocalDensity.current
    val blurs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // Made once (a new effect each frame would blur everything anew).
    val groundEffect = remember(density) { auroraEffect(with(density) { 76.dp.toPx() }, saturation = 1.4f, brightness = 0.92f) }
    val pieceEffect = remember(density) { auroraEffect(with(density) { 64.dp.toPx() }, saturation = 1.5f, brightness = 1f) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val wide = w > h
        // The ground: the whole cover, very blurred, a little larger than the window (a blur's edge never shows).
        Artwork(
            ref, localPath = path, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp),
            transparentPlaceholder = true, onPicture = { onPicture() },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.4f; scaleY = 1.4f
                if (blurs) renderEffect = groundEffect
            },
        )
        if (blurs) {
            // Each piece: 95 % × 62 % of a phone (62 % × 95 % of a landscape tablet), past the screen's edge in its corner.
            val pw = if (wide) w * 0.62f else w * 0.95f
            val ph = if (wide) h * 0.95f else h * 0.62f
            Pieces.forEach { piece ->
                val (x, y) = when (piece.align) {
                    Alignment.TopStart -> -0.25f * w to -0.15f * h
                    Alignment.TopEnd -> w - pw + 0.25f * w to -0.05f * h
                    Alignment.BottomStart -> -0.20f * w to h - ph + 0.12f * h
                    else -> w - pw + 0.22f * w to h - ph + 0.18f * h
                }
                Box(
                    Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                        .size(with(density) { pw.toDp() }, with(density) { ph.toDp() })
                        .graphicsLayer {
                            val d = drift(clock(), piece.ms)
                            translationX = piece.dx * pw * d
                            translationY = piece.dy * ph * d
                            rotationZ = piece.turn * d
                            val sc = piece.s0 + (piece.s1 - piece.s0) * d
                            scaleX = sc; scaleY = sc
                            renderEffect = pieceEffect
                            alpha = 0.75f
                        },
                ) {
                    // A quarter of the cover: the cover twice the piece's size, the piece showing its corner.
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(40)).clipToBounds()) {
                        Artwork(
                            ref, localPath = path, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp),
                            transparentPlaceholder = true,
                            modifier = Modifier.wrapContentSize(piece.align, unbounded = true)
                                .requiredSize(with(density) { (pw * 2).toDp() }, with(density) { (ph * 2).toDp() }),
                        )
                    }
                }
            }
        }
    }
}

/** Blur [radius] px, with the colour made [saturation] times as vivid and [brightness] times as bright (Android 12+). */
private fun auroraEffect(radius: Float, saturation: Float, brightness: Float): androidx.compose.ui.graphics.RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val m = android.graphics.ColorMatrix().apply {
        setSaturation(saturation)
        if (brightness != 1f) postConcat(android.graphics.ColorMatrix().apply { setScale(brightness, brightness, brightness, 1f) })
    }
    val colour = android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(m))
    val blur = android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.DECAL)
    return android.graphics.RenderEffect.createChainEffect(blur, colour).asComposeRenderEffect()
}

/**
 * Galaxy's album, artist and playlist pages (Jorge, 30-dic): the aurora of their own cover behind the whole
 * page, standing behind the list as it scrolls (nothing in the other styles). On a dark ground in both themes,
 * as those pages were.
 */
@Composable
fun GalaxyCoverGround(art: ArtworkRef?, localPath: String? = null) {
    if (!Sonora.visual.galaxyNew) return
    CoverAurora(art, localPath = localPath, paused = coverAuroraPaused())
}

/** True while the full player covers the page (its aurora need not turn); read without recomposing every frame. */
@Composable
fun coverAuroraPaused(): Boolean {
    val morph = com.rubengb.kalena.ui.player.LocalPlayerMorph.current
    val paused by remember(morph) { androidx.compose.runtime.derivedStateOf { morph.progress.value >= 1f } }
    return paused
}
