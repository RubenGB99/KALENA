package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.stats.GalaxyStatsLook
import com.rubengb.kalena.ui.stats.StatsListScreen
import com.rubengb.kalena.ui.stats.StatsLook
import com.rubengb.kalena.ui.stats.StatsSummaryScreen
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * «Estadísticas de escucha» (3.1.0) drawn by the real code (Material), with a history of
 * listens over the last months: the summary of week, month and year, its lists, an earlier week
 * and the profiles' card. Run with -Pshots.
 */
open class StatsShots : MaterialShots() {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now(zone)
    private val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private data class S(val title: String, val artist: String, val album: String)

    private val songs = listOf(
        S("we can't be friends (wait for your love)", "Ariana Grande", "eternal sunshine"),
        S("I LUV IT (feat. Playboi Carti)", "Camila Cabello", "C,XOXO"),
        S("Into You", "Ariana Grande", "Dangerous Woman"),
        S("Sorry Papi", "Topic", "Sorry Papi"),
        S("SUPERESTRELLA", "Aitana", "Alpha"),
        S("hate that i made you love me", "Ariana Grande", "eternal sunshine"),
        S("DtMF", "Bad Bunny", "DeBÍ TiRAR MáS FOToS"),
        S("Shameless", "Camila Cabello", "Romance"),
        S("Columbia", "Quevedo", "Columbia"),
        S("Berghain", "ROSALÍA", "LUX"),
        S("Believer", "Imagine Dragons", "Evolve"),
        S("Night Changes", "One Direction", "FOUR"),
    )

    private fun play(day: LocalDate, minute: Int, s: S, ms: Long = 200_000) = ListeningLog.Play(
        day.atTime(18, 0).plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli(),
        "id-${s.title}", s.title, listOf(s.artist), artistId = "ar-${s.artist}", album = s.album, albumId = "al-${s.album}",
        ms = ms, dur = 200_000,
    )

    /** About four months of listening: more each day this week, a different favourite each week. */
    private fun seed() = runBlocking {
        val log = container.listeningLog
        var d = today.minusDays(130)
        var n = 0
        while (!d.isAfter(today)) {
            val weekIndex = (java.time.temporal.ChronoUnit.WEEKS.between(d, today)).toInt()
            val perDay = ((d.dayOfMonth * 7 + d.monthValue * 3) % 9) + if (!d.isBefore(monday)) 6 else 0
            repeat(perDay) { k ->
                // The week's favourite turns: each week a different song leads.
                val pick = if (k % 3 == 0) songs[weekIndex % songs.size] else songs[(k * 5 + d.dayOfYear) % songs.size]
                log.record(play(d, k * 4, pick))
                n++
            }
            d = d.plusDays(1)
        }
        println("seeded $n listens")
    }

    private fun setStyle(material: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(visual = VisualPrefs(material = material), materialScheme = if (material) CoverScheme.colorScheme(0xFF3D7F7E.toInt()) else null) {
                    val nav = rememberNavController()
                    val navigator = remember(nav) { AppNavigator(nav) {} }
                    CompositionLocalProvider(LocalNavigator provides navigator) {
                        Box(Modifier.fillMaxSize().background(if (material) androidx.compose.material3.MaterialTheme.colorScheme.surface else Sonora.colors.background)) { content() }
                    }
                }
            }
        }
    }

    private fun settle() {
        repeat(40) { compose.mainClock.advanceTimeBy(100); Thread.sleep(5) }
        compose.waitForIdle()
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
    }

    private fun summary(material: Boolean, kind: String, name: String) {
        assumeTrue(System.getProperty("shots") != null)
        seed()
        val look: StatsLook = if (material) MaterialStatsLook else GalaxyStatsLook
        setStyle(material) { StatsSummaryScreen(look, kind, null, PaddingValues()) }
        settle()
        shot(name)
    }

    private fun list(material: Boolean, section: String, kind: String, start: LocalDate, name: String) {
        assumeTrue(System.getProperty("shots") != null)
        seed()
        val look: StatsLook = if (material) MaterialStatsLook else GalaxyStatsLook
        setStyle(material) { StatsListScreen(look, section, kind, start.toString(), PaddingValues()) }
        settle()
        shot(name)
    }

    @Test fun materialWeek() = summary(true, "WEEK", "stats_m_week")
    @Test fun materialMonth() = summary(true, "MONTH", "stats_m_month")
    @Test fun materialYear() = summary(true, "YEAR", "stats_m_year")
    @Test fun galaxyWeek() = summary(false, "WEEK", "stats_g_week")
    @Test fun galaxyYear() = summary(false, "YEAR", "stats_g_year")

    @Test fun materialSongs() = list(true, "SONGS", "WEEK", monday, "stats_m_songs")
    @Test fun materialArtists() = list(true, "ARTISTS", "WEEK", monday.minusWeeks(1), "stats_m_artists")
    @Test fun materialAlbums() = list(true, "ALBUMS", "MONTH", today.withDayOfMonth(1), "stats_m_albums")
    @Test fun materialMinutesWeek() = list(true, "MINUTES", "WEEK", monday.minusWeeks(1), "stats_m_minutes_week")
    @Test fun materialMinutesMonth() = list(true, "MINUTES", "MONTH", today.withDayOfMonth(1).minusMonths(1), "stats_m_minutes_month")
    @Test fun materialMinutesYear() = list(true, "MINUTES", "YEAR", today.withDayOfYear(1), "stats_m_minutes_year")
    @Test fun galaxySongs() = list(false, "SONGS", "WEEK", monday, "stats_g_songs")
    @Test fun galaxyMinutes() = list(false, "MINUTES", "MONTH", today.withDayOfMonth(1), "stats_g_minutes")

    @Test fun materialEarlierWeek() {
        assumeTrue(System.getProperty("shots") != null)
        seed()
        setStyle(true) { StatsSummaryScreen(MaterialStatsLook, "WEEK", monday.minusWeeks(3).toString(), PaddingValues()) }
        settle()
        shot("stats_m_earlier")
    }

    @Test fun emptyWeek() {
        assumeTrue(System.getProperty("shots") != null)
        setStyle(true) { StatsSummaryScreen(MaterialStatsLook, "WEEK", null, PaddingValues()) }
        settle()
        shot("stats_m_empty")
    }

    @Test fun profiles() {
        assumeTrue(System.getProperty("shots") != null)
        seed()
        setStyle(true) { MaterialProfileScreen(PaddingValues()) }
        settle()
        shot("stats_m_profile")
    }

    /** Rubén, 10-nov, 16:06: «con los gráficos no puedo interactuar y ver las cifras de otros días y meses». */
    @Test fun barsCanBePicked() {
        // (Two earlier months of this year with listening are needed: from March on.)
        assumeTrue(today.monthValue >= 3)
        seed()
        val year = today.withDayOfYear(1)
        setStyle(true) { StatsListScreen(MaterialStatsLook, "MINUTES", "YEAR", year.toString(), PaddingValues()) }
        settle()
        // (The history is read on other threads: until the chart is there.)
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("minutesBars", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // At first, the busiest month; then the finger on another one (the one before this month).
        val bars = compose.onNodeWithTag("minutesBars", useUnmergedTree = true)
        val month = today.monthValue - 2 // 0-based: last month
        bars.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * (month + 0.5f) / 12f, height / 2f)) }
        settle()
        val name = java.time.Month.of(month + 1).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale("es", "ES")).replaceFirstChar { it.uppercase() }
        compose.onNodeWithText("$name:", substring = true).assertExists()
        // And it opens that month.
        compose.onNodeWithText("Ver ${name.lowercase()}").assertExists()
        if (System.getProperty("shots") != null) shot("stats_m_picked")
        // Sliding the finger along: the figure follows.
        bars.performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * 0.05f, height / 2f), androidx.compose.ui.geometry.Offset(width * (month - 1 + 0.5f) / 12f, height / 2f), 300) }
        settle()
        val before = java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale("es", "ES")).replaceFirstChar { it.uppercase() }
        compose.onNodeWithText("$before:", substring = true).assertExists()
    }

    @Test fun galaxyProfile() {
        assumeTrue(System.getProperty("shots") != null)
        seed()
        setStyle(false) { com.rubengb.kalena.ui.profile.ProfileScreen(PaddingValues()) }
        settle()
        shot("stats_g_profile")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class StatsShotsTablet : StatsShots() {
    override val tablet = true
}
