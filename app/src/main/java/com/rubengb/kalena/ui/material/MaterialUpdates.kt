package com.rubengb.kalena.ui.material

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.update.ChangeBlock
import com.rubengb.kalena.data.update.ChangelogVersion
import com.rubengb.kalena.data.update.UpdateRules
import com.rubengb.kalena.data.update.UpdateState
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.update.dateLabel
import com.rubengb.kalena.ui.update.updateStatusText

/**
 * Perfil → «Actualizaciones» in style Material (3.1.3, Rubén 10-nov: the screens still in Galaxy's
 * look, «hazlo con lógica»): the same as Galaxy's — the installed version, its state, «Buscar
 * actualizaciones», and every version, the newest open — with Ajustes' pieces: its bar, its groups
 * on surface-container, its headings in primary and Material's buttons.
 */
@Composable
fun MaterialUpdatesScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val scheme = MaterialTheme.colorScheme
    val manager = container.updates
    val state by manager.state.collectAsStateWithLifecycle()
    val latest by manager.latest.collectAsStateWithLifecycle()
    var history by remember { mutableStateOf<List<ChangelogVersion>?>(null) }
    LaunchedEffect(Unit) { history = manager.bundledChangelog().versions.sortedWith { a, b -> UpdateRules.compare(b.version, a.version) } }
    val current = manager.currentVersion
    val newer = latest?.takeIf { UpdateRules.compare(it.version, current) > 0 }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        MaterialPageBar("Actualizaciones", navigator::back)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = centredSide(maxWidth)
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = side, end = side, bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            item(key = "status") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainer).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(if (newer != null) scheme.primary else scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                            MSym("system_update", tint = if (newer != null) scheme.onPrimary else scheme.onSecondaryContainer)
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text("Kalena $current", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            Text(
                                updateStatusText(state, latest, current) ?: "Versión instalada",
                                style = MaterialTheme.typography.bodyMedium, color = if (newer != null) scheme.primary else scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (newer != null) MaterialButton("Ver la versión ${newer.version}", "download", filled = true, onClick = { manager.present(newer) }, modifier = Modifier.weight(1f), height = 48.dp)
                        if (state is UpdateState.Checking) Box(Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = scheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                        } else MaterialButton("Buscar", "refresh", filled = false, onClick = manager::checkNow, modifier = Modifier.weight(1f), height = 48.dp)
                    }
                }
            }
            item(key = "historyTitle") { MaterialSettingsHeading("Historial de versiones") }
            val list = history
            if (list == null) item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = scheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                }
            } else {
                // (From the list itself: a value read out here would be the one before it loaded.)
                val newest = list.firstOrNull()?.version
                val firstOlder = list.indexOfFirst { UpdateRules.compare(it.version, current) < 0 }
                items(list.size, key = { list[it].version }) { i ->
                    val v = list[i]
                    if (i == firstOlder) MaterialSettingsHeading("Versiones anteriores")
                    VersionCard(v, latest = v.version == newest, installed = UpdateRules.compare(v.version, current) == 0, initiallyOpen = v.version == newest)
                }
            }
        }
        }
    }
}

/** A version: «v3.1.3», its badges, its date and what it has; open, its changes by kind. */
@Composable
private fun VersionCard(v: ChangelogVersion, latest: Boolean, installed: Boolean, initiallyOpen: Boolean) {
    val scheme = MaterialTheme.colorScheme
    var open by rememberSaveable(v.version) { mutableStateOf(initiallyOpen) }
    val arrow by animateFloatAsState(if (open) 180f else 0f, tween(250), label = "versionArrow")
    val blocks = remember(v) { v.blocks() }
    Column(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainer).animateContentSize(tween(250)),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "Ocultar cambios" else "Ver cambios") { open = !open }.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("v${v.version}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = scheme.onSurface)
                    if (latest) Badge("Última", scheme.primaryContainer, scheme.onPrimaryContainer)
                    if (installed) Badge("Instalada", scheme.tertiaryContainer, scheme.onTertiaryContainer)
                }
                Text(
                    (listOfNotNull(dateLabel(v.date)) + blocks.map { it.label }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2,
                )
            }
            MSym("expand_more", tint = scheme.onSurfaceVariant, modifier = Modifier.rotate(arrow))
        }
        AnimatedVisibility(open, enter = expandVertically(tween(300)) + fadeIn(tween(200)), exit = shrinkVertically(tween(250)) + fadeOut(tween(150))) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                blocks.forEach { Block(it) }
            }
        }
    }
}

@Composable
private fun Badge(text: String, bg: Color, fg: Color) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = fg, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 2.dp))
}

/** One kind of change: its icon in a tonal circle, its title and count, and its items (the first four, then «Mostrar todos»). */
@Composable
private fun Block(b: ChangeBlock) {
    val scheme = MaterialTheme.colorScheme
    var all by rememberSaveable(b.kind, b.items.size) { mutableStateOf(false) }
    val shown = if (all || b.items.size <= 4) b.items else b.items.take(4)
    val (bg, fg) = when (b.kind) {
        ChangeBlock.Kind.NEW -> scheme.primaryContainer to scheme.onPrimaryContainer
        ChangeBlock.Kind.ALL -> scheme.secondaryContainer to scheme.onSecondaryContainer
        ChangeBlock.Kind.FIXES -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                MSym(when (b.kind) { ChangeBlock.Kind.NEW -> "auto_awesome"; ChangeBlock.Kind.ALL -> "trending_up"; ChangeBlock.Kind.FIXES -> "bug_report" }, size = 18.dp, tint = fg)
            }
            Text(b.kind.title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, modifier = Modifier.weight(1f).padding(start = 12.dp))
            Text("${b.items.size}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        }
        shown.forEach { item ->
            Row(Modifier.padding(start = 12.dp, top = 8.dp)) {
                Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(scheme.primary))
                Text(item.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.padding(start = 12.dp).widthIn(max = 640.dp))
            }
        }
        if (b.items.size > 4) Text(
            if (all) "Mostrar menos" else "Mostrar todos (${b.items.size})",
            style = MaterialTheme.typography.labelLarge, color = scheme.primary,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { all = !all }.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}
