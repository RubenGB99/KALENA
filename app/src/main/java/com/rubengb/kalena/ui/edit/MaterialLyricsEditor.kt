package com.rubengb.kalena.ui.edit

import com.rubengb.kalena.ui.material.popIn
import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.ui.theme.Expressive

/**
 * «Editar letra» in Material 3 Expressive (Rubén, 17-dic: «me parecen feas y sosas… una renovación
 * más bonita visualmente y que agrade a la vista y sean más intuitivas»):
 * - a big title with the song under it, and a short tip in a card;
 * - the lines in one group of rounded blocks (as Android 16's Settings); a line touched opens its
 *   actions under it (change, a line below, «Coro», delete) instead of three icons on every line;
 * - the tools (Pegar, Escribir, Buscar, Sincronizar, .lrc) in a floating bar at the bottom, never cut;
 *   «Guardar» a big button next to it, there only when something changed.
 * Galaxy keeps its editor ([LyricsEditDialog]).
 */
@Composable
internal fun MaterialLyricsEditorBody(
    songTitle: String,
    lines: List<EditLine>,
    timed: Boolean,
    loadError: String?,
    loading: Boolean,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onBack: () -> Unit,
    changed: Boolean,
    saving: Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onEdit: (Int) -> Unit,
    onAddBelow: (Int) -> Unit,
    canCoro: (Int) -> Boolean,
    onCoro: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    toolsEnabled: Boolean,
    onPaste: () -> Unit,
    onWrite: () -> Unit,
    onSearch: () -> Unit,
    onSync: (() -> Unit)?,
    onFile: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // On a narrow phone «Guardar» sits over the tool bar (ToolsBar): the last lines keep clear of both.
        val narrow = maxWidth - 32.dp < (if (onSync != null) 362.dp else 306.dp)
        LazyColumn(
            Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (narrow && changed) 194.dp else 120.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Box(Modifier.padding(top = 8.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Atrás", onClick = onBack), contentAlignment = Alignment.Center) {
                        com.rubengb.kalena.ui.material.MSym("arrow_back", tint = scheme.onSurface)
                    }
                    Text(
                        "Editar letra",
                        style = TextStyle(fontFamily = com.rubengb.kalena.ui.material.materialFamily, fontWeight = FontWeight(750), fontSize = 34.sp, lineHeight = 40.sp),
                        color = scheme.onSurface,
                        modifier = Modifier.padding(start = 8.dp, top = 12.dp).semantics { heading() },
                    )
                    Text(songTitle, style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, top = 2.dp))
                }
            }
            when {
                loadError != null -> item { EmptyCard(loadError) }
                loading -> item { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { com.rubengb.kalena.ui.components.Spinner(color = scheme.primary) } }
                else -> {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(24.dp)).background(scheme.secondaryContainer).padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(scheme.secondary), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = scheme.onSecondary, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                if (timed) "Toca una línea para cambiarla, añadir otra debajo, hacerla coro o borrarla. Los tiempos no cambian."
                                else "Toca una línea para cambiarla, añadir otra debajo o borrarla.",
                                style = MaterialTheme.typography.bodyMedium, color = scheme.onSecondaryContainer,
                            )
                        }
                    }
                    itemsIndexed(lines, key = { i, _ -> i }) { i, entry ->
                        val first = i == 0
                        val last = i == lines.lastIndex
                        val open = selected == i
                        val big = 24.dp
                        val small = 6.dp
                        val top by animateDpAsState(if (first || open) big else small, Expressive.fastSpatial(), label = "lineTop")
                        val bottom by animateDpAsState(if (last || open) big else small, Expressive.fastSpatial(), label = "lineBottom")
                        // Pressed, the line squeezes a little.
                        val lineSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        val linePress = com.rubengb.kalena.ui.material.pressAmount(lineSource)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .squeeze(linePress, 0.98f)
                                .padding(vertical = if (open) 6.dp else 0.dp)
                                .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                                .background(if (open) scheme.surfaceContainerHighest else scheme.surfaceContainer)
                                .clickable(interactionSource = lineSource, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = if (open) "Cerrar" else "Opciones de la línea") { onSelect(if (open) null else i) }
                                .testTag("lyrics_line_$i"),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (entry.coro) 28.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (entry.coro) {
                                    Icon(Icons.Rounded.SubdirectoryArrowRight, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                }
                                val time = entry.line.startMs
                                if (time != null && !entry.coro) {
                                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(scheme.primaryContainer).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                        Text(formatDuration(time), style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    if (entry.coro) Text("Coro", style = MaterialTheme.typography.labelSmall, color = scheme.tertiary)
                                    Text(
                                        entry.line.text.ifBlank { "♪" },
                                        style = if (entry.coro) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight(500)),
                                        color = if (entry.line.text.isBlank() || entry.coro) scheme.onSurfaceVariant else scheme.onSurface,
                                    )
                                }
                            }
                            AnimatedVisibility(open, enter = expandVertically(Expressive.size()) + fadeIn(Expressive.effects()), exit = shrinkVertically(Expressive.size()) + fadeOut(Expressive.fastEffects())) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LineAction(Icons.Rounded.Edit, "Cambiar", scheme.primary, scheme.onPrimary, Modifier.weight(1f)) { onEdit(i) }
                                    if (!entry.coro) LineAction(Icons.Rounded.Add, "Debajo", scheme.secondaryContainer, scheme.onSecondaryContainer, Modifier.weight(1f)) { onAddBelow(i) }
                                    if (timed && (entry.coro || canCoro(i))) LineAction(
                                        Icons.Rounded.SubdirectoryArrowRight, if (entry.coro) "Línea" else "Coro",
                                        scheme.tertiaryContainer, scheme.onTertiaryContainer, Modifier.weight(1f), tag = "lyrics_editor_coro",
                                    ) { onCoro(i) }
                                    LineAction(Icons.Rounded.Delete, "Borrar", scheme.errorContainer, scheme.onErrorContainer, Modifier.weight(1f)) { onDelete(i) }
                                }
                            }
                        }
                    }
                }
            }
        }
        ToolsBar(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
            changed = changed, saving = saving, saveEnabled = saveEnabled, onSave = onSave,
            enabled = toolsEnabled, onPaste = onPaste, onWrite = onWrite, onSearch = onSearch, onSync = onSync, onFile = onFile,
        )
    }
}

@Composable
private fun LineAction(icon: ImageVector, label: String, bg: Color, fg: Color, modifier: Modifier, tag: String? = null, onClick: () -> Unit) {
    // Pressed: squeezed and its corners tighten (Material 3 Expressive).
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val press = com.rubengb.kalena.ui.material.pressAmount(source)
    Column(
        modifier
            .height(64.dp)
            .squeeze(press, 0.94f)
            .clip(RoundedCornerShape(18.dp - 8.dp * press))
            .background(bg)
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

@Composable
private fun EmptyCard(text: String) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp).clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainer).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.popIn().size(72.dp).clip(com.rubengb.kalena.ui.material.CookieShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** The tools in a floating bar (Material 3 Expressive's floating toolbar) and «Guardar» beside it. */
@Composable
private fun ToolsBar(
    modifier: Modifier,
    changed: Boolean,
    saving: Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    enabled: Boolean,
    onPaste: () -> Unit,
    onWrite: () -> Unit,
    onSearch: () -> Unit,
    onSync: (() -> Unit)?,
    onFile: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // The bar and «Guardar» side by side need ~394 dp (with «Sincronizar»); on narrower phones (360–384
    // dp, many Samsungs) «Guardar» goes over the bar, at its right, instead of being squeezed (review).
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val narrow = maxWidth < (if (onSync != null) 362.dp else 306.dp)
    val bar = @Composable {
        Surface(shape = CircleShape, color = scheme.surfaceContainerHighest, shadowElevation = 6.dp, tonalElevation = 0.dp) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Tool(Icons.Rounded.ContentPaste, "Pegar", enabled, "lyrics_tool_paste", onPaste)
                Tool(Icons.Rounded.Edit, "Escribir", enabled, "lyrics_tool_write", onWrite)
                Tool(Icons.Rounded.Search, "Buscar", enabled, "lyrics_tool_search", onSearch)
                if (onSync != null) Tool(Icons.Rounded.Timer, "Sincronizar", enabled, "lyrics_tool_sync", onSync)
                Tool(Icons.Rounded.UploadFile, ".lrc", enabled, "lyrics_editor_file", onFile)
            }
        }
    }
    val save = @Composable {
        AnimatedVisibility(changed, enter = scaleIn(Expressive.fastSpatial()) + fadeIn(Expressive.fastEffects()), exit = scaleOut(Expressive.fastEffects()) + fadeOut(Expressive.fastEffects())) {
            val saveSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val savePress = com.rubengb.kalena.ui.material.pressAmount(saveSource)
            Surface(
                shape = RoundedCornerShape(20.dp + 12.dp * savePress),
                color = if (saveEnabled) scheme.primary else scheme.surfaceContainerHighest,
                shadowElevation = 6.dp,
                modifier = Modifier.size(64.dp).squeeze(savePress, 0.92f).clickable(interactionSource = saveSource, indication = androidx.compose.material3.ripple(), enabled = saveEnabled, role = Role.Button, onClickLabel = "Guardar", onClick = onSave).testTag("lyrics_editor_save"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (saving) com.rubengb.kalena.ui.components.Spinner(Modifier.size(28.dp), color = scheme.onPrimary)
                    else Icon(Icons.Rounded.Check, contentDescription = "Guardar", tint = if (saveEnabled) scheme.onPrimary else scheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
    if (narrow) {
        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.align(Alignment.End)) { save() }
            bar()
        }
    } else {
        Row(Modifier.align(Alignment.BottomCenter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            bar()
            save()
        }
    }
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val press = com.rubengb.kalena.ui.material.pressAmount(source)
    Column(
        Modifier
            .width(54.dp)
            .squeeze(press, 0.9f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.4f), maxLines = 1)
    }
}
