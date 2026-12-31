package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.artwork.AppleArt
import com.rubengb.kalena.data.artwork.AppleVideo
import com.rubengb.kalena.data.artwork.ArtistLook
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.APPLE
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Clip
import com.rubengb.kalena.desktop.player.MpvEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

/*
 * An artist's page as the tablet's (Rubén, 30-dic): Apple Music's wide picture across it, their logo and,
 * over the picture, its moving loop. Without a wide one, the photo big with the logo beside it.
 */

internal fun art(a: AppleArt, width: Int, png: Boolean = false) = Art(APPLE, a.url(width, png))

/** The wide picture (the first of the video, if it moves), good enough to fill the page: the tablet's rule. */
internal fun wideOf(look: ArtistLook?): AppleArt? = look?.wideVideo?.preview ?: (look?.wide ?: look?.header)?.takeIf { it.width >= it.height * 1.5f && it.width >= 1000 }

/**
 * [id] as Apple Music has them, with its pictures read, so the page opens already as it will stay: nothing
 * moves under the pointer when they come. Waited for a moment only: what is still on its way ([kotlinx.coroutines.Job]) comes in later, over what there was.
 */
internal suspend fun readLook(app: AppState, id: String, name: String, albums: List<String>, songs: List<String>): kotlinx.coroutines.Job? {
    if (!app.prefs.applePictures) return null
    val job = app.scope.async {
        runCatching {
            val look = app.looks.of(id, name, albums, songs) ?: return@runCatching
            look.logo?.let { app.images.load(art(it, 700, png = true), 700) }
            wideOf(look)?.let { app.images.load(art(it, 1600), 1600) }
        }
    }
    withTimeoutOrNull(1_500) { job.await() }
    return job.takeIf { it.isActive }
}

/** The artist's logo, or [name] while there is none. */
@Composable
internal fun LogoOrName(app: AppState, look: ArtistLook?, name: String, high: Dp, size: Int, modifier: Modifier = Modifier) {
    val a = look?.logo?.let { art(it, 700, png = true) }
    val logo by produceState<ImageBitmap?>(a?.let { app.images.cached(it, 700) }, a) { value = a?.let { app.images.load(it, 700) } }
    Box(modifier, contentAlignment = Alignment.BottomStart) {
        val calm = app.look.reduceMotion
        AnimatedContent(logo, transitionSpec = { fadeIn(tween(if (calm) 0 else 240)) togetherWith fadeOut(tween(if (calm) 0 else 160)) using null }, contentAlignment = Alignment.BottomStart, label = "logo") { l ->
            if (l != null) Image(l, name, Modifier.widthIn(max = high * 3.4f).heightIn(max = high), alignment = Alignment.BottomStart, contentScale = ContentScale.Fit)
            else T(name, size, FontWeight.ExtraBold, lines = 2)
        }
    }
}

/**
 * The band across an artist's page, always as high, whatever there is of them: Apple Music's wide picture and
 * its video, or their photo, melting into the page; the logo (or the name) and [buttons] at its foot. What comes
 * late goes over what there was, and nothing moves.
 */
@Composable
internal fun ArtistHero(app: AppState, id: String, look: ArtistLook?, photo: Art?, name: String, text: String, named: Boolean, page: Color, buttons: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val high = (maxWidth * 0.42f).coerceIn(260.dp, 400.dp)
    val still = wideOf(look)
    val calm = app.look.reduceMotion
    // (Its words wait for the picture flying to its place, and the name a moment for the logo.)
    val words by animateFloatAsState(if (app.pc.flights.now == null) 1f else 0f, tween(if (calm) 0 else 180), label = "words")
    val title by animateFloatAsState(if (named) 1f else 0f, tween(if (calm) 0 else 180), label = "title")
    Box(Modifier.fillMaxWidth().height(high).clipToBounds()) {
        Box(Modifier.fillMaxSize().flies(app, "artist:$id", photo, 0.dp, stage = true)) {
            val mine by produceState<ImageBitmap?>(photo?.let { app.images.cached(it, 1200) ?: app.images.cached(it, 400) }, photo) { value = photo?.let { app.images.load(it, 1200) ?: app.images.load(it, 400) } }
            mine?.let { Image(it, "Foto de $name", Modifier.fillMaxSize(), alignment = BiasAlignment(0f, KEEP_TOP), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) }
            if (still != null) {
                val a = art(still, 1600)
                val picture by produceState<ImageBitmap?>(app.images.cached(a, 1600), a) { value = app.images.load(a, 1600) }
                val first = remember(a) { app.images.cached(a, 1600) != null }
                val seen by animateFloatAsState(if (picture != null) 1f else 0f, tween(if (calm || first) 0 else 300), label = "picture")
                picture?.let { Image(it, "Foto de $name", Modifier.fillMaxSize().graphicsLayer { alpha = seen }, alignment = BiasAlignment(0f, KEEP_TOP), contentScale = ContentScale.Crop) }
                look?.wideVideo?.let { if (!calm && app.pc.flights.now == null) LoopingVideo(app, it, Modifier.fillMaxSize()) }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to page.copy(alpha = 0f), 0.8f to page.copy(alpha = 0.62f), 1f to page)))
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().graphicsLayer { alpha = words }.padding(horizontal = 28.dp, vertical = 14.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { LogoOrName(app, look, name, 104.dp, 46, Modifier.graphicsLayer { alpha = title }); if (text.isNotEmpty()) T(text, 13, c = S.onSurface.copy(alpha = 0.8f), m = Modifier.padding(top = 6.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

/**
 * [video] going round over its first picture, without sound. mpv (the one that plays the music, another of
 * it) reads the file and gives its pictures one by one; Kalena draws them, so what goes over it stays over it.
 * One picture in memory at a time; with the window away it waits, and leaving the page ends it.
 */
@Composable
internal fun LoopingVideo(app: AppState, video: AppleVideo, modifier: Modifier) {
    var now by remember(video.url) { mutableStateOf<org.jetbrains.skia.Image?>(null) }
    LaunchedEffect(video.url) {
        // (Going down the list of artists, not one of each on the way.)
        delay(350)
        val mpv = MpvEngine.find() ?: return@LaunchedEffect
        val clip = app.clips.of(video.url) ?: return@LaunchedEffect
        try {
            // Stopped, mpv too, while nobody sees it: Kalena away or the player over the page.
            frames(mpv, clip, { app.away || app.fullPlayer }) { image -> withContext(Dispatchers.Main) { val old = now; now = image; old?.close() } }
            // Not one picture came out of it: the file is no good.
            if (now == null) app.clips.drop(clip)
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            withContext(NonCancellable + Dispatchers.Main) { val old = now; now = null; old?.close() }
        }
    }
    DisposableEffect(video.url) { onDispose { now?.close(); now = null } }
    val shown by animateFloatAsState(if (now != null) 1f else 0f, tween(400), label = "video")
    if (now != null) Canvas(modifier.graphicsLayer { alpha = shown }) {
        val i = now?.takeIf { !it.isClosed } ?: return@Canvas
        // It fills its place; what is left over goes, more from below than from above.
        val k = maxOf(size.width / i.width, size.height / i.height)
        val w = size.width / k; val h = size.height / k
        drawIntoCanvas { it.nativeCanvas.drawImageRect(i, Rect.makeXYWH((i.width - w) / 2, (i.height - h) * (1f + KEEP_TOP) / 2, w, h), Rect.makeWH(size.width, size.height), SamplingMode.LINEAR, null, true) }
    }
}

/** Every picture of [clip] at its time, round and round, until the coroutine is cancelled (or mpv ends). */
internal suspend fun frames(mpv: java.io.File, clip: Clip, hidden: () -> Boolean = { false }, show: suspend (org.jetbrains.skia.Image) -> Unit) = coroutineScope {
    val w = minOf(clip.width, 1600) / 2 * 2; val h = (w.toLong() * clip.height / clip.width).toInt() / 2 * 2
    // (Not to be left half way: a process begun and not known of would stay.)
    val reader = withContext(NonCancellable + Dispatchers.IO) { Reader(mpv, clip.file, w, h) }
    // Ends it the moment the page is left, also while the next picture is being waited for.
    val end = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { reader.close() } }
    val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    val bytes = ByteArray(w * h * 4)
    val each = (1e9 / clip.fps).toLong()
    try {
        var next = pcNow()
        while (true) {
            val whole = withContext(Dispatchers.IO) { reader.next(bytes) }
            if (!whole) break
            val image = org.jetbrains.skia.Image.makeRaster(info, bytes, w * 4)
            val wait = (next - pcNow()) / 1_000_000
            if (wait > 0) delay(wait) else if (wait < -200) next = pcNow()
            show(image)
            next += each
            withFrameNanos { }
            if (hidden()) { snapshotFlow(hidden).first { !it }; next = pcNow() }
        }
    } finally { end.cancel(); reader.close() }
}

/**
 * mpv giving the pictures of [file], [w] by [h], four bytes a point, round and round. Not through its
 * output: Windows' has 4 KB of room, 1,400 turns for each picture, and it was slow (measured, 30-dic); a
 * connection inside the computer (127.0.0.1, one, only for this) takes them in big pieces.
 */
internal class Reader(mpv: java.io.File, file: java.io.File, w: Int, h: Int) : java.io.Closeable {
    private val door = java.net.ServerSocket().apply { receiveBufferSize = 4 * 1024 * 1024; soTimeout = 15_000; bind(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), 0), 1) }
    private val process = try {
        ProcessBuilder(
            mpv.path, "--no-config", "--no-terminal", "--msg-level=all=no", "--no-audio", "--no-sub", "--loop-file=inf",
            "--vf=scale=$w:$h,format=bgra", "--o=tcp://127.0.0.1:${door.localPort}", "--of=rawvideo", "--ovc=rawvideo", file.path,
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    } catch (e: java.io.IOException) { door.close(); throw e }
    // mpv gone before knocking: nobody is waited for.
    init { process.onExit().thenRun { runCatching { door.close() } } }
    private var line: java.net.Socket? = null

    /** The next picture into [bytes]; false when there are no more. */
    fun next(bytes: ByteArray): Boolean = try {
        val l = line ?: door.accept().also { line = it; door.close() }
        l.getInputStream().readNBytes(bytes, 0, bytes.size) == bytes.size
    } catch (_: java.io.IOException) { false }

    override fun close() { process.destroyForcibly(); runCatching { door.close() }; runCatching { line?.close() } }
}
