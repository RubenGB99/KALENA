package com.rubengb.kalena.ui.artist

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.rubengb.kalena.data.artwork.ArtistLook
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.BackArrowIcon
import com.rubengb.kalena.ui.components.pressScale
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.theme.glass

/**
 * The top of an artist's page as Apple Music shows it (2.17.0, Rubén): the artist's picture across
 * the whole width, fading into the page's colour (the artist's), with the artist's logo over it
 * at the bottom (its name when there is no logo), what the page holds and the buttons. Apple
 * Music's picture and logo when it has them ([look]); Jellyfin's otherwise.
 */
@Composable
fun ArtistHero(
    artist: Artist,
    look: ArtistLook?,
    page: Color,
    meta: String?,
    onBack: (() -> Unit)?,
    topActions: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val wide = LocalLayoutClass.current != LayoutClass.COMPACT
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (wide) Modifier.aspectRatio(WIDE_HERO_RATIO).heightIn(max = 560.dp) else Modifier.aspectRatio(1f / HERO_TALL).heightIn(max = 720.dp))
                // Its own layer, so the fade's colour blending mixes with the picture only.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            HeroPhoto(artist, look, wide, page)
            // The picture fades into the page: a little shade at the top for the buttons, and the
            // artist's colour at the bottom, where the logo and the page begin.
            androidx.compose.foundation.layout.Spacer(Modifier.fillMaxSize().drawBehind { drawHeroFade(page) })
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.pressScale(backSource, pressedScale = 0.92f).glass(CircleShape, strength = 0.8f),
                    interactionSource = backSource,
                ) { BackArrowIcon(backSource, tint = Color.White) }
            }
            Spacer(Modifier.weight(1f))
            topActions()
        }
        // The logo and, right under it, shuffle, play and the heart (as Apple Music, 13-oct). Low in
        // the photo, just over the buttons and with nothing between them, so it sits under the
        // artist's face instead of over it (Rubén: the logo over faces looked ugly). The album
        // count is no longer shown here (Apple Music has nothing there either).
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ArtistName(artist, look)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp), content = actions)
        }
    }
}

/**
 * The artist's picture in the header. Móvil: cropped to fill, as Apple Music. Tablet: a wide
 * picture (Apple's, or Jellyfin's backdrop) is cropped to the band keeping the top; a picture not
 * much wider than tall (most artists' photos in Jellyfin are square) is shown whole instead, at
 * the band's height, over a blurred copy of itself filling the sides, so heads are neither huge
 * nor cut (Rubén, 13-oct).
 */
@Composable
private fun HeroPhoto(artist: Artist, look: ArtistLook?, wide: Boolean, page: Color) {
    val context = LocalContext.current
    val apple = if (wide) look?.wide ?: look?.header else look?.header ?: look?.wide
    val ref = if (wide) artist.backdrop ?: artist.artwork else artist.artwork ?: artist.backdrop
    // Width / height of the picture; until it loads, what its kind usually is.
    val expected = if ((apple != null && apple == look?.wide) || (apple == null && ref == artist.backdrop)) WIDE_PICTURE else 1f
    var shape by remember(apple, ref) { mutableStateOf(expected) }
    val read: (android.graphics.drawable.Drawable) -> Unit = { d ->
        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) shape = d.intrinsicWidth.toFloat() / d.intrinsicHeight
    }
    val picture: @Composable (Modifier, Alignment, Boolean) -> Unit = { modifier, alignment, small ->
        if (apple != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(apple.url(if (small) 64 else if (wide) 2000 else 1200)).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = alignment,
                onSuccess = { if (!small) read(it.result.drawable) },
                modifier = modifier.background(page),
            )
        } else {
            Artwork(
                ref = ref,
                contentDescription = null,
                modifier = modifier,
                size = if (small) ArtSize.SMALL else ArtSize.XL,
                shape = RectangleShape,
                placeholderIcon = Icons.Rounded.Person,
                monogram = artist.name.takeUnless { small },
                transparentPlaceholder = small,
                alignment = alignment,
                onPicture = if (small) null else read,
            )
        }
    }
    val source: Any? = apple?.url(EDGE_SOURCE_PX)
        ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { java.io.File(it) }
        ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, EDGE_SOURCE_PX, it.type) }
    if (!wide) {
        // Móvil: a picture taller than the photo's space fills it (cropped at the sides only a
        // little). One as wide as tall or wider (most artists' photos) is shown whole across the
        // width at the top, not zoomed in, and below it, column by column, the colour of its own
        // bottom edge, into which it melts (Rubén, 13-oct: every artist's photo whole and natural).
        if (shape <= 1f / HERO_TALL + 0.02f) {
            picture(Modifier.fillMaxSize(), Alignment.Center, false)
            return
        }
        Box(Modifier.fillMaxSize().background(page)) {
            EdgeBelow(source, shape, Modifier.fillMaxSize())
            picture(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .aspectRatio(shape)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(*edgeFadeStops(bottomOnly = true)), blendMode = BlendMode.DstIn)
                    },
                Alignment.Center,
                false,
            )
        }
        return
    }
    if (shape >= WIDE_FIT_BELOW) {
        picture(Modifier.fillMaxSize(), androidx.compose.ui.BiasAlignment(0f, WIDE_KEEP_TOP), false)
        return
    }
    Box(Modifier.fillMaxSize().background(page)) {
        // The sides: row by row, the colour of the picture's own outer edge, so its border melts
        // into exactly its own colour and nothing shows where it ends (Rubén, 13-oct: a blurred
        // copy, or the edge stretched, still showed the cut).
        EdgeSides(source, shape.coerceAtLeast(0.5f), Modifier.fillMaxSize())
        // The whole picture, its left, right and bottom edges melting into its edge colours. A little shorter
        // than the band and at its top, so the face stays above the logo and buttons (centred,
        // as on the phone).
        picture(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxHeight(WHOLE_SHARE)
                .aspectRatio(shape.coerceAtLeast(0.5f))
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.horizontalGradient(*edgeFadeStops(bottomOnly = false)),
                        blendMode = BlendMode.DstIn,
                    )
                    drawRect(Brush.verticalGradient(*edgeFadeStops(bottomOnly = true)), blendMode = BlendMode.DstIn)
                },
            Alignment.Center,
            false,
        )
    }
}

/**
 * Tablet, a whole picture ([shape]: its width / height, drawn centred at the top and
 * [WHOLE_SHARE] of the height): left and right of it, each row in the colour of that row of the
 * picture's outer edge, out to the screen's edges; and below it, across the whole width, the
 * colours of its bottom edge (and of the sides' last rows), softened widely so nothing under it
 * shows an edge, down to the bottom.
 */
@Composable
private fun EdgeSides(source: Any?, shape: Float, modifier: Modifier) {
    val edges = rememberEdgePixels(source) { pixels, w, h -> edgeColours(pixels, w, h) } ?: return
    androidx.compose.foundation.layout.Spacer(
        modifier.drawWithCache {
            val h = size.height * WHOLE_SHARE
            val w = h * shape
            val x0 = (size.width - w) / 2f
            val x1 = x0 + w
            // Under the picture's own faded borders too, so nothing shows through there.
            val overlap = w * EDGE_FADE
            val rows = edges.left.size
            val step = h / rows
            val below = belowRow(edges, x0, w, size.width, BELOW_SEGMENTS)
            val belowTop = h - h * EDGE_FADE
            val segment = size.width / below.size
            onDrawBehind {
                for (i in 0 until rows) {
                    val top = i * step
                    // A hair taller than the row, so no line shows between rows.
                    drawRect(edges.left[i], topLeft = Offset(0f, top), size = Size(x0 + overlap, step + 1f))
                    drawRect(edges.right[i], topLeft = Offset(x1 - overlap, top), size = Size(size.width - x1 + overlap, step + 1f))
                }
                for (i in below.indices) {
                    drawRect(below[i], topLeft = Offset(i * segment, belowTop), size = Size(segment + 1f, size.height - belowTop))
                }
            }
        },
    )
}

/**
 * The colours under a whole picture on the tablet, in [segments] across [width]: the picture's
 * bottom edge under it ([x0], [w] wide) and the sides' last rows either side, each averaged with
 * its surroundings (a bell [BELOW_SOFTEN] of the width wide) so the part under the picture has no edges.
 */
internal fun belowRow(edges: EdgeColours, x0: Float, w: Float, width: Float, segments: Int): List<Color> {
    fun base(x: Float): Color = when {
        x < x0 -> edges.left.last()
        x > x0 + w -> edges.right.last()
        else -> edges.bottom[((x - x0) / w * edges.bottom.size).toInt().coerceIn(0, edges.bottom.size - 1)]
    }
    val samples = segments * 4
    val raw = List(samples) { i -> base((i + 0.5f) * width / samples) }
    val sigma = BELOW_SOFTEN * samples
    val reach = (sigma * 3).toInt()
    return List(segments) { k ->
        val centre = k * 4 + 2
        var r = 0f
        var g = 0f
        var b = 0f
        var total = 0f
        for (j in (centre - reach)..(centre + reach)) {
            val c = raw[j.coerceIn(0, samples - 1)]
            val weight = kotlin.math.exp(-0.5f * ((j - centre) / sigma).let { it * it })
            r += c.red * weight
            g += c.green * weight
            b += c.blue * weight
            total += weight
        }
        Color(r / total, g / total, b / total)
    }
}

/**
 * Móvil, a whole picture ([shape]: its width / height, across the width at the top): below it,
 * each column in the colour of that column of the picture's bottom edge, down to the bottom.
 */
@Composable
private fun EdgeBelow(source: Any?, shape: Float, modifier: Modifier) {
    val colours = rememberEdgePixels(source) { pixels, w, h -> bottomColours(pixels, w, h) } ?: return
    androidx.compose.foundation.Canvas(modifier) {
        val h = size.width / shape
        val top = h - h * EDGE_FADE
        val step = size.width / colours.size
        for (i in colours.indices) {
            drawRect(colours[i], topLeft = Offset(i * step, top), size = Size(step + 1f, size.height - top))
        }
    }
}

/** The picture at [source], read small, turned into [read] (off the main thread); null until then. */
@Composable
private fun <T> rememberEdgePixels(source: Any?, read: (IntArray, Int, Int) -> T): T? {
    val context = LocalContext.current
    val value by androidx.compose.runtime.produceState<T?>(null, source) {
        if (source == null) return@produceState
        val request = ImageRequest.Builder(context).data(source).size(EDGE_SOURCE_PX).allowHardware(false).build()
        val result = coil.Coil.imageLoader(context).execute(request) as? coil.request.SuccessResult
        val bitmap = (result?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            read(pixels, bitmap.width, bitmap.height)
        }
    }
    return value
}

/** Per row of a picture, the colour of its left and right outer edge; per column, of its bottom edge. */
internal class EdgeColours(val left: List<Color>, val right: List<Color>, val bottom: List<Color>)

/**
 * The colour of a picture's outermost [EDGE_COLUMN] on each side ([pixels]: ARGB, row after row),
 * row by row, each the average of the rows around it (up to [EDGE_SMOOTH] above and below) so
 * details at the edge do not streak.
 */
internal fun edgeColours(pixels: IntArray, width: Int, height: Int): EdgeColours {
    val band = (width * EDGE_COLUMN).toInt().coerceAtLeast(1)
    fun side(from: Int) = smoothed(List(height) { y -> average(pixels, width, from until from + band, y..y) })
    return EdgeColours(side(0), side(width - band), bottomColours(pixels, width, height))
}

/**
 * The colour of a picture's bottom [EDGE_COLUMN] of rows, column by column, each the average of
 * the columns around it (up to [EDGE_SMOOTH] each side).
 */
internal fun bottomColours(pixels: IntArray, width: Int, height: Int): List<Color> {
    val band = (height * EDGE_COLUMN).toInt().coerceAtLeast(1)
    return smoothed(List(width) { x -> average(pixels, width, x..x, height - band until height) })
}

/** Average red, green and blue (0–255) of [pixels] (ARGB, row after row) in [xs] × [ys]. */
private fun average(pixels: IntArray, width: Int, xs: IntRange, ys: IntRange): FloatArray {
    var r = 0f
    var g = 0f
    var b = 0f
    var n = 0
    for (y in ys) for (x in xs) {
        val p = pixels[y * width + x]
        r += (p shr 16) and 0xFF
        g += (p shr 8) and 0xFF
        b += p and 0xFF
        n++
    }
    return floatArrayOf(r / n, g / n, b / n)
}

/** Each of [raw] averaged with up to [EDGE_SMOOTH] neighbours either side, as colours. */
private fun smoothed(raw: List<FloatArray>): List<Color> = List(raw.size) { i ->
    val from = (i - EDGE_SMOOTH).coerceAtLeast(0)
    val to = (i + EDGE_SMOOTH).coerceAtMost(raw.size - 1)
    val n = (to - from + 1).toFloat()
    var r = 0f
    var g = 0f
    var b = 0f
    for (k in from..to) {
        r += raw[k][0]
        g += raw[k][1]
        b += raw[k][2]
    }
    Color(r / n / 255f, g / n / 255f, b / n / 255f)
}

/**
 * A whole picture's borders fading in quickly (ease-out) over [EDGE_FADE] of its size: both ends
 * (the tablet's left and right), or only the end ([bottomOnly], the phone's bottom).
 */
private fun edgeFadeStops(bottomOnly: Boolean): Array<Pair<Float, Color>> {
    val steps = 6
    val inside = List(steps + 1) { i ->
        val t = i / steps.toFloat()
        // 1 - (1 - t)²: most of the picture shows soon after the very edge.
        t * EDGE_FADE to Color.Black.copy(alpha = 1f - (1f - t) * (1f - t))
    }
    val end = inside.reversed().map { (x, c) -> 1f - x to c }
    return (if (bottomOnly) listOf(0f to Color.Black) + end else inside + end).toTypedArray()
}

/**
 * Over the picture: a little shade at the top for the buttons, clear down past the middle, and then
 * a natural fall into the page (Rubén, 13-oct: «que el corte hacia abajo se vea natural»). First the
 * picture keeps its own colours but goes down to the page's brightness, like a shadow (a light
 * blue photo becomes a deep blue, not grey); only near the end does it take the page's colour.
 * Fading straight into the page's colour crossed greys and showed a band. Where the phone cannot
 * blend by brightness (before Android 10), the page colour along a smooth curve.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeroFade(page: Color) {
    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.22f to Color.Black.copy(alpha = 0f)))
    if (BlendMode.Luminosity.isSupported()) {
        drawRect(Brush.verticalGradient(*smoothFrom(SHADOW_FROM, page)), blendMode = BlendMode.Luminosity)
        drawRect(Brush.verticalGradient(*smoothFrom(TINT_FROM, page)))
    } else {
        drawRect(Brush.verticalGradient(*smoothFrom(FADE_FROM, page)))
    }
}

/** [colour] coming in from [from] (0 the top, 1 the bottom) to full at the bottom, along a smoothstep. */
private fun smoothFrom(from: Float, colour: Color): Array<Pair<Float, Color>> =
    (listOf(0f to colour.copy(alpha = 0f)) + List(FADE_STEPS + 1) { i ->
        val t = i / FADE_STEPS.toFloat()
        from + (1f - from) * t to colour.copy(alpha = t * t * (3f - 2f * t))
    }).toTypedArray()

/** The artist's logo (Apple Music's, else Jellyfin's) or, without one, its name. */
@Composable
private fun ArtistName(artist: Artist, look: ArtistLook?) {
    val context = LocalContext.current
    val logo: String? = artistLogoUrl(artist, look)
    var failed by remember(logo) { mutableStateOf(false) }
    if (logo != null && !failed) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(logo).crossfade(true).build(),
            contentDescription = artist.name,
            contentScale = ContentScale.Fit,
            alignment = Alignment.Center,
            onError = { failed = true },
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .widthIn(max = 420.dp)
                .height(72.dp)
                .semantics { heading(); contentDescription = artist.name },
        )
    } else {
        Text(
            artist.name,
            style = com.rubengb.kalena.ui.theme.nameStyle(MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Bold,
                shadow = Shadow(Color.Black.copy(alpha = 0.35f), blurRadius = 16f),
            )),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** The artist's logo: Apple Music's, else Jellyfin's; null when there is none. */
fun artistLogoUrl(artist: Artist, look: ArtistLook?): String? =
    look?.logo?.url(1200, png = true) ?: artist.logo?.let { JellyfinUrls.image(it.itemId, it.tag, 1200, it.type) }

/**
 * The colour of the artist's logo (Rubén, 13-oct: the play button in it): the average of its
 * visible pixels, read from a small copy. Null while it loads or when there is no logo.
 */
@Composable
fun rememberLogoColor(url: String?): Color? {
    val context = LocalContext.current
    var color by remember(url) { mutableStateOf<Color?>(null) }
    androidx.compose.runtime.LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(url).size(96).allowHardware(false).build()
        val bitmap = (coil.Coil.imageLoader(context).execute(request) as? coil.request.SuccessResult)
            ?.drawable?.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap } ?: return@LaunchedEffect
        color = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { logoColor(bitmap) }
    }
    return color
}

/** Average colour of the visible pixels of [bitmap] (a logo on a transparent background). */
internal fun logoColor(bitmap: android.graphics.Bitmap): Color? {
    var r = 0.0
    var g = 0.0
    var b = 0.0
    var weight = 0.0
    for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2) {
        val p = bitmap.getPixel(x, y)
        val a = (p ushr 24) / 255.0
        if (a < 0.5) continue
        r += ((p shr 16) and 0xFF) * a
        g += ((p shr 8) and 0xFF) * a
        b += (p and 0xFF) * a
        weight += a
    }
    if (weight < 20) return null
    return Color((r / weight / 255).toFloat(), (g / weight / 255).toFloat(), (b / weight / 255).toFloat())
}

/** A round glass button beside play under the artist's logo (shuffle, the heart). */
@Composable
fun HeroRoundButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .pressScale(source)
            .glass(CircleShape, strength = 0.8f)
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The big play button under the artist's logo: white with a black triangle, as Apple Music's. */
@Composable
fun HeroPlayButton(color: Color = Color.White, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier
            .size(72.dp)
            .pressScale(source)
            .clip(CircleShape)
            .background(color)
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Reproducir", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // Black on a light colour, white on a dark one.
        val light = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue > 0.45f
        Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = if (light) Color.Black else Color.White, modifier = Modifier.size(44.dp))
    }
}

/**
 * The page's colour from Apple Music's colour for the artist or album ([hex], `rrggbb`), kept
 * dark so white text reads on it (Kalena is dark): same hue, softened, at a deep brightness.
 */
fun pageTone(hex: String?, fallback: Color): Color {
    val rgb = hex?.toLongOrNull(16) ?: return pageTone(fallback)
    return pageTone(Color((0xFF000000 or rgb).toInt()))
}

/** [color] as a page colour: same hue, softened, dark enough for white text. */
fun pageTone(color: Color): Color {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val delta = max - minOf(r, g, b)
    val hue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturation = if (max == 0f) 0f else delta / max
    // As Apple Music's pages (2.17.3): a colour you can see (a mauve, a petrol blue…), not near-black.
    return Color.hsv(hue, (saturation * 0.9f).coerceAtMost(0.55f), 0.32f)
}

/** Apple Music's colour for the buttons ([hex]), when bright enough to show on the page; else null. */
fun keyTone(hex: String?): Color? {
    val rgb = hex?.toLongOrNull(16) ?: return null
    val c = Color((0xFF000000 or rgb).toInt())
    val luminance = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    return c.takeIf { luminance > 0.35f }
}

/** Tablet: the photo's band, twice as wide as tall (16:7 before cut too much of it). */
private const val WIDE_HERO_RATIO = 2f

/** Tablet: pictures narrower than this (width / height) are shown whole, not cropped to the band. */
private const val WIDE_FIT_BELOW = 1.5f

/** What a wide picture (Apple's, Jellyfin's backdrop) usually is, until it loads. */
private const val WIDE_PICTURE = 16f / 9f

/** A whole picture: the share of its size melting into its edge colours at each faded border. */
private const val EDGE_FADE = 0.08f

/** Tablet, a whole picture: its height, as a share of the band's (the rest is for the logo). */
private const val WHOLE_SHARE = 0.82f

/** A whole picture: the size it is read at for its edge colours. */
private const val EDGE_SOURCE_PX = 200

/** A whole picture: the share of it, at each faded border, whose colour carries on past it. */
private const val EDGE_COLUMN = 0.03f

/** A whole picture: neighbouring rows (or columns) averaged into each edge colour (of 200). */
private const val EDGE_SMOOTH = 10

/** Where the page's colour starts coming in over the picture, from the top (0) to the bottom (1), when it cannot blend by brightness. */
private const val FADE_FROM = 0.5f

/** Where the picture starts going down to the page's brightness, keeping its colours. */
private const val SHADOW_FROM = 0.4f

/** Where the page's own colour starts coming in, after the picture is already at its brightness. */
private const val TINT_FROM = 0.75f

/** Tablet, a whole picture: pieces the colour under it is drawn in, across the width. */
private const val BELOW_SEGMENTS = 96

/** Tablet, a whole picture: how widely the colour under it is softened (a share of the width). */
private const val BELOW_SOFTEN = 0.06f

/** Stops of the smooth curve into the page's colour. */
private const val FADE_STEPS = 10

/** Tablet: where the crop stays, from -1 (the very top) to 1 (the bottom): mostly the top, for faces. */
private const val WIDE_KEEP_TOP = -0.6f

/** Móvil: the artist's photo is this many times as tall as wide (Apple Music: about 1.24). */
private const val HERO_TALL = 1.24f

/**
 * The newest of the artist under the buttons, as Apple Music shows its latest release (Rubén's
 * capture of 13-oct). Tablet: the song added last on the left and the album added last on the
 * right, two equal cards side by side (Rubén, 13-oct; just one when there is one). Móvil: only the
 * song's card, as before (Rubén: the album's card only on the tablet).
 */
@Composable
fun LatestCards(
    song: com.rubengb.kalena.domain.model.Song?,
    songAdded: String?,
    album: com.rubengb.kalena.domain.model.Album?,
    onOpenSong: () -> Unit,
    onPlaySong: () -> Unit,
    onOpenAlbum: () -> Unit,
    onPlayAlbum: () -> Unit,
) {
    val wide = LocalLayoutClass.current != LayoutClass.COMPACT
    val songCard: (@Composable (Modifier) -> Unit)? = song?.let { s ->
        { m ->
            LatestCard(
                artwork = s.artwork,
                added = songAdded,
                title = s.title,
                subtitle = s.album?.takeIf { it.isNotBlank() },
                playLabel = "Reproducir ${s.title}",
                onOpen = onOpenSong,
                onPlay = onPlaySong,
                modifier = m,
            )
        }
    }
    val albumCard: (@Composable (Modifier) -> Unit)? = album?.takeIf { wide }?.let { a ->
        { m ->
            LatestCard(
                artwork = a.artwork,
                added = a.dateAdded,
                title = a.title,
                subtitle = listOfNotNull("Álbum", a.year?.toString()).joinToString(" · "),
                playLabel = "Reproducir ${a.title}",
                onOpen = onOpenAlbum,
                onPlay = onPlayAlbum,
                modifier = m,
            )
        }
    }
    val cards = listOfNotNull(songCard, albumCard)
    if (cards.isEmpty()) return
    if (wide) {
        // The same margin on both sides and between them: symmetric across the screen.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) { cards.forEach { it(Modifier.weight(1f).fillMaxHeight()) } }
    } else {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { cards.forEach { it(Modifier.fillMaxWidth()) } }
    }
}

/** One of [LatestCards]: a rounded glassy card with the cover, the day it was added, the title (two
 * lines at most) and a line under it, and a small round play where Apple has its «+». */
@Composable
private fun LatestCard(
    artwork: com.rubengb.kalena.domain.model.ArtworkRef?,
    added: String?,
    title: String,
    subtitle: String?,
    playLabel: String,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Row(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(role = Role.Button, onClickLabel = "Abrir", onClick = onOpen)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            artwork,
            contentDescription = null,
            modifier = Modifier.size(88.dp),
            size = ArtSize.MEDIUM,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            addedLabel(added)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f), maxLines = 1)
            }
            Text(
                title,
                style = com.rubengb.kalena.ui.theme.nameStyle(MaterialTheme.typography.titleMedium),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Box(
            Modifier
                .size(36.dp)
                .pressScale(source)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = playLabel, onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/** «7 de ago. de 2026» from Jellyfin's ISO date (as Apple Music writes it); null if unreadable. */
internal fun addedLabel(iso: String?): String? = runCatching {
    val day = java.time.LocalDate.parse(iso!!.take(10))
    "${day.dayOfMonth} de ${SHORT_MONTHS[day.monthValue - 1]} de ${day.year}"
}.getOrNull()

/** Spanish short months as Apple Music writes them (the same on every phone, whatever its language data). */
private val SHORT_MONTHS = listOf("ene.", "feb.", "mar.", "abr.", "may.", "jun.", "jul.", "ago.", "sept.", "oct.", "nov.", "dic.")
