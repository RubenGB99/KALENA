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
import androidx.compose.ui.graphics.toArgb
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
    val reduceMotion by rememberUpdatedState(Sonora.visual.reduceMotion)
    val background = colorResource(R.color.kalena_background)
    val nota = ImageBitmap.imageResource(R.drawable.kalena_logo_nota)
    val upper = ImageBitmap.imageResource(R.drawable.kalena_logo_brazo_superior)
    val lower = ImageBitmap.imageResource(R.drawable.kalena_logo_brazo_inferior)

    // The animation on its own surface and thread ([IntroSurface]): nothing the app draws or builds
    // can stop it. With «Reducir movimiento», the simple fade below.
    val calmStart = remember { reduceMotion }
    if (!calmStart) {
        LaunchedEffect(Unit) { StartIntroState.started = true }
        val argb = background.toArgb()
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
                .clearAndSetSemantics { contentDescription = "Kalena" },
        ) {
            androidx.compose.ui.viewinterop.AndroidView(factory = { IntroSurface(it, argb) }, modifier = Modifier.fillMaxSize())
        }
        return
    }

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
            withTimeoutOrNull(STILL_WAIT_MS) { snapshotFlow { StartIntroState.ready && StartIntroState.playerReady }.first { it } }
            repeat(SETTLE_FRAMES + 1) { withFrameMillis { } }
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
        // The logo's frame (the three pieces' common canvas): it starts exactly where and as big as
        // Android drew its logo, and grows smoothly to about a third of the screen's width while
        // moving to the middle (Jorge's note of 20-oct, point 3). With «Reducir movimiento» it stays.
        val systemW = (StartIntroState.systemIconSize ?: FALLBACK_ICON.toPx()) * FRAME_IN_ICON
        val grown = max(systemW, size.width * FRAME_OF_SCREEN)
        val g = if (calm) 0f else decel(span(t, 0f, GROW_MS))
        val frameW = systemW + (grown - systemW) * g
        val k = frameW / FRAME_W
        val systemCentre = StartIntroState.systemIconCenter?.minus(origin) ?: center
        val centre = systemCentre + (center - systemCentre) * g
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
private const val STILL_WAIT_MS = 1_500L
/** Frames drawn after the first screen is ready before the zoom starts. */
private const val SETTLE_FRAMES = 2
/** If the first screen never says it is ready (no connection…), the zoom goes anyway. */
private const val READY_CAP_MS = 2_500f
/**
 * The K grows from Android's logo to [FRAME_OF_SCREEN] of the screen's width in this time: until
 * the anticipation starts, so the logo never stands still between the two.
 */
private const val GROW_MS = ZOOM_FROM
private const val FRAME_OF_SCREEN = 0.34f
/** The heartbeat while waiting: a pair of soft rings this often, from the end of the first ones. */
private const val BEATS_FROM = 1_100f
private const val BEAT_MS = 1_100f
private const val BEAT_SECOND_MS = 180f
private const val BEAT_RING_MS = 1_300f

/**
 * The opening animation drawn on its own surface, by its own thread, with its own OpenGL context
 * (Rubén, 22-oct: still a mini-stop now and then). Drawn with the app, it stopped whenever the
 * app's drawing did (Inicio built under it, the graphics card preparing Inicio's shapes the first
 * time they show, seen in system traces); here nothing the app does can stop it. It is the same
 * animation: the same pieces, times and curves as the Canvas in [StartIntro] (still kept for
 * «Reducir movimiento»), over the app, see-through where it lets Inicio show.
 */
private class IntroSurface(context: android.content.Context, background: Int) : android.opengl.GLSurfaceView(context) {
    private val renderer = IntroRenderer(context.resources, background)

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        setZOrderOnTop(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val at = IntArray(2)
        getLocationInWindow(at)
        renderer.origin = Offset(at[0].toFloat(), at[1].toFloat())
    }
}

/** Draws [StartIntro]'s animation with OpenGL ES 2 and runs its clock (see [IntroSurface]). */
private class IntroRenderer(private val res: android.content.res.Resources, background: Int) : android.opengl.GLSurfaceView.Renderer {
    @Volatile var origin = Offset.Zero
    private val density = res.displayMetrics.density
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val bg = floatArrayOf(android.graphics.Color.red(background) / 255f, android.graphics.Color.green(background) / 255f, android.graphics.Color.blue(background) / 255f)
    private val ringColor = KalenaLogoColor.let { floatArrayOf(it.red, it.green, it.blue) }
    private var w = 1f
    private var h = 1f
    private val proj = FloatArray(16)
    private val m = FloatArray(16)
    private var quad: java.nio.FloatBuffer? = null
    private var texProgram = 0
    private var shapeProgram = 0
    private val textures = IntArray(3)
    private val texW = IntArray(3)
    private val texH = IntArray(3)

    // The clock, as in [StartIntro]: still (as Android's logo) until the first screen and the
    // player are ready, a few frames to prepare every way it draws, then moving.
    private var phase = STILL
    private var startNs = 0L
    private var lastNs = 0L
    private var clock = 0f
    private var waited = 0f
    private var settle = 0
    private var warm = 0
    private var shift = -1f
    private var readyFrames = 0
    private var frames = 0
    private var handed = false
    private var t = 0f
    private var z = 0f
    @Volatile private var scale = INICIO_FROM_SCALE
    private val scalePending = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        texProgram = program(TEX_VERTEX, TEX_FRAGMENT)
        shapeProgram = program(SHAPE_VERTEX, SHAPE_FRAGMENT)
        quad = java.nio.ByteBuffer.allocateDirect(8 * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
            position(0)
        }
        android.opengl.GLES20.glGenTextures(3, textures, 0)
        val options = android.graphics.BitmapFactory.Options().apply { inScaled = false }
        listOf(R.drawable.kalena_logo_nota, R.drawable.kalena_logo_brazo_superior, R.drawable.kalena_logo_brazo_inferior).forEachIndexed { i, id ->
            val bitmap = android.graphics.BitmapFactory.decodeResource(res, id, options)
            texW[i] = bitmap.width
            texH[i] = bitmap.height
            android.opengl.GLES20.glBindTexture(android.opengl.GLES20.GL_TEXTURE_2D, textures[i])
            android.opengl.GLES20.glTexParameteri(android.opengl.GLES20.GL_TEXTURE_2D, android.opengl.GLES20.GL_TEXTURE_MIN_FILTER, android.opengl.GLES20.GL_LINEAR_MIPMAP_LINEAR)
            android.opengl.GLES20.glTexParameteri(android.opengl.GLES20.GL_TEXTURE_2D, android.opengl.GLES20.GL_TEXTURE_MAG_FILTER, android.opengl.GLES20.GL_LINEAR)
            android.opengl.GLES20.glTexParameteri(android.opengl.GLES20.GL_TEXTURE_2D, android.opengl.GLES20.GL_TEXTURE_WRAP_S, android.opengl.GLES20.GL_CLAMP_TO_EDGE)
            android.opengl.GLES20.glTexParameteri(android.opengl.GLES20.GL_TEXTURE_2D, android.opengl.GLES20.GL_TEXTURE_WRAP_T, android.opengl.GLES20.GL_CLAMP_TO_EDGE)
            android.opengl.GLUtils.texImage2D(android.opengl.GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            android.opengl.GLES20.glGenerateMipmap(android.opengl.GLES20.GL_TEXTURE_2D)
            bitmap.recycle()
        }
        android.opengl.GLES20.glEnable(android.opengl.GLES20.GL_BLEND)
        // Everything is premultiplied: the surface is see-through where Inicio shows.
        android.opengl.GLES20.glBlendFunc(android.opengl.GLES20.GL_ONE, android.opengl.GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }

    override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, width: Int, height: Int) {
        w = width.toFloat()
        h = height.toFloat()
        android.opengl.GLES20.glViewport(0, 0, width, height)
        android.opengl.Matrix.orthoM(proj, 0, 0f, w, h, 0f, -1f, 1f)
    }

    override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
        val now = System.nanoTime()
        if (startNs == 0L) {
            startNs = now
            lastNs = now
            main.post { StartIntroState.contentScale = INICIO_FROM_SCALE }
        }
        frames++
        val elapsed = (now - startNs) / 1e6f
        // Android's launch screen goes once ours (the same logo in the same place) is on screen.
        if (!handed && frames >= 3 && (StartIntroState.systemSplashReady || !StartIntroState.waitsForSystem || elapsed > HANDOVER_WAIT_MS)) {
            handed = true
            main.post { StartIntroState.handOver() }
        }
        when (phase) {
            STILL -> if ((StartIntroState.ready && StartIntroState.playerReady) || elapsed > STILL_WAIT_MS) {
                if (++settle > SETTLE_FRAMES) phase = WARM
            }
            WARM -> if (++warm > WARM_FRAMES) {
                phase = MOVING
                clock = 0f
                lastNs = now
                waited = elapsed
                main.post { StartIntroState.moving = true }
                IntroTrace.begin()
            }
            MOVING -> {
                IntroTrace.frame(now / 1_000_000L)
                clock += min((now - lastNs) / 1e6f, MAX_STEP_MS)
                lastNs = now
                if (StartIntroState.ready || clock + waited > READY_CAP_MS) readyFrames++
                if (shift < 0f && readyFrames > SETTLE_FRAMES) shift = max(0f, clock - ZOOM_FROM)
                t = clock
                z = if (shift < 0f) min(clock, ZOOM_FROM) else max(min(clock, ZOOM_FROM), clock - shift)
                IntroTrace.clock = z
                postScale(1f + (INICIO_FROM_SCALE - 1f) * (1f - decel(span(z, 950f, 1700f))))
                if (z >= END) {
                    phase = DONE
                    IntroTrace.end()
                    main.post { StartIntroState.finish() }
                }
            }
        }
        draw(warming = phase == WARM)
    }

    /** Inicio's scale, on the main thread (once per frame at most). */
    private fun postScale(value: Float) {
        scale = value
        if (!scalePending.getAndSet(true)) main.post {
            scalePending.set(false)
            StartIntroState.contentScale = scale
        }
    }

    private fun draw(warming: Boolean) {
        android.opengl.GLES20.glClearColor(0f, 0f, 0f, 0f)
        android.opengl.GLES20.glClear(android.opengl.GLES20.GL_COLOR_BUFFER_BIT)
        val center = Offset(w / 2f, h / 2f)
        val systemW = (StartIntroState.systemIconSize ?: (FALLBACK_ICON.value * density)) * FRAME_IN_ICON
        val grown = max(systemW, w * FRAME_OF_SCREEN)
        val g = decel(span(t, 0f, GROW_MS))
        val frameW = systemW + (grown - systemW) * g
        val k = frameW / FRAME_W
        val systemCentre = StartIntroState.systemIconCenter?.minus(origin) ?: center
        val centre = systemCentre + (center - systemCentre) * g
        val frameTopLeft = Offset(centre.x - frameW / 2f, centre.y - FRAME_H * k / 2f)
        fun onScreen(x: Float, y: Float) = Offset(frameTopLeft.x + x * k, frameTopLeft.y + y * k)

        val reveal = span(z, 950f, 1700f)
        fill(bg, if (warming) WARM_BACKGROUND else 1f - reveal * reveal * reveal)
        val reach = min(w, h) / 2f
        val ringWidth = RING_WIDTH.value * density
        if (warming) {
            // Every way it draws, once, unseen (its shaders are ready before anything moves).
            ring(center, reach, 0.5f, WARM_ALPHA * 2f, ringWidth)
            logo(frameTopLeft, k, Offset.Zero, 1f, 0f, 1f, 0f, 0f, WARM_ALPHA)
        }

        val zoomPivot = onScreen(ZOOM_X, ZOOM_Y)
        val zoomEnd = ZOOM_END_SCREENS * min(w, h) / frameW
        val logoScale = when {
            z < ZOOM_FROM -> 1f
            z < 850f -> 1f - 0.12f * smooth(span(z, ZOOM_FROM, 850f))
            else -> ANTICIPATION + (zoomEnd - ANTICIPATION) * cube(span(z, 850f, END_LOGO))
        }
        val logoAlpha = (1f - span(z, 1200f, END_LOGO)).let { it * it }
        val joint = zoomPivot + (onScreen(JOINT_X, JOINT_Y) - zoomPivot) * logoScale
        ring(joint, reach, span(t, 100f, 1000f), 0.6f, ringWidth)
        ring(joint, reach, span(t, 300f, 1200f), 0.45f, ringWidth)
        val zoomStartedAt = if (z > ZOOM_FROM) t - (z - ZOOM_FROM) else Float.MAX_VALUE
        var beat = BEATS_FROM
        while (beat < t && beat < zoomStartedAt) {
            ring(joint, reach, span(t, beat, beat + BEAT_RING_MS), 0.32f, ringWidth)
            ring(joint, reach, span(t, beat + BEAT_SECOND_MS, beat + BEAT_SECOND_MS + BEAT_RING_MS), 0.22f, ringWidth)
            beat += BEAT_MS
        }
        if (logoAlpha <= 0f) return
        logo(frameTopLeft, k, zoomPivot, logoScale, notaDrop(t) * frameW, notaScale(t), forkAngle(t - 100f), -forkAngle(t - 150f), logoAlpha)
    }

    /** The three official pieces, as [drawLogo], the whole scaled by [logoScale] around [pivot]. */
    private fun logo(frameTopLeft: Offset, k: Float, pivot: Offset, logoScale: Float, notaDy: Float, notaScale: Float, upperDeg: Float, lowerDeg: Float, alpha: Float) {
        fun base() {
            System.arraycopy(proj, 0, m, 0, 16)
            android.opengl.Matrix.translateM(m, 0, pivot.x, pivot.y, 0f)
            android.opengl.Matrix.scaleM(m, 0, logoScale, logoScale, 1f)
            android.opengl.Matrix.translateM(m, 0, -pivot.x + frameTopLeft.x, -pivot.y + frameTopLeft.y, 0f)
            android.opengl.Matrix.scaleM(m, 0, k, k, 1f)
        }
        base()
        android.opengl.Matrix.translateM(m, 0, NOTA_PIVOT_X, NOTA_PIVOT_Y + notaDy / k, 0f)
        android.opengl.Matrix.scaleM(m, 0, notaScale, notaScale, 1f)
        android.opengl.Matrix.translateM(m, 0, -NOTA_PIVOT_X, -NOTA_PIVOT_Y, 0f)
        piece(0, NOTA_X, NOTA_Y, alpha)
        base()
        turn(UPPER_PIVOT_X, UPPER_PIVOT_Y, upperDeg)
        piece(1, UPPER_X, UPPER_Y, alpha)
        base()
        turn(LOWER_PIVOT_X, LOWER_PIVOT_Y, lowerDeg)
        piece(2, LOWER_X, LOWER_Y, alpha)
    }

    private fun turn(x: Float, y: Float, degrees: Float) {
        android.opengl.Matrix.translateM(m, 0, x, y, 0f)
        android.opengl.Matrix.rotateM(m, 0, degrees, 0f, 0f, 1f)
        android.opengl.Matrix.translateM(m, 0, -x, -y, 0f)
    }

    private fun piece(i: Int, x: Int, y: Int, alpha: Float) {
        android.opengl.Matrix.translateM(m, 0, x.toFloat(), y.toFloat(), 0f)
        android.opengl.Matrix.scaleM(m, 0, texW[i].toFloat(), texH[i].toFloat(), 1f)
        val p = texProgram
        android.opengl.GLES20.glUseProgram(p)
        android.opengl.GLES20.glUniformMatrix4fv(android.opengl.GLES20.glGetUniformLocation(p, "uM"), 1, false, m, 0)
        android.opengl.GLES20.glUniform1f(android.opengl.GLES20.glGetUniformLocation(p, "uA"), alpha)
        android.opengl.GLES20.glActiveTexture(android.opengl.GLES20.GL_TEXTURE0)
        android.opengl.GLES20.glBindTexture(android.opengl.GLES20.GL_TEXTURE_2D, textures[i])
        android.opengl.GLES20.glUniform1i(android.opengl.GLES20.glGetUniformLocation(p, "uTex"), 0)
        drawQuad(p)
    }

    private fun fill(rgb: FloatArray, alpha: Float) = shape(0f, 0f, w, h, rgb, alpha, ring = false, Offset.Zero, 0f, 0f)

    private fun ring(at: Offset, reach: Float, p: Float, startAlpha: Float, width: Float) {
        if (p <= 0f || p >= 1f) return
        val r = reach * decel(p)
        val e = r + width
        shape(at.x - e, at.y - e, 2 * e, 2 * e, ringColor, startAlpha * (1f - p), ring = true, at, r, width)
    }

    private fun shape(x: Float, y: Float, width: Float, height: Float, rgb: FloatArray, alpha: Float, ring: Boolean, at: Offset, r: Float, stroke: Float) {
        val p = shapeProgram
        android.opengl.GLES20.glUseProgram(p)
        android.opengl.GLES20.glUniformMatrix4fv(android.opengl.GLES20.glGetUniformLocation(p, "uM"), 1, false, proj, 0)
        android.opengl.GLES20.glUniform4f(android.opengl.GLES20.glGetUniformLocation(p, "uRect"), x, y, width, height)
        android.opengl.GLES20.glUniform4f(android.opengl.GLES20.glGetUniformLocation(p, "uColor"), rgb[0], rgb[1], rgb[2], alpha)
        android.opengl.GLES20.glUniform4f(android.opengl.GLES20.glGetUniformLocation(p, "uRing"), at.x, at.y, r, if (ring) stroke else -1f)
        drawQuad(p)
    }

    private fun drawQuad(program: Int) {
        val position = android.opengl.GLES20.glGetAttribLocation(program, "aPos")
        android.opengl.GLES20.glEnableVertexAttribArray(position)
        android.opengl.GLES20.glVertexAttribPointer(position, 2, android.opengl.GLES20.GL_FLOAT, false, 0, quad)
        android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun program(vertex: String, fragment: String): Int {
        fun shader(type: Int, code: String) = android.opengl.GLES20.glCreateShader(type).also {
            android.opengl.GLES20.glShaderSource(it, code)
            android.opengl.GLES20.glCompileShader(it)
        }
        return android.opengl.GLES20.glCreateProgram().also {
            android.opengl.GLES20.glAttachShader(it, shader(android.opengl.GLES20.GL_VERTEX_SHADER, vertex))
            android.opengl.GLES20.glAttachShader(it, shader(android.opengl.GLES20.GL_FRAGMENT_SHADER, fragment))
            android.opengl.GLES20.glLinkProgram(it)
        }
    }

    private companion object {
        const val STILL = 0
        const val WARM = 1
        const val MOVING = 2
        const val DONE = 3

        const val TEX_VERTEX = """
            uniform mat4 uM;
            attribute vec2 aPos;
            varying vec2 vUv;
            void main() { vUv = aPos; gl_Position = uM * vec4(aPos, 0.0, 1.0); }
        """
        const val TEX_FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform float uA;
            varying vec2 vUv;
            void main() { gl_FragColor = texture2D(uTex, vUv) * uA; }
        """
        const val SHAPE_VERTEX = """
            uniform mat4 uM;
            uniform vec4 uRect;
            attribute vec2 aPos;
            varying vec2 vP;
            void main() { vP = uRect.xy + aPos * uRect.zw; gl_Position = uM * vec4(vP, 0.0, 1.0); }
        """
        const val SHAPE_FRAGMENT = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform vec4 uColor;
            uniform vec4 uRing;
            varying vec2 vP;
            void main() {
                float a = uColor.a;
                if (uRing.w > 0.0) {
                    float d = distance(vP, uRing.xy);
                    a *= clamp(uRing.w * 0.5 + 0.5 - abs(d - uRing.z), 0.0, 1.0);
                }
                gl_FragColor = vec4(uColor.rgb * a, a);
            }
        """
    }
}
