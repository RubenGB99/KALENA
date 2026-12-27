package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.lyrics.LyricsUpgrade
import com.rubengb.kalena.data.lyrics.LyricsUpgradeWorker
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * «Mejorar todas las letras» in Ajustes → Letras (3.1.3): the button, then its progress with
 * «Pausar» / «Continuar», and nothing once every song is done (the new ones are done by themselves).
 * Only where it can do something: lyrics from the internet and «Guardar en Jellyfin» on, and a
 * user who may save lyrics in Jellyfin.
 */
@Composable
fun LyricsUpgradeSetting(onlineLyrics: Boolean, saveInJellyfin: Boolean) {
    val container = LocalAppContainer.current
    val upgrade = container.lyricsUpgrade
    LaunchedEffect(Unit) { upgrade.load() }
    val status by upgrade.status.collectAsStateWithLifecycle()
    val may by produceState<Boolean?>(null) { value = container.lyrics.maySaveInJellyfin() }
    if (!onlineLyrics || !saveInJellyfin || may != true) return
    LyricsUpgradeGroup(status, container = { upgrade })
}

/** The group itself, for a [status] (the pictures of the tests draw it with any). */
@Composable
internal fun LyricsUpgradeGroup(status: LyricsUpgrade.Status, container: () -> LyricsUpgrade?) {
    // The songs that could not be reviewed, to review them by hand (also once all is done).
    if (status.gaveUpIds.isNotEmpty()) {
        val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
        SettingsGroup("Sin poder revisar") {
            SettingClick(
                if (status.gaveUpIds.size == 1) "1 canción" else "${number(status.gaveUpIds.size)} canciones",
                null,
                subtitle = "Sin letra. Toca para verlas.",
                symbol = "error_outline",
                onClick = { navigator.openSettings(LYRICS_REVIEW_PAGE) },
            )
        }
    }
    if (status.finished) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    SettingsGroup("Toda la biblioteca") {
        if (!status.started) {
            val begin: () -> Unit = {
                scope.launch {
                    container()?.start()
                    LyricsUpgradeWorker.start(context)
                }
            }
            val material = Sonora.visual.material
            SettingFocusTarget("Mejorar todas las letras") {
                Line(
                    "Mejorar todas las letras",
                    "Pone a cada canción la letra de lrc.red y la guarda en Jellyfin, poco a poco y con Wi-Fi. Las que editaste a mano solo cambian por una sincronizada por sílabas.",
                    onClick = if (material) null else begin,
                )
            }
            if (material) Action("Empezar", "auto_awesome", filled = true, onClick = begin)
            return@SettingsGroup
        }
        val counted = status.total > 0
        val line = when {
            !counted -> "Contando las canciones…"
            else -> "${number(status.done)} de ${number(status.total)} canciones · ${number(status.saved)} mejoradas" +
                // Songs that could not be asked even after trying again (left as they were).
                if (status.gaveUpIds.isNotEmpty()) " · ${number(status.gaveUpIds.size)} sin poder revisar" else ""
        }
        Line(
            if (status.paused) "Mejora de letras en pausa" else "Mejorando las letras",
            line + if (status.paused) "" else "\nSigue aunque cierres Kalena, con Wi-Fi.",
        )
        val p = if (counted) status.done.toFloat() / status.total else 0f
        val color = if (Sonora.visual.material) MaterialTheme.colorScheme.primary else Sonora.colors.accent
        val track = if (Sonora.visual.material) MaterialTheme.colorScheme.surfaceContainerHighest else Sonora.colors.textPrimary.copy(alpha = 0.12f)
        com.rubengb.kalena.ui.components.LineProgress(
            progress = { p },
            color = color,
            trackColor = track,
            stopDot = false,
            modifier = Modifier.fillMaxWidth().padding(start = if (Sonora.visual.material) com.rubengb.kalena.ui.material.SettingLineText else 16.dp, end = if (Sonora.visual.material) 12.dp else 16.dp, top = 4.dp, bottom = 4.dp).semantics { contentDescription = line },
        )
        Action(
            if (status.paused) "Continuar" else "Pausar",
            if (status.paused) "play_arrow" else "pause",
            filled = false,
            onClick = {
                scope.launch {
                    val c = container() ?: return@launch
                    if (status.paused) { c.pause(false); LyricsUpgradeWorker.start(context) }
                    else { c.pause(true); LyricsUpgradeWorker.stop(context) }
                }
            },
        )
    }
}

/** Material: a button under the text (tonal or [filled]); Galaxy: a row in the accent colour. */
@Composable
private fun Action(text: String, icon: String, filled: Boolean, onClick: () -> Unit) {
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialButton(
            text, icon, filled = filled, onClick = onClick, height = 48.dp,
            modifier = Modifier.padding(start = com.rubengb.kalena.ui.material.SettingLineText, end = 12.dp, top = 4.dp, bottom = 12.dp),
        )
    } else Line(text, null, accent = true, onClick = onClick)
}

/** A row of the group: a title and its explanation in full (Ajustes' rows cut it at two lines); tappable with [onClick]. */
@Composable
private fun Line(title: String, summary: String?, accent: Boolean = false, onClick: (() -> Unit)? = null) {
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialSettingLine(title, "auto_awesome", under = summary, modifier = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
        return
    }
    Column(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (accent) Sonora.colors.accent else Sonora.colors.textPrimary)
        if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
    }
}

/** Ajustes' key of the page of songs that could not be reviewed. */
const val LYRICS_REVIEW_PAGE = "LYRICS_REVIEW"

/**
 * The songs whose lyrics «Mejorar todas las letras» could not look for (3.1.7, Rubén, 11-nov,
 * 10:50-10:51: «mostrar qué canciones son» to review them by hand): each with its menu (Versión de la
 * letra, Editar letra…), a ✓ to take it off the list once reviewed, and «Intentar otra vez».
 */
@Composable
fun LyricsReviewPage(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    /** The songs as if loaded (pictures of the page in the tests). */
    shown: List<com.rubengb.kalena.domain.model.Song>? = null,
) {
    val container = LocalAppContainer.current
    val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
    val upgrade = container.lyricsUpgrade
    LaunchedEffect(Unit) { upgrade.load() }
    val status by upgrade.status.collectAsStateWithLifecycle()
    val ids = status.gaveUpIds
    // The songs, from Jellyfin (in the order they were left; those no longer in the library, out).
    val songs by produceState<List<com.rubengb.kalena.domain.model.Song>?>(null, ids) {
        value = shown ?: runCatching { container.library.songsByIds(ids) }.getOrNull() ?: emptyList()
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheetSong by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.rubengb.kalena.domain.model.Song?>(null) }
    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        val list = songs
        Text(
            "Kalena no pudo buscar la letra de estas canciones. Tócala para escucharla; en su menú tienes «Editar letra». Con ✓ la quitas de la lista.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (Sonora.visual.material) MaterialTheme.colorScheme.onSurfaceVariant else Sonora.colors.textSecondary,
            modifier = Modifier.padding(horizontal = if (Sonora.visual.material) 4.dp else 20.dp, vertical = 8.dp),
        )
        when {
            list == null -> Unit
            list.isEmpty() -> Text(
                "No queda ninguna.", style = MaterialTheme.typography.bodyLarge,
                color = if (Sonora.visual.material) MaterialTheme.colorScheme.onSurface else Sonora.colors.textPrimary,
                modifier = Modifier.padding(horizontal = if (Sonora.visual.material) 4.dp else 20.dp, vertical = 16.dp),
            )
            else -> list.forEachIndexed { i, song ->
                val play = { container.player.play(list, i, com.rubengb.kalena.domain.model.PlaybackContext(com.rubengb.kalena.domain.model.ContextType.SEARCH, title = "Sin poder revisar")) }
                val done: () -> Unit = { scope.launch { upgrade.reviewed(song.id) } }
                if (Sonora.visual.material) {
                    com.rubengb.kalena.ui.material.MaterialSongRow(
                        song, song.artistLine, current = false, onPlay = play,
                        trailing = { com.rubengb.kalena.ui.material.IconButton48("check", "Revisada", onClick = done) },
                    )
                } else {
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        com.rubengb.kalena.ui.components.SongRow(song, onClick = play, onMore = { sheetSong = song }, modifier = Modifier.weight(1f))
                        androidx.compose.material3.IconButton(onClick = done) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Check, contentDescription = "Revisada", tint = Sonora.colors.accent)
                        }
                    }
                }
            }
        }
        if (!list.isNullOrEmpty()) {
            val again: () -> Unit = { scope.launch { upgrade.retry(); LyricsUpgradeWorker.start(context) } }
            // In line with the rows (the page has its own margin).
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialButton("Intentar otra vez", "refresh", filled = false, onClick = again, height = 48.dp, modifier = Modifier.padding(top = 12.dp))
            else Action("Intentar otra vez", "refresh", filled = false, onClick = again)
        }
    }
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialSettingsPage("Sin poder revisar", contentPadding, onBack = navigator::back, body = body)
    } else {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().statusBarsPadding()) {
            SettingsTopBar("Sin poder revisar", onBack = navigator::back)
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp),
                content = body,
            )
        }
        sheetSong?.let { com.rubengb.kalena.ui.components.SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    }
}

private fun number(n: Int): String = "%,d".format(n).replace(',', '.')
