package com.rubengb.kalena.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What the home-screen widget shows (Jorge's note of 16-oct, point 14), kept on the device so it
 * is there even when Kalena is not running: the song (or the last one heard), whether it plays,
 * the cover's colour and the last playlists used. Pictures are small files next to it.
 */
internal object WidgetStore {
    @Serializable
    data class Song(
        val id: String,
        val title: String,
        val artist: String,
        val playing: Boolean,
        val colour: Int,
        /** What it plays from (a playlist or an album): shown and opened by the widget (Rubén, 19-oct). */
        val contextKind: String? = null,
        val contextId: String? = null,
        val contextName: String? = null,
        /** The cover saved for it ([coverFile]): saved again when it changes in Jellyfin. */
        val art: String? = null,
        /** The next songs of the queue (3.6.35, «A continuación» in the big widget). */
        val upNext: List<UpNext> = emptyList(),
    )

    @Serializable
    data class UpNext(val title: String, val artist: String)

    @Serializable
    data class Playlist(val id: String, val name: String)

    private val json = Json { ignoreUnknownKeys = true }
    private fun dir(context: Context) = File(context.filesDir, "widget").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun song(context: Context): Song? = runCatching {
        prefs(context).getString("song", null)?.let { json.decodeFromString(Song.serializer(), it) }
    }.getOrNull()

    fun saveSong(context: Context, song: Song) {
        prefs(context).edit().putString("song", json.encodeToString(Song.serializer(), song)).apply()
    }

    /**
     * Goes up once per change the widget is given (song, playing or paused, playlists). Glance keeps a
     * widget it has just drawn alive for a while and, then, asking it to update only re-reads its
     * own state, not this: it stayed on «pause» after a pause (Rubén, 21-oct). The widget watches
     * this and draws itself again.
     */
    val changes = kotlinx.coroutines.flow.MutableStateFlow(0L)

    fun playlists(context: Context): List<Playlist> = runCatching {
        prefs(context).getString("playlists", null)?.let { json.decodeFromString(ListSerializer(Playlist.serializer()), it) }
    }.getOrNull().orEmpty()

    fun savePlaylists(context: Context, list: List<Playlist>) {
        prefs(context).edit().putString("playlists", json.encodeToString(ListSerializer(Playlist.serializer()), list)).apply()
    }

    /** The playlists played from lately, newest first. */
    fun recentPlaylistIds(context: Context): List<String> =
        prefs(context).getString("recent", null)?.split(',')?.filter { it.isNotBlank() }.orEmpty()

    fun usedPlaylist(context: Context, id: String) {
        val list = (listOf(id) + recentPlaylistIds(context).filter { it != id }).take(MAX_PLAYLISTS)
        prefs(context).edit().putString("recent", list.joinToString(",")).apply()
    }

    fun coverFile(context: Context) = File(dir(context), "cover.png")
    /** The cover of the playlist or album it plays from. */
    fun contextCoverFile(context: Context) = File(dir(context), "context.png")
    fun playlistCoverFile(context: Context, id: String) = File(dir(context), "pl-${id.take(40)}.png")

    /**
     * The picture in [file], decoded once while unchanged: the same Bitmap for every size the
     * widget is drawn at, so Android sends it once and not once per size (it has a memory limit).
     */
    fun bitmap(file: File): Bitmap? {
        if (!file.exists()) {
            decoded.remove(file.path)
            return null
        }
        val stamp = file.lastModified() to file.length()
        decoded[file.path]?.let { (at, bmp) -> if (at == stamp) return bmp }
        val bmp = runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() ?: return null
        decoded[file.path] = stamp to bmp
        return bmp
    }

    private val decoded = java.util.concurrent.ConcurrentHashMap<String, Pair<Pair<Long, Long>, Bitmap>>()

    /**
     * Galaxy's background. 3.6.41 (Jorge, 7-dic, «estilo Cristal», with Samsung's own widgets as
     * the model): the colours of his wallpaper, darkened, as the phone's widgets — a widget cannot
     * blur what is behind it, so it is painted from the three colours Android gives of the
     * wallpaper (no permission needed). Without them (old Android), the cover's glows as before.
     */
    fun galaxyBackdrop(context: Context): Bitmap? {
        val wall = wallpaperOverride ?: wallpaperColours(context)
        val file = coverFile(context)
        val stamp = if (wall != null) wall.hashCode().toLong() to -1L
            else if (file.exists()) file.lastModified() to file.length() else 0L to 0L
        backdrop?.let { (at, bmp) -> if (at == stamp) return bmp }
        val bmp = if (wall != null) runCatching { drawGlass(wall) }.getOrNull() ?: return null
        else {
            val glows = bitmap(file)?.let { runCatching { com.rubengb.kalena.ui.theme.extract(it).glows }.getOrNull() }
                ?: com.rubengb.kalena.ui.theme.GalaxyNeutral
            runCatching { drawBackdrop(glows.map { it.toArgbInt() }) }.getOrNull() ?: return null
        }
        backdrop = stamp to bmp
        return bmp
    }

    /** For the shots (Robolectric has no wallpaper): the colours to use as if they were his. */
    @Volatile internal var wallpaperOverride: List<Int>? = null

    private fun wallpaperColours(context: Context): List<Int>? = runCatching {
        if (android.os.Build.VERSION.SDK_INT < 27) return null
        val c = android.app.WallpaperManager.getInstance(context).getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM) ?: return null
        listOfNotNull(c.primaryColor, c.secondaryColor, c.tertiaryColor).map { it.toArgb() }.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** The wallpaper's colours darkened (white letters read on them), blended as frosted glass. */
    private fun drawGlass(colours: List<Int>): Bitmap {
        val size = BACKDROP_PX
        fun dark(c: Int, v: Float): Int {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(c, hsv)
            hsv[1] = (hsv[1] * 1.1f).coerceAtMost(1f)
            hsv[2] = minOf(hsv[2] * v, 0.5f)
            return android.graphics.Color.HSVToColor(hsv)
        }
        val a = dark(colours[0], 0.55f)
        val b = dark(colours.getOrElse(1) { colours[0] }, 0.5f)
        val c = dark(colours.getOrElse(2) { colours.getOrElse(1) { colours[0] } }, 0.45f)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val f = size.toFloat()
        canvas.drawPaint(android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, f * 0.3f, f, a, b, android.graphics.Shader.TileMode.CLAMP)
        })
        // The third colour as a soft glow at the bottom (as Samsung's warm one under the gauges).
        canvas.drawPaint(android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                f * 0.55f, f * 1.05f, f * 0.7f,
                intArrayOf(android.graphics.Color.argb(200, android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c)), android.graphics.Color.argb(0, android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))),
                floatArrayOf(0f, 1f), android.graphics.Shader.TileMode.CLAMP,
            )
        })
        // A faint light from the top, as glass catches it.
        canvas.drawPaint(android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 0f, f * 0.5f, android.graphics.Color.argb(22, 255, 255, 255), 0, android.graphics.Shader.TileMode.CLAMP)
        })
        return bmp
    }

    @Volatile private var backdrop: Pair<Pair<Long, Long>, Bitmap>? = null

    private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int = android.graphics.Color.argb(
        (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(),
    )

    /** Where the three glows sit (a share of the size), how big and how strong: as Galaxia's pages. */
    private fun drawBackdrop(colours: List<Int>): Bitmap {
        val size = BACKDROP_PX
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF0B0C0F.toInt())
        val spots = listOf(
            Triple(0.18f, 0.12f, 0.78f), Triple(0.92f, 0.38f, 0.66f), Triple(0.38f, 1.0f, 0.74f),
        )
        val strength = listOf(0.62f, 0.5f, 0.42f)
        spots.forEachIndexed { i, (x, y, r) ->
            val c = colours.getOrElse(i) { colours.first() }
            fun a(f: Float) = android.graphics.Color.argb((255 * strength[i] * f).toInt(), android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.RadialGradient(
                    x * size, y * size, r * size,
                    intArrayOf(a(1f), a(0.75f), a(0.22f), a(0f)),
                    floatArrayOf(0f, 0.35f, 0.68f, 1f),
                    android.graphics.Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        }
        return bmp
    }

    /** Soft glows look the same small (review: 360 px weighed half a megabyte in every update). */
    private const val BACKDROP_PX = 160

    fun saveBitmap(file: File, bitmap: Bitmap) {
        decoded.remove(file.path)
        runCatching { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    const val MAX_PLAYLISTS = 10
}
