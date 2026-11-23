package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.ConnectDevice

/**
 * «Reproducir en» (Kalena Connect, Jorge 12-nov): this computer, ticked, and the user's other
 * devices, read when the menu opens. Choosing one sends the music there at the same second and
 * controls it from here; «Este equipo» brings it back. [close] closes the menu.
 */
@Composable
fun ConnectItems(app: AppState, accent: androidx.compose.ui.graphics.Color, close: () -> Unit) {
    val devices by produceState<List<ConnectDevice>?>(null) {
        value = runCatching { app.connect.devices() }.getOrDefault(emptyList())
    }
    Text("Reproducir en", style = Fluent.style(12, color = Fluent.textSecondary), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
    val controlled = app.connect.controlled
    DropdownMenuItem(
        text = {
            Column {
                Text("Este equipo", style = Fluent.style(14))
                if (controlled != null) Text(if (controlled.nowPlayingId != null) "Traer la música aquí" else "Dejar de controlar «${controlled.name}»",
                    style = Fluent.style(12, color = Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        leadingIcon = { Icon(Icons.Rounded.DesktopWindows, null, tint = Fluent.text) },
        trailingIcon = if (controlled == null) ({ Icon(Icons.Rounded.Check, null, tint = accent) }) else null,
        onClick = { close(); if (controlled != null) app.connect.bringHere() },
    )
    // Windows 1.9.0: stop showing the other device's music without moving it (not followed again
    // on its own until it plays something else).
    if (controlled != null) DropdownMenuItem(
        text = { Text("Desconectar de «${controlled.name}»", style = Fluent.style(14), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Close, null, tint = Fluent.text) },
        onClick = { close(); app.connect.disconnect() },
    )
    when (val list = devices) {
        null -> DropdownMenuItem(
            text = { Text("Buscando dispositivos…", style = Fluent.style(14, color = Fluent.textSecondary)) },
            leadingIcon = { CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) },
            onClick = {}, enabled = false,
        )
        else -> if (list.isEmpty()) DropdownMenuItem(
            text = { Text("No hay otros dispositivos con Kalena abierto", style = Fluent.style(14, color = Fluent.textSecondary)) },
            onClick = {}, enabled = false,
        ) else list.forEach { d ->
            val chosen = controlled?.sessionId == d.sessionId
            val carries = !chosen && (controlled?.nowPlayingId != null || (controlled == null && app.connect.sends()))
            val what = listOfNotNull(d.nowPlayingTitle, d.nowPlayingArtist).joinToString(" · ")
            DropdownMenuItem(
                text = {
                    Column {
                        Text(d.name, style = Fluent.style(14), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                chosen -> "Controlando desde aquí"
                                carries -> "Llevar la música allí"
                                d.playing -> "Sonando: $what"
                                d.nowPlayingId != null -> "En pausa: $what"
                                else -> "Controlar desde aquí"
                            },
                            style = Fluent.style(12, color = Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                leadingIcon = {
                    val icon = when {
                        d.name.contains("tab", ignoreCase = true) -> Icons.Rounded.TabletAndroid
                        d.client == "Kalena" -> Icons.Rounded.Smartphone
                        else -> Icons.Rounded.Devices
                    }
                    Icon(icon, null, tint = Fluent.text)
                },
                trailingIcon = when {
                    chosen -> ({ Icon(Icons.Rounded.Check, null, tint = accent) })
                    d.playing -> ({ Icon(Icons.Rounded.GraphicEq, "Sonando", tint = accent) })
                    else -> null
                },
                onClick = { close(); app.connect.choose(d) },
            )
        }
    }
}
