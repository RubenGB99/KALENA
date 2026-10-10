package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.lyrics.BestSync
import com.rubengb.kalena.data.lyrics.CheckedCandidate
import com.rubengb.kalena.data.lyrics.LyricsFlow
import com.rubengb.kalena.data.lyrics.LyricsProvider
import com.rubengb.kalena.data.lyrics.LyricsSearchModel
import com.rubengb.kalena.data.lyrics.LyricsSources
import com.rubengb.kalena.data.lyrics.ProviderResult
import com.rubengb.kalena.data.lyrics.SyncLevel
import com.rubengb.kalena.data.lyrics.SyncRow
import com.rubengb.kalena.data.lyrics.SyncRowStatus
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Word times worked out, not measured, and sources that disagree: the amber of «Dudosa». */
internal val GuideAmber = Color(0xFFE8A54B)

/**
 * The searches of the guided editor, shared by «Buscar letra» and «Buscar sincronización» (one
 * request to each source per search; a failed one can be asked again). Blocking calls run off the
 * main thread.
 */
@Stable
class LyricsSearch(private val sources: LyricsSources, private val scope: CoroutineScope) {
    private val answers = mutableStateMapOf<LyricsProvider, ProviderResult>()
    private val jobs = HashMap<LyricsProvider, Job>()

    /** The song as searched (title and artist can be changed in «Buscar letra»); null: not searched yet. */
    var query by mutableStateOf<Song?>(null)
        private set

    /** What each source answered; a source without an answer is still searching. */
    val results: Map<LyricsProvider, ProviderResult?> get() = answers.toMap()

    fun searching(liriqoOn: Boolean): Boolean =
        query != null && (LyricsProvider.LRCLIB !in answers || (liriqoOn && LyricsProvider.LIRIQO !in answers))

    fun start(song: Song, liriqoOn: Boolean) {
        query = song
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        answers.clear()
        ask(LyricsProvider.LRCLIB)
        if (liriqoOn) ask(LyricsProvider.LIRIQO)
    }

    fun ask(provider: LyricsProvider) {
        val song = query ?: return
        jobs[provider]?.cancel()
        answers.remove(provider)
        val source = if (provider == LyricsProvider.LRCLIB) sources.lrclib else sources.liriqo
        jobs[provider] = scope.launch {
            answers[provider] = try {
                withContext(Dispatchers.IO) { source(song) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderResult.Failed("No se ha podido buscar en ${provider.label}")
            }
        }
    }
}

/** A text chosen in «Buscar letra», shown in «Vista previa» before using it. */
data class LyricsChoice(
    val title: String,
    val artist: String,
    val sources: List<String>,
    val kind: String,
    val lines: List<LyricLine>,
    /** The user's own lyric (kept with its times), not a version found online. */
    val mine: Boolean = false,
)

// --------------------------------------------------------------------------------- Shared parts

/** A full-screen step of the guided editor, with its back arrow and title. */
@Composable
internal fun GuidePage(title: String, onBack: () -> Unit, tag: String, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(Sonora.colors.background).statusBarsPadding().navigationBarsPadding().imePadding().testTag(tag)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingsBackButton(onBack = onBack)
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.fillMaxSize().padding(horizontal = 0.dp)) { content() }
        }
    }
}

/** The song at the top of a step: its cover, title and artist. */
@Composable
internal fun GuideSong(song: Song, modifier: Modifier = Modifier, extra: String? = null) {
    Row(modifier.fillMaxWidth().glass(KalenaShapes.container).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(56.dp), size = ArtSize.SMALL)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            extra?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
internal fun GuideBadge(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
internal fun GuidePrimary(text: String, tag: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth().height(50.dp).testTag(tag),
    ) { Text(text, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun GuideSecondary(text: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Sonora.colors.divider),
        modifier = modifier.fillMaxWidth().height(50.dp).testTag(tag),
    ) { Text(text, color = Sonora.colors.textPrimary) }
}

/** A source's mark: its initial on its colour (no logos). */
@Composable
internal fun SourceMark(name: String, size: Int = 30) {
    val color = sourceColor(name)
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)).background(color), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

private fun sourceColor(name: String): Color = when {
    name.startsWith("Apple") -> Color(0xFFFA2D48)
    name.startsWith("KuGou") -> Color(0xFF2B8CFF)
    name.startsWith("QQ") -> Color(0xFF2FB36B)
    name.startsWith("NetEase") -> Color(0xFFD9363E)
    name.startsWith("YouTube") -> Color(0xFFE53935)
    name.startsWith("Musixmatch") -> Color(0xFFFF6A3D)
    name.startsWith("LRCLIB") -> Color(0xFF6E62E5)
    name.startsWith("LiriQo") -> Color(0xFF8A5CF6)
    name.startsWith("Jellyfin") -> Color(0xFF7B5BD6)
    else -> Color(0xFF6B6B7A)
}

/** «Letra completa», «Palabras», «Líneas»: what a version has, in short. */
internal fun kindOf(c: CheckedCandidate): String = when {
    c.wordTimesUsable -> "Palabras"
    c.lineTimesUsable && c.level >= SyncLevel.WORD && c.estimated != null -> "Líneas · palabras estimadas"
    c.lineTimesUsable -> "Líneas"
    else -> "Letra completa"
}

// ------------------------------------------------------------------------------- 1 · Buscar letra

/**
 * «Buscar letra»: Kalena looks for the lyric by title and artist (LRCLIB and, if turned on,
 * LiriQo) and shows the versions, the same text once, best first. The user's own lyric, if there
 * is one, is the first card. Choosing one only opens its preview.
 */
@Composable
fun FindLyricsScreen(
    song: Song,
    current: List<LyricLine>,
    currentSource: String?,
    search: LyricsSearch,
    liriqoOn: Boolean,
    /** LiriQo is off and was never offered: ask once before the first search. */
    askLiriqoFirst: Boolean,
    /** The answer (turned on or not), to keep in Settings. */
    onLiriqoAnswer: (Boolean) -> Unit,
    onOpen: (LyricsChoice) -> Unit,
    onWrite: () -> Unit,
    onClose: () -> Unit,
) {
    var title by remember { mutableStateOf(search.query?.title ?: song.title) }
    var artist by remember { mutableStateOf(search.query?.artistLine ?: (song.primaryArtist?.name ?: song.albumArtist.orEmpty())) }
    var askLiriqo by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf<LyricsProvider?>(null) }

    fun query() = song.copy(title = title.trim().ifEmpty { song.title }, artists = listOf(ArtistRef(song.primaryArtist?.id, artist.trim())))
    fun go(liriqo: Boolean) = search.start(query(), liriqo)

    LaunchedEffect(Unit) {
        when {
            search.query != null -> Unit
            askLiriqoFirst -> askLiriqo = true
            else -> go(liriqoOn)
        }
    }

    val results = search.results
    val asked = search.query ?: song
    val versions = remember(results, liriqoOn, asked) { LyricsFlow.textVersions(results, liriqoOn, asked, emptyList()) }
    val shown = versions.filter { v -> filter?.let { v.has(it) } ?: true }
    val searching = search.searching(liriqoOn)
    val hasMine = current.any { it.text.isNotBlank() }

    GuidePage("Buscar letra", onBack = onClose, tag = "guide_find_lyrics") {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it }, label = { Text("Título") }, singleLine = true,
                        colors = fieldColors(), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().testTag("guide_title"),
                    )
                    OutlinedTextField(
                        value = artist, onValueChange = { artist = it }, label = { Text("Artista") }, singleLine = true,
                        colors = fieldColors(), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().testTag("guide_artist"),
                    )
                    GuidePrimary("Buscar letras", "guide_search", enabled = !searching) {
                        if (askLiriqoFirst) askLiriqo = true else go(liriqoOn)
                    }
                }
            }
            if (search.query != null) {
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill("Todas (${versions.size})", filter == null) { filter = null }
                        if (liriqoOn) FilterPill("LiriQo (${versions.count { it.has(LyricsProvider.LIRIQO) }})", filter == LyricsProvider.LIRIQO) { filter = LyricsProvider.LIRIQO }
                        FilterPill("LRCLIB (${versions.count { it.has(LyricsProvider.LRCLIB) }})", filter == LyricsProvider.LRCLIB) { filter = LyricsProvider.LRCLIB }
                    }
                }
                item { SearchStatus(results, liriqoOn, onRetry = search::ask) }
            }
            if (hasMine && filter == null) {
                item {
                    VersionRow(
                        song = song,
                        title = "Tu letra actual",
                        subtitle = listOfNotNull(currentSource?.let { "En $it" }, "${current.count { it.text.isNotBlank() }} líneas").joinToString(" · "),
                        badges = listOf((currentSource ?: "Jellyfin") to Sonora.colors.accent),
                        score = null,
                        tag = "guide_version_mine",
                    ) {
                        onOpen(LyricsChoice(song.title, song.artistLine, listOf(currentSource ?: "Jellyfin"), "Tu letra", current, mine = true))
                    }
                }
            }
            items(shown) { v ->
                val c = v.checked.candidate
                VersionRow(
                    song = song,
                    title = c.title ?: asked.title,
                    subtitle = listOfNotNull(c.artist, c.durationMs?.let { LyricsSearchModel.clock(it) }, "${c.lines.count { it.text.isNotBlank() }} líneas").joinToString(" · "),
                    badges = v.sources.map { LyricsSearchModel.sourceLabel(it.candidate).substringBefore(" · ") }.distinct().map { it to Sonora.colors.accent } +
                        listOf(kindOf(v.checked) to if (v.checked.estimated != null) GuideAmber else Sonora.colors.textSecondary),
                    score = v.score,
                    tag = "guide_version",
                ) {
                    onOpen(
                        LyricsChoice(
                            title = c.title ?: asked.title,
                            artist = c.artist ?: asked.artistLine,
                            sources = v.sources.map { LyricsSearchModel.sourceLabel(it.candidate) }.distinct(),
                            kind = kindOf(v.checked),
                            lines = LyricsFlow.textOf(v.checked),
                        ),
                    )
                }
            }
            if (search.query != null && !searching && versions.isEmpty()) {
                item {
                    Text(
                        "No se ha encontrado ninguna letra. Revisa el título y el artista, o escríbela tú.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Sonora.colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    )
                }
            }
            item {
                TextButton(onClick = onWrite, modifier = Modifier.fillMaxWidth().testTag("guide_write")) {
                    Text("Escribir o pegar la letra", color = Sonora.colors.accent)
                }
            }
        }
    }

    if (askLiriqo) {
        AlertDialog(
            onDismissRequest = {},
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Buscar también en LiriQo?") },
            text = {
                Text(
                    "LiriQo reúne letras con tiempos de Apple Music, KuGou y QQ Music: es la única forma de tener el karaoke palabra a palabra sin esperar a la IA. " +
                        "Es un servicio no oficial de un particular y puede dejar de funcionar. Solo se envían el título, el artista y la duración de la canción; " +
                        "nunca tu servidor, tu usuario ni el audio. Puedes cambiarlo en Ajustes → Letras.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askLiriqo = false
                    onLiriqoAnswer(true)
                    go(true)
                }, modifier = Modifier.testTag("guide_liriqo_yes")) { Text("Usar LiriQo", color = Sonora.colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askLiriqo = false
                    onLiriqoAnswer(false)
                    go(false)
                }, modifier = Modifier.testTag("guide_liriqo_no")) { Text("Solo LRCLIB") }
            },
        )
    }
}

@Composable
private fun FilterPill(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (on) Sonora.colors.background else Sonora.colors.textSecondary,
        modifier = Modifier
            .clip(KalenaShapes.pill)
            .background(if (on) Sonora.colors.accent else Sonora.colors.textPrimary.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** While searching, and when a source failed (never «no lyrics»: it can be asked again). */
@Composable
private fun SearchStatus(results: Map<LyricsProvider, ProviderResult?>, liriqoOn: Boolean, onRetry: (LyricsProvider) -> Unit) {
    val asked = LyricsProvider.entries.filter { it != LyricsProvider.LIRIQO || liriqoOn }
    val waiting = asked.filter { results[it] == null }
    val failed = asked.mapNotNull { p -> (results[p] as? ProviderResult.Failed)?.let { p to it } }
    if (waiting.isEmpty() && failed.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (waiting.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Sonora.colors.accent)
                Spacer(Modifier.width(10.dp))
                Text("Buscando en ${waiting.joinToString(" y ") { it.label }}…", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
            }
        }
        failed.forEach { (p, f) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Sonora.colors.danger, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(f.reason + ". No significa que no haya letra.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.danger, modifier = Modifier.weight(1f))
                if (f.retryable) TextButton(onClick = { onRetry(p) }, modifier = Modifier.testTag("guide_retry_${p.name}")) { Text("Reintentar", color = Sonora.colors.accent) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VersionRow(song: Song, title: String, subtitle: String, badges: List<Pair<String, Color>>, score: Int?, tag: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .glass(KalenaShapes.tile)
            .then(if (score != null && score >= 90) Modifier.border(1.5.dp, Sonora.colors.accent.copy(alpha = 0.7f), KalenaShapes.tile) else Modifier)
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.Top,
    ) {
        Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(64.dp), size = ArtSize.SMALL)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                badges.forEach { (t, c) -> GuideBadge(t, c) }
            }
        }
        if (score != null) {
            Spacer(Modifier.width(8.dp))
            GuideBadge("$score %", if (score >= 80) Sonora.colors.accent else Sonora.colors.textSecondary)
        }
    }
}

// ----------------------------------------------------------------------------- 2 · Vista previa

/** «Vista previa de la letra»: the whole text, to check it is the right one before using it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsPreviewScreen(song: Song, choice: LyricsChoice, onUse: () -> Unit, onOther: () -> Unit) {
    GuidePage("Vista previa de la letra", onBack = onOther, tag = "guide_preview") {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(84.dp), size = ArtSize.SMALL)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(choice.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(choice.artist, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    song.album?.let { a ->
                        Text("Álbum: $a" + (song.year?.let { " ($it)" } ?: ""), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        choice.sources.forEach { GuideBadge(it, Sonora.colors.accent) }
                        GuideBadge(choice.kind, Sonora.colors.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().glass(KalenaShapes.container),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            ) {
                items(choice.lines) { line ->
                    Text(
                        line.text.ifBlank { " " },
                        style = MaterialTheme.typography.bodyLarge,
                        color = Sonora.colors.textPrimary,
                        modifier = Modifier.padding(vertical = if (line.text.isBlank()) 4.dp else 2.dp),
                    )
                }
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GuidePrimary(if (choice.mine) "Usar mi letra" else "Usar esta letra", "guide_use_lyrics", onClick = onUse)
                GuideSecondary("Buscar otra versión", "guide_other_version", onClick = onOther)
            }
        }
    }
}

// ----------------------------------------------------------------------- 3 · Buscar sincronización

/**
 * «Buscar sincronización»: what each source has for the chosen lyric and the best result for it
 * (the lyric keeps every character; only times are taken). Nothing is saved here.
 */
@Composable
fun FindSyncScreen(
    song: Song,
    lines: List<LyricLine>,
    search: LyricsSearch,
    liriqoOn: Boolean,
    onTurnOnLiriqo: () -> Unit,
    onUse: (BestSync) -> Unit,
    onOthers: () -> Unit,
    onAi: () -> Unit,
    onManual: () -> Unit,
    onClose: () -> Unit,
) {
    LaunchedEffect(Unit) { if (search.query == null) search.start(song, liriqoOn) }
    val results = search.results
    val asked = search.query ?: song
    val searching = search.searching(liriqoOn)
    val rows = remember(results, liriqoOn, lines, asked) { LyricsFlow.syncRows(results, liriqoOn, asked, lines) }
    val best = remember(results, liriqoOn, lines, asked) { LyricsFlow.best(results, liriqoOn, asked, lines) }

    GuidePage(if (searching) "Buscando sincronización…" else "Sincronización", onBack = onClose, tag = "guide_find_sync") {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { GuideSong(song) }
            item {
                Column(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(horizontal = 14.dp, vertical = 6.dp)) {
                    rows.forEach { r ->
                        SourceRow(
                            r,
                            onRetry = { search.ask(r.provider) },
                            onTurnOn = { onTurnOnLiriqo(); search.ask(LyricsProvider.LIRIQO) },
                        )
                    }
                }
            }
            if (best != null) {
                item { BestCard(best) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GuidePrimary("Usar este resultado", "guide_use_best") { onUse(best) }
                        GuideSecondary("Ver otros resultados", "guide_other_results", onClick = onOthers)
                    }
                }
            } else if (!searching) {
                item {
                    Column(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ninguna fuente tiene tiempos para esta letra", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
                        Text(
                            "La IA puede escuchar la canción en este móvil y poner el tiempo de cada palabra. Es lo más lento: la canción entera.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Sonora.colors.textSecondary,
                        )
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GuidePrimary("Sincronizar con IA", "guide_sync_ai", onClick = onAi)
                        GuideSecondary("Edición manual", "guide_manual", onClick = onManual)
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceRow(r: SyncRow, onRetry: () -> Unit, onTurnOn: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("guide_source_${r.name}"), verticalAlignment = Alignment.CenterVertically) {
        SourceMark(r.name)
        Spacer(Modifier.width(12.dp))
        Text(r.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val found = r.status == SyncRowStatus.WORDS || r.status == SyncRowStatus.LINES
        when (r.status) {
            SyncRowStatus.OFF -> TextButton(onClick = onTurnOn, modifier = Modifier.testTag("guide_liriqo_on")) { Text("Activar", color = Sonora.colors.accent) }
            SyncRowStatus.FAILED -> TextButton(onClick = onRetry) { Text("Reintentar", color = Sonora.colors.accent) }
            else -> Text(
                LyricsFlow.statusText(r.status),
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    found -> Sonora.colors.accent
                    r.status == SyncRowStatus.ESTIMATED -> GuideAmber
                    else -> Sonora.colors.textTertiary
                },
            )
        }
        Spacer(Modifier.width(8.dp))
        when {
            r.status == SyncRowStatus.SEARCHING -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Sonora.colors.accent)
            found -> StatusDot(Icons.Rounded.Check, Sonora.colors.accent)
            r.status == SyncRowStatus.ESTIMATED -> StatusDot(Icons.Rounded.Check, GuideAmber)
            r.status == SyncRowStatus.FAILED -> StatusDot(Icons.Rounded.ErrorOutline, Sonora.colors.danger)
            r.status == SyncRowStatus.OFF -> Unit
            r.status == SyncRowStatus.TEXT_ONLY -> StatusDot(Icons.Rounded.Remove, Sonora.colors.textTertiary)
            else -> StatusDot(Icons.Rounded.Close, Sonora.colors.textTertiary)
        }
    }
}

@Composable
private fun StatusDot(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color) {
    Box(Modifier.size(20.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun BestCard(b: BestSync) {
    val name = LyricsSearchModel.sourceLabel(b.checked.candidate)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.container)
            .background(Sonora.colors.accent.copy(alpha = 0.10f))
            .border(1.5.dp, Sonora.colors.accent.copy(alpha = 0.7f), KalenaShapes.container)
            .padding(16.dp)
            .testTag("guide_best"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Mejor resultado encontrado", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.accent)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SourceMark(name, size = 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
                Text(LyricsFlow.syncText(b), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
                Text(LyricsFlow.bestFacts(b), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
            }
        }
        LyricsFlow.agreementText(b)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = if (b.disagreements.isEmpty()) Sonora.colors.textSecondary else GuideAmber)
        }
        if (b.checked.estimated != null && b.checked.level >= SyncLevel.WORD) {
            Text(
                "Sus palabras están estimadas, no medidas: se usan solo sus tiempos de línea.",
                style = MaterialTheme.typography.bodySmall,
                color = GuideAmber,
            )
        }
        b.checked.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = GuideAmber) }
        if (b.disagreements.isNotEmpty() && b.transfer.report.lineOnlyLines == 0) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = GuideAmber, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Las líneas con palabras que no coinciden quedan marcadas como dudosas en el karaoke, para que las escuches.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        } else if (b.transfer.report.wordLines == 0 || b.transfer.report.lineOnlyLines > 0) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Las palabras de cada línea las colocará la IA después, usando estos tiempos de línea como guía.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        }
    }
}

/** Where a version found online came from, for «Información y confianza» in the karaoke. */
fun provenanceOf(b: BestSync): LyricsProvenance = LyricsProvenance(
    source = LyricsSearchModel.sourceLabel(b.checked.candidate),
    sync = LyricsFlow.syncText(b),
    coverage = b.coverage,
    agreement = LyricsFlow.agreementText(b),
    estimated = b.checked.estimated != null && b.checked.level >= SyncLevel.WORD,
)

/** Where the lyric's times come from (shown in the karaoke until it is saved). */
data class LyricsProvenance(
    val source: String,
    val sync: String,
    val coverage: Int? = null,
    val agreement: String? = null,
    val estimated: Boolean = false,
    /** The AI placed the words: how many lines it was sure of. */
    val ai: String? = null,
)
