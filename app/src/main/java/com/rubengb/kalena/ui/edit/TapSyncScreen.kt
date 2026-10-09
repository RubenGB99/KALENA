package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.data.edit.LyricTiming
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.delay

/**
 * «Sincronizar tocando»: the song plays (slower if wanted) and the user taps the big button when
 * each line starts, or each word for karaoke. Lines are shown as in the player's lyrics: the
 * one to mark big, the marked ones above with their time. «Atrás 3 s» rewinds and forgets what
 * was marked after that point. Nothing changes in the editor until «Listo».
 */
@Composable
fun TapSyncScreen(song: Song, lines: List<LyricLine>, onDone: (List<LyricLine>) -> Unit, onCancel: () -> Unit) {
    val container = LocalAppContainer.current
    val player by container.player.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val targets = remember(lines) { lines.indices.filter { lines[it].text.isNotBlank() } }
    val wordsOf = remember(lines) { lines.map { LyricTiming.words(it.text) } }

    var byWords by remember { mutableStateOf(false) }
    var slow by remember { mutableStateOf(true) }
    val lineTimes = remember { mutableStateMapOf<Int, Long>() }
    val wordTimes = remember { mutableStateMapOf<Int, List<Long>>() }
    var position by remember { mutableLongStateOf(0L) }
    var confirmCancel by remember { mutableStateOf(false) }
    val isThisSong = player.current?.id == song.id

    // The line to mark (first one not done) and, with words, the word.
    fun done(i: Int) = if (byWords) (wordTimes[i]?.size ?: 0) >= wordsOf[i].size.coerceAtLeast(1) else lineTimes.containsKey(i)
    val cursor = targets.indexOfFirst { !done(it) }
    val current = targets.getOrNull(cursor)
    val word = current?.let { wordTimes[it]?.size ?: 0 } ?: 0

    fun result(): List<LyricLine> = lines.mapIndexed { i, line ->
        val words = wordTimes[i]
        when {
            words != null && words.isNotEmpty() -> LyricTiming.withTappedWords(line, words)
            lineTimes[i] != null -> LyricTiming.startLineAt(line, lineTimes[i]!!)
            else -> line
        }
    }

    fun finish(apply: Boolean) {
        container.player.setSpeed(1f)
        if (apply) onDone(result()) else onCancel()
    }

    fun tap() {
        val i = current ?: return
        val t = container.player.currentPositionNow()
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (byWords) {
            val list = wordTimes[i].orEmpty()
            wordTimes[i] = list + t.coerceAtLeast(list.lastOrNull()?.plus(LyricTiming.MIN_WORD_GAP_MS) ?: 0L)
            if (list.isEmpty()) lineTimes[i] = t
        } else {
            lineTimes[i] = t
        }
    }

    fun rewind() {
        val target = (container.player.currentPositionNow() - 3_000).coerceAtLeast(0)
        container.player.seekTo(target)
        lineTimes.keys.filter { lineTimes[it]!! > target }.forEach { lineTimes.remove(it) }
        wordTimes.keys.toList().forEach { k ->
            val kept = wordTimes[k]!!.filter { it <= target }
            if (kept.isEmpty()) wordTimes.remove(k) else wordTimes[k] = kept
        }
    }

    // Plays the song from the start at the chosen speed; back to normal speed when leaving.
    LaunchedEffect(Unit) {
        if (!isThisSong) container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title))
        else {
            container.player.seekTo(0)
            if (!player.isPlaying) container.player.togglePlayPause()
        }
    }
    LaunchedEffect(slow, isThisSong) { if (isThisSong) container.player.setSpeed(if (slow) 0.75f else 1f) }
    DisposableEffect(Unit) { onDispose { container.player.setSpeed(1f) } }
    LaunchedEffect(Unit) {
        while (true) {
            position = container.player.currentPositionNow()
            delay(50)
        }
    }
    BackHandler { if (lineTimes.isNotEmpty() || wordTimes.isNotEmpty()) confirmCancel = true else finish(false) }

    Column(
        Modifier.fillMaxSize().background(Sonora.colors.background).statusBarsPadding().navigationBarsPadding().testTag("tap_sync"),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { if (lineTimes.isNotEmpty() || wordTimes.isNotEmpty()) confirmCancel = true else finish(false) },
                modifier = Modifier.glass(CircleShape, strength = 0.9f),
            ) { Icon(Icons.Rounded.Close, contentDescription = "Salir sin aplicar", tint = Sonora.colors.textPrimary) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Sincronizar tocando", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
                Text(
                    if (current == null) "${song.title} · todas marcadas" else "${song.title} · línea ${cursor + 1} de ${targets.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                    maxLines = 1,
                )
            }
            Button(
                onClick = { finish(true) },
                enabled = lineTimes.isNotEmpty() || wordTimes.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("tap_sync_done"),
            ) { Text("Listo") }
        }

        // The lyrics: two marked lines above, the one to mark big, the next ones below.
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val shownFrom = (cursor.takeIf { it >= 0 } ?: targets.size) - 2
            for (k in shownFrom.coerceAtLeast(0) until (shownFrom + 6).coerceAtMost(targets.size)) {
                val i = targets[k]
                val line = lines[i]
                when {
                    i == current -> Text(
                        buildAnnotatedString {
                            if (!byWords) {
                                append(line.text)
                            } else {
                                val spans = wordsOf[i]
                                val split = spans.getOrNull(word)?.first ?: line.text.length
                                withStyle(SpanStyle(color = Sonora.colors.textPrimary)) { append(line.text.substring(0, split)) }
                                withStyle(SpanStyle(color = Sonora.colors.textSecondary.copy(alpha = 0.7f))) { append(line.text.substring(split)) }
                            }
                        },
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 38.sp),
                        fontWeight = FontWeight.Bold,
                        color = Sonora.colors.textPrimary,
                        modifier = Modifier.testTag("tap_sync_current"),
                    )
                    lineTimes[i] != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            LrcWriter.stamp(lineTimes[i]!!),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Sonora.colors.accent,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Sonora.colors.accent.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(line.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.textTertiary, maxLines = 2)
                    }
                    else -> Text(line.text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textSecondary.copy(alpha = 0.45f), maxLines = 2)
                }
            }
            if (current == null) {
                Text(
                    "Todas las líneas marcadas. Pulsa «Listo» para llevarlas al editor; después podrás revisarlas.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Sonora.colors.textSecondary,
                )
            }
        }

        // Controls: progress, what to mark and how fast, rewind / tap / pause.
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 18.dp)) {
            val duration = player.durationMs.takeIf { isThisSong && it > 0 } ?: song.durationMs
            LinearProgressIndicator(
                progress = { if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = Sonora.colors.accent,
                trackColor = Sonora.colors.textPrimary.copy(alpha = 0.12f),
                drawStopIndicator = {},
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(LrcWriter.stamp(position), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = Sonora.colors.textTertiary)
                Spacer(Modifier.weight(1f))
                Text(LrcWriter.stamp(duration).substringBefore('.'), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = Sonora.colors.textTertiary)
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Segmented(listOf("Líneas", "Palabras"), if (byWords) 1 else 0, enabled = lineTimes.isEmpty() && wordTimes.isEmpty()) { byWords = it == 1 }
                Spacer(Modifier.weight(1f))
                Segmented(listOf("0,75×", "1×"), if (slow) 0 else 1) { slow = it == 0 }
            }
            Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                RoundAction(Icons.Rounded.Replay, "Atrás 3 s", Modifier.align(Alignment.CenterStart), onClick = ::rewind)
                Box(
                    Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .background(Sonora.colors.accent.copy(alpha = 0.16f))
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(if (current != null) Sonora.colors.accent else Sonora.colors.textTertiary)
                        .clickable(enabled = current != null && isThisSong, onClick = ::tap)
                        .testTag("tap_sync_tap"),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Toca", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sonora.colors.background)
                        val hint = when {
                            current == null -> "terminado"
                            byWords -> wordsOf[current].getOrNull(word)?.let { "al empezar «${lines[current].text.substring(it.first, it.last + 1).take(14)}»" } ?: ""
                            else -> "al empezar la línea"
                        }
                        Text(hint, style = MaterialTheme.typography.labelSmall, color = Sonora.colors.background.copy(alpha = 0.85f), maxLines = 1)
                    }
                }
                RoundAction(
                    if (isThisSong && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (isThisSong && player.isPlaying) "Pausa" else "Seguir",
                    Modifier.align(Alignment.CenterEnd),
                ) {
                    if (isThisSong) container.player.togglePlayPause()
                    else container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title))
                }
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Salir sin aplicar?") },
            text = { Text("Se perderá lo que has marcado tocando.") },
            confirmButton = { TextButton(onClick = { confirmCancel = false; finish(false) }) { Text("Salir", color = Sonora.colors.danger) } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Seguir marcando") } },
        )
    }
}

/** Two or three options side by side, the chosen one lit (Kalena's segmented look). */
@Composable
internal fun Segmented(options: List<String>, selected: Int, enabled: Boolean = true, onSelect: (Int) -> Unit) {
    Row(Modifier.glass(RoundedCornerShape(20.dp), strength = 0.8f).padding(3.dp)) {
        options.forEachIndexed { i, label ->
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    i == selected -> Sonora.colors.textPrimary
                    enabled -> Sonora.colors.textSecondary
                    else -> Sonora.colors.textTertiary
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (i == selected) Sonora.colors.textPrimary.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(enabled = enabled && i != selected) { onSelect(i) }
                    .padding(horizontal = 13.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.widthIn(min = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(52.dp).glass(CircleShape, strength = 0.9f)) {
            Icon(icon, contentDescription = label, tint = Sonora.colors.textPrimary)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textSecondary)
    }
}
