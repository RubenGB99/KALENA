package com.rubengb.kalena.ui.material

import coil3.compose.asPainter
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import kotlin.math.max
import kotlin.math.roundToInt

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
private fun smooth(v: Float) = v * v * (3 - 2 * v)

/**
 * The room at the end of a page (24 dp at least): with few songs, enough for the header to fold
 * all the way up (Jorge, 11-nov: «con pocas canciones al deslizar hacia arriba se quedan a la
 * mitad»). Measured from where the end starts, so it does not change with its own height.
 */
@Composable
internal fun collapseRoom(list: LazyListState, range: () -> Float): androidx.compose.ui.unit.Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Kept while the head is scrolled away (only measured with the head on screen), so the page
    // does not jump back when it folds.
    var px by remember(list) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(list) {
        androidx.compose.runtime.snapshotFlow {
            val info = list.layoutInfo
            val end = info.visibleItemsInfo.lastOrNull()?.takeIf { it.index == info.totalItemsCount - 1 }
            if (end == null) 0f
            else if (list.firstVisibleItemIndex != 0) null
            else {
                val endAt = end.offset + list.firstVisibleItemScrollOffset
                val view = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
                (range() + view - endAt).coerceAtLeast(0f)
            }
        }.collect { v -> if (v != null) px = v }
    }
    return with(density) { px.toDp() }.coerceAtLeast(24.dp)
}

/**
 * The fling of a page with a collapsing header: a fling (or a lift without one) that would leave
 * the header half-way carries on, with the finger's speed, to fully open or fully collapsed —
 * whichever the fling was heading to — on a critically damped spring; anywhere else it is the
 * ordinary fling.
 */
@Composable
internal fun headerSnapFling(list: LazyListState, range: () -> Float): androidx.compose.foundation.gestures.FlingBehavior {
    val default = androidx.compose.foundation.gestures.ScrollableDefaults.flingBehavior()
    val decay = androidx.compose.animation.rememberSplineBasedDecay<Float>()
    return remember(list, default, decay) {
        object : androidx.compose.foundation.gestures.FlingBehavior {
            override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(initialVelocity: Float): Float {
                val S = range()
                val y0 = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
                val projected = if (y0 == Float.MAX_VALUE) Float.MAX_VALUE else y0 + decay.calculateTargetValue(0f, initialVelocity)
                val halfway = y0 < S && projected > 0.5f && projected < S - 0.5f
                if (!halfway) return with(default) { performFling(initialVelocity) }
                val target = if (projected >= S / 2f) S else 0f
                var last = y0
                var left = 0f
                androidx.compose.animation.core.AnimationState(y0, initialVelocity).animateTo(
                    target, spring(dampingRatio = 1f, stiffness = 300f), sequentialAnimation = false,
                ) {
                    val delta = value - last
                    val used = scrollBy(delta)
                    last += used
                    if (kotlin.math.abs(delta - used) > 0.5f) { left = velocity; cancelAnimation() }
                }
                return left
            }
        }
    }
}

/** The bar over a page (`.abar`): 56 high under the status bar, back on the left, [end] on the right. */
@Composable
internal fun PageBar(onBack: () -> Unit, tint: Color, pill: Float, end: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = with(LocalDensity.current) { com.rubengb.kalena.ui.navigation.pageStatusTop(this).toDp() }).height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // (The first page beside Biblioteca's list has nowhere to go back to.)
        if (!LocalPaneRoot.current) BarIcon("arrow_back", "Atrás", tint, pill, onBack)
        Spacer(Modifier.weight(1f))
        end()
    }
}

/**
 * A 48 round button of the page's bar, the icon alone: no dark circle behind it on the artist's
 * photo (Rubén, 3-nov: «quitar la sombra de los botones, le da un toque feo»).
 */
@Composable
internal fun BarIcon(icon: String, label: String, tint: Color, @Suppress("UNUSED_PARAMETER") pill: Float, onClick: () -> Unit, fill: Boolean = false, iconModifier: Modifier = Modifier) {
    // 3.8.5: Material 3 Expressive's icon button (pressed, the circle squares up on its spring).
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.IconButton(
        onClick = onClick,
        shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(contentColor = tint),
        interactionSource = press,
        modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(48.dp).pressOf(press) }.semantics { contentDescription = label },
    ) { MSym(icon, tint = tint, fill = fill, modifier = iconModifier) }
}

/** The soft band behind the bar once the header has gone (`.ascrim`: 80 high, surface 62 % → clear). */
@Composable
internal fun TopScrim(alpha: () -> Float) {
    val surface = MaterialTheme.colorScheme.surface
    val top = with(LocalDensity.current) { com.rubengb.kalena.ui.navigation.pageStatusTop(this).toDp() }
    Box(
        Modifier.fillMaxWidth().height(top + 80.dp).graphicsLayer { this.alpha = alpha() }
            .background(Brush.verticalGradient(0f to surface, 0.62f to surface, 1f to Color.Transparent)),
    )
}

/** A screen held sideways and wide enough for two panes. */
internal fun splitScreen(c: android.content.res.Configuration): Boolean =
    c.screenWidthDp > c.screenHeightDp && c.screenWidthDp >= 900

/** The side of a page's centred column on a tablet (0 elsewhere): what goes under its songs uses it. */
val LocalCollectionSide = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** Pull down to read the page again from Jellyfin (Galaxy's), when it can. */
@Composable
private fun RefreshBox(onRefresh: (() -> Unit)?, refreshedWith: Any?, content: @Composable () -> Unit) {
    if (onRefresh == null) content() else com.rubengb.kalena.ui.components.PullToRefresh(onRefresh, refreshedWith, content)
}

/**
 * The artist's page in style Material (3.14.0, as the album's): the photo behind, across the page
 * (a tablet: Apple's wide picture or video in a 420 band; with none sharp enough, [ArtistBeside]),
 * dissolving into it; over its foot, at the left, the name or the logo, then its buttons together;
 * «Canciones» in columns of four with no boxes and «Álbumes».
 *
 * Scrolling, the photo stays behind with depth, blurs, darkens and goes; the name travels and
 * shrinks to the middle of the bar with a small round photo beside it. Let go half-way, the fling
 * settles it ([headerSnapFling]).
 */
@Composable
fun MaterialArtistPage(
    name: String,
    photo: ArtworkRef?,
    face: ArtworkRef?,
    topSongs: List<Song>,
    albums: List<Album>,
    favorite: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onMix: () -> Unit,
    onSong: (Int) -> Unit,
    onAlbum: (Album) -> Unit,
    menu: List<MenuEntry>,
    contentPadding: PaddingValues,
    listState: LazyListState? = null,
    /** The artist's id: their songs' menus have no «Ir al artista» to them. */
    artistId: String? = null,
    /** «N álbumes · N singles y EPs» (Galaxy's), and pulling down reads the page again (3.3.0). */
    summary: String? = null,
    onRefresh: (() -> Unit)? = null,
    refreshedWith: Any? = null,
    /** The artist's moving picture (Apple Music), over the photo when there is one (Jorge, 4-nov). */
    video: com.rubengb.kalena.data.artwork.AppleVideo? = null,
    /**
     * The artist's logo (Apple Music's, else Jellyfin's; Rubén, 3 and 4-nov: «los logos de los
     * artistas»): at the foot of the photo in place of the name, which takes over as the header
     * folds. Without one, or if it does not load, the name as always.
     */
    logo: String? = null,
    /**
     * Tablet: Apple Music's wide picture of the artist (as Galaxy's), filling the band (Jorge's
     * video of 9-nov: «algunas imágenes anchas no se aplican y se ve el corte con ese difuminado»).
     */
    wide: String? = null,
    /** A small copy of [wide], shown first while the big one comes (Rubén, 19-nov). */
    widePreview: String? = null,
    /**
     * A tablet held sideways (3.14.0; Rubén, 24-dic: «B si queda bien y no queda borrosa, si no la
     * A»): the photo on the left as an album's cover, for an artist with no wide picture good
     * enough to fill the band. Null: by whether there is a wide picture or a video.
     */
    split: Boolean? = null,
) {
    val config = LocalConfiguration.current
    val onTablet = LocalLayoutClass.current != LayoutClass.COMPACT
    // (Beside Biblioteca's list there is no room for two columns: the band.)
    val inPane = LocalLibraryPane.current
    val beside = onTablet && !inPane && splitScreen(config) && (split ?: (wide == null && video == null))
    // For the page's opening out of a card, before it is laid out ([ArtistLayouts]).
    if (!inPane) remember(artistId, photo, beside) { listOfNotNull(artistId, photo?.itemId).forEach { ArtistLayouts.beside[it] = beside } }
    if (beside) {
        ArtistBeside(name, photo, topSongs, albums, favorite, onBack, onFavorite, onPlay, onShuffle, onMix, onSong, onAlbum, menu, contentPadding, listState, artistId, summary, onRefresh, refreshedWith, logo)
        return
    }
    // Jorge's video of 9-nov (tablet): while the photo came, its initials («WK» on purple) showed in
    // the header. Only an artist with no photo has them; else the copy already seen (the card's,
    // from the caches) is under the big one at once, and nothing until then.
    val initials = name.takeIf { photo?.tag == null }
    val scheme = MaterialTheme.colorScheme
    var logoShown by remember(logo) { mutableStateOf(false) }
    // The logo comes in over the name softly (Rubén's video of 11-nov: the name, then the logo at once).
    // One already in memory is there from the first frame, as before.
    val logoFade = remember(logo) { androidx.compose.animation.core.Animatable(0f) }
    val logoSince = remember(logo) { System.nanoTime() }
    LaunchedEffect(logoShown) {
        when {
            !logoShown -> logoFade.snapTo(0f)
            System.nanoTime() - logoSince < 80_000_000L -> logoFade.snapTo(1f)
            else -> logoFade.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.effects())
        }
    }
    // One after the other, never both (Jorge's video of 24-nov, CA7RIEL & Paco Amoroso on the
    // tablet: halfway the written name and the logo showed one over the other, two titles at once).
    val nameOut: () -> Float = { clamp01(logoFade.value * 2f) }
    val logoUp: () -> Float = { clamp01(logoFade.value * 2f - 1f) }
    val density = LocalDensity.current
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val list = listState ?: rememberLazyListState()
    val inset = com.rubengb.kalena.ui.navigation.pageStatusTop(density)
    // The header takes the photo's own shape where it can (Rubén, 3-nov: «que la imagen no se vea
    // cortada»): on the phone as tall as the photo is at the screen's width, between the prototype's
    // 340 and a square; on the tablet a fixed band, the photo whole in it over itself blurred.
    // Jorge, 9-nov: «dan como un pequeño parpadeo mientras cargan»: the shape was only known when the
    // big photo came, and then the header changed (its height on the phone; on the tablet from
    // filling the band to whole in the middle). Now it is read from the small copy (in the caches,
    // at once) and remembered for the next time the page opens.
    val shapeKey = photo?.toString()
    // Opened out of a card: the picture that card was showing, the one that travelled here. Under
    // the header's own until it comes (Rubén's video of 11-nov, 15:47: the page opened dark, its
    // photo came a moment later), and its shape the header's the first time.
    val carried = com.rubengb.kalena.ui.navigation.LocalArtSpots.current?.cardPicture(com.rubengb.kalena.ui.navigation.LocalEntryId.current)
    var aspect by remember(photo) {
        mutableFloatStateOf(shapeKey?.let { KNOWN_PHOTO_SHAPES[it] } ?: carried?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height } ?: 0f)
    }
    val readShape: (android.graphics.drawable.Drawable) -> Unit = { d ->
        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
            val a = d.intrinsicWidth.toFloat() / d.intrinsicHeight
            if (kotlin.math.abs(a - aspect) > 0.02f) aspect = a
            if (shapeKey != null) KNOWN_PHOTO_SHAPES[shapeKey] = a
        }
    }
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    // (A tablet held upright with no wide picture: as the phone, the photo across the page.)
    // Kept from when it opened: the header does not change its height if Apple's picture comes later.
    val tall = remember(tablet, splitScreen(config)) { tablet && !splitScreen(config) && wide == null && video == null }
    val headDp = if (tall) minOf(screenW, config.screenHeightDp.dp * ArtistLayouts.TALL) else if (tablet) 420.dp else if (aspect > 0f) (screenW / aspect).coerceIn(minOf(340.dp, screenW), screenW) else 340.dp
    val headPx = with(density) { headDp.toPx() }
    // Where the name's foot is: over the photo's last part, already dissolving; on the wide band the
    // buttons fit on it too (3.14.0).
    val foot = (headDp - if (tablet && !tall) 106.dp else 48.dp)
    val footPx = with(density) { foot.toPx() }
    val open = com.rubengb.kalena.ui.navigation.LocalPageOpen.current
    val range: () -> Float = { max(1f, footPx + with(density) { 28.dp.toPx() } - (inset + with(density) { 64.dp.toPx() })) }
    val y: () -> Float = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else headPx * 4 }
    val q: () -> Float = { clamp01(y() / range()) }
    var menuOpen by remember { mutableStateOf(false) }
    val big = if (tablet) 56f else 44f

    Box(Modifier.fillMaxSize().background(scheme.surface)) {
        // The photo: behind the list, not part of it (it keeps its depth while the list moves).
        Box(
            Modifier.fillMaxWidth().height(headDp).graphicsLayer {
                // Gone by the time the header has folded: the buttons go up over it, and in the light
                // theme its dark foot lay behind them (3.14.0).
                alpha = 1f - clamp01((q() - 0.4f) / 0.5f)
                val yy = y().coerceAtMost(headPx * 2)
                val s = 1f + 0.06f * q()
                scaleX = s; scaleY = s
                // Its lower edge on a whole pixel (Rubén's video of 9-nov: a light line between the
                // photo or video and the page). Going up at 0,45 of the list and scaled from the
                // middle, it fell between two pixels and that row came out lighter; with the edge
                // rounded, measured in PageShots.artistEdge, there is none at any fold.
                val h = size.height
                val bottom = h / 2f + s * h / 2f + (-yy + yy * 0.45f)
                translationY = kotlin.math.round(bottom) - (h / 2f + s * h / 2f)
                // Jorge's video of 4-nov (tablet): the blurred copy behind the photo is drawn 1,3 times
                // bigger and spilled out under the header, a light band across the buttons and «Lo que
                // más escuchas» that moved with the list. Nothing of the header goes out of its band.
                clip = true
            },
        ) {
            // Rubén, 19-nov: «que no salga la foto estándar y de golpe salga el vídeo o la foto ancha»:
            // the wide picture (its small copy first) now fades in over the photo (450 ms) instead
            // of appearing at once; the photo underneath keeps its place until the fade is over, so
            // it does not jump from whole-in-the-middle to filling the band during it. One already
            // in memory is there from the first frame, as before.
            var wideShown by remember(wide) { mutableStateOf(false) }
            val wideFade = remember(wide) { androidx.compose.animation.core.Animatable(0f) }
            val wideSince = remember(wide) { System.nanoTime() }
            LaunchedEffect(wideShown) {
                when {
                    !wideShown -> wideFade.snapTo(0f)
                    System.nanoTime() - wideSince < 80_000_000L -> wideFade.snapTo(1f)
                    else -> wideFade.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.slowEffects())
                }
            }
            val wideDone = wideFade.value >= 1f
            val wholeOnTablet = tablet && !tall && !inPane && aspect in 0.01f..1.5f && !wideDone
            if (wholeOnTablet) {
                // Not much wider than tall (most artists' photos): itself blurred across the band and
                // whole in the middle, so heads are neither huge nor cut.
                // Not the photo the card's flies to (Rubén, 12-nov, 22:03: tablet animations done
                // «como si fueses un cirujano»): the biggest picture of the artist on the page was
                // taken for it, this blurred copy 1,3 times the band, so the flying photo carried the
                // blurred sides, the name and the buttons (measured: 1,5 wide for 1 high).
                androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
                    Artwork(photo, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.blur(40.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp), monogram = initials, transparentPlaceholder = initials == null)
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
            }
            // The blur grows with the scroll in the drawing only (Jorge, 3-nov): reading it here
            // rebuilt the whole header on every frame of the scroll.
            // Jorge's video of 4-nov (tablet): the big photo took a moment and its initial («J» on a
            // gold field) showed meanwhile. Under it, the small picture the card already showed (in
            // memory), so the page opens with the photo; the big one sharpens it when it comes.
            Artwork(
                photo, contentDescription = null,
                modifier = if (wholeOnTablet) Modifier.fillMaxHeight().aspectRatio(aspect).align(Alignment.Center) else Modifier.fillMaxSize(),
                size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp), monogram = initials, transparentPlaceholder = initials == null,
                alignment = androidx.compose.ui.BiasAlignment(0f, -0.6f),
                onPicture = readShape,
                // Rubén's videos of 16-dic, 01:21 and 01:26 (Ana Mena on the tablet, Becky G on the
                // phone): an artist with no photo of their own in Jellyfin (the one shown found by
                // name) had no header picture for the page's way back into its card, so holding the
                // back gesture a small copy of the card's picture sat at the top over this one.
                spotId = artistId,
            )
            if (carried != null) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val painter = remember(carried) { carried.asPainter(context) }
                androidx.compose.foundation.Image(
                    painter, contentDescription = null,
                    modifier = if (wholeOnTablet) Modifier.fillMaxHeight().aspectRatio(aspect).align(Alignment.Center) else Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = androidx.compose.ui.BiasAlignment(0f, -0.6f),
                )
            }
            Artwork(
                photo, contentDescription = null,
                modifier = (if (wholeOnTablet) Modifier.fillMaxHeight().aspectRatio(aspect).align(Alignment.Center) else Modifier.fillMaxSize()).graphicsLayer {
                    val r = q() * 14f * this.density
                    // On the tablet the photo sits whole in the band: blurred, its edges fade into the
                    // blurred copy behind (Decal) instead of showing as a box (Jorge's video, 4-nov).
                    renderEffect = if (r > 0.5f * this.density && android.os.Build.VERSION.SDK_INT >= 31) androidx.compose.ui.graphics.BlurEffect(r, r, if (wholeOnTablet) androidx.compose.ui.graphics.TileMode.Decal else androidx.compose.ui.graphics.TileMode.Clamp) else null
                },
                size = ArtSize.XL, shape = RoundedCornerShape(0.dp), transparentPlaceholder = true,
                // Faces are in the upper part: a crop keeps the top.
                alignment = androidx.compose.ui.BiasAlignment(0f, -0.6f),
                // Animated pictures in Jellyfin (an artist's «video») move here.
                animate = true,
                onPicture = readShape,
                spotId = artistId,
            )
            // The wide picture over the Jellyfin one, once it is there (until then, that one as always):
            // its small copy, then the big one over it (the same picture, sharper).
            if (wide != null) Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = wideFade.value
                    val r = q() * 14f * this.density
                    renderEffect = if (r > 0.5f * this.density && android.os.Build.VERSION.SDK_INT >= 31) androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp) else null
                },
            ) {
                val context = androidx.compose.ui.platform.LocalContext.current
                var bigShown by remember(wide) { mutableStateOf(false) }
                if (widePreview != null && !bigShown) coil3.compose.AsyncImage(
                    model = coil3.request.ImageRequest.Builder(context).data(widePreview).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = androidx.compose.ui.BiasAlignment(0f, APPLE_KEEP_TOP),
                    onSuccess = { wideShown = true },
                    modifier = Modifier.fillMaxSize(),
                )
                coil3.compose.AsyncImage(
                    model = coil3.request.ImageRequest.Builder(context).data(wide).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    // As the video's (Apple's pictures have the face near the middle: keeping the top
                    // showed Ana Mena's sky and hair).
                    alignment = androidx.compose.ui.BiasAlignment(0f, APPLE_KEEP_TOP),
                    onSuccess = { wideShown = true; bigShown = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Jorge, 4-nov: «si hay, en vez de la foto del artista que salga el vídeo banner», as
            // Galaxy's did: over the photo (its first frame shows meanwhile), still with «Reducir
            // movimiento» or the battery saver.
            if (video != null && !com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion && !com.rubengb.kalena.ui.components.rememberPowerSaveMode()) {
                com.rubengb.kalena.ui.artist.HeroVideo(video.url, aspect = if (tablet) 9f / 16f else 1f, keepTop = APPLE_KEEP_TOP)
            }
            // brightness(1 → 0.45)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = lerpF(0f, 0.55f, q()) }.background(Color.Black))
            Shade(scheme.surface, sides = false, right = false) { (foot.value - big) / headDp.value }
        }
        RefreshBox(onRefresh, refreshedWith) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = contentPadding, flingBehavior = headerSnapFling(list, range)) {
            item(key = "head") { Spacer(Modifier.fillMaxWidth().height(foot)) }
            item(key = "actions") {
                Column(Modifier.comesIn(open, 1, rise = false).padding(start = 24.dp, end = 24.dp, bottom = 10.dp).widthIn(max = 480.dp)) {
                    // «N álbumes · N singles y EPs», as Galaxy's (3.3.0).
                    if (summary != null) Text(summary, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ArtistButtons(name, favorite, onPlay, onShuffle, onMix, onFavorite, Modifier.padding(top = 16.dp))
                }
            }
            // «Canciones»: all the artist's songs, theirs and those they take part in, then the albums.
            // Under each, all its artists, as Spotify (Rubén, 12-nov, 17:19).
            if (topSongs.isNotEmpty()) {
                item(key = "top_h") { Box(Modifier.comesIn(open, 2).padding(start = 8.dp)) { MaterialShelfHead("Canciones") } }
                // As Galaxy's (Jorge, 11-nov): columns of four side by side; swipe for the next four,
                // the next column peeking in at the edge.
                item(key = "top") { Box(Modifier.comesIn(open, 3)) { SongColumns("top", topSongs, artistId, { it.artistLine }, onSong) } }
            }
            if (albums.isNotEmpty()) {
                item(key = "al_h") { Box(Modifier.comesIn(open, 5).padding(start = 8.dp)) { MaterialShelfHead("Álbumes") } }
                item(key = "al") {
                    FadingRow(Modifier.comesIn(open, 6), contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(albums, key = { it.id }) { a -> ArtistAlbumCard(a, onAlbum) }
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(collapseRoom(list, range))) }
        }
        }
        TopScrim { clamp01((q() - 0.85f) / 0.15f) }
        val pill = 1f - q()
        // White over the photo; the page's own colour once it has gone (white on the light theme's ground).
        val ink = lerp(scheme.onSurface, Color.White, clamp01((pill - 0.3f) / 0.4f))
        val overPhoto by remember(footPx, list) { androidx.compose.runtime.derivedStateOf { q() < 0.5f } }
        if (!tablet && overPhoto) LightStatusIcons()
        PageBar(onBack, ink, pill) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (menu.isNotEmpty()) Box {
                    BarIcon("more_vert", "Más opciones", ink, pill, { menuOpen = true })
                    MaterialMenu(menuOpen, { menuOpen = false }, menu, look = MenuLook.GROUPED)
                }
            }
        }
        // The travelling name, and the small photo beside its landing place.
        val pc = q()
        Layout(
            content = {
                // Whole, never «Sabrina Carpe…» (Rubén, 15-dic: «que se vean bien los nombres y no se
                // vean cortados»): a long name gets smaller until it fits on its line (down to 45 %),
                // as Apple Music; only a name too long even then keeps the «…».
                val size = lerpF(big, 16f, pc)
                androidx.compose.foundation.text.BasicText(
                    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    // With the logo shown, the name comes in as the header folds (and the logo goes).
                    modifier = Modifier.semantics { heading() }.graphicsLayer { alpha = 1f - nameOut() * (1f - clamp01((q() - 0.25f) / 0.35f)) },
                    style = TextStyle(
                        fontFamily = materialFamily, fontSize = size.sp, lineHeight = lerpF(big + 4f, 22f, pc).sp,
                        fontWeight = FontWeight(lerpF(800f, 600f, pc).roundToInt()), letterSpacing = lerpF(-0.5f, 0f, pc).sp, color = scheme.onSurface, // (Rubén, 24-dic: «el nombre en blanco, ahí color no»)
                    ),
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = minOf(size, maxOf(16f, size * 0.45f)).sp, maxFontSize = size.sp, stepSize = 0.5.sp),
                )
                Artwork(face, contentDescription = null, modifier = Modifier.size(32.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = name)
                if (logo != null) coil3.compose.AsyncImage(
                    model = coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(logo).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    onSuccess = { logoShown = true },
                    onError = { logoShown = false },
                )
            },
            modifier = Modifier.fillMaxSize().comesIn(open, 0, rise = false),
        ) { ms, c ->
            val cw = c.maxWidth.toFloat()
            val pad = 24.dp.toPx()
            val p = q()
            val nameP = ms[0].measure(Constraints(maxWidth = (cw - 48.dp.toPx()).roundToInt()))
            val faceP = ms[1].measure(Constraints.fixed(32.dp.roundToPx(), 32.dp.roundToPx()))
            // Where it lands: the group [photo 32 · 10 · name] centred in the bar.
            val slotW = minOf(nameP.width.toFloat(), cw - 120.dp.toPx() - 42.dp.toPx())
            val groupW = 32.dp.toPx() + 10.dp.toPx() + slotW
            val gx = cw / 2 - groupW / 2
            val barMid = inset + 28.dp.toPx()
            val slotCx = gx + 42.dp.toPx() + slotW / 2
            // Where it starts: at the left, over the foot of the photo, scrolling with the page.
            val startY = footPx - nameP.height - y().coerceAtMost(headPx * 2)
            val nx = lerpF(pad, slotCx - nameP.width / 2f, p)
            val ny = lerpF(startY, barMid - nameP.height / 2, p)
            val f = clamp01((p - 0.92f) / 0.08f)
            // The logo: up to 72 % of the width and 72 (tablet 96) high, standing on the name's place.
            val logoH = (if (tablet) 96.dp else 72.dp).roundToPx()
            val logoW = (cw * 0.72f).roundToInt().coerceAtMost(420.dp.roundToPx())
            val logoP = ms.getOrNull(2)?.measure(Constraints.fixed(logoW, logoH))
            layout(c.maxWidth, c.maxHeight) {
                logoP?.placeWithLayer(pad.roundToInt(), (startY + nameP.height - logoH).roundToInt()) {
                    alpha = logoUp() * (1f - clamp01(p / 0.35f))
                }
                nameP.place(nx.roundToInt(), ny.roundToInt())
                faceP.placeWithLayer(gx.roundToInt(), (barMid - 16.dp.toPx()).roundToInt()) { alpha = f; val s = lerpF(0.6f, 1f, f); scaleX = s; scaleY = s }
            }
        }
    }
}

/** Width / height of artists' photos already seen, by picture: the header has its shape at once. */
private val KNOWN_PHOTO_SHAPES = java.util.concurrent.ConcurrentHashMap<String, Float>()

/** Where Apple's pictures and videos are cut in the header, from -1 (the top) to 1: near the middle. */
private const val APPLE_KEEP_TOP = -0.2f

/**
 * An artist's songs as columns of four side by side (as Galaxy's, Jorge, 11-nov): swipe for the
 * next four, the next column peeking in at the edge. [below]: the line under each title.
 */
@Composable
internal fun SongColumns(key: String, songs: List<Song>, artistId: String?, below: (Song) -> String, onSong: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val pages = remember(songs) { songs.chunked(4) }
    // (Only which song plays: not every change of the player's state, a pause, a load…)
    val playerState = LocalAppContainer.current.player.state.collectAsStateWithLifecycle()
    val playing by remember { androidx.compose.runtime.derivedStateOf { playerState.value.current?.id } }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columnWidth = minOf(if (pages.size > 1) maxWidth - 40.dp else maxWidth, 480.dp)
        val pagerState = androidx.compose.foundation.pager.rememberPagerState { pages.size }
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            pageSize = androidx.compose.foundation.pager.PageSize.Fixed(columnWidth),
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top,
            key = { "${key}_page_$it" },
        ) { p ->
            Column(Modifier.width(columnWidth).padding(horizontal = 12.dp)) {
                pages[p].forEachIndexed { j, s ->
                    val i = p * 4 + j
                    var songMenuOpen by remember { mutableStateOf(false) }
                    val songMenu = rememberSongMenu(s, onArtistPage = artistId, pickable = false)
                    // No boxes (3.14.0), as an album's songs; the one that plays on its colour.
                    val now = s.id == playing
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (now) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                            .songRowClicks(onPlay = { onSong(i) }, onMenu = { songMenuOpen = true }).semantics { if (now) stateDescription = "Sonando" }.padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SongCover(s, now)
                        Column(Modifier.weight(1f).padding(start = 14.dp, end = 12.dp)) {
                            // Jorge, 10-nov: long names move instead of «…».
                            com.rubengb.kalena.ui.components.MarqueeText(s.title, MaterialTheme.typography.bodyLarge, if (now) LocalArtistText.current.takeOrElse { scheme.primary } else scheme.onSurface)
                            com.rubengb.kalena.ui.components.MarqueeText(below(s), MaterialTheme.typography.bodyMedium, scheme.onSurfaceVariant)
                        }
                        if (s.durationMs > 0) Text(com.rubengb.kalena.core.formatDuration(s.durationMs), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = scheme.onSurfaceVariant)
                        MaterialInPlaylistMark(s.id)
                        SongMenuButton(songMenu, songMenuOpen) { songMenuOpen = it }
                    }
                }
            }
        }
    }
}

/** The sort button of Material's lists (Biblioteca, a playlist): ⇅ and what it is, its menu under it. */
@Composable
internal fun MaterialSortButton(label: String, entries: List<MenuEntry>) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { open = true }.padding(start = 8.dp, end = 12.dp)
                .semantics { contentDescription = "Ordenar: $label" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MSym("swap_vert", size = 20.dp, tint = scheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
        }
        MaterialMenu(open, { open = false }, entries, fromRight = false, look = MenuLook.CHOICE)
    }
}

