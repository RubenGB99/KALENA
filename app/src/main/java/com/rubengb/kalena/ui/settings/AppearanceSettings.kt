package com.rubengb.kalena.ui.settings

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
    val current = if (material) s.materialPalette.let { if (it == AccentPalette.ARTWORK) AccentPalette.KALENA else it } else s.palette
    SettingFocusTarget("Paleta de colores") {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text("Paleta de colores", style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            if (material) "Los colores de las pantallas sin portada propia (Inicio, Buscar, Biblioteca, Ajustes…). Los álbumes, artistas, playlists y el reproductor toman los de su imagen." else "Colores de acento, degradados y fondos animados.",
            style = MaterialTheme.typography.bodySmall,
            color = Sonora.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(AccentPalette.entries.filter { (it != AccentPalette.WALLPAPER || android.os.Build.VERSION.SDK_INT >= 31) && !(material && it == AccentPalette.ARTWORK) }) { palette ->
                val colors = when (palette) {
                    AccentPalette.CUSTOM -> s.customColors
                    else -> palette.colors
                }.map { Color(it) }
                val selected = current == palette
                Column(
                    Modifier
                        .width(72.dp)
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
fun PlayerStyleSetting(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) = SettingFocusTarget("Estilo") {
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
