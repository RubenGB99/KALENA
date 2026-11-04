package com.rubengb.kalena.ui.settings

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
    val current = if (material) s.materialPalette else s.palette
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text("Paleta de colores", style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            if (material) "Los colores de toda la app con Material." else "Colores de acento, degradados y fondos animados.",
            style = MaterialTheme.typography.bodySmall,
            color = Sonora.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(AccentPalette.entries.filter { it != AccentPalette.WALLPAPER || android.os.Build.VERSION.SDK_INT >= 31 }) { palette ->
                val colors = when (palette) {
                    AccentPalette.CUSTOM -> s.customColors
                    else -> palette.colors
                }.map { Color(it) }
                val selected = current == palette
                Column(
                    Modifier
                        .width(72.dp)
                        .selectable(selected = selected, role = Role.RadioButton) { update { if (material) it.copy(materialPalette = palette) else it.copy(palette = palette) } },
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
                    Text(palette.label, style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textSecondary, maxLines = 2)
                }
            }
        }
        if (current == AccentPalette.CUSTOM) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Tus colores (toca uno para cambiarlo)",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
                if (current == AccentPalette.ARTWORK) "Los colores cambian con la portada de la canción que suena."
                else "Colores del sistema según tu fondo de pantalla (Material You).",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textTertiary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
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
private fun SwatchDialog(onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Elige un color") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Swatches.forEach { c ->
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .clickable(role = Role.Button) { onPick(c) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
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
        current?.label ?: "Google Sans Flex",
        onClick = { open = true },
        subtitle = if (current == null) "La de Material (predeterminada)" else if (material && current == FontChoice.FIGTREE) "Geométrica y limpia" else current.description,
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Tipografía") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    (if (material) listOf<FontChoice?>(null) + FontChoice.entries else FontChoice.entries).forEach { choice ->
                        val available = choice != FontChoice.CUSTOM || imported.isNotEmpty()
                        val family = remember(choice, imported) { choice?.let { fontFamilyFor(it, imported) } ?: com.rubengb.kalena.ui.material.GoogleSansFlex }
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
                                Text(choice?.label ?: "Google Sans Flex", style = TextStyle(fontFamily = family, fontSize = 17.sp), color = Sonora.colors.textPrimary)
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
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } },
        )
    }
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
    androidx.compose.material3.HorizontalDivider(color = Sonora.colors.divider)
    slots.forEachIndexed { i, section ->
        if (i > 0) androidx.compose.material3.HorizontalDivider(color = Sonora.colors.divider)
        SettingClick("Posición ${i + 1} · página ${i / nav.PER_PAGE + 1}", section.label, onClick = { editing = i })
    }
    SettingNote("Los cambios se ven al momento en la barra. Las posiciones 1 a 4 son la primera página y las 5 a 8 la segunda, que se ve deslizando los iconos de la barra; si las 5 a 8 están en «Nada», solo hay la primera. Con «Nada», esa posición queda vacía. Identificar canción puede estar en Buscar, como un botón arriba, o en la barra, en una de las posiciones. La app se abre en la primera sección (Identificar canción se abre siempre encima de otra). El perfil, con tu foto, está siempre al final. Si se pierde la conexión con Jellyfin, la barra muestra «Sin conexión», Radio y Perfil hasta que vuelva.")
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
fun PlayerStyleSetting(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text("Estilo", style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            "Cómo se ven el reproductor y las páginas de álbum, artista y playlist en el móvil y la tablet.",
            style = MaterialTheme.typography.bodySmall,
            color = Sonora.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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

/** A tiny player in [style]: the cover, the title lines and the play button, drawn (no real cover needed). */
@Composable
private fun PlayerStyleMiniature(style: com.rubengb.kalena.data.settings.PlayerStyle) {
    val cover = Brush.linearGradient(listOf(Color(0xFFE0607A), Color(0xFF7A4AB0), Color(0xFF2E6AA7)))
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp)) {
        val w = maxWidth
        when (style) {
            com.rubengb.kalena.data.settings.PlayerStyle.GALAXY -> {
                com.rubengb.kalena.ui.theme.GalaxyBackdrop(
                    listOf(Color(0xFF2E6AA7), Color(0xFF904588), Color(0xFF2D9DA8)),
                    com.rubengb.kalena.ui.theme.GalaxyLayout.PHONE,
                    motion = false,
                )
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp)
                        .size(w * 0.56f)
                        .androidxShadow()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                        .background(cover),
                )
            }
            com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE -> {
                // The square cover over its own colours, blurred and darkened (as the player since
                // 2.33.0: no cover across the whole screen any more).
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(listOf(Color(0xFF6A2E46), Color(0xFF3C2560), Color(0xFF1E3552))),
                    ),
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp)
                        .size(w * 0.56f)
                        .androidxShadow()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                        .background(cover),
                )
            }
        }
        // Title, artist and the play button.
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(w * 0.5f).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)))
            Spacer(Modifier.height(4.dp))
            Box(Modifier.width(w * 0.32f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.size(16.dp).clip(CircleShape).background(Color.White))
        }
    }
}

private fun Modifier.androidxShadow(): Modifier =
    this.then(Modifier.shadow(8.dp, androidx.compose.foundation.shape.RoundedCornerShape(6.dp)))
