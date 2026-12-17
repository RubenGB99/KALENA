package com.rubengb.kalena.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SelectableChipElevation
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

/*
 * Material's buttons, menus and chips as Kalena uses them, with Kalena's press feedback
 * ([KalenaPress]: they sink a little and darken) instead of Material's ripple, which is off in the
 * whole app (Rubén, 13-oct: «esas sombras cuadradas… muy antiestéticas»). Same names and
 * parameters as Material's, so a file only imports these instead.
 */

/** The press feedback on [modifier], following [source]. */
@Composable
private fun Modifier.sinks(source: MutableInteractionSource): Modifier = this.indication(source, LocalIndication.current)

@Composable
private fun sourceOr(given: MutableInteractionSource?): MutableInteractionSource = given ?: remember { MutableInteractionSource() }

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val source = sourceOr(interactionSource)
    // 3.8.5: in Material, Material 3 Expressive's icon button (pressed, the circle squares up).
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material) androidx.compose.material3.IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier.sinks(source), enabled = enabled, colors = colors, interactionSource = source, content = content)
    else androidx.compose.material3.IconButton(onClick = onClick, modifier = modifier.sinks(source), enabled = enabled, colors = colors, interactionSource = source, content = content)
}

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = sourceOr(interactionSource)
    // 3.8.5 (Rubén, 17-dic): in Material, Material 3 Expressive's button, whose corners tighten while pressed.
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material && shape == ButtonDefaults.textShape) androidx.compose.material3.TextButton(
        onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier.sinks(source), enabled = enabled, colors = colors,
        elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = source, content = content,
    ) else androidx.compose.material3.TextButton(onClick, modifier.sinks(source), enabled, shape, colors, elevation, border, contentPadding, source, content)
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = sourceOr(interactionSource)
    // 3.8.5 (Rubén, 17-dic): in Material, Material 3 Expressive's button, whose corners tighten while pressed.
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material && shape == ButtonDefaults.shape) androidx.compose.material3.Button(
        onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier.sinks(source), enabled = enabled, colors = colors,
        elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = source, content = content,
    ) else androidx.compose.material3.Button(onClick, modifier.sinks(source), enabled, shape, colors, elevation, border, contentPadding, source, content)
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = sourceOr(interactionSource)
    // 3.8.5 (Rubén, 17-dic): in Material, Material 3 Expressive's button, whose corners tighten while pressed.
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material && shape == ButtonDefaults.outlinedShape) androidx.compose.material3.OutlinedButton(
        onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier.sinks(source), enabled = enabled, colors = colors,
        elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = source, content = content,
    ) else androidx.compose.material3.OutlinedButton(onClick, modifier.sinks(source), enabled, shape, colors, elevation, border, contentPadding, source, content)
}

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.filledTonalShape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    elevation: ButtonElevation? = ButtonDefaults.filledTonalButtonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = sourceOr(interactionSource)
    // 3.8.5 (Rubén, 17-dic): in Material, Material 3 Expressive's button, whose corners tighten while pressed.
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material && shape == ButtonDefaults.filledTonalShape) androidx.compose.material3.FilledTonalButton(
        onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier.sinks(source), enabled = enabled, colors = colors,
        elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = source, content = content,
    ) else androidx.compose.material3.FilledTonalButton(onClick, modifier.sinks(source), enabled, shape, colors, elevation, border, contentPadding, source, content)
}

@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    colors: MenuItemColors = MenuDefaults.itemColors(),
    contentPadding: PaddingValues = MenuDefaults.DropdownMenuItemContentPadding,
    interactionSource: MutableInteractionSource? = null,
) {
    // Inside Inmersivo's menu sheet (KalenaMenu): one of its rows.
    if (LocalMenuAsSheet.current) {
        SheetMenuRow(text, onClick, leadingIcon, trailingIcon, enabled)
        return
    }
    val source = sourceOr(interactionSource)
    androidx.compose.material3.DropdownMenuItem(text, onClick, modifier.sinks(source), leadingIcon, trailingIcon, enabled, colors, contentPadding, source)
}

@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    shape: Shape = FilterChipDefaults.shape,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(),
    elevation: SelectableChipElevation? = FilterChipDefaults.filterChipElevation(),
    border: BorderStroke? = FilterChipDefaults.filterChipBorder(enabled, selected),
    interactionSource: MutableInteractionSource? = null,
) {
    val source = sourceOr(interactionSource)
    androidx.compose.material3.FilterChip(selected = selected, onClick = onClick, label = label, modifier = modifier.sinks(source), enabled = enabled, leadingIcon = leadingIcon, trailingIcon = trailingIcon, shape = shape, colors = colors, elevation = elevation, border = border, interactionSource = source)
}

@Composable
fun Tab(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    text: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    selectedContentColor: Color = LocalContentColor.current,
    unselectedContentColor: Color = selectedContentColor,
    interactionSource: MutableInteractionSource? = null,
) {
    val source = sourceOr(interactionSource)
    androidx.compose.material3.Tab(selected, onClick, modifier.sinks(source), enabled, text, icon, selectedContentColor, unselectedContentColor, source)
}

/**
 * 3.8.5: a text button that is Material 3 Expressive's (with Kalena's press) only in Material; in Galaxy
 * and Kalena exactly Material's plain one, as those screens had it (their look is not changed).
 */
@Composable
fun StyleTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material) TextButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
    else androidx.compose.material3.TextButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
}


/** For Material 3's own buttons inside Material's screens: `with(KalenaPressScope) { Modifier.pressOf(source) }` (Kalena's press). */
object KalenaPressScope {
    @Composable
    fun Modifier.pressOf(source: MutableInteractionSource): Modifier = this.indication(source, LocalIndication.current)
}
