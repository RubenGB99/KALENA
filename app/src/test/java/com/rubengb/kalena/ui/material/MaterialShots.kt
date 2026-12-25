package com.rubengb.kalena.ui.material

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.di.AppContainer
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pictures of style Material's pieces, drawn by the real code (Robolectric's native graphics), to
 * look at them frame by frame without a phone. Only run on demand (-Pshots): they write PNGs to
 * build/material-shots, they do not check anything by themselves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w400dp-h820dp-xxhdpi")
abstract class MaterialShots {
    @get:Rule val compose = createComposeRule()

    /**
     * Robolectric's drawing loaded on the test's thread before the screens read their covers'
     * colours on others (on the CI, two runs in three of PropuestaShots and LibraryShots ended with the test process aborting while it loaded
     * them from a background thread: «Class not found: java/nio/IntBuffer»).
     */
    @org.junit.Before fun warmGraphics() {
        val b = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(b).drawColor(android.graphics.Color.RED)
        b.getPixels(IntArray(64), 0, 8, 0, 0, 8, 8)
        // What the native side looks up once (its JniConstants: java.nio's buffers), here first.
        b.copyPixelsToBuffer(java.nio.IntBuffer.allocate(64))
        b.copyPixelsFromBuffer(java.nio.ByteBuffer.allocate(256))
        android.graphics.Matrix().apply { setRotate(10f); mapPoints(floatArrayOf(1f, 2f)) }
        android.graphics.Path().apply { addCircle(4f, 4f, 3f, android.graphics.Path.Direction.CW); android.graphics.Canvas(b).drawPath(this, android.graphics.Paint()) }
        java.io.ByteArrayOutputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }


    protected val out: File = File(System.getProperty("shots.dir") ?: "build/material-shots").also { it.mkdirs() }

    // For the pictures to look at: the growing blur this Android cannot draw (see [bands]).
    init { if (System.getenv("KALENA_BLUR") != null) CoverDissolve.standIn = ::bands }

    /** The tablet's version of a phone's pictures (audit of 13-nov): EXPANDED, shots named «…_tab». */
    protected open val tablet: Boolean = false

    /** Material's light theme (3.3.0): shots named «…_claro». */
    protected open val lightTheme: Boolean = false


    protected val container: AppContainer by lazy { AppContainer(ApplicationProvider.getApplicationContext()) }

    /**
     * [playingSeed] (3.6.90): as the app since then — the screens in [seed] (a fixed palette), the
     * player in the song's own colours ([LocalSchemeBeforeBlack], [WithoutBlack]) and pages in theirs.
     */
    protected fun setMaterial(seed: Int?, content: @Composable () -> Unit) = setMaterial(seed, null, content)

    protected fun setMaterial(seed: Int?, playingSeed: Int?, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container, com.rubengb.kalena.ui.navigation.LocalLayoutClass provides if (tablet) com.rubengb.kalena.ui.navigation.LayoutClass.EXPANDED else com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) {
                val playingScheme = playingSeed?.let { androidx.compose.runtime.remember(it) { CoverScheme.colorScheme(it, dark = !lightTheme, picture = true) } }
                CompositionLocalProvider(LocalMaterialDark provides !lightTheme, LocalSchemeBeforeBlack provides playingScheme, LocalCoverFollows provides (playingSeed != null)) {
                    SonoraTheme(visual = VisualPrefs(material = true), materialScheme = CoverScheme.colorScheme(seed, dark = !lightTheme)) {
                        Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface)) { content() }
                    }
                }
            }
        }
    }

    /** Style Galaxy (3.3.0, the shots for Jorge): its dark theme, its background. */
    protected fun setGalaxy(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container, com.rubengb.kalena.ui.navigation.LocalLayoutClass provides if (tablet) com.rubengb.kalena.ui.navigation.LayoutClass.EXPANDED else com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) {
                SonoraTheme(visual = VisualPrefs(material = false, galaxy = true)) {
                    Box(Modifier.fillMaxSize().background(com.rubengb.kalena.ui.theme.Sonora.colors.background)) { content() }
                }
            }
        }
    }

    /** Puts [song] in the player as if it were playing (the real connection has no service here). */
    protected fun playing(song: com.rubengb.kalena.domain.model.Song, isPlaying: Boolean = true, durationMs: Long = 200_000) {
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>
        flow.value = com.rubengb.kalena.player.PlayerUiState(connected = true, current = song, currentIndex = 0, isPlaying = isPlaying, playWhenReady = isPlaying, durationMs = durationMs, hasNext = true, hasPrevious = true)
    }

    /** A queue of [songs] with [index] playing. */
    protected fun queue(songs: List<com.rubengb.kalena.domain.model.Song>, index: Int, isPlaying: Boolean = true) {
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>
        flow.value = com.rubengb.kalena.player.PlayerUiState(
            connected = true, current = songs[index], currentIndex = index, isPlaying = isPlaying, playWhenReady = isPlaying, durationMs = 200_000,
            queue = songs.mapIndexed { i, s -> com.rubengb.kalena.player.QueueEntry(i, s, null) }, hasNext = index < songs.lastIndex, hasPrevious = index > 0,
        )
    }

    protected fun song(title: String, artist: String) = com.rubengb.kalena.domain.model.Song(
        id = "s-" + title.hashCode(), title = title, artists = listOf(com.rubengb.kalena.domain.model.ArtistRef("a1", artist)), albumArtist = artist,
        album = "Álbum", albumId = "al1", durationMs = 200_000, trackNumber = 1, discNumber = 1, year = 2024, artwork = null,
        isFavorite = false, playCount = 0, container = "flac", trackGainDb = null, albumGainDb = null, hasLyrics = true,
    )

    /** A tab as MainScaffold's MaterialTab shows it: the light of what plays behind it (the new Material, 16-nov). */
    @androidx.compose.runtime.Composable
    protected fun AsTab(content: @androidx.compose.runtime.Composable () -> Unit) {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { MaterialAura(); content() }
    }

    /** A cover drawn here (a diagonal gradient of [hue] with rings), saved as a file the app's Artwork can show. */
    protected fun cover(name: String, hue: Float): String {
        val f = File(out, "covers/$name.png").also { it.parentFile!!.mkdirs() }
        // Real covers for pictures to show (KALENA_REAL_COVERS, a folder of pictures on this machine,
        // never in the repository) in place of the drawn ones; only with -Pshots.
        val pool = System.getProperty("shots")?.let { System.getenv("KALENA_REAL_COVERS") }?.let(::File)?.listFiles()?.filter { it.extension == "png" }?.sortedBy { it.name }
        if (!pool.isNullOrEmpty()) {
            pool[Math.floorMod(name.hashCode(), pool.size)].copyTo(f, overwrite = true)
            return f.absolutePath
        }
        if (!f.exists()) {
            val b = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 240f, 240f, android.graphics.Color.HSVToColor(floatArrayOf(hue, .7f, .75f)), android.graphics.Color.HSVToColor(floatArrayOf((hue + 40) % 360, .8f, .25f)), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 240f, 240f, p)
            p.shader = null; p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 10f
            p.color = android.graphics.Color.HSVToColor(110, floatArrayOf((hue + 20) % 360, .5f, 1f))
            for (r in 1..5) c.drawCircle(150f, 100f, r * 28f, p)
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return f.absolutePath
    }

    /**
     * Covers for [ArtworkRef]s in the pictures: any Jellyfin picture asked for («Items/<id>/Images»)
     * is served from the file [art] drew for that id (there is no server here).
     */
    protected fun fakeServerCovers() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.intercept.Interceptor { chain ->
                    val data = chain.request.data
                    val id = (data as? String)?.substringAfter("Items/", "")?.substringBefore('/')
                    // For a video, a real photo in place of the green one (-Dphoto=…).
                    val photo = System.getProperty("photo")?.takeIf { id == "zz_green" }?.let(::File)?.takeIf { it.exists() }
                    val f = photo ?: id?.takeIf { it.isNotEmpty() }?.let { File(out, "covers/$it.png") }
                    if (f != null && f.exists()) chain.withRequest(chain.request.newBuilder().data(f).build()).proceed() else chain.proceed()
                })
            }.build(),
        )
    }

    /** A picture «on the server» for [id] (see [fakeServerCovers]). */
    protected fun art(id: String, hue: Float): com.rubengb.kalena.domain.model.ArtworkRef {
        cover(id, hue)
        return com.rubengb.kalena.domain.model.ArtworkRef(id, "t")
    }

    protected fun shot(name: String) {
        val bmp: Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "$name${if (lightTheme) "_claro" else ""}${if (tablet) "_tab" else ""}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
