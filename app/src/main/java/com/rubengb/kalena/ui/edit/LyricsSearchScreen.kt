package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.lyrics.CheckedCandidate
import com.rubengb.kalena.data.lyrics.LyricsProvider
import com.rubengb.kalena.data.lyrics.LyricsSearchModel
import com.rubengb.kalena.data.lyrics.LyricsSources
import com.rubengb.kalena.data.lyrics.ProviderResult
import com.rubengb.kalena.data.lyrics.ProviderStatus
import com.rubengb.kalena.data.lyrics.SyncLevel
import com.rubengb.kalena.data.lyrics.TimingTransfer
import com.rubengb.kalena.data.lyrics.TransferResult
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Word times worked out, not measured: the same amber as «Dudosa» in the editor. */
private val EstimatedColor = Color(0xFFE8A54B)

/**
 * «Buscar letra y tiempos»: asks LRCLIB (and LiriQo when it is turned on) for versions of the
 * lyric, shows what each one really has (real times first, estimated ones apart), compares their
 * times and lets the user choose. Choosing only changes the editor ([onApply]): nothing is saved
 * in Jellyfin until «Guardar». The user's lyric keeps every character unless they choose to use
 * the version's lyric, which asks first.
 */
@Composable
fun LyricsSearchScreen(
    song: Song,
    lines: List<LyricLine>,
    sources: LyricsSources,
    liriqoOn: Boolean,
    onApply: (result: TransferResult, source: String) -> Unit,
    onClose: () -> Unit,
    /** Answers already found (by the guided editor): not asked again. */
    initial: Map<LyricsProvider, ProviderResult?> = emptyMap(),
) {
    val scope = rememberCoroutineScope()
    // Finished answers; a provider without one is still searching.
    val results = remember { mutableStateMapOf<LyricsProvider, ProviderResult>().apply { initial.forEach { (k, v) -> if (v != null) put(k, v) } } }
    var selected by remember { mutableStateOf<CheckedCandidate?>(null) }
    var confirmAdopt by remember { mutableStateOf<CheckedCandidate?>(null) }
    val hasText = lines.any { it.text.isNotBlank() }

    fun ask(provider: LyricsProvider) {
        results.remove(provider)
        val source = if (provider == LyricsProvider.LRCLIB) sources.lrclib else sources.liriqo
        scope.launch {
            results[provider] = try {
                withContext(Dispatchers.IO) { source(song) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderResult.Failed("No se ha podido buscar en ${provider.label}")
            }
        }
    }
    LaunchedEffect(Unit) {
        if (LyricsProvider.LRCLIB !in results) ask(LyricsProvider.LRCLIB)
        if (liriqoOn && LyricsProvider.LIRIQO !in results) ask(LyricsProvider.LIRIQO)
    }
    val snapshot = results.toMap()
    val state = remember(snapshot, lines, liriqoOn) { LyricsSearchModel.state(snapshot, liriqoOn, song, lines) }

    fun use(result: TransferResult, c: CheckedCandidate) = onApply(result, LyricsSearchModel.sourceLabel(c.candidate))

    BackHandler { if (selected != null) selected = null else onClose() }

    Column(Modifier.fillMaxSize().background(Sonora.colors.background).statusBarsPadding().navigationBarsPadding().testTag("lyrics_search")) {
        val open = selected
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingsBackButton(onBack = { if (open != null) selected = null else onClose() })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (open == null) "Buscar letra y tiempos" else open.candidate.origin.label,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Sonora.colors.textPrimary,
                )
                Text(
                    if (open == null) {
                        listOf(song.title, song.artistLine, LyricsSearchModel.clock(song.durationMs)).filter { it.isNotBlank() }.joinToString(" · ")
                    } else {
                        LyricsSearchModel.sourceLabel(open.candidate) + " · " + LyricsSearchModel.levelLabel(open).lowercase()
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (open == null) {
            VersionList(state, liriqoOn, onRetry = ::ask, onOpen = { selected = it })
        } else {
            VersionDetail(
                c = open,
                other = LyricsSearchModel.otherFor(open, state),
                hasText = hasText,
                onUseTimes = { use(TimingTransfer.transfer(lines, open), open) },
                onAdopt = { if (hasText) confirmAdopt = open else use(TimingTransfer.adopt(open), open) },
            )
        }
    }

    confirmAdopt?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmAdopt = null },
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Usar la letra de esta versión?") },
            text = {
                Text(
                    "Tu letra se cambiará por la de ${LyricsSearchModel.sourceLabel(c.candidate)} " +
                        "(${c.candidate.lines.count { it.text.isNotBlank() }} líneas)" +
                        (if (c.lineTimesUsable) ", con sus tiempos." else ", sin tiempos.") +
                        " No se guarda nada hasta que pulses «Guardar»; si no te convence, sal sin guardar.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmAdopt = null; use(TimingTransfer.adopt(c), c) }, modifier = Modifier.testTag("lyrics_search_confirm_adopt")) {
                    Text("Usar su letra", color = Sonora.colors.accent)
                }
            },
            dismissButton = { TextButton(onClick = { confirmAdopt = null }) { Text("Mantener la mía") } },
        )
    }
}

/** «Buscar letra y tiempos» in the editor's steps: opens the search. */
@Composable
fun LyricsSearchEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .glass(KalenaShapes.tile)
            .border(1.dp, Sonora.colors.accent.copy(alpha = 0.45f), KalenaShapes.tile)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("lyrics_search_open"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Buscar letra y tiempos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
            Text(
                "Varias versiones para elegir. Tu letra no cambia si no quieres.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
            )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Sonora.colors.textTertiary, modifier = Modifier.size(20.dp))
    }
}

/** The summary of where the times in «Revisar» come from. */
@Composable
fun LyricsSearchNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Sonora.colors.textPrimary,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .glass(KalenaShapes.container)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("lyrics_search_note"),
    )
}

// ------------------------------------------------------------------------------- The versions

@Composable
private fun VersionList(
    state: com.rubengb.kalena.data.lyrics.SearchState,
    liriqoOn: Boolean,
    onRetry: (LyricsProvider) -> Unit,
    onOpen: (CheckedCandidate) -> Unit,
) {
    // Theme colours are read here: the list's builder below is not composable.
    val label = Sonora.colors.textTertiary
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(KalenaShapes.container).padding(14.dp)) {
                Text(
                    "A LRCLIB se envían título, artista, álbum y duración" +
                        (if (liriqoOn) "; a LiriQo, título, artista y duración." else ".") +
                        " Nunca tus credenciales. Nada se guarda hasta que pulses «Guardar».",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
                state.providers.forEach { (provider, status) -> ProviderRow(provider, status, onRetry) }
            }
        }
        section("Sincronización real", "lyrics_search_real", state.real, label, onOpen)
        section("Solo texto", "lyrics_search_text_only", state.textOnly, label, onOpen)
        section("Estimadas · menos fiables", "lyrics_search_estimated", state.estimated, EstimatedColor, onOpen)
        section("Con tiempos rotos", "lyrics_search_broken", state.broken, label, onOpen)
        if (!state.searching && state.all.isEmpty()) {
            item {
                Text(
                    "No hay ninguna versión. Si algún servicio ha fallado, prueba de nuevo dentro de un rato.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Sonora.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: String,
    tag: String,
    versions: List<CheckedCandidate>,
    color: Color,
    onOpen: (CheckedCandidate) -> Unit,
) {
    if (versions.isEmpty()) return
    item {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(start = 24.dp, top = 8.dp).testTag(tag),
        )
    }
    items(versions) { c -> VersionCard(c, onClick = { onOpen(c) }) }
}

@Composable
private fun ProviderRow(provider: LyricsProvider, status: ProviderStatus, onRetry: (LyricsProvider) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).testTag("lyrics_search_provider_${provider.name}"), verticalAlignment = Alignment.CenterVertically) {
        when (status) {
            ProviderStatus.Searching -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Sonora.colors.accent)
            is ProviderStatus.Found -> Icon(Icons.Rounded.Check, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(18.dp))
            is ProviderStatus.Failed -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Sonora.colors.danger, modifier = Modifier.size(18.dp))
            else -> Spacer(Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(provider.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
            Text(
                when (status) {
                    ProviderStatus.Off -> "Desactivado (Ajustes → Letras)"
                    ProviderStatus.Searching -> if (provider == LyricsProvider.LIRIQO) "Buscando en Apple Music, KuGou, QQ Music…" else "Buscando…"
                    is ProviderStatus.Found -> if (status.versions == 1) "1 versión" else "${status.versions} versiones"
                    ProviderStatus.NothingFound -> "No tiene esta canción"
                    is ProviderStatus.Failed -> status.reason + if (status.retryable) ". No significa que no haya letra." else "."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (status is ProviderStatus.Failed) Sonora.colors.danger else Sonora.colors.textSecondary,
            )
        }
        if (status is ProviderStatus.Failed && status.retryable) {
            TextButton(onClick = { onRetry(provider) }, modifier = Modifier.testTag("lyrics_search_retry_${provider.name}")) {
                Text("Reintentar", color = Sonora.colors.accent)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VersionCard(c: CheckedCandidate, onClick: () -> Unit) {
    val estimated = c.lineTimesUsable && c.estimated != null
    val shape = KalenaShapes.tile
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(if (estimated) Modifier.clip(shape).border(1.dp, EstimatedColor.copy(alpha = 0.55f), shape) else Modifier.glass(shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("lyrics_search_version"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(LyricsSearchModel.sourceLabel(c.candidate), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
        Badges(c)
        Text(LyricsSearchModel.facts(c), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
        c.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = EstimatedColor) }
        if (!c.lineTimesUsable && c.level != SyncLevel.NONE) {
            Text("Tiempos con fallos: ${c.problems.joinToString("; ").lowercase()}", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Badges(c: CheckedCandidate) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val estimated = c.estimated != null && c.level >= SyncLevel.WORD
        Badge(
            LyricsSearchModel.levelLabel(c),
            when {
                estimated -> EstimatedColor
                c.wordTimesUsable -> Sonora.colors.accent
                else -> Sonora.colors.textSecondary
            },
        )
        if (c.wordTimesUsable && c.syllableLines > 0) Badge("Sílabas en ${c.syllableLines} de ${c.wordLines} líneas", Sonora.colors.accentTertiary)
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

// ---------------------------------------------------------------------------- One version open

@Composable
private fun VersionDetail(c: CheckedCandidate, other: CheckedCandidate?, hasText: Boolean, onUseTimes: () -> Unit, onAdopt: () -> Unit) {
    val compared = remember(c, other) { LyricsSearchModel.compare(c, other) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(KalenaShapes.container).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Badges(c)
                    Text(LyricsSearchModel.facts(c), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
                    c.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = EstimatedColor) }
                    LyricsSearchModel.estimatedNote(c)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = EstimatedColor, modifier = Modifier.testTag("lyrics_search_estimated_note"))
                    }
                    LyricsSearchModel.syllableNote(c)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary) }
                    if (!c.lineTimesUsable && c.level != SyncLevel.NONE) {
                        Text("Sus tiempos tienen fallos (${c.problems.joinToString("; ").lowercase()}): solo se puede usar su letra.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
                    }
                }
            }
            if (compared.isNotEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(KalenaShapes.container).padding(14.dp)) {
                        Text(
                            if (other != null) "Comparada con ${LyricsSearchModel.sourceLabel(other.candidate)}" else "Sus primeras líneas",
                            style = MaterialTheme.typography.labelLarge,
                            color = Sonora.colors.textSecondary,
                        )
                        compared.forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                                Text(line.text, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(LyricsSearchModel.stamp(line.startMs), style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace), color = Sonora.colors.textPrimary)
                                    line.differenceMs?.let { d ->
                                        Text(
                                            LyricsSearchModel.seconds(d) + " s",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = if (line.far) EstimatedColor else Sonora.colors.textTertiary,
                                        )
                                    }
                                }
                            }
                        }
                        if (other != null) {
                            Text(
                                "Diferencia con la otra versión; en naranja, más de 0,15 s. Escucha esas líneas en «Revisar».",
                                style = MaterialTheme.typography.bodySmall,
                                color = Sonora.colors.textTertiary,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    if (hasText) "Tu letra se queda tal cual. Solo reciben tiempo las líneas y palabras que encajan sin dudas; las demás se quedan sin tiempo y las verás marcadas."
                    else "Aún no tienes letra: se usará la de esta versión.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (hasText && c.lineTimesUsable) {
                Button(
                    onClick = onUseTimes,
                    colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().testTag("lyrics_search_use_times"),
                ) { Text(if (c.wordTimesUsable) "Usar solo los tiempos" else "Usar solo los tiempos de línea") }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onAdopt, modifier = Modifier.testTag("lyrics_search_adopt")) { Text("Usar también su letra…", color = Sonora.colors.accent) }
            } else {
                Button(
                    onClick = onAdopt,
                    colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().testTag("lyrics_search_adopt"),
                ) { Text(if (hasText) "Usar su letra…" else "Usar esta letra") }
            }
        }
    }
}
