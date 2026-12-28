package com.rubengb.kalena.ui.material

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.NameGuidPair
import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.data.repository.LibraryEntry
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Biblioteca as one list (3.13.0; Rubén, 23-dic: «el 2 creo que queda mejor si le haces un diseño
 * inteligente y que quede bien en todos los aspectos»), in the whole app: its bar and its player.
 */
open class LibraryListShots : MaterialShots() {
    protected fun settle(n: Int = 25) = repeat(n) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    private val pool = File(System.getenv("KALENA_REAL_COVERS") ?: "/none").listFiles()?.filter { it.extension == "png" }?.sortedBy { it.name }.orEmpty()
    private var used = 0
    private fun pic(id: String, i: Int = used++): com.rubengb.kalena.domain.model.ArtworkRef {
        val r = art(id, i * 40f % 360)
        if (pool.isNotEmpty()) pool[i % pool.size].copyTo(File(out, "covers/$id.png"), overwrite = true)
        return r
    }
    protected val open = MutableStateFlow(0)

    /** The one test a class of captures adds: those it inherits run where they belong, not again in each of its sizes. */
    protected open val only: String? = null
    protected var back: androidx.activity.OnBackPressedDispatcher? = null
    @get:org.junit.Rule val testName = org.junit.rules.TestName()
    @org.junit.Before fun onlyItsOwn() { only?.let { org.junit.Assume.assumeTrue(testName.methodName.startsWith(it)) } }

    /** The bar and the screens in the colours of the cover that plays. */
    protected open val coverColours = false

    protected fun app(real: Boolean = true) {
        fakeServerCovers()
        com.rubengb.kalena.ui.library.LibraryOrderStore.put("all", "RECENT"); com.rubengb.kalena.ui.library.LibraryOrderStore.put("all_view", "list")
        var at = 1_000_000L
        fun al(t: String, by: String) = LibraryEntry("album", "al" + t.hashCode(), t, by, pic("al" + t.hashCode()), heard = at--)
        fun ar(t: String, n: Int) = LibraryEntry("artist", "ar" + t.hashCode(), t, "$n álbumes", pic("ar" + t.hashCode()), heard = at--)
        fun pl(t: String, n: Int) = LibraryEntry("playlist", "pl" + t.hashCode(), t, "$n canciones", pic("pl" + t.hashCode()), added = at--)
        val entries = listOf(
            al("So Close To What", "Tate McRae"), ar("Dua Lipa", 4), pl("Para el coche", 86), al("Radical Optimism", "Dua Lipa"), al("C,XOXO", "Camila Cabello"), ar("Aitana", 5), al("FOUR (Deluxe)", "One Direction"),
            pl("GalaxyFest", 142), al("Alpha", "Aitana"), ar("Tate McRae", 3), al("Short n’ Sweet", "Sabrina Carpenter"), al("Fine Line", "Harry Styles"), pl("Gimnasio", 54), al("MOTOMAMI", "ROSALÍA"), ar("Sabrina Carpenter", 4),
            al("LOOM", "Imagine Dragons"), al("Future Nostalgia", "Dua Lipa"), ar("Imagine Dragons", 7), al("Un Verano Sin Ti", "Bad Bunny"), al("1989", "Taylor Swift"),
        )
        runBlocking {
            container.cache.put("library-entries", ListSerializer(LibraryEntry.serializer()), entries)
            val dto = ListSerializer(BaseItemDto.serializer())
            container.cache.put("playlists", dto, entries.filter { it.kind == "playlist" }.map { BaseItemDto(id = it.id, name = it.title, type = "Playlist", childCount = 54, imageTags = mapOf("Primary" to "t")) })
            entries.filter { it.kind == "album" }.forEach { a ->
                val who = listOf(NameGuidPair(name = a.by, id = "ar" + a.by.hashCode()))
                container.cache.put("album:" + a.id, dto, listOf(BaseItemDto(id = a.id, name = a.title, type = "MusicAlbum", albumArtist = a.by, artists = listOf(a.by), albumArtists = who, artistItems = who, productionYear = 2025, imageTags = mapOf("Primary" to "t"))) +
                    listOf("Miss possessive", "2 hands", "Revolving door", "bloodonmyhands", "Dear god", "Purple lace bra", "Sports car", "Signs", "I know love", "Like I do").mapIndexed { i, t ->
                        BaseItemDto(id = a.id + "s$i", name = t, type = "Audio", artists = listOf(a.by), artistItems = who, albumArtists = who, album = a.title, albumId = a.id, indexNumber = i + 1, runTimeTicks = (150L + i * 7) * 10_000_000, albumPrimaryImageTag = "t")
                    })
            }
            container.libraryPins.load()
            listOf("Tate McRae", "Para el coche", "So Close To What").reversed().forEach { t ->
                val e = entries.first { it.title == t }
                if (container.libraryPins.pins.value.none { it.id == e.id }) container.libraryPins.toggle(LibraryPins.Pin(e.kind, e.id, e.title, e.artwork!!.itemId, "t"))
            }
        }
        playing(song("Sports car", "Tate McRae").copy(artwork = entries.first().artwork), isPlaying = true)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            // As the app itself: the colours of what plays, changing with it.
            val now = if (coverColours) rememberCoverColorScheme(container.player.state.collectAsState().value.current?.artwork, dark = !lightTheme) else null
            val app: @androidx.compose.runtime.Composable () -> Unit = { MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE) }
            if (now == null) app() else androidx.compose.runtime.CompositionLocalProvider(LocalSchemeBeforeBlack provides now) {
                androidx.compose.material3.MaterialTheme(now, typography = androidx.compose.material3.MaterialTheme.typography, content = app)
            }
        }
        settle()
        compose.onAllNodesWithContentDescription("Biblioteca").onFirst().performClick()
        settle(35)
    }
    protected fun tap(text: String) { compose.onAllNodesWithText(text).onFirst().performClick(); settle(20) }

    @Test fun everything() {
        app()
        compose.onNodeWithContentDescription("Todo").assertIsSelected()
        compose.onAllNodesWithText("Playlist · 86 canciones").onFirst().assertIsDisplayed()
        if (System.getProperty("shots") != null) shot("biblio_todo")
        // By name: the letters over them, what is pinned stays on top without one.
        compose.onNodeWithContentDescription("Ordenar: Recientes").performClick(); settle(15)
        tap("Nombre")
        if (System.getProperty("shots") != null) shot("biblio_nombre")
        if (!tablet) compose.onAllNodesWithText("A").onFirst().assertExists()
        compose.onNodeWithContentDescription("Ver en cuadrícula").performClick(); settle(20)
        if (System.getProperty("shots") != null) shot("biblio_cuadricula")
    }

    /** A song's name is not in «Todo»: the search says so and goes on in Canciones. */
    @Test fun searchingASong() {
        app()
        compose.onAllNodesWithContentDescription("Buscar en la biblioteca").onFirst().performClick(); settle(15)
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("zzz"); settle(40)
        compose.onNodeWithText("Buscar «zzz» en Canciones").assertIsDisplayed()
        if (System.getProperty("shots") != null) shot("biblio_sin_resultados")
        Unit
    }

    @Test fun playlistsSection() {
        app()
        choose("Playlists")
        compose.onNodeWithContentDescription("Playlists").assertIsSelected()
        assertTrue(compose.onAllNodesWithText("GalaxyFest").fetchSemanticsNodes().isNotEmpty())
        if (System.getProperty("shots") != null) shot("biblio_playlists")
        compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction() and androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasText("Playlists")) ).onFirst().performScrollToIndex(5); settle(10)
        compose.onNodeWithContentDescription("Descargadas").performClick(); settle(20)
        compose.onAllNodesWithText("Nada descargado").onFirst().assertExists()
        if (System.getProperty("shots") != null) shot("biblio_descargadas")
        Unit
    }

    private fun downloads() {
        @Suppress("UNCHECKED_CAST") val f = container.offline.javaClass.getDeclaredField("_collections").apply { isAccessible = true }.get(container.offline) as MutableStateFlow<List<com.rubengb.kalena.offline.OfflineCollection>>
        fun one(t: String, by: String, album: Boolean) = ((if (album) "al" else "pl") + t.hashCode()).let { com.rubengb.kalena.offline.OfflineCollection(it, if (album) com.rubengb.kalena.offline.OfflineCollection.Type.ALBUM else com.rubengb.kalena.offline.OfflineCollection.Type.PLAYLIST, t, by, com.rubengb.kalena.domain.model.ArtworkRef(it, "t")) }
        f.value = listOf(one("Para el coche", "86 canciones", false), one("So Close To What", "Tate McRae", true), one("Fine Line", "Harry Styles", true), one("Gimnasio", "54 canciones", false), one("MOTOMAMI", "ROSALÍA", true))
        settle()
    }
    private fun choose(t: String) { compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.SelectableGroup)).performScrollToIndex(listOf("Todo", "Artistas", "Álbumes", "Canciones", "Playlists", "Descargadas").indexOf(t)); settle(5); compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(t) and androidx.compose.ui.test.isSelectable()).onFirst().performClick(); settle(30) }
    private fun chosen(t: String) = compose.onAllNodesWithContentDescription(t).fetchSemanticsNodes().any { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Selected) { null } == true }
    private fun lists(t: String) = compose.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()

    /** Rubén's order, 27-dic; «Descargadas» is one more tab: only it is chosen, and leaving it shows everything again. */
    @Test fun hisTabs() {
        app(); downloads()
        val x = listOf("Todo", "Artistas", "Álbumes", "Canciones").map { t -> compose.onAllNodesWithContentDescription(t).fetchSemanticsNodes().first { androidx.compose.ui.semantics.SemanticsProperties.Selected in it.config }.positionInRoot.x }
        assertEquals("the order", x.sorted(), x)
        if (System.getProperty("shots") != null) shot("pest_todo")
        choose("Descargadas")
        assertTrue(chosen("Descargadas")); listOf("Artistas", "Álbumes", "Playlists").forEach { assertTrue(it, !chosen(it)) }
        assertTrue(lists("Gimnasio") && lists("MOTOMAMI")); assertTrue("only what is on the phone", !lists("GalaxyFest"))
        if (System.getProperty("shots") != null) shot("pest_descargadas")
        compose.onNodeWithContentDescription("Mostrar: Todo").performClick(); settle(15)
        if (System.getProperty("shots") != null) shot("pest_menu")
        compose.onAllNodesWithText("Playlists").fetchSemanticsNodes().size.let { n -> compose.onAllNodesWithText("Playlists")[n - 1].performClick() }; settle(30)
        assertTrue("still in Descargadas", chosen("Descargadas") && !chosen("Playlists")); assertTrue(lists("Gimnasio") && !lists("GalaxyFest")); compose.onNodeWithContentDescription("Mostrar: Playlists").assertExists()
        choose("Playlists"); assertTrue(chosen("Playlists") && !chosen("Descargadas")); assertTrue("all of them again", lists("GalaxyFest"))
        if (System.getProperty("shots") != null) shot("pest_playlists")
        choose("Descargadas"); assertTrue("it opens whole", lists("MOTOMAMI")); choose("Todo"); assertTrue(chosen("Todo")); assertTrue(lists("Radical Optimism"))
    }

    /** Songs on the phone, two of them of no album nor playlist downloaded. */
    @Suppress("UNCHECKED_CAST") private fun songsDown() {
        fun f(n: String) = container.offline.javaClass.getDeclaredField(n).apply { isAccessible = true }.get(container.offline)
        val l = listOf("Zapatillas" to "El Canto del Loco", "Amapola" to "Aitana", "Motivos" to "Zahara").mapIndexed { i, (t, by) -> song(t, by).copy(id = "dn$i", artists = listOf(com.rubengb.kalena.domain.model.ArtistRef("arr$i", by)), isFavorite = i == 1) }
        (f("_songs") as MutableStateFlow<Map<String, com.rubengb.kalena.offline.OfflineSong>>).value = l.associate { it.id to com.rubengb.kalena.offline.OfflineSong(it, androidx.media3.exoplayer.offline.Download.STATE_COMPLETED, 100f, 1L, com.rubengb.kalena.data.settings.DownloadQuality.ORIGINAL) }
        (f("_downloadedIds") as MutableStateFlow<Set<String>>).value = l.map { it.id }.toSet()
        settle()
    }

    /** The review of 27-dic: the loose songs have their way in, and the search and the order do work there. */
    @Test fun songsOfDescargadas() {
        app(); downloads(); songsDown(); choose("Descargadas")
        assertTrue(lists("3 en este dispositivo")); if (System.getProperty("shots") != null) shot("pest_descargadas_canciones")
        tap("3 en este dispositivo"); assertTrue(chosen("Descargadas")); compose.onNodeWithContentDescription("Mostrar: Canciones").assertExists()
        fun top(t: String) = compose.onAllNodesWithText(t).onFirst().fetchSemanticsNode().positionInRoot.y
        fun order(o: String) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Ordenar: ", substring = true)).onFirst().performClick(); settle(15); assertTrue("not what it can not do", !lists("Más escuchadas")); compose.onAllNodesWithText(o).fetchSemanticsNodes().size.let { n -> compose.onAllNodesWithText(o)[n - 1].performClick() }; settle(20) }
        order("Artista"); assertTrue(top("Amapola") < top("Zapatillas") && top("Zapatillas") < top("Motivos"))
        order("Título"); assertTrue(top("Amapola") < top("Motivos") && top("Motivos") < top("Zapatillas"))
        compose.onAllNodesWithContentDescription("Buscar en la biblioteca").onFirst().performClick(); settle(15)
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("moti"); settle(40)
        assertTrue(lists("Motivos") && !lists("Amapola"))
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("zzz"); settle(40)
        assertTrue(lists("Sin resultados") && !lists("Nada descargado"))
    }

    /** Only songs on the phone: the way to them, not «Nada descargado». */
    @Test fun onlyLooseSongs() { app(); songsDown(); choose("Descargadas"); assertTrue(lists("3 en este dispositivo") && !lists("Nada descargado")) }

    /** Frame by frame into «Descargadas» and out: never the other list for a moment, once the new one starts coming in (X: the frame that swaps them, drawn with nothing on it: its layer starts at 0). */
    @Test fun descargadasNeverShowsTheOther() {
        app(); downloads(); songsDown()
        fun step(to: String, old: String, new: String) {
            compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.SelectableGroup)).performScrollToIndex(if (to == "Todo") 0 else 5); settle(5)
            compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(to) and androidx.compose.ui.test.isSelectable()).onFirst().performClick()
            val seen = StringBuilder()
            repeat(80) { Thread.sleep(8); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(16); seen.append(if (lists(old) && lists(new)) 'X' else if (lists(old)) 'o' else if (lists(new)) 'n' else '-') }
            assertTrue("$to: $seen", Regex("o+X?-{0,2}n+").matches(seen))
        }
        step("Descargadas", "Radical Optimism", "3 en este dispositivo"); step("Todo", "3 en este dispositivo", "Radical Optimism")
    }

    /** Back from an album opened from «Descargadas»: the list as it was left, from its first frame. */
    @Test fun backToDescargadasKeepsItsPlace() {
        if (tablet) return // (There the album opens beside the list.)
        app(); downloads(); songsDown(); choose("Descargadas")
        val list = compose.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction()).onLast()
        list.performScrollToIndex(5); settle(10)
        fun y() = compose.onAllNodesWithText("MOTOMAMI").fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
        val before = y()!!
        tap("MOTOMAMI"); settle(20)
        compose.onAllNodesWithContentDescription("Atrás").onLast().performClick()
        val seen = (0 until 60).map { Thread.sleep(8); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(16); y() }
        settle(10); assertEquals(before, y()!!, 1f); assertTrue("never empty on the way back: $seen", seen.drop(3).all { it != null })
    }

    /** One section on: its tabs are still there, «Descargadas» among them. */
    @Test fun oneSectionKeepsDescargadas() {
        runBlocking { container.settings.update { it.copy(librarySections = setOf(com.rubengb.kalena.data.settings.LibrarySection.SONGS)) } }
        try { app(); assertTrue(compose.onAllNodesWithContentDescription("Descargadas").fetchSemanticsNodes().isNotEmpty()) }
        finally { runBlocking { container.settings.update { it.copy(librarySections = com.rubengb.kalena.data.settings.LibrarySection.entries.toSet()) } } }
    }

    /** Frame by frame from «Todo» to a section: never both read one over the other, never blank for long. */
    @Test fun changingSectionFrames() {
        assumeTrue(System.getProperty("shots") != null)
        app()
        compose.onAllNodesWithText("Artistas").onFirst().performClick()
        repeat(12) { f -> org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(48); shot("biblio_cambio_%02d".format(f)) }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LibraryListTabletShots : LibraryListShots() {
    override val tablet = true

    /** What is touched opens beside the list; what is opened from it, there too, and back returns; with the player open, the list alone. */
    @Test fun pane() {
        app()
        // The first of the list is open by itself (a playlist with no data here); an album:
        tap("Radical Optimism")
        compose.onAllNodesWithText("Miss possessive").onFirst().assertIsDisplayed()
        assertEquals("the first page has no arrow", 0, compose.onAllNodesWithContentDescription("Atrás").fetchSemanticsNodes().size)
        if (System.getProperty("shots") != null) shot("biblio_panel")
        compose.runOnIdle { open.value = 1 }; settle(40)
        assertEquals("no room for both", 0, compose.onAllNodesWithText("Miss possessive").fetchSemanticsNodes().size)
        if (System.getProperty("shots") != null) shot("biblio_reproductor")
        compose.onAllNodesWithContentDescription("Cerrar el reproductor").onFirst().performClick(); settle(40)
        if (System.getProperty("shots") != null) shot("biblio_vuelta")
        compose.onAllNodesWithText("Miss possessive").onFirst().assertIsDisplayed()
        Unit
    }
    /** The list takes its share of the tablet (27-dic), and the album stays where it is while the player opens over it. */
    @Test fun paneStaysAsThePlayerOpens() {
        app(); tap("Radical Optimism")
        fun left() = compose.onAllNodesWithText("Miss possessive").fetchSemanticsNodes().firstOrNull()?.positionInRoot?.x
        val at = left()!!
        assertTrue("$at", at > with(compose.density) { 512.dp.toPx() })
        compose.runOnIdle { open.value = 1 }
        repeat(12) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32); left()?.let { x -> assertEquals("frame $it", at, x, 1f) } }
    }

    @Test fun paneFrames() {
        assumeTrue(System.getProperty("shots") != null)
        app(); tap("Radical Optimism")
        compose.runOnIdle { open.value = 1 }
        repeat(12) { f -> org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(64); shot("biblio_abrir_%02d".format(f)) }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class LibraryListPortraitShots : LibraryListShots() {
    override val tablet = true
}

class LibraryListLightShots : LibraryListShots() { override val lightTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-xxhdpi", fontScale = 1.3f)
class LibraryListBigTextShots : LibraryListShots()

/** Room for the list, the album and the player at once: the album narrows, nothing of it under the player. */
@org.robolectric.annotation.Config(qualifiers = "w1600dp-h1000dp-land-mdpi")
class LibraryListHugeShots : LibraryListShots() {
    override val tablet = true
    override val only = "threeAtOnce"
    @Test fun threeAtOnce() {
        app(); tap("Radical Optimism")
        compose.runOnIdle { open.value = 1 }; settle(40)
        compose.onAllNodesWithText("2:37").onFirst().assertIsDisplayed()
        val right = compose.onAllNodesWithText("2:37").onFirst().fetchSemanticsNode().boundsInRoot.right
        assertTrue("$right", right < with(compose.density) { (1600 - 432).dp.toPx() })
        if (System.getProperty("shots") != null) shot("biblio_enorme")
    }
}
