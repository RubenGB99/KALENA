package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.fonts.LyricsFontSlot
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.LocalLyricsFamilies
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.lyricsStyle
import kotlinx.coroutines.launch

/**
 * «Tipografía de las letras» (2.20.0, Rubén): a font file from the device for the big lyrics and
 * another for the small ones (the preview under the cover and the background vocals). Without
 * them, the fonts that come with Kalena (Inter Display and Inter). Apart from the app's own
 * «Tipografía» (Estilo y tema): its own files and folder, and neither changes the other.
 */
@Composable
fun LyricsFontSetting(enabled: Boolean) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val fonts by container.lyricsFonts.fonts.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(LyricsFontSlot.BIG) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val slot = choosing
        scope.launch {
            if (!container.lyricsFonts.import(slot, uri)) messenger.show("Ese archivo no es una fuente que se pueda usar (.ttf u .otf)")
        }
    }
    val value = if (fonts.big == null && fonts.small == null) "Inter (incluida)"
    else "Grande: ${fonts.big?.name ?: "Inter Display"} · Pequeña: ${fonts.small?.name ?: "Inter"}"
    SettingClick("Tipografía de las letras", value, onClick = { open = true }, subtitle = "Solo para las letras; el resto de Kalena usa la de Diseño.", enabled = enabled)
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("text_fields") } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Tipografía de las letras") },
        text = if (Sonora.visual.material) {
            {
                MaterialLyricsFontBody(
                    nameOf = { slot -> fonts[slot]?.name },
                    onPick = { slot -> choosing = slot; picker.launch(arrayOf("*/*")) },
                    onRemove = { slot -> scope.launch { container.lyricsFonts.remove(slot) } },
                )
            }
        } else { {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val families = LocalLyricsFamilies.current
                LyricsFontSlot.entries.forEach { slot ->
                    val big = slot == LyricsFontSlot.BIG
                    val chosen = fonts[slot]
                    Text(
                        if (big) "Letra grande" else "Letra pequeña",
                        style = MaterialTheme.typography.labelLarge,
                        color = Sonora.colors.textSecondary,
                        modifier = Modifier.padding(top = if (big) 0.dp else 16.dp),
                    )
                    Text(
                        if (big) "La letra completa" else "La vista previa bajo la portada y los coros",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                    )
                    // A sample in the font itself, at the size it is used.
                    Text(
                        "A never-ending midnight sun",
                        style = lyricsStyle(
                            TextStyle(fontSize = if (big) 24.sp else 16.sp, fontWeight = if (big) FontWeight.ExtraBold else FontWeight.Bold),
                            families,
                        ),
                        color = Sonora.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                    Text(
                        chosen?.name ?: if (big) "Inter Display (incluida)" else "Inter (incluida)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row {
                        TextButton(onClick = {
                            choosing = slot
                            // Any type: Android gives .otf files the type of an OpenOffice formula
                            // template, so a list of font types left them greyed out (Rubén, 15-oct).
                            // Kalena checks the file itself.
                            picker.launch(arrayOf("*/*"))
                        }) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Elegir archivo…")
                        }
                        if (chosen != null) {
                            TextButton(onClick = { scope.launch { container.lyricsFonts.remove(slot) } }) {
                                Icon(Icons.Rounded.Close, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Quitar")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Un archivo .ttf u .otf para cada una, mejor en negrita. Se guardan solo en este dispositivo. " +
                        "Solo cambia las letras: la tipografía del resto de Kalena (Diseño → Tipografía) y sus fuentes importadas no se tocan, ni al revés. " +
                        "Sin archivos, Kalena usa Inter, una fuente libre (SIL Open Font License) muy parecida a la de Apple Music.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textTertiary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } },
    )
}

/**
 * Material 3 Expressive (Rubén, 17-dic, «feas y sosas… más intuitivas»): each font in a block of
 * its own with the sample big, its buttons tonal, and the note in a card.
 */
@Composable
internal fun MaterialLyricsFontBody(nameOf: (LyricsFontSlot) -> String?, onPick: (LyricsFontSlot) -> Unit, onRemove: (LyricsFontSlot) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val families = LocalLyricsFamilies.current
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
        LyricsFontSlot.entries.forEachIndexed { k, slot ->
            val big = slot == LyricsFontSlot.BIG
            val chosen = nameOf(slot)
            Column(
                Modifier.fillMaxWidth().clip(com.rubengb.kalena.ui.material.groupedShape(k == 0, k == LyricsFontSlot.entries.lastIndex, 0f))
                    .background(scheme.surfaceContainerHighest).padding(16.dp),
            ) {
                Text(if (big) "Letra grande" else "Letra pequeña", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                Text(if (big) "La letra completa" else "La vista previa bajo la portada y los coros", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text(
                    "A never-ending midnight sun",
                    style = lyricsStyle(TextStyle(fontSize = if (big) 24.sp else 16.sp, fontWeight = if (big) FontWeight.ExtraBold else FontWeight.Bold), families),
                    color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                Text(chosen ?: if (big) "Inter Display (incluida)" else "Inter (incluida)", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilledTonalButton(onClick = { onPick(slot) }, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Elegir archivo…")
                    }
                    com.rubengb.kalena.ui.material.GrowIn(chosen != null) {
                        androidx.compose.material3.OutlinedButton(onClick = { onRemove(slot) }, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Quitar")
                        }
                    }
                }
            }
        }
        com.rubengb.kalena.ui.material.MaterialDialogNote(
            "Un archivo .ttf u .otf para cada una, mejor en negrita. Solo en este dispositivo y solo para las letras. Sin archivos, Inter, una fuente libre muy parecida a la de Apple Music.",
            Modifier.padding(top = 12.dp),
        )
    }
}
