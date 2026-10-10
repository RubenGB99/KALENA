package com.rubengb.kalena.ui.edit

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.delay

/** What can be done from the karaoke's menu. */
data class KaraokeActions(
    val findLyrics: () -> Unit,
    val findSync: () -> Unit,
    val ai: () -> Unit,
    val manual: () -> Unit,
    val restore: (() -> Unit)?,
    val save: () -> Unit,
)

/**
 * «Letra» without a lyric: Kalena looks for it (no typing needed), or it can be written or pasted.
 */
@Composable
fun LyricsEmpty(onFind: () -> Unit, onWrite: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp).testTag("lyrics_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(Sonora.colors.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Esta canción no tiene letra", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            "Kalena la busca por ti con sus tiempos y, si hace falta, la IA coloca las palabras.",
            style = MaterialTheme.typography.bodyMedium,
            color = Sonora.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        GuidePrimary("Buscar letra", "lyrics_find", onClick = onFind)
        TextButton(onClick = onWrite, modifier = Modifier.padding(top = 4.dp).testTag("lyrics_write")) { Text("Escribirla o pegarla", color = Sonora.colors.accent) }
    }
}

/**
 * «Karaoke final»: the lyric running with the song, by words or by lines, with where its times
 * come from. Tapping a line plays the song from there. «Guardar en Jellyfin» saves it (with the
 * usual summary); the menu leads to searching again, the AI or the manual edition.
 */
@Composable
fun KaraokeFinal(
    song: Song,
    lines: List<LyricLine>,
    doubtful: Set<Int>,
    provenance: LyricsProvenance?,
    source: String?,
    changed: Boolean,
    actions: KaraokeActions,
) {
    val container = LocalAppContainer.current
    val player by container.player.state.collectAsStateWithLifecycle()
    val isThisSong = player.current?.id == song.id
    var position by remember { mutableLongStateOf(0L) }
    var byWords by remember { mutableStateOf(true) }
    var showTimes by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val lyrics = remember(lines) { Lyrics(lines, LrcWriter.syncOf(lines), "Jellyfin") }
    val sync = lyrics.sync
    val active = if (isThisSong) lyrics.activeLineIndex(position) else -1
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(isThisSong) {
        while (isThisSong) {
            position = container.player.currentPositionNow()
            delay(60)
        }
    }
    LaunchedEffect(active) { if (active >= 0 && player.isPlaying) listState.animateScrollToItem((active - 2).coerceAtLeast(0)) }

    fun playFrom(ms: Long) {
        val at = (ms - 1_000).coerceAtLeast(0)
        if (!isThisSong) container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title), startPositionMs = at)
        else {
            container.player.seekTo(at)
            if (!player.isPlaying) container.player.togglePlayPause()
        }
    }

    Column(Modifier.fillMaxSize().testTag("lyrics_karaoke")) {
        // The song, playing.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(KalenaShapes.container).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val duration = if (isThisSong && player.durationMs > 0) player.durationMs else song.durationMs
                LinearProgressIndicator(
                    progress = { if (isThisSong && duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Sonora.colors.accent,
                    trackColor = Sonora.colors.textPrimary.copy(alpha = 0.12f),
                    drawStopIndicator = {},
                )
                Text(
                    (if (isThisSong) LrcWriter.stamp(position).substringBefore('.') else "00:00") + " / " + LrcWriter.stamp(duration).substringBefore('.'),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Sonora.colors.textTertiary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            IconButton(
                onClick = { if (isThisSong) container.player.togglePlayPause() else playFrom(0) },
                modifier = Modifier.clip(CircleShape).background(Sonora.colors.accent).size(44.dp).testTag("karaoke_play"),
            ) {
                Icon(
                    if (isThisSong && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isThisSong && player.isPlaying) "Pausar" else "Reproducir",
                    tint = Sonora.colors.background,
                )
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.testTag("karaoke_menu")) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = Sonora.colors.textSecondary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Buscar otra letra") }, onClick = { menu = false; actions.findLyrics() })
                    DropdownMenuItem(text = { Text("Buscar otra sincronización") }, onClick = { menu = false; actions.findSync() })
                    DropdownMenuItem(text = { Text("Sincronizar palabras con IA") }, onClick = { menu = false; actions.ai() })
                    DropdownMenuItem(text = { Text("Edición manual") }, onClick = { menu = false; actions.manual() }, modifier = Modifier.testTag("karaoke_manual"))
                    actions.restore?.let { r -> DropdownMenuItem(text = { Text("Recuperar la original") }, onClick = { menu = false; r() }) }
                }
            }
        }
        if (sync == LyricsSync.NONE) {
            NoTimes(onFind = actions.findSync)
        } else {
            // Palabras | Líneas
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass(RoundedCornerShape(22.dp)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Segment("Palabras", byWords, Modifier.weight(1f), "karaoke_words") { byWords = true }
                Segment("Líneas", !byWords, Modifier.weight(1f), "karaoke_lines") { byWords = false }
            }
        }
        if (doubtful.isNotEmpty()) {
            Text(
                if (doubtful.size == 1) "1 línea dudosa, marcada en naranja." else "${doubtful.size} líneas dudosas, marcadas en naranja.",
                style = MaterialTheme.typography.bodySmall,
                color = GuideAmber,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
            )
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        ) {
            itemsIndexed(lines) { i, line ->
                KaraokeLine(
                    lyrics, i, line,
                    isActive = i == active,
                    position = position,
                    byWords = byWords && sync != LyricsSync.NONE,
                    showTimes = showTimes,
                    doubtful = i in doubtful,
                ) { line.startMs?.let(::playFrom) }
            }
            item { Provenance(provenance, source, lines) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sync != LyricsSync.NONE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = showTimes,
                        onCheckedChange = { showTimes = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Sonora.colors.accent),
                        modifier = Modifier.testTag("karaoke_times"),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Mostrar tiempos", style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary)
                }
            }
            GuidePrimary(if (changed) "Guardar en Jellyfin" else "Guardado en Jellyfin", "karaoke_save", enabled = changed, onClick = actions.save)
            GuideSecondary("Exportar LRC", "karaoke_export") {
                val text = LrcWriter.write(lyrics)
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "${song.title}.lrc")
                    .putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Exportar LRC"))
            }
        }
    }
}

@Composable
private fun NoTimes(onFind: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(KalenaShapes.container)
            .background(Sonora.colors.accent.copy(alpha = 0.10f)).clickable(onClick = onFind).padding(14.dp).testTag("karaoke_no_times"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Esta letra no tiene tiempos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
            Text("Buscar sincronización: Kalena la busca y, si hace falta, la IA coloca las palabras.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Segment(text: String, on: Boolean, modifier: Modifier, tag: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (on) Sonora.colors.background else Sonora.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (on) Sonora.colors.accent else Color.Transparent)
            .clickable(enabled = !on, onClick = onClick)
            .padding(vertical = 9.dp)
            .testTag(tag),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KaraokeLine(
    lyrics: Lyrics,
    index: Int,
    line: LyricLine,
    isActive: Boolean,
    position: Long,
    byWords: Boolean,
    showTimes: Boolean,
    doubtful: Boolean,
    onClick: () -> Unit,
) {
    val text = line.text
    val sungColor = Sonora.colors.textPrimary
    val waitColor = if (isActive) Sonora.colors.textSecondary else Sonora.colors.textSecondary.copy(alpha = 0.75f)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (doubtful) Modifier.background(GuideAmber.copy(alpha = 0.10f)) else Modifier)
            .clickable(enabled = line.startMs != null, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp)
            .testTag("karaoke_line_$index"),
        verticalAlignment = Alignment.Top,
    ) {
        if (!byWords && showTimes) {
            Text(
                line.startMs?.let { LrcWriter.stamp(it).dropLast(1) } ?: "--:--.-",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = if (isActive) Sonora.colors.accent else Sonora.colors.textTertiary,
                modifier = Modifier.width(62.dp).padding(top = 3.dp),
            )
        }
        if (text.isBlank()) {
            Text("♪", style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textTertiary, modifier = Modifier.weight(1f))
            return@Row
        }
        val cues = line.cues.sortedBy { it.startChar }
        if (byWords && cues.isNotEmpty()) {
            // Each word on its own, lit as it is sung; with «Mostrar tiempos», its time below.
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val before = text.substring(0, cues.first().startChar.coerceIn(0, text.length)).trim()
                if (before.isNotEmpty()) WordCell(before, null, sung = isActive, now = false, showTimes = showTimes)
                cues.forEachIndexed { k, c ->
                    val end = cues.getOrNull(k + 1)?.startChar ?: text.length
                    val word = text.substring(c.startChar.coerceAtMost(text.length), end.coerceIn(c.startChar.coerceAtMost(text.length), text.length)).trim()
                    if (word.isEmpty()) return@forEachIndexed
                    val sung = isActive && position >= c.startMs
                    val now = sung && (cues.getOrNull(k + 1)?.let { position < it.startMs } ?: true)
                    WordCell(word, c.startMs, sung, now, showTimes)
                }
            }
        } else {
            val words = if (isActive) lyrics.karaokeWords(index) else emptyList()
            val sung = words.lastOrNull { it.startMs <= position }?.endChar ?: if (isActive) text.length else 0
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    withStyle(androidx.compose.ui.text.SpanStyle(color = sungColor)) { append(text.substring(0, sung.coerceIn(0, text.length))) }
                    withStyle(androidx.compose.ui.text.SpanStyle(color = waitColor)) { append(text.substring(sung.coerceIn(0, text.length))) }
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        }
        if (doubtful) {
            Spacer(Modifier.width(6.dp))
            GuideBadge("Dudosa", GuideAmber)
        } else if (line.startMs == null) {
            Spacer(Modifier.width(6.dp))
            GuideBadge("Sin tiempo", Sonora.colors.textTertiary)
        }
    }
}

@Composable
private fun WordCell(word: String, ms: Long?, sung: Boolean, now: Boolean, showTimes: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            word,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = when {
                now -> Sonora.colors.accent
                sung -> Sonora.colors.textPrimary
                else -> Sonora.colors.textSecondary.copy(alpha = 0.8f)
            },
        )
        if (showTimes && ms != null) {
            Text(
                LrcWriter.stamp(ms).drop(3).dropLast(1),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = if (now) Sonora.colors.accent else Sonora.colors.textTertiary,
            )
        }
    }
}

/** «Información y confianza»: where the lyric and its times come from, honestly. */
@Composable
private fun Provenance(p: LyricsProvenance?, source: String?, lines: List<LyricLine>) {
    val sung = lines.count { it.text.isNotBlank() }
    val timed = lines.count { it.text.isNotBlank() && it.startMs != null }
    val words = lines.sumOf { it.cues.size }
    val sync = LrcWriter.syncOf(lines)
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).glass(KalenaShapes.container).padding(16.dp).testTag("karaoke_info"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Información y confianza", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
        InfoRow("Fuente", p?.source ?: source ?: "Jellyfin")
        InfoRow(
            "Tipo de sincronización",
            p?.sync ?: when (sync) {
                LyricsSync.WORD -> "Palabra a palabra"
                LyricsSync.LINE -> "Por línea"
                LyricsSync.NONE -> "Sin tiempos"
            },
        )
        InfoRow("Líneas con tiempo", "$timed de $sung")
        if (words > 0) InfoRow("Palabras con tiempo", "$words")
        p?.ai?.let { InfoRow("IA", it) }
        p?.agreement?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary) }
        if (p?.estimated == true) Text("Sus palabras eran estimadas: solo se han usado sus tiempos de línea.", style = MaterialTheme.typography.bodySmall, color = GuideAmber)
        if (p != null) Text("Aún no está guardado.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary, textAlign = TextAlign.End)
    }
}
