package com.rubengb.kalena.ui.settings

import com.rubengb.kalena.ui.material.chosen
import com.rubengb.kalena.ui.material.onChosen

import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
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
import com.rubengb.kalena.ui.components.StyleTextButton as TextButton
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
import androidx.compose.ui.platform.testTag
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
        text = if (Sonora.visual.material) {
            {
                MaterialApplePhotosBody(
                    kinds = kinds, onKind = { k -> kinds = if (k in kinds) kinds - k else kinds + k },
                    who = who, onWho = { who = it },
                    query = query, onQuery = { query = it },
                    artists = artists, chosen = chosen,
                    onArtist = { id -> chosen = if (id in chosen) chosen - id else chosen + id },
                )
            }
        } else {
          {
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
          }
        },
        confirmButton = {
            val start = {
                onStart(
                    kinds,
                    when (who) {
                        0 -> ArtistPhotos.Who.WithoutPhoto
                        1 -> ArtistPhotos.Who.All
                        else -> ArtistPhotos.Who.Chosen(chosen)
                    },
                )
            }
            if (Sonora.visual.material) {
                androidx.compose.material3.Button(onClick = start, enabled = ready, shapes = androidx.compose.material3.ButtonDefaults.shapes(), modifier = Modifier.testTag("apple_photos_start")) { Text("Cambiar") }
            } else TextButton(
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

/**
 * Rubén, 17-dic («feas y sosas… más bonita visualmente y más intuitivas»), Material 3 Expressive:
 * what to change as three joined tiles that light up, whose as grouped blocks (the chosen one
 * coloured, with a tick), the search as a pill and the warning in a card. Galaxy keeps its ticks.
 */
@Composable
internal fun MaterialApplePhotosBody(
    kinds: Set<ApplePicture>,
    onKind: (ApplePicture) -> Unit,
    who: Int,
    onWho: (Int) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    artists: List<Artist>?,
    chosen: Set<String>,
    onArtist: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("Se guardan en el servidor.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        Text("Qué cambiar", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        Spacer(Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
            val all = ApplePicture.entries
            all.forEachIndexed { i, k ->
                val on = k in kinds
                // Pressed: wider, squeezed, inner corners rounded up (the button group's); the tick pops in.
                val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val press = com.rubengb.kalena.ui.material.pressAmount(source)
                val shape = com.rubengb.kalena.ui.material.groupedShape(i == 0, i == all.lastIndex, press, vertical = false)
                val bg by androidx.compose.animation.animateColorAsState(if (on) scheme.primaryContainer else scheme.surfaceContainerHighest, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "kind")
                val fg = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                Column(
                    Modifier.weight(1f + 0.2f * press).heightIn(min = 96.dp).squeeze(press)
                        .clip(shape).background(bg)
                        .toggleable(value = on, interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Checkbox) { onKind(k) }
                        .testTag("apple_kind_${k.name}")
                        .padding(horizontal = 6.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    com.rubengb.kalena.ui.material.PopSymbol(if (on) "check_circle" else when (k) { ApplePicture.PHOTO -> "person"; ApplePicture.WIDE -> "image"; ApplePicture.LOGO -> "text_fields" }, tint = fg)
                    Spacer(Modifier.padding(top = 6.dp))
                    Text(
                        when (k) { ApplePicture.PHOTO -> "Foto"; ApplePicture.WIDE -> "Fondo ancho"; ApplePicture.LOGO -> "Logo" },
                        style = MaterialTheme.typography.labelLarge, color = fg,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.padding(top = 16.dp))
        Text("A quién", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        Spacer(Modifier.padding(top = 8.dp))
        val options = listOf(
            Triple("Solo los que les falta", "Sin foto o sin logo de Apple", "person"),
            Triple("Todos los artistas", "Cambia también los que ya tienen", "group"),
            Triple("Elegir artistas", "Tú dices cuáles", "search"),
        )
        Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
            options.forEachIndexed { i, (title, summary, icon) ->
                val on = who == i
                val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val press = com.rubengb.kalena.ui.material.pressAmount(source)
                val shape = com.rubengb.kalena.ui.material.groupedShape(i == 0, i == options.lastIndex, press)
                val bg by androidx.compose.animation.animateColorAsState(if (on) scheme.chosen else scheme.surfaceContainerHighest, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "who")
                val fg = if (on) scheme.onChosen else scheme.onSurface
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).squeeze(press, 0.98f)
                        .clip(shape).background(bg)
                        .selectable(selected = on, interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.RadioButton) { onWho(i) }
                        .testTag("apple_who_$i")
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.rubengb.kalena.ui.material.MSym(icon, tint = if (on) fg else scheme.onSurfaceVariant)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodyLarge, color = fg)
                        Text(summary, style = MaterialTheme.typography.bodySmall, color = if (on) fg.copy(alpha = 0.8f) else scheme.onSurfaceVariant)
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        on,
                        enter = androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.3f) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
                        exit = androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), targetScale = 0.3f) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
                    ) { com.rubengb.kalena.ui.material.MSym("check", tint = fg) }
                }
            }
        }
        // «Elegir artistas» grows in under the options instead of appearing at once.
        com.rubengb.kalena.ui.material.GrowIn(who == 2) {
          Column {
            Spacer(Modifier.padding(top = 10.dp))
            androidx.compose.material3.TextField(
                query, onQuery,
                placeholder = { Text("Buscar artista") },
                leadingIcon = { com.rubengb.kalena.ui.material.MSym("search", tint = scheme.onSurfaceVariant) },
                singleLine = true,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                colors = androidx.compose.material3.TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainerHighest, unfocusedContainerColor = scheme.surfaceContainerHighest,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            val list = artists
            if (list == null) {
                com.rubengb.kalena.ui.components.Spinner(Modifier.padding(16.dp))
            } else {
                val shown = list.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                com.rubengb.kalena.ui.material.GrowIn(chosen.isNotEmpty()) {
                    // The count rolls to its new number.
                    var last by remember { androidx.compose.runtime.mutableIntStateOf(chosen.size) }
                    val up = chosen.size >= last
                    androidx.compose.runtime.SideEffect { last = chosen.size }
                    com.rubengb.kalena.ui.material.RollingText(
                        if (chosen.size == 1) "1 artista elegido" else "${chosen.size} artistas elegidos", up,
                        MaterialTheme.typography.labelMedium, scheme.primary, Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 6.dp)) {
                    items(shown, key = { it.id }) { a ->
                        val on = a.id in chosen
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                .background(if (on) scheme.chosen else androidx.compose.ui.graphics.Color.Transparent)
                                .toggleable(value = on, role = Role.Checkbox) { onArtist(a.id) }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(a.name, color = if (on) scheme.onChosen else scheme.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
                            com.rubengb.kalena.ui.material.PopSymbol(if (on) "check_circle" else "add_circle_outline", tint = if (on) scheme.onChosen else scheme.onSurfaceVariant)
                        }
                    }
                }
            }
          }
        }
        Spacer(Modifier.padding(top = 16.dp))
        Row(
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHighest).padding(14.dp),
        ) {
            com.rubengb.kalena.ui.material.MSym("info", tint = scheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                "Solo cambia los artistas que se llaman igual en Apple Music y tienen allí alguno de sus álbumes. " +
                    "Lo que se cambie no se puede recuperar desde Kalena. Con muchos artistas tarda un rato; puedes seguir usando Kalena mientras.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
        }
    }
}

