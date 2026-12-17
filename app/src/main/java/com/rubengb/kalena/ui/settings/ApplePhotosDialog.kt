package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.artwork.ArtistPhotos
import com.rubengb.kalena.data.settings.ApplePicture
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.ui.theme.Sonora

/**
 * «Fotos y logos de Apple Music» (Jorge's note of 16-oct, point 11): what to change (the photo,
 * the wide background picture and the logo, all ticked at first) and whose (only the artists
 * without a photo, all of them, or the ones chosen from a list with a search). The ticks are kept:
 * «Mantener al día con Apple Music» puts in only those kinds too.
 */
@Composable
fun ApplePhotosDialog(
    initial: Set<ApplePicture>,
    loadArtists: suspend () -> List<Artist>,
    onStart: (Set<ApplePicture>, ArtistPhotos.Who) -> Unit,
    onDismiss: () -> Unit,
) {
    var kinds by remember { mutableStateOf(initial) }
    var who by remember { mutableStateOf(0) }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var artists by remember { mutableStateOf<List<Artist>?>(null) }
    var query by remember { mutableStateOf("") }
    if (who == 2) LaunchedEffect(Unit) { if (artists == null) artists = runCatching { loadArtists() }.getOrDefault(emptyList()) }
    val ready = kinds.isNotEmpty() && (who != 2 || chosen.isNotEmpty())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fotos y logos de Apple Music") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Qué cambiar", style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary)
                ApplePicture.entries.forEach { k ->
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { kinds = if (k in kinds) kinds - k else kinds + k },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = k in kinds, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(k.label, color = Sonora.colors.textPrimary)
                    }
                }
                Spacer(Modifier.padding(top = 8.dp))
                Text("A quién", style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary)
                listOf(
                    // Galaxy's words as they were (Jorge's style; independent review, 15-nov).
                    if (Sonora.visual.material) "Solo los que les falta (foto o logo de Apple)" else "Solo los artistas sin foto",
                    "Todos los artistas",
                    "Elegir artistas",
                ).forEachIndexed { i, label ->
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { who = i },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = who == i, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = Sonora.colors.textPrimary)
                    }
                }
                if (who == 2) {
                    OutlinedTextField(query, { query = it }, placeholder = { Text("Buscar artista") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val list = artists
                    if (list == null) {
                        com.rubengb.kalena.ui.components.Spinner(Modifier.padding(16.dp))
                    } else {
                        val shown = list.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                        LazyColumn(Modifier.heightIn(max = 260.dp)) {
                            items(shown, key = { it.id }) { a ->
                                Row(
                                    Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { chosen = if (a.id in chosen) chosen - a.id else chosen + a.id },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = a.id in chosen, onCheckedChange = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(a.name, color = Sonora.colors.textPrimary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.padding(top = 8.dp))
                Text(
                    "Solo los artistas con el mismo nombre y alguno de sus álbumes en Apple Music; los demás se quedan igual. " +
                        "Lo que se cambie no se puede recuperar desde Kalena. Tarda un rato con muchos artistas; puedes seguir usando Kalena mientras.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = ready,
                onClick = {
                    onStart(
                        kinds,
                        when (who) {
                            0 -> ArtistPhotos.Who.WithoutPhoto
                            1 -> ArtistPhotos.Who.All
                            else -> ArtistPhotos.Who.Chosen(chosen)
                        },
                    )
                },
            ) { Text("Cambiar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
