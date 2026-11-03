package com.rubengb.kalena.ui.material

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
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
import com.materialkolor.scheme.SchemeTonalSpot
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
    fun dynamicScheme(seed: Int?): DynamicScheme =
        if (seed == null) SchemeMonochrome(Hct.fromInt(0xFF808080.toInt()), isDark = true, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)
        else SchemeTonalSpot(Hct.fromInt(seed), isDark = true, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)

    /** The scheme as Compose's [ColorScheme], every role Material 3 components read. */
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
        )
    }

    private val seeds by lazy { LruCache<String, Int>(200) }   // lazy: the pure parts above run in JVM tests
    private const val NO_SEED = 0

    /** The seed of a cover (cached by its picture), read off the main thread; null if unreadable. */
    suspend fun seedOf(context: android.content.Context, ref: ArtworkRef): Int? {
        val key = "${ref.itemId}:${ref.tag}:${ref.type}"
        seeds.get(key)?.let { return it.takeIf { s -> s != NO_SEED } }
        val seed = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context)
                .data(JellyfinUrls.image(ref.itemId, ref.tag, 96, ref.type))
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request) as? SuccessResult ?: return@withContext null
            val bitmap = result.image.asDrawable(context.resources).toBitmap()
            withContext(Dispatchers.Default) { seedOf(bitmap) }
        }
        seeds.put(key, seed ?: NO_SEED)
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
fun rememberCoverColorScheme(ref: ArtworkRef?): ColorScheme {
    val context = LocalContext.current
    val key = ref?.let { "${it.itemId}:${it.tag}:${it.type}" }
    var target by remember { mutableStateOf(CoverScheme.colorScheme(null)) }
    LaunchedEffect(key) {
        val seed = ref?.let { CoverScheme.seedOf(context, it) }
        // A cover that cannot be read keeps the colours there are (no grey flash); nothing playing goes grey.
        if (seed != null || ref == null) target = CoverScheme.colorScheme(seed)
    }
    return animate(target)
}

private val colourSpring = spring<Color>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

@Composable
private fun animate(t: ColorScheme): ColorScheme {
    @Composable fun a(c: Color, label: String) = animateColorAsState(c, colourSpring, label = label).value
    return t.copy(
        primary = a(t.primary, "primary"), onPrimary = a(t.onPrimary, "onPrimary"),
        primaryContainer = a(t.primaryContainer, "primaryContainer"), onPrimaryContainer = a(t.onPrimaryContainer, "onPrimaryContainer"),
        inversePrimary = a(t.inversePrimary, "inversePrimary"),
        secondary = a(t.secondary, "secondary"), onSecondary = a(t.onSecondary, "onSecondary"),
        secondaryContainer = a(t.secondaryContainer, "secondaryContainer"), onSecondaryContainer = a(t.onSecondaryContainer, "onSecondaryContainer"),
        tertiary = a(t.tertiary, "tertiary"), onTertiary = a(t.onTertiary, "onTertiary"),
        tertiaryContainer = a(t.tertiaryContainer, "tertiaryContainer"), onTertiaryContainer = a(t.onTertiaryContainer, "onTertiaryContainer"),
        background = a(t.background, "background"), onBackground = a(t.onBackground, "onBackground"),
        surface = a(t.surface, "surface"), onSurface = a(t.onSurface, "onSurface"),
        surfaceVariant = a(t.surfaceVariant, "surfaceVariant"), onSurfaceVariant = a(t.onSurfaceVariant, "onSurfaceVariant"),
        outline = a(t.outline, "outline"), outlineVariant = a(t.outlineVariant, "outlineVariant"),
        surfaceBright = a(t.surfaceBright, "surfaceBright"), surfaceDim = a(t.surfaceDim, "surfaceDim"),
        surfaceContainerLowest = a(t.surfaceContainerLowest, "scLowest"), surfaceContainerLow = a(t.surfaceContainerLow, "scLow"),
        surfaceContainer = a(t.surfaceContainer, "sc"), surfaceContainerHigh = a(t.surfaceContainerHigh, "scHigh"),
        surfaceContainerHighest = a(t.surfaceContainerHighest, "scHighest"),
    )
}
