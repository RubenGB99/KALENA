package com.rubengb.kalena.wear

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.di.AppContainer
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.wearlink.WearKind
import com.rubengb.kalena.wearlink.WearLast
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

/**
 * What the phone tells the watch, worked out in one place for the answers ([WearBridgeService])
 * and for the messages sent the moment something changes ([WearStatePusher], watch 1.3.0).
 */
object WearStates {

    /** What is playing on the phone now; with nothing loaded, the last song ([WearState.last]). */
    suspend fun build(context: Context, container: AppContainer): WearState {
        val s = container.player.state.value
        val song = s.current
        val timer = container.sleepTimer.state.value
        val ctx = s.currentContext
        val audio = context.getSystemService(AudioManager::class.java)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val step = audio.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        return WearState(
            songId = song?.id,
            title = song?.title,
            artist = song?.artistLine,
            isPlaying = s.isPlaying || (s.playWhenReady && s.isBuffering),
            shuffle = s.shuffle,
            repeat = s.repeatMode,
            favorite = song?.let { container.favorites.overrides.value[it.id] ?: it.isFavorite } ?: false,
            contextKind = when (ctx?.type) {
                ContextType.PLAYLIST -> WearKind.PLAYLIST
                ContextType.ALBUM -> WearKind.ALBUM
                ContextType.ARTIST -> WearKind.ARTIST
                ContextType.SONG -> WearKind.SONG
                else -> null
            },
            contextId = ctx?.id,
            contextTitle = ctx?.title,
            sleepMinutesLeft = timer?.minutesLeft(),
            sleepEndOfSong = timer?.endOfSong == true,
            artKey = song?.artwork?.let(::artKey),
            positionMs = if (song != null) container.player.currentPositionNow().coerceAtLeast(0) else 0,
            durationMs = s.durationMs.takeIf { it > 0 } ?: song?.durationMs ?: 0,
            volume = step.toFloat() / max,
            volumeStep = step,
            volumeMax = max,
            output = outputName(audio),
            last = if (song == null) last(container) else null,
        )
    }

    /** The song of the queue saved when Kalena last played, where it was. */
    private suspend fun last(container: AppContainer): WearLast? {
        val saved = container.queuePersistence.load()?.takeIf { it.songs.isNotEmpty() } ?: return null
        val song = saved.songs[saved.index.coerceIn(0, saved.songs.size - 1)]
        return WearLast(
            songId = song.id,
            title = song.title,
            artist = song.artistLine,
            artKey = song.artwork?.let(::artKey),
            positionMs = saved.positionMs.coerceAtLeast(0),
            durationMs = song.durationMs,
            contextTitle = saved.contexts.getOrNull(saved.index)?.title,
        )
    }

    /** The cover of what plays, or of the last song with nothing loaded. */
    suspend fun currentArt(container: AppContainer): ArtworkRef? =
        container.player.state.value.current?.artwork
            ?: container.queuePersistence.load()?.takeIf { it.songs.isNotEmpty() }?.let { it.songs[it.index.coerceIn(0, it.songs.size - 1)].artwork }

    fun artKey(ref: ArtworkRef): String = "${ref.itemId}:${ref.tag}"

    /**
     * The Bluetooth speaker or headphones the music comes out of («JBL Flip»), or null when it
     * plays on the phone or wired headphones.
     */
    fun outputName(audio: AudioManager): String? = runCatching { output(audio) }.getOrNull()

    private fun output(audio: AudioManager): String? {
        val devices: List<AudioDeviceInfo> = if (Build.VERSION.SDK_INT >= 33) {
            val media = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build()
            audio.getAudioDevicesForAttributes(media)
        } else {
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }
        val wireless = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
        return devices.firstOrNull { it.type in wireless }?.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * A still JPEG of [data] about [size] pixels wide. The watch never gets a moving cover
     * (Jorge's note, 1.3.0): for an animated one, a frame a moment in, not the first (often
     * black or a fade), and not one that is almost all black. If that frame cannot be had in
     * time (a big moving file, a slow server: the watch gave up and showed its placeholder,
     * Jorge's note of 13-oct with «Superestrella»), another still picture Jellyfin has of the
     * same album; the placeholder only when there is truly none. Kept for the next asks.
     */
    suspend fun stillJpeg(context: Context, container: AppContainer, ref: ArtworkRef?, fallback: Any?, size: Int): ByteArray {
        val key = ref?.let { "${artKey(it)}:$size" }
        key?.let { k -> stills.get(k)?.let { return it } }
        // One at a time: the watch's ask and the warm-up right after a song starts share the work.
        return stillLock.withLock {
            key?.let { k -> stills.get(k)?.let { return@withLock it } }
            val made = makeStill(context, container, ref, fallback, size)
            if (key != null && made.isNotEmpty()) stills.put(key, made)
            made
        }
    }

    private suspend fun makeStill(context: Context, container: AppContainer, ref: ArtworkRef?, fallback: Any?, size: Int): ByteArray {
        if (ref != null && Build.VERSION.SDK_INT >= 28) {
            val animated = try {
                container.animatedCovers.animatedUrl(ref)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (animated != null) {
                guarded { withTimeoutOrNull(FRAME_BUDGET_MS) { middleFrame(context, container, animated, size) } }?.let { return it }
                guarded { otherStill(context, container, ref, size) }?.let { return it }
            }
        }
        val data = fallback ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, size, it.type) } ?: return ByteArray(0)
        return guarded { jpeg(context, container, data, size) } ?: ByteArray(0)
    }

    /**
     * Another still picture Jellyfin keeps of the item of [ref] (its thumbnail, disc, art,
     * backdrop…), not almost all black, or null.
     */
    private suspend fun otherStill(context: Context, container: AppContainer, ref: ArtworkRef, size: Int): ByteArray? {
        val userId = container.sessionManager.activeSession()?.userId ?: return null
        val item = container.api.item(ref.itemId, userId)
        val choices = buildList {
            item.imageTags.orEmpty().forEach { (type, tag) -> if (type != ref.type && type != "Logo") add(type to tag) }
            item.backdropImageTags?.firstOrNull()?.let { add("Backdrop" to it) }
        }.sortedBy { (type, _) -> STILL_ORDER.indexOf(type).let { if (it < 0) STILL_ORDER.size else it } }
        for ((type, tag) in choices) {
            val bitmap = bitmap(context, container, JellyfinUrls.image(ref.itemId, tag, size, type), size) ?: continue
            if (!mostlyBlack(bitmap)) return compress(bitmap)
        }
        return null
    }

    /** [block], or null if it failed (never a crash for the watch). */
    private suspend fun <T> guarded(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun jpeg(context: Context, container: AppContainer, data: Any, size: Int): ByteArray =
        bitmap(context, container, data, size)?.let { compress(it) } ?: ByteArray(0)

    private suspend fun bitmap(context: Context, container: AppContainer, data: Any, size: Int): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(data)
            .size(size)
            .allowHardware(false)
            // Always a still picture, even if Jellyfin sends the animated file itself.
            .decoderFactory(coil.decode.BitmapFactoryDecoder.Factory())
            .build()
        return (container.imageLoader.execute(request) as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
    }

    /** A frame of the animated picture at [url] a moment in (played for a while, then drawn). */
    private suspend fun middleFrame(context: Context, container: AppContainer, url: String, size: Int): ByteArray? {
        // Decoded small (not the whole big file at full size, frame after frame): quicker.
        val request = ImageRequest.Builder(context).data(url).size(size * 2).allowHardware(false).build()
        val drawable = (container.imageLoader.execute(request) as? SuccessResult)?.drawable ?: return null
        val moving = drawable as? android.graphics.drawable.Animatable
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: return null
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: return null
        val scale = size.toFloat() / maxOf(w, h)
        val out = Bitmap.createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, out.width, out.height)
        return withContext(Dispatchers.Main) {
            moving?.start()
            try {
                var tries = 0
                // Drawn again and again while it plays, so the frames move on; then the one shown.
                var waited = 0L
                while (true) {
                    draw(drawable, canvas, out)
                    if (waited >= FRAME_AFTER_MS && (!mostlyBlack(out) || tries >= MAX_TRIES)) break
                    if (waited >= FRAME_AFTER_MS) tries++
                    delay(FRAME_STEP_MS)
                    waited += FRAME_STEP_MS
                }
            } finally {
                moving?.stop()
            }
            // Still almost all black after waiting: not a usable frame (another picture is tried).
            if (mostlyBlack(out)) null else withContext(Dispatchers.Default) { compress(out) }
        }
    }

    private fun draw(drawable: Drawable, canvas: Canvas, out: Bitmap) {
        out.eraseColor(android.graphics.Color.BLACK)
        runCatching { drawable.draw(canvas) }
    }

    /** More than nine tenths of a sample of the pixels very dark. */
    internal fun mostlyBlack(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 12).coerceAtLeast(1)
        val stepY = (bitmap.height / 12).coerceAtLeast(1)
        var dark = 0
        var all = 0
        for (y in 0 until bitmap.height step stepY) for (x in 0 until bitmap.width step stepX) {
            val p = bitmap.getPixel(x, y)
            val l = 0.299 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.114 * (p and 0xFF)
            if (l < 18) dark++
            all++
        }
        return all > 0 && dark * 10 > all * 9
    }

    private suspend fun compress(bitmap: Bitmap): ByteArray = withContext(Dispatchers.Default) {
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray()
        }
    }

    /** The size of the cover sent for what plays (the watch's main screen). */
    const val ART_SIZE = 320

    /** Covers already made for the watch (a few songs' worth). */
    private val stills = android.util.LruCache<String, ByteArray>(24)
    private val stillLock = kotlinx.coroutines.sync.Mutex()

    /** The time a moving cover's frame may take before another still picture is used. */
    private const val FRAME_BUDGET_MS = 6_000L

    /** Which of the other still pictures of an album to try first. */
    private val STILL_ORDER = listOf("Thumb", "Disc", "Art", "Box", "Backdrop", "Banner")

    /** How long an animated cover plays before its frame is taken (well past the first, often black). */
    private const val FRAME_AFTER_MS = 1_500L
    private const val FRAME_STEP_MS = 50L
    /** Further waits, a frame each, while the frame is almost all black. */
    private const val MAX_TRIES = 20
}
