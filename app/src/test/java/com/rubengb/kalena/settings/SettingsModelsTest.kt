package com.rubengb.kalena.settings

import com.rubengb.kalena.data.fonts.FontNameHeuristics
import com.rubengb.kalena.data.settings.GridSpacing
import com.rubengb.kalena.data.settings.NavSection
import com.rubengb.kalena.data.settings.identifyLivesInSearch
import com.rubengb.kalena.data.settings.ViewConfig
import com.rubengb.kalena.data.settings.ViewConfigCodec
import com.rubengb.kalena.data.settings.ViewMode
import com.rubengb.kalena.data.settings.ViewSection
import com.rubengb.kalena.player.cache.CachingDataSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsModelsTest {

    @Test
    fun navSlotsAreAlwaysEightDistinctPositions() {
        // Jorge's review of 2.57.0: from 1 to 8 sections, Radio and Identificar among them.
        assertEquals(NavSection.DEFAULT, NavSection.sanitize(emptyList()))
        assertEquals(8, NavSection.DEFAULT.size)
        val dup = NavSection.sanitize(listOf(NavSection.ALBUMS, NavSection.ALBUMS, NavSection.ARTISTS, NavSection.RADIO))
        assertEquals(8, dup.size)
        assertEquals(listOf(NavSection.ALBUMS, NavSection.ARTISTS, NavSection.RADIO), NavSection.shown(dup))
        val ten = NavSection.selectable.filter { it != NavSection.NONE }
        assertEquals(ten.take(8), NavSection.sanitize(ten))
    }

    @Test
    fun aPositionCanBeLeftEmptyButNotAllOfThem() {
        // Jorge's note of 16-oct, point 15.
        val one = NavSection.sanitize(listOf(NavSection.HOME, NavSection.NONE, NavSection.NONE, NavSection.NONE, NavSection.NONE, NavSection.NONE, NavSection.NONE, NavSection.NONE))
        assertEquals(listOf(NavSection.HOME), NavSection.shown(one))
        val all = NavSection.sanitize(List(8) { NavSection.NONE })
        assertTrue(NavSection.shown(all).isNotEmpty())
    }

    @Test
    fun settingsSavedBeforeKeepRadioAndIdentify() {
        // Until 2.57.0 only the first page's three positions were saved; Radio and Identificar were fixed.
        assertEquals(
            listOf(NavSection.PLAYLISTS, NavSection.ARTISTS, NavSection.LIBRARY, NavSection.RADIO, NavSection.IDENTIFY),
            NavSection.shown(listOf(NavSection.PLAYLISTS, NavSection.ARTISTS, NavSection.LIBRARY)),
        )
        assertEquals(listOf(NavSection.HOME, NavSection.RADIO, NavSection.IDENTIFY), NavSection.shown(listOf(NavSection.HOME, NavSection.NONE, NavSection.NONE)))
    }

    @Test
    fun pagesGoByPosition() {
        // Jorge, 3-nov: positions 1–4 are the first page and 5–8 the second, by position.
        val H = NavSection.HOME; val S = NavSection.SEARCH; val L = NavSection.LIBRARY; val R = NavSection.RADIO
        val I = NavSection.IDENTIFY; val A = NavSection.ALBUMS; val N = NavSection.NONE
        // A «Nada» in the first page does not pull the second page's first section into it.
        assertEquals(listOf(listOf(H, S, R), listOf(I, A)), NavSection.pages(listOf(H, S, N, R, I, A, N, N)))
        // 5–8 all «Nada»: only the first page.
        assertEquals(listOf(listOf(H, S, L, R)), NavSection.pages(listOf(H, S, L, R, N, N, N, N)))
        // 1–4 all «Nada»: only the second's sections, as the single page.
        assertEquals(listOf(listOf(I, A)), NavSection.pages(listOf(N, N, N, N, I, A, N, N)))
        // The default: Inicio, Buscar, Biblioteca and Radio; then Identificar.
        assertEquals(listOf(listOf(H, S, L, R), listOf(I)), NavSection.pages(NavSection.DEFAULT))
        // «Identificar canción» in Buscar leaves the bar, and an empty page with it.
        assertEquals(listOf(listOf(H, S, L, R)), NavSection.pages(NavSection.DEFAULT) { it != I })
        // Never no page at all.
        assertEquals(listOf(listOf(H)), NavSection.pages(listOf(I, N, N, N, N, N, N, N)) { it != I })
    }

    @Test
    fun identifyLivesInBuscarInMaterialUntilChosen() {
        // Jorge, 3-nov: by default Material has it in Buscar and Galaxy in the bar.
        val d = com.rubengb.kalena.data.settings.AppSettings()
        assertTrue(d.identifyLivesInSearch(material = true))
        assertFalse(d.identifyLivesInSearch(material = false))
        assertFalse(d.copy(identifyInSearch = false).identifyLivesInSearch(material = true))
        assertTrue(d.copy(identifyInSearch = true).identifyLivesInSearch(material = false))
    }

    @Test
    fun offlineIsNeverAConfigurableTab() {
        val slots = NavSection.sanitize(listOf(NavSection.OFFLINE, NavSection.ALBUMS, NavSection.HOME, NavSection.RADIO))
        assertFalse(NavSection.OFFLINE in slots)
        assertEquals(8, slots.size)
        assertFalse(NavSection.OFFLINE in NavSection.selectable)
        assertTrue(NavSection.RADIO in NavSection.selectable)
        assertTrue(NavSection.IDENTIFY in NavSection.selectable)
    }

    @Test
    fun viewConfigsRoundTripPerSection() {
        val map = mapOf(
            ViewSection.ALBUMS to ViewConfig(ViewMode.GRID, 3, GridSpacing.WIDE),
            ViewSection.ARTISTS to ViewConfig(ViewMode.GRID_ROUND, 4),
            ViewSection.SONGS to ViewConfig(ViewMode.COMPACT_LIST),
        )
        assertEquals(map, ViewConfigCodec.decode(ViewConfigCodec.encode(map)))
    }

    @Test
    fun incompatibleModesFallBackToTheSectionDefault() {
        // Round grid makes no sense for songs.
        assertEquals(ViewSection.SONGS.default, ViewSection.SONGS.sanitize(ViewConfig(ViewMode.GRID_ROUND, 3)))
        // Too many columns for landscape tiles are clamped.
        assertEquals(3, ViewSection.ALBUMS.sanitize(ViewConfig(ViewMode.GRID_WIDE, 6)).columns)
        assertTrue(ViewConfigCodec.decode("garbage;ALBUMS=NOPE:1:X").isEmpty())
    }

    @Test
    fun fontWeightsAreInferredFromFileNames() {
        assertEquals(700, FontNameHeuristics.infer("TT Norms Pro Bold").weight)
        assertEquals(800, FontNameHeuristics.infer("TTNormsPro-ExtraBold").weight)
        assertEquals(600, FontNameHeuristics.infer("TT_Norms_Pro_DemiBold_Italic").weight)
        assertTrue(FontNameHeuristics.infer("TT_Norms_Pro_DemiBold_Italic").italic)
        assertEquals(400, FontNameHeuristics.infer("TT Norms Pro Regular").weight)
        assertEquals(300, FontNameHeuristics.infer("TTNormsPro-Light").weight)
        assertTrue(FontNameHeuristics.infer("Figtree[wght]").variable)
    }

    @Test
    fun onlyStableKeysGoThroughTheCache() {
        assertTrue(CachingDataSources.isCacheable("orig:abc"))
        assertTrue(CachingDataSources.isCacheable("dl192000:abc"))
        assertFalse(CachingDataSources.isCacheable(null))
        assertFalse(CachingDataSources.isCacheable("aac320000:abc"))
    }
}
