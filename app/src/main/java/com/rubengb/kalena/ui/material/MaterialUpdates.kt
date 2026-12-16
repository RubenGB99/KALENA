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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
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

    val bar = androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().statusBarsPadding().nestedScroll(bar.nestedScrollConnection)) {
        MaterialPageBar("Actualizaciones", navigator::back, bar)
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
                            com.rubengb.kalena.ui.components.Spinner(color = scheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                        } else MaterialButton("Buscar", "refresh", filled = false, onClick = manager::checkNow, modifier = Modifier.weight(1f), height = 48.dp)
                    }
                }
            }
            item(key = "historyTitle") { MaterialSettingsHeading("Historial de versiones") }
            val list = history
            if (list == null) item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    com.rubengb.kalena.ui.components.Spinner(color = scheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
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
    val arrow by animateFloatAsState(if (open) 180f else 0f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "versionArrow")
    val blocks = remember(v) { v.blocks() }
    Column(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainer).animateContentSize(com.rubengb.kalena.ui.theme.Expressive.size()),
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
        AnimatedVisibility(open, enter = expandVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + fadeIn(com.rubengb.kalena.ui.theme.Expressive.effects()), exit = shrinkVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects())) {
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

/**
 * «Hay una actualización» when Kalena opens, in style Material (3.1.7, Rubén, 11-nov: «todo lo que
 * no esté en Material pasarlo a Material»): the same as Galaxy's (what is new since the version
 * installed, «No recordar» and «Descargar», the download and the installing) with the pieces of
 * «Actualizaciones»: its title, a card with the versions, each new version in its card (the
 * newest open) and Material's buttons; downloading, Material's ring.
 */
@Composable
fun MaterialUpdatePrompt(manager: com.rubengb.kalena.data.update.UpdateManager) {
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
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { manager.onResumed() }
    val busy = state is UpdateState.Downloading || state is UpdateState.Installing
    var history by remember(update.version) { mutableStateOf<List<ChangelogVersion>?>(null) }
    LaunchedEffect(update.version) {
        val versions = manager.changelog(update)?.versions?.takeIf { it.isNotEmpty() }
        history = (versions ?: listOf(ChangelogVersion(update.version, changes = update.notes.map { com.rubengb.kalena.data.update.ChangelogItem("novedad", it) })))
            .sortedWith { a, b -> UpdateRules.compare(b.version, a.version) }
    }
    val current = manager.currentVersion
    val newer = history.orEmpty().filter { UpdateRules.compare(it.version, current) > 0 }
    val scheme = MaterialTheme.colorScheme
    val tablet = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.activity.compose.BackHandler(enabled = !busy) { manager.later() }
    Box(
        Modifier.fillMaxSize().background(scheme.surface)
            // Nothing behind it reacts to touches.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = centredSide(maxWidth)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = side, end = side - 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state is UpdateState.Installing) "Instalando…" else if (state is UpdateState.Downloading) "Descargando…" else "Nueva versión",
                        style = MaterialTitles.screen(tablet), color = scheme.onSurface, modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    if (!busy) IconButton48("close", "Más tarde", tint = scheme.onSurface, onClick = manager::later)
                }
                if (busy) {
                    MaterialInstallProgress(update, state, onCancel = manager::cancel, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = side))
                    return@Column
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = side, end = side, bottom = 16.dp)) {
                    item(key = "summary") {
                        Row(
                            Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainer).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                                com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 28.dp)
                            }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text("Kalena ${update.version}", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                                val n = newer.size.coerceAtLeast(1)
                                Text(
                                    "Tienes la $current · " + if (n == 1) "1 versión nueva" else "$n versiones nuevas",
                                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item(key = "head") { MaterialSettingsHeading("Novedades") }
                    if (history == null) item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { com.rubengb.kalena.ui.components.Spinner(color = scheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(32.dp)) }
                    } else items(newer.ifEmpty { history.orEmpty().take(1) }, key = { it.version }) { v ->
                        VersionCard(v, latest = v.version == update.version, installed = false, initiallyOpen = v.version == update.version)
                    }
                }
                Column(Modifier.fillMaxWidth().padding(start = side, end = side, top = 8.dp, bottom = 12.dp)) {
                    when (val s = state) {
                        is UpdateState.NeedsPermission -> {
                            Text(
                                "Para instalarla, Android necesita que permitas a Kalena instalar apps. Solo una vez; después vuelve aquí y sigue sola.",
                                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp),
                            )
                            MaterialButton("Permitir en Ajustes", "settings", filled = true, onClick = { context.startActivity(manager.permissionIntent()) }, modifier = Modifier.fillMaxWidth())
                        }
                        else -> {
                            if (s is UpdateState.Failed) Text(s.message, style = MaterialTheme.typography.bodyMedium, color = scheme.error, modifier = Modifier.padding(bottom = 10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MaterialButton("No recordar", null, filled = false, onClick = { manager.skip(update) }, modifier = Modifier.weight(1f))
                                MaterialButton(if (s is UpdateState.Failed) "Reintentar" else "Descargar", "download", filled = true, onClick = { manager.download(update) }, modifier = Modifier.weight(1.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Downloading: Material's ring with the percentage and the MB; installing: the logo and what happens next. */
@Composable
private fun MaterialInstallProgress(update: com.rubengb.kalena.data.update.AppUpdate, state: UpdateState, onCancel: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Kalena ${update.version}", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (state is UpdateState.Downloading) {
                val target = if (state.total > 0) (state.bytes.toFloat() / state.total).coerceIn(0f, 1f) else 0f
                val p by animateFloatAsState(target, tween(250), label = "updateRing")
                Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                    com.rubengb.kalena.ui.components.RingProgress(progress = { p }, modifier = Modifier.fillMaxSize(), color = scheme.primary, trackColor = scheme.surfaceContainerHighest, strokeWidth = 10.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (state.total > 0) "${(target * 100).toInt()} %" else "…", style = MaterialTheme.typography.headlineMedium, color = scheme.onSurface)
                        fun mb(b: Long) = String.format(java.util.Locale("es", "ES"), "%.1f", b / 1_048_576.0)
                        Text(if (state.total > 0) "${mb(state.bytes)} / ${mb(state.total)} MB" else "${mb(state.bytes)} MB", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 72.dp)
                Text("Kalena se cerrará para terminar de actualizarse", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 20.dp))
            }
        }
        if (state is UpdateState.Downloading) MaterialButton("Cancelar", null, filled = false, onClick = onCancel, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}
