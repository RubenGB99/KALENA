package com.rubengb.kalena.settings

import com.rubengb.kalena.data.fonts.FontNameHeuristics
import com.rubengb.kalena.data.settings.GridSpacing
import com.rubengb.kalena.data.settings.NavSection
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
    fun navSlotsAreAlwaysThreeDistinctSections() {
        assertEquals(NavSection.DEFAULT, NavSection.sanitize(emptyList()))
        val dup = NavSection.sanitize(listOf(NavSection.ALBUMS, NavSection.ALBUMS, NavSection.ARTISTS))
        assertEquals(3, dup.size)
        assertEquals(3, dup.toSet().size)
        assertEquals(listOf(NavSection.ALBUMS, NavSection.ARTISTS), dup.take(2))
        val many = NavSection.sanitize(listOf(NavSection.PLAYLISTS, NavSection.ARTISTS, NavSection.FAVORITES, NavSection.HOME))
        assertEquals(listOf(NavSection.PLAYLISTS, NavSection.ARTISTS, NavSection.FAVORITES), many)
    }

    @Test
    fun aPositionCanBeLeftEmptyButNotAllOfThem() {
        // Jorge's note of 16-oct, point 15.
        val two = NavSection.sanitize(listOf(NavSection.HOME, NavSection.NONE, NavSection.NONE))
        assertEquals(listOf(NavSection.HOME, NavSection.NONE, NavSection.NONE), two)
        assertEquals(listOf(NavSection.HOME), NavSection.shown(two))
        val all = NavSection.sanitize(listOf(NavSection.NONE, NavSection.NONE, NavSection.NONE))
        assertTrue(NavSection.shown(all).isNotEmpty())
        assertEquals(listOf(NavSection.SEARCH, NavSection.LIBRARY), NavSection.shown(listOf(NavSection.NONE, NavSection.SEARCH, NavSection.LIBRARY)))
    }

    @Test
    fun offlineIsNeverAConfigurableTab() {
        val slots = NavSection.sanitize(listOf(NavSection.OFFLINE, NavSection.ALBUMS, NavSection.HOME))
        assertFalse(NavSection.OFFLINE in slots)
        assertEquals(3, slots.size)
        assertFalse(NavSection.OFFLINE in NavSection.selectable)
        // Radio is fixed on the bar's second page since the review of 2.46.0 (point 3).
        assertFalse(NavSection.RADIO in NavSection.selectable)
        assertEquals(listOf(NavSection.HOME, NavSection.SEARCH, NavSection.LIBRARY), NavSection.sanitize(listOf(NavSection.RADIO, NavSection.HOME, NavSection.SEARCH)))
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
