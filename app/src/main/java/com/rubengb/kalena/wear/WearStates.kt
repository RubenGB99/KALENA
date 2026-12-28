package com.rubengb.kalena.wear

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.SuccessResult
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
import java.io.File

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
        // Controlling another device (Kalena Connect, watch 1.8.0): its name, kind and volume.
        val remote = container.connect.controlling.value
        // Always 0 to 100 while controlling one (half when it does not say), as the watch's changes are read.
        val remoteVolume = remote?.let { (it.volume ?: 50).coerceIn(0, 100) }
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
            artColor = colourOf(song?.artwork?.let(::artKey) ?: lastKey(container)),
            accentColor = accentOf(song?.artwork?.let(::artKey) ?: lastKey(container)),
            positionMs = if (song != null) container.player.positionOnMain().coerceAtLeast(0) else 0,
            positionAt = System.currentTimeMillis(),
            durationMs = s.durationMs.takeIf { it > 0 } ?: song?.durationMs ?: 0,
            volume = if (remoteVolume != null) remoteVolume / 100f else step.toFloat() / max,
            volumeStep = remoteVolume ?: step,
            volumeMax = if (remoteVolume != null) 100 else max,
            output = if (remote != null) null else outputName(audio),
            device = remote?.name,
            deviceKind = remote?.let { deviceKind(it.name, it.client) },
            last = if (song == null) last(container) else null,
            style = container.settings.settings.value.playerStyle.name,
            appAccent = appAccent(context, container, song?.artwork?.let(::artKey) ?: lastKey(container)),
        )
    }

    /** The accent of the palette the phone uses (Galaxy's, or Material's own), as [WearState.appAccent]. */
    private fun appAccent(context: Context, container: AppContainer, artKey: String?): Int? {
        val s = container.settings.settings.value
        val material = s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE
        val palette = if (material) s.materialPalette else s.palette
        return runCatching {
            when {
                palette == com.rubengb.kalena.data.settings.AccentPalette.ARTWORK -> colourOf(artKey)
                palette == com.rubengb.kalena.data.settings.AccentPalette.WALLPAPER && Build.VERSION.SDK_INT >= 31 ->
                    androidx.compose.material3.dynamicDarkColorScheme(context).primary.toArgb()
                palette == com.rubengb.kalena.data.settings.AccentPalette.WALLPAPER || (palette == com.rubengb.kalena.data.settings.AccentPalette.KALENA && !material) -> null
                else -> {
                    val seed = (if (palette == com.rubengb.kalena.data.settings.AccentPalette.CUSTOM) s.customColors else palette.colors).firstOrNull()?.toInt() ?: return@runCatching null
                    if (material) com.rubengb.kalena.ui.material.CoverScheme.colorScheme(seed, vivid = false).primary.toArgb() else seed
                }
            }
        }.getOrNull()
    }

    /**
     * What a device is, for its icon on the watch (watch 1.8.0): by its name and its app
     * (a Kalena on a tablet, Jellyfin on a TV or a computer, a Chromecast…).
     */
    fun deviceKind(name: String, client: String?): String {
        val words = "$name ${client.orEmpty()}".lowercase()
        return when {
            listOf("tab", "ipad", "tablet").any { it in words } -> "tablet"
            listOf("tv", "android tv", "roku", "fire", "webos", "tizen", "kodi").any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(words) } -> "tv"
            listOf("chromecast", "cast", "speaker", "echo", "sonos", "dlna").any { it in words } -> "speaker"
            listOf("web", "desktop", "media player", "windows", "mac", "linux", "pc", "chrome", "firefox", "edge", "safari").any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(words) } -> "computer"
            listOf("kalena", "android", "phone", "iphone", "finamp", "galaxy", "pixel").any { it in words } -> "phone"
            else -> "other"
        }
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

    private suspend fun lastKey(container: AppContainer): String? = currentArt(container)?.let(::artKey)

    /** The cover of what plays, or of the last song with nothing loaded. */
    suspend fun currentArt(container: AppContainer): ArtworkRef? =
        container.player.state.value.current?.artwork
            ?: container.queuePersistence.load()?.takeIf { it.songs.isNotEmpty() }?.let { it.songs[it.index.coerceIn(0, it.songs.size - 1)].artwork }

    fun artKey(ref: ArtworkRef): String =
        com.rubengb.kalena.data.radio.Radio.coverKey(ref)
            ?: ("${ref.itemId}:${ref.tag}" + (ref.stillTag?.let { ":$it" } ?: ""))

    /**
     * The station's logo [key] stands for («radio:<uuid>:…», [artKey]), or null if it is not a
     * station's or the station is no longer added.
     */
    fun radioRefForKey(container: AppContainer, key: String): ArtworkRef? {
        if (!com.rubengb.kalena.data.radio.Radio.isRadio(key)) return null
        val uuid = com.rubengb.kalena.data.radio.Radio.uuidOf(key).substringBefore(':')
        return container.radio.find(uuid)?.let(com.rubengb.kalena.data.radio.Radio::artwork)
    }

    /** The cover [key] stands for ([artKey] backwards), or null for an empty or strange key. */
    fun refForKey(key: String): ArtworkRef? {
        val parts = key.trim().split(':')
        val id = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
        val tag = parts.getOrNull(1)?.takeIf { it.isNotBlank() && it != "null" }
        return ArtworkRef(id, tag, stillTag = parts.getOrNull(2)?.takeIf { it.isNotBlank() })
    }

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
     * A still JPEG of [data] about [size] pixels wide. For an animated cover, its first frame
     * (Jorge's note of 13-oct, night: the same one everywhere on the watch), or the first one that
     * is not almost all black (animations that start with a fade). Made once: kept in memory and
     * in Kalena's cache on the phone, so the same song again is instant; if that frame cannot be
     * had in time, another still picture Jellyfin has of the same album; the placeholder only when
     * there is truly none.
     */
    suspend fun stillJpeg(context: Context, container: AppContainer, ref: ArtworkRef?, fallback: Any?, size: Int): ByteArray {
        val key = ref?.let { "${artKey(it)}:$size" }
        key?.let { k -> cached(context, k)?.let { return it } }
        // One at a time: the watch's ask and the warm-up right after a song starts share the work.
        return stillLock.withLock {
            key?.let { k -> cached(context, k)?.let { return@withLock it } }
            val made = makeStill(context, container, ref, fallback, size)
            if (key != null && made.isNotEmpty()) keep(context, key, made)
            made
        }
    }

    /** The watch's still covers forgotten («Borrar caché»): made again from Jellyfin. */
    fun forget(context: Context) {
        stills.evictAll()
        colours.clear()
        accents.clear()
        runCatching { File(context.cacheDir, STILLS_DIR).deleteRecursively() }
    }

    /** The colour of the cover with [artKey] (ARGB), once its still picture is known. */
    fun colourOf(artKey: String?): Int? = artKey?.let { colours[it] }

    /** The phone's progress-bar colour for that cover (as [com.rubengb.kalena.ui.theme.ArtworkColors.signature]). */
    fun accentOf(artKey: String?): Int? = artKey?.let { accents[it] }

    private fun cached(context: Context, key: String): ByteArray? {
        stills.get(key)?.let { return it }
        val file = stillFile(context, key)
        val bytes = runCatching { file.takeIf { it.exists() }?.readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        stills.put(key, bytes)
        noteColour(key, bytes)
        return bytes
    }

    private fun keep(context: Context, key: String, bytes: ByteArray) {
        stills.put(key, bytes)
        noteColour(key, bytes)
        runCatching {
            val dir = File(context.cacheDir, STILLS_DIR).apply { mkdirs() }
            File(dir, fileName(key)).writeBytes(bytes)
            // Only the latest ones.
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_STILL_FILES)?.forEach { it.delete() }
        }
    }

    private fun stillFile(context: Context, key: String) = File(File(context.cacheDir, STILLS_DIR), fileName(key))

    private fun fileName(key: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".jpg"

    /** The average colour of a still picture, for the watch to show while it arrives. */
    private fun noteColour(key: String, bytes: ByteArray) {
        val art = key.substringBeforeLast(':')
        if (colours.containsKey(art)) return
        val small = runCatching {
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })
        }.getOrNull() ?: return
        val one = Bitmap.createScaledBitmap(small, 1, 1, true)
        colours[art] = one.getPixel(0, 0) or 0xFF000000.toInt()
        runCatching { com.rubengb.kalena.ui.theme.extract(small).signature.toArgb() }.getOrNull()?.let { accents[art] = it }
        one.recycle()
        small.recycle()
    }

    private suspend fun makeStill(context: Context, container: AppContainer, ref: ArtworkRef?, fallback: Any?, size: Int): ByteArray {
        // A station's logo: from its own web, with the client that carries nothing of Jellyfin's;
        // never asked to Jellyfin (it is not one of its pictures).
        if (ref != null && ref.type == com.rubengb.kalena.data.radio.Radio.URL_PICTURE) {
            val station = container.radio.find(com.rubengb.kalena.data.radio.Radio.uuidOf(ref.itemId)) ?: return ByteArray(0)
            val file = withContext(Dispatchers.IO) { com.rubengb.kalena.data.radio.Radio.logoFile(context.cacheDir, container.bareClient, station, context.assets) }
                ?: return ByteArray(0)
            return guarded { jpeg(context, container, file, size) } ?: ByteArray(0)
        }
        // The album's «Miniatura», its still cover, when it has one.
        val still = ref?.still()
        if (fallback == null && still != null && still !== ref) {
            guarded { jpeg(context, container, JellyfinUrls.image(still.itemId, still.tag, size, still.type), size) }?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        if (ref != null && Build.VERSION.SDK_INT >= 28) {
            val animated = try {
                container.animatedCovers.animatedUrl(ref)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (animated != null) {
                guarded { withTimeoutOrNull(FRAME_BUDGET_MS) { firstFrame(context, container, animated, size) } }?.let { return it }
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
            .decoderFactory(coil3.decode.BitmapFactoryDecoder.Factory())
            .build()
        return (container.imageLoader.execute(request) as? SuccessResult)?.image?.asDrawable(context.resources)?.let { (it as? BitmapDrawable)?.bitmap }
    }

    /**
     * The first frame of the animated picture at [url], decoded small; if it is almost all black,
     * the first one after it that is not (played on, frame by frame). Null if none.
     */
    private suspend fun firstFrame(context: Context, container: AppContainer, url: String, size: Int): ByteArray? {
        val request = ImageRequest.Builder(context).data(url).size(size * 2).allowHardware(false).build()
        val drawable = (container.imageLoader.execute(request) as? SuccessResult)?.image?.asDrawable(context.resources) ?: return null
        val moving = drawable as? android.graphics.drawable.Animatable
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: return null
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: return null
        val scale = size.toFloat() / maxOf(w, h)
        val out = Bitmap.createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, out.width, out.height)
        return withContext(Dispatchers.Main) {
            draw(drawable, canvas, out)
            if (mostlyBlack(out) && moving != null) {
                moving.start()
                try {
                    var waited = 0L
                    while (mostlyBlack(out) && waited < FRAME_BUDGET_MS) {
                        delay(FRAME_STEP_MS)
                        waited += FRAME_STEP_MS
                        draw(drawable, canvas, out)
                    }
                } finally {
                    moving.stop()
                }
            }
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
        // A message to the watch takes 100 KB at most: a very detailed one goes a little lighter (3.18.10).
        var bytes = ByteArray(0)
        for (quality in JPEG_QUALITIES) {
            bytes = ByteArrayOutputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out); out.toByteArray() }
            if (bytes.size <= MAX_MESSAGE) break
        }
        bytes
    }

    /** The size of the cover sent for what plays (the watch's main screen). */
    const val ART_SIZE = 320

    /** Covers already made for the watch (a few songs' worth). */
    private val stills = android.util.LruCache<String, ByteArray>(48)
    private val stillLock = kotlinx.coroutines.sync.Mutex()

    /** The time a moving cover's frame may take before another still picture is used. */
    private const val FRAME_BUDGET_MS = 6_000L

    /** Which of the other still pictures of an album to try first. */
    private val STILL_ORDER = listOf("Thumb", "Disc", "Art", "Box", "Backdrop", "Banner")

    private const val FRAME_STEP_MS = 50L
    /** Where the still pictures for the watch are kept on the phone, and how many. */
    private const val STILLS_DIR = "wear_art"
    private const val MAX_MESSAGE = 90 * 1024
    private val JPEG_QUALITIES = listOf(80, 60, 40, 20)
    private const val MAX_STILL_FILES = 120
    private val colours = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val accents = java.util.concurrent.ConcurrentHashMap<String, Int>()
}
