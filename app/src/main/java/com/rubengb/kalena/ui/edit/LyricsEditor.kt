package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.data.edit.LyricTiming
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.delay

/** The three steps of the lyrics tab. */
enum class LyricStep(val label: String) { WRITE("Escribir"), SYNC("Sincronizar"), REVIEW("Revisar") }

/** Where to start: write if there is nothing, sync if it has no times, otherwise review. */
fun firstStep(lines: List<LyricLine>): LyricStep = when {
    lines.none { it.text.isNotBlank() } -> LyricStep.WRITE
    lines.none { it.startMs != null } -> LyricStep.SYNC
    else -> LyricStep.REVIEW
}

/** Marked as «Dudosa»: lines the AI left as they were. */
private val DoubtfulColor = Color(0xFFE8A54B)

/**
 * The «Letra» tab in three clear steps: write the lyric (just text), sync it (with the AI or by
 * tapping along) and review it with the karaoke running, fixing only the lines that need it.
 */
@Composable
fun LyricsTab(
    song: Song,
    lines: List<LyricLine>,
    source: String?,
    step: LyricStep,
    onStep: (LyricStep) -> Unit,
    doubtful: Set<Int>,
    onDoubtful: (Set<Int>) -> Unit,
    onChange: (List<LyricLine>) -> Unit,
    onTapSync: () -> Unit,
    canRestore: Boolean,
    onRestore: () -> Unit,
    /** Opens «Buscar letra y tiempos». */
    onSearch: () -> Unit = {},
    /** Where the times come from after using a version found online (shown in «Revisar»). */
    searchNote: String? = null,
    /** The AI's times were applied: they no longer come from a version found online. */
    onAiApplied: () -> Unit = {},
) {
    val hasText = lines.any { it.text.isNotBlank() }
    Column(Modifier.fillMaxSize()) {
        StepBar(step, enabled = hasText, onStep = onStep)
        when (step) {
            LyricStep.WRITE -> WriteStep(lines, onChange, onNext = { onStep(LyricStep.SYNC) }, onReview = { onStep(LyricStep.REVIEW) }, onSearch = onSearch)
            LyricStep.SYNC -> SyncStep(
                song, lines, source,
                onApplyAi = { l, d -> onChange(l); onDoubtful(d); onAiApplied(); onStep(LyricStep.REVIEW) },
                onTapSync = onTapSync,
                onSearch = onSearch,
                onBack = { onStep(LyricStep.WRITE) },
                onReview = { onStep(LyricStep.REVIEW) },
            )
            LyricStep.REVIEW -> ReviewStep(song, lines, doubtful, onDoubtful, onChange, canRestore, onRestore, searchNote)
        }
    }
}

@Composable
private fun StepBar(step: LyricStep, enabled: Boolean, onStep: (LyricStep) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).glass(RoundedCornerShape(22.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LyricStep.entries.forEach { s ->
            val on = s == step
            val done = s.ordinal < step.ordinal
            Text(
                (if (done) "✓ " else "${s.ordinal + 1} · ") + s.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    on -> Sonora.colors.background
                    done -> Sonora.colors.accent
                    else -> Sonora.colors.textSecondary
                },
                maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) Sonora.colors.accent else Color.Transparent)
                    .clickable(enabled = !on && (enabled || s == LyricStep.WRITE)) { onStep(s) }
                    .padding(vertical = 9.dp)
                    .testTag("lyrics_step_${s.name.lowercase()}"),
            )
        }
    }
}

// ------------------------------------------------------------------------------------ Escribir

@Composable
private fun WriteStep(lines: List<LyricLine>, onChange: (List<LyricLine>) -> Unit, onNext: () -> Unit, onReview: () -> Unit, onSearch: () -> Unit) {
    var lrc by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(LyricTiming.plainText(lines)) }
    // A lyric pasted with its times (LRC, from a web page…) needs no syncing: straight to «Revisar».
    val pastedTimes = LyricTiming.looksLikeLrc(text) && lines.any { it.startMs != null }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LyricsSearchEntry(onClick = onSearch, modifier = Modifier.padding(bottom = 8.dp))
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                if (!lrc && LyricTiming.looksLikeLrc(it)) lrc = true
                onChange(LyricTiming.mergeText(lines, it))
            },
            placeholder = {
                Text(
                    "Pega o escribe la letra, una línea por verso. Los coros, entre paréntesis.\n\n" +
                        "También puedes pegar una letra con tiempos copiada de una web (LRC), y se queda con sus tiempos:\n" +
                        "[00:12.50]Primera línea\n[00:16.20]Segunda línea",
                )
            },
            textStyle = if (lrc) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyLarge,
            colors = fieldColors(),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("edit_lyrics_raw"),
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
            if (pastedTimes) {
                val timed = lines.count { it.startMs != null }
                val words = LrcWriter.syncOf(lines) == LyricsSync.WORD
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Letra con tiempos: $timed líneas " + (if (words) "palabra a palabra" else "con su tiempo") +
                        ". No hace falta sincronizarla; en «Revisar» la ves en marcha y ajustas lo que quieras.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textPrimary,
                    modifier = Modifier.weight(1f).testTag("edit_lyrics_pasted"),
                )
            } else {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Una línea por verso. Los coros, entre paréntesis. Los estribillos, enteros cada vez que suenan. " +
                        "Al cambiar el texto, las líneas que no tocas conservan sus tiempos. Si la pegas con tiempos (LRC), se quedan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textTertiary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    lrc = !lrc
                    text = if (lrc && lines.any { it.startMs != null }) LrcWriter.write(Lyrics(lines, LrcWriter.syncOf(lines), "Jellyfin")) else LyricTiming.plainText(lines)
                },
                modifier = Modifier.testTag("edit_lyrics_mode"),
            ) { Text(if (lrc) "Ver solo el texto" else "Ver con tiempos (LRC)", color = Sonora.colors.accent) }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = if (pastedTimes) onReview else onNext,
                enabled = lines.any { it.text.isNotBlank() },
                colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.testTag("lyrics_next_sync"),
            ) {
                Text(if (pastedTimes) "Siguiente: revisar" else "Siguiente: sincronizar")
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// --------------------------------------------------------------------------------- Sincronizar

@Composable
private fun SyncStep(
    song: Song,
    lines: List<LyricLine>,
    source: String?,
    onApplyAi: (List<LyricLine>, Set<Int>) -> Unit,
    onTapSync: () -> Unit,
    onBack: () -> Unit,
    onReview: () -> Unit,
    onSearch: () -> Unit,
) {
    val sync = LrcWriter.syncOf(lines)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        LyricsSearchEntry(onClick = onSearch, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        AiSyncCard(song, lines, onApply = onApplyAi)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(KalenaShapes.container).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Sincronizar tocando", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Suena la canción y tocas la pantalla cuando empieza cada línea, o cada palabra para karaoke. " +
                    "Puedes ponerla más lenta para atinar y rebobinar si te equivocas.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
            )
            TextButton(onClick = onTapSync, modifier = Modifier.testTag("tap_sync_start")) { Text("Empezar a tocar", color = Sonora.colors.accent) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).padding(14.dp)) {
            Text("Cómo está ahora", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
            Text(
                when (sync) {
                    LyricsSync.WORD -> "Sincronizada palabra por palabra"
                    LyricsSync.LINE -> "Sincronizada por líneas"
                    LyricsSync.NONE -> "Sin tiempos"
                } + " · ${lines.count { it.text.isNotBlank() }} líneas" + (source?.let { " · viene de $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textTertiary,
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Volver a escribir", color = Sonora.colors.textSecondary) }
            TextButton(onClick = onReview, enabled = sync != LyricsSync.NONE, modifier = Modifier.weight(1f)) {
                Text("Revisar", color = if (sync != LyricsSync.NONE) Sonora.colors.accent else Sonora.colors.textTertiary)
            }
        }
    }
}

// ------------------------------------------------------------------------------------- Revisar

@Composable
private fun ReviewStep(
    song: Song,
    lines: List<LyricLine>,
    doubtful: Set<Int>,
    onDoubtful: (Set<Int>) -> Unit,
    onChange: (List<LyricLine>) -> Unit,
    canRestore: Boolean,
    onRestore: () -> Unit,
    searchNote: String?,
) {
    val container = LocalAppContainer.current
    val player by container.player.state.collectAsStateWithLifecycle()
    val isThisSong = player.current?.id == song.id
    var position by remember { mutableLongStateOf(0L) }
    var open by remember { mutableIntStateOf(-1) }
    val lyrics = remember(lines) { Lyrics(lines, LrcWriter.syncOf(lines), "Jellyfin") }
    val active = if (isThisSong) lyrics.activeLineIndex(position) else -1
    val listState = rememberLazyListState()

    LaunchedEffect(isThisSong) {
        while (isThisSong) {
            position = container.player.currentPositionNow()
            delay(60)
        }
    }
    // Follows the line being sung (not while a line is open).
    LaunchedEffect(active) { if (active >= 0 && open < 0 && player.isPlaying) listState.animateScrollToItem((active - 2).coerceAtLeast(0)) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            searchNote?.let { LyricsSearchNote(it) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(KalenaShapes.container).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    buildAnnotatedString {
                        append("Toca una línea para escucharla y ajustarla.")
                        if (doubtful.isNotEmpty()) {
                            append(" ")
                            withStyle(SpanStyle(color = DoubtfulColor, fontWeight = FontWeight.SemiBold)) {
                                append(if (doubtful.size == 1) "1 dudosa" else "${doubtful.size} dudosas")
                            }
                            append(": la IA no estaba segura.")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mover toda la letra", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onChange(lines.map { LrcWriter.shift(it, -100) }) }) { Text("−0,1 s", color = Sonora.colors.accent) }
                    TextButton(onClick = { onChange(lines.map { LrcWriter.shift(it, 100) }) }) { Text("+0,1 s", color = Sonora.colors.accent) }
                }
                if (canRestore) {
                    TextButton(onClick = onRestore, contentPadding = PaddingValues(0.dp)) { Text("Recuperar la original", color = Sonora.colors.accent) }
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
            ) {
                itemsIndexed(lines) { i, line ->
                    ReviewRow(lyrics, i, line, isActive = i == active, position = position, doubtful = i in doubtful) { open = i }
                }
            }
            MiniPlayer(song, isThisSong, player.isPlaying, position, if (isThisSong && player.durationMs > 0) player.durationMs else song.durationMs)
        }
        if (open >= 0 && open < lines.size) {
            LineSheet(
                song = song,
                lines = lines,
                index = open,
                doubtful = open in doubtful,
                onChange = { onChange(lines.toMutableList().also { l -> l[open] = it }) },
                onDone = {
                    onDoubtful(doubtful - open)
                    open = -1
                },
            )
        }
    }
}

@Composable
private fun ReviewRow(lyrics: Lyrics, index: Int, line: LyricLine, isActive: Boolean, position: Long, doubtful: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag("review_line_$index"),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            line.startMs?.let { LrcWriter.stamp(it).dropLast(1) } ?: "--:--.-",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = if (isActive) Sonora.colors.accent else Sonora.colors.textTertiary,
            modifier = Modifier.width(62.dp).padding(top = 3.dp),
        )
        val text = line.text.ifBlank { "(instrumental)" }
        Text(
            buildAnnotatedString {
                val words = if (isActive) lyrics.karaokeWords(index) else emptyList()
                if (words.isEmpty() || line.text.isBlank()) {
                    append(text)
                } else {
                    val sung = words.lastOrNull { it.startMs <= position }?.endChar ?: 0
                    withStyle(SpanStyle(color = Sonora.colors.textPrimary)) { append(text.substring(0, sung.coerceIn(0, text.length))) }
                    withStyle(SpanStyle(color = Sonora.colors.textSecondary.copy(alpha = 0.6f))) { append(text.substring(sung.coerceIn(0, text.length))) }
                }
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = when {
                line.text.isBlank() -> Sonora.colors.textTertiary
                isActive -> Sonora.colors.textPrimary
                else -> Sonora.colors.textSecondary
            },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        when {
            line.text.isBlank() -> Unit
            doubtful -> Badge("Dudosa", DoubtfulColor)
            line.startMs == null -> Badge("Sin tiempo", Sonora.colors.textTertiary)
            else -> Icon(Icons.Rounded.Check, contentDescription = "Con tiempo", tint = Sonora.colors.accent, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        }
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

@Composable
private fun MiniPlayer(song: Song, isThisSong: Boolean, playing: Boolean, position: Long, duration: Long) {
    val container = LocalAppContainer.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).glass(RoundedCornerShape(22.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = {
            if (isThisSong) container.player.togglePlayPause()
            else container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title))
        }) {
            Icon(
                if (isThisSong && playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isThisSong && playing) "Pausar" else "Reproducir esta canción",
                tint = Sonora.colors.textPrimary,
            )
        }
        Column(Modifier.weight(1f)) {
            LinearProgressIndicator(
                progress = { if (isThisSong && duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = Sonora.colors.accent,
                trackColor = Sonora.colors.textPrimary.copy(alpha = 0.12f),
                drawStopIndicator = {},
            )
            Row(Modifier.padding(top = 4.dp)) {
                Text(if (isThisSong) LrcWriter.stamp(position).dropLast(1) else "Reprodúcela para ver el karaoke", style = MaterialTheme.typography.labelSmall.copy(fontFamily = if (isThisSong) FontFamily.Monospace else FontFamily.Default), color = Sonora.colors.textTertiary)
                Spacer(Modifier.weight(1f))
                if (duration > 0) Text(LrcWriter.stamp(duration).substringBefore('.'), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = Sonora.colors.textTertiary)
            }
        }
        TextButton(onClick = { container.player.seekTo((container.player.currentPositionNow() - 5_000).coerceAtLeast(0)) }, enabled = isThisSong) {
            Text("−5 s", color = if (isThisSong) Sonora.colors.accent else Sonora.colors.textTertiary)
        }
    }
}

// ----------------------------------------------------------------------------- Ajustar línea

/**
 * One line, to fix it by ear: it plays in a loop (from a second before it), its words are shown
 * with their times and the chosen one (or the whole line) is moved earlier or later, or marked
 * at the moment it is heard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineSheet(song: Song, lines: List<LyricLine>, index: Int, doubtful: Boolean, onChange: (LyricLine) -> Unit, onDone: () -> Unit) {
    val container = LocalAppContainer.current
    val player by container.player.state.collectAsStateWithLifecycle()
    val line = lines[index]
    val cues = line.cues.sortedBy { it.startChar }
    val words = LyricTiming.words(line.text)
    var selected by remember(index) { mutableIntStateOf(-1) }
    var position by remember { mutableLongStateOf(container.player.currentPositionNow()) }
    val isThisSong = player.current?.id == song.id
    val start = line.startMs ?: lines.take(index).lastOrNull { it.startMs != null }?.startMs
    val end = LyricTiming.lineEnd(lines, index)
    val loopFrom = ((start ?: 0L) - 1_000).coerceAtLeast(0)

    BackHandler(onBack = onDone)
    // Plays the line in a loop while the panel is open.
    LaunchedEffect(index) {
        if (!isThisSong) container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title), startPositionMs = loopFrom)
        else {
            container.player.seekTo(loopFrom)
            if (!player.isPlaying) container.player.togglePlayPause()
        }
    }
    LaunchedEffect(index, end, loopFrom) {
        while (true) {
            position = container.player.currentPositionNow()
            if (line.startMs != null && end != null && position > end + 400) container.player.seekTo(loopFrom)
            delay(50)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDone),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(Sonora.colors.backgroundElevated)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .testTag("line_sheet"),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(Sonora.colors.textPrimary.copy(alpha = 0.25f)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(line.text.ifBlank { "(instrumental)" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
                    Text(
                        "Línea ${index + 1} · " + (line.startMs?.let { "empieza en ${LrcWriter.stamp(it)}" } ?: "sin tiempo"),
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textSecondary,
                    )
                }
                if (doubtful) Badge("Dudosa", DoubtfulColor)
            }
            // The loop.
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Sonora.colors.accent.copy(alpha = 0.14f)).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { container.player.togglePlayPause() }) {
                    Icon(if (isThisSong && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (player.isPlaying) "Pausar" else "Reproducir", tint = Sonora.colors.textPrimary)
                }
                Icon(Icons.Rounded.Repeat, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (line.startMs != null) "Sonando en bucle" else "Reprodúcela y pulsa «Marcar» cuando empiece",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(LrcWriter.stamp(position).dropLast(1), style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace), color = Sonora.colors.textPrimary, modifier = Modifier.padding(end = 10.dp))
            }
            Text("Elige qué mover", style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textTertiary, modifier = Modifier.padding(top = 12.dp))
            val sungWord = LyricTiming.activeWord(line, position)
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WordChip("Toda la línea", line.startMs?.let { LrcWriter.stamp(it).drop(3) }, selected = selected == -1, sounding = false) { selected = -1 }
                if (cues.size >= 2) {
                    cues.forEachIndexed { k, c ->
                        WordChip(line.text.substring(c.startChar, c.endChar.coerceAtMost(line.text.length)).trim(), LrcWriter.stamp(c.startMs).drop(3), selected = selected == k, sounding = isThisSong && k == sungWord) { selected = k }
                    }
                } else if (words.size >= 2) {
                    Text(
                        "Esta línea no tiene tiempos por palabra: se mueve entera (o sincronízala tocando por palabras).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                    )
                }
            }
            val what = if (selected == -1) "Toda la línea" else "«${line.text.substring(cues[selected].startChar, cues[selected].endChar.coerceAtMost(line.text.length)).trim()}»"
            Text("$what empieza", style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textTertiary, modifier = Modifier.padding(top = 12.dp))

            fun move(delta: Long) = onChange(if (selected == -1) LrcWriter.shift(line, delta) else LyricTiming.moveWord(line, selected, delta))
            fun markNow() {
                val t = container.player.currentPositionNow()
                onChange(if (selected == -1) LyricTiming.startLineAt(line, t) else LyricTiming.setWordStart(line, selected, t))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetButton("◀ Antes", Modifier.weight(1f), enabled = line.startMs != null) { move(-50) }
                SheetButton("Marcar", Modifier.weight(1f), accent = true, enabled = isThisSong) { markNow() }
                SheetButton("Después ▶", Modifier.weight(1f), enabled = line.startMs != null) { move(50) }
            }
            Text(
                "«Antes» y «Después» la mueven 0,05 s. «Marcar» la pone donde suena ahora.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textTertiary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("line_sheet_done"),
            ) { Text("Hecho") }
        }
    }
}

@Composable
private fun WordChip(text: String, time: String?, selected: Boolean, sounding: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Sonora.colors.accent.copy(alpha = 0.25f) else Sonora.colors.textPrimary.copy(alpha = 0.07f))
            .border(1.dp, if (selected) Sonora.colors.accent else if (sounding) Sonora.colors.accent.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
        if (time != null) Text(time, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = if (selected) Sonora.colors.accent else Sonora.colors.textTertiary)
    }
}

@Composable
private fun SheetButton(text: String, modifier: Modifier, accent: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = when {
            !enabled -> Sonora.colors.textTertiary
            accent -> Sonora.colors.background
            else -> Sonora.colors.textPrimary
        },
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (accent && enabled) Sonora.colors.accent else Sonora.colors.textPrimary.copy(alpha = 0.08f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 13.dp),
    )
}
