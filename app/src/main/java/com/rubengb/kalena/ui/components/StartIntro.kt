package com.rubengb.kalena.ui.components

import android.app.Activity
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.R
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** State of the opening animation, shared with the app underneath it. */
object StartIntroState {
    /** True once the opening animation has finished in this run of the app. */
    var done by mutableStateOf(false)

    /** The screen shown first (Inicio, Coche or the login) has its content: the zoom can go. */
    var ready by mutableStateOf(false)
        private set

    /** Scale of the app under the opening: Inicio comes in from 114 %. */
    var contentScale by mutableFloatStateOf(1f)
        internal set

    /** The opening started in this run (an activity rebuilt during it, by a turn, plays it again). */
    internal var started = false

    /** Size and centre (window pixels) of the logo Android drew on its launch screen. */
    internal var systemIconSize by mutableStateOf<Float?>(null)
    internal var systemIconCenter by mutableStateOf<Offset?>(null)

    /** Android's launch screen is on screen and waits for the animation to take over. */
    internal var systemSplashReady by mutableStateOf(false)
    private var waitingForSystem = false
    private var removeSystemSplash: (() -> Unit)? = null
    private var handedOver = false

    fun markReady() {
        if (!ready) ready = true
    }

    /** The player is connected (or there is none to wait for): its first state is on screen. */
    var playerReady by mutableStateOf(false)
        private set

    fun markPlayerReady() {
        if (!playerReady) playerReady = true
    }

    /** The animation is moving: from now until it ends the screen under it is held ([heldDuringIntro]). */
    var moving by mutableStateOf(false)
        internal set

    /**
     * Called by MainActivity before its first frame. On a cold start the animation plays and takes
     * over from Android's launch screen (Android 12+) at the same place and size. Coming back to an
     * activity Android rebuilt (from recents) skips it; a rebuild during the animation replays it.
     */
    fun onActivityCreated(activity: Activity, restored: Boolean) {
        if (done) return
        if (restored && !started) {
            done = true
            return
        }
        if (restored) {
            // Rebuilt by a turn of the screen: the logo stays centred, at the size it had.
            systemIconCenter = null
            return
        }
        if (Build.VERSION.SDK_INT >= 31) followSystemSplash(activity)
    }

    @RequiresApi(31)
    private fun followSystemSplash(activity: Activity) {
        waitingForSystem = true
        activity.splashScreen.setOnExitAnimationListener { view ->
            view.iconView?.takeIf { it.width > 0 }?.let { icon ->
                val at = IntArray(2)
                icon.getLocationInWindow(at)
                systemIconSize = icon.width.toFloat()
                systemIconCenter = Offset(at[0] + icon.width / 2f, at[1] + icon.height / 2f)
            }
            removeSystemSplash = { view.remove() }
            if (handedOver) handOver() else systemSplashReady = true
        }
    }

    internal val waitsForSystem get() = waitingForSystem

    /** Our first frame, with the logo where Android's was, is on screen: Android's can go. */
    internal fun handOver() {
        handedOver = true
        removeSystemSplash?.invoke()
        removeSystemSplash = null
    }

    internal fun finish() {
        handOver()
        contentScale = 1f
        moving = false
        done = true
    }
}

/**
 * [value] as it was when the opening animation started moving, until it has ended (then, and on
 * any screen opened later, [value] as it is). Changes coming while it moves (fresh data from
 * Jellyfin, the player's queue, its cover's colours) would rebuild the screen under the logo and
 * stop the animation for an instant (Rubén, 21-oct); they are shown at its end, in one go.
 */
@Composable
fun <T> heldDuringIntro(value: T): T {
    val held = remember { arrayOfNulls<Any>(1) }
    val taken = remember { BooleanArray(1) }
    if (StartIntroState.done || !StartIntroState.moving) return value
    if (!taken[0]) {
        held[0] = value
        taken[0] = true
    }
    @Suppress("UNCHECKED_CAST")
    return held[0] as T
}

/**
 * Opening of Kalena (Jorge's option E, 2.18.0), on a cold start only: the note of the logo gives a
 * hit, the two arms of the K vibrate like a tuning fork while two thin rings spread out, and the
 * camera goes through the K into Inicio. It starts exactly over Android's own launch logo, which
 * stays still (as Android's) while Inicio is first built under it, so nothing stops once it moves;
 * if Inicio is still slower, the rings beat after the vibration and the zoom goes when it is ready.
 * With «Reducir movimiento» the logo just fades into Inicio.
 * Only turns, scales and fades are used; touches are blocked while it is on screen.
 */
@Composable
fun StartIntro() {
    if (StartIntroState.done) return
    // Material: the prototype's own opening (a cookie and the K flying to Inicio).
    if (Sonora.visual.material) { com.rubengb.kalena.ui.material.MaterialStartIntro(Sonora.visual.reduceMotion); return }
    val reduceMotion by rememberUpdatedState(Sonora.visual.reduceMotion)
    val background = colorResource(R.color.kalena_background)
    val nota = ImageBitmap.imageResource(R.drawable.kalena_logo_nota)
    val upper = ImageBitmap.imageResource(R.drawable.kalena_logo_brazo_superior)
    val lower = ImageBitmap.imageResource(R.drawable.kalena_logo_brazo_inferior)

    // Milliseconds of the sketch: [t] for the hit, the vibration and the rings; [z] for the
    // anticipation, the zoom and Inicio (held at 600 while Inicio is not ready).
    var t by remember { mutableFloatStateOf(0f) }
    var z by remember { mutableFloatStateOf(0f) }
    // A few frames, with everything still, in which Inicio and every way the animation draws (the
    // see-through background, the fading logo, the rings) are drawn once, all but invisible.
    var warming by remember { mutableStateOf(false) }
    var overlayAlpha by remember { mutableFloatStateOf(1f) }
    var calm by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    // While the logo waits still for the first screen, soft rings beat out of it (Jorge, 22-oct:
    // «que no se quede fija»): [wait] runs from the hand-over, rings start until [waitEnd].
    var wait by remember { mutableFloatStateOf(-1f) }
    var waitEnd by remember { mutableFloatStateOf(Float.MAX_VALUE) }

    LaunchedEffect(Unit) {
        StartIntroState.started = true
        if (StartIntroState.waitsForSystem) {
            withTimeoutOrNull(HANDOVER_WAIT_MS) { snapshotFlow { StartIntroState.systemSplashReady }.first { it } }
        }
        // Two frames, so ours (logo in the same place) is on screen before Android's screen goes.
        withFrameMillis { }
        withFrameMillis { }
        StartIntroState.handOver()
        val start = withFrameMillis { it }
        // The animation's own clock: it never jumps more than [MAX_STEP_MS] in a frame, so a frame
        // Android is slow to draw (Inicio composing its first screen under the logo) slows it for an
        // instant instead of making it skip ahead after standing still (Rubén, 20-oct: a micro-stop).
        var clock = 0f
        var last = start
        // The graphics card prepares how to draw each kind of shape the first time one is really
        // drawn; under the opaque background nothing of Inicio is, so it all came at once when the
        // background began to clear, half a second with the logo stopped mid-zoom (Rubén, 21-oct;
        // seen in system traces: «shader_compile»). Done here, still, it shows as nothing.
        suspend fun warmUp() {
            warming = true
            repeat(WARM_FRAMES) { withFrameMillis { } }
            warming = false
        }
        if (reduceMotion) {
            calm = true
            withTimeoutOrNull(READY_CAP_MS.toLong()) { snapshotFlow { StartIntroState.ready }.first { it } }
            warmUp()
            val from = withFrameMillis { it }
            while (true) {
                val p = ((withFrameMillis { it } - from) / CALM_FADE_MS.toFloat()).coerceAtMost(1f)
                overlayAlpha = 1f - p
                if (p >= 1f) break
            }
        } else {
            StartIntroState.contentScale = INICIO_FROM_SCALE
            // The first screen is built under the logo before anything moves (Rubén, 21-oct: a stop
            // of more than half a second while the K grew, Inicio being built for the first time).
            // Until then the logo stays still where Android's was, just as Android's own launch
            // screen; the animation then plays on a free hand, from its start.
            wait = 0f
            while (!(StartIntroState.ready && StartIntroState.playerReady)) {
                val frame = withFrameMillis { it }
                wait = (frame - start).toFloat()
                if (wait >= STILL_WAIT_MS) break
            }
            waitEnd = wait
            repeat(SETTLE_FRAMES + 1) { wait = (withFrameMillis { it } - start).toFloat() }
            warmUp()
            clock = 0f
            last = withFrameMillis { it }
            // The still wait counts towards the longest one for the first screen (never added to it).
            val waited = (last - start).toFloat()
            StartIntroState.moving = true
            var shift = -1f
            var readyFrames = 0
            IntroTrace.begin()
            while (true) {
                val frame = withFrameMillis { it }
                IntroTrace.frame(frame)
                clock += min((frame - last).toFloat(), MAX_STEP_MS)
                last = frame
                val now = clock
                // Ready a couple of frames after the first screen says so: its first, heavy layout is
                // drawn by then, so the zoom starts on a free hand.
                if (StartIntroState.ready || now + waited > READY_CAP_MS) readyFrames++
                val ready = readyFrames > SETTLE_FRAMES
                // The zoom starts as soon as it is ready (it used to wait for the vibration to end: a
                // stop of up to 300 ms with the logo still when Inicio was ready between 600 and 900).
                if (shift < 0f && ready) shift = max(0f, now - ZOOM_FROM)
                t = now
                wait = (frame - start).toFloat()
                z = if (shift < 0f) min(now, ZOOM_FROM) else max(min(now, ZOOM_FROM), now - shift)
                IntroTrace.clock = z
                StartIntroState.contentScale = 1f + (INICIO_FROM_SCALE - 1f) * (1f - decel(span(z, 950f, 1700f)))
                if (z >= END) break
            }
        }
        IntroTrace.end()
        StartIntroState.finish()
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
            .graphicsLayer { alpha = overlayAlpha }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .clearAndSetSemantics { contentDescription = "Kalena" },
    ) {
        // The logo's frame (the three pieces' common canvas): exactly where and as big as Android
        // drew its logo, all the way (Jorge, 22-oct: no longer grown to a third of the screen).
        val frameW = (StartIntroState.systemIconSize ?: FALLBACK_ICON.toPx()) * FRAME_IN_ICON
        val k = frameW / FRAME_W
        val centre = StartIntroState.systemIconCenter?.minus(origin) ?: center
        val frameTopLeft = Offset(centre.x - frameW / 2f, centre.y - FRAME_H * k / 2f)
        fun onScreen(x: Float, y: Float) = Offset(frameTopLeft.x + x * k, frameTopLeft.y + y * k)

        // Inicio shows through as this background clears (slowly at first: the logo is gone by then).
        val reveal = span(z, 950f, 1700f)
        drawRect(background, alpha = if (warming) WARM_BACKGROUND else 1f - reveal * reveal * reveal)
        if (warming) {
            // The fading logo and a ring, as they are drawn later, at an alpha nobody sees.
            drawLogo(frameTopLeft, k, nota, upper, lower, notaDy = 0f, notaScale = 1f, upperDeg = 0f, lowerDeg = 0f, alpha = WARM_ALPHA)
            ring(center, min(size.width, size.height) / 2f, 0.5f, WARM_ALPHA * 2f)
        }

        if (calm) {
            drawLogo(frameTopLeft, k, nota, upper, lower, notaDy = 0f, notaScale = 1f, upperDeg = 0f, lowerDeg = 0f, alpha = 1f)
            return@Canvas
        }

        // Whole logo: anticipation (to 88 %) and then the accelerating zoom through the gap of the K.
        val zoomPivot = onScreen(ZOOM_X, ZOOM_Y)
        val zoomEnd = ZOOM_END_SCREENS * min(size.width, size.height) / frameW
        val logoScale = when {
            z < ZOOM_FROM -> 1f
            z < 850f -> 1f - 0.12f * smooth(span(z, ZOOM_FROM, 850f))
            else -> ANTICIPATION + (zoomEnd - ANTICIPATION) * cube(span(z, 850f, END_LOGO))
        }
        // Gone quickly, so nothing see-through stays over Inicio.
        val logoAlpha = (1f - span(z, 1200f, END_LOGO)).let { it * it }

        // Two thin rings from the joint of the arms to the short edge of the screen.
        val joint = zoomPivot + (onScreen(JOINT_X, JOINT_Y) - zoomPivot) * logoScale
        val reach = min(size.width, size.height) / 2f
        // The heartbeat while the logo waited still for the first screen (each ring ends its way).
        if (wait >= 0f) {
            var w = WAIT_BEAT_FROM
            while (w < wait && w < waitEnd) {
                ring(joint, reach, span(wait, w, w + BEAT_RING_MS), 0.32f)
                ring(joint, reach, span(wait, w + BEAT_SECOND_MS, w + BEAT_SECOND_MS + BEAT_RING_MS), 0.22f)
                w += BEAT_MS
            }
        }
        ring(joint, reach, span(t, 100f, 1000f), 0.6f)
        ring(joint, reach, span(t, 300f, 1200f), 0.45f)
        // While the first screen is not ready, the rings keep coming out of the K, softly, like a
        // heartbeat (never still, so it does not look stuck); none starts once the zoom has.
        val zoomStartedAt = if (z > ZOOM_FROM) t - (z - ZOOM_FROM) else Float.MAX_VALUE
        var beat = BEATS_FROM
        while (beat < t && beat < zoomStartedAt) {
            ring(joint, reach, span(t, beat, beat + BEAT_RING_MS), 0.32f)
            ring(joint, reach, span(t, beat + BEAT_SECOND_MS, beat + BEAT_SECOND_MS + BEAT_RING_MS), 0.22f)
            beat += BEAT_MS
        }

        if (logoAlpha <= 0f) return@Canvas
        scale(logoScale, pivot = zoomPivot) {
            drawLogo(
                frameTopLeft, k, nota, upper, lower,
                notaDy = notaDrop(t) * frameW,
                notaScale = notaScale(t),
                upperDeg = forkAngle(t - 100f),
                lowerDeg = -forkAngle(t - 150f),
                alpha = logoAlpha,
            )
        }
    }
}

/** The three official pieces in their places; arms turn on the end joined to the stem. */
private fun DrawScope.drawLogo(
    frameTopLeft: Offset,
    k: Float,
    nota: ImageBitmap,
    upper: ImageBitmap,
    lower: ImageBitmap,
    notaDy: Float,
    notaScale: Float,
    upperDeg: Float,
    lowerDeg: Float,
    alpha: Float,
) {
    // Everything below is in the frame's own pixels (1313 × 1198), so the pieces always match.
    withTransform({
        translate(frameTopLeft.x, frameTopLeft.y)
        scale(k, k, pivot = Offset.Zero)
    }) {
        translate(top = notaDy / k) {
            scale(notaScale, pivot = Offset(NOTA_PIVOT_X, NOTA_PIVOT_Y)) { piece(nota, NOTA_X, NOTA_Y, alpha) }
        }
        rotate(upperDeg, pivot = Offset(UPPER_PIVOT_X, UPPER_PIVOT_Y)) { piece(upper, UPPER_X, UPPER_Y, alpha) }
        rotate(lowerDeg, pivot = Offset(LOWER_PIVOT_X, LOWER_PIVOT_Y)) { piece(lower, LOWER_X, LOWER_Y, alpha) }
    }
}

private fun DrawScope.piece(image: ImageBitmap, x: Int, y: Int, alpha: Float) = drawImage(
    image,
    dstOffset = IntOffset(x, y),
    dstSize = IntSize(image.width, image.height),
    alpha = alpha,
    filterQuality = FilterQuality.High,
)

private fun DrawScope.ring(at: Offset, reach: Float, p: Float, startAlpha: Float) {
    if (p <= 0f || p >= 1f) return
    drawCircle(
        color = KalenaLogoColor,
        radius = reach * decel(p),
        center = at,
        alpha = startAlpha * (1f - p),
        style = Stroke(width = RING_WIDTH.toPx()),
    )
}

/** The hit of the note: down 4 px of the sketch (at 150 ms), 2 px up (350 ms), back (550 ms). */
private fun notaDrop(t: Float): Float = when {
    t < 150f -> DROP * decel(span(t, 0f, 150f))
    t < 350f -> DROP + (BOUNCE - DROP) * smooth(span(t, 150f, 350f))
    else -> BOUNCE * (1f - smooth(span(t, 350f, 550f)))
}

private fun notaScale(t: Float): Float = when {
    t < 150f -> 1f - 0.035f * decel(span(t, 0f, 150f))
    else -> 1f - 0.035f * (1f - smooth(span(t, 150f, 350f)))
}

/** −10°, +7°, −4.5°, +2.5° and 0°, one every 150 ms, starting at 0 (the lower arm mirrors it). */
private fun forkAngle(t: Float): Float {
    if (t <= 0f || t >= 750f) return 0f
    val step = (t / 150f).toInt()
    val from = if (step == 0) 0f else FORK[step - 1]
    return from + (FORK[step] - from) * smooth(t / 150f - step)
}

private fun span(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun smooth(p: Float) = 0.5f - 0.5f * kotlin.math.cos(Math.PI.toFloat() * p)
private fun decel(p: Float) = sin(Math.PI.toFloat() / 2f * p)
private fun cube(p: Float) = p * p * p

private val FORK = floatArrayOf(-10f, 7f, -4.5f, 2.5f, 0f)

// The pieces' common frame and where each piece sits in it (from Jorge's three PNG).
private const val FRAME_W = 1313f
private const val FRAME_H = 1198f
private const val NOTA_X = 183
private const val NOTA_Y = 83
private const val UPPER_X = 591
private const val UPPER_Y = 342
private const val LOWER_X = 643
private const val LOWER_Y = 745
// The note squashes on its foot; each arm turns on its end at the stem.
private const val NOTA_PIVOT_X = 445f
private const val NOTA_PIVOT_Y = 1109f
private const val UPPER_PIVOT_X = 618f
private const val UPPER_PIVOT_Y = 742f
private const val LOWER_PIVOT_X = 690f
private const val LOWER_PIVOT_Y = 815f
// Where the rings start (the joint of the arms) and the zoom's centre (the gap of the K).
private const val JOINT_X = 640f
private const val JOINT_Y = 785f
private const val ZOOM_X = 596f
private const val ZOOM_Y = 640f
// The note's drop and bounce, as a part of the frame's width (4 and 2 px of the sketch).
private const val DROP = 0.041f
private const val BOUNCE = -0.0205f

/** The frame takes the middle half of Android's launch icon (see kalena_splash_icon). */
private const val FRAME_IN_ICON = 0.5f
private val FALLBACK_ICON = 192.dp
private val RING_WIDTH = 2.dp

private const val ZOOM_FROM = 600f
private const val ANTICIPATION = 0.88f
private const val END_LOGO = 1500f
private const val END = 1700f
/** At the end of the zoom the frame is this many times the screen's short edge (already faded). */
private const val ZOOM_END_SCREENS = 7f
private const val INICIO_FROM_SCALE = 1.14f
private const val CALM_FADE_MS = 200
/** Longest wait for Android's launch screen to hand over before starting anyway. */
private const val HANDOVER_WAIT_MS = 400L
/** Longest step of the animation's clock in one frame (about two frames at 60 Hz). */
private const val MAX_STEP_MS = 34f
/** Frames of [StartIntro]'s warm-up (the graphics card prepares Inicio's shapes before anything moves). */
private const val WARM_FRAMES = 3
/** The background over Inicio while warming up: see-through by a hair, so Inicio is really drawn. */
private const val WARM_BACKGROUND = 0.996f
private const val WARM_ALPHA = 0.004f
/** Longest the logo waits still, before moving, for the first screen to be built. */
private const val STILL_WAIT_MS = 1_500f
/** Frames drawn after the first screen is ready before the zoom starts. */
private const val SETTLE_FRAMES = 2
/** If the first screen never says it is ready (no connection…), the zoom goes anyway. */
private const val READY_CAP_MS = 2_500f
/** The first beat while the logo waits still (a quick start shows none). */
private const val WAIT_BEAT_FROM = 350f
/** The heartbeat while waiting: a pair of soft rings this often, from the end of the first ones. */
private const val BEATS_FROM = 1_100f
private const val BEAT_MS = 1_100f
private const val BEAT_SECOND_MS = 180f
private const val BEAT_RING_MS = 1_300f
