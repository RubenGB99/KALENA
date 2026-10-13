package com.rubengb.kalena.ui.update

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.rubengb.kalena.ui.components.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.update.AppUpdate
import com.rubengb.kalena.data.update.ChangeBlock
import com.rubengb.kalena.data.update.ChangelogItem
import com.rubengb.kalena.data.update.ChangelogVersion
import com.rubengb.kalena.data.update.UpdateManager
import com.rubengb.kalena.data.update.UpdateRules
import com.rubengb.kalena.data.update.UpdateState
import com.rubengb.kalena.ui.components.ThemedKalenaLogo
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * "Hay una actualización disponible" (Móvil and Tablet): what changes from the installed
 * version to the new one, and the history of every version as a timeline (newest first, the
 * installed one marked, older ones under "Versiones anteriores"), each with its changes grouped
 * into Novedades and Arreglos (older versions: their notes as they were, in one block). Download and install work as always (Android always
 * asks to confirm). On a phone everything scrolls in one column with the actions at the bottom;
 * on a wide screen the summary and actions sit on the left and the history on the right.
 */
@Composable
fun UpdateScreen(manager: UpdateManager) {
    val visible by manager.visible.collectAsStateWithLifecycle()
    val state by manager.state.collectAsStateWithLifecycle()
    if (!visible) return
    val update = when (val s = state) {
        is UpdateState.Available -> s.update
        is UpdateState.Downloading -> s.update
        is UpdateState.NeedsPermission -> s.update
        is UpdateState.Installing -> s.update
        is UpdateState.Failed -> s.update
        else -> null
    } ?: return
    // Back from Android's "install unknown apps" screen: carry on if it was allowed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { manager.onResumed() }
    val busy = state is UpdateState.Downloading || state is UpdateState.Installing

    var history by remember(update.version) { mutableStateOf<List<ChangelogVersion>?>(null) }
    LaunchedEffect(update.version) {
        val versions = manager.changelog(update)?.versions?.takeIf { it.isNotEmpty() }
        // Without a history, the notes of the new version alone.
        history = (versions ?: listOf(ChangelogVersion(update.version, changes = update.notes.map { ChangelogItem("novedad", it) })))
            .sortedWith { a, b -> UpdateRules.compare(b.version, a.version) }
    }
    val current = manager.currentVersion

    // Shown as a screen of the app (not a separate dialog window), so it gets the real system
    // bar insets and its buttons always sit above the navigation bar.
    androidx.activity.compose.BackHandler(enabled = !busy) { manager.later() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Sonora.colors.background)
            // Nothing behind it reacts to touches.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        val colors = Sonora.colors
        // Downloading and installing take over the whole screen; the history comes back if the
        // download is cancelled or fails.
        val progressStep = state is UpdateState.Downloading || state is UpdateState.Installing
        AnimatedContent(
            targetState = progressStep,
            transitionSpec = { fadeIn(KalenaMotion.enter(KalenaMotion.LONG)) togetherWith fadeOut(KalenaMotion.exit()) },
            modifier = Modifier.fillMaxSize().background(colors.background),
            label = "updateStep",
        ) { inProgress ->
        if (inProgress) {
            InstallProgress(update, state, onCancel = manager::cancel)
        } else Box(Modifier.fillMaxSize().background(colors.background)) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val wide = maxWidth >= 720.dp && maxWidth > maxHeight
                val sideWidth = minOf(maxWidth * 0.4f, 420.dp)
                val versions = history
                if (wide) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
                        Column(Modifier.width(sideWidth).fillMaxHeight()) {
                            Header(update, onClose = manager::later, closeEnabled = !busy)
                            Spacer(Modifier.height(20.dp))
                            Summary(current, update, versions)
                            Spacer(Modifier.weight(1f))
                            Actions(manager, update, state)
                        }
                        Spacer(Modifier.width(28.dp))
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                            Timeline(versions, current, update.version, Modifier.widthIn(max = 680.dp).fillMaxSize())
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                        Header(update, onClose = manager::later, closeEnabled = !busy, modifier = Modifier.padding(top = 12.dp))
                        Spacer(Modifier.height(16.dp))
                        Timeline(
                            versions,
                            current,
                            update.version,
                            Modifier.weight(1f).fillMaxWidth(),
                            top = { Summary(current, update, versions, Modifier.padding(bottom = 20.dp)) },
                        )
                        Spacer(Modifier.height(12.dp))
                        Actions(manager, update, state, Modifier.padding(bottom = 12.dp))
                    }
                }
            }
        }
        }
    }
}

/**
 * "Descargando actualización…" with a progress ring (percentage and MB), then "Instalando
 * actualización…" with the logo breathing while Android shows its own confirmation.
 */
@Composable
private fun InstallProgress(update: AppUpdate, state: UpdateState, onCancel: () -> Unit) {
    val colors = Sonora.colors
    val installing = state is UpdateState.Installing
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(KalenaShapes.tile).background(Color.Black), contentAlignment = Alignment.Center) {
                ThemedKalenaLogo(size = 28.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
                Text(
                    if (installing) "Instalando actualización…" else "Descargando actualización…",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                )
                Text("Kalena · v${update.version}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, fontWeight = Sonora.lightWeight)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (state is UpdateState.Downloading) {
                ProgressRing(state.bytes, state.total)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val reduceMotion = Sonora.visual.reduceMotion
                    val breath = androidx.compose.animation.core.rememberInfiniteTransition(label = "installBreath")
                    val alpha by breath.animateFloat(
                        initialValue = 1f,
                        targetValue = if (reduceMotion) 1f else 0.35f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            androidx.compose.animation.core.tween(1100, easing = KalenaMotion.Standard),
                            androidx.compose.animation.core.RepeatMode.Reverse,
                        ),
                        label = "installAlpha",
                    )
                    ThemedKalenaLogo(size = 72.dp, modifier = Modifier.graphicsLayer { this.alpha = alpha })
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "Kalena se cerrará para finalizar la actualización",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        fontWeight = Sonora.lightWeight,
                    )
                }
            }
        }
        if (state is UpdateState.Downloading) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().height(54.dp),
                shape = KalenaShapes.pill,
                border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
            ) {
                Text("Cancelar", color = colors.textPrimary)
            }
        }
    }
}

@Composable
private fun ProgressRing(bytes: Long, total: Long) {
    val colors = Sonora.colors
    val target = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    val fraction by animateFloatAsState(target, KalenaMotion.change(KalenaMotion.SHORT), label = "ringProgress")
    Box(
        Modifier.size(180.dp).semantics { contentDescription = "Descargando, ${(target * 100).toInt()} por ciento" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            val style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawArc(colors.textPrimary.copy(alpha = 0.10f), 0f, 360f, false, topLeft, arcSize, style = style)
            if (fraction > 0f) drawArc(colors.accent, -90f, 360f * fraction, false, topLeft, arcSize, style = style)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (total > 0) "${(target * 100).toInt()} %" else "…",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
            Text(
                if (total > 0) "${mbLabel(bytes)} / ${mbLabel(total)} MB" else "${mbLabel(bytes)} MB",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                fontWeight = Sonora.lightWeight,
            )
        }
    }
}

private fun mbLabel(bytes: Long): String = String.format(Locale("es", "ES"), "%.1f", bytes / 1_048_576.0)

@Composable
private fun Header(update: AppUpdate, onClose: () -> Unit, closeEnabled: Boolean, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(56.dp).clip(KalenaShapes.tile).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) { ThemedKalenaLogo(size = 34.dp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(
                "Hay una actualización disponible",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
            Text("Kalena · v${update.version}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, fontWeight = Sonora.lightWeight)
        }
        IconButton(
            onClick = onClose,
            enabled = closeEnabled,
            modifier = Modifier.glass(CircleShape, strength = 0.9f),
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Más tarde", tint = colors.textPrimary)
        }
    }
}

/** "v1.0.6 → v1.3.0", how many new versions and what they bring in total. */
@Composable
private fun Summary(current: String, update: AppUpdate, history: List<ChangelogVersion>?, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    val newer = history.orEmpty().filter { UpdateRules.compare(it.version, current) > 0 }
    val count = newer.size.coerceAtLeast(1)
    Column(
        modifier
            .fillMaxWidth()
            .clip(KalenaShapes.container)
            .background(colors.backgroundElevated)
            .padding(vertical = 20.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Versión instalada $current, nueva versión ${update.version}" },
        ) {
            VersionPill("v$current", highlighted = false)
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.padding(horizontal = 12.dp).size(20.dp))
            VersionPill("v${update.version}", highlighted = true)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (count == 1) "1 nueva versión" else "$count nuevas versiones",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
        )
        val totals = newer.flatMap { it.blocks() }.groupBy { it.kind }
            .map { (kind, blocks) -> kind to blocks.sumOf { it.items.size } }
            .sortedBy { it.first.ordinal }
        if (totals.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                totals.forEach { (kind, n) -> CountChip(kind, n) }
            }
        }
    }
}

@Composable
private fun VersionPill(text: String, highlighted: Boolean) {
    val colors = Sonora.colors
    Text(
        text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium),
        color = if (highlighted) colors.accent else colors.textSecondary,
        modifier = Modifier
            .clip(KalenaShapes.pill)
            .background(if (highlighted) colors.accent.copy(alpha = 0.16f) else colors.textPrimary.copy(alpha = 0.06f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

private fun kindColor(kind: ChangeBlock.Kind, accent: Color, hiRes: Color): Color = when (kind) {
    ChangeBlock.Kind.NEW -> accent
    ChangeBlock.Kind.ALL -> Color(0xFF4FB6A8)
    ChangeBlock.Kind.FIXES -> hiRes
}

private fun kindIcon(kind: ChangeBlock.Kind): ImageVector = when (kind) {
    ChangeBlock.Kind.NEW -> Icons.Rounded.AutoAwesome
    ChangeBlock.Kind.ALL -> Icons.AutoMirrored.Rounded.TrendingUp
    ChangeBlock.Kind.FIXES -> Icons.Rounded.Build
}

private fun countLabel(kind: ChangeBlock.Kind, n: Int): String = ChangeBlock(kind, List(n) { ChangelogItem("", "") }).label

@Composable
private fun CountChip(kind: ChangeBlock.Kind, n: Int) {
    val colors = Sonora.colors
    val tint = kindColor(kind, colors.accent, colors.hiRes)
    Row(
        Modifier
            .clip(KalenaShapes.pill)
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(kindIcon(kind), contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(countLabel(kind, n), style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

private sealed interface TimelineRow {
    data class Version(val version: ChangelogVersion, val latest: Boolean, val installed: Boolean, val last: Boolean) : TimelineRow
    data object OlderLabel : TimelineRow
}

/** Newest first; the installed version is marked; older ones go under "Versiones anteriores". */
@Composable
internal fun Timeline(
    history: List<ChangelogVersion>?,
    current: String,
    latest: String,
    modifier: Modifier,
    top: (@Composable () -> Unit)? = null,
) {
    val rows = remember(history, current) {
        val list = history.orEmpty()
        buildList {
            var labelAdded = false
            list.forEachIndexed { i, v ->
                val cmp = UpdateRules.compare(v.version, current)
                if (cmp < 0 && !labelAdded) {
                    add(TimelineRow.OlderLabel)
                    labelAdded = true
                }
                add(TimelineRow.Version(v, latest = v.version == latest, installed = cmp == 0, last = i == list.lastIndex))
            }
        }
    }
    LazyColumn(modifier) {
        if (top != null) item(key = "summary") { top() }
        if (history == null) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Sonora.colors.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                }
            }
        }
        items(rows, key = { if (it is TimelineRow.Version) "v" + it.version.version else "older" }) { row ->
            when (row) {
                TimelineRow.OlderLabel -> Text(
                    "Versiones anteriores",
                    style = MaterialTheme.typography.labelLarge,
                    color = Sonora.colors.textSecondary,
                    fontWeight = Sonora.lightWeight,
                    modifier = Modifier.padding(start = 30.dp, top = 12.dp, bottom = 8.dp),
                )
                is TimelineRow.Version -> VersionEntry(row, initiallyOpen = row.latest)
            }
        }
        item(key = "end") { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun VersionEntry(row: TimelineRow.Version, initiallyOpen: Boolean) {
    val colors = Sonora.colors
    val v = row.version
    var open by rememberSaveable(v.version) { mutableStateOf(initiallyOpen) }
    val arrow by animateFloatAsState(if (open) 180f else 0f, KalenaMotion.change(), label = "versionArrow")
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        // Timeline: a dot per version on a thin line.
        Box(Modifier.width(30.dp).fillMaxHeight()) {
            if (!row.last) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(colors.divider),
                )
            }
            val dot = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(12.dp)
            when {
                row.latest -> Box(dot.clip(CircleShape).background(colors.accent))
                row.installed -> Box(dot.border(2.5.dp, colors.accent, CircleShape))
                else -> Box(Modifier.align(Alignment.TopCenter).padding(top = 15.dp).size(6.dp).clip(CircleShape).background(colors.textTertiary))
            }
        }
        Column(Modifier.weight(1f).padding(bottom = 14.dp).animateContentSize(KalenaMotion.change())) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(KalenaShapes.tile)
                    .clickable(role = Role.Button, onClickLabel = if (open) "Ocultar cambios" else "Ver cambios") { open = !open }
                    .padding(start = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "v${v.version}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                        )
                        if (row.latest) Badge("Última", colors.accent)
                        if (row.installed) Badge("Instalada", Color(0xFF4FB6A8))
                    }
                    Text(
                        (listOfNotNull(dateLabel(v.date)) + v.blocks().map { it.label }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        fontWeight = Sonora.lightWeight,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp).rotate(arrow),
                )
            }
            AnimatedVisibility(
                visible = open,
                enter = expandVertically(KalenaMotion.enter()) + fadeIn(KalenaMotion.enter()),
                exit = shrinkVertically(KalenaMotion.exit()) + fadeOut(KalenaMotion.exit()),
            ) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    v.blocks().forEach { ChangeGroup(it.kind, it.items) }
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, tint: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = tint,
        modifier = Modifier
            .padding(start = 8.dp)
            .clip(KalenaShapes.pill)
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** One block of changes of a version; long lists show the first ones and "Mostrar todos (N)". */
@Composable
private fun ChangeGroup(kind: ChangeBlock.Kind, items: List<ChangelogItem>) {
    val colors = Sonora.colors
    val tint = kindColor(kind, colors.accent, colors.hiRes)
    var all by rememberSaveable(kind, items.size) { mutableStateOf(false) }
    val shown = if (all || items.size <= COLLAPSED_ITEMS) items else items.take(COLLAPSED_ITEMS)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.tile)
            .background(colors.backgroundElevated)
            .padding(14.dp)
            .animateContentSize(KalenaMotion.change()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(KalenaShapes.pill).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Icon(kindIcon(kind), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(10.dp))
            Text(kind.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary, modifier = Modifier.weight(1f))
            Text("${items.size}", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary, fontWeight = Sonora.lightWeight)
        }
        Spacer(Modifier.height(8.dp))
        shown.forEach { item ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(tint))
                Spacer(Modifier.width(10.dp))
                Text(item.text, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            }
        }
        if (items.size > COLLAPSED_ITEMS) {
            Text(
                if (all) "Mostrar menos" else "Mostrar todos (${items.size})",
                style = MaterialTheme.typography.labelLarge,
                color = colors.accent,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(KalenaShapes.pill)
                    .clickable(role = Role.Button) { all = !all }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

private const val COLLAPSED_ITEMS = 4

/** "Hoy", "Ayer", "Hace 3 días" or "5 oct 2026". */
private fun dateLabel(iso: String): String? {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
    val days = ChronoUnit.DAYS.between(date, LocalDate.now())
    return when {
        days <= 0L -> "Hoy"
        days == 1L -> "Ayer"
        days < 7L -> "Hace $days días"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("es", "ES"))).replace(".", "")
    }
}

/** Download / install controls, the same steps as always. */
@Composable
private fun Actions(manager: UpdateManager, update: AppUpdate, state: UpdateState, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    val context = LocalContext.current
    AnimatedContent(
        targetState = state::class,
        transitionSpec = { fadeIn(KalenaMotion.enter()) togetherWith fadeOut(KalenaMotion.exit()) },
        modifier = modifier.fillMaxWidth(),
        label = "updateActions",
    ) { _ ->
        when (val s = state) {
            is UpdateState.Downloading -> DownloadProgress(s.bytes, s.total, onCancel = manager::cancel)
            is UpdateState.Installing -> Working("Abriendo el instalador de Android…")
            is UpdateState.NeedsPermission -> Column {
                Notice(
                    "Para instalar la actualización, Android necesita que permitas a Kalena instalar apps. " +
                        "Solo hay que hacerlo una vez; después vuelve aquí y la instalación sigue sola.",
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Permitir en Ajustes") { context.startActivity(manager.permissionIntent()) }
            }
            else -> Column {
                if (s is UpdateState.Failed) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
                    Spacer(Modifier.height(10.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { manager.skip(update) },
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = KalenaShapes.pill,
                        border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
                    ) {
                        Text("No recordar", color = colors.textPrimary, maxLines = 1)
                    }
                    Box(Modifier.weight(1.6f)) {
                        PrimaryButton(if (s is UpdateState.Failed) "Reintentar" else "Descargar", Icons.Rounded.Download) {
                            manager.download(update)
                        }
                    }
                }
            }
        }
    }
}
