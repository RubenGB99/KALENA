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

    protected val out: File = File(System.getProperty("shots.dir") ?: "build/material-shots").also { it.mkdirs() }

    /** The tablet's version of a phone's pictures (audit of 13-nov): EXPANDED, shots named «…_tab». */
    protected open val tablet: Boolean = false
    /** One of the designs to choose from (14-nov, «Fondo (prueba)»): shots named «…_A», «…_B», «…_C». */
    protected open val look: com.rubengb.kalena.data.settings.MaterialLook = com.rubengb.kalena.data.settings.MaterialLook.PLAIN
    protected val vivid: Boolean get() = look != com.rubengb.kalena.data.settings.MaterialLook.PLAIN

    protected val container: AppContainer by lazy { AppContainer(ApplicationProvider.getApplicationContext()) }

    protected fun setMaterial(seed: Int?, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container, com.rubengb.kalena.ui.navigation.LocalLayoutClass provides if (tablet) com.rubengb.kalena.ui.navigation.LayoutClass.EXPANDED else com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) {
                SonoraTheme(visual = VisualPrefs(material = true, look = look), materialScheme = CoverScheme.colorScheme(seed)) {
                    Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface)) { content() }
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

    /** A cover drawn here (a diagonal gradient of [hue] with rings), saved as a file the app's Artwork can show. */
    protected fun cover(name: String, hue: Float): String {
        val f = File(out, "covers/$name.png").also { it.parentFile!!.mkdirs() }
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

    /**
     * «Más color»: something playing whose cover gives the colour (a real photo with -Pphoto,
     * served as «zz_green»; else a drawn one of [hue]).
     */
    protected fun vividSong(title: String = "SUPERESTRELLA", artist: String = "Aitana", hue: Float = 330f) {
        fakeServerCovers()
        val ref = if (System.getProperty("photo") != null) com.rubengb.kalena.domain.model.ArtworkRef("zz_green", "t") else art("vivid_$title".hashCode().toString(), hue)
        playing(song(title, artist).copy(artwork = ref), isPlaying = false)
    }

    /** A picture «on the server» for [id] (see [fakeServerCovers]). */
    protected fun art(id: String, hue: Float): com.rubengb.kalena.domain.model.ArtworkRef {
        cover(id, hue)
        return com.rubengb.kalena.domain.model.ArtworkRef(id, "t")
    }

    protected fun shot(name: String) {
        val bmp: Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "$name${if (tablet) "_tab" else ""}${when (look) { com.rubengb.kalena.data.settings.MaterialLook.PLAIN -> ""; com.rubengb.kalena.data.settings.MaterialLook.COLOR -> "_A"; com.rubengb.kalena.data.settings.MaterialLook.IMAGE -> "_B"; com.rubengb.kalena.data.settings.MaterialLook.MIX -> "_C"; com.rubengb.kalena.data.settings.MaterialLook.SHAPES -> "_formas"; com.rubengb.kalena.data.settings.MaterialLook.TONAL -> "_tonal"; com.rubengb.kalena.data.settings.MaterialLook.EDITORIAL -> "_editorial" }}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
