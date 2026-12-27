package com.rubengb.kalena.ui.material

import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.HomeFeed
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.home.HomeHeader
import com.rubengb.kalena.ui.home.MaterialHomeExtras
import com.rubengb.kalena.ui.home.galaxyExtraSection
import com.rubengb.kalena.ui.home.homeSection
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 27-dic (Jorge: «Galaxy se está quedando obsoleta y aburrida»): Galaxy's whole Inicio as it is, with
 * every section full, scrolled down page by page, to compare with the proposals for its new look.
 */
open class GalaxyInicioShots : MaterialShots() {
    protected val oneUiTabs = listOf(
        androidx.compose.material.icons.Icons.Rounded.Home to "Inicio", androidx.compose.material.icons.Icons.Rounded.Search to "Buscar",
        androidx.compose.material.icons.Icons.Rounded.LibraryMusic to "Biblioteca", androidx.compose.material.icons.Icons.Rounded.Radio to "Radio",
    )
    private fun feed(): HomeFeed {
        val ar = { n: String -> listOf(ArtistRef("a" + n.hashCode(), n)) }
        fun album(id: String, t: String, a: String, h: Float) = com.rubengb.kalena.domain.model.Album(id, t, ar(a), 2019, 10, null, art(id, h), false, null)
        fun songs(p: String, h: Float) = listOf("Shameless" to "Camila Cabello", "Believer" to "Imagine Dragons", "Night Changes" to "One Direction", "Espresso" to "Sabrina Carpenter", "Mon Amour" to "Aitana", "Levitating" to "Dua Lipa")
            .mapIndexed { i, (t, a) -> song(t, a).copy(id = "$p$i", artwork = art("$p$i", (h + i * 60f) % 360)) }
        val names = listOf("C,XOXO", "Imagine Dragons", "LOS40", "Short n' Sweet", "Aitana", "Midnights", "Favoritas", "SOUR")
        val quick = names.mapIndexed { i, n -> QuickItem("q$i", if (i % 3 == 1) ContextType.ARTIST else if (i % 3 == 2) ContextType.PLAYLIST else ContextType.ALBUM, n, null, null, localCover = cover("q$i", i * 45f)) }
        return HomeFeed(
            quickAccess = quick,
            smartMixes = listOf("Camila Cabello" to "Con Aitana, Dua Lipa y Tate McRae", "Imagine Dragons" to "Con Coldplay, OneRepublic y Bastille", "Aitana" to "Con Lola Índigo, Ana Mena y Quevedo")
                .mapIndexed { i, (n, s) -> SmartMix("m$i", "Mezcla de $n", s, MixSource.Style(listOf("a")), List(4) { art("m$i$it", (i * 110f + it * 70f) % 360) }) },
            discover = SmartMix("discover", "Descubre en tu biblioteca", "50 canciones sin escuchar, según tu estilo", MixSource.Songs(emptyList()), List(4) { art("dc$it", it * 90f + 45f) }),
            newForYou = listOf(album("cx", "C,XOXO", "Camila Cabello", 190f), album("su", "SUPERESTRELLA", "Aitana", 230f), album("ss", "So Close To What", "Tate McRae", 300f), album("rd", "Radical Optimism", "Dua Lipa", 20f)),
            essentials = listOf("Camila Cabello", "Imagine Dragons", "Aitana", "Dua Lipa").mapIndexed { i, n -> com.rubengb.kalena.domain.model.Artist("e$i", n, art("e$i", i * 70f), null, null, false) },
            radios = listOf(
                com.rubengb.kalena.data.repository.RadioPick("r1", "Radio de Tate McRae", "Artistas similares", art("r1", 300f), true),
                com.rubengb.kalena.data.repository.RadioPick("r2", "Radio de «Believer»", "Canciones similares", art("r2", 285f), false),
            ),
            forgottenFavorites = songs("ff", 90f),
            recentAlbums = listOf(album("ra0", "Romance", "Camila Cabello", 350f), album("ra1", "Midnights", "Taylor Swift", 220f), album("ra2", "SOUR", "Olivia Rodrigo", 280f), album("ra3", "Evolve", "Imagine Dragons", 160f)),
            recentlyAdded = listOf(album("rad0", "C,XOXO", "Camila Cabello", 190f), album("rad1", "SUPERESTRELLA", "Aitana", 230f), album("rad2", "GUTS", "Olivia Rodrigo", 270f)),
            recentArtists = listOf("Imagine Dragons" to 50f, "Aitana" to 320f, "Dua Lipa" to 200f, "Tate McRae" to 300f).map { (n, h) -> com.rubengb.kalena.domain.model.Artist("ar$n", n, art("ar$n", h), null, null, false) },
            mostPlayed = songs("mp", 30f),
            recentSongs = songs("rs", 150f),
            favoriteAlbums = listOf(album("fa1", "Short n' Sweet", "Sabrina Carpenter", 60f), album("fa2", "Future Nostalgia", "Dua Lipa", 320f)),
            favoriteSongs = songs("fs", 300f),
            playlists = listOf("Verano 2025", "Para correr", "Noches tranquilas", "Coche").mapIndexed { i, n -> com.rubengb.kalena.domain.model.Playlist("pl$i", n, 20 + i, null, art("pl$i", i * 90f)) },
            forgotten = listOf(album("fg1", "Red", "Taylor Swift", 0f), album("fg2", "Lover", "Taylor Swift", 330f)),
            decade = com.rubengb.kalena.data.repository.DecadePick(2010, listOf(album("dc1", "1989", "Taylor Swift", 200f), album("dc2", "Night Visions", "Imagine Dragons", 100f))),
            rediscover = listOf(album("rd1", "FOUR", "One Direction", 40f), album("rd2", "Divide", "Ed Sheeran", 180f)),
            undiscovered = listOf(album("ud1", "Smoke + Mirrors", "Imagine Dragons", 60f)),
        )
    }

    /** Galaxy as the app shows it, dark or light. */
    private fun galaxy(light: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalAppContainer provides container, com.rubengb.kalena.ui.navigation.LocalLayoutClass provides if (tablet) com.rubengb.kalena.ui.navigation.LayoutClass.EXPANDED else com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) {
                com.rubengb.kalena.ui.theme.SonoraTheme(themeMode = if (light) com.rubengb.kalena.data.settings.ThemeMode.LIGHT else com.rubengb.kalena.data.settings.ThemeMode.DARK, visual = com.rubengb.kalena.ui.theme.VisualPrefs(material = false, galaxy = true)) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(com.rubengb.kalena.ui.theme.Sonora.colors.background)) { content() }
                }
            }
        }
    }

    @Test fun hoy() = inicio(com.rubengb.kalena.ui.home.GalaxyHomeLook.TODAY, "galaxy_inicio_hoy")
    @Test fun aurora() = inicio(com.rubengb.kalena.ui.home.GalaxyHomeLook.AURORA, "galaxy_inicio_luz")
    @Test fun oneui() = inicio(com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI, "galaxy_inicio_oneui")
    @Test fun oneuiMovimiento() { if (!tablet) inicio(com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI, "x", movie = true) }
    @Test fun oneuiClaro() = inicio(com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI, "galaxy_inicio_oneui_claro", light = true)
    @Test fun cristal() = inicio(com.rubengb.kalena.ui.home.GalaxyHomeLook.GLASS, "galaxy_inicio_estrellas")

    private fun inicio(look: com.rubengb.kalena.ui.home.GalaxyHomeLook, name: String, light: Boolean = false, movie: Boolean = false) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        // (The aurora never stops moving: the clock by hand, or the screen is never idle.)
        compose.mainClock.autoAdvance = false
        val feed = feed()
        val avatar = art("avatar", 40f)
        val week = listOf("Shameless" to "Camila Cabello", "Believer" to "Imagine Dragons", "Night Changes" to "One Direction", "Espresso" to "Sabrina Carpenter", "Safe and Sound" to "Capital Cities")
            .mapIndexed { i, (t, a) -> song(t, a).copy(id = "w$i", artwork = art("w$i", i * 60f)) }
        val extras = MaterialHomeExtras(week, HomeDay.OnThisDay("al1", "Midnight Memories", "One Direction", art("otd", 30f), 2024))
        val stations = container.radio.kalena.value.take(4)
        lateinit var st: LazyListState
        galaxy(light) {
            st = rememberLazyListState()
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, com.rubengb.kalena.ui.home.LocalGalaxyHomeLook provides look) {
              androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                if (look == com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(com.rubengb.kalena.ui.home.OneUi.page))
                if (look == com.rubengb.kalena.ui.home.GalaxyHomeLook.GLASS) com.rubengb.kalena.ui.home.HomeStars(shift = { st.firstVisibleItemIndex * 400f + st.firstVisibleItemScrollOffset })
                LazyColumn(Modifier.fillMaxSize(), state = st) {
                    item {
                        if (look == com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI) {
                            com.rubengb.kalena.ui.home.OneUiWash(com.rubengb.kalena.ui.theme.rememberArtworkColors(feed.smartMixes.first().covers.first()).vibrant)
                            androidx.compose.foundation.layout.Box(Modifier.statusBarsPadding()) { com.rubengb.kalena.ui.home.OneUiTopBar("Kalena", listOf(androidx.compose.material.icons.Icons.Rounded.Search to "Buscar"), avatar = avatar) }
                        }
                        else HomeHeader(com.rubengb.kalena.data.settings.HomeHeaderStyle.LEFT)
                    }
                    for (s in HomeSection.entries) when (s) {
                        HomeSection.WEEK, HomeSection.ON_THIS_DAY, HomeSection.ARTIST_OF_DAY, HomeSection.STATIONS ->
                            galaxyExtraSection(s, feed, extras, stations, onPlayWeek = {}, onSongMore = {}, onAlbum = {}, onArtist = {}, onStation = {}, playingId = null)
                        else -> homeSection(s, feed, favorites = true, onSongClick = { _, _, _ -> }, onSongMore = {}, navigatorAlbum = {}, navigatorArtist = {}, navigatorPlaylist = {},
                            onSeeAllPlaylists = {}, onPlayMix = {}, onQuick = {}, playingContextId = null, columns = if (tablet) 4 else 2)
                    }
                    item { Spacer(Modifier.height(120.dp)) }
                }
                if (look == com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI) {
                    val scrolled by com.rubengb.kalena.ui.home.rememberScrolledFrom(st)
                    com.rubengb.kalena.ui.home.OneUiScrolledBar(scrolled, listOf(androidx.compose.material.icons.Icons.Rounded.Search to "Buscar"), avatar)
                }
                if (look == com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI) com.rubengb.kalena.ui.home.OneUiTabBar(oneUiTabs, 0, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding())
              }
            }
        }
        compose.waitForIdle()
        if (movie) {
            // Frames of the first scroll: the bar gathering into its pill, the sections rising in.
            repeat(12) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
            for (f in 0 until 48) {
                if (f in 4 until 26) compose.runOnIdle { kotlinx.coroutines.runBlocking<Unit> { st.dispatchRawDelta(70f) } }
                org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(33)
                val b = compose.onRoot().captureToImage().asAndroidBitmap()
                val small = android.graphics.Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
                java.io.File(out, "oneui_mov_%03d.png".format(f)).outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
            return
        }
        for (i in 0 until 10) {
            if (i > 0) compose.runOnIdle { kotlinx.coroutines.runBlocking<Unit> { st.dispatchRawDelta(if (tablet) 1300f else 2000f) } }
            repeat(12) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
            shot("${name}_$i")
            if (!st.canScrollForward) break
        }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyInicioTabletShots : GalaxyInicioShots() {
    override val tablet = true
}
