package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.home.QuickAccessGrid
import org.junit.Assume.assumeTrue
import org.junit.Test
import com.rubengb.kalena.ui.home.materialHome
import java.io.File

/** Inicio's pieces in style Material. */
open class HomeShots : MaterialShots() {
    @Test fun recents() {
        assumeTrue(System.getProperty("shots") != null)
        val items = listOf(
            Triple("Romance", ContextType.ALBUM, 352f), Triple("Imagine Dragons", ContextType.ARTIST, 280f), Triple("LOS40", ContextType.PLAYLIST, 0f),
            Triple("Believer", ContextType.ALBUM, 285f), Triple("Camila Cabello", ContextType.ARTIST, 330f), Triple("FOUR", ContextType.ALBUM, 30f),
            Triple("Safe and Sound", ContextType.ALBUM, 160f), Triple("Una playlist con un nombre muy largo", ContextType.PLAYLIST, 210f),
        ).mapIndexed { i, (t, k, h) -> QuickItem(if (t == "LOS40") "radio:los40" else "q$i", k, t, null, null, localCover = cover("q$i", h)) }
        setMaterial(0xFFE91E63.toInt()) {
            Column(Modifier.padding(top = 24.dp)) { QuickAccessGrid(items, 2, playingContextId = "q3") {} }
        }
        compose.waitForIdle()
        repeat(10) { Thread.sleep(200); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        shot("home_recents")
    }

    @Test fun sections() {
        assumeTrue(System.getProperty("shots") != null)
        val mixes = (1..3).map { com.rubengb.kalena.data.repository.SmartMix("m$it", "Mezcla $it", "Camila Cabello, Dua Lipa, Aitana y más", com.rubengb.kalena.data.repository.MixSource.Favorites, covers = List(4) { k -> com.rubengb.kalena.domain.model.ArtworkRef("x$it$k", null) }) }
        setMaterial(0xFF3D7F7E.toInt()) {
            Column {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 31.dp)
                }
                com.rubengb.kalena.ui.components.SectionHeader("Mezclas del día", subtitle = "Creadas al momento con tu propia música")
                com.rubengb.kalena.ui.components.Carousel(mixes, key = { it.key }) { com.rubengb.kalena.ui.home.SmartMixCard(it) {} }
                com.rubengb.kalena.ui.components.SectionHeader("Vuelve a escuchar", onSeeAll = {})
            }
        }
        compose.waitForIdle()
        shot("home_sections")
    }

    /** A station logo as the prototype draws them: its colour and the name in white. */
    private fun logo(name: String, color: Int): String {
        val f = File(out, "covers/logo_${name.hashCode()}.png").also { it.parentFile!!.mkdirs() }
        val b = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); c.drawColor(color)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE; textSize = 46f; isFakeBoldText = true; textAlign = android.graphics.Paint.Align.CENTER }
        c.drawText(name, 120f, 136f, p)
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f.absolutePath
    }

    /** The whole of Inicio in style Material, top to bottom, with the prototype's example music. */
    @Test fun whole() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val ar = { n: String -> listOf(com.rubengb.kalena.domain.model.ArtistRef("a" + n.hashCode(), n)) }
        fun album(id: String, t: String, a: String, h: Float) = com.rubengb.kalena.domain.model.Album(id, t, ar(a), 2019, 10, null, art(id, h), false, null)
        val quick = listOf(
            Triple("Romance", ContextType.ALBUM, 352f), Triple("Imagine Dragons", ContextType.ARTIST, 280f), Triple("LOS40", ContextType.PLAYLIST, 0f),
            Triple("Believer", ContextType.ALBUM, 285f), Triple("Camila Cabello", ContextType.ARTIST, 330f), Triple("FOUR", ContextType.ALBUM, 30f),
            Triple("Safe and Sound", ContextType.ALBUM, 160f), Triple("Cadena 100", ContextType.PLAYLIST, 320f),
        ).mapIndexed { i, (t, k, h) -> QuickItem(if (k == ContextType.PLAYLIST) "radio:q$i" else "q$i", k, t, null, null, localCover = cover("q$i", h)) }
        // 22-dic: the mixes the app makes now (ForYou: one per style the user hears, favourites, a decade).
        val mixes = listOf(
            Triple("Mezcla de Camila Cabello", "Con Aitana, Dua Lipa y Tate McRae", 200f),
            Triple("Mezcla de Imagine Dragons", "Con OneRepublic, Coldplay y Linkin Park", 120f),
            Triple("Mezcla de One Direction", "Con Shawn Mendes y Harry Styles", 30f),
            Triple("Tus favoritas al azar", "Tus canciones con corazón, mezcladas", 280f),
            Triple("Viaje a los 2010", "Canciones al azar de 2010 a 2019", 320f),
        ).mapIndexed { k, (name, who, h) ->
            com.rubengb.kalena.data.repository.SmartMix("m$k", name, who, com.rubengb.kalena.data.repository.MixSource.Favorites, covers = List(4) { j -> art("mx$k$j", (h + j * 50) % 360) })
        }
        val feed = com.rubengb.kalena.data.repository.HomeFeed(
            quickAccess = quick,
            smartMixes = mixes,
            recentlyAdded = listOf(album("cx", "C,XOXO", "Camila Cabello", 190f), album("su", "SUPERESTRELLA", "Aitana", 230f), album("sh", "Shawn Mendes", "Shawn Mendes", 110f)),
            rediscover = listOf(album("ma", "Made In The A.M.", "One Direction", 15f), album("fo", "FOUR", "One Direction", 40f), album("ti", "In A Tidal Wave", "Capital Cities", 160f)),
            undiscovered = listOf(album("sm", "Smoke + Mirrors", "Imagine Dragons", 60f), album("sw", "Shawn Mendes", "Shawn Mendes", 100f)),
            recentArtists = listOf(com.rubengb.kalena.domain.model.Artist("aid", "Imagine Dragons", art("aid", 50f), null, null, false)),
            newForYou = listOf(album("cx", "C,XOXO", "Camila Cabello", 190f), album("su", "SUPERESTRELLA", "Aitana", 230f), album("sh", "Shawn Mendes", "Shawn Mendes", 110f), album("ss", "So Close To What", "Tate McRae", 300f), album("ra", "Radical Optimism", "Dua Lipa", 260f)),
            essentials = listOf("Camila Cabello", "Imagine Dragons", "Aitana", "One Direction", "Dua Lipa", "Shawn Mendes").mapIndexed { i, n ->
                com.rubengb.kalena.domain.model.Artist("ea$i", n, art("ea$i", (i * 60f + 10f) % 360), null, null, false)
            },
            radios = listOf(
                com.rubengb.kalena.data.repository.RadioPick("ra1", "Radio de Tate McRae", "", art("ra1", 300f), true),
                com.rubengb.kalena.data.repository.RadioPick("ra2", "Radio de «Believer»", "", art("ra2", 285f), false),
                com.rubengb.kalena.data.repository.RadioPick("ra3", "Radio de Aitana", "", art("ra3", 230f), true),
                com.rubengb.kalena.data.repository.RadioPick("ra4", "Radio de «Night Changes»", "", art("ra4", 40f), false),
            ),
            forgottenFavorites = listOf("Señorita" to "Shawn Mendes", "Thunder" to "Imagine Dragons", "Mon Amour" to "Aitana", "Story of My Life" to "One Direction", "Havana" to "Camila Cabello")
                .mapIndexed { i, (t, a) -> song(t, a).copy(artwork = art("ff$i", (i * 50f + 90f) % 360)) },
            discover = com.rubengb.kalena.data.repository.SmartMix("discover", "Descubre en tu biblioteca", "50 canciones que aún no has puesto", com.rubengb.kalena.data.repository.MixSource.Songs(emptyList()), List(4) { j -> art("dc$j", (j * 90f + 45f) % 360) }),
        )
        val week = listOf("Shameless" to "Camila Cabello", "I LUV IT (feat. Playboi Carti)" to "Camila Cabello", "Believer" to "Imagine Dragons", "Night Changes" to "One Direction", "Safe and Sound" to "Capital Cities")
            .mapIndexed { i, (t, a) -> song(t, a).copy(artwork = art("w$i", (i * 70f + 340f) % 360)) }
        val extras = com.rubengb.kalena.ui.home.MaterialHomeExtras(week, com.rubengb.kalena.ui.material.HomeDay.OnThisDay("mm", "Midnight Memories", "One Direction", art("mm", 20f), 2024))
        val stations = listOf("LOS40" to 0xFFB1002A.toInt(), "Classic" to 0xFF1D1D1F.toInt(), "Cadena 100" to 0xFFE5007E.toInt(), "Europa FM" to 0xFF0A3D91.toInt())
            .map { (n, c) -> com.rubengb.kalena.data.radio.RadioStation("u$n", n, "http://x", customLogo = logo(n, c)) }
        lateinit var st: androidx.compose.foundation.lazy.LazyListState
        setMaterial(0xFF6750A4.toInt()) {
            st = androidx.compose.foundation.lazy.rememberLazyListState()
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) {
            androidx.compose.foundation.lazy.LazyColumn(state = st) {
                item { androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 31.dp) } }
                run {
                    materialHome(feed, extras, stations, compact = !tablet, onQuick = {}, playingContextId = null, onPlayMix = {}, onPlayWeek = {}, onAlbum = {}, onArtist = {}, onStation = {})
                }
            }
            }
        }
        for ((part, px) in listOf("whole_0" to 0f, "whole_1" to 1900f, "whole_2" to 1900f, "whole_3" to 1900f, "whole_4" to 1900f)) {
            if (px > 0f) compose.runOnIdle { kotlinx.coroutines.runBlocking<Unit> { st.dispatchRawDelta(if (tablet) 1400f else px) } }
            compose.waitForIdle()
            repeat(25) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
            shot(part)
        }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class HomeShotsTablet : HomeShots() {
    override val tablet = true
}
