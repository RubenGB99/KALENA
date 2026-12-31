package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.ui.components.pressScale

@Composable
fun SettingsGroup(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (Sonora.visual.galaxyNew) {
        // The watch's (Jorge, 31-dic): a small grey heading and the options on a dark card.
        Column(modifier.fillMaxWidth().padding(top = 6.dp)) {
            if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary, modifier = Modifier.padding(start = 26.dp, top = 8.dp, bottom = 2.dp))
            Column(Modifier.fillMaxWidth().galaxySettingsCard()) { content() }
        }
        return
    }
    if (Sonora.visual.material) {
        // The mix Rubén chose (27-dic): a heading and lines, no box (MaterialSettingLines).
        com.rubengb.kalena.ui.material.MaterialSettingsSection(title, modifier, content)
        return
    }
    // Rounded group with a soft sentence-case caption above it.
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = Sonora.colors.textSecondary,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        Column(Modifier.fillMaxWidth().glass(KalenaShapes.container)) { content() }
    }
}

/** The hairline between two options: Material's lines have none (Rubén, 27-dic). */
@Composable
internal fun SettingDivider() {
    if (Sonora.visual.galaxyNew) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.09f))
    else if (!Sonora.visual.material) androidx.compose.material3.HorizontalDivider(color = Sonora.colors.divider)
}

/** Several switches one after another: tiles in Material ([across] in a row on a wide page), the usual rows in the others. */
@Composable
internal fun SettingTiles(across: Int = 2, content: @Composable () -> Unit) {
    if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialSettingTiles(across, content) else content()
}

/** Every option goes through [SettingFocusTarget]: the search of «Ajustes» can lead to it (3.6.20). */
@Composable
fun SettingSwitch(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, /** Its name on a tile, when the whole one is long for it. */ tileTitle: String = title) {
    if (com.rubengb.kalena.ui.material.LocalSettingTiles.current) {
        androidx.compose.foundation.layout.Box(if (subtitle != null) Modifier.layoutId(com.rubengb.kalena.ui.material.WIDE_TILE) else Modifier) {
            SettingFocusTarget(title, corner = if (checked) 24.dp else 16.dp) { com.rubengb.kalena.ui.material.MaterialSwitchTile(tileTitle, settingSymbols[title], subtitle, checked, enabled, onChange) }
        }
        return
    }
    SettingFocusTarget(title) { SettingSwitchRow(title, subtitle, checked, onChange, enabled) }
}

@Composable
private fun SettingSwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean) {
    if (Sonora.visual.material) { com.rubengb.kalena.ui.material.MaterialSwitchLine(title, settingSymbols[title], subtitle, checked, enabled, onChange); return }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Sonora.colors.textPrimary else Sonora.colors.textTertiary)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary) }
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
fun SettingClick(
    title: String,
    value: String?,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    /** Material: what [subtitle] says is told inside, where it is chosen, not in the list. */
    toldInside: Boolean = false,
    /** Material: its symbol, when the name is not one of [settingSymbols]. */
    symbol: String? = settingSymbols[title],
    /** Material: false for what only tells something (no arrow, nothing to touch). */
    opens: Boolean = true,
    /** Material: false for what is done there and then, with nothing to open. */
    arrow: Boolean = opens,
) {
    SettingFocusTarget(title) {
        if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialClickLine(title, symbol, value, subtitle.takeIf { !toldInside }, enabled, opens, arrow, onClick)
        else SettingClickRow(title, value, onClick, subtitle, enabled)
    }
}

@Composable
private fun SettingClickRow(title: String, value: String?, onClick: () -> Unit, subtitle: String?, enabled: Boolean) {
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
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary) }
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
    SettingFocusTarget(title) { SettingSliderRow(title, valueLabel, value, range, steps, onChange, subtitle, enabled) }
}

@Composable
private fun SettingSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    subtitle: String?,
    enabled: Boolean,
) {
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialSliderLine(title, settingSymbols[title], valueLabel, value, range, steps, onChange, subtitle, enabled)
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary)
        }
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary) }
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
    if (Sonora.visual.material) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
        return
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Sonora.colors.textTertiary,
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
    /** Material: what the list no longer explains ([SettingClick]'s toldInside), over the choices. */
    note: String? = null,
) {
    if (Sonora.visual.material) {
        // The prototype's dialog with its choices as radio rows.
        com.rubengb.kalena.ui.material.MaterialDialog(
            icon = null, title = title, text = note, confirm = "Cerrar", onConfirm = {}, onDismiss = onDismiss, dismiss = null,
            body = {
                Column(Modifier.padding(top = 8.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    options.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .selectable(selected = option == selected, role = Role.RadioButton) { onSelect(option); onDismiss() }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.rubengb.kalena.ui.material.MaterialRadioDot(option == selected)
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(label(option), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                description(option)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                preview?.invoke(option)
                            }
                        }
                    }
                }
            },
        )
        return
    }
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
                            description(option)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary) }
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
fun SettingsTopBar(
    title: String,
    onBack: () -> Unit,
    behavior: androidx.compose.material3.TopAppBarScrollBehavior? = null,
    /** Galaxy: ⌕ at the right, to the list's search (not on the list itself). */
    searchable: Boolean = true,
) {
    if (Sonora.visual.galaxyNew) {
        // The watch's (Jorge, 31-dic): ‹, the title and ⌕; beside the list (a tablet) only the title.
        val beside = com.rubengb.kalena.ui.material.LocalSettingsBeside.current
        val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
        Row(
            Modifier.fillMaxWidth().padding(start = if (beside) 22.dp else 6.dp, end = 8.dp, top = 8.dp, bottom = 6.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!beside) androidx.compose.material3.IconButton(onClick = onBack) {
                Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Atrás", tint = Sonora.colors.textPrimary, modifier = Modifier.size(30.dp))
            }
            Text(
                title, style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Sonora.colors.textPrimary,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (searchable && !beside) androidx.compose.material3.IconButton(onClick = { GalaxySettingsSearch.pending = true; navigator.openSettings(null) }) {
                Icon(androidx.compose.material.icons.Icons.Rounded.Search, contentDescription = "Buscar un ajuste", tint = Sonora.colors.textPrimary)
            }
        }
        return
    }
    if (Sonora.visual.material) {
        // Beside the list (3.16.5): no arrow, the list is there.
        if (com.rubengb.kalena.ui.material.LocalSettingsBeside.current) { com.rubengb.kalena.ui.material.MaterialPaneTitle(title); return }
        // 3.8.5: on the tablet over the centred column of the page (752, as the lines under it, 27-dic).
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            androidx.compose.foundation.layout.Box(Modifier.widthIn(max = 752.dp).fillMaxWidth()) { com.rubengb.kalena.ui.material.MaterialPageBar(title, onBack, behavior) }
        }
        return
    }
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
