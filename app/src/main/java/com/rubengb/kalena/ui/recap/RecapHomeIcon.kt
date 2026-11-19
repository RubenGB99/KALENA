package com.rubengb.kalena.ui.recap

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.recap.RecapStats
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import java.time.LocalDate
import java.time.Month

/** When Kalena Recap is offered on Home, and of which year. */
object RecapSeason {
    /** The year whose Recap is shown on [today]: from 1 December to 15 January, otherwise none. */
    fun yearShown(today: LocalDate): Int? = when {
        today.month == Month.DECEMBER -> today.year
        today.month == Month.JANUARY && today.dayOfMonth <= 15 -> today.year - 1
        else -> null
    }
}

/** The year's song cover, worked out once per year while the app is open. */
private object RecapCover {
    var year: Int? = null
    var art: ArtworkRef? = null
}

/**
 * The year whose Recap can be opened now: in its season ([RecapSeason]) and once that year has
 * listening (its song's cover worked out); null otherwise. Shared by both styles' ways in.
 */
@Composable
fun rememberRecapYear(today: LocalDate = LocalDate.now()): Int? {
    val year = RecapSeason.yearShown(today) ?: return null
    val container = LocalAppContainer.current
    var ready by remember(year) { mutableStateOf(RecapCover.year == year) }
    LaunchedEffect(year) {
        if (RecapCover.year == year) return@LaunchedEffect
        val stats = runCatching { RecapStats.compute(year, container.listeningLogSync.year(year)) }.getOrNull() ?: return@LaunchedEffect
        if (stats.isEmpty) return@LaunchedEffect
        RecapCover.year = year
        RecapCover.art = stats.topSongs.firstOrNull()?.art
        ready = true
    }
    return if (ready) year else null
}

/**
 * The way into Kalena Recap from the top of Home (option D): a ring in the Recap's colours with
 * the cover of the year's song inside and the year under it. The cover stays blurred until the
 * Recap has been seen to the end. Only in its season and only with listening that year.
 */
@Composable
fun RecapHomeIcon(today: LocalDate = LocalDate.now(), modifier: Modifier = Modifier) {
    val year = rememberRecapYear(today) ?: return
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val art = if (RecapCover.year == year) RecapCover.art else null
    val seen = year in settings.recapSeen
    val p = Recap2026Palette
    Box(
        modifier
            .size(64.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Abrir") { context.startActivity(RecapActivity.intent(context, year)) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(60.dp)
                .border(3.dp, Brush.sweepGradient(listOf(p.teal, p.lime, p.sun, p.coral, p.violet, p.teal)), CircleShape)
                .padding(5.dp),
        ) {
            Artwork(
                art,
                "Kalena Recap $year",
                Modifier
                    .size(50.dp)
                    .then(if (!seen && Build.VERSION.SDK_INT >= 31) Modifier.blur(6.dp) else Modifier),
                ArtSize.SMALL,
                shape = CircleShape,
            )
            // Before Android 12 there is no blur: a veil keeps the surprise.
            if (!seen && Build.VERSION.SDK_INT < 31) Box(Modifier.size(50.dp).clip(CircleShape).background(p.ink.copy(alpha = 0.7f)))
        }
        Text(
            "$year",
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
            color = p.ink,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = (-1).dp)
                .clip(RoundedCornerShape(6.dp))
                .background(p.lime)
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}
