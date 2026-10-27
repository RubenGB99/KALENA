package com.rubengb.kalena.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.settings.Pin
import com.rubengb.kalena.data.settings.Pins
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * «Fijar en Biblioteca» / «Dejar de fijar» for an album, playlist or artist menu. Only in Inmersivo,
 * the one style whose Biblioteca shows pins (Galaxy's stays as it was).
 */
@Composable
fun PinMenuItem(pin: Pin, onDone: () -> Unit) {
    if (Sonora.visual.galaxy) return
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val pins by container.pins.pins.collectAsStateWithLifecycle(initialValue = emptyList())
    val pinned = Pins.has(pins, pin.kind, pin.id)
    DropdownMenuItem(
        text = { Text(if (pinned) "Dejar de fijar" else "Fijar en Biblioteca") },
        leadingIcon = { Icon(if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, null) },
        onClick = {
            onDone()
            scope.launch {
                container.pins.toggle(pin)
                messenger.show(if (pinned) "Ya no está fijado en Biblioteca" else "Fijado en Biblioteca")
            }
        },
    )
}

/** On its page, a pinned item takes its current name and picture (renamed or given a new cover in Jellyfin). */
@Composable
fun KeepPinFresh(pin: Pin) {
    val container = LocalAppContainer.current
    LaunchedEffect(pin) { container.pins.refresh(pin) }
}

/** «Fijar» / «Fijado» among a menu panel's quick actions (the same as [PinMenuItem]). */
@Composable
fun rememberPinQuick(pin: Pin, onDone: () -> Unit): MenuQuick {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val pins by container.pins.pins.collectAsStateWithLifecycle(initialValue = emptyList())
    val pinned = Pins.has(pins, pin.kind, pin.id)
    return MenuQuick(
        if (pinned) "Fijado" else "Fijar",
        if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
        rowLabel = if (pinned) "Dejar de fijar" else "Fijar en Biblioteca",
    ) {
        onDone()
        scope.launch {
            container.pins.toggle(pin)
            messenger.show(if (pinned) "Ya no está fijado en Biblioteca" else "Fijado en Biblioteca")
        }
    }
}
