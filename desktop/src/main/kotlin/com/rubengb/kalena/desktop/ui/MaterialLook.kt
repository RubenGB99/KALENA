package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.score.Score
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Images
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Style Material on Windows (Jorge, 12-nov: «el estilo inmersivo pasa a ser Material y adaptar el
 * lenguaje gráfico a tal estilo»): the phone's Material, the same steps and measures — the whole
 * window takes its colours from the cover that plays (Material 3's dynamic colour), Bricolage
 * Grotesque, Expressive's corners, the button group of the player and the wavy seek bar.
 */

// ------------------------------------------------------------------------------ Colours

/** The phone's [CoverScheme]: the same seed and scheme, so a cover gives the same colours. */
object CoverScheme {
    /** The seed (ARGB) of a cover's pixels (ARGB too), or null when it has none to give. */
    fun seedOf(pixels: IntArray): Int? {
        val opaque = pixels.filter { (it ushr 24) > 250 }.toIntArray()
        if (opaque.isEmpty()) return null
        return Score.score(QuantizerCelebi.quantize(opaque, 128)).firstOrNull()
    }

    /** Material's dark scheme for [seed]; null (nothing playing) gives the neutral grey one. */
    private fun dynamicScheme(seed: Int?): DynamicScheme =
        if (seed == null) SchemeMonochrome(Hct.fromInt(0xFF808080.toInt()), isDark = true, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)
        else SchemeTonalSpot(Hct.fromInt(seed), isDark = true, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)

    fun colorScheme(seed: Int?): ColorScheme {
        val s = dynamicScheme(seed)
        fun c(argb: Int) = Color(argb)
        return darkColorScheme(
            primary = c(s.primary), onPrimary = c(s.onPrimary),
            primaryContainer = c(s.primaryContainer), onPrimaryContainer = c(s.onPrimaryContainer),
            inversePrimary = c(s.inversePrimary),
            secondary = c(s.secondary), onSecondary = c(s.onSecondary),
            secondaryContainer = c(s.secondaryContainer), onSecondaryContainer = c(s.onSecondaryContainer),
            tertiary = c(s.tertiary), onTertiary = c(s.onTertiary),
            tertiaryContainer = c(s.tertiaryContainer), onTertiaryContainer = c(s.onTertiaryContainer),
            background = c(s.background), onBackground = c(s.onBackground),
            surface = c(s.surface), onSurface = c(s.onSurface),
            surfaceVariant = c(s.surfaceVariant), onSurfaceVariant = c(s.onSurfaceVariant),
            surfaceTint = c(s.surfaceTint),
            inverseSurface = c(s.inverseSurface), inverseOnSurface = c(s.inverseOnSurface),
            error = c(s.error), onError = c(s.onError),
            errorContainer = c(s.errorContainer), onErrorContainer = c(s.onErrorContainer),
            outline = c(s.outline), outlineVariant = c(s.outlineVariant), scrim = c(s.scrim),
            surfaceBright = c(s.surfaceBright), surfaceDim = c(s.surfaceDim),
            surfaceContainerLowest = c(s.surfaceContainerLowest), surfaceContainerLow = c(s.surfaceContainerLow),
            surfaceContainer = c(s.surfaceContainer), surfaceContainerHigh = c(s.surfaceContainerHigh),
            surfaceContainerHighest = c(s.surfaceContainerHighest),
        ).let(::calm).let { if (seed != null) it else it.copy(primary = Color(0xFFEDEDED), onPrimary = Color(0xFF141414), primaryContainer = Color(0xFF3A3A3A), onPrimaryContainer = Color(0xFFF1F1F1)) }
    }

    /** The phone's calm colours (3.9.0, Rubén: «me cansa tanto color por todos lados»): greys; only the accents are the cover's. */
    private fun calm(s: ColorScheme) = s.copy(
        background = Color(0xFF0E0E0E), surface = Color(0xFF0E0E0E), surfaceDim = Color(0xFF0E0E0E), surfaceBright = Color(0xFF2A2A2A), surfaceTint = Color(0xFF0E0E0E),
        surfaceContainerLowest = Color(0xFF090909), surfaceContainerLow = Color(0xFF141414), surfaceContainer = Color(0xFF191919),
        surfaceContainerHigh = Color(0xFF202020), surfaceContainerHighest = Color(0xFF282828), surfaceVariant = Color(0xFF232323),
        secondaryContainer = Color(0xFF2C2C2C), onSecondaryContainer = Color(0xFFF1F1F1),
        onBackground = Color(0xFFF1F1F1), onSurface = Color(0xFFF1F1F1), onSurfaceVariant = Color(0xFFA9A9A9), outline = Color(0xFF6E6E6E), outlineVariant = Color(0xFF2C2C2C),
    )

    private val seeds = HashMap<String, Int>()
    private const val NO_SEED = 0

    /** The seed of a cover (read at 64 × 64, as on the phone; cached), null if it cannot be read. */
    suspend fun seedOf(images: Images, art: Art): Int? {
        val key = "${art.itemId}:${art.tag}"
        synchronized(seeds) { seeds[key] }?.let { return it.takeIf { s -> s != NO_SEED } }
        val image = images.load(art, 64) ?: return null
        val seed = withContext(Dispatchers.Default) {
            val px = IntArray(image.width * image.height)
            image.readPixels(px)
            seedOf(px)
        }
        synchronized(seeds) { seeds[key] = seed ?: NO_SEED }
        return seed
    }
}

/**
 * The colours of what plays, changing with it as on the phone: the new cover's colours are looked
 * up first and only then do all the roles move to them together (≈ 500 ms, no bounce, in 12 steps).
 */
@Composable
fun rememberCoverScheme(images: Images?, art: Art?): ColorScheme {
    var from by remember { mutableStateOf(CoverScheme.colorScheme(null)) }
    var target by remember { mutableStateOf(from) }
    val fraction = remember { Animatable(1f) }
    LaunchedEffect(art?.itemId, art?.tag) {
        val seed = if (images != null && art != null) CoverScheme.seedOf(images, art) else null
        // A cover that cannot be read keeps the colours there are; nothing playing goes grey.
        if (seed != null || art == null) {
            from = lerpScheme(from, target, fraction.value)
            target = CoverScheme.colorScheme(seed)
            fraction.snapTo(0f)
            fraction.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
        }
    }
    val step = (fraction.value * STEPS).roundToInt()
    return remember(from, target, step) { if (step >= STEPS) target else lerpScheme(from, target, step / STEPS.toFloat()) }
}

private const val STEPS = 12

private fun lerpScheme(a: ColorScheme, b: ColorScheme, f: Float): ColorScheme {
    if (f >= 1f) return b
    if (f <= 0f) return a
    fun l(x: Color, y: Color) = androidx.compose.ui.graphics.lerp(x, y, f)
    return b.copy(
        primary = l(a.primary, b.primary), onPrimary = l(a.onPrimary, b.onPrimary),
        primaryContainer = l(a.primaryContainer, b.primaryContainer), onPrimaryContainer = l(a.onPrimaryContainer, b.onPrimaryContainer),
        secondary = l(a.secondary, b.secondary), onSecondary = l(a.onSecondary, b.onSecondary),
        secondaryContainer = l(a.secondaryContainer, b.secondaryContainer), onSecondaryContainer = l(a.onSecondaryContainer, b.onSecondaryContainer),
        tertiary = l(a.tertiary, b.tertiary), onTertiary = l(a.onTertiary, b.onTertiary),
        tertiaryContainer = l(a.tertiaryContainer, b.tertiaryContainer), onTertiaryContainer = l(a.onTertiaryContainer, b.onTertiaryContainer),
        background = l(a.background, b.background), onBackground = l(a.onBackground, b.onBackground),
        surface = l(a.surface, b.surface), onSurface = l(a.onSurface, b.onSurface),
        surfaceVariant = l(a.surfaceVariant, b.surfaceVariant), onSurfaceVariant = l(a.onSurfaceVariant, b.onSurfaceVariant),
        inverseSurface = l(a.inverseSurface, b.inverseSurface), inverseOnSurface = l(a.inverseOnSurface, b.inverseOnSurface),
        outline = l(a.outline, b.outline), outlineVariant = l(a.outlineVariant, b.outlineVariant),
        surfaceBright = l(a.surfaceBright, b.surfaceBright), surfaceDim = l(a.surfaceDim, b.surfaceDim),
        surfaceContainerLowest = l(a.surfaceContainerLowest, b.surfaceContainerLowest), surfaceContainerLow = l(a.surfaceContainerLow, b.surfaceContainerLow),
        surfaceContainer = l(a.surfaceContainer, b.surfaceContainer), surfaceContainerHigh = l(a.surfaceContainerHigh, b.surfaceContainerHigh),
        surfaceContainerHighest = l(a.surfaceContainerHighest, b.surfaceContainerHighest),
    )
}

// ------------------------------------------------------------------------- Type and shapes

/** Kalena's own typeface in Material since 3.9.0 (Rubén, 21-dic), each weight its own file, as on the phone. */
val Bricolage = FontFamily(
    Font("kalena/bricolage_grotesque_regular.ttf", FontWeight.Normal),
    Font("kalena/bricolage_grotesque_medium.ttf", FontWeight.Medium),
    Font("kalena/bricolage_grotesque_semibold.ttf", FontWeight.SemiBold),
    Font("kalena/bricolage_grotesque_bold.ttf", FontWeight.Bold),
    Font("kalena/bricolage_grotesque_extrabold.ttf", FontWeight.ExtraBold),
)

/** The phone's Material sizes and weights, role by role. */
val MaterialTypography = Typography(
    displaySmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(500), fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(500), fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(400), fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(500), fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(500), fontSize = 11.sp, lineHeight = 16.sp),
)

/** Material 3 Expressive's corner scale (cards 16–28, sheets 28). */
val MaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

// ------------------------------------------------------------------------------ Controls

/**
 * The player's button group, the phone's: previous and next 76 wide in secondary-container,
 * play / pause 132 wide in primary, 96 high and 8 apart, round. Under the pointer or pressed, one
 * widens 16 and its neighbours give way 8 (a spring), and its corners go to 20. [scale] scales it all.
 */
@Composable
fun MaterialButtonGroup(
    scheme: ColorScheme,
    playing: Boolean,
    hasMedia: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    var active by remember { mutableIntStateOf(-1) }
    Row(modifier.height(96.dp * scale), horizontalArrangement = Arrangement.spacedBy(8.dp * scale, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        GroupButton(0, active, { active = it }, Icons.Rounded.SkipPrevious, "Anterior", 76f, 32.dp, scale, scheme.secondaryContainer, scheme.onSecondaryContainer, true, onPrevious)
        GroupButton(1, active, { active = it }, if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (playing) "Pausa" else "Reproducir", 132f, 40.dp, scale, scheme.primary, scheme.onPrimary, hasMedia, onPlayPause)
        GroupButton(2, active, { active = it }, Icons.Rounded.SkipNext, "Siguiente", 76f, 32.dp, scale, scheme.secondaryContainer, scheme.onSecondaryContainer, true, onNext)
    }
}

@Composable
private fun GroupButton(
    index: Int, active: Int, setActive: (Int) -> Unit, icon: ImageVector, label: String, baseWidth: Float, iconSize: Dp, scale: Float,
    container: Color, content: Color, enabled: Boolean, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    val me = enabled && (pressed || hovered)
    LaunchedEffect(me) { if (me) setActive(index) else if (active == index) setActive(-1) }
    val target = when {
        active < 0 -> baseWidth
        active == index -> baseWidth + 16f
        else -> baseWidth - 8f
    }
    val width by animateFloatAsState(target, spring(dampingRatio = 0.6f, stiffness = 800f))
    val corner by animateDpAsState(if (pressed && enabled) 20.dp else 48.dp, tween(200))
    Box(
        Modifier.width(width.dp * scale).height(96.dp * scale).clip(RoundedCornerShape(corner * scale))
            .background(if (enabled) container else container.copy(alpha = 0.38f))
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) content else content.copy(alpha = 0.38f), modifier = Modifier.size(iconSize * scale))
    }
}

/** A 48 round icon of the player; «on»: on-primary-container on a primary-container circle that grows in. */
@Composable
fun MaterialExtraButton(scheme: ColorScheme, icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit, size: Dp = 48.dp) {
    val circle by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 500f))
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (hovered) scheme.onSurface.copy(alpha = 0.08f) else Color.Transparent)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (circle > 0.01f) Box(Modifier.size(size).scale(circle).clip(CircleShape).background(scheme.primaryContainer))
        Icon(icon, null, tint = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant, modifier = Modifier.size(size * 0.5f))
    }
}

// ------------------------------------------------------------------------------ Seek bar

private const val WAVE_STROKE_DP = 4f
private const val WAVE_HEIGHT_DP = 3f
private const val WAVE_LENGTH_DP = 40f
private const val WAVE_GAP_DP = 6f
private const val WAVE_THUMB_W_DP = 4f
private const val WAVE_THUMB_H_DP = 24f
private const val WAVE_STOP_DP = 4f

/**
 * The phone's Material seek bar (Material 3's wavy progress): the played part waves in primary
 * ([amplitude] 0 flat … 1; [phase] in waves), a gap of 6 each side of the 4 × 24 thumb, the rest a
 * flat line in secondary-container ending in Material's stop dot.
 */
fun DrawScope.drawSeekWave(fraction: Float, amplitude: Float, phase: Float, played: Color, rest: Color) {
    val stroke = WAVE_STROKE_DP.dp.toPx()
    val half = stroke / 2f
    val mid = size.height / 2f
    val thumbW = WAVE_THUMB_W_DP.dp.toPx()
    val gap = WAVE_GAP_DP.dp.toPx()
    val x = (half + (size.width - 2f * half) * fraction.coerceIn(0f, 1f)).coerceIn(thumbW / 2f, size.width - thumbW / 2f)
    val restFrom = x + thumbW / 2f + gap + half
    val restTo = size.width - half
    if (restFrom < restTo) drawLine(rest, Offset(restFrom, mid), Offset(restTo, mid), strokeWidth = stroke, cap = StrokeCap.Round)
    val stop = WAVE_STOP_DP.dp.toPx()
    if (restTo - restFrom > stop) drawCircle(played, radius = stop / 2f, center = Offset(size.width - half, mid))
    val playedTo = x - thumbW / 2f - gap - half
    if (playedTo > half) {
        val a = WAVE_HEIGHT_DP.dp.toPx() * amplitude
        if (a < 0.1f) {
            drawLine(played, Offset(half, mid), Offset(playedTo, mid), strokeWidth = stroke, cap = StrokeCap.Round)
        } else {
            val length = WAVE_LENGTH_DP.dp.toPx()
            fun y(px: Float): Float {
                val ramp = ((px - half) / (length / 2f)).coerceIn(0f, 1f)
                return mid + a * ramp * sin((2.0 * PI * (px / length - phase)).toFloat())
            }
            fun slope(px: Float): Float { val e = 0.5f; return (y(px + e) - y(px - e)) / (2f * e) }
            val path = Path()
            path.moveTo(half, y(half))
            val step = length / 8f
            var x0 = half
            while (x0 < playedTo) {
                val x1 = min(x0 + step, playedTo)
                val h = (x1 - x0) / 3f
                val y0 = y(x0); val y1 = y(x1)
                path.cubicTo(x0 + h, y0 + h * slope(x0), x1 - h, y1 - h * slope(x1), x1, y1)
                x0 = x1
            }
            drawPath(path, played, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    val thumbH = WAVE_THUMB_H_DP.dp.toPx()
    drawRoundRect(played, topLeft = Offset(x - thumbW / 2f, mid - thumbH / 2f), size = Size(thumbW, thumbH), cornerRadius = CornerRadius(thumbW / 2f))
}
