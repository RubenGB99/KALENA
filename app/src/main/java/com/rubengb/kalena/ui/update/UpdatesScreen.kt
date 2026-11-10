package com.rubengb.kalena.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import com.rubengb.kalena.data.update.ChangeBlock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.rubengb.kalena.ui.components.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.update.AppUpdate
import com.rubengb.kalena.data.update.ChangelogVersion
import com.rubengb.kalena.data.update.UpdateRules
import com.rubengb.kalena.data.update.UpdateState
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass

/**
 * Perfil → «Actualizaciones» in style Galaxy (Jorge, 10-nov: «con el diseño de Galaxy», as Material's
 * of 3.1.3): the installed version, its state and «Buscar» at the top, and under them every version
 * in its own glass card, the newest open, with its novedades and arreglos. Read from the copy that
 * comes inside the app, so it works without connection; GitHub is only asked when looking.
 */
@Composable
fun UpdatesScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val manager = container.updates
    val state by manager.state.collectAsStateWithLifecycle()
    val latest by manager.latest.collectAsStateWithLifecycle()
    var history by remember { mutableStateOf<List<ChangelogVersion>?>(null) }
    LaunchedEffect(Unit) {
        history = manager.bundledChangelog().versions.sortedWith { a, b -> UpdateRules.compare(b.version, a.version) }
    }
    val current = manager.currentVersion
    val colors = Sonora.colors

    Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 64.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            item(key = "title") {
                Text(
                    "Actualizaciones",
                    style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineMedium, "Actualizaciones"),
                    color = colors.textPrimary,
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(bottom = 16.dp).semantics { heading() },
                )
            }
            item(key = "status") {
                StatusCard(current, state, latest, onCheck = manager::checkNow, onOpen = manager::present, modifier = Modifier.widthIn(max = 720.dp))
            }
            item(key = "historyTitle") {
                Text(
                    "Historial de versiones",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = 24.dp, bottom = 4.dp),
                )
            }
            val list = history
            if (list == null) item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(color = colors.accent, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                }
            } else {
                val newest = list.firstOrNull()?.version
                items(list.size, key = { list[it].version }) { i ->
                    val v = list[i]
                    VersionCard(
                        v,
                        latest = v.version == newest,
                        installed = UpdateRules.compare(v.version, current) == 0,
                        initiallyOpen = v.version == newest,
                        modifier = Modifier.widthIn(max = 720.dp),
                    )
                }
            }
        }
        com.rubengb.kalena.ui.settings.SettingsBackButton(
            onBack = navigator::back,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 12.dp, top = 8.dp),
        )
    }
}

/** What Perfil and this screen say about updates: «Al día», «Versión 2.1.0 disponible»… */
fun updateStatusText(state: UpdateState, latest: AppUpdate?, current: String): String? = when {
    state is UpdateState.Checking -> "Comprobando…"
    latest != null && UpdateRules.compare(latest.version, current) > 0 -> "Versión ${latest.version} disponible"
    state is UpdateState.UpToDate -> "Tienes la última versión"
    state is UpdateState.Failed && state.update == null -> "No se pudo comprobar"
    else -> null
}

@Composable
private fun StatusCard(current: String, state: UpdateState, latest: AppUpdate?, onCheck: () -> Unit, onOpen: (AppUpdate) -> Unit, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    val newer = latest?.takeIf { UpdateRules.compare(it.version, current) > 0 }
    Column(modifier.fillMaxWidth().glass(KalenaShapes.container).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Kalena $current", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(
                    updateStatusText(state, latest, current) ?: "Versión instalada",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (newer != null) colors.accent else colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (newer != null) {
                OutlinedButton(
                    onClick = { onOpen(newer) },
                    shape = KalenaShapes.pill,
                    border = BorderStroke(1.dp, colors.accent),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Ver la versión ${newer.version}", color = colors.accent, maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onCheck,
                enabled = state !is UpdateState.Checking,
                shape = KalenaShapes.pill,
                border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
                modifier = Modifier.weight(1f),
            ) {
                if (state is UpdateState.Checking) {
                    androidx.compose.material3.CircularProgressIndicator(color = colors.textPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("Buscar", color = colors.textPrimary)
            }
        }
    }
}

/** A version in its glass card: «v3.1.3», its badges, its date and what it has; open, its changes by kind. */
@Composable
private fun VersionCard(v: ChangelogVersion, latest: Boolean, installed: Boolean, initiallyOpen: Boolean, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    var open by androidx.compose.runtime.saveable.rememberSaveable(v.version) { mutableStateOf(initiallyOpen) }
    val arrow by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, androidx.compose.animation.core.tween(250), label = "versionArrow")
    val blocks = remember(v) { v.blocks() }
    Column(
        modifier.padding(top = 10.dp).fillMaxWidth().glass(KalenaShapes.container)
            .animateContentSize(androidx.compose.animation.core.tween(250)),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (open) "Ocultar cambios" else "Ver cambios") { open = !open }
                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("v${v.version}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = colors.textPrimary)
                    if (latest) Badge("Última", colors.accent)
                    if (installed) Badge("Instalada", colors.textSecondary)
                }
                Text(
                    (listOfNotNull(dateLabel(v.date)) + blocks.map { it.label }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 2,
                )
            }
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.rotate(arrow))
        }
        androidx.compose.animation.AnimatedVisibility(
            open,
            enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(300)) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(250)) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                blocks.forEach { Block(it) }
            }
        }
    }
}

@Composable
private fun Badge(text: String, tone: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = tone,
        modifier = Modifier.clip(KalenaShapes.pill).background(tone.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** One kind of change: its icon, its title and count, and its items (the first four, then «Mostrar todos»). */
@Composable
private fun Block(b: ChangeBlock) {
    val colors = Sonora.colors
    var all by androidx.compose.runtime.saveable.rememberSaveable(b.kind, b.items.size) { mutableStateOf(false) }
    val shown = if (all || b.items.size <= 4) b.items else b.items.take(4)
    val icon = when (b.kind) {
        ChangeBlock.Kind.NEW -> Icons.Rounded.AutoAwesome
        ChangeBlock.Kind.ALL -> Icons.AutoMirrored.Rounded.TrendingUp
        ChangeBlock.Kind.FIXES -> Icons.Rounded.BugReport
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(colors.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
            }
            Text(b.kind.title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, modifier = Modifier.weight(1f).padding(start = 12.dp))
            Text("${b.items.size}", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
        }
        shown.forEach { item ->
            Row(Modifier.padding(start = 12.dp, top = 8.dp)) {
                Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(colors.accent))
                Text(item.text, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.padding(start = 12.dp).widthIn(max = 640.dp))
            }
        }
        if (b.items.size > 4) Text(
            if (all) "Mostrar menos" else "Mostrar todos (${b.items.size})",
            style = MaterialTheme.typography.labelLarge, color = colors.accent,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp).clip(KalenaShapes.pill).clickable(role = androidx.compose.ui.semantics.Role.Button) { all = !all }.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}
