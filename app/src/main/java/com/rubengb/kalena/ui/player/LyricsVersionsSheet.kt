package com.rubengb.kalena.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.LyricsVersions
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ListSkeleton
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * «Versión de la letra» (Rubén, 13-oct): every version of this song's lyrics, from each place
 * (Apple Music, its backup, the community's by syllables, QQ Music or Musixmatch, KuGou,
 * LRCLIB, the one in Jellyfin), with how finely it is timed, how many lines and how it starts.
 * The one picked stays for this song; «Automática» lets Kalena choose again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsVersionsSheet(song: Song, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    var versions by remember(song.id) { mutableStateOf<LyricsVersions?>(null) }
    var failed by remember(song.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        versions = try {
            container.lyrics.versions(song)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            null
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.rubengb.kalena.ui.theme.frostedSurface(Sonora.colors)) {
        com.rubengb.kalena.ui.theme.FrostedBackdrop()
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp).verticalScroll(rememberScrollState())) {
            Text("Versión de la letra", style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 20.dp))
            Text(
                "Elige la que te convenza para esta canción; se queda así. «Automática» deja que Kalena elija (siempre la de Apple Music si existe).",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
                fontWeight = Sonora.lightWeight,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            val v = versions
            when {
                v == null && !failed -> ListSkeleton(rows = 4)
                v == null -> Text("No se han podido buscar las versiones. Comprueba la conexión.", color = Sonora.colors.textSecondary, fontWeight = Sonora.lightWeight, modifier = Modifier.padding(20.dp))
                else -> {
                    VersionRow(
                        title = "Automática",
                        detail = "Kalena elige la mejor",
                        preview = null,
                        selected = !v.chosen,
                        auto = true,
                        enabled = !busy,
                    ) {
                        busy = true
                        scope.launch {
                            container.lyrics.chooseAutomatic(song)
                            messenger.show("Letra automática")
                            onDismiss()
                        }
                    }
                    if (v.all.isEmpty()) {
                        Text("No hay otras versiones de esta canción.", color = Sonora.colors.textSecondary, fontWeight = Sonora.lightWeight, modifier = Modifier.padding(20.dp))
                    }
                    v.all.forEach { l ->
                        VersionRow(
                            title = providerName(l),
                            detail = "${levelName(l)} · ${l.lines.count { it.text.isNotBlank() }} líneas",
                            preview = l.lines.filter { it.text.isNotBlank() }.take(2).joinToString("\n") { it.text },
                            selected = v.chosen && v.shown != null && l.source == v.shown.source && Lyrics.sameText(l, v.shown),
                            auto = false,
                            enabled = !busy,
                        ) {
                            busy = true
                            scope.launch {
                                val note = container.lyrics.choose(song, l)
                                messenger.show(note ?: "Letra cambiada: ${providerName(l)}")
                                onDismiss()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionRow(title: String, detail: String, preview: String?, selected: Boolean, auto: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            when {
                selected -> Icons.Rounded.CheckCircle
                auto -> Icons.Rounded.AutoAwesome
                else -> Icons.Rounded.RadioButtonUnchecked
            },
            contentDescription = if (selected) "Elegida" else null,
            tint = if (selected) Sonora.colors.accent else Sonora.colors.textSecondary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.accent)
            if (!preview.isNullOrBlank()) {
                Text(preview, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, fontWeight = Sonora.lightFor(preview), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** Where a version comes from, in words. */
internal fun providerName(l: Lyrics): String {
    val s = l.source
    return when {
        s.startsWith("Apple Music · PaxSenix") -> "Apple Music (otra copia)"
        s.startsWith("Apple Music") -> "Apple Music"
        s.startsWith("AMLL") -> "Comunidad AMLL (por sílabas)"
        s == "KuGou" -> "KuGou"
        s == "LRCLIB" -> "LRCLIB"
        s.startsWith("Jellyfin") -> "La guardada en Jellyfin"
        s.contains(" · LyricsPlus") -> s.substringBefore(" · LyricsPlus")
        else -> s
    }
}

/** How finely a version is timed, in words. */
internal fun levelName(l: Lyrics): String = when (l.level) {
    Lyrics.SYLLABLE_LEVEL -> "Por sílabas"
    Lyrics.WORD_LEVEL -> "Palabra a palabra"
    Lyrics.LINE_LEVEL -> "Por líneas"
    else -> "Solo texto"
}
