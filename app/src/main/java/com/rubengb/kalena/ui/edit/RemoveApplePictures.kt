package com.rubengb.kalena.ui.edit

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.StyleTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import kotlinx.coroutines.launch

/**
 * «Quitar imágenes de Apple Music» (3.6.9, Jorge, 26-nov: Justice's page in Jellyfin's own app
 * never loads). Administrators only (the menus only offer it to them): asks first, then removes
 * the artist's photo (not one changed by hand), wide picture and logo from Jellyfin and marks the
 * artist so Kalena never puts nor shows Apple's again. Returns the function that starts it.
 */
@Composable
fun rememberRemoveApplePictures(artistId: String, name: String, onDone: () -> Unit = {}): () -> Unit {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    if (asking) {
        RemoveApplePicturesDialog(name, onDismiss = { asking = false }) {
            asking = false
            scope.launch {
                container.noApplePictures.add(artistId)
                val ok = container.artistPhotos.removeApplePictures(artistId)
                messenger.show(if (ok) "Imágenes quitadas de $name" else "No se han podido quitar todas: Jellyfin no respondió")
                onDone()
            }
        }
    }
    return { asking = true }
}

/** The question. Material 3 Expressive (Rubén, 17-dic): a red picture, what stays in a card and a red «Quitar». */
@Composable
internal fun RemoveApplePicturesDialog(name: String, onDismiss: () -> Unit, onRemove: () -> Unit) {
    val material = com.rubengb.kalena.ui.theme.Sonora.visual.material
    val main = "Se quitan de Jellyfin la foto, las fotos anchas y el logo de $name, también si no los puso Kalena, " +
        "y Kalena no volverá a poner ni a enseñar los de Apple Music para este artista."
    val stays = "Una foto que cambiaste a mano se queda, y su foto ancha también."
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("delete", danger = true) } } else null,
        title = { Text("Quitar imágenes de Apple Music", textAlign = if (material) androidx.compose.ui.text.style.TextAlign.Center else null) },
        text = {
            if (material) {
                androidx.compose.foundation.layout.Column {
                    Text(main, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    com.rubengb.kalena.ui.material.MaterialDialogNote(stays, androidx.compose.ui.Modifier.padding(top = 12.dp))
                }
            } else Text("$main $stays")
        },
        confirmButton = {
            if (material) com.rubengb.kalena.ui.material.MaterialDialogButton("Quitar", onRemove, danger = true)
            else TextButton(onClick = onRemove) { Text("Quitar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
