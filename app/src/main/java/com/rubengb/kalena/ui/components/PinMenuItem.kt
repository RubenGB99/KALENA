package com.rubengb.kalena.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import kotlinx.coroutines.launch

/**
 * «Fijar arriba» / «Desfijar» in an album's or a playlist's menu (3.3.0: Material's ⋮ had it, Galaxy's
 * now too): it goes to (or leaves) the row at the top of Biblioteca.
 */
@Composable
fun PinMenuItem(pin: LibraryPins.Pin, onDone: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    val pinned = pins.any { it.kind == pin.kind && it.id == pin.id }
    DropdownMenuItem(
        text = { Text(if (pinned) "Desfijar" else "Fijar arriba") },
        leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
        onClick = {
            onDone()
            // The app's scope: the menu (and this item) goes away at once (review of 3.3.0).
            container.appScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                messenger.show(when (container.libraryPins.toggle(pin)) {
                    LibraryPins.Toggle.PINNED -> "${pin.title} fijado arriba"
                    LibraryPins.Toggle.UNPINNED -> "${pin.title} ya no está fijado"
                    LibraryPins.Toggle.FULL -> "Puedes fijar hasta 8. Quita uno para fijar otro"
                })
            }
        },
    )
}
