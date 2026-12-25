package com.rubengb.kalena.ui.navigation

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.material.MaterialCollectionPage
import com.rubengb.kalena.ui.material.MaterialShots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Material's opening out of a card (Rubén, 9-nov: the window closes onto the page's cover and the
 * cover, the same picture all the way, travels into the card; the other way opening). The real
 * NavHost transitions for a card, the real album page; a cover of its own green, so it is found
 * in every frame: where it is, how big, and whether there is ever a second one (the card's own
 * while the page's travels).
 */
open class CardCoverShots : MaterialShots() {

    private class Frame(val ms: Long, val cover: android.graphics.Rect?, val greenBlobs: Int, val window: Float, val clean: Float = 1f, val copies: Int = 1)

    // (Blue-grey: no colour of the pink scheme. It was 0xFF2A2020, which the new Material's rows of
    // songs, on surfaceContainer, matched: the open page read as a third of it «Inicio».)
    private val home = Color(0xFF1C2638)

    private fun greenCover(): ArtworkRef {
        val f = java.io.File(out, "covers/zz_green.png").also { it.parentFile!!.mkdirs() }
        val b = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        b.eraseColor(android.graphics.Color.rgb(0, 230, 118))
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return ArtworkRef("zz_green", "t")
    }

    private fun isGreen(c: Int): Boolean {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        return g > 170 && r < 90 && b in 60..170
    }

    /** The green cover's box, how many separate green patches there are, and how much of the screen is not Inicio. */
    private fun frame(ms: Long): Frame {
        // (The first capture after the clock moves can miss what was just drawn, in Robolectric
        // only: the picture saved of that same frame has it. One to throw away.)
        compose.onRoot().captureToImage().asAndroidBitmap().recycle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val step = 4
        val w = bmp.width / step; val h = bmp.height / step
        val green = Array(h) { y -> BooleanArray(w) { x -> isGreen(bmp.getPixel(x * step, y * step)) } }
        var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var maxX = -1; var maxY = -1
        var notHome = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (green[y][x]) { minX = minOf(minX, x); minY = minOf(minY, y); maxX = maxOf(maxX, x); maxY = maxOf(maxY, y) }
            val c = bmp.getPixel(x * step, y * step)
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            if (kotlin.math.abs(r - 0x1C) + kotlin.math.abs(g - 0x26) + kotlin.math.abs(b - 0x38) > 24) notHome++
        }
        // Separate patches of green (4-neighbour flood fill on the sampled grid), each with its box.
        val seen = Array(h) { BooleanArray(w) }
        val patches = ArrayList<IntArray>() // size, x0, y0, x1, y1
        for (y in 0 until h) for (x in 0 until w) if (green[y][x] && !seen[y][x]) {
            var size = 0
            var x0 = x; var y0 = y; var x1 = x; var y1 = y
            val stack = ArrayDeque<Int>(); stack.add(y * w + x); seen[y][x] = true
            while (stack.isNotEmpty()) {
                val v = stack.removeLast(); size++
                val vy = v / w; val vx = v % w
                x0 = minOf(x0, vx); x1 = maxOf(x1, vx); y0 = minOf(y0, vy); y1 = maxOf(y1, vy)
                for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val nx = vx + dx; val ny = vy + dy
                    if (nx in 0 until w && ny in 0 until h && green[ny][nx] && !seen[ny][nx]) { seen[ny][nx] = true; stack.add(ny * w + nx) }
                }
            }
            if (size >= 6) patches += intArrayOf(size, x0, y0, x1, y1)
        }
        // A patch inside the biggest one's box (with a margin of a fifth of it, at least 3 cells) is
        // the same picture, split by what is drawn over it (on the tablet an artist's name cuts the
        // foot of their photo into pieces and the bar's scrim a line off its top); one elsewhere is
        // another cover (the card's, 28 cells wide, far off).
        val big = patches.maxByOrNull { it[0] }
        val blobs = if (big == null) 0 else 1 + patches.count { p ->
            if (p === big) return@count false
            val mx = maxOf(3, (big[3] - big[1]) / 5); val my = maxOf(3, (big[4] - big[2]) / 5)
            !(p[1] >= big[1] - mx && p[3] <= big[3] + mx && p[2] >= big[2] - my && p[4] <= big[4] + my)
        }
        // Another picture (a card's size or more, 32 dp and up), not slivers the name cuts off the foot of the photo.
        val minCopy = (32 * compose.onRoot().fetchSemanticsNode().layoutInfo.density.density / step).let { (it * it).toInt() }
        val copies = if (big == null) 0 else 1 + patches.count { p -> p !== big && p[0] >= minCopy && run {
            val mx = maxOf(3, (big[3] - big[1]) / 5); val my = maxOf(3, (big[4] - big[2]) / 5)
            !(p[1] >= big[1] - mx && p[3] <= big[3] + mx && p[2] >= big[2] - my && p[4] <= big[4] + my)
        } }
        // How much of the middle of the green box (a quarter in from each side) is the green picture:
        // the card's own picture flying is all green; the page's header flying instead has the
        // artist's name and its shade there.
        var inGreen = 0; var inAll = 0
        if (maxX >= 0) {
            val qx = (maxX - minX) / 4; val qy = (maxY - minY) / 4
            for (y in minY + qy..maxY - qy) for (x in minX + qx..maxX - qx) { inAll++; if (green[y][x]) inGreen++ }
        }
        // The new album page (3.13.15): its foot dissolves into the page, so the green ends before the
        // cover does; it is square, so its height goes by its width.
        if (dissolves && maxX >= 0) maxY = maxOf(maxY, minY + (maxX - minX))
        val f = Frame(ms, if (maxX < 0) null else android.graphics.Rect(minX * step, minY * step, (maxX + 1) * step, (maxY + 1) * step), blobs, notHome.toFloat() / (w * h), if (inAll == 0) 1f else inGreen.toFloat() / inAll, copies)
        bmp.recycle()
        return f
    }

    private val artistList = androidx.compose.foundation.lazy.LazyListState()
    /** The page as the app has it: in [com.rubengb.kalena.ui.material.ArtistColours], the tablet's photo its backdrop. */
    private var realArtist = false
    /** An artist with no photo of their own in Jellyfin (Kalena finds one by name): the page has no picture of theirs. */
    private var noPhoto = false
    private var wideToo: String? = null
    /** The page's id written another way than the card's (as Jellyfin may: with or without dashes). */
    private var pageId = "zz_green"

    /** Whether Inicio's tile is laid out (the page behind composes as the gesture starts, not all at once). */
    private var tileShown by androidx.compose.runtime.mutableStateOf(true)
    /** The same album a second time on Inicio, far from the tile (another row). */
    private var twin = false

    /** Where the twin is down the page (below the screen: laid out, not drawn, out of the frames' sums). */
    private var twinY = 640.dp

    /** The tile has its name to the right of the cover, tappable too (a row of «Buscar»). */
    private var named = false

    /** The tile is a playlist's big card: Kalena's frame, K and name over it (Jorge's video of 23-nov). */
    private var marked = false
    /** That card bigger than the page's header cover (a phone's one-column Playlists, Jorge's video of 25-nov). */
    private var bigCard = false
    private val cardX get() = if (bigCard) 24 else 200
    private val cardY get() = if (bigCard) 120 else 420
    private val cardW get() = if (bigCard) 360 else 160
    private val tileDp get() = if (marked) cardW else 56

    /** The pages' [CardTransform], to see where a page opened from. */
    private var shownTransform: CardTransform? = null

    /** The most a flying picture may grow in its first frame off the card (see [checkFlight]). */
    protected open val gentleStart = 1.10f

    /** How Kalena lays the screens out: the phone's here, a tablet's in [CardCoverTabletShots]. */
    protected open val layoutClass = LayoutClass.COMPACT
    /** The new Material's trial shown (Rubén's brief of 15-nov, 0.1): which album layout on a tablet held sideways. */
    protected open val trial = CiderTrial()

    /** Room under the artist's page to scroll it; with the photo on the left its texts stand on that room, as over the real bar. */
    private var longArtist = false
    private val artistRoom get() = if (!longArtist && com.rubengb.kalena.ui.material.splitScreen(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.configuration)) 140.dp else 2400.dp

    /** The page opening is the album's ([com.rubengb.kalena.ui.material.MaterialAlbumPage]). */
    private var dissolves = false

    private fun scene(artist: Boolean = false, onReady: (NavHostController, OnBackPressedDispatcher) -> Unit) {
        dissolves = !artist
        // A slow test machine is not a slow tap (see tapFreshMs).
        tapFreshMs = 60_000L
        fakeServerCovers()
        val green = greenCover()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            val nav = rememberNavController()
            val transform = remember { CardTransform() }.also { shownTransform = it }
            val navigator = remember(nav) { AppNavigator(nav) {} }
            remember { onReady(nav, dispatcher); 0 }
            fun intoCard(l: androidx.navigation.NavBackStackEntry, b: androidx.navigation.NavBackStackEntry) = transform.backIntoCard(l, b)
            val popEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = { EnterTransition.None }
            val popExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
                if (intoCard(initialState, targetState)) ExitTransition.None else fadeOut()
            }
            CompositionLocalProvider(LocalArtSpots provides transform, LocalNavigator provides navigator, LocalLayoutClass provides layoutClass, LocalCiderTrial provides trial) {
                NavHost(
                    nav, startDestination = HomeRoute, modifier = Modifier.cardTaps(transform),
                    // As MainScaffold: asking it is what records the card the page opens from.
                    enterTransition = { transform.opensFromCard(initialState, targetState); EnterTransition.None },
                    exitTransition = { fadeOut(tween(CARD_OPEN_MS), targetAlpha = 1f) },
                    popEnterTransition = popEnter, popExitTransition = popExit,
                    predictivePopEnterTransition = { _ -> popEnter() },
                    predictivePopExitTransition = { _ -> popExit() },
                ) {
                    composable<HomeRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            Box(Modifier.fillMaxSize().background(home)) {
                                if (twin) Artwork(green, contentDescription = null, modifier = Modifier.offset(24.dp, twinY).size(56.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
                                // Another cover of Inicio (laid out from the start).
                                Artwork(ArtworkRef("zz_other", "t"), contentDescription = null, modifier = Modifier.offset(24.dp, 420.dp).size(56.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
                                if (tileShown)
                                // A tile of «accesos rápidos»: a 56 cover with 8 corners.
                                if (artist && noPhoto) Artwork(null, contentDescription = null, modifier = Modifier.offset(232.dp, 420.dp).size(56.dp).clickable { nav.navigate(ArtistRoute("zz_green")) }, size = ArtSize.SMALL, shape = androidx.compose.foundation.shape.CircleShape, monogram = "Céline Dion", spotId = "zz_green")
                                else if (artist) Artwork(green, contentDescription = null, modifier = Modifier.offset(232.dp, 420.dp).size(56.dp).clickable { nav.navigate(ArtistRoute("zz_green")) }, size = ArtSize.SMALL, shape = androidx.compose.foundation.shape.CircleShape)
                                else if (marked) Box(Modifier.offset(cardX.dp, cardY.dp).size(cardW.dp, (cardW + 60).dp)) {
                                    com.rubengb.kalena.ui.material.CoverCard(
                                        title = "", subtitle = "61 canciones", pinned = false, downloaded = false,
                                        cover = { m -> Artwork(green, contentDescription = null, modifier = m, size = ArtSize.MEDIUM, shape = RoundedCornerShape(20.dp), mark = com.rubengb.kalena.ui.components.CoverMark("RadioFest", alwaysName = true)) },
                                        onOpen = { nav.navigate(PlaylistRoute("zz_green")) }, onLong = null, onMore = {}, more = false,
                                        tint = Color(0xFF6B6440),
                                    ) {}
                                }
                                else Artwork(green, contentDescription = null, modifier = Modifier.offset(232.dp, 420.dp).size(56.dp).clickable { nav.navigate(AlbumRoute("zz_green")) }, size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
                                // Its name, to the right of the cover (110 wide), opens it too.
                                if (named) Box(Modifier.offset(288.dp, 420.dp).size(110.dp, 56.dp).clickable { nav.navigate(AlbumRoute("zz_green")) })
                            }
                        }
                    }
                    composable<ArtistRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            CardPage(entry, nav, transform) {
                                if (noPhoto) com.rubengb.kalena.ui.material.MaterialArtistPage(
                                    name = "Céline Dion", photo = null, face = null, topSongs = emptyList(), albums = emptyList(), favorite = false,
                                    onBack = { nav.popBackStack() }, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                                    contentPadding = PaddingValues(bottom = artistRoom), listState = artistList, artistId = pageId,
                                    wide = wideToo,
                                ) else
                                if (realArtist) com.rubengb.kalena.ui.material.ArtistColours(green, logo = null) {
                                com.rubengb.kalena.ui.material.MaterialArtistPage(
                                    name = "Céline Dion", photo = green.copy(type = "Backdrop"), face = green, topSongs = emptyList(), albums = emptyList(), favorite = false,
                                    onBack = { nav.popBackStack() }, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                                    contentPadding = PaddingValues(bottom = artistRoom), listState = artistList,
                                )
                                } else
                                com.rubengb.kalena.ui.material.MaterialArtistPage(
                                    name = "Céline Dion", photo = green, face = green, topSongs = emptyList(), albums = emptyList(), favorite = false,
                                    onBack = { nav.popBackStack() }, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                                    contentPadding = PaddingValues(bottom = artistRoom), listState = artistList,
                                )
                            }
                        }
                    }
                    composable<AlbumRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            CardPage(entry, nav, transform) {
                                com.rubengb.kalena.ui.material.MaterialAlbumPage(
                                    title = "One Heart", who = "Céline Dion", meta = "Álbum · 2003", cover = green,
                                    songs = listOf(song("I Drove All Night", "Céline Dion")), onBack = { nav.popBackStack() }, onPlay = {}, onShuffle = {}, onWho = null,
                                    menu = emptyList(), contentPadding = PaddingValues(bottom = 120.dp),
                                )
                            }
                        }
                    }
                    composable<PlaylistRoute> { entry ->
                        CompositionLocalProvider(LocalEntryId provides entry.id) {
                            CardPage(entry, nav, transform) {
                                com.rubengb.kalena.ui.material.MaterialAlbumPage(
                                    title = "One Heart", who = "Céline Dion", meta = "Álbum · 2003", cover = green,
                                    songs = listOf(song("I Drove All Night", "Céline Dion")), onBack = { nav.popBackStack() }, onPlay = {}, onShuffle = {}, onWho = null,
                                    menu = emptyList(), contentPadding = PaddingValues(bottom = 120.dp), playlist = true,
                                )
                            }
                        }
                    }
                }
            }
        }
        repeat(10) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(50) }
    }

    private fun open() {
        // The finger on the tile's cover, as in the app (its spot records where it went down).
        val x = if (marked) cardX + cardW / 2 else 232 + 28
        val y = (if (marked) cardY else 420) + tileDp / 2
        compose.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(x.dp.toPx(), y.dp.toPx())); up() }
    }

    private fun record(name: String, frames: Int): List<Frame> {
        val list = ArrayList<Frame>()
        val audit = com.rubengb.kalena.ui.FrameAudit(24)
        for (i in 0 until frames) {
            compose.mainClock.advanceTimeBy(16)
            list += frame(i * 16L)
            compose.onRoot().captureToImage().asAndroidBitmap().let { audit.add(it); it.recycle() }
            if (System.getProperty("shots") != null) shot("%s_%03d".format(name, i))
            if (i % 20 == 0) System.gc()
        }
        java.io.File(out, "$name.txt").writeText(list.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} window=${"%.3f".format(f.window)}" })
        val blinks = audit.blinks()
        java.io.File(out, "${name}_${layoutClass}_blinks.txt").writeText(blinks.joinToString("\n"))
        // Nothing blinks on the way (Rubén, 12-nov, 23:04: the audit of every animation).
        assertTrue("$name: blinks: $blinks", blinks.isEmpty())
        return list
    }

    /**
     * [skipFirst]: the first frame after the tap (Robolectric's capture misses it even after one
     * thrown away; the picture saved of it, cover_open_000, has the card's cover in place).
     * [maxMove]: how far (share of the screen) the cover may move from one frame to the next.
     */
    private fun checkJourney(name: String, all: List<Frame>, skipFirst: Boolean = false, maxMove: Double = 0.11, overlaysFrom: Float = 2f) {
        // Recording a video with a real photo (-Pphoto): its colours are not the green measured.
        if (System.getProperty("photo") != null) return

        val frames = if (skipFirst) all.drop(1) else all
        val covers = frames.mapNotNull { it.cover }
        assertTrue("$name: the cover is there in every frame (without: ${frames.withIndex().filter { it.value.cover == null }.map { it.index }})", frames.all { it.cover != null })
        // Never two covers at once (the card's own is hidden while the page's travels).
        // ([overlaysFrom]: once the window is that open, a page's own overlays split its picture.)
        assertTrue("$name: never two covers: ${frames.filter { it.greenBlobs > 1 && it.window < overlaysFrom }.map { it.ms }}", frames.all { it.greenBlobs <= 1 || it.window >= overlaysFrom })
        // It moves smoothly: from one frame to the next its middle moves less than 11 % of the screen
        // (the journey's fastest frames: about 800 px in 300 ms)
        // and its size changes by less than 12 %.
        val w = compose.onRoot().captureToImage().width.toFloat()
        for (k in 1 until covers.size) {
            val a = covers[k - 1]; val b = covers[k]
            val move = kotlin.math.hypot((b.exactCenterX() - a.exactCenterX()).toDouble(), (b.exactCenterY() - a.exactCenterY()).toDouble())
            assertTrue("$name: jump at frame $k: ${a.flattenToString()} → ${b.flattenToString()}", move < maxMove * w)
            // Its size changes by less than 12 % of its biggest a frame (growing from 56 to 260 the
            // change is large against the small one, not against what it becomes).
            val biggest = covers.maxOf { it.width() }
            if (maxMove < 1.0) assertTrue("$name: size jump at frame $k: ${a.width()} → ${b.width()}", kotlin.math.abs(b.width() - a.width()) < 0.12f * biggest + 8)
        }
    }

    @Test fun backIntoTheCard() {
        var nav: NavHostController? = null
        scene { n, _ -> nav = n }
        open()
        val opening = record("cover_open", 50)
        checkJourney("opening", opening, skipFirst = true)
        assertTrue("open: the page fills the screen", opening.last().window > 0.9f)
        compose.runOnIdle { nav!!.popBackStack() }
        val closing = record("cover_close", 40)
        checkJourney("closing", closing)
        // It ends in the card: the cover where the tile's is, the page gone.
        val end = closing.last()
        assertTrue("closing ends in the card: ${end.cover?.flattenToString()} window ${end.window}", end.window < 0.1f && end.cover!!.width() < 0.3f * compose.onRoot().captureToImage().width)
    }

    @Test fun gestureIntoTheCard() {
        var dispatcher: OnBackPressedDispatcher? = null
        scene { _, d -> dispatcher = d }
        open()
        repeat(50) { compose.mainClock.advanceTimeBy(16) }
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        val frames = ArrayList<Frame>()
        for (k in 0..45) {
            val p = k * 0.02f
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16)
            frames += frame(k * 16L)
            if (System.getProperty("shots") != null && k % 3 == 0) shot("cover_gesture_%02d".format(k))
            if (k % 20 == 0) System.gc()
        }
        java.io.File(out, "cover_gesture.txt").writeText(frames.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} window=${"%.3f".format(f.window)}" })
        checkJourney("gesture", frames, skipFirst = true)
        // Let go halfway: it opens again, smoothly, to the whole page.
        compose.runOnIdle { dispatcher!!.dispatchOnBackCancelled() }
        val back = (0 until 30).map { compose.mainClock.advanceTimeBy(16); frame(it * 16L) }
        java.io.File(out, "cover_cancel.txt").writeText(back.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} window=${"%.3f".format(f.window)}" })
        // Let go, it opens again on Kalena's own way, as smoothly as the rest.
        checkJourney("cancelled", back)
        assertTrue("cancelled: whole page again", back.last().window > 0.9f)
    }

    /**
     * Jorge's video of 23-nov: a playlist's card, the back gesture held almost all the way: the
     * picture sat on the card without Kalena's K and name (and a dark halo round it), and they
     * popped in as it landed. Now it carries them: the held frame and the landed one alike.
     */
    @Test fun gestureHeldOnAPlaylistCard() {
        marked = true
        var dispatcher: OnBackPressedDispatcher? = null
        scene { _, d -> dispatcher = d }
        open()
        repeat(60) { compose.mainClock.advanceTimeBy(16); if (it % 5 == 0 && it < 40) shot("playlist_open_%02d".format(it)) }
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        for (k in 0..47) {
            val p = (k * 0.02f).coerceAtMost(0.94f)
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16)
            if (k % 6 == 0) shot("playlist_back_gesture_%02d".format(k))
        }
        // Held there a while, as in the video.
        repeat(40) { compose.mainClock.advanceTimeBy(16) }
        shot("playlist_back_held")
        val held = compose.onRoot().captureToImage().asAndroidBitmap()
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        repeat(60) { compose.mainClock.advanceTimeBy(16); if (it % 4 == 0 && it < 24) shot("playlist_back_release_%02d".format(it)) }
        shot("playlist_back_landed")
        val landed = compose.onRoot().captureToImage().asAndroidBitmap()
        // The card round the picture moves with it: held, the picture sits in the card as it
        // does landed (the same margins, as parts of the card's width). Before, the card stood
        // still and the picture, a little smaller, left an empty grey ring in it.
        fun box(bmp: android.graphics.Bitmap, match: (Int) -> Boolean): android.graphics.Rect? {
            var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE; var x1 = -1; var y1 = -1
            for (y in 0 until bmp.height step 2) for (x in 0 until bmp.width step 2) if (match(bmp.getPixel(x, y))) {
                x0 = minOf(x0, x); y0 = minOf(y0, y); x1 = maxOf(x1, x); y1 = maxOf(y1, y)
            }
            return if (x1 < 0) null else android.graphics.Rect(x0, y0, x1, y1)
        }
        val tint = { c: Int -> kotlin.math.abs(((c shr 16) and 0xFF) - 0x6B) + kotlin.math.abs(((c shr 8) and 0xFF) - 0x64) + kotlin.math.abs((c and 0xFF) - 0x40) < 30 }
        fun margins(bmp: android.graphics.Bitmap): List<Float> {
            val card = box(bmp, tint)!!; val pic = box(bmp, ::isGreen)!!
            val w = card.width().toFloat()
            return listOf((pic.left - card.left) / w, (card.right - pic.right) / w, (pic.top - card.top) / w)
        }
        val mh = margins(held); val ml = margins(landed)
        java.io.File(out, "playlist_back_held.txt").writeText("held=$mh landed=$ml")
        for (i in mh.indices) assertTrue("held, the picture sits in its card as landed: $mh vs $ml", kotlin.math.abs(mh[i] - ml[i]) < 0.025f)
    }

    /**
     * Jorge's video of 25-nov («las esquinas siguen mal»): a phone's Playlists, one card a row,
     * bigger than the page's header cover. Going back with the gesture, the picture was clipped
     * rounder than its frame: the frame lost its corners and the page showed in a crescent there.
     * Now, all the way, walking in from the frame's corner the first thing met is the frame.
     */
    @Test fun aBigPlaylistCardKeepsItsFramesCorners() {
        marked = true; bigCard = true
        var dispatcher: OnBackPressedDispatcher? = null
        scene { _, d -> dispatcher = d }
        open()
        repeat(60) { compose.mainClock.advanceTimeBy(16) }
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        // The frame's colour (light, of the picture's hue, over it): never the green picture (red 0).
        val pale = { c: Int -> ((c shr 16) and 0xFF) > 60 && ((c shr 8) and 0xFF) > 150 && (c and 0xFF) > 100 }
        val report = StringBuilder()
        val bad = ArrayList<String>()
        var checked = 0
        for (k in 0..47) {
            val p = (k * 0.02f).coerceAtMost(0.94f)
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16)
            if (k % 3 != 0) continue
            if (System.getProperty("shots") != null) shot("playlist_big_gesture_${javaClass.simpleName}_%02d".format(k))
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            val w = bmp.width; val h = bmp.height
            val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
            bmp.recycle()
            // The picture's box, then the frame's top-left corner near it (the K is top-right, the
            // name bottom-left): only around the picture, not the page's bar or title.
            var gx0 = w; var gy0 = h; var gx1 = -1; var gy1 = -1
            for (y in 0 until h step 2) for (x in 0 until w step 2) if (isGreen(px[y * w + x])) { gx0 = minOf(gx0, x); gy0 = minOf(gy0, y); gx1 = maxOf(gx1, x); gy1 = maxOf(gy1, y) }
            if (gx1 < 0) { report.append("k=$k no picture\n"); continue }
            var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE
            for (y in maxOf(0, gy0 - 24)..minOf(h - 1, (gy0 + gy1) / 2)) for (x in maxOf(0, gx0 - 24)..minOf(w - 1, (gx0 + gx1) / 2)) if (pale(px[y * w + x])) { x0 = minOf(x0, x); y0 = minOf(y0, y) }
            if (x0 == Int.MAX_VALUE) { report.append("k=$k no frame (picture $gx0,$gy0)\n"); continue }
            // Walk in from the frame's box corner on the diagonal: the frame first, then the picture.
            // And on the way there no dark of the card's hole (its placeholder, reddish dark here)
            // between the card round it and the frame: the picture as round as the hole.
            val hole = { c: Int -> val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF; r > b + 8 && r + g + b < 200 }
            var met = "nothing"
            var dark = 0
            for (d in 0 until minOf(200, w - x0, h - y0)) {
                val c = px[(y0 + d) * w + x0 + d]
                if (pale(c)) { met = "frame"; break }
                // The picture itself (bright), not the edge where the page's dark green behind
                // blends into the frame (34b36d on the tablet: measured 25-nov, the frame intact).
                if (isGreen(c) && ((c shr 8) and 0xFF) > 205) { met = "picture"; break }
                if (hole(c)) dark++
            }
            val trail = (0 until minOf(14, w - x0, h - y0)).joinToString(" ") { d -> "%06x".format(px[(y0 + d) * w + x0 + d] and 0xFFFFFF) }
            if (met != "frame") report.append("  diagonal: $trail\n")
            if (met == "frame" && dark > 2) met = "frame after the hole's dark ($dark px)"
            // The picture first: its frame cut off at the corner. Nothing (fading as the page
            // opens): not counted.
            if (met == "frame") checked++
            report.append("k=$k corner=($x0,$y0) picture=($gx0,$gy0) met=$met\n")
            if (met == "picture" || met.startsWith("frame after")) bad += "k=$k"
        }
        java.io.File(out, "playlist_big_corners_${javaClass.simpleName}.txt").writeText(report.toString())
        assertTrue("the frame was found in too few frames ($checked)\n$report", checked >= 4)
        assertTrue("the frame's corner is cut off at $bad\n$report", bad.isEmpty())
    }

    /**
     * Rubén's video of 11-nov, 01:05: the back gesture from a page opened out of a card, several
     * times in a row: every other time the page faded over Inicio instead of going into its card.
     * Each time: the cover in every frame, into the card.
     */
    @Test fun gestureIntoTheCardEveryTime() {
        var dispatcher: OnBackPressedDispatcher? = null
        scene { _, d -> dispatcher = d }
        for (round in 1..4) {
            open()
            repeat(50) { compose.mainClock.advanceTimeBy(16) }
            compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
            val frames = ArrayList<Frame>()
            for (k in 0..20) {
                val p = k * 0.03f
                compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
                compose.mainClock.advanceTimeBy(16)
                frames += frame(k * 16L)
            }
            compose.runOnIdle { dispatcher!!.onBackPressed() }
            repeat(40) { compose.mainClock.advanceTimeBy(16); frames += frame(0L) }
            java.io.File(out, "cover_gesture_round$round.txt").writeText(frames.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} window=${"%.3f".format(f.window)}" })
            checkJourney("round $round", frames, skipFirst = true)
            val end = frames.last()
            assertTrue("round $round ends in the card: ${end.cover?.flattenToString()} window ${end.window}", end.window < 0.1f && end.cover!!.width() < 0.3f * compose.onRoot().captureToImage().width)
            repeat(30) { compose.mainClock.advanceTimeBy(16) }
        }
    }

    /**
     * The same, when the page behind is laid out bit by bit as the gesture starts: its other covers
     * there, the card not yet (what the video of 01:05 shows every other time: the page faded over
     * Inicio). It goes into the card all the same.
     */
    @Test fun gestureIntoTheCardLaidOutLate() {
        var dispatcher: OnBackPressedDispatcher? = null
        scene { _, d -> dispatcher = d }
        open()
        repeat(50) { compose.mainClock.advanceTimeBy(16) }
        tileShown = false
        compose.mainClock.advanceTimeBy(16)
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        val frames = ArrayList<Frame>()
        for (k in 0..20) {
            val p = k * 0.03f
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            if (k == 3) tileShown = true
            compose.mainClock.advanceTimeBy(16)
            frames += frame(k * 16L)
        }
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        repeat(40) { compose.mainClock.advanceTimeBy(16); frames += frame(0L) }
        java.io.File(out, "cover_gesture_late.txt").writeText(frames.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} window=${"%.3f".format(f.window)}" })
        checkJourney("late", frames, skipFirst = true)
        val end = frames.last()
        assertTrue("ends in the card: ${end.cover?.flattenToString()} window ${end.window}", end.window < 0.1f && end.cover!!.width() < 0.3f * compose.onRoot().captureToImage().width)
    }

    /** An artist: from their circle to their photo across the top, and back into the circle. */
    /**
     * Rubén, 12-nov, 22:03 («hay que optimizar bien lo de las imágenes y las animaciones en tablet»).
     * While the picture flies on its own (a square, the card's shape), it is the card's picture,
     * clean: measured on the tablet, the page's header flew instead, the artist's name and its shade
     * on it. And it grows by about the same factor every frame: going by pixels it grew 22 % in its
     * first frame off the card and 3 % in its last (the tablet's photo is 7.5 times the card).
     * [frames] in the opening's order (a closing reversed).
     */
    /** On a tablet held sideways the artist's photo is now 589 across, 10.5 times its card (it was 260): 17.2 % at most, measured 25-dic, as the album in the same place. */
    protected open val most get() = if (dissolves || layoutClass != LayoutClass.EXPANDED) 1.16f else 1.18f
    private fun checkFlight(name: String, frames: List<Frame>) {
        if (System.getProperty("photo") != null) return
        val flying = frames.filter { f -> f.cover != null && kotlin.math.abs(f.cover.width() - f.cover.height()) < 0.06f * f.cover.width() + 8 && f.window < 0.3f }
        assertTrue("$name: it flies (${flying.size} frames)", flying.size >= 6)
        for (f in flying) assertTrue("$name: only the card's picture flies, at ${f.ms} ms: ${"%.2f".format(f.clean)} of its middle is it (${f.cover?.flattenToString()})", f.clean > 0.97f)
        val widths = flying.map { it.cover!!.width().toFloat() }.zipWithNext().filter { (a, b) -> b != a }
        assertTrue("$name: it grows", widths.isNotEmpty())
        val first = widths.first().let { (a, b) -> b / a }
        assertTrue("$name: it leaves the card gently: ${"%.3f".format(first)} in its first frame", first < gentleStart)
        for ((a, b) in widths) assertTrue("$name: it grows by at most ${((most - 1) * 100).toInt()} % a frame: $a → $b", b / a < most)
    }

    @Test fun artistIntoTheCircle() {
        var nav: NavHostController? = null
        scene(artist = true) { n, _ -> nav = n }
        open()
        val opening = record("cover_artist_open", 45)
        // (The artist's header draws its bar's scrim, its icons and their name over the photo: the
        // green measured is split by them and grows where the scrim fades into the card's clean
        // picture, so here the journey's smoothness is the album's, measured above; checked: the
        // cover always there, never two while it travels, and the end in the circle.)
        checkJourney("artist opening", opening, skipFirst = true, maxMove = 1.0, overlaysFrom = 0.05f)
        compose.runOnIdle { nav!!.popBackStack() }
        val closing = record("cover_artist_close", 45)
        checkJourney("artist closing", closing, maxMove = 1.0, overlaysFrom = 0.05f)
        checkFlight("artist opening", opening)
        checkFlight("artist closing", closing.reversed())
        val end = closing.last()
        if (System.getProperty("photo") == null) assertTrue("artist closing ends in the circle: ${end.cover?.flattenToString()} window ${end.window}", end.window < 0.1f && end.cover!!.width() < 0.3f * compose.onRoot().captureToImage().width)
    }

    /**
     * Rubén's video of 16-dic, 01:21 (tablet, Ana Mena from a tile of Inicio): holding the back
     * gesture on an artist's page, a small copy of their photo, the card's size, sat at the top of
     * the page over the big one, and stayed there while the finger moved. Only one picture.
     */
    @Test fun artistGestureHeldAsInTheApp() { realArtist = true; artistGestureHeld() }

    @Test fun artistWithNoPhotoGestureHeld() {
        noPhoto = true
        // As on Rubén's server: Jellyfin has no photo on this artist's card, Kalena finds one by
        // their name (another card of theirs: another id), green as the rest of this test.
        val f = java.io.File(out, "covers/zz_green_byname.png").also { it.parentFile!!.mkdirs() }
        val b = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        b.eraseColor(android.graphics.Color.rgb(0, 230, 118))
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val byName = container.artistPhotoByName
        val known = byName.javaClass.getDeclaredField("known").apply { isAccessible = true }.get(byName) as java.util.concurrent.ConcurrentHashMap<String, Any>
        val result = Class.forName("com.rubengb.kalena.data.artwork.ArtistPhotoByName\$Result").getDeclaredConstructor(ArtworkRef::class.java).apply { isAccessible = true }
        for (k in listOf("céline dion", "b:céline dion")) known[k] = result.newInstance(ArtworkRef("zz_green_byname", "t"))
        artistGestureHeld()
    }

    /** Rubén's video of 17-dic: whatever the header's id, the card's picture flies into the header, no small copy on top. */
    @Test fun artistWithAnotherIdGestureHeld() {
        pageId = "zz_gr-een"
        artistWithNoPhotoGestureHeld()
    }

    @Test fun artistGestureHeld() {
        var dispatcher: OnBackPressedDispatcher? = null
        var nav: NavHostController? = null
        scene(artist = true) { n, d -> nav = n; dispatcher = d }
        open()
        repeat(60) { compose.mainClock.advanceTimeBy(16) }
        // The page has its header picture for the way back (without one, a small copy of the card's
        // picture stood at the top over it).
        val page = compose.runOnIdle { nav!!.currentBackStackEntry!!.id }
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        val frames = ArrayList<Frame>()
        for (k in 0..40) {
            val p = minOf(k, 30) * 0.02f
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16)
            frames += frame(k * 16L)
            if (System.getProperty("shots") != null && k % 4 == 0) shot("artist_gesture_${layoutClass}${if (realArtist) "_app" else if (noPhoto) "_sinfoto" else ""}_%02d".format(k))
            if (k % 20 == 0) System.gc()
        }
        java.io.File(out, "artist_gesture_${layoutClass}${if (realArtist) "_app" else if (noPhoto) "_sinfoto" else ""}.txt").writeText(frames.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} copies=${f.copies} window=${"%.3f".format(f.window)}" })
        assertTrue("the page's header picture is known", compose.runOnIdle { shownTransform!!.heroSpot(page, "zz_green") } != null)
        if (System.getProperty("photo") != null) return
        assertTrue("held: the photo is there: ${frames.filter { it.cover == null }.map { it.ms }}", frames.all { it.cover != null })
        assertTrue("held: never a second copy of the photo: ${frames.filter { it.copies > 1 }.map { it.ms }}", frames.all { it.copies <= 1 })
        compose.runOnIdle { dispatcher!!.dispatchOnBackCancelled() }
        val back = (0 until 40).map { compose.mainClock.advanceTimeBy(16); frame(it * 16L) }
        assertTrue("cancelled: never a second copy: ${back.filter { it.copies > 1 }.map { it.ms }}", back.all { it.copies <= 1 })
        assertTrue("cancelled: whole page again", back.last().window > 0.9f)
    }

    /**
     * Rubén's video of 11-nov, 15:47: opening an artist, a dark box grew out of the tile with no
     * photo in it and the photo came at the end. The card's picture is there (drawn); asked again
     * it is not (an artist's photo asked without its tag is not kept on disk, Apple's comes a while
     * later): here the server stops answering for it once the card has drawn it. The same picture
     * must travel all the way and stay in the header until the page's own comes.
     */
    @Test fun artistOpensWithTheCardsPictureWhileItsOwnIsComing() {
        scene(artist = true) { _, _ -> }
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.intercept.Interceptor { chain ->
                    if ((chain.request.data as? String)?.contains("zz_green") == true) kotlinx.coroutines.awaitCancellation()
                    chain.proceed()
                })
            }.build(),
        )
        open()
        val opening = record("cover_artist_slow", 45)
        checkJourney("artist opening, its photo slow", opening, skipFirst = true, maxMove = 1.0, overlaysFrom = 0.05f)
        val w = compose.onRoot().captureToImage().width
        val end = opening.last()
        // The phone's header is the photo across; the tablet's (3.2.5, Jorge 17-nov), the photo whole
        // in a circle 62 % of its 420 band (260).
        val d = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        val wide = if (layoutClass == LayoutClass.COMPACT) 0.8f * w else 240 * d
        assertTrue("the header shows the photo at the end: ${end.cover?.flattenToString()}", end.cover != null && end.cover.width() > wide)
    }

    /**
     * Rubén's video of 11-nov, 18:54 (tablet): «Romance» in «Redescubre» and in «Sin estrenar»;
     * opening one, both covers hid, and it looked like the cover flew out of two places. Only the
     * one tapped hides: the other is drawn all the way (until the page grows over it), opening and
     * going back.
     */
    @Test fun theSameAlbumTwiceOnlyTheOneTappedHides() {
        twin = true
        var dispatcher: androidx.activity.OnBackPressedDispatcher? = null
        scene { _, d -> dispatcher = d }
        val d = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        fun twinShown(): Boolean {
            val img = compose.onRoot().captureToImage().asAndroidBitmap()
            val c = img.getPixel(((24 + 28) * d).toInt(), ((640 + 28) * d).toInt())
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            return g > 120 && g > r + 40 && g > b + 40
        }
        assertTrue("the twin is there before", twinShown())
        open()
        // Opening: until the page reaches it, it stays.
        val opening = (0 until 6).map { compose.mainClock.advanceTimeBy(16); twinShown() }
        assertTrue("opening, the other cover of the album stays: $opening", opening.drop(1).all { it })
        compose.mainClock.advanceTimeBy(1_500)
        compose.runOnUiThread { dispatcher!!.onBackPressed() }
        val back = (0 until 40).map { compose.mainClock.advanceTimeBy(16); twinShown() }
        // Going back: once the page has shrunk off it, it is there every frame to the end.
        val from = back.indexOfFirst { it }
        assertTrue("going back, it shows: $back", from >= 0 && back.drop(from).all { it })
        assertTrue("going back, it shows before the cover lands (the page off it): $back", from < 30)
    }

    /**
     * Rubén, 12-nov, 14:07: «quiero que siempre que use el gesto ir hacia atrás haga el vuelo si
     * hay una imagen». A page opened without a card (from the player, a menu: here, with no tap)
     * goes back into the cover of it on the page below, as one opened out of it.
     */
    @Test fun backWithTheGestureFliesEvenIfItDidNotOpenFromTheCard() {
        var nav: NavHostController? = null
        var dispatcher: OnBackPressedDispatcher? = null
        scene { n, d -> nav = n; dispatcher = d }
        val d = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        compose.runOnIdle { nav!!.navigate(AlbumRoute("zz_green")) }
        repeat(60) { compose.mainClock.advanceTimeBy(16) }
        val entry = compose.runOnIdle { nav!!.currentBackStackEntry!!.id }
        assertTrue("it opened without a card", shownTransform!!.origins[entry] == null)
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        val frames = ArrayList<Frame>()
        for (k in 0..45) {
            val p = k * 0.02f
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16)
            frames += frame(k * 16L)
            if (System.getProperty("shots") != null && k % 3 == 0) shot("cover_nocard_gesture_%02d".format(k))
            if (k % 20 == 0) System.gc()
        }
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        frames += (0 until 30).map { compose.mainClock.advanceTimeBy(16); frame(800L + it * 16L) }
        java.io.File(out, "cover_nocard_gesture.txt").writeText(frames.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} window=${"%.3f".format(f.window)}" })
        checkJourney("no card, gesture", frames, skipFirst = true)
        val end = frames.last().cover!!
        assertEquals("it lands on the album's cover: ${end.flattenToString()}", 232f * d, end.left.toFloat(), 4f * d)
        assertEquals(420f * d, end.top.toFloat(), 4f * d)
        assertEquals(56f * d, end.width().toFloat(), 6f * d)
    }

    /**
     * Rubén's video of 12-nov, 13:30 (Buscar: Imagine Dragons as the top result and again in
     * «Artistas»): a touch on the top result's name, more than 96 dp from its picture, opened the
     * page with a plain fade, the picture not flying, as the artist had two pictures there. The
     * picture in the same row as the finger is the one.
     */
    @Test fun theSameAlbumTwiceTouchedOnItsName() {
        twin = true
        // Below every screen tested (a tablet held upright is 1280 high: at 1200 it was on it, and
        // its own cover counted as a second one in every frame).
        twinY = 1400.dp
        named = true
        var nav: NavHostController? = null
        var dispatcher: OnBackPressedDispatcher? = null
        scene { n, d -> nav = n; dispatcher = d }
        val d = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        // On the name, 100 dp right of the cover's edge.
        compose.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset((288 + 100).dp.toPx(), (420 + 28).dp.toPx())); up() }
        repeat(4) { compose.mainClock.advanceTimeBy(16) }
        val entry = compose.runOnIdle { nav!!.currentBackStackEntry!!.id }
        val origin = shownTransform!!.origins[entry]
        assertTrue("it opened out of a card, not with a fade: ${nav!!.currentDestination?.route} ${shownTransform!!.origins.keys} $entry", origin != null)
        // Out of the tapped row's cover (232, 420), not the other one (24, 640).
        assertEquals(232f * d, origin!!.rect.left, 2f)
        assertEquals(420f * d, origin.rect.top, 2f)
        // And back with the gesture (from the 7th second of the video: it faded over Buscar), the
        // picture flies into that cover, as from any card.
        repeat(50) { compose.mainClock.advanceTimeBy(16) }
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        val frames = ArrayList<Frame>()
        for (k in 0..45) {
            val p = k * 0.02f
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            compose.mainClock.advanceTimeBy(16)
            frames += frame(k * 16L)
            if (k % 20 == 0) System.gc()
        }
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        frames += (0 until 30).map { compose.mainClock.advanceTimeBy(16); frame(800L + it * 16L) }
        java.io.File(out, "cover_named_gesture.txt").writeText(frames.joinToString("\n") { f -> "${f.ms} cover=${f.cover?.flattenToString()} blobs=${f.greenBlobs} window=${"%.3f".format(f.window)}" })
        checkJourney("named, gesture", frames, skipFirst = true)
        val end = frames.last().cover!!
        assertEquals("it lands on the tapped row's cover: ${end.flattenToString()}", 232f * d, end.left.toFloat(), 4f * d)
        assertEquals(420f * d, end.top.toFloat(), 4f * d)
        assertEquals(56f * d, end.width().toFloat(), 6f * d)
    }

    /**
     * Jorge's video of 9-nov: back from an artist's page scrolled down, the photo (off the top)
     * must not fly down onto the card as a big square: the page shrinks into the card instead.
     */
    /**
     * Rubén, 13-nov: the audit of every animation, the tablet first. The artist's page going down
     * and back up a little each frame (its header photo going, the name coming into the bar):
     * nothing blinks.
     */
    @Test fun artistPageScrolls() {
        scene(artist = true) { _, _ -> }
        open()
        repeat(60) { compose.mainClock.advanceTimeBy(16) }
        val density = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.density
        for ((name, step) in listOf("down" to 14f, "up" to -14f)) {
            val audit = com.rubengb.kalena.ui.FrameAudit(24)
            repeat(50) { k ->
                compose.runOnIdle { artistList.dispatchRawDelta(step * density) }
                compose.mainClock.advanceTimeBy(16)
                compose.onRoot().captureToImage().asAndroidBitmap().recycle()
                compose.onRoot().captureToImage().asAndroidBitmap().let { audit.add(it); it.recycle() }
                if (System.getProperty("shots") != null && k % 5 == 0) shot("artist_scroll_${name}_${layoutClass}_%02d".format(k))
                if (k % 10 == 0) System.gc()
            }
            val blinks = audit.blinks()
            java.io.File(out, "artist_scroll_${name}_${layoutClass}_blinks.txt").writeText(blinks.joinToString("\n"))
            assertTrue("artist page going $name: blinks: $blinks", blinks.isEmpty())
        }
    }

    @Test fun artistScrolledDownDoesNotFly() {
        longArtist = true
        var nav: NavHostController? = null
        scene(artist = true) { n, _ -> nav = n }
        open()
        repeat(50) { compose.mainClock.advanceTimeBy(16) }
        val density = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.density
        compose.runOnIdle { artistList.dispatchRawDelta(900f * density) }
        repeat(10) { compose.mainClock.advanceTimeBy(16) }
        // It did go down: the photo is off the top.
        val scrolled = compose.runOnIdle { artistList.firstVisibleItemIndex to artistList.firstVisibleItemScrollOffset }
        assertTrue("the page went down: $scrolled", scrolled.first > 0 || scrolled.second > 300 * density)
        compose.runOnIdle { nav!!.popBackStack() }
        val closing = record("cover_artist_scrolled", 40)
        val w = compose.onRoot().captureToImage().width
        // No big green square coming down: the green is never bigger than the card twice over.
        val big = closing.filter { (it.cover?.width() ?: 0) > 0.3f * w }
        assertTrue("a big picture flew: ${big.map { it.ms to it.cover?.flattenToString() }}", big.isEmpty())
        assertTrue("it ends in the card: ${closing.last().cover?.flattenToString()} window ${closing.last().window}", closing.last().window < 0.1f)
    }
}

/** Trial A (brief of 15-nov, 0.1): the album in two panes, a tablet held sideways; the cover flies to the left pane and back. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CardCoverSplitShots : CardCoverShots() {
    override val layoutClass = LayoutClass.EXPANDED
    override val trial = CiderTrial(album = CiderAlbumTablet.SPLIT)
}

/** Trial B: one centred column (the cover 320), a tablet held sideways. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CardCoverColumnShots : CardCoverShots() {
    override val layoutClass = LayoutClass.EXPANDED
    override val trial = CiderTrial(album = CiderAlbumTablet.COLUMN)
}

/** A tablet held upright: one column in both trials. */
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class CardCoverPortraitShots : CardCoverShots() {
    override val layoutClass = LayoutClass.EXPANDED
    // The artist's photo here crosses the whole 800 of the screen, more than on a phone or a tablet
    // held sideways: the same easing grew it 10.7 % in its first frame (measured 16-nov; the rest
    // of the flight at most 16 % a frame, as theirs).
    override val gentleStart = 1.12f
    // And the page of 3.14.0: 800 across, 14 times its card: 18.6 % at most (measured 25-dic).
    override val most get() = 1.2f
}
