package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/*
 * The small windows of Material in 3.8.0 (Rubén, 17-dic: «feas y sosas… más bonita visualmente y
 * más intuitivas»), as Material 3 Expressive's: a shaped picture over the title, the fields as soft
 * blocks without a line round them, the notes in cards and the main action as a filled button
 * (red when it removes something). Galaxy keeps its own.
 */

/** The window's picture: its symbol in a cookie of the theme's colour (AlertDialog's icon slot). */
@Composable
fun MaterialDialogIcon(symbol: String, danger: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(56.dp).clip(CookieShape).background(if (danger) scheme.errorContainer else scheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) { MSym(symbol, tint = if (danger) scheme.onErrorContainer else scheme.onSecondaryContainer) }
}

/** A text field as a soft block: no line round it, rounded corners, its label inside. */
@Composable
fun MaterialDialogField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supporting: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val scheme = MaterialTheme.colorScheme
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceContainerHighest, unfocusedContainerColor = scheme.surfaceContainerHighest,
            errorContainerColor = scheme.surfaceContainerHighest, disabledContainerColor = scheme.surfaceContainerHighest,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** A note in a card with its symbol («info» by default), instead of a loose grey paragraph. */
@Composable
fun MaterialDialogNote(text: String, modifier: Modifier = Modifier, symbol: String = "info", warning: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val bg = if (warning) scheme.tertiaryContainer else scheme.surfaceContainerHighest
    val fg = if (warning) scheme.onTertiaryContainer else scheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MSym(symbol, tint = fg, size = 20.dp)
        Spacer(Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = fg)
    }
}

/** The main action, filled; red when it removes something. */
@Composable
fun MaterialDialogButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = if (danger) ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError) else ButtonDefaults.buttonColors(),
    ) { Text(text) }
}
