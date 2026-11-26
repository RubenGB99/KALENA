package com.rubengb.kalena.ui.edit

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Quitar imágenes de Apple Music") },
            text = {
                Text(
                    "Se quitan de Jellyfin la foto, las fotos anchas y el logo de $name, también si no los puso Kalena, " +
                        "y Kalena no volverá a poner ni a enseñar los de Apple Music para este artista. " +
                        "Una foto que cambiaste a mano se queda, y su foto ancha también.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    scope.launch {
                        container.noApplePictures.add(artistId)
                        val ok = container.artistPhotos.removeApplePictures(artistId)
                        messenger.show(if (ok) "Imágenes quitadas de $name" else "No se han podido quitar todas: Jellyfin no respondió")
                        onDone()
                    }
                }) { Text("Quitar") }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancelar") } },
        )
    }
    return { asking = true }
}
