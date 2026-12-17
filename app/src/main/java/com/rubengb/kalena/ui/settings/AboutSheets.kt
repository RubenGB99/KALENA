package com.rubengb.kalena.ui.settings

import com.rubengb.kalena.ui.material.riseIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Ajustes → Acerca de: what Kalena is (the text shown above its rows). */
const val ABOUT_DESCRIPTION =
    "Kalena es un reproductor de música para tu biblioteca de Jellyfin. Tu música, en tu servidor, " +
        "con letras sincronizadas, mezclas hechas con lo que ya tienes y descargas para escuchar sin " +
        "conexión. Pensada para móvil, tablet y coche."

/** «Créditos»: who makes Kalena, the mood illustrations and the services it relies on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsSheet(onDismiss: () -> Unit) {
    com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, com.rubengb.kalena.ui.components.SheetHeader.Plain(androidx.compose.material.icons.Icons.Rounded.Info, "Créditos")) {
        if (Sonora.visual.material) {
            // Material 3 Expressive (17-dic): each credit a block with its own symbol.
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)) {
                MaterialCredit("person", "Autores", "RubenGB y JorgeLion", first = true, index = 0)
                MaterialCredit("library_music", "Jellyfin", "El servidor multimedia libre donde vive tu música (jellyfin.org).", index = 1)
                MaterialCredit("graphic_eq", "Shazam", "Reconoce las canciones en «Identificar canción». La huella de la grabación se calcula en el móvil como hacen SongRec y shazamio (licencia MIT); solo se envía esa huella.", last = true, index = 2)
            }
            return@KalenaSheet
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            if (!com.rubengb.kalena.ui.components.LocalSheetTinted.current) SheetTitle("Créditos")
            Credit("Autores", "RubenGB y JorgeLion")
            Credit("Jellyfin", "El servidor multimedia libre donde vive tu música (jellyfin.org).")
            Credit("Shazam", "Reconoce las canciones en «Identificar canción». La huella de la grabación se calcula en el móvil como hacen SongRec y shazamio (licencia MIT); solo se envía esa huella.")
        }
    }
}

@Serializable
private data class OssLicense(val name: String, val url: String? = null)

@Serializable
private data class OssLibrary(val name: String, val id: String, val version: String, val licenses: List<OssLicense> = emptyList())

/**
 * «Licencias»: every open-source library inside Kalena with its licence. The list is generated
 * from the app's dependencies when it is built (Gradle task `generateLicenses`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var libraries by remember { mutableStateOf<List<OssLibrary>?>(null) }
    LaunchedEffect(Unit) {
        libraries = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("kalena-licenses.json").bufferedReader().use {
                    Json { ignoreUnknownKeys = true }.decodeFromString(ListSerializer(OssLibrary.serializer()), it.readText())
                }
            }.getOrDefault(emptyList())
        }
    }
    com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, com.rubengb.kalena.ui.components.SheetHeader.Plain(androidx.compose.material.icons.Icons.Rounded.Description, "Licencias")) {
        val tinted = com.rubengb.kalena.ui.components.LocalSheetTinted.current
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            item {
                if (!tinted) SheetTitle("Licencias")
                Text(
                    "Kalena usa estas bibliotecas de código abierto. Gracias a quienes las hacen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Sonora.colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
            }
            items(libraries.orEmpty(), key = { it.id }) { lib ->
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(lib.name, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary)
                    Text("${lib.id} · ${lib.version}", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
                    Text(
                        lib.licenses.joinToString(" · ") { it.name }.ifEmpty { "Licencia indicada en su proyecto" },
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textSecondary,
                    )
                }
                HorizontalDivider(color = Sonora.colors.divider)
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = Sonora.colors.textPrimary,
        modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
    )
}

@Composable
private fun Credit(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary)
    }
}

@Composable
private fun MaterialCredit(icon: String, title: String, text: String, first: Boolean = false, last: Boolean = false, index: Int = 0) {
    val scheme = MaterialTheme.colorScheme
    val big = 24.dp
    val small = 6.dp
    androidx.compose.foundation.layout.Row(
        // Material 3 Expressive: the blocks arrive one after another.
        Modifier.riseIn(index).fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = if (first) big else small, topEnd = if (first) big else small, bottomStart = if (last) big else small, bottomEnd = if (last) big else small))
            .background(scheme.surfaceContainerHigh).padding(16.dp),
    ) {
        androidx.compose.foundation.layout.Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(scheme.primaryContainer), contentAlignment = androidx.compose.ui.Alignment.Center) {
            com.rubengb.kalena.ui.material.MSym(icon, tint = scheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}
