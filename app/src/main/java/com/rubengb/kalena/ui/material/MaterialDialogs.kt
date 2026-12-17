package com.rubengb.kalena.ui.material

import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
        Modifier.popIn().size(56.dp).clip(CookieShape).background(if (danger) scheme.errorContainer else scheme.secondaryContainer),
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
        // Material 3 Expressive: its corners tighten while pressed.
        shapes = ButtonDefaults.shapes(),
        colors = if (danger) ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError) else ButtonDefaults.buttonColors(),
    ) { Text(text) }
}

/*
 * Movement (Rubén, 17-dic: «añadir a todas esas ventanas las animaciones de botones o de lo que haga
 * falta… todas las que hemos cambiado»), as Material 3 Expressive's: what is pressed squeezes a
 * little and its inner corners round up (the button group's), on the fast spatial spring; ticks and
 * symbols pop in; what appears grows in and what goes shrinks away. Nothing moves with «Reducir
 * movimiento».
 */

/** 0 → 1 while [source] is pressed, on the fast spatial spring (always 0 with «Reducir movimiento»). */
@Composable
fun pressAmount(source: androidx.compose.foundation.interaction.InteractionSource): Float {
    val pressed by source.collectIsPressedAsState()
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val amount by androidx.compose.animation.core.animateFloatAsState(
        if (pressed && !reduce) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "press",
    )
    return amount
}

/**
 * The shape of a block in a group: [big] corners at the group's ends, [small] inside; pressed
 * ([press] 1) the inner ones round up to [big]. [vertical] groups stack top to bottom, the others
 * go left to right.
 */
fun groupedShape(first: Boolean, last: Boolean, press: Float, vertical: Boolean = true, big: androidx.compose.ui.unit.Dp = 20.dp, small: androidx.compose.ui.unit.Dp = 6.dp): RoundedCornerShape {
    val inner = small + (big - small) * press
    val start = if (first) big else inner
    val end = if (last) big else inner
    return if (vertical) RoundedCornerShape(topStart = start, topEnd = start, bottomStart = end, bottomEnd = end)
    else RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
}

/** Shrinks to [to] of its size as [press] goes to 1. */
fun Modifier.squeeze(press: Float, to: Float = 0.96f): Modifier = graphicsLayer {
    val s = 1f - (1f - to) * press
    scaleX = s
    scaleY = s
}

/** A symbol that pops in (grows from small with a bounce) each time it changes. */
@Composable
fun PopSymbol(symbol: String, tint: Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 24.dp) {
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    androidx.compose.animation.AnimatedContent(
        symbol,
        modifier = modifier,
        transitionSpec = {
            if (reduce) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else (androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.4f) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.fastEffects()))
                .togetherWith(androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), targetScale = 0.4f) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()))
        },
        label = "popSymbol",
    ) { s -> MSym(s, tint = tint, size = size) }
}

/** Grows in (height and fade) when [visible] turns on and shrinks away when it turns off. */
@Composable
fun GrowIn(visible: Boolean, modifier: Modifier = Modifier, content: @Composable androidx.compose.animation.AnimatedVisibilityScope.() -> Unit) {
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    androidx.compose.animation.AnimatedVisibility(
        visible,
        modifier = modifier,
        enter = if (reduce) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(com.rubengb.kalena.ui.theme.Expressive.size()) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.effects()) + androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.9f),
        exit = if (reduce) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(com.rubengb.kalena.ui.theme.Expressive.fastSpatial(androidx.compose.ui.unit.IntSize(1, 1))) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
        content = content,
    )
}

/** Text that rolls to its new value (up when [up], down otherwise) instead of jumping. */
@Composable
fun RollingText(text: String, up: Boolean, style: androidx.compose.ui.text.TextStyle, color: Color, modifier: Modifier = Modifier) {
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    androidx.compose.animation.AnimatedContent(
        text,
        modifier = modifier,
        transitionSpec = {
            if (reduce) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else {
                val dir = if (up) 1 else -1
                (androidx.compose.animation.slideInVertically(com.rubengb.kalena.ui.theme.Expressive.offset()) { h -> dir * h / 2 } + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.fastEffects()))
                    .togetherWith(androidx.compose.animation.slideOutVertically(com.rubengb.kalena.ui.theme.Expressive.offset()) { h -> -dir * h / 2 } + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()))
                    .using(androidx.compose.animation.SizeTransform(clip = false))
            }
        },
        label = "rollingText",
    ) { t -> Text(t, style = style, color = color) }
}

/**
 * Comes in rising a little and fading in, the [index]-th of a list 40 ms after the one before it
 * (at most 6 apart), when it is first shown: the blocks of a sheet arrive one after another.
 */
@Composable
fun Modifier.riseIn(index: Int, seen: MutableSet<Any>? = null, key: Any? = null): Modifier {
    if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) return this
    // In a scrolling list ([seen] and [key]): only the first time a row is shown, not again when it
    // scrolls back into view (review of 3.8.0).
    val first = androidx.compose.runtime.remember { seen == null || key == null || seen.add(key) }
    if (!first) return this
    val progress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(40L * index.coerceIn(0, 6))
        progress.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.spatial())
    }
    return graphicsLayer {
        val p = progress.value
        translationY = (1f - p) * 20.dp.toPx()
        alpha = p.coerceIn(0f, 1f)
    }
}

/** Pops in when first shown: grows from smaller and turns a little into place (a window's picture). */
@Composable
fun Modifier.popIn(turn: Boolean = true): Modifier {
    if (com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion) return this
    val progress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { progress.animateTo(1f, androidx.compose.animation.core.spring(0.5f, 300f)) }
    return graphicsLayer {
        val p = progress.value
        val s = 0.5f + 0.5f * p
        scaleX = s
        scaleY = s
        if (turn) rotationZ = -40f * (1f - p)
        alpha = p.coerceIn(0f, 1f)
    }
}

/** The rows of a list already shown, for [riseIn] (kept while the window is open). */
@Composable
fun rememberRiseSeen(): MutableSet<Any> = androidx.compose.runtime.remember { mutableSetOf() }
