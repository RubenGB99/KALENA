package com.rubengb.kalena.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text

/*
 * The updater of Kalena on the watch (1.10.0), made for a round screen: one card in Ajustes,
 * a dot on the Ajustes button while there is something new, and while it downloads the progress
 * round the screen's own edge with the percentage big in the middle.
 */

/** The version on offer, if there is one to show (also after a failed download, to try again). */
internal fun updateOffer(state: WatchUpdateState): WatchUpdate? = when (state) {
    is WatchUpdateState.Available -> state.update
    is WatchUpdateState.Failed -> state.update
    else -> null
}

/** «Actualización · Kalena 1.10.0 para el reloj» with one big button (or why it failed and «Reintentar»). */
@Composable
internal fun UpdateCard(update: WatchUpdate, failed: Boolean, onInstall: () -> Unit) {
    Column(
        Modifier.fitRound().clip(RoundedCornerShape(24.dp)).background(WatchColors.Surface).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(24.dp))
        Text("Kalena ${update.version}", style = kalenaStyle(16.sp), color = Color.White, textAlign = TextAlign.Center)
        Text(
            if (failed) (WatchUpdater.state.value as? WatchUpdateState.Failed)?.message.orEmpty()
            else "Nueva versión para el reloj" + if (update.sizeBytes > 0) " · ${Downloads.megabytes(update.sizeBytes)}" else "",
            fontSize = 12.sp, color = if (failed) Color(0xFFFF8A80) else WatchColors.TextSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(WatchColors.Accent)
                .clickable(role = Role.Button, onClick = onInstall),
            contentAlignment = Alignment.Center,
        ) { Text(if (failed) "Reintentar" else "Actualizar", fontSize = 15.sp, color = WatchColors.OnAccent) }
    }
}

/**
 * Downloading: the progress round the screen's edge (the watch's own way), the percentage big
 * in ZunekiKalena, whether it comes through the watch's Wi-Fi or the phone, and «Cancelar».
 * Installing: the ring turning while Android prepares its confirmation.
 */
@Composable
internal fun UpdateProgress(state: WatchUpdateState) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f))
            .clickable(enabled = false) {}
            .semantics { contentDescription = "Actualizando Kalena" },
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            is WatchUpdateState.Downloading -> {
                CircularProgressIndicator(
                    progress = state.fraction,
                    modifier = Modifier.fillMaxSize().padding(2.dp),
                    startAngle = 270f,
                    endAngle = 270f,
                    indicatorColor = WatchColors.Accent,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    strokeWidth = 6.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Kalena ${state.update.version}", fontSize = 13.sp, color = WatchColors.TextSecondary)
                    Text("${(state.fraction * 100).toInt()} %", style = kalenaStyle(34.sp), color = Color.White)
                    Text(if (state.viaWifi) "Descargando por wifi" else "Descargando por el móvil", fontSize = 12.sp, color = WatchColors.TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.clip(CircleShape).background(WatchColors.Surface)
                            .clickable(role = Role.Button) { WatchUpdater.cancel() }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Text("Cancelar", fontSize = 14.sp, color = Color.White) }
                }
            }
            else -> {
                CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize().padding(2.dp),
                    indicatorColor = WatchColors.Accent,
                    trackColor = Color.Transparent,
                    strokeWidth = 6.dp,
                )
                Column(Modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Instalando", style = kalenaStyle(20.sp), color = Color.White)
                    Text(
                        "Confirma en el reloj. Kalena se cerrará: ábrela de nuevo y ya estará la nueva.",
                        fontSize = 12.sp, color = WatchColors.TextSecondary, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
