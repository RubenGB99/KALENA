package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.ui.components.pressScale

@Composable
fun SettingsGroup(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Rounded group with a soft sentence-case caption above it.
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = Sonora.colors.textSecondary,
            fontWeight = Sonora.lightFor(title),
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        Column(Modifier.fillMaxWidth().glass(KalenaShapes.container)) { content() }
    }
}

@Composable
fun SettingSwitch(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Sonora.colors.textPrimary else Sonora.colors.textTertiary)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, fontWeight = Sonora.lightFor(it)) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = Sonora.colors.accent),
        )
    }
}

@Composable
fun SettingClick(title: String, value: String?, onClick: () -> Unit, subtitle: String? = null, enabled: Boolean = true) {
    // Title and description use the whole width; the chosen value goes under them in Kalena's
    // colour, as in Android's settings (Jorge, 12 October: a long value on the right squeezed the
    // title into a column one letter wide).
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Sonora.colors.textPrimary else Sonora.colors.textTertiary)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, fontWeight = Sonora.lightFor(it)) }
        value?.let {
            Spacer(Modifier.height(2.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = if (enabled) Sonora.colors.accent else Sonora.colors.textTertiary)
        }
    }
}

@Composable
fun SettingSlider(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, fontWeight = Sonora.lightFor(valueLabel))
        }
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, fontWeight = Sonora.lightFor(it)) }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(thumbColor = Sonora.colors.accent, activeTrackColor = Sonora.colors.accent),
        )
    }
}

@Composable
fun SettingNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Sonora.colors.textTertiary,
        fontWeight = Sonora.lightFor(text),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    description: (T) -> String? = { null },
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    /** Optional visual sample of each option, shown under its texts. */
    preview: (@Composable (T) -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == selected, role = Role.RadioButton) {
                                onSelect(option)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Sonora.colors.accent))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(label(option), style = MaterialTheme.typography.bodyLarge)
                            description(option)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, fontWeight = Sonora.lightFor(it)) }
                            preview?.invoke(option)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

/**
 * Header of Settings and its inner screens: a clearly visible round back button (same glass
 * style as the album/artist pages) and the title.
 */
@Composable
fun SettingsTopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsBackButton(onBack)
        Spacer(Modifier.width(12.dp))
        Text(title, style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineMedium, title), color = Sonora.colors.textPrimary)
    }
}

/** The round glass back arrow of Settings (also used by Profile). */
@Composable
fun SettingsBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val backSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.IconButton(
        onClick = onBack,
        modifier = modifier
            .pressScale(backSource, pressedScale = 0.92f)
            .glass(androidx.compose.foundation.shape.CircleShape, strength = 0.9f),
        interactionSource = backSource,
    ) {
        com.rubengb.kalena.ui.components.BackArrowIcon(backSource, tint = Sonora.colors.textPrimary)
    }
}
