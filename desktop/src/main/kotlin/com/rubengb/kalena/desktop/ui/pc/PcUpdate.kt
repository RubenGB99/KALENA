package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.BuildInfo
import com.rubengb.kalena.desktop.UpdateState
import com.rubengb.kalena.desktop.data.UpdateInfo

/*
 * The new versions of Kalena in Material's window (Rubén, 29-dic: «que al abrir Kalena te salga una nueva
 * versión y actualizarla sin tener que estar buscando el .exe»): a card when it opens, with what is new and
 * one button that does everything; put away, a button up by the search keeps it at hand.
 */

private val UpdateState.info: UpdateInfo?
    get() = when (this) {
        is UpdateState.Available -> info
        is UpdateState.Downloading -> info
        is UpdateState.Ready -> info
        is UpdateState.Failed -> info
        else -> null
    }

@Composable
internal fun BoxScope.UpdateOver(app: AppState) {
    val info = app.update.info
    Over(app, info?.takeIf { app.updateCard }) { i -> Dim(0.55f, app::putUpdateAway) { Card(app, i) } }
}

@Composable
private fun BoxScope.Card(app: AppState, info: UpdateInfo) = Column(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 12.dp, top = 54.dp, bottom = 12.dp).sheet(app, 480.dp).padding(24.dp)) {
    val u = app.update
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(15.dp)).background(S.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource("kalena/kalena_logo_white.png"), null, Modifier.size(36.dp), S.onPrimaryContainer)
        }
        Spacer(Modifier.width(16.dp))
        Column {
            T("Kalena ${info.version}", 23, FontWeight.ExtraBold)
            T(listOfNotNull("Tienes la ${BuildInfo.VERSION}", info.size.takeIf { it > 0 }?.let { "${(it + 500_000) / 1_000_000} MB" }).joinToString(" · "), 13, c = S.onSurfaceVariant)
        }
    }
    if (info.notes.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        T("Novedades", 13, FontWeight.Bold, S.primary)
        Column(Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
            info.notes.forEach { n ->
                Row(Modifier.padding(top = 9.dp)) {
                    Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(S.primary)); Spacer(Modifier.width(11.dp))
                    T(n, 14, lines = 4)
                }
            }
        }
    }
    Spacer(Modifier.height(22.dp))
    // The same height whatever it says: nothing in the card moves when it starts.
    Column(Modifier.fillMaxWidth().height(42.dp), Arrangement.Center) {
        when (u) {
            is UpdateState.Downloading -> {
                val f by animateFloatAsState(u.fraction.coerceIn(0f, 1f), tween(if (app.look.reduceMotion) 0 else 220), label = "download")
                Row { T("Descargando", 13, c = S.onSurfaceVariant, m = Modifier.weight(1f)); T("${(u.fraction.coerceIn(0f, 1f) * 100).toInt()} %", 13, FontWeight.Bold) }
                Spacer(Modifier.height(9.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(S.surfaceContainerHighest)) { Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(CircleShape).background(S.primary)) }
            }
            is UpdateState.Ready -> T("Lista. Kalena se cierra, se instala y vuelve a abrirse sola.", 13, c = S.onSurfaceVariant, lines = 2)
            is UpdateState.Failed -> T(u.message, 13, c = S.error, lines = 3)
            else -> T("Kalena la descarga, la instala y vuelve a abrirse sola.", 13, c = S.onSurfaceVariant, lines = 2)
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
        when (u) {
            is UpdateState.Downloading -> { Btn(null, "Cancelar", onClick = app::cancelUpdate); Btn(null, "Seguir usando Kalena", onClick = app::putUpdateAway) }
            else -> {
                Btn(null, "Más tarde", onClick = app::putUpdateAway)
                Btn(null, if (u is UpdateState.Failed) "Reintentar" else if (u is UpdateState.Ready) "Reiniciar ahora" else "Actualizar", main = true, onClick = app::updateNow)
            }
        }
    }
}

/** Up by the search, while there is a newer version: how it goes, and a click opens its card. */
@Composable
internal fun UpdatePill(app: AppState, narrow: Boolean, modifier: Modifier) {
    val u = app.update
    if (u.info == null || app.updateCard) return
    val text = when (u) {
        is UpdateState.Downloading -> "${(u.fraction.coerceIn(0f, 1f) * 100).toInt()} %"
        is UpdateState.Ready -> "Reiniciar"
        else -> "Actualizar"
    }
    val icon = if (u is UpdateState.Ready) Icons.Rounded.RestartAlt else Icons.Rounded.Download
    Box(modifier) {
        Tip(if (u is UpdateState.Ready) "Reiniciar para terminar de actualizar" else "Hay una versión nueva de Kalena", above = false) {
            val source = remember { MutableInteractionSource() }
            val hover by source.collectIsHoveredAsState()
            Row(
                Modifier.height(30.dp).clip(CircleShape).background(S.primaryContainer).background(if (hover) Color.White.copy(alpha = 0.1f) else Color.Transparent)
                    .hoverable(source).tap(text, source = source) { app.updateCard = true }.semantics { contentDescription = "Actualizar Kalena" }.padding(horizontal = if (narrow) 9.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                I(icon, 16, S.onPrimaryContainer)
                if (!narrow) { Spacer(Modifier.width(6.dp)); T(text, 12, FontWeight.Bold, S.onPrimaryContainer) }
            }
        }
    }
}
