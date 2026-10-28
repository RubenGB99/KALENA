package com.rubengb.kalena.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.artwork.AlbumGenre
import com.rubengb.kalena.ui.components.KalenaSheet
import com.rubengb.kalena.ui.components.SheetHeader
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * An album's genre for Buscar, chosen by hand (Rubén, 28-oct: «permite editar los géneros, tengo
 * muy pocos en Buscar»): one of those known or a new one, kept on the phone over Apple Music's
 * (Jellyfin is not changed). Buscar groups albums, so a song's genre is its album's.
 */
@Composable
fun AlbumGenreSheet(albumId: String, albumTitle: String, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val index by container.appleGenres.index.collectAsStateWithLifecycle()
    val current = index?.albums?.get(albumId)
    val known = remember(index) { container.appleGenres.knownGenres().filter { it != "Otros" } }
    var typed by remember { mutableStateOf("") }
    fun choose(genre: String?) {
        scope.launch {
            container.appleGenres.setGenre(listOf(albumId), genre)
            messenger.show(if (genre == null) "Género de Apple Music restablecido" else "Género: $genre")
        }
        onDismiss()
    }
    KalenaSheet(onDismiss, SheetHeader.Plain(Icons.Rounded.Sell, "Género", albumTitle)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    placeholder = { Text("Nuevo género") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (typed.isNotBlank()) choose(typed) }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { choose(typed) }, enabled = typed.isNotBlank()) { Text("Usar") }
            }
            if (current?.source == AlbumGenre.Source.USER) {
                GenreRow("Usar el de Apple Music", icon = Icons.Rounded.Restore, chosen = false) { choose(null) }
            }
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(known, key = { it }) { genre ->
                    GenreRow(genre, icon = null, chosen = genre == current?.genre) { choose(genre) }
                }
            }
        }
    }
}

@Composable
private fun GenreRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Sonora.colors.textSecondary)
            Spacer(Modifier.width(16.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
        if (chosen) Icon(Icons.Rounded.Check, contentDescription = "Elegido", tint = Sonora.colors.accent)
    }
}
