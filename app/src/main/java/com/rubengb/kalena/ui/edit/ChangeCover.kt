package com.rubengb.kalena.ui.edit

import com.rubengb.kalena.ui.material.popIn
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.repository.PlaylistRepository
import com.rubengb.kalena.ui.components.TextButton
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «Cambiar carátula» (Jorge's note of 20-oct, point 2): a picture from the phone's gallery, a
 * warning that the current cover is lost, and up to Jellyfin; then shown at once everywhere (the
 * lists read again; what plays, its notification, the widget and the watch take it at once).
 * Administrators only: the menus only offer it to them. Returns the function that starts it.
 */
@Composable
fun rememberChangeCover(
    itemId: String,
    song: Boolean,
    /** An artist's photo (Jorge, 10-nov): then always that one, never Apple Music's over it. */
    artist: Boolean = false,
    onDone: () -> Unit = {},
): () -> Unit {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<Uri?>(null) }
    // Animated or not, and how big (21-oct, point 1: an animated one this big is asked about first).
    var info by remember { mutableStateOf<com.rubengb.kalena.data.edit.CoverInfo?>(null) }
    // Looked at (also when it could not be: then it is uploaded as usual, without the question).
    var checked by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        info = null
        checked = false
        picked = uri
        if (uri != null) scope.launch {
            val found = runCatching { withContext(Dispatchers.IO) { com.rubengb.kalena.data.edit.CoverImages.info(context, uri) } }.getOrNull()
            // Only for the picture still shown (a quicker second pick is not overwritten by the first).
            if (picked == uri) {
                info = found
                checked = true
            }
        }
    }

    picked?.let { uri ->
        ChangeCoverDialog(
            uri = uri, artist = artist, big = info?.takeIf { it.big }?.megabytes, checked = checked,
            onDismiss = { picked = null },
            onConfirm = {
                picked = null
                scope.launch {
                    val image = runCatching { withContext(Dispatchers.IO) { com.rubengb.kalena.data.edit.CoverImages.read(context, uri, 1200) } }.getOrNull()
                    val r = if (image == null) Outcome.Failure(AppError.Unknown) else container.songEditor.setCover(itemId, image, song)
                    when (r) {
                        is Outcome.Success -> {
                            if (song) container.saveCustomCovers()
                            if (artist) {
                                com.rubengb.kalena.data.edit.CustomArtistPhotos.ids = com.rubengb.kalena.data.edit.CustomArtistPhotos.ids + itemId
                                container.saveCustomArtistPhotos()
                            }
                            container.library.invalidate()
                            container.player.refreshNowPlaying()
                            messenger.show(if (artist) "Foto cambiada" else "Carátula cambiada")
                            onDone()
                        }
                        is Outcome.Failure -> messenger.show(r.error.message)
                    }
                }
            },
        )
    }
    return { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/**
 * «¿Cambiar la carátula?» once a picture is chosen. Material 3 Expressive (Rubén, 17-dic): the
 * picture chosen is shown, so it is seen before it replaces the one there.
 */
@Composable
internal fun ChangeCoverDialog(uri: Any, artist: Boolean, big: Any?, checked: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val material = com.rubengb.kalena.ui.theme.Sonora.visual.material
    val title = if (artist) "¿Cambiar la foto?" else "¿Cambiar la carátula?"
    val text = if (artist) "La foto actual se perderá. La nueva se guarda en Jellyfin y Kalena la usará siempre en lugar de la de Apple Music." else "La carátula actual se perderá. La nueva se guarda en Jellyfin y se verá en todas tus apps."
    val bigText = big?.let { "La imagen es muy grande ($it MB) y se sube tal cual para que siga animada. ¿Subirla igualmente?" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text(title) },
        text = if (material) {
            {
                androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    coil3.compose.AsyncImage(
                        model = uri, contentDescription = "La imagen elegida",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        // It pops in as the window opens.
                        modifier = androidx.compose.ui.Modifier.popIn(turn = false).size(168.dp)
                            .clip(if (artist) androidx.compose.foundation.shape.CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                    Text(text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, modifier = androidx.compose.ui.Modifier.padding(top = 16.dp))
                    bigText?.let { com.rubengb.kalena.ui.material.MaterialDialogNote(it, androidx.compose.ui.Modifier.padding(top = 12.dp), symbol = "warning", warning = true) }
                }
            }
        } else {
            { Text(text + (bigText?.let { "\n\n$it" } ?: "")) }
        },
        confirmButton = {
            // Not before the picture has been looked at (its size is asked about first).
            if (material) com.rubengb.kalena.ui.material.MaterialDialogButton("Cambiar", onConfirm, enabled = checked)
            else TextButton(enabled = checked, onClick = onConfirm) { Text("Cambiar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
