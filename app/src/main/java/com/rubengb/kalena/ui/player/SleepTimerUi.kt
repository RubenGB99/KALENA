package com.rubengb.kalena.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.player.SleepTimer
import com.rubengb.kalena.ui.components.ExtraSongAction
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/**
 * «Temporizador de apagado» in the player's menu (2.18.0): on phone and tablet, not in the car.
 * Its label says how long is left when it is set.
 */
@Composable
fun sleepTimerActions(onOpen: () -> Unit): List<ExtraSongAction> {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val largeScreen = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    if (settings.effectiveScreenMode(largeScreen) == ScreenMode.CAR) return emptyList()
    val timer by container.sleepTimer.state.collectAsStateWithLifecycle()
    return listOf(ExtraSongAction(sleepTimerLabel(timer), Icons.Rounded.Timer, action = onOpen))
}

internal fun sleepTimerLabel(timer: SleepTimer.State?): String = when {
    timer == null -> "Temporizador de apagado"
    timer.endOfSong -> "Temporizador: al acabar la canción"
    else -> "Temporizador: ${timer.minutesLeft()} min"
}

/** The choices: some minutes, the end of the song, or off when one is set. */
@Composable
fun SleepTimerDialog(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val timer by container.sleepTimer.state.collectAsStateWithLifecycle()
    val sleepTimer = container.sleepTimer
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialSleepTimer(timer != null, onPick = { minutes ->
            when (minutes) {
                null -> sleepTimer.cancel()
                -1 -> sleepTimer.startEndOfSong()
                else -> sleepTimer.start(minutes)
            }
        }, onDismiss = onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Temporizador de apagado") },
        text = {
            Column {
                SleepTimer.MINUTES.forEach { minutes ->
                    Choice("$minutes minutos") { sleepTimer.start(minutes); onDismiss() }
                }
                Choice("Al acabar la canción") { sleepTimer.startEndOfSong(); onDismiss() }
                if (timer != null) {
                    Choice("Apagar el temporizador", danger = true) { sleepTimer.cancel(); onDismiss() }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

@Composable
private fun Choice(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        color = if (danger) Sonora.colors.danger else Sonora.colors.textPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
    )
}
