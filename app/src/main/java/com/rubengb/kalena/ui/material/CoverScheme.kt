package com.rubengb.kalena.ui.material

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import kotlin.math.roundToInt
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeVibrant
import com.materialkolor.score.Score
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Style Material (3.0.0): the whole app takes its colours from the cover that plays, as Material 3
 * does from the wallpaper. The same steps as the prototype Rubén approved (2-nov), so the colours
 * are the ones he saw: the cover at 64 × 64, its opaque pixels quantised (Celebi, 128 colours),
 * the best seed by Material's score, and a dark «tonal spot» scheme from it (spec 2021, the one
 * the prototype's Material Color Utilities 0.3.0 has). With nothing playing, a grey scheme.
 */
object CoverScheme {
    /** The seed colour (ARGB) of a cover's pixels (ARGB too), or null when it has none to give. */
    fun seedOf(pixels: IntArray): Int? {
        val opaque = pixels.filter { (it ushr 24) > 250 }.toIntArray()
        if (opaque.isEmpty()) return null
        return Score.score(QuantizerCelebi.quantize(opaque, 128)).firstOrNull()
    }

    /** [seedOf] for a picture: read at 64 × 64, as in the prototype. */
    fun seedOf(bitmap: Bitmap): Int? {
        val small = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        val px = IntArray(64 * 64)
        small.getPixels(px, 0, 64, 0, 0, 64, 64)
        if (small !== bitmap) small.recycle()
        return seedOf(px)
    }

    /** Material's dark scheme for [seed]; null (nothing playing) gives the neutral grey one. */
    fun dynamicScheme(seed: Int?, vivid: Boolean = true, dark: Boolean = true, picture: Boolean = false): DynamicScheme =
        if (seed == null) SchemeMonochrome(Hct.fromInt(0xFF808080.toInt()), isDark = dark, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)
        // The new Material (Rubén, 16-nov: «con más color»): «vibrant», the cover's colour at its
        // fullest in the accents and a tint of it in every surface (the prototype's «tonal spot»
        // kept them almost grey).
        // 3.3.0 (Jorge, 18-nov): the light theme too, the same scheme in its light tones.
        // 3.6.90 (Rubén, 15-dic: «los colores me resultan muy aleatorios y sin sentido»): a picture's
        // colours ([picture]: a cover, a photo) with «content», the scheme that keeps the picture's own
        // colour and adds none it does not have («vibrant» turned its hue for the other accents:
        // Parachutes' yellow globe gave a pink app). A palette chosen in Ajustes stays «vibrant».
        else if (vivid && picture) com.materialkolor.scheme.SchemeContent(Hct.fromInt(seed), isDark = dark, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)
        else if (vivid) SchemeVibrant(Hct.fromInt(seed), isDark = dark, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)
        // The watch and the widget: as they were (not part of the new Material).
        else com.materialkolor.scheme.SchemeTonalSpot(Hct.fromInt(seed), isDark = true, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)

    /** The scheme as Compose's [ColorScheme], every role Material 3 components read. */
    fun colorScheme(seed: Int?, vivid: Boolean = true, dark: Boolean = true, picture: Boolean = false): ColorScheme =
        calm(coverColorScheme(seed, vivid, dark, picture), dark)

    /**
     * Kalena's calm colours (3.9.0, Rubén, 21-dic: «me cansa tanto color por todos lados»): the
     * surfaces, cards and lines are neutral greys, so the covers are the colour; only what is chosen
     * or pressed (the primary and third colours: Reproducir, play, the bar) keeps the cover's (or the
     * palette's) touch; what is chosen (a tab, a switch on) is marked with the primary container
     * ([chosen]: review of 21-dic, grey on grey did not show). Text that must read on the greys reads at
     * 4.5 : 1 (outline is the third text colour).
     */
    fun calm(m: ColorScheme, dark: Boolean): ColorScheme {
        fun c(v: Long) = Color(v)
        return (if (!dark) m.copy(
            background = c(0xFFF7F7F7), surface = c(0xFFF7F7F7), surfaceDim = c(0xFFE3E3E3), surfaceBright = c(0xFFF7F7F7),
            surfaceContainerLowest = c(0xFFFFFFFF), surfaceContainerLow = c(0xFFF1F1F1), surfaceContainer = c(0xFFECECEC),
            surfaceContainerHigh = c(0xFFE6E6E6), surfaceContainerHighest = c(0xFFE0E0E0), surfaceVariant = c(0xFFE4E4E4),
            onSurface = c(0xFF141414), onSurfaceVariant = c(0xFF5E5E5E), outline = c(0xFF6E6E6E), outlineVariant = c(0xFFD5D5D5),
            onBackground = c(0xFF141414), inverseSurface = c(0xFF2A2A2A), inverseOnSurface = c(0xFFF0F0F0),
            secondary = c(0xFF505050), onSecondary = c(0xFFFFFFFF), secondaryContainer = c(0xFFDCDCDC), onSecondaryContainer = c(0xFF1A1A1A),
        ) else m.copy(
            background = c(0xFF0E0E0E), surface = c(0xFF0E0E0E), surfaceDim = c(0xFF0E0E0E), surfaceBright = c(0xFF2A2A2A),
            surfaceContainerLowest = c(0xFF090909), surfaceContainerLow = c(0xFF141414), surfaceContainer = c(0xFF191919),
            surfaceContainerHigh = c(0xFF202020), surfaceContainerHighest = c(0xFF282828), surfaceVariant = c(0xFF232323),
            onSurface = c(0xFFF0F0F0), onSurfaceVariant = c(0xFFAEAEAE), outline = c(0xFF8A8A8A), outlineVariant = c(0xFF2C2C2C),
            onBackground = c(0xFFF0F0F0), inverseSurface = c(0xFFE6E6E6), inverseOnSurface = c(0xFF1A1A1A),
            secondary = c(0xFFBDBDBD), onSecondary = c(0xFF1A1A1A), secondaryContainer = c(0xFF2C2C2C), onSecondaryContainer = c(0xFFEDEDED),
        )).copy(surfaceTint = c(if (dark) 0xFF0E0E0E else 0xFFF7F7F7))
    }

    private fun coverColorScheme(seed: Int?, vivid: Boolean, dark: Boolean, picture: Boolean): ColorScheme {
        val s = dynamicScheme(seed, vivid, dark, picture)
        fun c(argb: Int) = Color(argb)
        val base = darkColorScheme(
            primary = c(s.primary), onPrimary = c(s.onPrimary),
            primaryContainer = c(s.primaryContainer), onPrimaryContainer = c(s.onPrimaryContainer),
            inversePrimary = c(s.inversePrimary),
            secondary = c(s.secondary), onSecondary = c(s.onSecondary),
            secondaryContainer = c(s.secondaryContainer), onSecondaryContainer = c(s.onSecondaryContainer),
            // A picture's: no third colour of its own («content» takes a neighbouring hue for it, the
            // lime of Parachutes' orange): the secondary's, the picture's hue (3.6.90).
            tertiary = c(if (picture) s.secondary else s.tertiary), onTertiary = c(if (picture) s.onSecondary else s.onTertiary),
            tertiaryContainer = c(if (picture) s.secondaryContainer else s.tertiaryContainer), onTertiaryContainer = c(if (picture) s.onSecondaryContainer else s.onTertiaryContainer),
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
        )
        return if (dark) base else androidx.compose.material3.lightColorScheme().copy(
            primary = base.primary, onPrimary = base.onPrimary, primaryContainer = base.primaryContainer, onPrimaryContainer = base.onPrimaryContainer,
            inversePrimary = base.inversePrimary, secondary = base.secondary, onSecondary = base.onSecondary,
            secondaryContainer = base.secondaryContainer, onSecondaryContainer = base.onSecondaryContainer,
            tertiary = base.tertiary, onTertiary = base.onTertiary, tertiaryContainer = base.tertiaryContainer, onTertiaryContainer = base.onTertiaryContainer,
            background = base.background, onBackground = base.onBackground, surface = base.surface, onSurface = base.onSurface,
            surfaceVariant = base.surfaceVariant, onSurfaceVariant = base.onSurfaceVariant, surfaceTint = base.surfaceTint,
            inverseSurface = base.inverseSurface, inverseOnSurface = base.inverseOnSurface,
            error = base.error, onError = base.onError, errorContainer = base.errorContainer, onErrorContainer = base.onErrorContainer,
            outline = base.outline, outlineVariant = base.outlineVariant, scrim = base.scrim,
            surfaceBright = base.surfaceBright, surfaceDim = base.surfaceDim,
            surfaceContainerLowest = base.surfaceContainerLowest, surfaceContainerLow = base.surfaceContainerLow,
            surfaceContainer = base.surfaceContainer, surfaceContainerHigh = base.surfaceContainerHigh, surfaceContainerHighest = base.surfaceContainerHighest,
        )
    }

    private val seeds by lazy { LruCache<String, Int>(200) }   // lazy: the pure parts above run in JVM tests
    private const val NO_SEED = 0

    /** The seed of a cover (cached by its picture), read off the main thread; null if unreadable. */
    /** The seed already known for [ref], without waiting (null: not known, or none). */
    fun knownSeed(ref: ArtworkRef): Int? = seeds.get("${ref.itemId}:${ref.tag}:${ref.type}")?.takeIf { it != NO_SEED }

    suspend fun seedOf(context: android.content.Context, ref: ArtworkRef): Int? {
        val key = "${ref.itemId}:${ref.tag}:${ref.type}"
        seeds.get(key)?.let { return it.takeIf { s -> s != NO_SEED } }
        // Not read (the connection): not kept as «no colour», so it is asked for again (3.15.5).
        var read = false
        val seed = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context)
                .data(JellyfinUrls.image(ref.itemId, ref.tag, 96, ref.type))
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request) as? SuccessResult ?: return@withContext null
            read = true
            val bitmap = result.image.asDrawable(context.resources).toBitmap()
            // The picture's own colour, the same its card and its page take (3.6.90: one colour per
            // picture; Material's score took another, Ed Sheeran's blue cover gave an orange app).
            withContext(Dispatchers.Default) { com.rubengb.kalena.ui.theme.toneOf(bitmap) }
        }
        if (read) seeds.put(key, seed ?: NO_SEED)
        return seed
    }
}

/**
 * The colour scheme of what plays, changing with it. The new song's colours are looked up first
 * and only then do all the roles move to them together (a spring of ≈ 500 ms, no bounce): the
 * screen never passes through a default colour between two songs, and a lookup that is overtaken
 * by a newer song is dropped (the effect restarts with the new key).
 */
@Composable
fun rememberCoverColorScheme(ref: ArtworkRef?, fixed: ColorScheme? = null, dark: Boolean = true, idle: ColorScheme? = null): ColorScheme {
    val context = LocalContext.current
    // A palette chosen in Ajustes → Diseño ([fixed]) takes the cover's place, with the same fade.
    val key = (if (fixed != null) "fixed:${fixed.primary}:${fixed.tertiary}" else ref?.let { "${it.itemId}:${it.tag}:${it.type}" } ?: idle?.let { "idle:${it.primary}:${it.surface}" }) to dark
    val idleNow by androidx.compose.runtime.rememberUpdatedState(idle)
    val fixedNow by androidx.compose.runtime.rememberUpdatedState(fixed)
    // Smoothness (Jorge, 3-nov: every animation stalled 100–140 ms in Material, not in Galaxy).
    // The scheme is what the whole app reads (MaterialTheme's colours are a static local: a new
    // scheme recomposes every screen). So it is a new object only while the colours move — the
    // same one otherwise, whatever else changes around it — and while they move it changes in
    // 12 steps, not on every frame.
    // Nothing playing ([idle], the bottom of the app since 3.6.95): the screens' colours, so the
    // first song fades into its own from them, not from grey.
    var from by remember { mutableStateOf(idle ?: CoverScheme.colorScheme(null, dark = dark)) }
    var target by remember { mutableStateOf(from) }
    val fraction = remember { Animatable(1f) }
    LaunchedEffect(key) {
        val chosen = fixedNow
        var seed = if (chosen != null) null else ref?.let { CoverScheme.seedOf(context, it) }
        // A cover that cannot be read at first keeps the colours there are (no grey flash) while it is asked
        // for again; if it still cannot, grey: never another song's colour, now that the player's whole
        // ground is in it (3.15.5). Nothing playing goes grey.
        var unread = false
        if (chosen == null && ref != null && seed == null) {
            kotlinx.coroutines.delay(1_500)
            seed = CoverScheme.seedOf(context, ref)
            unread = seed == null
        }
        val rest = if (ref == null) idleNow else null
        if (chosen != null || seed != null || rest != null || ref == null || unread || target.surface.luminance() > 0.5f == dark) {
            val next = chosen ?: rest ?: CoverScheme.colorScheme(seed, dark = dark, picture = true)
            from = lerpScheme(from, target, fraction.value)
            target = next
            fraction.snapTo(0f)
            fraction.animateTo(1f, colourSpring)
        }
        if (unread && ref != null) for (wait in listOf(5_000L, 15_000L, 60_000L)) {
            kotlinx.coroutines.delay(wait)
            val late = CoverScheme.seedOf(context, ref) ?: continue
            from = target
            target = CoverScheme.colorScheme(late, dark = dark, picture = true)
            fraction.snapTo(0f)
            fraction.animateTo(1f, colourSpring)
            break
        }
    }
    val step = (fraction.value * STEPS).roundToInt()
    return remember(from, target, step) { if (step >= STEPS) target else lerpScheme(from, target, step / STEPS.toFloat()) }
}

private const val STEPS = 12

private val colourSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

/** [a] on the way to [b], every role Kalena reads ([b]'s for the rest). */
internal fun lerpScheme(a: ColorScheme, b: ColorScheme, f: Float): ColorScheme {
    if (f >= 1f) return b
    if (f <= 0f) return a
    fun l(x: Color, y: Color) = androidx.compose.ui.graphics.lerp(x, y, f)
    return b.copy(
        primary = l(a.primary, b.primary), onPrimary = l(a.onPrimary, b.onPrimary),
        primaryContainer = l(a.primaryContainer, b.primaryContainer), onPrimaryContainer = l(a.onPrimaryContainer, b.onPrimaryContainer),
        inversePrimary = l(a.inversePrimary, b.inversePrimary),
        secondary = l(a.secondary, b.secondary), onSecondary = l(a.onSecondary, b.onSecondary),
        secondaryContainer = l(a.secondaryContainer, b.secondaryContainer), onSecondaryContainer = l(a.onSecondaryContainer, b.onSecondaryContainer),
        tertiary = l(a.tertiary, b.tertiary), onTertiary = l(a.onTertiary, b.onTertiary),
        tertiaryContainer = l(a.tertiaryContainer, b.tertiaryContainer), onTertiaryContainer = l(a.onTertiaryContainer, b.onTertiaryContainer),
        background = l(a.background, b.background), onBackground = l(a.onBackground, b.onBackground),
        surface = l(a.surface, b.surface), onSurface = l(a.onSurface, b.onSurface),
        surfaceVariant = l(a.surfaceVariant, b.surfaceVariant), onSurfaceVariant = l(a.onSurfaceVariant, b.onSurfaceVariant),
        outline = l(a.outline, b.outline), outlineVariant = l(a.outlineVariant, b.outlineVariant),
        surfaceBright = l(a.surfaceBright, b.surfaceBright), surfaceDim = l(a.surfaceDim, b.surfaceDim),
        surfaceContainerLowest = l(a.surfaceContainerLowest, b.surfaceContainerLowest), surfaceContainerLow = l(a.surfaceContainerLow, b.surfaceContainerLow),
        surfaceContainer = l(a.surfaceContainer, b.surfaceContainer), surfaceContainerHigh = l(a.surfaceContainerHigh, b.surfaceContainerHigh),
        surfaceContainerHighest = l(a.surfaceContainerHighest, b.surfaceContainerHighest),
    )
}


/** Style Material in its dark theme (3.3.0: Ajustes → Tema; the light one otherwise). */
val LocalMaterialDark = androidx.compose.runtime.staticCompositionLocalOf { true }

/**
 * The scheme of what plays: the player's ([WithoutBlack]) and, since
 * 3.6.95, the bottom bar's and the mini-player's ([PlayingColours]); nothing playing, the screens'.
 * Since 3.6.90 the screens keep a fixed colour: a dynamic local, so a new song recomposes only
 * these, not every screen.
 */
/**
 * What marks a chosen thing (a tab, a switch on): in Material since 3.9.0 the primary container (the
 * cover's touch on Kalena's greys, review of 21-dic); elsewhere the secondary container, as before.
 */
val ColorScheme.chosen: Color
    @Composable get() = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) primaryContainer else secondaryContainer
val ColorScheme.onChosen: Color
    @Composable get() = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) onPrimaryContainer else onSecondaryContainer

val LocalSchemeBeforeBlack = androidx.compose.runtime.compositionLocalOf<ColorScheme?> { null }

/**
 * [content] in the colours of what plays: the player keeps its own (Rubén, 15-dic: the rest of the
 * app a fixed colour, the player the cover's). The names say «Black» from «Negro (AMOLED)», gone in 3.8.17.
 */
@Composable
fun WithoutBlack(content: @Composable () -> Unit) {
    val before = LocalSchemeBeforeBlack.current
    if (before == null) { content(); return }
    val colors = com.rubengb.kalena.ui.theme.Sonora.colors.copy(background = before.surface, backgroundElevated = before.surfaceContainer)
    androidx.compose.material3.MaterialTheme(
        colorScheme = before,
        typography = androidx.compose.material3.MaterialTheme.typography,
        shapes = androidx.compose.material3.MaterialTheme.shapes,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.rubengb.kalena.ui.theme.LocalSonoraColors provides colors,
            content = content,
        )
    }
}


/**
 * The bottom of the app (the bar and the mini-player) in the colours of the song that plays (Rubén,
 * 15-dic: «el minireproductor va del color de la canción que suena» — «y la barra de abajo también»):
 * the same as the player they open into. Nothing playing, the screens' (fixed) ones.
 */
@Composable
fun PlayingColours(content: @Composable () -> Unit) {
    // Nothing playing, that scheme is the screens' own (SonoraRoot's `idle`): it fades both ways.
    val song = LocalSchemeBeforeBlack.current ?: run { content(); return }
    androidx.compose.material3.MaterialTheme(
        colorScheme = song,
        typography = androidx.compose.material3.MaterialTheme.typography,
        shapes = androidx.compose.material3.MaterialTheme.shapes,
        content = content,
    )
}

/** Pages take their own cover's colours (always in Material since 3.6.90; before, only with «Según la portada»). */
val LocalCoverFollows = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * An album's, playlist's or artist's page in its own cover's colours, its buttons and accents
 * included (Jorge, 18-nov, «¿y esta fiesta de colores?»: Berlín's page was green-blue from its
 * cover, its buttons purple from the song playing, the player red-brown; he chose «cada cosa, su
 * portada»: the page all in its own, the player in what plays). Always in Material since 3.6.90.
 */
@Composable
fun MaterialPageTheme(cover: ArtworkRef?, /** A page with a picture of its own («Favoritas»): its colour. */ seed: Int? = null, content: @Composable () -> Unit) {
    if (!LocalCoverFollows.current) { content(); return }
    val context = LocalContext.current
    val outer = androidx.compose.material3.MaterialTheme.colorScheme
    // Its colours from the first frame when known (they usually are: covers' colours are read
    // ahead); else the app's, live, until they are, then 12 steps (as the app's own scheme): never
    // a frame in other colours, nor a page recomposed on every frame (review of 3.2.6).
    // No cover yet (a page still loading): the app's, through the same MaterialTheme below, so the
    // page is not built anew when its cover arrives (review of 3.6.90).
    val dark = LocalMaterialDark.current
    val id = cover?.itemId; val tag = cover?.tag
    val known = remember(id, tag, dark, seed) { (seed ?: cover?.let { CoverScheme.knownSeed(it) })?.let { CoverScheme.colorScheme(it, dark = dark, picture = true) } }
    var own by remember(id, tag, dark) { mutableStateOf(known) }
    var from by remember(id, tag, dark) { mutableStateOf<androidx.compose.material3.ColorScheme?>(null) }
    var step by remember(id, tag, dark) { androidx.compose.runtime.mutableIntStateOf(PAGE_STEPS) }
    LaunchedEffect(id, tag, dark) {
        if (own != null || cover == null) return@LaunchedEffect
        val seed = CoverScheme.seedOf(context, cover) ?: return@LaunchedEffect
        from = outer
        own = CoverScheme.colorScheme(seed, dark = dark, picture = true)
        step = 0
        while (step < PAGE_STEPS) { kotlinx.coroutines.delay(25); step++ }
    }
    val target = own
    val scheme = when {
        target == null -> outer
        step >= PAGE_STEPS || from == null -> target
        else -> lerpScheme(from!!, target, step.toFloat() / PAGE_STEPS)
    }
    androidx.compose.material3.MaterialTheme(
        // (Beside Biblioteca's list, the page keeps the panel's own ground.)
        colorScheme = if (LocalLibraryPane.current) scheme.copy(surface = outer.surface) else scheme,
        typography = androidx.compose.material3.MaterialTheme.typography,
        shapes = androidx.compose.material3.MaterialTheme.shapes,
        content = content,
    )
}

private const val PAGE_STEPS = 12
