package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.home.materialHome
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Material's colours with real covers (Rubén, 15-dic: «me resultan muy aleatorios y sin sentido»):
 * the app as SonoraRoot puts it together — the screens' scheme, pages in their own cover's, the
 * player in what plays — for the same pictures before (env ANTES=1, run on the old code) and after.
 * Covers: env PORTADAS (a folder of .jpg/.png), copied as the server's pictures.
 */
open class ColourShots : MaterialShots() {
    private val before = System.getenv("ANTES") != null
    private val tag = if (before) "antes" else "ahora"

    private fun realCovers(): Map<String, ArtworkRef> {
        val dir = System.getenv("PORTADAS")?.let(::File)
        assumeTrue(System.getProperty("shots") != null && dir != null && dir.isDirectory)
        val covers = File(out, "covers").also { it.mkdirs() }
        return dir!!.listFiles { f -> f.extension in setOf("jpg", "png") }!!.associate { f ->
            val id = "real_" + f.nameWithoutExtension
            val bmp = android.graphics.BitmapFactory.decodeFile(f.path)
            File(covers, "$id.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            f.nameWithoutExtension to ArtworkRef(id, "t")
        }
    }

    /** As SonoraRoot: before, the screens in what plays; now, Kalena's fixed colour. */
    private fun setApp(playingCover: ArtworkRef, content: @Composable () -> Unit) {
        val seed = if (before) kotlinx.coroutines.runBlocking { CoverScheme.seedOf(container.let { androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>() }, playingCover) } else 0xFF3D7F7E.toInt()
        val screens = CoverScheme.colorScheme(seed, dark = !lightTheme)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container, com.rubengb.kalena.ui.navigation.LocalLayoutClass provides if (tablet) com.rubengb.kalena.ui.navigation.LayoutClass.EXPANDED else com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) {
                val playingScheme = rememberCoverColorScheme(playingCover, dark = !lightTheme)
                CompositionLocalProvider(LocalMaterialDark provides !lightTheme, LocalCoverFollows provides true, LocalSchemeBeforeBlack provides playingScheme) {
                    SonoraTheme(visual = VisualPrefs(material = true), materialScheme = screens) {
                        val nav = rememberNavController()
                        val navigator = remember(nav) { AppNavigator(nav) {} }
                        CompositionLocalProvider(LocalNavigator provides navigator) {
                            Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface)) { content() }
                        }
                    }
                }
            }
        }
    }

    private fun settle() { repeat(30) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) } }

    @Test fun home() {
        val c = realCovers()
        fakeServerCovers()
        val names = listOf("romance_camila_cabello", "parachutes_coldplay", "1989_taylor_swift", "divide_ed_sheeran", "future_nostalgia", "motomami_rosalia", "eternal_sunshine_ariana_grande", "evolve_imagine_dragons")
        val quick = names.mapIndexed { i, n -> QuickItem("q$i", ContextType.ALBUM, n.substringBefore('_').replaceFirstChar { it.uppercase() }, null, c[n]) }
        fun album(n: String, t: String, a: String) = com.rubengb.kalena.domain.model.Album("al_$n", t, listOf(com.rubengb.kalena.domain.model.ArtistRef("a$n", a)), 2020, 10, null, c[n], false, null)
        val feed = com.rubengb.kalena.data.repository.HomeFeed(
            quickAccess = quick,
            recentlyAdded = listOf(album("happier_than_ever", "Happier Than Ever", "Billie Eilish"), album("after_hours_weeknd", "After Hours", "The Weeknd"), album("un_verano_sin_ti", "Un Verano Sin Ti", "Bad Bunny")),
            rediscover = listOf(album("midnight_memories_one_direction", "Midnight Memories", "One Direction"), album("short_n_sweet_sabrina_carpenter", "Short n' Sweet", "Sabrina Carpenter"), album("superestrella_aitana", "SUPERESTRELLA", "Aitana")),
        )
        compose.mainClock.autoAdvance = false
        setApp(c.getValue("parachutes_coldplay")) {
            androidx.compose.foundation.lazy.LazyColumn {
                item { Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 31.dp) } }
                materialHome(feed, com.rubengb.kalena.ui.home.MaterialHomeExtras(), emptyList(), compact = !tablet, onQuick = {}, playingContextId = null, onPlayMix = {}, onPlayWeek = {}, onAlbum = {}, onArtist = {}, onStation = {})
            }
        }
        settle()
        shot("color_inicio_$tag")
    }

    private fun albumPage(name: String, title: String, who: String) {
        val c = realCovers()
        fakeServerCovers()
        val cover = c.getValue(name)
        val songs = (1..9).map { song("Canción $it", who).copy(id = "$name$it", durationMs = 200_000L) }
        compose.mainClock.autoAdvance = false
        setApp(c.getValue("parachutes_coldplay")) {
            MaterialPageTheme(cover) {
                MaterialCollectionPage(
                    title = title, who = who, meta = "Álbum · 2020 · 9 canciones", cover = cover, localCover = null, songs = songs,
                    onBack = {}, onPlay = {}, onShuffle = {}, onWho = {}, menu = emptyList(), contentPadding = PaddingValues(bottom = 120.dp),
                    listState = androidx.compose.foundation.lazy.LazyListState(),
                )
            }
        }
        settle()
        shot("color_album_${name.substringBefore('_')}_$tag")
    }

    @Test fun albumBlue() = albumPage("divide_ed_sheeran", "Lullaby Renditions", "Ed Sheeran")
    @Test fun albumBeige() = albumPage("1989_taylor_swift", "1989", "Taylor Swift")

    @Test fun player() {
        val c = realCovers()
        fakeServerCovers()
        playing(song("Yellow", "Coldplay").copy(artwork = c.getValue("parachutes_coldplay")), isPlaying = true)
        compose.mainClock.autoAdvance = false
        setApp(c.getValue("parachutes_coldplay")) {
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalPlayerMorph provides morph) {
                WithoutBlack { MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {}) }
            }
        }
        settle()
        shot("color_reproductor_$tag")
    }

    /**
     * An artist with Apple's colours (Rubén, 15-dic, «igual que Apple»): the page in the colour Apple
     * gives its video, the buttons in the artist's key colour exactly (their logo's), as Apple Music.
     */
    private fun appleArtist(tagName: String, name: String, logoColour: Int?, bg: String?, key: String) {
        val c = realCovers()
        fakeServerCovers()
        val logoFile = File(out, "logo_$tagName.png")
        if (logoColour != null) run {
            val bmp = android.graphics.Bitmap.createBitmap(1200, 300, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(bmp)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = logoColour; textSize = 170f; typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD); textAlign = android.graphics.Paint.Align.CENTER }
            cv.drawText(name.uppercase(), 600f, 215f, paint)
            logoFile.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val photo = c.getValue("after_hours_weeknd")
        val top = (1..5).map { song("Canción $it", name).copy(id = "$tagName$it", artwork = c.values.elementAt(it)) }
        val apple = bg?.let { com.rubengb.kalena.data.artwork.AppleArt("x/{w}x{h}bb.jpg", 1000, 1000, bgColor = it) }
        compose.mainClock.autoAdvance = false
        setApp(c.getValue("parachutes_coldplay")) {
            ArtistColours(photo, apple = apple, keyColour = key, logo = logoColour?.let { android.net.Uri.fromFile(logoFile).toString() }) {
                MaterialArtistPage(
                    logo = logoColour?.let { android.net.Uri.fromFile(logoFile).toString() },
                    name = name, photo = photo, face = photo, topSongs = top, albums = emptyList(), favorite = false,
                    onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                    contentPadding = PaddingValues(bottom = 184.dp), listState = androidx.compose.foundation.lazy.LazyListState(),
                )
            }
        }
        settle()
        shot("color_artista_${tagName}_$tag")
    }

    // Troye Sivan (orange logo, dark green page) and DJO (dark blue logo, navy page), as in Apple Music.
    /**
     * Rubén, 15-dic (Lola Indigo, «cada uno va por libre»): the page, the song lit on it, the
     * mini-player and the bar. The page and the lit song in the page's colour; the mini-player and
     * the bar in the colour of the song that plays (as the player they open into).
     */
    @Test fun artistWithBottom() {
        val c = realCovers()
        fakeServerCovers()
        val photo = c.getValue("after_hours_weeknd")
        val top = (1..5).map { song("Canción $it", "Lola Indigo").copy(id = "lola$it", artwork = c.values.elementAt(it)) }
        val playingCover = c.getValue("romance_camila_cabello")
        playing(top[0].copy(artwork = playingCover), isPlaying = true)
        val apple = com.rubengb.kalena.data.artwork.AppleArt("x/{w}x{h}bb.jpg", 1000, 1000, bgColor = "5b605c")
        compose.mainClock.autoAdvance = false
        setApp(playingCover) {
            ArtistColours(photo, apple = apple, keyColour = null, logo = null) {
                MaterialArtistPage(
                    logo = null, name = "Lola Indigo", photo = photo, face = photo, topSongs = top, albums = emptyList(), favorite = false,
                    onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                    contentPadding = PaddingValues(bottom = 184.dp), listState = androidx.compose.foundation.lazy.LazyListState(),
                )
            }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val fold = remember { com.rubengb.kalena.ui.navigation.MaterialNavFold(scope) }
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                if (!before) PlayingColours {
                    com.rubengb.kalena.ui.navigation.CiderBottomArea(fold, true, null, LocalNavigator.current as com.rubengb.kalena.ui.navigation.AppNavigator, onExpandPlayer = {}, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), maxWidth = 560.dp)
                } else com.rubengb.kalena.ui.navigation.CiderBottomArea(fold, true, null, LocalNavigator.current as com.rubengb.kalena.ui.navigation.AppNavigator, onExpandPlayer = {}, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), maxWidth = 560.dp)
            }
        }
        settle()
        shot("color_artista_abajo_$tag")
    }

    @Test fun artistOrange() = appleArtist("troye", "Troye Sivan", 0xFFF26B3A.toInt(), "1f2b1c", "f26b3a")
    @Test fun artistDarkBlue() = appleArtist("djo", "DJO", 0xFF1B3A5C.toInt(), "0d1a2a", "1e5a9c")
    // No Apple picture on top (the phone, no video): the page in its photo's colour, the buttons still
    // in the artist's (Rubén, 15-dic: «los cambios son para todos los artistas»).
    @Test fun artistKeyOnly() = appleArtist("solo_color", "Troye Sivan", 0xFFF26B3A.toInt(), null, "f26b3a")
    // Adele: a white logo, Apple's key colour light blue: the buttons go white, the logo's (Rubén,
    // 15-dic: «los botones van del color del logo y ya»).
    // A long name with no logo, whole (Rubén, 15-dic: «Sabrina Carpe…», «King Gizzard …»).
    @Test fun artistLongName() = appleArtist("nombre_largo", "King Gizzard & The Lizard Wizard", null, null, "e8d86a")
    @Test fun artistLongName2() = appleArtist("sabrina", "Sabrina Carpenter", null, null, "ffffff")
    @Test fun artistLogoNotKey() = appleArtist("adele", "Adele", 0xFFFFFFFF.toInt(), "6b6a66", "a8d8f0")
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ColourShotsTablet : ColourShots() { override val tablet = true }
