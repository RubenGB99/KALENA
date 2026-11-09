package com.rubengb.kalena.ui.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import com.rubengb.kalena.R
import com.rubengb.kalena.ui.components.StartIntroState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A spring as the prototype's `spring()`: mass 1, stiffness [k], damping ratio [z]; [step] moves
 * it by dt seconds towards [to].
 */
internal class ProtoSpring(private val k: Float, private val z: Float, var x: Float, var to: Float, var v: Float = 0f) {
    fun step(dtMs: Float) {
        val c = 2f * z * sqrt(k)
        var left = dtMs / 1000f
        while (left > 0f) {           // small steps, as the prototype's 60 Hz loop
            val dt = minOf(left, 1f / 240f)
            val a = -k * (x - to) - c * v
            v += a * dt
            x += v * dt
            left -= dt
        }
    }
    val done get() = kotlin.math.abs(x - to) < 0.001f && kotlin.math.abs(v) < 0.01f
}

/**
 * Kalena's opening in style Material, the prototype's `intro()`: on the screen's colour, a 9-lobe
 * cookie (176, primary-container) springs in (bouncy: 260 / 0.55) turning all the time (0.05° a
 * millisecond); 160 ms later the K (84 × 93, on-primary-container) pops inside it (opacity ×2,
 * from 40 %); at 1050 ms (or as soon as Inicio has its content, if later) the K flies to its place
 * at the top of Inicio taking primary (spatial spring), the cookie folds away turning faster and
 * the background clears (380 ms, 60 later) while Inicio comes in (from 94 %, overshooting a little).
 * Taps are blocked while it is on screen. With «Reducir movimiento» it is not shown.
 */
@Composable
fun MaterialStartIntro(reduceMotion: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val logo = painterResource(R.drawable.kalena_logo_white)
    val topInset = WindowInsets.statusBars.getTop(density).toFloat()
    var rot by remember { mutableFloatStateOf(0f) }
    var shapeScale by remember { mutableFloatStateOf(0f) }
    var markIn by remember { mutableFloatStateOf(0f) }
    var fly by remember { mutableFloatStateOf(0f) }
    var bg by remember { mutableFloatStateOf(1f) }
    // From Android's launch background to the screen's colour (it jumped: 0B0B10 → 121212 → surface).
    var tone by remember { mutableFloatStateOf(0f) }
    var cookieAlpha by remember { mutableFloatStateOf(1f) }
    var origin by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    // Where the K goes, fixed when it starts flying: Inicio's K, or none (it fades where it is).
    var landing by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var flying by remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(Unit) {
        StartIntroState.started = true
        if (StartIntroState.waitsForSystem) withTimeoutOrNull(400) { snapshotFlow { StartIntroState.systemSplashReady }.first { it } }
        withFrameMillis { }
        withFrameMillis { }
        StartIntroState.handOver()
        if (reduceMotion) {
            withTimeoutOrNull(2_500) { snapshotFlow { StartIntroState.ready }.first { it } }
            StartIntroState.finish()
            return@LaunchedEffect
        }
        val bouncy = ProtoSpring(260f, 0.55f, 0f, 1f)
        val mark = ProtoSpring(260f, 0.55f, 0f, 1f)
        val flySpring = ProtoSpring(380f, 0.8f, 0f, 1f)
        val fold = ProtoSpring(380f, 0.8f, 0f, 1f)
        val content = ProtoSpring(380f, 0.8f, 0f, 1f)
        var clock = 0f
        var last = withFrameMillis { it }
        // When to fly goes by the real time since it started, not by the animation's clock: that one
        // never moves more than 34 ms a frame, and with Inicio being built under it (frames of half
        // a second) 1 050 ms of it took seconds (Jorge's video of 4-nov: the cookie stood still about
        // five seconds, Galaxy's opening was on Inicio three seconds before).
        val t0 = last
        var flyAt = -1f
        var foldFrom = 1f
        StartIntroState.contentScale = 0.94f
        StartIntroState.moving = true
        while (true) {
            val now = withFrameMillis { it }
            val dt = minOf((now - last).toFloat(), 34f)
            last = now
            clock += dt
            tone = (clock / 320f).coerceIn(0f, 1f)
            rot += dt * 0.05f
            bouncy.step(dt); shapeScale = if (flyAt < 0f) bouncy.x else shapeScale
            if (clock >= 160f) { mark.step(dt); markIn = mark.x }
            val real = (now - t0).toFloat()
            // Jorge's list of 8-nov: the end no longer looks for Inicio's K (it took longer, and at
            // times stuck): as soon as the first screen is there (or 1.6 s at most), the cookie opens
            // out and fades and the K grows a little as it goes.
            val ready = StartIntroState.ready || real > 1_600f
            if (flyAt < 0f && real >= 900f && ready) {
                flyAt = clock; foldFrom = bouncy.x
                landing = null
                flying = true
            }
            if (flyAt >= 0f) {
                val since = clock - flyAt
                flySpring.step(dt); fly = flySpring.x
                fold.step(dt)
                val open = fold.x.coerceIn(0f, 1f)
                shapeScale = foldFrom * (1f + 2.2f * open)
                cookieAlpha = (1f - open * 1.5f).coerceIn(0f, 1f)
                rot += 1.2f * dt / 16.7f
                bg = 1f - ((since - 60f) / 380f).coerceIn(0f, 1f).let { CubicEase(it) }
                if (since >= 140f) { content.step(dt); StartIntroState.contentScale = 0.94f + 0.06f * content.x }
                if (since > 700f && flySpring.done && bg <= 0f) break
            }
        }
        StartIntroState.finish()
    }

    if (reduceMotion) return
    // The colour of Android's launch logo (the palette's since Jorge's list of 8-nov, see SplashTint).
    val androidK = StartIntroState.launchColour
    Canvas(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .clearAndSetSemantics { contentDescription = "Kalena" },
    ) {
        drawRect(lerp(SPLASH_BACKGROUND, scheme.surface, tone), alpha = bg)
        val c = center
        // The cookie.
        val r = 88.dp.toPx()
        if (shapeScale > 0.001f) rotate(rot, c) {
            scale(shapeScale, shapeScale, c) {
                val path = Path()
                for (i in 0..360 step 2) {
                    val t = i * PI.toFloat() / 180f
                    val rr = r * (0.86f + 0.14f * cos(9f * t))
                    val p = Offset(c.x + rr * cos(t), c.y + rr * sin(t))
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
                drawPath(path, scheme.primaryContainer, alpha = cookieAlpha)
            }
        }
        // The K (84 × 93 at its full size). Jorge's video of 4-nov: it used to vanish after Android's
        // launch logo and pop out of nothing; now it starts as that logo, where and as big as it
        // is (its K is 39 % of the launch icon high) and in its teal, and grows into the cookie.
        val w0 = 84.dp.toPx(); val h0 = 93.dp.toPx()
        val sysCentre = StartIntroState.systemIconCenter?.minus(origin) ?: c
        val sysScale = (StartIntroState.systemIconSize?.let { it * SYSTEM_K_OF_ICON / h0 } ?: 0.4f)
        val start = Offset(sysCentre.x + (c.x - sysCentre.x) * markIn, sysCentre.y + (c.y - sysCentre.y) * markIn)
        val pop = sysScale + (1f - sysScale) * markIn
        // To Inicio's K (it hands over to it), or, with another screen first, it fades where it is.
        val f = fly
        val land = landing?.translate(-origin)
        val at = if (land != null) Offset(start.x + (land.center.x - start.x) * f, start.y + (land.center.y - start.y) * f) else start
        val k = if (land != null) 1f + (land.height / h0 - 1f) * f else 1f + 0.35f * f.coerceIn(0f, 1f)
        val s = pop * k
        val toCookie = (markIn * 1.6f).coerceIn(0f, 1f)
        val tint = lerp(lerp(androidK, scheme.onPrimaryContainer, toCookie), scheme.primary, if (land != null) f.coerceIn(0f, 1f) else 0f)
        val alpha = if (land != null || !flying) 1f else (1f - f * 1.4f).coerceIn(0f, 1f)
        translate(at.x - w0 * s / 2f, at.y - h0 * s / 2f) {
            with(logo) { draw(androidx.compose.ui.geometry.Size(w0 * s, h0 * s), alpha = alpha, colorFilter = ColorFilter.tint(tint, BlendMode.SrcIn)) }
        }
    }
}

/** How high the K of Android's launch icon is, against the icon (its frame is half the icon; the K, 86 % of the frame). */
private const val SYSTEM_K_OF_ICON = 0.39f

/** Android's launch background (@color/kalena_background). */
private val SPLASH_BACKGROUND = androidx.compose.ui.graphics.Color(0xFF0B0B10)

/** The prototype's standard curve, cubic-bezier(.2, 0, 0, 1), sampled. */
private fun CubicEase(p: Float): Float = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f).transform(p)
