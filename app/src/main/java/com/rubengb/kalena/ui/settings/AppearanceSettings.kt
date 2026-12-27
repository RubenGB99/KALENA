package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import com.rubengb.kalena.ui.material.riseIn
import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.settings.AccentPalette
import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.fontFamilyFor
import kotlinx.coroutines.launch

/** Colours the user can pick for a custom palette. */
private val Swatches = listOf(
    0xFFFF4F7B, 0xFFEF4444, 0xFFF97316, 0xFFFFB020, 0xFFFACC15, 0xFF84CC16,
    0xFF22C55E, 0xFF14B8A6, 0xFF22D3EE, 0xFF0EA5E9, 0xFF3B82F6, 0xFF6366F1,
    0xFF7C5CFF, 0xFFA855F7, 0xFFD946EF, 0xFFEC4899, 0xFFB08968, 0xFFD4D4DC,
)

/** Palette chooser: one swatch per palette, plus the custom colours editor. */
@Composable
fun PaletteSetting(s: AppSettings, material: Boolean = false, update: ((AppSettings) -> AppSettings) -> Unit) {
    var editing by remember { mutableIntStateOf(-1) }
    // Material has a palette of its own (Jorge, 4-nov), so Galaxy's stays as it was.
    // 3.6.90 (Rubén, 15-dic): in Material the palette colours the screens with no picture of their own;
    // pages and the player always take their picture's. «Según la portada» is not offered there (a
    // stored one counts as Kalena's).
    // Rubén, 17-dic («Si»): Material offers «Según la portada» again, first and marked when it is the one
    // in use (it showed «Kalena» marked while the app followed the song, and once another colour was
    // chosen there was no way back).
    val current = if (material) s.materialPalette else s.palette
    SettingFocusTarget("Paleta de colores") {
    // Its look, Material's only when that is what is drawn (in Coche it is not, though its palette is the one kept).
    val drawn = Sonora.visual.material
    val side = if (drawn) 12.dp else 16.dp
    Column(Modifier.fillMaxWidth().padding(vertical = if (drawn) 4.dp else 12.dp)) {
        PieceHead("Paleta de colores", if (material) "Para las pantallas sin portada propia." else "Colores de acento, degradados y fondos animados.")
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val offered = AccentPalette.entries.filter { it != AccentPalette.WALLPAPER || android.os.Build.VERSION.SDK_INT >= 31 }
            items(if (material) offered.sortedBy { it != AccentPalette.ARTWORK } else offered) { palette ->
                val colors = when (palette) {
                    AccentPalette.CUSTOM -> s.customColors
                    else -> palette.colors
                }.map { Color(it) }
                val selected = current == palette
                Column(
                    Modifier
                        // (With big letters, wider: «Atardecer» lost its last letter to another line.)
                        .width(if (drawn) 72.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f) else 72.dp)
                        .selectable(selected = selected, role = Role.RadioButton) { if (!selected) update { if (material) it.copy(materialPalette = palette) else it.copy(palette = palette) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(
                                if (palette == AccentPalette.WALLPAPER && android.os.Build.VERSION.SDK_INT >= 31) {
                                    val scheme = androidx.compose.material3.dynamicDarkColorScheme(androidx.compose.ui.platform.LocalContext.current)
                                    Brush.linearGradient(listOf(scheme.primary, scheme.tertiary, scheme.secondary))
                                } else if (palette == AccentPalette.ARTWORK) Brush.sweepGradient(listOf(Color(0xFFFF4F7B), Color(0xFFFFB020), Color(0xFF22C55E), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFFF4F7B)))
                                else Brush.linearGradient(colors.ifEmpty { listOf(Color.Gray, Color.DarkGray) })
                            )
                            .border(if (selected) 3.dp else 1.dp, if (selected) Sonora.colors.textPrimary else Sonora.colors.divider, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            selected -> Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                            palette == AccentPalette.ARTWORK -> Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(palette.label, style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textSecondary, maxLines = 2, textAlign = if (drawn) androidx.compose.ui.text.style.TextAlign.Center else null)
                }
            }
        }
        if (current == AccentPalette.CUSTOM) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Tus colores (toca uno para cambiarlo)",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
                modifier = Modifier.padding(horizontal = side),
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                s.customColors.forEachIndexed { i, c ->
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(1.dp, Sonora.colors.divider, CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Cambiar color ${i + 1}") { editing = i }
                            .semantics { contentDescription = "Color ${i + 1}" }
                    )
                }
                if (s.customColors.size < 3) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.dp, Sonora.colors.divider, CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Añadir color") { editing = s.customColors.size },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, contentDescription = "Añadir color", tint = Sonora.colors.textSecondary) }
                }
                if (s.customColors.size > 1) {
                    TextButton(onClick = { update { it.copy(customColors = it.customColors.dropLast(1)) } }) { Text("Quitar el último") }
                }
            }
        }
        if (current == AccentPalette.ARTWORK || current == AccentPalette.WALLPAPER) {
            Text(
                if (current == AccentPalette.ARTWORK) {
                    if (material) "Sigue la portada de lo que suena (verde musgo si no suena nada)."
                    else "Sigue la portada de lo que suena."
                }
                else "Colores de tu fondo de pantalla (Material You).",
                style = if (drawn) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                color = if (drawn) MaterialTheme.colorScheme.onSurfaceVariant else Sonora.colors.textTertiary,
                modifier = Modifier.padding(start = side, end = side, top = 10.dp),
            )
        }
    }
    }
    if (editing >= 0) {
        SwatchDialog(
            onPick = { color ->
                val index = editing
                update {
                    val list = it.customColors.toMutableList()
                    if (index < list.size) list[index] = color else list += color
                    it.copy(customColors = list)
                }
                editing = -1
            },
            onDismiss = { editing = -1 },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SwatchDialog(onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val material = Sonora.visual.material
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("palette") } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Elige un color") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Swatches.forEachIndexed { k, c ->
                    // Material 3 Expressive (Rubén, 17-dic): bigger, they arrive one after another and,
                    // pressed, turn from a circle into a rounded square.
                    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val press = if (material) com.rubengb.kalena.ui.material.pressAmount(source) else 0f
                    Box(
                        Modifier
                            .then(if (material) Modifier.riseIn(k) else Modifier)
                            .size(if (material) 48.dp else 40.dp)
                            .clip(if (material) RoundedCornerShape(50 - (35 * press).toInt()) else CircleShape)
                            .background(Color(c))
                            .clickable(interactionSource = source, indication = if (material) androidx.compose.material3.ripple() else androidx.compose.foundation.LocalIndication.current, role = Role.Button) { onPick(c) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** The name of an option that has its own drawing under it (Estilo, Paleta): Material's, as a line of the list. */
@Composable
private fun PieceHead(title: String, under: String?) {
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialSettingLine(title, settingSymbols[title], under = under)
        return
    }
    Text(title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
    if (under != null) Text(under, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
}

/** Typeface chooser with a live sample, plus import of the user's own font files. */
@Composable
fun FontSetting(s: AppSettings, material: Boolean = false, update: ((AppSettings) -> AppSettings) -> Unit) {
    // Material has a typeface of its own (Jorge, 4-nov); null there is Google Sans Flex.
    val current: FontChoice? = if (material) s.materialFont else s.font
    fun pick(choice: FontChoice?) = update {
        if (material) it.copy(materialFont = choice) else it.copy(font = choice ?: FontChoice.FIGTREE)
    }
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val imported by container.fonts.fonts.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val r = container.fonts.import(uris)
            if (r.imported > 0) {
                pick(FontChoice.CUSTOM)
                messenger.show("Fuente importada (${r.imported} archivo${if (r.imported == 1) "" else "s"})")
            }
            if (r.rejected.isNotEmpty()) messenger.show("No se pudieron usar: ${r.rejected.joinToString()} (solo .ttf u .otf)")
        }
    }
    SettingClick(
        "Tipografía",
        current?.label ?: "Kalena",
        onClick = { open = true },
        subtitle = if (current == null) "La de Kalena (predeterminada)" else if (material && current == FontChoice.FIGTREE) "Geométrica y limpia" else current.description,
        toldInside = true,
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("text_fields") } } else null,
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Tipografía") },
            text = if (material) {
                {
                    MaterialFontChooser(
                        current = current, imported = imported, pick = ::pick,
                        onImport = { picker.launch(arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf", "application/vnd.ms-opentype", "application/octet-stream")) },
                        onClear = { scope.launch { container.fonts.clear(); if (current == FontChoice.CUSTOM) pick(null) } },
                    )
                }
            } else { {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    (if (material) listOf<FontChoice?>(null) + FontChoice.entries else FontChoice.entries).forEach { choice ->
                        val available = choice != FontChoice.CUSTOM || imported.isNotEmpty()
                        val family = remember(choice, imported) { choice?.let { fontFamilyFor(it, imported) } ?: com.rubengb.kalena.ui.material.KalenaFamily }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(selected = current == choice, enabled = available, role = Role.RadioButton) { pick(choice) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = current == choice, onClick = null, enabled = available, colors = RadioButtonDefaults.colors(selectedColor = Sonora.colors.accent))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(choice?.label ?: "Kalena", style = TextStyle(fontFamily = family, fontSize = 17.sp), color = Sonora.colors.textPrimary)
                                Text(
                                    if (choice == FontChoice.CUSTOM && imported.isEmpty()) "Importa tus archivos .ttf/.otf primero" else "Kalena · Aa Bb Cc 0123",
                                    style = TextStyle(fontFamily = family, fontSize = 13.sp),
                                    color = Sonora.colors.textSecondary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { picker.launch(arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf", "application/vnd.ms-opentype", "application/octet-stream")) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Importar archivos de fuente…")
                    }
                    if (imported.isNotEmpty()) {
                        Text(
                            imported.joinToString("\n") { "• ${it.displayName}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = Sonora.colors.textTertiary,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        TextButton(onClick = {
                            scope.launch {
                                container.fonts.clear()
                                if (current == FontChoice.CUSTOM) pick(if (material) null else FontChoice.FIGTREE)
                            }
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Quitar fuentes importadas")
                        }
                    }
                    Text(
                        "Puedes importar fuentes que tengas con licencia (por ejemplo TT Norms Pro): elige todos los pesos a la vez " +
                            "(Regular, Medium, Bold…). Se guardan solo en este dispositivo. Figtree, Plus Jakarta Sans, Outfit y Manrope " +
                            "son fuentes libres (SIL Open Font License).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            } },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } },
        )
    }
}

/**
 * Material 3 Expressive (Rubén, 17-dic, «feas y sosas… más intuitivas»): each typeface a block with
 * its name and sample in itself, the chosen one coloured with a tick that pops in, pressed ones
 * squeezing; import and remove as buttons with shape; the note in a card.
 */
@Composable
internal fun MaterialFontChooser(
    current: FontChoice?,
    imported: List<com.rubengb.kalena.data.fonts.ImportedFont>,
    pick: (FontChoice?) -> Unit,
    onImport: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val choices = listOf<FontChoice?>(null) + FontChoice.entries
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        choices.forEachIndexed { k, choice ->
            val available = choice != FontChoice.CUSTOM || imported.isNotEmpty()
            val family = remember(choice, imported) { choice?.let { fontFamilyFor(it, imported) } ?: com.rubengb.kalena.ui.material.KalenaFamily }
            val on = current == choice
            val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val press = com.rubengb.kalena.ui.material.pressAmount(source)
            val bg by androidx.compose.animation.animateColorAsState(if (on) scheme.secondaryContainer else scheme.surfaceContainerHighest, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "font")
            val fg = if (on) scheme.onSecondaryContainer else scheme.onSurface
            Row(
                Modifier.fillMaxWidth().squeeze(press, 0.98f)
                    .clip(com.rubengb.kalena.ui.material.groupedShape(k == 0, k == choices.lastIndex, press)).background(bg)
                    .selectable(selected = on, enabled = available, interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.RadioButton) { pick(choice) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .graphicsLayer { alpha = if (available) 1f else 0.5f },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(choice?.label ?: "Kalena", style = TextStyle(fontFamily = family, fontSize = 18.sp), color = fg)
                    Text(
                        when {
                            choice == FontChoice.CUSTOM && imported.isEmpty() -> "Importa tus archivos .ttf/.otf primero"
                            choice == null -> "La de Material · Aa Bb Cc 0123"
                            else -> "Kalena · Aa Bb Cc 0123"
                        },
                        style = TextStyle(fontFamily = family, fontSize = 13.sp),
                        color = if (on) fg.copy(alpha = 0.85f) else scheme.onSurfaceVariant,
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    on,
                    enter = androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.3f) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
                    exit = androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), targetScale = 0.3f) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
                ) { com.rubengb.kalena.ui.material.MSym("check_circle", tint = fg) }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.FilledTonalButton(onClick = onImport, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Importar fuentes…")
            }
            com.rubengb.kalena.ui.material.GrowIn(imported.isNotEmpty()) {
                androidx.compose.material3.OutlinedButton(onClick = onClear, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Quitar")
                }
            }
        }
        if (imported.isNotEmpty()) {
            Text(imported.joinToString(" · ") { it.displayName }, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        }
        com.rubengb.kalena.ui.material.MaterialDialogNote(
            "Puedes importar fuentes que tengas con licencia (por ejemplo TT Norms Pro): elige todos los pesos a la vez (Regular, Medium, Bold…). " +
                "Se guardan solo en este dispositivo. Figtree, Plus Jakarta Sans, Outfit y Manrope son fuentes libres (SIL Open Font License).",
            Modifier.padding(top = 12.dp),
        )
    }
}

/** Each section of the bar, by its symbol (Material's list). */
private fun navSymbol(n: com.rubengb.kalena.data.settings.NavSection): String = when (n) {
    com.rubengb.kalena.data.settings.NavSection.HOME -> "home"
    com.rubengb.kalena.data.settings.NavSection.SEARCH -> "search"
    com.rubengb.kalena.data.settings.NavSection.LIBRARY -> "library_music"
    com.rubengb.kalena.data.settings.NavSection.SONGS, com.rubengb.kalena.data.settings.NavSection.IDENTIFY -> "music_note"
    com.rubengb.kalena.data.settings.NavSection.ALBUMS -> "album"
    com.rubengb.kalena.data.settings.NavSection.ARTISTS -> "person"
    com.rubengb.kalena.data.settings.NavSection.PLAYLISTS -> "queue_music"
    com.rubengb.kalena.data.settings.NavSection.FAVORITES -> "favorite"
    com.rubengb.kalena.data.settings.NavSection.RADIO -> "radio"
    com.rubengb.kalena.data.settings.NavSection.OFFLINE -> "download_done"
    com.rubengb.kalena.data.settings.NavSection.NONE -> "remove"
}

/**
 * The tab bar's positions (Jorge's review of 2.57.0; by page on 3-nov): 1 to 8 sections, Radio and
 * «Identificar canción» among them; positions 1–4 are the first page and 5–8 the second, which is
 * only there when it has something. Profile is always at the end. Above them, where «Identificar
 * canción» lives: in Buscar (it leaves the positions) or in the bar.
 */
@Composable
fun NavBarSetting(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    val nav = com.rubengb.kalena.data.settings.NavSection
    val identify = com.rubengb.kalena.data.settings.NavSection.IDENTIFY
    val none = com.rubengb.kalena.data.settings.NavSection.NONE
    val slots = nav.sanitize(s.navSlots)
    var editing by remember { mutableIntStateOf(-1) }
    var whereIdentify by remember { mutableStateOf(false) }
    // Not chosen yet: Buscar in Material, the bar in Galaxy (Jorge, 3-nov).
    val inSearch = s.identifyInSearch ?: Sonora.visual.material
    SettingClick("Identificar canción", if (inSearch) "En Buscar" else "En la barra", onClick = { whereIdentify = true })
    SettingDivider()
    slots.forEachIndexed { i, section ->
        if (i > 0) SettingDivider()
        SettingClick("Posición ${i + 1} · página ${i / nav.PER_PAGE + 1}", section.label, onClick = { editing = i }, symbol = navSymbol(section))
    }
    SettingNote("Posiciones 1–4: primera página de la barra; 5–8: segunda. La app se abre en la primera sección y el perfil va siempre al final.")
    if (whereIdentify) ChoiceDialog(
        title = "Identificar canción",
        options = listOf(true, false),
        selected = inSearch,
        label = { if (it) "En Buscar" else "En la barra" },
        onSelect = { inSearch ->
            update { st ->
                val list = nav.sanitize(st.navSlots).toMutableList()
                if (inSearch) {
                    // It leaves the positions (never all «Nada»: sanitize then puts Inicio).
                    list.replaceAll { if (it == identify) none else it }
                } else if (identify !in list) {
                    // Back in the bar: the first free position of the second page, else of the first.
                    val free = (nav.PER_PAGE until list.size).firstOrNull { list[it] == none } ?: list.indexOfFirst { it == none }
                    if (free >= 0) list[free] = identify
                }
                st.copy(identifyInSearch = inSearch, navSlots = nav.sanitize(list))
            }
        },
        onDismiss = { whereIdentify = false },
    )
    val messenger = com.rubengb.kalena.ui.navigation.LocalMessenger.current
    if (editing >= 0) {
        val others = slots.filterIndexed { i, _ -> i != editing }.toSet() - none
        ChoiceDialog(
            title = "Posición ${editing + 1}",
            options = nav.selectable.filter { it !in others && (s.favorites || it != com.rubengb.kalena.data.settings.NavSection.FAVORITES) && !(inSearch && it == identify) },
            selected = slots[editing],
            label = { it.label },
            onSelect = { chosen ->
                val index = editing
                if (chosen == none && slots.filterIndexed { i, _ -> i != index }.all { it == none }) {
                    messenger.show("Al menos una posición tiene que tener una sección")
                    return@ChoiceDialog
                }
                update { st ->
                    val list = com.rubengb.kalena.data.settings.NavSection.sanitize(st.navSlots).toMutableList()
                    list[index] = chosen
                    st.copy(navSlots = list)
                }
            },
            onDismiss = { editing = -1 },
        )
    }
}

/**
 * «Estilo del reproductor» (Jorge's note of 14-oct): «Kalena Galaxy» or «Kalena inmersivo», each with a miniature of
 * how it looks. Changes at once (the open player fades to it); one setting for Móvil and Tablet.
 */
@Composable
fun PlayerStyleSetting(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) = SettingFocusTarget("Estilo") {
    val material = Sonora.visual.material
    Column(Modifier.fillMaxWidth().padding(top = if (material) 0.dp else 12.dp, bottom = 12.dp)) {
        PieceHead("Estilo", null)
        Spacer(Modifier.height(if (material) 4.dp else 12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = if (material) 12.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            com.rubengb.kalena.data.settings.PlayerStyle.entries.forEach { style ->
                val selected = s.playerStyle == style
                Column(
                    Modifier
                        .weight(1f)
                        .selectable(selected = selected, role = Role.RadioButton) { update { it.copy(playerStyle = style) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .border(if (selected) 3.dp else 1.dp, if (selected) Sonora.colors.textPrimary else Sonora.colors.divider, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)),
                    ) { PlayerStyleMiniature(style) }
                    Spacer(Modifier.height(8.dp))
                    Text(style.label, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary)
                    Text(style.description, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

/**
 * A tiny phone with each style's player (Jorge, 11-nov: «que represente mejor cada estilo»), over
 * that style's own backdrop. Material: a tinted dark surface, the cover with big corners, the
 * lyrics card, the wavy bar in the cover's colour and the expressive buttons (a tonal square each
 * side of a big rounded play in the primary). Galaxy: black with the aurora, the cover card, the
 * frosted lyrics bar, its fine bar with the dot and three glass circles.
 */
@Composable
private fun PlayerStyleMiniature(style: com.rubengb.kalena.data.settings.PlayerStyle) {
    val galaxy = style == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY
    val pink = Color(0xFFE0607A)
    val violet = Color(0xFF7A4AB0)
    val blue = Color(0xFF2E6AA7)
    val cover = Brush.linearGradient(listOf(pink, violet, blue))
    Box(Modifier.fillMaxWidth().height(150.dp)) {
        // The style's backdrop behind the phone.
        if (galaxy) {
            Box(Modifier.fillMaxSize().background(Color(0xFF07070A)))
            com.rubengb.kalena.ui.theme.GalaxyBackdrop(listOf(blue, Color(0xFF904588), Color(0xFF2D9DA8)), com.rubengb.kalena.ui.theme.GalaxyLayout.PHONE, motion = false)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A2433), Color(0xFF1D1A22)))))
        }
        // On a tablet, a tablet (Jorge, 11-nov): the page on the left and the player docked on the right.
        val tablet = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
        androidx.compose.foundation.Canvas(Modifier.align(Alignment.Center).padding(vertical = 8.dp).fillMaxSize()) {
            val dh = size.height
            val dw = if (tablet) dh * 1.6f else dh * 0.48f
            val dl = (size.width - dw) / 2
            val device = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(dl, 0f, dl + dw, dh, androidx.compose.ui.geometry.CornerRadius((if (tablet) dh * 0.08f else dw * 0.14f))))
            }
            fun rect(l: Float, t: Float, w: Float, h: Float, c: Float, brush: Brush) =
                drawRoundRect(brush, androidx.compose.ui.geometry.Offset(l, t), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(c))
            clipPath(device) {
                if (galaxy) {
                    drawRect(Color(0xFF050507))
                    drawCircle(Brush.radialGradient(listOf(violet.copy(alpha = 0.7f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(dl + dw * 0.25f, dh * 0.8f), radius = dh * 0.5f), radius = dh * 0.5f, center = androidx.compose.ui.geometry.Offset(dl + dw * 0.25f, dh * 0.8f))
                    drawCircle(Brush.radialGradient(listOf(blue.copy(alpha = 0.65f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(dl + dw * 0.85f, dh * 0.9f), radius = dh * 0.5f), radius = dh * 0.5f, center = androidx.compose.ui.geometry.Offset(dl + dw * 0.85f, dh * 0.9f))
                } else {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF4A2A3C), Color(0xFF221C24)), endY = dh * 0.6f))
                }
            }
            // The player, in [l, t, w, h]: cover, lyrics, title, bar and buttons as each style's.
            fun player(l: Float, t: Float, w: Float, h: Float) {
                fun x(f: Float) = l + w * f
                fun y(f: Float) = t + h * f
                fun rr(fl: Float, ft: Float, fw: Float, fh: Float, c: Float, color: Color) = rect(x(fl), y(ft), w * fw, h * fh, w * c, androidx.compose.ui.graphics.SolidColor(color))
                if (galaxy) {
                    rect(x(0.1f), y(0.1f), w * 0.8f, h * 0.37f, w * 0.1f, cover)
                    rr(0.06f, 0.51f, 0.88f, 0.08f, 0.2f, Color.White.copy(alpha = 0.14f))
                    rr(0.1f, 0.535f, 0.5f, 0.018f, 0.02f, Color.White.copy(alpha = 0.85f))
                    rr(0.08f, 0.64f, 0.5f, 0.026f, 0.02f, Color.White)
                    rr(0.08f, 0.68f, 0.34f, 0.018f, 0.02f, Color.White.copy(alpha = 0.6f))
                    rr(0.08f, 0.745f, 0.84f, 0.008f, 0.01f, Color.White.copy(alpha = 0.3f))
                    rr(0.08f, 0.745f, 0.38f, 0.008f, 0.01f, pink)
                    drawCircle(Color.White, w * 0.028f, androidx.compose.ui.geometry.Offset(x(0.46f), y(0.749f)))
                    val glass = Color.White.copy(alpha = 0.16f)
                    drawCircle(glass, w * 0.085f, androidx.compose.ui.geometry.Offset(x(0.24f), y(0.86f)))
                    drawCircle(glass, w * 0.13f, androidx.compose.ui.geometry.Offset(x(0.5f), y(0.86f)))
                    drawCircle(glass, w * 0.085f, androidx.compose.ui.geometry.Offset(x(0.76f), y(0.86f)))
                    drawCircle(Color.White, w * 0.035f, androidx.compose.ui.geometry.Offset(x(0.5f), y(0.86f)))
                } else {
                    rect(x(0.08f), y(0.09f), w * 0.84f, h * 0.39f, w * 0.16f, cover)
                    rr(0.06f, 0.51f, 0.88f, 0.075f, 0.12f, Color(0xFF3A2C34))
                    rr(0.1f, 0.535f, 0.46f, 0.016f, 0.02f, Color(0xFFF2D5DE))
                    rr(0.08f, 0.62f, 0.52f, 0.026f, 0.02f, Color(0xFFF7E8EE))
                    rr(0.08f, 0.66f, 0.34f, 0.018f, 0.02f, Color(0xFFCDB9C2))
                    val wave = androidx.compose.ui.graphics.Path().apply {
                        val y0 = y(0.73f)
                        moveTo(x(0.08f), y0)
                        var f = 0f
                        while (f <= 1f) {
                            lineTo(x(0.08f + 0.42f * f), y0 + h * 0.008f * kotlin.math.sin(f * 6f * kotlin.math.PI.toFloat()))
                            f += 0.02f
                        }
                    }
                    drawPath(wave, Color(0xFFFFB0C8), style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.022f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    rr(0.54f, 0.725f, 0.38f, 0.01f, 0.01f, Color(0xFF5A4650))
                    rr(0.08f, 0.8f, 0.2f, 0.11f, 0.06f, Color(0xFF5C3F4C))
                    rr(0.32f, 0.79f, 0.36f, 0.13f, 0.09f, Color(0xFFFFB0C8))
                    rr(0.72f, 0.8f, 0.2f, 0.11f, 0.06f, Color(0xFF5C3F4C))
                    drawCircle(Color(0xFF3A1F2B), w * 0.035f, androidx.compose.ui.geometry.Offset(x(0.5f), y(0.855f)))
                }
            }
            if (tablet) {
                // The page: a title, a grid of covers and the floating bar.
                val pageW = dw * 0.64f
                val g = dh * 0.04f
                val text = if (galaxy) Color.White else Color(0xFFF7E8EE)
                rect(dl + g * 1.5f, dh * 0.08f, pageW * 0.3f, dh * 0.05f, dh * 0.02f, androidx.compose.ui.graphics.SolidColor(text))
                val cell = (pageW - g * 5) / 4
                for (row in 0..1) for (col in 0..3) {
                    val brush = if ((row + col) % 2 == 0) cover else Brush.linearGradient(listOf(blue, Color(0xFF2D9DA8)))
                    rect(dl + g * 1.5f + col * (cell + g), dh * 0.2f + row * (cell + g * 1.4f), cell, cell, cell * if (galaxy) 0.12f else 0.18f, brush)
                }
                val bar = if (galaxy) Color.White.copy(alpha = 0.14f) else Color(0xFF3A2C34)
                rect(dl + pageW * 0.2f, dh * 0.85f, pageW * 0.6f, dh * 0.09f, dh * 0.045f, androidx.compose.ui.graphics.SolidColor(bar))
                // The docked player, in its own panel.
                val pl = dl + pageW
                val pw = dw - pageW - g
                val panel = if (galaxy) Color.White.copy(alpha = 0.06f) else Color(0xFF2A2128)
                rect(pl, g, pw, dh - g * 2, dh * 0.06f, androidx.compose.ui.graphics.SolidColor(panel))
                player(pl, g, pw, dh - g * 2)
            } else {
                player(dl, 0f, dw, dh)
            }
            // The device's edge.
            drawPath(device, Color.White.copy(alpha = 0.22f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
    }
}

private fun Modifier.androidxShadow(): Modifier =
    this.then(Modifier.shadow(8.dp, androidx.compose.foundation.shape.RoundedCornerShape(6.dp)))
