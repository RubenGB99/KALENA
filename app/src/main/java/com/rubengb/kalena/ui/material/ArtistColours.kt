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
 * buttons one light colour of the photo. The same with «Negro (AMOLED)» (Rubén's choice).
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
fun ArtistColours(photo: ArtworkRef?, apple: com.rubengb.kalena.data.artwork.AppleArt? = null, keyColour: String? = null, content: @Composable () -> Unit) {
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
    val tint = fromApple ?: read?.takeIf { waited }
    val base = MaterialTheme.colorScheme
    val spec = tween<Color>(350)
    val bg by animateColorAsState(tint?.let { Color(it.first) } ?: base.surface, spec, label = "artistBg")
    val name by animateColorAsState(tint?.let { Color(it.second) } ?: if (dark) Color.White else base.onSurface, spec, label = "artistName")
    // Buttons in the artist's key colour exactly as Apple Music (Rubén, 15-dic, «igual que Apple»:
    // Troye Sivan's orange, DJO's dark blue — their logo's), the play's icon dark or white, whichever
    // reads on it; only if the button would melt into the page (white on a light page), the name's.
    // Every artist Apple knows (Rubén, 15-dic: «los cambios son para todos los artistas»): their key
    // colour is their logo's, whatever picture is on top; the page keeps the colour of that picture.
    val keyCol = remember(keyColour) { ArtistTint.appleColour(keyColour)?.let(::Color) }
    val button by animateColorAsState(keyCol?.takeIf { contrast(it, bg) >= 1.35f } ?: name, spec, label = "artistButton")
    val onButton = if (button.luminance() > 0.35f) Color(0xFF16161A) else Color.White
    val chip = name.copy(alpha = 0.18f).compositeOver(bg)
    // Apple's colour fills the buttons; text and icons only in it when they read (3:1), else the
    // name's light colour (a navy key colour on a dark page left the name unreadable).
    val onChip = if (contrast(button, chip) >= 3f) button else name
    val scheme = base.copy(
        surface = bg, background = bg, surfaceDim = bg, surfaceContainerLowest = bg,
        primary = button, onPrimary = onButton,
        secondaryContainer = chip, onSecondaryContainer = onChip,
    )
    val text = if (contrast(button, bg) >= 4.5f) button else name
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
