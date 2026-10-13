package com.rubengb.kalena.ui.update

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import com.rubengb.kalena.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.rubengb.kalena.ui.components.OutlinedButton
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.update.AppUpdate
import com.rubengb.kalena.data.update.UpdateManager
import com.rubengb.kalena.data.update.UpdateState
import com.rubengb.kalena.ui.components.pressScale
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import java.util.Locale

/**
 * "Actualización disponible": current and new version, what is new, and the download with its
 * progress. Installing always goes through Android's own confirmation.
 */
@Composable
fun UpdateDialog(manager: UpdateManager) {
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
    val context = LocalContext.current
    // Back from Android's "install unknown apps" screen: carry on if it was allowed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { manager.onResumed() }
    val busy = state is UpdateState.Downloading || state is UpdateState.Installing
    Dialog(
        onDismissRequest = { if (!busy) manager.later() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = !busy),
    ) {
        val colors = Sonora.colors
        Column(
            Modifier
                .padding(20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(KalenaShapes.container)
                .background(colors.backgroundElevated)
                .padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(KalenaShapes.tile)
                        .background(colors.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Actualización disponible", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                    Text("Hay una nueva versión de Kalena", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, fontWeight = Sonora.lightWeight)
                }
            }
            Spacer(Modifier.height(20.dp))
            VersionRow(manager.currentVersion, update.version)
            Spacer(Modifier.height(20.dp))
            AnimatedContent(
                targetState = state::class,
                transitionSpec = { fadeIn(KalenaMotion.enter()) togetherWith fadeOut(KalenaMotion.exit()) },
                label = "updateBody",
            ) { _ ->
                when (val s = state) {
                    is UpdateState.Downloading -> DownloadProgress(s.bytes, s.total, onCancel = manager::cancel)
                    is UpdateState.Installing -> Working("Abriendo el instalador de Android…")
                    is UpdateState.NeedsPermission -> Column {
                        Notice(
                            "Para instalar la actualización, Android necesita que permitas a Kalena instalar apps. " +
                                "Solo hay que hacerlo una vez; después vuelve aquí y la instalación sigue sola.",
                        )
                        Spacer(Modifier.height(16.dp))
                        PrimaryButton("Permitir en Ajustes") { context.startActivity(manager.permissionIntent()) }
                        Spacer(Modifier.height(8.dp))
                        SecondaryRow(onSkip = { manager.skip(update) }, onLater = manager::later)
                    }
                    else -> Column {
                        Notes(update)
                        if (s is UpdateState.Failed) {
                            Spacer(Modifier.height(12.dp))
                            Text(s.message, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
                        }
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(if (s is UpdateState.Failed) "Reintentar" else "Descargar e instalar", Icons.Rounded.Download) {
                            manager.download(update)
                        }
                        Spacer(Modifier.height(8.dp))
                        SecondaryRow(onSkip = { manager.skip(update) }, onLater = manager::later)
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionRow(current: String, next: String) {
    val colors = Sonora.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.tile)
            .background(colors.background.copy(alpha = 0.6f))
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Versión actual $current, nueva versión $next" },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom,
    ) {
        VersionChip("Actual", "v$current", highlighted = false)
        Icon(
            Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
        VersionChip("Nueva", "v$next", highlighted = true)
    }
}

@Composable
private fun VersionChip(label: String, version: String, highlighted: Boolean) {
    val colors = Sonora.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.textSecondary, fontWeight = Sonora.lightFor(label))
        Spacer(Modifier.height(6.dp))
        Text(
            version,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium),
            color = if (highlighted) colors.accent else colors.textPrimary,
            modifier = Modifier
                .clip(KalenaShapes.pill)
                .background(if (highlighted) colors.accent.copy(alpha = 0.16f) else colors.textPrimary.copy(alpha = 0.06f))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun Notes(update: AppUpdate) {
    val colors = Sonora.colors
    Text("Novedades", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
    Spacer(Modifier.height(10.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
            .clip(KalenaShapes.tile)
            .background(colors.background.copy(alpha = 0.6f))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        if (update.notes.isEmpty()) {
            Text("Mejoras y correcciones.", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, fontWeight = Sonora.lightWeight)
        } else {
            update.notes.forEach { line ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = colors.accent)
                    Spacer(Modifier.width(8.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
internal fun DownloadProgress(bytes: Long, total: Long, onCancel: () -> Unit) {
    val colors = Sonora.colors
    val fraction = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(KalenaShapes.tile)
                .background(colors.background.copy(alpha = 0.6f))
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text("Descargando…", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
            }
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { fraction },
                color = colors.accent,
                trackColor = colors.textPrimary.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(KalenaShapes.pill),
            )
            Spacer(Modifier.height(10.dp))
            Row {
                Text(
                    if (total > 0) "${mb(bytes)} / ${mb(total)} MB" else "${mb(bytes)} MB",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    fontWeight = Sonora.lightWeight,
                    modifier = Modifier.weight(1f),
                )
                if (total > 0) Text("${(fraction * 100).toInt()} %", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = KalenaShapes.pill,
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
        ) {
            Text("Cancelar", color = colors.textPrimary)
        }
    }
}

@Composable
internal fun Working(text: String) {
    val colors = Sonora.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.tile)
            .background(colors.background.copy(alpha = 0.6f))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
    }
}

@Composable
internal fun Notice(text: String) {
    val colors = Sonora.colors
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.tile)
            .background(colors.background.copy(alpha = 0.6f))
            .padding(16.dp),
    )
}

@Composable
internal fun PrimaryButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val colors = Sonora.colors
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(54.dp).pressScale(source, pressedScale = 0.97f),
        shape = KalenaShapes.pill,
        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
        interactionSource = source,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun SecondaryRow(onSkip: () -> Unit, onLater: () -> Unit) {
    val colors = Sonora.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onSkip, modifier = Modifier.weight(1f).height(52.dp), shape = KalenaShapes.pill) {
            Text("No recordar", color = colors.textSecondary, fontWeight = Sonora.lightWeight, textAlign = TextAlign.Center)
        }
        OutlinedButton(
            onClick = onLater,
            modifier = Modifier.weight(1f).height(52.dp),
            shape = KalenaShapes.pill,
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
        ) {
            Text("Más tarde", color = colors.textPrimary)
        }
    }
}

private fun mb(bytes: Long): String = String.format(Locale("es", "ES"), "%.1f", bytes / 1_048_576.0)
