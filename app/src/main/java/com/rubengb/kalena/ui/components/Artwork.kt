package com.rubengb.kalena.ui.components

import com.rubengb.kalena.ui.navigation.artSpot

import android.os.Build
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.first
import coil3.decode.BitmapFactoryDecoder
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.Sonora
import java.io.File

/**
 * The original file of [ref] when the picture uploaded to Jellyfin is animated and covers may move
 * («Portadas animadas» on, no «Reducir movimiento», Android 9+); null otherwise or until known.
 */
@Composable
fun rememberAnimatedCoverUrl(ref: ArtworkRef?): String? {
    if (ref == null || Sonora.visual.reduceMotion || !Sonora.visual.animatedCovers || Build.VERSION.SDK_INT < 28) return null
    val covers = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.animatedCovers
    // Starts from what is already known, so a cover seen before never flickers through «still».
    return androidx.compose.runtime.produceState(covers.knownAnimatedUrl(ref), ref) { value = covers.animatedUrl(ref) }.value
}

/** Requested sizes are bucketed so the same image is cached once per bucket. */
enum class ArtSize(val px: Int) { SMALL(160), MEDIUM(400), LARGE(800), XL(1200) }

@Composable
fun Artwork(
    ref: ArtworkRef?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: ArtSize = ArtSize.MEDIUM,
    shape: Shape = KalenaShapes.art,
    localPath: String? = null,
    placeholderIcon: ImageVector = Icons.Rounded.MusicNote,
    /** No background or icon while loading (for an image layered over another one). */
    transparentPlaceholder: Boolean = false,
    /** Kalena's mark (logo, and name when it fits) over playlist covers. */
    mark: CoverMark? = null,
    /**
     * Artists: the name whose initials stand in for a missing photo. Server "no photo" pictures
     * (a figure on a transparent background) are treated as missing too.
     */
    monogram: String? = null,
    /**
     * The player's cover, the album's header and the albums grid: if the picture uploaded to
     * Jellyfin is animated, it moves. Never with «Reducir movimiento», nor for pictures kept on
     * the device.
     */
    animate: Boolean = false,
    /** An animated cover stands still for now (e.g. while its grid is being scrolled). */
    paused: Boolean = false,
    /** Receives the moving picture once it plays (the full-screen cover reads its frames). */
    onAnimated: ((android.graphics.drawable.Drawable) -> Unit)? = null,
    /** Which part stays when the picture is cropped to fill (the centre by default). */
    alignment: Alignment = Alignment.Center,
    /** Receives the picture once loaded (the artist's header reads its shape). */
    onPicture: ((android.graphics.drawable.Drawable) -> Unit)? = null,
    /**
     * The placeholder icon goes once the picture is there (radio logos are often transparent:
     * the icon showed through them, Rubén 3-nov).
     */
    iconBehind: Boolean = true,
    /**
     * The album, artist or playlist this picture stands for, when it has no picture at all (an
     * album with no cover, «GTAVI The Album»): its page still opens out of it and goes back into
     * it (Jorge, 17-nov: that pill's page faded in and out over Inicio).
     */
    spotId: String? = null,
) {
    // A station's logo never keeps the icon behind it, wherever it is drawn (Jorge, 3-nov: in
    // Galaxy's Radio, its player and the strip of stations the radio icon showed through them;
    // Material's Radio already asked for it).
    @Suppress("NAME_SHADOWING")
    val iconBehind = iconBehind && ref?.type != com.rubengb.kalena.data.radio.Radio.URL_PICTURE
    val context = LocalContext.current
    val reduceMotion = Sonora.visual.reduceMotion
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    // An artist whose photo Kalena has just put in Jellyfin: that one, not the one the list read
    // before (3.5.1, Jorge: C.C. Catch stayed as initials until Kalena was opened again).
    // (Only for a card read without one: a newer photo, put by hand or sent again, is never covered.)
    val fresh = if (monogram != null && ref != null && ref.tag == null && ref.type == "Primary") {
        val id = ref.itemId
        val flow = container.artistPhotos.freshPhotos
        remember(id) { flow.map { it[id] }.distinctUntilChanged() }.collectAsState(flow.value[id]).value
    } else null
    val card = if (fresh != null && ref != null) ref.copy(tag = fresh) else ref
    // An artist with no photo on this card (or one that does not load): the photo of another card
    // of theirs, if Jellyfin has one (Rubén's note of 19-oct).
    var byName by remember(card, monogram) { mutableStateOf(monogram != null && card?.tag == null) }
    // Each new try after a failure (no connection, a timeout) asks again for what failed.
    var round by remember(card, monogram) { mutableStateOf(0) }
    // Whether the question by name has an answer yet: until then no initials (Rubén, 10-nov:
    // they showed for a moment, or for good, on artists whose photo was coming).
    var asked by remember(card, monogram) { mutableStateOf(false) }
    val backdropLookup = Sonora.visual.material
    val otherCard = if (byName && monogram != null) {
        run {
            val backdrop = backdropLookup
            // (Keyed by the artist: produceState keeps its last value while it asks again, so another
            // artist's answer showed until this one's came: Jorge's video of 25-nov.)
            androidx.compose.runtime.key(monogram, backdrop) {
                androidx.compose.runtime.produceState<ArtworkRef?>(null, round) {
                    value = container.artistPhotoByName.photo(monogram, backdrop)
                    asked = true
                }.value
            }
        }
    } else null
    // Album, artist and playlist pages open out of this cover (Inmersivo, CardTransform).
    // What it shows, for a page opening out of it to carry the same picture (CardTransform).
    val showing = remember(card, monogram) { com.rubengb.kalena.ui.navigation.ShownPicture() }
    val spot = Modifier.artSpot(card, localPath, size, shape, monogram, showing, spotId, mark)
    @Suppress("NAME_SHADOWING")
    val ref = otherCard ?: card
    val animatedUrl = if (animate && localPath == null) rememberAnimatedCoverUrl(ref) else null
    // Standing still, the album's «Miniatura» if it has one (else the first frame of the cover).
    val still = ref?.still()
    val localFile = localPath?.let { File(it.substringBefore('?')) }
    // What to show, in order; if one cannot be loaded (a «Miniatura» Jellyfin no longer has, a
    // copy on the device gone bad, no connection for a moment), the next one (Rubén, 15-oct: the
    // player sometimes showed the empty note instead of the cover).
    val candidates: List<Any> = remember(animatedUrl, localPath, ref, size) {
        listOfNotNull(
            animatedUrl,
            localFile,
            // A logo of «Emisoras de Kalena»: the copy inside the app first (Jorge, 3-nov).
            com.rubengb.kalena.data.radio.Radio.bundledLogoUri(ref),
            com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { File(it) },
            // The same address ArtworkPrefetch reads ahead into memory.
            ref?.let { com.rubengb.kalena.data.artwork.ArtworkPrefetch.url(it, size.px) },
            ref?.let { JellyfinUrls.image(it.itemId, it.tag, size.px, it.type) },
        ).distinct()
    }
    // The question by name failed (not answered: no connection, a timeout): asked again later.
    androidx.compose.runtime.LaunchedEffect(asked, round) {
        if (monogram == null || !byName || !asked || otherCard != null) return@LaunchedEffect
        if (container.artistPhotoByName.isKnown(monogram, backdropLookup)) return@LaunchedEffect
        kotlinx.coroutines.delay(artworkRetryDelay(round))
        container.endpoints.state.first { it is com.rubengb.kalena.data.network.ConnectionState.Connected }
        round++
    }
    var attempt by remember(candidates) { mutableStateOf(0) }
    var failedAll by remember(candidates) { mutableStateOf(false) }
    // Whether the last failure was Jellyfin saying the picture is not there (404): an answer, not
    // a failure to ask again and again.
    var missing by remember(candidates) { mutableStateOf(false) }
    var tries by remember(candidates) { mutableStateOf(0) }
    // All failed: again a little later, from the server's, once there is a connection (Rubén,
    // 10-nov: «que cargue las imágenes bien por todos lados»; before, only one more try 4 s later,
    // so a picture that failed while the connection was coming stayed as initials or a K).
    androidx.compose.runtime.LaunchedEffect(failedAll) {
        if (!failedAll) return@LaunchedEffect
        if (missing && tries >= 1) return@LaunchedEffect
        kotlinx.coroutines.delay(artworkRetryDelay(tries))
        container.endpoints.state.first { it is com.rubengb.kalena.data.network.ConnectionState.Connected }
        tries++
        round++
        val firstUrl = candidates.indexOfFirst { it is String && it != animatedUrl }
        if (firstUrl >= 0) { attempt = firstUrl; failedAll = false }
    }
    val data: Any? = candidates.getOrNull(attempt)
    val isAnimated = animatedUrl != null && data == animatedUrl
    val onFailed: (Throwable?) -> Unit = { error ->
        missing = (error as? coil3.network.HttpException)?.response?.code == 404
        when {
            attempt < candidates.lastIndex -> attempt++
            // The last of this card's pictures failed too: ask by name, and count it as failed
            // (Rubén's capture of 10-nov, 14:41: Céline Dion's pill stayed an empty square — with
            // nothing new to try, nothing ever said that everything had failed).
            monogram != null && !byName -> { byName = true; failedAll = true }
            !failedAll -> failedAll = true
        }
    }
    val colors = Sonora.colors
    val kalenaMark = !transparentPlaceholder && monogram == null && placeholderIcon == Icons.Rounded.MusicNote
    var rejected by remember(data) { mutableStateOf(false) }
    var shown by remember(data) { mutableStateOf(false) }
    var moving by remember(data) { mutableStateOf<android.graphics.drawable.Animatable?>(null) }
    // The still picture it last showed (its key in memory): while the animated file comes, it
    // stays, not a frame of nothing (Rubén, 12-nov, 14:49: «que no haya pantallazos al entrar al
    // álbum como de estar cargando»; measured in AnimatedHeaderShots: a frame with the small copy
    // under it showing, blurred).
    var lastStill by remember(ref, size) { mutableStateOf<coil3.memory.MemoryCache.Key?>(null) }
    androidx.compose.runtime.LaunchedEffect(moving, paused) {
        moving?.let { if (paused) it.stop() else it.start() }
    }
    // Artists: their photo in Apple Music first, the one their page shows (Rubén, 10-nov, 15:01:
    // «prioriza las imágenes de Apple Music sobre las de Jellyfin»; before, 14:41, a photo of
    // Jellyfin's that never loaded). Jellyfin's stays under it: it is what shows while Apple's is
    // looked up the first time, and if Apple has none. Only if «Foto del artista» of Apple Music
    // is still ticked in Ajustes.
    val jellyfinGaveUp = monogram != null && (!byName || asked) && (data == null || rejected || failedAll)
    // Not over a photo changed by hand (Jorge, 10-nov).
    val appleWanted = monogram != null && !com.rubengb.kalena.data.edit.CustomArtistPhotos.has(ref?.itemId) && com.rubengb.kalena.data.settings.ApplePicture.PHOTO in container.settings.settings.collectAsState().value.applePictures
    var appleFailed by remember(monogram) { mutableStateOf(false) }
    val appleUrl = if (appleWanted && monogram != null) {
        // (Keyed by the artist, not only restarted: another artist's photo stayed until this one's
        // answer came, Jorge's video of 25-nov: Justice with Aitana's photo.)
        androidx.compose.runtime.key(monogram, size) {
            androidx.compose.runtime.produceState<String?>(null) {
                value = try {
                    appleArtistPhoto(container, ref?.itemId, monogram.trim(), size.px)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }.value
        }
    } else null
    // The new Material: while the picture is on its way, only its colour (the note or the K only
    // once it is known there is none: no glyph flashing before every cover).
    val materialWaiting = Sonora.visual.material && data != null && !rejected && !failedAll && !shown
    Box(
        modifier = modifier
            .then(spot)
            .clip(shape)
            .then(
                if (transparentPlaceholder || monogram != null) Modifier
                // A station's logo (often transparent, made for a dark tile): a plain tile behind it,
                // never the gradient nor Kalena's K (Rubén, 3-nov).
                // Kalena's own logos keep their dark tile in the light theme too (3.16.0, Material): their
                // white parts were lost on a light one (Cadena SER whole, «Melodía», «KISS FM»).
                else if (!iconBehind) Modifier.background(if (colors.isDark || (Sonora.visual.material && com.rubengb.kalena.data.radio.Radio.bundledLogoUri(ref) != null)) Color(0xFF1C1B1F) else colors.backgroundElevated)
                // No cover (Rubén chose «A», 15-oct): graphite with Kalena's logo in soft white (the
                // new Material: only once it is known there is none; while it comes, its colour, below).
                else if (kalenaMark && !materialWaiting) Modifier.background(NO_COVER_GRAPHITE).border(1.dp, Color.White.copy(alpha = 0.06f), shape)
                // The new Material (Rubén, 16-nov: «sin pantallazos de carga de imágenes»): while a
                // cover comes, its own colour if it was seen before, else the page's container;
                // never the accent's gradient flashing before the picture.
                else if (Sonora.visual.material) Modifier.background(
                    com.rubengb.kalena.ui.theme.cachedArtworkColors(ref, localPath)?.let { com.rubengb.kalena.ui.material.deepTone(it.vibrant) }
                        ?: androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                else Modifier.background(
                    Brush.linearGradient(
                        listOf(
                            colors.accent.copy(alpha = 0.35f),
                            colors.accentSecondary.copy(alpha = 0.20f),
                            colors.backgroundElevated,
                        )
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (monogram != null) {
            // The initials only once it is known there is no photo: while it comes, the plain colour.
            // (Apple's photo, when there is one, covers them.)
            val settled = jellyfinGaveUp
            Monogram(monogram, letters = settled)
        } else if (kalenaMark && (iconBehind || !shown) && !materialWaiting) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(com.rubengb.kalena.R.drawable.kalena_logo_white),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(0.42f),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White.copy(alpha = 0.28f)),
            )
        } else if (!transparentPlaceholder && (iconBehind || !shown) && !materialWaiting) Icon(
            imageVector = placeholderIcon,
            contentDescription = null,
            tint = colors.textPrimary.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxSize(0.38f),
        )
        // A big cover (an album's or playlist's header, the player): the smaller copy the card
        // already showed, from the caches only, under it while the big one comes (Jorge's list of
        // 8-nov: «cuando entras en un álbum se nota como carga la portada»). Never asked from the
        // network: if no smaller copy was ever seen, nothing.
        // Jorge's video of 9-nov: it never showed. `still` is never null (a cover without a
        // «Miniatura» is its own), so it always said no; and artists (asked without tag, with
        // initials under: «DK») and animated covers were left out. The small copies are those of
        // what the cards show standing still.
        val under = remember(ref, size, data, localFile) {
            val small = still ?: ref
            if (size.px < ArtSize.LARGE.px || small == null || data !is String || small.type == com.rubengb.kalena.data.radio.Radio.URL_PICTURE) emptyList()
            else listOf(ArtSize.MEDIUM, ArtSize.SMALL).map { JellyfinUrls.image(small.itemId, small.tag, it.px, small.type) }
        }
        var underAt by remember(under) { mutableStateOf(0) }
        under.getOrNull(underAt)?.let { url ->
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .networkCachePolicy(coil3.request.CachePolicy.DISABLED)
                    .decoderFactory(BitmapFactoryDecoder.Factory())
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = alignment,
                modifier = Modifier.fillMaxSize(),
                onError = { underAt++ },
            )
        }
        if (data != null && !rejected) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(data)
                    .memoryCacheKey(localPath?.takeIf { data == localFile })
                    // A picture asked without its tag (an artist by id) could change in Jellyfin
                    // without its address changing: not kept on disk, so a new one shows (point 1).
                    .apply { if (data is String && !data.contains("tag=")) diskCachePolicy(coil3.request.CachePolicy.DISABLED) }
                    // The loader's fade: only for pictures from the server, never from the disk.
                    // Pixels are read to spot a "no photo" picture, so not a hardware bitmap.
                    .apply { if (monogram != null) allowHardware(false) }
                    // Everywhere else a cover stands still, even if Jellyfin sends the animated
                    // file itself (it does when the picture is smaller than the size asked for).
                    .apply { if (!isAnimated) decoderFactory(BitmapFactoryDecoder.Factory()) }
                    .apply { if (isAnimated) placeholderMemoryCacheKey(lastStill) }
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alignment = alignment,
                modifier = Modifier.fillMaxSize(),
                onError = { onFailed(it.result.throwable) },
                onSuccess = { state ->
                    showing.jellyfin = state.result.image
                    if (!isAnimated) lastStill = state.result.memoryCacheKey
                    if (monogram == null && !isAnimated && onPicture == null && iconBehind) return@AsyncImage
                    shown = true
                    onPicture?.invoke(state.result.image.asDrawable(context.resources))
                    if (isAnimated) {
                        moving = state.result.image.asDrawable(context.resources) as? android.graphics.drawable.Animatable
                        onAnimated?.invoke(state.result.image.asDrawable(context.resources))
                    }
                    if (monogram != null) {
                        val bitmap = (state.result.image.asDrawable(context.resources) as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        if (bitmap != null && isNoPhotoPicture(bitmap)) {
                            showing.jellyfin = null
                            rejected = true
                            byName = true
                        }
                    }
                },
            )
        }
        // Apple Music's photo of the artist, over Jellyfin's (see appleUrl).
        if (appleUrl != null && !appleFailed) AsyncImage(
            model = ImageRequest.Builder(context).data(appleUrl).build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            alignment = alignment,
            modifier = Modifier.fillMaxSize(),
            onSuccess = { showing.apple = it.result.image },
            onError = { appleFailed = true; showing.apple = null },
        )
        // Style Material: its own mark, the frame and the K in a cookie (Jorge, 9-nov).
        if (mark != null && Sonora.visual.material) {
            com.rubengb.kalena.ui.material.MaterialPlaylistMark(
                ref, localPath ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref), shape,
                title = mark.title?.takeIf { mark.alwaysName || Sonora.visual.playlistNames.onCover },
            )
        } else if (mark != null) {
            // Kalena's logo takes this cover's most vivid colour (white until it is known).
            val vibrant = com.rubengb.kalena.ui.theme.rememberArtworkColors(
                ref,
                localPath ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref),
                fallback = com.rubengb.kalena.ui.theme.LogoFallbackColors,
            ).vibrant
            CoverMarkOverlay(
                mark,
                round = shape == androidx.compose.foundation.shape.CircleShape,
                logoTint = com.rubengb.kalena.ui.theme.logoTintOf(vibrant),
                shape = shape,
            )
        }
    }
}

/**
 * Immersive background derived from a cover: a very low-resolution copy of the artwork scaled
 * up (naturally soft, and blurred with RenderEffect on Android 12+) under a gradient that keeps
 * text readable. Cheap enough to use behind the full player and detail headers.
 */
@Composable
fun ArtworkBackdrop(
    ref: ArtworkRef?,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    height: Dp? = null,
    fadeTo: Color = Sonora.colors.background,
    localPath: String? = null,
    /** Blur of the cover image; null = default. */
    blur: Dp? = null,
    /** false = only the colour gradient taken from the cover. */
    showImage: Boolean = true,
) {
    val context = LocalContext.current
    val dynamic = Sonora.visual.dynamicBackground && showImage
    val sized = if (height != null) modifier.fillMaxWidth().height(height) else modifier.fillMaxSize()
    Box(sized.background(Brush.verticalGradient(listOf(colors.dominant, colors.dark, fadeTo)))) {
        val data: Any? = localPath?.let { File(it.substringBefore('?')) }
            ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { File(it) }
            ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, 64, it.type) }
        if (dynamic && data != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(data).size(64).crossfade(true)
                    .decoderFactory(BitmapFactoryDecoder.Factory()).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.55f)
                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(blur ?: 48.dp) else Modifier),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.55f to fadeTo.copy(alpha = 0.55f),
                        1f to fadeTo,
                    )
                )
        )
    }
}

/**
 * A server's "no photo" picture: a grey figure drawn on a transparent background (all four
 * corners see-through, and what is drawn has almost no colour). A real photo cut out on a
 * transparent background has its colours, and is shown (Rubén's note of 19-oct: some artists
 * showed their initials although Jellyfin had their photo).
 */
internal fun isNoPhotoPicture(bitmap: android.graphics.Bitmap): Boolean {
    if (!bitmap.hasAlpha() || bitmap.width < 4 || bitmap.height < 4) return false
    val w = bitmap.width - 2
    val h = bitmap.height - 2
    if (!listOf(1 to 1, w to 1, 1 to h, w to h).all { (x, y) -> android.graphics.Color.alpha(bitmap.getPixel(x, y)) < 24 }) return false
    val pixels = (0 until NO_PHOTO_GRID).flatMap { i ->
        (0 until NO_PHOTO_GRID).map { j -> bitmap.getPixel(1 + w * i / NO_PHOTO_GRID, 1 + h * j / NO_PHOTO_GRID) }
    }
    return isGreyFigure(pixels)
}

/** [pixels] (ARGB) of a picture: what is drawn in it is grey, or there is almost nothing drawn. */
internal fun isGreyFigure(pixels: List<Int>): Boolean {
    val drawn = pixels.filter { (it ushr 24) >= 128 }
    if (drawn.size < pixels.size / 20) return true
    val saturation = drawn.map { p ->
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        val max = maxOf(r, g, b)
        if (max == 0) 0f else (max - minOf(r, g, b)) / max.toFloat()
    }.average()
    return saturation < NO_PHOTO_SATURATION
}

private const val NO_PHOTO_GRID = 16
private const val NO_PHOTO_SATURATION = 0.1

/** Initials of an artist's name (up to two words), e.g. «Rosalía» → «R», «Lola Índigo» → «LÍ». */
internal fun monogramOf(name: String): String =
    name.split(' ', '-', '_', '.', '&', '/')
        .mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
        .take(2)
        .joinToString("") { it.uppercase() }
        .ifEmpty { "♪" }

/**
 * Stand-in for an artist without a photo (Jorge, 11-nov): in Galaxy, glass (a light veil,
 * brighter at the top) with the initials in ZunekiKalena; in Material, its own
 * style: one of the scheme's containers (primary, secondary or tertiary, the same for each name)
 * with the initials in its «on» colour and Material's font.
 */
@Composable
private fun Monogram(name: String, letters: Boolean = true) {
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxy
    val dark = com.rubengb.kalena.ui.theme.Sonora.colors.isDark
    val veil = if (dark) Color.White else Color.Black
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val pick = ((name.lowercase().hashCode() % 3) + 3) % 3
    val (fill, ink) = when {
        galaxy -> Color.Transparent to com.rubengb.kalena.ui.theme.Sonora.colors.textPrimary.copy(alpha = 0.92f)
        pick == 0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        pick == 1 -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(
                // A solid tone under the veil (Jorge, 11-nov): over a see-through glass the hero's
                // shadow showed through as a dark octagon.
                if (galaxy) Modifier
                    .background(if (dark) Color(0xFF15151B) else Color(0xFFECECF0))
                    .background(Brush.verticalGradient(listOf(veil.copy(alpha = if (dark) 0.16f else 0.10f), veil.copy(alpha = if (dark) 0.06f else 0.04f))))
                else Modifier.background(fill),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val initials = monogramOf(name)
        val side = minOf(maxWidth, maxHeight)
        if (letters) androidx.compose.material3.Text(
            initials,
            color = ink,
            fontSize = (side.value * if (initials.length > 1) 0.34f else 0.42f).sp,
            fontFamily = if (galaxy) com.rubengb.kalena.ui.theme.HeaderFamily else androidx.compose.material3.MaterialTheme.typography.displaySmall.fontFamily,
            fontWeight = if (galaxy) null else androidx.compose.ui.text.font.FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** How long a cover that could not be loaded waits before one more try. */
private const val ARTWORK_RETRY_MS = 4_000L

/** The wait before try [tries] + 1 of a picture that failed: 4 s, 8 s, 16 s… never more than a minute. */
internal fun artworkRetryDelay(tries: Int): Long = (ARTWORK_RETRY_MS shl tries.coerceIn(0, 4)).coerceAtMost(60_000L)

/** The background of a song or album with no cover: graphite, lighter at the top left. */
private val NO_COVER_GRAPHITE = Brush.linearGradient(listOf(Color(0xFF34353B), Color(0xFF1C1D21)))

/**
 * An artist's photo in Apple Music. With their id in Jellyfin, the same look their page asks for
 * (the same key, checked against their albums there, so another artist with the same name is
 * never taken: Rubén's «Artistas top» of 10-nov, Aitana and Quevedo as empty circles); what their
 * page or an earlier card found is used without asking again. With only a name, Apple's only
 * artist of exactly that name.
 */
internal suspend fun appleArtistPhoto(container: com.rubengb.kalena.di.AppContainer, artistId: String?, name: String, px: Int): String? {
    if (com.rubengb.kalena.data.edit.CustomArtistPhotos.has(artistId) || com.rubengb.kalena.data.edit.NoApplePictures.has(artistId)) return null
    val looks = container.appleLooks
    val byName = "name:" + name.lowercase()
    // What is already kept first (theirs, then by name): no question to anyone.
    if (artistId != null) looks.knownArtist(artistId)?.look?.photo?.let { return it.url(px) }
    looks.knownArtist(byName)?.look?.photo?.let { return it.url(px) }
    if (artistId != null && looks.knownArtist(artistId) == null) {
        val albums = runCatching { container.library.artistAlbumsForBrowse(artistId).map { it.title } }.getOrDefault(emptyList())
        // Without albums of their own, not asked here with their id (3.6.6, Justice: one of 22 of
        // that name; asked without anything to tell them apart, none was taken, and that answer,
        // kept under their id, was the one their page read). Their page asks with their songs.
        if (albums.isNotEmpty()) looks.artist(artistId, name, albums)?.photo?.let { return it.url(px) }
    }
    return looks.artist(byName, name)?.photo?.url(px)
}

