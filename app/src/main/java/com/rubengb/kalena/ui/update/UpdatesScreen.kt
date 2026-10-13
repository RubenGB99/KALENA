package com.rubengb.kalena.ui.update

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
 * Perfil → «Actualizaciones»: the installed version, its state and «Buscar actualizaciones» at
 * the top, and under them the history of every version (newest first, the newest open and the
 * rest folded), read from the copy that comes inside the app so it works without connection.
 * GitHub is only asked when looking for a new version.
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

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Timeline(
                history,
                current,
                latest = history?.firstOrNull()?.version.orEmpty(),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = contentPadding.calculateBottomPadding()),
                top = {
                    Column(Modifier.padding(top = 64.dp, bottom = 20.dp)) {
                        Text(
                            "Actualizaciones",
                            style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineMedium, "Actualizaciones"),
                            color = Sonora.colors.textPrimary,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(Modifier.height(16.dp))
                        StatusCard(current, state, latest, onCheck = manager::checkNow, onOpen = manager::present)
                        Spacer(Modifier.height(24.dp))
                        Text("Historial de versiones", style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary)
                    }
                },
            )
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
private fun StatusCard(current: String, state: UpdateState, latest: AppUpdate?, onCheck: () -> Unit, onOpen: (AppUpdate) -> Unit) {
    val colors = Sonora.colors
    val newer = latest?.takeIf { UpdateRules.compare(it.version, current) > 0 }
    Column(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(16.dp)) {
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onCheck,
                enabled = state !is UpdateState.Checking,
                shape = KalenaShapes.pill,
                border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Buscar actualizaciones", color = colors.textPrimary)
            }
            if (newer != null) {
                OutlinedButton(
                    onClick = { onOpen(newer) },
                    shape = KalenaShapes.pill,
                    border = BorderStroke(1.dp, colors.accent),
                ) {
                    Text("Ver la versión ${newer.version}", color = colors.accent)
                }
            }
        }
    }
}
