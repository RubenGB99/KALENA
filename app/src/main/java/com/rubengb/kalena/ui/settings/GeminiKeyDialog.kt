package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/**
 * The free Gemini key for «Traducir letras» (Rubén, 16-oct): pasted once, kept encrypted on this
 * device only. The saved key is never shown again (only whether there is one).
 */
@Composable
fun GeminiKeyDialog(configured: Boolean, onSave: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clave de Gemini") },
        text = {
            Column {
                Text(
                    "Para traducir las letras al español. Es gratis y no pide tarjeta: entra en aistudio.google.com con tu cuenta de Google, " +
                        "pulsa «Get API key» → «Create API key» y pega aquí la clave. Se guarda cifrada solo en este dispositivo. " +
                        "Las traducciones gratis se renuevan cada día, y cada canción se traduce una sola vez (se guarda en tu cuenta de Jellyfin).",
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it.trim() },
                    label = { Text(if (configured) "Nueva clave (hay una guardada)" else "Clave de Gemini") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key) }, enabled = key.length >= 20) { Text("Guardar") } },
        dismissButton = {
            if (configured) TextButton(onClick = onRemove) { Text("Quitar la clave") }
            else TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
