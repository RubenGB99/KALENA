package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.search.RecentSearches
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/** 3.3.0, for Jorge: Galaxy's Buscar with what Material's has (recents, identified), before writing. */
open class GalaxySearchShots : MaterialShots() {
    @Test fun idle() {
        assumeTrue(System.getProperty("shots") != null)
        runBlocking {
            container.recentSearches.clear()
            listOf("artist" to "Imagine Dragons", "album" to "Romance", "song" to "Shameless", "artist" to "Aitana").forEachIndexed { i, (k, t) ->
                container.recentSearches.add(RecentSearches.Item(k, "r$i", t))
            }
            listOf("Believer" to "Imagine Dragons", "Flowers" to "Miley Cyrus", "Levitating" to "Dua Lipa").forEach { (t, a) ->
                container.identifyHistory.add(RecognizedSong(t, a), null)
            }
        }
        compose.mainClock.autoAdvance = false
        setGalaxy {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { com.rubengb.kalena.ui.search.SearchScreen(androidx.compose.foundation.layout.PaddingValues()) }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("galaxy_buscar")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxySearchTabletShots : GalaxySearchShots() {
    override val tablet = true
}
