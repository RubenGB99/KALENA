package com.rubengb.kalena.ui.recap

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.recap.RecapStats
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Kalena Recap — test view (Ajustes → Acerca de). Shows, as plain text, what the Recap would
 * say with the listening history recorded so far on all devices. Temporary: it goes away once
 * the Recap itself works well.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecapTestSheet(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var year by remember { mutableIntStateOf(LocalDate.now().year) }
    var stats by remember { mutableStateOf<RecapStats?>(null) }
    var loading by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(year, reload) {
        loading = true
        stats = RecapStats.compute(year, container.listeningLogSync.year(year))
        loading = false
    }
    val colors = Sonora.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.rubengb.kalena.ui.theme.frostedSurface(colors)) {
        com.rubengb.kalena.ui.theme.FrostedBackdrop()
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Kalena Recap $year · pruebas", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            Text(
                "Lo que diría el Recap con lo escuchado hasta ahora en todos tus dispositivos. Solo para comprobar que el historial se guarda bien.",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            val context = androidx.compose.ui.platform.LocalContext.current
            androidx.compose.material3.Button(onClick = { context.startActivity(RecapActivity.intent(context, year)) }) { Text("Ver las historias") }
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = { year -= 1 }) { Text("← ${year - 1}") }
                TextButton(onClick = { reload++ }) { Text("Actualizar") }
                TextButton(onClick = {
                    scope.launch {
                        val ok = container.listeningLogSync.upload(YearMonth.now(), force = true)
                        note = if (ok) "Mes actual subido a tu cuenta" else "No se pudo subir (sin conexión o sin sesión)"
                    }
                }) { Text("Subir ahora") }
            }
            note?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary) }
            Spacer(Modifier.height(8.dp))
            val s = stats
            when {
                loading -> CircularProgressIndicator(Modifier.padding(24.dp))
                s == null || s.isEmpty -> Text("Todavía no hay escuchas registradas en $year.", color = colors.textPrimary)
                else -> RecapTestText(s)
            }
        }
    }
}

@Composable
private fun RecapTestText(s: RecapStats) {
    val colors = Sonora.colors
    val es = Locale("es", "ES")
    @Composable
    fun line(label: String, value: String) {
        Text("$label: $value", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.padding(vertical = 2.dp))
    }
    @Composable
    fun list(title: String, items: List<RecapStats.Entry>) {
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        if (items.isEmpty()) Text("—", color = colors.textSecondary)
        items.forEachIndexed { i, e ->
            Text(
                "${i + 1}. ${e.name}${e.detail?.let { " · $it" } ?: ""} — ${e.plays} escuchas, ${e.minutes} min",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
            )
        }
    }
    line("Desde", s.firstDay?.toString() ?: "—")
    line("Escuchas", s.plays.toString())
    line("Minutos", s.minutes.toString())
    line("Canciones distintas", s.songs.toString())
    line("Artistas", s.artists.toString())
    line("Álbumes", s.albums.toString())
    line("Géneros", s.genres.toString())
    line("Día con más música", s.busiestDay?.let { "${it.first} (${it.second} min)" } ?: "—")
    line("Día de la semana favorito", s.favouriteWeekday?.getDisplayName(TextStyle.FULL, es) ?: "—")
    line("Racha más larga", s.longestStreak?.let { "${it.artist}, ${it.days} días desde ${it.from}" } ?: "—")
    line("Edad sonora", s.soundAge?.let { "$it años" } ?: "—")
    list("Top canciones", s.topSongs)
    list("Top artistas", s.topArtists)
    list("Top álbumes", s.topAlbums)
    list("Top géneros", s.topGenres)
    Spacer(Modifier.height(10.dp))
    Text("Por meses", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
    s.minutesByMonth.forEachIndexed { i, m ->
        if (m > 0) {
            val month = java.time.Month.of(i + 1)
            Text(
                "${month.getDisplayName(TextStyle.FULL, es)}: $m min${s.artistByMonth[month]?.let { " · ${it.name}" } ?: ""}",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
            )
        }
    }
}
