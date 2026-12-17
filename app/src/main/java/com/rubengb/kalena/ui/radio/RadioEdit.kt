package com.rubengb.kalena.ui.radio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.ui.components.TextButton
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Ajustes → Radio → Editar (Jorge's review of 2.46.0, point 1): the station's name and logo.
 * The logo is a picture from the gallery, cut to a square in the middle and kept in Kalena's
 * files, so it shows in the notification, the lock screen, the watch and Android Auto even if
 * the photo is deleted. «Logo original» and an empty name bring back its own.
 */
@Composable
fun EditStationDialog(station: RadioStation, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(station.customName ?: station.name) }
    /** A new picture already cut and kept (not yet saved to the station), or null. */
    var picked by remember { mutableStateOf<File?>(null) }
    var resetLogo by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        working = true
        scope.launch {
            val file = withContext(Dispatchers.IO) { squareLogo(context, uri, container.radio.logosDir, station.uuid) }
            working = false
            if (file == null) messenger.show("No se ha podido leer esa imagen") else {
                picked?.delete()
                picked = file
                resetLogo = false
            }
        }
    }
    val preview = when {
        picked != null -> station.copy(customLogo = picked!!.absolutePath)
        resetLogo -> station.copy(customLogo = null)
        else -> station
    }
    AlertDialog(
        onDismissRequest = { picked?.delete(); onDismiss() },
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Editar emisora") },
        text = if (Sonora.visual.material) {
            {
                MaterialEditStationBody(
                    preview = preview, name = name, onName = { name = it }, originalName = station.name, working = working,
                    canReset = station.customLogo != null || picked != null,
                    onPick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onReset = { picked?.delete(); picked = null; resetLogo = true },
                )
            }
        } else { {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StationLogo(preview, Modifier.size(72.dp))
                    Spacer(Modifier.width(16.dp))
                    Column {
                        TextButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !working) {
                            Text("Cambiar logo")
                        }
                        if (station.customLogo != null || picked != null) {
                            TextButton(onClick = { picked?.delete(); picked = null; resetLogo = true }, enabled = !working) { Text("Logo original") }
                        }
                    }
                    if (working) com.rubengb.kalena.ui.components.Spinner(Modifier.size(20.dp), color = Sonora.colors.accent, strokeWidth = 2.dp)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nombre") },
                    supportingText = { Text("Vacío: «${station.name}»") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Solo en este dispositivo. En la búsqueda sigue saliendo con su nombre original.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        } },
        confirmButton = {
            val save = {
                container.radio.edit(station.uuid, name, logo = picked, resetLogo = resetLogo)
                messenger.show("Emisora guardada")
                onDismiss()
            }
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogButton("Guardar", save, enabled = !working)
            else TextButton(enabled = !working, onClick = save) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = { picked?.delete(); onDismiss() }) { Text("Cancelar") } },
    )
}

/**
 * Ajustes → Radio → Añadir con dirección (point 13): a name and the address of the live. The
 * address is tried first (does it answer with sound?), so a wrong one is said now, not when it is
 * played. Nothing of Jellyfin's goes to it.
 */
@Composable
fun AddByAddressDialog(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var trying by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val web = address.trim().let { it.startsWith("https://") || it.startsWith("http://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("radio") } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Añadir con dirección") },
        text = if (Sonora.visual.material) {
            { MaterialAddStationBody(name, { name = it }, address, { address = it; problem = null }, problem, trying) }
        } else { {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it; problem = null },
                    singleLine = true,
                    label = { Text("Dirección del directo") },
                    placeholder = { Text("https://…") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = problem != null,
                    supportingText = { Text(problem ?: "La que usa su web o su app para sonar.") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (trying) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.rubengb.kalena.ui.components.Spinner(Modifier.size(18.dp), color = Sonora.colors.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Probando la emisora…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } },
        confirmButton = {
            val add: () -> Unit = {
                trying = true
                scope.launch {
                    val sounds = withContext(Dispatchers.IO) { Radio.soundsLikeRadio(container.bareClient, address) }
                    trying = false
                    if (!sounds) {
                        problem = "No suena: comprueba la dirección. Una página web normal no sirve."
                        return@launch
                    }
                    val added = container.radio.addByAddress(name, address)
                    if (added == null) problem = "Esa dirección no vale." else {
                        messenger.show("«${added.shownName}» añadida a Radio")
                        onDismiss()
                    }
                }
            }
            val ok = !trying && name.isNotBlank() && web
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogButton("Probar y añadir", add, enabled = ok)
            else TextButton(enabled = ok, onClick = add) { Text("Probar y añadir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/**
 * Material 3 Expressive (Rubén, 17-dic): the logo big with a round button to change it at its
 * corner, the name as a soft block, the note in a card.
 */
@Composable
internal fun MaterialEditStationBody(
    preview: RadioStation, name: String, onName: (String) -> Unit, originalName: String, working: Boolean,
    canReset: Boolean, onPick: () -> Unit, onReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.size(132.dp)) {
            // A new logo fades and grows in over the old one.
            androidx.compose.animation.Crossfade(preview.customLogo, Modifier.align(Alignment.Center), animationSpec = com.rubengb.kalena.ui.theme.Expressive.effects(), label = "logo") { _ ->
                StationLogo(preview, Modifier.size(120.dp))
            }
            androidx.compose.material3.FilledIconButton(
                onClick = onPick, enabled = !working, shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                modifier = Modifier.align(Alignment.BottomEnd).size(48.dp),
            ) {
                if (working) com.rubengb.kalena.ui.components.Spinner(Modifier.size(20.dp), color = scheme.onPrimary, strokeWidth = 2.dp)
                else com.rubengb.kalena.ui.material.MSym("edit", tint = scheme.onPrimary)
            }
        }
        com.rubengb.kalena.ui.material.GrowIn(canReset) {
            androidx.compose.material3.FilledTonalButton(onClick = onReset, enabled = !working, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                com.rubengb.kalena.ui.material.MSym("restart_alt", tint = androidx.compose.material3.LocalContentColor.current, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text("Logo original")
            }
        }
        com.rubengb.kalena.ui.material.MaterialDialogField(name, onName, label = "Nombre", supporting = "Vacío: «$originalName»")
        com.rubengb.kalena.ui.material.MaterialDialogNote("Solo en este dispositivo. En la búsqueda sigue saliendo con su nombre original.")
    }
}

/** Material 3 Expressive (Rubén, 17-dic): the two fields as soft blocks; trying it, a wavy bar. */
@Composable
internal fun MaterialAddStationBody(name: String, onName: (String) -> Unit, address: String, onAddress: (String) -> Unit, problem: String?, trying: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.rubengb.kalena.ui.material.MaterialDialogField(name, onName, label = "Nombre")
        com.rubengb.kalena.ui.material.MaterialDialogField(
            address, onAddress, label = "Dirección del directo", placeholder = "https://…",
            supporting = problem ?: "La que usa su web o su app para sonar.", isError = problem != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        com.rubengb.kalena.ui.material.GrowIn(trying) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Probando la emisora…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                com.rubengb.kalena.ui.components.LineProgress(null, Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * The picture at [uri] cut to a square in the middle, at most 512 px, kept as PNG in [dir] (a new
 * name each time, so the watch and the notification see it is another logo). Null if unreadable.
 */
private fun squareLogo(context: android.content.Context, uri: Uri, dir: File, uuid: String): File? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
    val source = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: throw java.io.IOException("unreadable")
    val side = minOf(source.width, source.height)
    val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
    val out = if (side > 512) Bitmap.createScaledBitmap(square, 512, 512, true) else square
    val file = File(dir.apply { mkdirs() }, "${uuid.filter { it.isLetterOrDigit() || it == '-' }}_${System.currentTimeMillis()}.png")
    file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    file
} catch (_: Exception) {
    null
}
