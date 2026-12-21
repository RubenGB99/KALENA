package com.rubengb.kalena.ui.material

import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import com.materialkolor.hct.Hct
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * An artist page's colours (3.6.85, Jorge, 14-dic, with Apple Music's artist pages): the page the
 * colour of the foot of the photo, so the photo runs into it with no edge, and the name and its
 * buttons one light colour of the photo.
 */
object ArtistTint {
    private const val GOOGLE_BLUE = 0xFF4285F4.toInt()
    private val known by lazy { LruCache<String, Long>(120) }   // lazy: the pure part runs in JVM tests

    /** Background and name colours (ARGB) of a picture's pixels ([w] × [h], row by row). */
    fun of(px: IntArray, w: Int, h: Int, dark: Boolean, picked: Int? = CoverScheme.seedOf(px)): Pair<Int, Int> {
        // The foot: its last 12 % of rows, opaque pixels only, averaged.
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        val from = (h * 0.88f).toInt().coerceIn(0, h - 1)
        for (y in from until h) for (x in 0 until w) {
            val c = px[y * w + x]
            if ((c ushr 24) > 250) { r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++ }
        }
        val avg = if (n == 0) 0xFF202020.toInt() else (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        val foot = Hct.fromInt(avg)
        // Dark enough (or light enough) for the page's text on it, its own hue and colour.
        val bg = Hct.from(foot.hue, foot.chroma.coerceAtMost(48.0), if (dark) foot.tone.coerceIn(12.0, 30.0) else foot.tone.coerceIn(85.0, 94.0))
        // The name: the picture's own colour (its seed) when it has one, else the foot's; light.
        // (Material's score gives Google's blue when a picture has no colour at all: a grey photo is grey.)
        // [picked]: the photo's own colour (3.6.90: the same as its scheme's, [toneOf]).
        val seed = picked?.takeIf { it != GOOGLE_BLUE }?.let { Hct.fromInt(it) }
        val src = if (seed != null && seed.chroma >= 12.0) seed else foot
        val name = Hct.from(src.hue, src.chroma.coerceAtMost(40.0), if (dark) 88.0 else 30.0)
        return bg.toInt() to name.toInt()
    }

    /**
     * The colours Apple Music picked for the picture on top (3.6.90, Rubén, 15-dic: «en Apple Music
     * lo pillan en color fijo de los vídeos en el perfil de artistas»): its background colour for the
     * page and the artist's key colour (their buttons') for the name, each kept to the same tones as
     * [of], so the text reads in both themes. [key] null: the background's own hue, light.
     */
    fun ofApple(bg: Int, key: Int?, dark: Boolean): Pair<Int, Int> {
        val b = Hct.fromInt(bg)
        val page = Hct.from(b.hue, b.chroma.coerceAtMost(48.0), if (dark) b.tone.coerceIn(12.0, 30.0) else b.tone.coerceIn(85.0, 94.0))
        val src = key?.let { Hct.fromInt(it) }?.takeIf { it.chroma >= 12.0 } ?: b
        val name = Hct.from(src.hue, src.chroma.coerceAtMost(40.0), if (dark) 88.0 else 30.0)
        return page.toInt() to name.toInt()
    }

    /** An Apple colour (`rrggbb`) as ARGB, or null. */
    fun appleColour(hex: String?): Int? = hex?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }

    fun knownFor(key: String): Pair<Int, Int>? = known.get(key)?.let { (it ushr 32).toInt() to it.toInt() }

    private val logoColours = LruCache<String, Int>(64)

    fun knownLogoColour(url: String): Int? = logoColours.get(url)

    /**
     * The colour of an artist's logo (Rubén, 15-dic: «los botones van del color del logo y ya»): the
     * average of its drawn pixels (the logo is a PNG on a clear background), white logo, white;
     * Troye Sivan's orange, orange; Taylor Swift's glitter, its silver.
     */
    suspend fun logoColour(context: android.content.Context, url: String): Int? {
        logoColours.get(url)?.let { return it }
        val colour = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context).data(url).size(240).allowHardware(false).build()
            val result = context.imageLoader.execute(request) as? SuccessResult ?: return@withContext null
            val bitmap = result.image.asDrawable(context.resources).toBitmap()
            withContext(Dispatchers.Default) { averageInk(bitmap) }
        } ?: return null
        logoColours.put(url, colour)
        return colour
    }

    /** The average colour of the clearly drawn pixels of [bitmap] (alpha over 60 %), or null. */
    internal fun averageInk(bitmap: android.graphics.Bitmap): Int? {
        val w = bitmap.width.coerceAtMost(240)
        val h = (w.toFloat() * bitmap.height / bitmap.width.coerceAtLeast(1)).toInt().coerceIn(1, 240)
        val small = if (bitmap.width == w && bitmap.height == h) bitmap else android.graphics.Bitmap.createScaledBitmap(bitmap, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        var r = 0.0; var g = 0.0; var b = 0.0; var n = 0.0
        for (c in px) {
            val a = (c ushr 24) and 0xFF
            if (a < 153) continue
            r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n += 1.0
        }
        if (n < 20) return null
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    suspend fun read(context: android.content.Context, ref: ArtworkRef, dark: Boolean, key: String): Pair<Int, Int>? {
        knownFor(key)?.let { return it }
        val out = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context).data(JellyfinUrls.image(ref.itemId, ref.tag, 96, ref.type)).allowHardware(false).build()
            val result = context.imageLoader.execute(request) as? SuccessResult ?: return@withContext null
            val bitmap = result.image.asDrawable(context.resources).toBitmap()
            withContext(Dispatchers.Default) {
                val w = 64
                val h = (64f * bitmap.height / bitmap.width.coerceAtLeast(1)).toInt().coerceIn(8, 256)
                val small = android.graphics.Bitmap.createScaledBitmap(bitmap, w, h, true)
                val px = IntArray(w * h)
                small.getPixels(px, 0, w, 0, 0, w, h)
                of(px, w, h, dark, com.rubengb.kalena.ui.theme.toneOf(bitmap))
            }
        } ?: return null
        known.put(key, (out.first.toLong() shl 32) or (out.second.toLong() and 0xFFFFFFFFL))
        return out
    }
}

/**
 * [content] in the artist's colours ([ArtistTint]), faded in when read after the page opened. With an
 * Apple picture on top ([apple]: the video's or the wide picture), the colours Apple picked for it
 * ([ArtistTint.ofApple], with the artist's [keyColour]), as Apple Music: they match what is seen.
 */
@Composable
fun ArtistColours(photo: ArtworkRef?, apple: com.rubengb.kalena.data.artwork.AppleArt? = null, keyColour: String? = null, logo: String? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = LocalMaterialDark.current
    val appleBg = ArtistTint.appleColour(apple?.bgColor)
    val fromApple = remember(appleBg, keyColour, dark) { appleBg?.let { ArtistTint.ofApple(it, ArtistTint.appleColour(keyColour), dark) } }
    val key = photo?.let { "${it.itemId}:${it.tag}:${it.type}:$dark" }
    var read by remember(key) { mutableStateOf(key?.let { ArtistTint.knownFor(it) }) }
    LaunchedEffect(key) {
        if (read == null && photo != null && key != null) read = runCatching { ArtistTint.read(context, photo, dark, key) }.getOrNull()
    }
    // First visit (nothing of Apple's in memory yet): a moment for Apple's answer before the photo's
    // colours, so the page does not fade twice in a second (review of 3.6.90).
    var waited by remember(key) { mutableStateOf(apple != null || keyColour != null || read != null) }
    LaunchedEffect(key) { if (!waited) { kotlinx.coroutines.delay(700); waited = true } }
    // The logo's colour (Rubén, 15-dic: «los botones van del color del logo y ya»), on every artist
    // with a logo, whatever picture is on top; the page keeps the colour of that picture. Apple's key
    // colour was close but not always it (Adele: a white logo, light-blue buttons). The last one read
    // stays while another address of the same logo is read (Jellyfin's, then Apple's).
    var logoInk by remember(photo?.itemId) { mutableStateOf(logo?.let { ArtistTint.knownLogoColour(it) }?.let(::Color)) }
    LaunchedEffect(logo) {
        if (logo == null) return@LaunchedEffect
        val c = ArtistTint.knownLogoColour(logo) ?: runCatching { ArtistTint.logoColour(context, logo) }.getOrNull()
        if (c != null) logoInk = Color(c)
    }
    // Page and buttons fade in together, once (review of 3.6.95): a moment for the logo too.
    var logoWaited by remember(key) { mutableStateOf(logoInk != null || (logo == null && (apple != null || keyColour != null))) }
    LaunchedEffect(key) { if (!logoWaited) { kotlinx.coroutines.delay(700); logoWaited = true } }
    val ready = logoWaited || logoInk != null
    val tint = (fromApple ?: read?.takeIf { waited })?.takeIf { ready }
    // Everything on the page of the page's colour (Rubén, 15-dic: «cada uno va por libre»; the song
    // that plays was lit in the app's fixed colour, mauve on Lola Indigo's grey): the rest of its
    // colours (the songs' blocks, the lit one, menus) made from it, fading in with it.
    val outer = MaterialTheme.colorScheme
    val pageSeed = tint?.first
    val own = remember(pageSeed, dark) { pageSeed?.let { CoverScheme.colorScheme(it, dark = dark, picture = true) } }
    // From the colours shown to the new ones, in 350 ms, as the background and the name (review of
    // 3.6.95: Jellyfin's photo's colours, then Apple's, changed at once).
    var shownFrom by remember { mutableStateOf<androidx.compose.material3.ColorScheme?>(null) }
    var shownTo by remember { mutableStateOf<androidx.compose.material3.ColorScheme?>(null) }
    val k = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(own) {
        if (own == null || own == shownTo) return@LaunchedEffect
        shownFrom = shownTo?.let { lerpScheme(shownFrom ?: outer, it, k.value) } ?: outer
        shownTo = own
        k.snapTo(0f)
        k.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.effects())
    }
    val base = shownTo?.let { to -> if (k.value >= 1f) to else lerpScheme(shownFrom ?: outer, to, k.value) } ?: outer
    val spec = tween<Color>(350)
    // 3.9.0 (Rubén, 21-dic: «me cansa tanto color por todos lados»): the page Kalena's calm grey, as
    // every page (the photo is the colour); its buttons still the logo's colour.
    val bg by animateColorAsState(base.surface, spec, label = "artistBg")
    val name by animateColorAsState(if (dark) Color.White else base.onSurface, spec, label = "artistName")
    // A logo too dark for the dark page (DJO's navy): a lighter tone of its own colour (Rubén, 15-dic:
    // «si el logo es demasiado oscuro busca un tono más claro»). Only a white logo on the light
    // theme's light page would leave an invisible button: then the name's.
    val ink = remember(logoInk, dark, logo) { logoInk?.takeIf { logo != null }?.let { if (dark) lighterIfDark(it) else it } }
    // No logo (or one that would melt into the page): white, as the name over the picture (Rubén,
    // 15-dic: «con el color del nombre si no hay logo, que es blanco»); the light page, the name's.
    val button by animateColorAsState(ink?.takeIf { tint != null && contrast(it, bg) >= 1.35f } ?: if (dark) Color.White else name, spec, label = "artistButton")
    val onButton = if (button.luminance() > 0.35f) Color(0xFF16161A) else Color.White
    val chip = name.copy(alpha = 0.18f).compositeOver(bg)
    // The logo's colour fills the buttons; text and icons only in it when they read (3:1), else the
    // name's light colour (a navy key colour on a dark page left the name unreadable).
    val onChip = if (contrast(button, chip) >= 3f) button else name
    // The song that plays, lit with the name's colour melted into the page (lighter on the dark
    // page, darker on the light one).
    val lit = name.copy(alpha = 0.36f).compositeOver(bg)
    val scheme = remember(base, bg, button, onButton, chip, onChip, lit, name) {
        base.copy(
            surface = bg, background = bg, surfaceDim = bg, surfaceContainerLowest = bg,
            primary = button, onPrimary = onButton,
            secondaryContainer = chip, onSecondaryContainer = onChip,
            primaryContainer = lit, onPrimaryContainer = name,
        )
    }
    // Where the lit song is read too (review of 3.6.95): the logo's colour only where it reads on both.
    val litUnder = lit.copy(alpha = 0.55f).compositeOver(bg)
    val text = if (contrast(button, bg) >= 4.5f && contrast(button, litUnder) >= 4.5f) button else name
    androidx.compose.runtime.CompositionLocalProvider(LocalArtistText provides text) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
    }
}

/** The artist page's text accent (name, the song that plays): Apple's colour only where it reads. */
val LocalArtistText = androidx.compose.runtime.staticCompositionLocalOf { Color.Unspecified }

/** WCAG contrast between two colours (1 to 21). */
private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

/** [c] at a tone of at least 62 (same hue and colour), so a dark logo's buttons read on a dark page. */
internal fun lighterIfDark(c: Color): Color {
    val h = Hct.fromInt(c.toArgb())
    return if (h.tone >= 62.0) c else Color(Hct.from(h.hue, h.chroma, 62.0).toInt())
}
