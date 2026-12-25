package com.rubengb.kalena.ui.artist

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.rubengb.kalena.ui.components.IconButton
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
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.allowHardware
import coil3.request.crossfade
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
    /** Móvil: the artist's moving picture too («Vídeo del artista en el móvil»). */
    phoneVideo: Boolean = false,
    /**
     * «Modo inmersivo» (Rubén, 15-oct): the header's latest looks, only when it is on: the artist's
     * moving picture, Móvil's logo at the foot of the photo with the buttons under it, and the
     * Tablet photo's sides in its own edge's colours. Off, the header is as it was before them.
     */
    immersive: Boolean = false,
    /** «Galaxia» (Jorge's note of 14-oct): the photo in a circle over still glows, black below. */
    galaxy: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) {
    if (galaxy) {
        GalaxyArtistHero(artist, look, onBack, topActions, actions)
        return
    }
    val wide = LocalLayoutClass.current != LayoutClass.COMPACT
    // Móvil with «Modo inmersivo»: the logo at the foot of the photo and the buttons under it.
    val footLogo = immersive && !wide
    val apple = heroApplePicture(look, wide, phoneVideo, videos = immersive)
    val ref = heroJellyfinPicture(artist, wide)
    // Width / height of the picture; until it loads, what its kind usually is.
    val expected = if ((apple != null && apple == look?.wide) || (apple == null && ref == artist.backdrop)) WIDE_PICTURE else 1f
    var shape by remember(apple, ref) { mutableStateOf(expected) }
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        // Móvil: the header takes the picture's own shape, so the whole photo shows and
                        // only it, nothing added (Rubén, 13-oct: natural): a square photo makes a square
                        // header; a taller one up to 1,24 times as tall as wide (Apple Music's), cropped
                        // beyond that; a wider one stays square, cropped at the sides.
                        .then(if (wide) Modifier.aspectRatio(WIDE_HERO_RATIO).heightIn(max = 560.dp) else Modifier.aspectRatio(shape.coerceIn(1f / HERO_TALL, 1f)).heightIn(max = 720.dp))
                        // Its own layer, so the fade's colour blending mixes with the picture only.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                ) {
                    HeroPhoto(artist, apple, ref, shape, { shape = it }, wide, page, edgeSides = immersive)
                    // The artist's moving picture over its first frame, when they have one (Rubén,
                    // 15-oct): on a tablet, and on a phone if asked for. Still with «Reducir
                    // movimiento» or the battery saver.
                    val video = if (immersive) heroVideo(look, wide, phoneVideo) else null
                    if (video != null && !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion && !com.rubengb.kalena.ui.components.rememberPowerSaveMode()) {
                        HeroVideo(video.url, aspect = if (wide) WIDE_VIDEO_ASPECT else 1f)
                    }
                    // The picture fades into the page: a little shade at the top for the buttons, and the
                    // artist's colour at the bottom, where the logo and the page begin.
                    androidx.compose.foundation.layout.Spacer(Modifier.fillMaxSize().drawBehind { drawHeroFade(page) })
                }
                // Móvil: the logo at the very bottom of the photo, where it already melts into the
                // page, and the buttons under the photo (Rubén, 15-oct: lower, so it does not cut
                // the face; with a square photo it had come up to the chin).
                if (footLogo) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = PHONE_LOGO_BOTTOM),
                        contentAlignment = Alignment.Center,
                    ) { ArtistName(artist, look) }
                }
            }
            if (footLogo) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    content = actions,
                )
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                androidx.compose.material3.IconButton(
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
        // count is no longer shown here (Apple Music has nothing there either). Móvil with «Modo
        // inmersivo» has them above instead.
        if (!footLogo) Column(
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
 * «Galaxia» (Jorge's note of 14-oct, his canvas «Galaxia · Artista»): instead of the photo across
 * the page, the artist's photo in a circle with a soft shadow, the logo (or name) under it and the
 * buttons; behind, still glows of the photo's colours that fade out just before the buttons, the
 * page black from there down. Apple Music's square photo when it has one, Jellyfin's otherwise.
 */
@Composable
private fun GalaxyArtistHero(
    artist: Artist,
    look: ArtistLook?,
    onBack: (() -> Unit)?,
    topActions: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val context = LocalContext.current
    val wide = LocalLayoutClass.current != LayoutClass.COMPACT
    val apple = look?.photo ?: look?.header
    val ref = artist.artwork ?: artist.backdrop
    val colors = if (apple != null) {
        com.rubengb.kalena.ui.theme.rememberUrlColors(apple.url(96))
    } else {
        com.rubengb.kalena.ui.theme.rememberArtworkColors(ref)
    }
    // Where the buttons start (from the top of the header), for the glows to end there.
    var heroCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    var buttonsTop by remember { mutableStateOf<androidx.compose.ui.unit.Dp?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Móvil: the photo about 78 % of the width (Jorge's note of 16-oct, G4), never so tall that
    // the name and buttons leave a short screen. Tablet: as it was.
    val screen = androidx.compose.ui.platform.LocalConfiguration.current
    val photoSize = if (wide) GALAXY_PHOTO else minOf(screen.screenWidthDp.dp * GALAXY_PHOTO_SHARE, screen.screenHeightDp.dp * 0.42f)
    // Tablet (G6): the glow behind the round photo, wherever it is.
    var photoRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var heroHeight by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { heroCoords = it; heroHeight = it.size.height.toFloat() }) {
        if (wide) {
            val buttons = buttonsTop?.let { with(density) { it.toPx() } }
            val fadeTo = buttons?.let { minOf(it + with(density) { 100.dp.toPx() }, heroHeight) } ?: heroHeight
            com.rubengb.kalena.ui.theme.GalaxyCoverGlow(
                main = colors.tone,
                cover = photoRect,
                fadeFrom = fadeTo - with(density) { 140.dp.toPx() },
                fadeTo = fadeTo,
                motion = !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            com.rubengb.kalena.ui.theme.GalaxyBackdrop(
                colors.glows,
                com.rubengb.kalena.ui.theme.GalaxyLayout.PAGE,
                motion = false,
                modifier = Modifier.matchParentSize(),
                fadeEnd = buttonsTop ?: GALAXY_PHOTO_TOP + photoSize + 74.dp,
            )
        }
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = GALAXY_PHOTO_TOP, start = 20.dp, end = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val photo = Modifier
                .size(photoSize)
                .onGloballyPositioned { c -> heroCoords?.takeIf { it.isAttached }?.let { hero -> photoRect = hero.localBoundingBoxOf(c) } }
                .shadow(24.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(CircleShape)
            if (apple != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(apple.url(600)).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = photo.background(Color(0xFF1A1B20)),
                )
            } else {
                Artwork(
                    ref = ref,
                    contentDescription = null,
                    modifier = photo,
                    size = ArtSize.XL,
                    shape = CircleShape,
                    placeholderIcon = Icons.Rounded.Person,
                    monogram = artist.name,
                )
            }
            Spacer(Modifier.height(16.dp))
            ArtistName(artist, look)
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.onGloballyPositioned { row ->
                    heroCoords?.takeIf { it.isAttached }?.let { hero ->
                        buttonsTop = with(density) { hero.localPositionOf(row, Offset.Zero).y.toDp() }
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                content = actions,
            )
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                androidx.compose.material3.IconButton(
                    onClick = onBack,
                    modifier = Modifier.pressScale(backSource, pressedScale = 0.92f).glass(CircleShape, strength = 0.8f),
                    interactionSource = backSource,
                ) { BackArrowIcon(backSource, tint = Color.White) }
            }
            Spacer(Modifier.weight(1f))
            topActions()
        }
    }
}

/** Galaxia: the photo's circle and how far it is under the status bar (under the back button). */
private val GALAXY_PHOTO = 220.dp
/** Galaxy, Móvil: the photo's share of the screen's width (G4). */
private const val GALAXY_PHOTO_SHARE = 0.78f
private val GALAXY_PHOTO_TOP = 48.dp

/** How many times a moving picture that stopped is tried again (after 2, 8 and 32 seconds). */
private const val VIDEO_TRIES = 3

/**
 * The artist's moving picture from Apple Music ([url], an HLS stream with no sound), over the
 * header as its picture is (the whole width, the top kept), looping (Rubén, 15-oct: so the page
 * no longer shows a square photo with its sides filled). It appears gently over its first frame
 * once it plays, never takes the sound or the music's place (muted, no audio focus), stops when
 * Kalena goes to the background and is let go when the header leaves the screen.
 */
@Composable
internal fun HeroVideo(url: String, aspect: Float, keepTop: Float = WIDE_KEEP_TOP, maxSide: Int? = null) {
    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var ready by remember(url) { mutableStateOf(false) }
    val caches = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.mediaCaches
    val player = remember(url) {
        // Kept on the phone once seen ([com.rubengb.kalena.player.cache.MediaCaches.motionCache]).
        val sources = androidx.media3.datasource.cache.CacheDataSource.Factory()
            .setCache(caches.motionCache)
            .setUpstreamDataSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(context))
            .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        androidx.media3.exoplayer.ExoPlayer.Builder(context)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(sources))
            .build().apply {
            volume = 0f
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true)
                .apply {
                    // Always the same version (the best up to [maxSide]): the one kept is the one
                    // played next time, not a smaller one picked while the connection warms up.
                    if (maxSide != null) setMaxVideoSize(maxSide, maxSide).setForceHighestSupportedBitrate(true)
                }
                .build()
            setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    androidx.compose.runtime.DisposableEffect(player) {
        var tries = 0
        val again = android.os.Handler(android.os.Looper.getMainLooper())
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onRenderedFirstFrame() {
                ready = true
                tries = 0
            }

            // A cut in the connection stopped it for good (3.15.0): tried again a few times.
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (tries < VIDEO_TRIES) again.postDelayed({ player.prepare() }, 2_000L shl (2 * tries++))
            }
        }
        player.addListener(listener)
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> player.play()
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> player.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            again.removeCallbacksAndMessages(null)
            player.release()
        }
    }
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (ready) 1f else 0f,
        androidx.compose.animation.core.tween(VIDEO_FADE_MS),
        label = "heroVideo",
    )
    androidx.compose.ui.layout.Layout(
        content = {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { android.view.TextureView(it).also { view -> player.setVideoTextureView(view) } },
                modifier = Modifier.graphicsLayer { alpha = shown },
            )
        },
        modifier = Modifier.fillMaxSize().clipToBounds(),
    ) { measurables, constraints ->
        // The whole width at its own shape ([aspect]: height over width), cut at the bottom more
        // than at the top, as the picture. A header taller than that (Material's tablet band) is
        // covered too: the video grows until it fills it, cut at the sides.
        val full = constraints.maxWidth
        val height = constraints.maxHeight
        val w = if (full * aspect < height) (height / aspect).toInt() else full
        val h = (w * aspect).toInt()
        val video = measurables.first().measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
        layout(full, height) { video.place((full - w) / 2, ((height - h) * (1f + keepTop) / 2f).toInt()) }
    }
}

/**
 * Apple Music's picture shown in the header ([wide]: Tablet), or null. An artist with a moving
 * picture shows its first frame (and then the loop over it, see [HeroVideo]): always on a tablet,
 * on a phone with «Vídeo del artista en el móvil» ([phoneVideo]).
 */
fun heroApplePicture(look: ArtistLook?, wide: Boolean, phoneVideo: Boolean = false, videos: Boolean = true): com.rubengb.kalena.data.artwork.AppleArt? =
    heroVideo(look, wide, phoneVideo)?.preview?.takeIf { videos } ?: if (wide) look?.wide ?: look?.header else look?.header ?: look?.wide

/** The moving picture of the header: the wide one on a tablet, the square one on a phone if asked for. */
fun heroVideo(look: ArtistLook?, wide: Boolean, phoneVideo: Boolean): com.rubengb.kalena.data.artwork.AppleVideo? =
    if (wide) look?.wideVideo else look?.squareVideo?.takeIf { phoneVideo }

/** Jellyfin's picture shown in the header when Apple Music has none ([wide]: Tablet). */
fun heroJellyfinPicture(artist: Artist, wide: Boolean): com.rubengb.kalena.domain.model.ArtworkRef? =
    // A photo changed by hand (Jorge, 10-nov) is the header's also on a tablet.
    if (wide && !com.rubengb.kalena.data.edit.CustomArtistPhotos.has(artist.id)) artist.backdrop ?: artist.artwork else artist.artwork ?: artist.backdrop

/**
 * The artist's picture in the header, always the real photo, whole, with nothing invented under it
 * (Rubén, 13-oct: natural). Móvil: the header has the photo's own shape, so it fills it. Tablet: a
 * wide picture (Apple's, or Jellyfin's backdrop) is cropped to the band keeping the top; one not
 * much wider than tall (most artists' photos are square) is shown whole at the band's height,
 * centred, melting at its sides into the page's colour, so heads are neither huge nor cut.
 */
@Composable
private fun HeroPhoto(
    artist: Artist,
    apple: com.rubengb.kalena.data.artwork.AppleArt?,
    ref: com.rubengb.kalena.domain.model.ArtworkRef?,
    shape: Float,
    onShape: (Float) -> Unit,
    wide: Boolean,
    page: Color,
    /** Tablet, «Modo inmersivo»: the sides of a whole picture in its own edge's colours (else the page's). */
    edgeSides: Boolean = false,
) {
    val context = LocalContext.current
    val read: (android.graphics.drawable.Drawable) -> Unit = { d ->
        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) onShape(d.intrinsicWidth.toFloat() / d.intrinsicHeight)
    }
    val picture: @Composable (Modifier, Alignment) -> Unit = { modifier, alignment ->
        if (apple != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(apple.url(if (wide) 2000 else 1200)).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = alignment,
                onSuccess = { read(it.result.image.asDrawable(context.resources)) },
                modifier = modifier.background(page),
            )
        } else {
            Artwork(
                ref = ref,
                contentDescription = null,
                modifier = modifier,
                size = ArtSize.XL,
                shape = RectangleShape,
                placeholderIcon = Icons.Rounded.Person,
                monogram = artist.name,
                alignment = alignment,
                onPicture = read,
            )
        }
    }
    if (!wide) {
        // Móvil: the header has the picture's shape (see ArtistHero), so filling it shows it whole.
        picture(Modifier.fillMaxSize(), Alignment.Center)
        return
    }
    if (shape >= WIDE_FIT_BELOW) {
        picture(Modifier.fillMaxSize(), androidx.compose.ui.BiasAlignment(0f, WIDE_KEEP_TOP))
        return
    }
    // Either side, the colour of the picture's own left and right edge, flat (nothing blurred),
    // the picture melting into it; further down it all goes into the page's colour with the rest of
    // the header (Rubén, 15-oct: a photo on white melted into grey looked cut). The page's colour
    // until the picture is read. Without «Modo inmersivo», the page's colour.
    val sides = if (edgeSides) rememberSideColours(apple, ref) else null
    val left by androidx.compose.animation.animateColorAsState(sides?.first ?: page, androidx.compose.animation.core.tween(400), label = "leftSide")
    val right by androidx.compose.animation.animateColorAsState(sides?.second ?: page, androidx.compose.animation.core.tween(400), label = "rightSide")
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(left, size = androidx.compose.ui.geometry.Size(size.width / 2f + 1f, size.height))
            drawRect(right, topLeft = androidx.compose.ui.geometry.Offset(size.width / 2f, 0f), size = androidx.compose.ui.geometry.Size(size.width / 2f, size.height))
        },
    ) {
        // The whole picture, the band's full height, centred, its left and right edges melting
        // into the sides over a wide, gentle fade.
        picture(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxHeight()
                .aspectRatio(shape.coerceAtLeast(0.5f))
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.horizontalGradient(*edgeFadeStops()),
                        blendMode = BlendMode.DstIn,
                    )
                },
            Alignment.Center,
        )
    }
}

/**
 * The colours of the left and right edges of the header's picture (Apple Music's [apple], else
 * Jellyfin's [ref]), read from a small copy; null until known or if it cannot be read.
 */
@Composable
private fun rememberSideColours(
    apple: com.rubengb.kalena.data.artwork.AppleArt?,
    ref: com.rubengb.kalena.domain.model.ArtworkRef?,
): Pair<Color, Color>? {
    val context = LocalContext.current
    val data: Any? = apple?.url(SIDE_SOURCE_PX) ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, SIDE_SOURCE_PX, it.type) }
    return androidx.compose.runtime.produceState<Pair<Color, Color>?>(null, data) {
        if (data == null) return@produceState
        val request = ImageRequest.Builder(context).data(data).size(SIDE_SOURCE_PX).allowHardware(false).build()
        val bitmap = ((context.imageLoader.execute(request) as? coil3.request.SuccessResult)?.image?.asDrawable(context.resources) as? android.graphics.drawable.BitmapDrawable)?.bitmap
            ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            sideColours(pixels, w, h)?.let { (l, r) -> Color(l) to Color(r) }
        }
    }.value
}

/**
 * The average colour (ARGB) of a picture's left and right edges ([pixels], [w] × [h]): the outer
 * [SIDE_BAND] of its width each side, over its upper [SIDE_ROWS] (where the background is; the
 * person usually fills the bottom). Null for an empty picture.
 */
internal fun sideColours(pixels: IntArray, w: Int, h: Int): Pair<Int, Int>? {
    if (w <= 0 || h <= 0 || pixels.size < w * h) return null
    val band = (w * SIDE_BAND).toInt().coerceAtLeast(1)
    val rows = (h * SIDE_ROWS).toInt().coerceAtLeast(1)
    fun average(x0: Int, x1: Int): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (y in 0 until rows) for (x in x0 until x1) {
            val p = pixels[y * w + x]
            r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
        }
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }
    return average(0, band) to average(w - band, w)
}

/** The sides' colour: read from a copy this wide, the outer share of each side, over the upper share of it. */
private const val SIDE_SOURCE_PX = 96
private const val SIDE_BAND = 0.05f
private const val SIDE_ROWS = 0.7f

/** A whole picture's left and right borders fading in gently (ease-in-out) over [EDGE_FADE] of its width. */
private fun edgeFadeStops(): Array<Pair<Float, Color>> {
    val steps = 10
    val inside = List(steps + 1) { i ->
        val t = i / steps.toFloat()
        // Smoothstep: no visible start or end of the fade.
        t * EDGE_FADE to Color.Black.copy(alpha = t * t * (3f - 2f * t))
    }
    val end = inside.reversed().map { (x, c) -> 1f - x to c }
    return (inside + end).toTypedArray()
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
        val style = MaterialTheme.typography.displaySmall.copy(
            fontWeight = FontWeight.Bold,
            shadow = Shadow(Color.Black.copy(alpha = 0.35f), blurRadius = 16f),
        )
        Text(
            artist.name,
            style = style,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
            // Galaxy (Jorge, 21-dic, as Material's of 3.6.95): a long name gets smaller until it fits, not «…».
            autoSize = if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) androidx.compose.foundation.text.TextAutoSize.StepBased(
                minFontSize = 18.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp,
            ) else null,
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
        val bitmap = (coil3.SingletonImageLoader.get(context).execute(request) as? coil3.request.SuccessResult)
            ?.image?.asDrawable(context.resources)?.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap } ?: return@LaunchedEffect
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
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = label, onClick = onClick),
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
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = "Reproducir", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // Black on a light colour, white on a dark one.
        val light = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue > 0.45f
        Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = if (light) Color.Black else Color.White, modifier = Modifier.size(44.dp))
    }
}

/**
 * The page's colour from Apple Music's colour for the artist or album ([hex], `rrggbb`), else
 * [fallback] (without «Modo inmersivo»), as [pageTone].
 */
fun pageTone(hex: String?, fallback: Color): Color {
    val rgb = hex?.toLongOrNull(16) ?: return pageTone(fallback)
    return pageTone(Color((0xFF000000 or rgb).toInt()))
}

/**
 * [color] (Apple's, or the picture's own, see [com.rubengb.kalena.ui.theme.ArtworkColors.tone]) as
 * a page colour, kept dark so white text reads on it (Kalena is dark): same hue, softened, deep.
 */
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

/** A whole picture: the share of its width fading into the page's colour at each side. */
private const val EDGE_FADE = 0.22f


/** Where the page's colour starts coming in over the picture, from the top (0) to the bottom (1), when it cannot blend by brightness. */
private const val FADE_FROM = 0.5f

/** Where the picture starts going down to the page's brightness, keeping its colours. */
private const val SHADOW_FROM = 0.4f

/** Where the page's own colour starts coming in, after the picture is already at its brightness. */
private const val TINT_FROM = 0.75f



/** Stops of the smooth curve into the page's colour. */
private const val FADE_STEPS = 10

/** Tablet: the moving picture's height over its width (Apple's are 16:9); and how long one takes to appear. */
private const val WIDE_VIDEO_ASPECT = 9f / 16f
private const val VIDEO_FADE_MS = 400

/** Tablet: where the crop stays, from -1 (the very top) to 1 (the bottom): mostly the top, for faces. */
private const val WIDE_KEEP_TOP = -0.6f

/** Móvil: space between the logo and the bottom edge of the photo (the buttons go under the photo). */
private val PHONE_LOGO_BOTTOM = 8.dp

/** Móvil: the artist's photo is this many times as tall as wide (Apple Music: about 1.24). */
private const val HERO_TALL = 1.24f

/**
 * The newest of the artist under the buttons, as Apple Music shows its latest release (Rubén's
 * capture of 13-oct). Tablet: the song added last on the left and the album added last on the
 * right, two equal cards side by side (Rubén, 13-oct; just one when there is one). Móvil: the
 * same two, the song's first and the album's next to it, swiping right to left, with the album's
 * peeking in at the edge (Rubén, 13-oct: the same on both, without taking more height).
 */
@Composable
fun LatestCards(
    song: com.rubengb.kalena.domain.model.Song?,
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
                title = s.title,
                subtitle = s.album?.takeIf { it.isNotBlank() },
                playLabel = "Reproducir ${s.title}",
                onOpen = onOpenSong,
                onPlay = onPlaySong,
                modifier = m,
            )
        }
    }
    val albumCard: (@Composable (Modifier) -> Unit)? = album?.let { a ->
        { m ->
            LatestCard(
                artwork = a.artwork,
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
    } else if (cards.size == 1) {
        cards.single()(Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth())
    } else {
        // One card per swipe (a pager), the next peeking in at the right edge, as «Canciones».
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            val cardWidth = maxWidth - 20.dp - LATEST_NEXT_PEEK
            val pager = androidx.compose.foundation.pager.rememberPagerState { cards.size }
            androidx.compose.foundation.pager.HorizontalPager(
                state = pager,
                pageSize = androidx.compose.foundation.pager.PageSize.Fixed(cardWidth),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                pageSpacing = 10.dp,
                beyondViewportPageCount = 1,
                key = { it },
            ) { i ->
                // The same height for both, whatever their titles.
                cards[i](Modifier.width(cardWidth).height(LATEST_CARD_HEIGHT))
            }
        }
    }
}

/** Móvil: how much of the next card shows at the right edge. */
private val LATEST_NEXT_PEEK = 34.dp

/** Móvil: the cards' height when they swipe (the cover and its margins). */
private val LATEST_CARD_HEIGHT = 112.dp

/** One of [LatestCards]: a rounded glassy card with the cover, the title (two
 * lines at most) and a line under it, and a small round play where Apple has its «+». No date
 * (Rubén, 13-oct: it was too much). */
@Composable
private fun LatestCard(
    artwork: com.rubengb.kalena.domain.model.ArtworkRef?,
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
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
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
                .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = playLabel, onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

