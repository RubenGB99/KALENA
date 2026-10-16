package com.rubengb.kalena.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import com.rubengb.kalena.data.settings.NavSection
import com.rubengb.kalena.ui.offline.formatBytes
import com.rubengb.kalena.core.pluralEs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.BuildConfig
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.network.EndpointPolicy
import com.rubengb.kalena.data.network.NetworkMode
import com.rubengb.kalena.data.network.VirtualHost
import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.data.settings.NormalizationMode
import com.rubengb.kalena.data.settings.StreamQuality
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.profile.connectionText
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch
import java.io.File

/**
 * Settings are grouped by category: the main screen lists the categories (with a short summary
 * of their current values) and each one opens its own screen with only the related options.
 */
enum class SettingsCategory(val title: String, val icon: ImageVector) {
    CONNECTION("Conexión", Icons.Rounded.Wifi),
    PLAYBACK("Reproducción", Icons.Rounded.PlayArrow),
    ADVANCED_AUDIO("Audio avanzado", Icons.Rounded.GraphicEq),
    CACHE("Caché y descargas", Icons.Rounded.DownloadDone),
    LYRICS("Letras", Icons.Rounded.FormatQuote),
    APPEARANCE("Apariencia", Icons.Rounded.Palette),
    PLAYER("Reproductor", Icons.Rounded.Album),
    NAV_BAR("Barra de navegación", Icons.Rounded.Dashboard),
    HOME("Pantalla de inicio", Icons.Rounded.Home),
    ABOUT("Acerca de", Icons.Rounded.Info);

    companion object {
        fun from(key: String?): SettingsCategory? = entries.firstOrNull { it.name == key }
    }
}

private enum class Dialog { NONE, ENDPOINTS, MODE, WIFI_Q, MOBILE_Q, NORMALIZATION, THEME, HOME_HEADER, SCREEN_MODE, PLAYLIST_NAMES, APPLE_PHOTOS, PLAYS_RESET, COLLABORATIONS, GEMINI_KEY }

@Composable
fun SettingsScreen(contentPadding: PaddingValues, category: String? = null) {
    val cat = SettingsCategory.from(category)
    if (cat == null) SettingsHome(contentPadding) else SettingsCategoryScreen(cat, contentPadding)
}

/** Header with back arrow, shared by the main screen and every category. */
@Composable
private fun SettingsHeader(title: String) {
    val navigator = LocalNavigator.current
    SettingsTopBar(title, onBack = navigator::back)
}

@Composable
private fun SettingsHome(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val s by container.settings.settings.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val open: (SettingsCategory) -> Unit = { navigator.openSettings(it.name) }
    val onOff: (Boolean) -> String = { if (it) "activada" else "desactivada" }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        SettingsHeader("Ajustes")
        SettingsGroup("General") {
            CategoryRow(SettingsCategory.CONNECTION, connectionText(connection), open); Divider()
            CategoryRow(
                SettingsCategory.PLAYBACK,
                "${s.wifiQuality.label} · Crossfade ${if (s.crossfadeEnabled) "${s.crossfadeSeconds} s" else "desactivado"}",
                open,
            ); Divider()
            CategoryRow(
                SettingsCategory.ADVANCED_AUDIO,
                "Ecualizador ${if (s.eqEnabled) "activado" else "desactivado"}${if (s.bitPerfect) " · Bit-perfect" else ""}",
                open,
            ); Divider()
            CategoryRow(
                SettingsCategory.CACHE,
                if (s.autoCacheEnabled) "Caché automática de ${cacheLabel(s.autoCacheLimitMb)} · descargas" else "Caché automática desactivada · descargas",
                open,
            ); Divider()
            CategoryRow(SettingsCategory.LYRICS, "Letras sin conexión ${onOff(s.lyricsCacheEnabled)}", open)
        }
        SettingsGroup("Personalización") {
            val modeLabel = s.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600).label
            CategoryRow(SettingsCategory.APPEARANCE, "$modeLabel · ${s.theme.label} · ${s.palette.label} · ${s.font.label}", open); Divider()
            CategoryRow(SettingsCategory.PLAYER, "${s.artworkMotion.label} · ${s.playerBackground.label}", open); Divider()
            CategoryRow(
                SettingsCategory.NAV_BAR,
                (NavSection.sanitize(s.navSlots).map { it.label } + "Identificar" + "Perfil").joinToString(" · "),
                open,
            ); Divider()
            CategoryRow(
                SettingsCategory.HOME,
                "${s.homeHeader.label} · ${s.homeSections.size} de ${com.rubengb.kalena.data.settings.HomeSection.entries.size} secciones",
                open,
            )
        }
        SettingsGroup("Información") {
            CategoryRow(SettingsCategory.ABOUT, "Versión ${BuildConfig.VERSION_NAME}", open)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = Sonora.colors.divider)

private fun cacheLabel(mb: Int) = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"

/** One category in the main list: icon, name, a summary of its current values and a chevron. */
@Composable
private fun CategoryRow(category: SettingsCategory, summary: String, onOpen: (SettingsCategory) -> Unit) {
    val colors = Sonora.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpen(category) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(category.icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(category.title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun SettingsCategoryScreen(category: SettingsCategory, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val s by container.settings.settings.collectAsStateWithLifecycle()
    val session by container.sessionManager.state.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf(Dialog.NONE) }
    val screenMode = s.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600)
    val active = container.sessionManager.activeSession()
    val lan = active?.lanUrl?.let(VirtualHost::normalizeUserUrl)
    val wan = active?.wanUrl?.let(VirtualHost::normalizeUserUrl)
    fun update(t: (AppSettings) -> AppSettings) = scope.launch { container.settings.update(t) }

    when (dialog) {
        Dialog.PLAYS_RESET -> androidx.compose.material3.AlertDialog(
            onDismissRequest = { dialog = Dialog.NONE },
            title = { Text("¿Reiniciar todas las reproducciones?") },
            text = {
                Text(
                    "Todas tus canciones volverán a 0 reproducciones en Jellyfin («Reproducciones», «Más escuchadas» y «Escuchado recientemente» quedan vacíos) " +
                        "y se borrará el historial de Kalena con el que se hace el Kalena Recap, en todos tus dispositivos. " +
                        "Tu música, playlists y favoritos no se tocan. No se puede deshacer, y este botón desaparecerá.",
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    dialog = Dialog.NONE
                    container.playsReset.start()
                }) { Text("Reiniciar") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { dialog = Dialog.NONE }) { Text("Cancelar") } },
        )
        Dialog.ENDPOINTS -> EndpointsDialog(active?.lanUrl.orEmpty(), active?.wanUrl.orEmpty(), onDismiss = { dialog = Dialog.NONE }) { l, w ->
            scope.launch {
                when (val r = container.sessionManager.updateEndpoints(l, w)) {
                    is Outcome.Success -> {
                        messenger.show(r.value ?: "Direcciones guardadas y verificadas")
                        dialog = Dialog.NONE
                    }
                    is Outcome.Failure -> messenger.show(r.error.message)
                }
            }
        }
        Dialog.MODE -> ChoiceDialog(
            title = "Conexión con el servidor",
            options = EndpointPolicy.availableModes(lan, wan),
            selected = EndpointPolicy.effectiveMode(s.networkMode, lan, wan),
            label = { modeLabel(it) },
            description = { modeDescription(it) },
            onSelect = { m -> update { it.copy(networkMode = m) } },
            onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.WIFI_Q -> ChoiceDialog(
            "Calidad con Wi-Fi", StreamQuality.entries, s.wifiQuality, { it.label }, { it.description },
            onSelect = { q -> update { it.copy(wifiQuality = q) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.MOBILE_Q -> ChoiceDialog(
            "Calidad con datos móviles", StreamQuality.entries, s.mobileQuality, { it.label }, { it.description },
            onSelect = { q -> update { it.copy(mobileQuality = q) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.NORMALIZATION -> ChoiceDialog(
            "Normalización de volumen", NormalizationMode.entries, s.normalization, { it.label }, { it.description },
            onSelect = { m -> update { it.copy(normalization = m) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.THEME -> ChoiceDialog(
            "Tema", ThemeMode.entries, s.theme, { it.label },
            onSelect = { t -> update { it.copy(theme = t) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.SCREEN_MODE -> ChoiceDialog(
            "Modo de pantalla", com.rubengb.kalena.data.settings.ScreenMode.entries, screenMode, { it.label }, { it.description },
            onSelect = { m -> update { it.copy(screenMode = m) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.HOME_HEADER -> ChoiceDialog(
            "Encabezado de Inicio", com.rubengb.kalena.data.settings.HomeHeaderStyle.entries, s.homeHeader, { it.label },
            onSelect = { h -> update { it.copy(homeHeader = h) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.PLAYLIST_NAMES -> ChoiceDialog(
            "Nombre de las playlists", com.rubengb.kalena.data.settings.PlaylistNameStyle.entries, s.playlistNames, { it.label }, { it.description },
            onSelect = { v -> update { it.copy(playlistNames = v) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.APPLE_PHOTOS -> AlertDialog(
            onDismissRequest = { dialog = Dialog.NONE },
            title = { Text("Fotos y logos de Apple Music") },
            text = {
                Text(
                    "Kalena pondrá en Jellyfin la foto de cada artista que esté en Apple Music (la de Apple Music), " +
                        "pondrá su imagen ancha de fondo y su logo si lo tiene. Solo los artistas con el mismo nombre y alguno " +
                        "de sus álbumes allí; los demás se quedan igual.\n\nLas fotos que se cambien no se pueden recuperar desde Kalena. " +
                        "Tarda un rato con muchos artistas; puedes seguir usando Kalena mientras.",
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = Dialog.NONE; container.artistPhotos.start() }) { Text("Cambiar") }
            },
            dismissButton = { TextButton(onClick = { dialog = Dialog.NONE }) { Text("Cancelar") } },
        )
        Dialog.COLLABORATIONS -> {
            val state by container.collaborations.state.collectAsStateWithLifecycle()
            CollaborationsDialog(
                state,
                onSplit = { ready, whole ->
                    dialog = Dialog.NONE
                    container.collaborations.start(ready, whole)
                },
                onDismiss = {
                    dialog = Dialog.NONE
                    container.collaborations.dismiss()
                },
            )
        }
        Dialog.GEMINI_KEY -> {
            val configured by container.geminiKey.configured.collectAsStateWithLifecycle(false)
            GeminiKeyDialog(
                configured,
                onSave = { k ->
                    dialog = Dialog.NONE
                    scope.launch { container.geminiKey.save(k); messenger.show("Clave de Gemini guardada") }
                },
                onRemove = {
                    dialog = Dialog.NONE
                    scope.launch { container.geminiKey.clear(); messenger.show("Clave de Gemini quitada") }
                },
                onDismiss = { dialog = Dialog.NONE },
            )
        }
        Dialog.NONE -> Unit
    }

    // The back button stays at the top while the options scroll.
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        SettingsHeader(category.title)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
        ) {

            when (category) {
                SettingsCategory.CONNECTION -> SettingsGroup("Servidor") {
                    SettingClick("Estado", connectionText(connection), onClick = { container.endpoints.refresh() }, subtitle = "Pulsa para volver a comprobar")
                    Divider()
                    SettingClick(
                        "Direcciones del servidor",
                        null,
                        onClick = { dialog = Dialog.ENDPOINTS },
                        subtitle = "Casa: ${active?.lanUrl ?: "—"}\nExterior: ${active?.wanUrl ?: "—"}",
                    )
                    Divider()
                    SettingClick(
                        "Elegir dirección",
                        modeLabel(EndpointPolicy.effectiveMode(s.networkMode, lan, wan)),
                        onClick = { dialog = Dialog.MODE },
                        enabled = EndpointPolicy.availableModes(lan, wan).size > 1,
                    )
                    Divider()
                    SettingClick("Servidor", (session as? com.rubengb.kalena.data.session.SessionState.Active)?.session?.serverName ?: "—", onClick = {})
                    if (wan != null && !wan.isHttps) {
                        SettingNote("⚠ La dirección exterior usa HTTP sin cifrar: tu token de Jellyfin y tu música viajan sin protección por Internet. Se recomienda HTTPS (por ejemplo con un proxy inverso).")
                    }
                }

                SettingsCategory.PLAYBACK -> {
                    SettingsGroup("Calidad de streaming") {
                        SettingClick("Con Wi-Fi", s.wifiQuality.label, onClick = { dialog = Dialog.WIFI_Q })
                        Divider()
                        SettingClick("Con datos móviles", s.mobileQuality.label, onClick = { dialog = Dialog.MOBILE_Q })
                        SettingNote("La calidad se decide al añadir canciones a la cola. «Original» envía el archivo tal cual, sin pérdida y con gapless.")
                    }
                    SettingsGroup("Volumen y transiciones") {
                        SettingClick("Normalización de volumen", s.normalization.label, onClick = { dialog = Dialog.NORMALIZATION })
                        SettingNote("Usa la ganancia que Jellyfin calcula o lee de las etiquetas ReplayGain. Solo reduce el volumen (Jellyfin no aporta picos, así que no se amplifica para evitar distorsión). Los archivos no se modifican.")
                        Divider()
                        SettingSlider(
                            title = "Crossfade",
                            valueLabel = if (s.crossfadeSeconds == 0) "Desactivado" else "${s.crossfadeSeconds} s",
                            value = s.crossfadeSeconds.toFloat(),
                            range = 0f..12f,
                            steps = 11,
                            onChange = { v -> update { it.copy(crossfadeSeconds = v.toInt()) } },
                            enabled = !s.bitPerfect,
                        )
                        SettingSwitch(
                            "Respetar álbumes continuos",
                            "Sin crossfade entre pistas seguidas del mismo álbum (conciertos, álbumes sin pausas): se reproducen gapless.",
                            s.crossfadeSkipContinuousAlbums,
                            { v -> update { it.copy(crossfadeSkipContinuousAlbums = v) } },
                            enabled = s.crossfadeEnabled,
                        )
                        SettingNote("La reproducción gapless está siempre activa cuando se usa la calidad «Original».")
                    }
                    SettingsGroup("Comportamiento") {
                        SettingSwitch(
                            "Reproducción automática",
                            "Cuando se acaba lo que estás escuchando, sigue sonando música parecida de tu biblioteca (la elige Jellyfin).",
                            s.continueWithInstantMix,
                            { v -> update { it.copy(continueWithInstantMix = v) } },
                        )
                        Divider()
                        SettingSwitch(
                            "Reanudar al reconectar auriculares",
                            "La música se pausa al desconectar los auriculares (o guardarlos en su estuche) y sigue sola cuando vuelven a conectarse, si es antes de 30 minutos.",
                            s.resumeOnHeadsetReconnect,
                            { v -> update { it.copy(resumeOnHeadsetReconnect = v) } },
                        )
                        Divider()
                        SettingSwitch(
                            "Seguir la música con los auriculares",
                            "Si pasas los auriculares de otro dispositivo tuyo con Kalena a este, la música que sonaba allí sigue aquí sola; el otro se queda mostrándola y puede controlarla.",
                            s.followHeadphones,
                            { v -> update { it.copy(followHeadphones = v) } },
                        )
                    }
                }

                SettingsCategory.ADVANCED_AUDIO -> SettingsGroup("Procesado de audio") {
                    SettingClick(
                        "Ecualizador",
                        if (s.eqEnabled) "Activado" else "Desactivado",
                        onClick = navigator::openEqualizer,
                        enabled = !s.bitPerfect,
                        subtitle = if (s.bitPerfect) "No disponible en modo bit-perfect" else "Ecualizador del sistema Android",
                    )
                    Divider()
                    if (Build.VERSION.SDK_INT >= 34) {
                        SettingSwitch(
                            "Modo bit-perfect USB (experimental)",
                            "Con un DAC USB compatible, pide a Android que no mezcle ni remuestree. Desactiva normalización, EQ y crossfade. " +
                                "Se aplica al iniciar la próxima reproducción; el estado real se muestra en el panel de calidad.",
                            s.bitPerfect,
                            { v -> update { it.copy(bitPerfect = v) } },
                        )
                    } else {
                        SettingNote("Bit-perfect: requiere Android 14 o superior y un DAC USB. En esta versión de Android el sistema siempre procesa el audio.")
                    }
                }

                SettingsCategory.CACHE -> {
                    SettingsGroup("Canciones") {
                        CacheSettings(s) { t -> update(t) }
                    }
                    SettingsGroup("Portadas y datos") {
                        SettingClick("Borrar caché de portadas y datos", null, onClick = {
                            scope.launch {
                                container.library.invalidate()
                                container.lyrics.clearCache()
                                container.imageLoader.memoryCache?.clear()
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    container.imageLoader.diskCache?.clear()
                                    File(container.cacheDir, "artwork").deleteRecursively()
                                }
                                messenger.show("Caché borrada")
                            }
                        }, subtitle = "Portadas, datos y letras guardados para cargar más rápido. No afecta a tus descargas, a tu música ni a Jellyfin.")
                    }
                    // «Reiniciar reproducciones» (Rubén, 15-oct): once; then the button is gone for
                    // good, also on the other devices (Jellyfin keeps that it was done).
                    val reset by container.playsReset.progress.collectAsStateWithLifecycle()
                    LaunchedEffect(s.playsResetDone) {
                        if (!s.playsResetDone && container.playsReset.done()) update { it.copy(playsResetDone = true) }
                    }
                    LaunchedEffect(reset?.ok) {
                        if (reset?.ok == true && !s.playsResetDone) {
                            update { it.copy(playsResetDone = true) }
                            messenger.show("Reproducciones reiniciadas")
                        }
                    }
                    if (!s.playsResetDone) {
                        SettingsGroup("Reproducciones") {
                            val r = reset
                            SettingClick(
                                "Reiniciar todas las reproducciones",
                                if (r?.running == true && r.total > 0) "${r.done}/${r.total}" else null,
                                onClick = { if (r?.running != true) dialog = Dialog.PLAYS_RESET },
                                subtitle = when {
                                    r?.running == true && r.total == 0 -> "Buscando las canciones escuchadas…"
                                    r?.running == true -> "Reiniciando… No hace falta quedarse en esta pantalla."
                                    r?.error != null -> r.error
                                    else -> "Pone a cero las reproducciones de todas tus canciones en Jellyfin y borra el historial de Kalena (Kalena Recap) en todos tus dispositivos. Solo se puede hacer una vez."
                                },
                            )
                        }
                    }
                }

                SettingsCategory.LYRICS -> {
                    // «Traducir letras» (Rubén, 16-oct): the key for the button over the lyrics.
                    SettingsGroup("Traducción") {
                        val configured by container.geminiKey.configured.collectAsStateWithLifecycle(false)
                        val refused by container.geminiKey.invalid.collectAsStateWithLifecycle(false)
                        val usedUp by container.geminiKey.exhaustedDay.collectAsStateWithLifecycle(null)
                        val today = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()) }
                        SettingClick(
                            "Clave de Gemini",
                            when {
                                !configured -> "Sin clave"
                                refused -> "Google no acepta la clave"
                                usedUp == today -> "Traducciones gratis de hoy agotadas (mañana se renuevan)"
                                else -> "Guardada"
                            },
                            onClick = { dialog = Dialog.GEMINI_KEY },
                            subtitle = "Con la letra a pantalla completa, el botón de traducir pone el español bajo cada línea. Traduce Gemini, la IA de Google, gratis con tu clave: se envía solo la letra. Cada canción se traduce una vez y se guarda en tu cuenta de Jellyfin.",
                        )
                    }
                    SettingsGroup("Fuente") {
                        SettingSwitch(
                            "Buscar letras mejores en internet",
                            "Al poner una canción, Kalena busca su letra en Apple Music, QQ Music y Musixmatch (a través de LyricsPlus), KuGou y LRCLIB, y usa la mejor: por sílabas, palabra por palabra o por líneas. Solo se envían título, artista, álbum y duración (nunca tus credenciales).",
                            s.onlineLyrics,
                            { v ->
                                update { it.copy(onlineLyrics = v) }
                                container.lyrics.invalidate()
                            },
                        )
                        if (s.onlineLyrics) SettingSwitch(
                            "Guardar en Jellyfin",
                            "Si la letra encontrada es mejor que la de Jellyfin, se guarda allí y se ve igual en todos tus dispositivos. Necesita permiso para gestionar letras en Jellyfin. Nunca se cambia una letra por otra peor ni por la de otra canción.",
                            s.saveOnlineLyrics,
                            { v -> update { it.copy(saveOnlineLyrics = v) } },
                        )
                    }
                    SettingsGroup("Visualización") {
                        LyricsLookSettings(s) { t -> update(t) }
                    }
                    SettingsGroup("Sin conexión") {
                        LyricsOfflineSettings(s) { t -> update(t) }
                    }
                }

                SettingsCategory.APPEARANCE -> {
                    SettingsGroup("Pantalla") {
                        SettingClick(
                            "Modo de pantalla",
                            screenMode.label,
                            onClick = { dialog = Dialog.SCREEN_MODE },
                            subtitle = "Móvil (vertical), Tablet o Coche (horizontal). Se mantiene al volver a abrir Kalena.",
                        )
                    }
                    SettingsGroup("Tema y estilo") {
                    PlayerStyleSetting(s) { t -> update(t) }
                    Divider()
                    SettingClick("Tema", s.theme.label, onClick = { dialog = Dialog.THEME })
                    Divider()
                    PaletteSetting(s) { t -> update(t) }
                    Divider()
                    FontSetting(s) { t -> update(t) }
                    Divider()
                    SettingSwitch("Fondos a partir de la portada", "Colores y fondos difuminados generados con la carátula.", s.dynamicBackground, { v -> update { it.copy(dynamicBackground = v) } })
                    Divider()
                    SettingSwitch(
                        "Favoritos",
                        "El corazón, la sección de favoritos de Inicio, «Tus favoritas al azar» y el filtro de la Biblioteca. Apagado se ocultan; tus favoritos siguen guardados en Jellyfin y vuelven al encenderlo.",
                        s.favorites,
                        { v -> update { it.copy(favorites = v) } },
                    )
                    Divider()
                    SettingSwitch("Portadas animadas", "Si la portada de un álbum es animada, se mueve en el reproductor, en la página del álbum y en la cuadrícula de Álbumes de la Biblioteca (quieta mientras haces scroll o con el ahorro de batería); en el resto de sitios, fija. Apagado, siempre fijas.", s.animatedCovers, { v -> update { it.copy(animatedCovers = v) } })
                    Divider()
                    SettingClick("Nombre de las playlists", s.playlistNames.label, onClick = { dialog = Dialog.PLAYLIST_NAMES }, subtitle = "Sobre la portada, debajo o en los dos sitios. El logo de Kalena se mantiene siempre.")
                    Divider()
                    SettingSwitch("Reducir movimiento", "Menos animaciones (también respeta las opciones de accesibilidad).", s.reduceMotion, { v -> update { it.copy(reduceMotion = v) } })
                    }
                    SettingsGroup("Artistas y álbumes") {
                        SettingSwitch(
                            "Páginas como Apple Music",
                            "La foto del artista a todo lo ancho fundiéndose con su color, su logo en vez del nombre y la página teñida; en los álbumes, la portada se funde con su color. Con los datos de Apple Music (solo se envían nombres).",
                            s.appleLooks,
                            { v -> update { it.copy(appleLooks = v) } },
                        )
                        Divider()
                        SettingSwitch(
                            "Modo inmersivo",
                            "Los últimos cambios de las páginas de artista y álbum: el color de la página sacado de la foto o la portada, el vídeo en bucle del artista de Apple Music, en el móvil el logo al pie de la foto con los botones debajo y, en la tablet, los lados de la foto con el color de su borde. Apagado, esas páginas se ven como antes.",
                            s.immersiveMode && s.appleLooks,
                            { v -> update { it.copy(immersiveMode = v) } },
                            enabled = s.appleLooks,
                        )
                        if (s.immersiveMode && s.appleLooks) {
                            Divider()
                            SettingSwitch(
                                "Vídeo del artista en el móvil",
                                "Si el artista tiene en Apple Music su vídeo en bucle, sale arriba de su página en lugar de la foto, sin sonido. En la tablet sale siempre. Usa datos mientras ves la página; quieto con «Reducir movimiento» o el ahorro de batería.",
                                s.artistVideoPhone,
                                { v -> update { it.copy(artistVideoPhone = v) } },
                            )
                        }
                        val profile by container.users.profile.collectAsStateWithLifecycle()
                        if (profile?.isAdministrator == true) {
                            val progress by container.artistPhotos.progress.collectAsStateWithLifecycle()
                            Divider()
                            val p = progress
                            SettingClick(
                                "Fotos y logos de Apple Music",
                                if (p?.running == true && p.total > 0) "${p.done}/${p.total}" else null,
                                onClick = { if (p?.running == true) container.artistPhotos.stop() else dialog = Dialog.APPLE_PHOTOS },
                                subtitle = when {
                                    p == null -> "Cambia en Jellyfin las fotos de tus artistas por las de Apple Music y pone sus logos. Solo administradores."
                                    p.error != null -> p.error
                                    p.running && p.total == 0 -> "Leyendo tus artistas…"
                                    p.running -> "Cambiando… ${pluralEs(p.photos, "foto", "fotos")} y ${pluralEs(p.logos, "logo", "logos")} hasta ahora. Toca para parar."
                                    p.done < p.total -> "Parado en ${p.done} de ${p.total}: ${pluralEs(p.photos, "foto", "fotos")} y ${pluralEs(p.logos, "logo", "logos")} cambiados. Toca para volver a empezar."
                                    else -> "Hecho: ${pluralEs(p.photos, "foto", "fotos")} y ${pluralEs(p.logos, "logo", "logos")} de ${p.total} artistas."
                                },
                            )
                            Divider()
                            SettingSwitch(
                                "Mantener al día con Apple Music",
                                "Una vez a la semana (con Wi-Fi) y al abrir cada artista, Kalena pone en Jellyfin las fotos, fondos y logos que falten o que Apple Music haya cambiado. Lo demás no se toca.",
                                s.appleSync,
                                { v -> update { it.copy(appleSync = v) } },
                            )
                            // «Separar colaboraciones» (Rubén, 15-oct): one artist per name, in Jellyfin.
                            val split by container.collaborations.state.collectAsStateWithLifecycle()
                            Divider()
                            val c = split
                            SettingClick(
                                "Separar colaboraciones",
                                if (c is com.rubengb.kalena.data.library.CollaborationSplitter.State.Running && c.total > 0 && !c.waiting) "${c.done}/${c.total}" else null,
                                onClick = {
                                    if (c !is com.rubengb.kalena.data.library.CollaborationSplitter.State.Running) {
                                        container.collaborations.read()
                                        dialog = Dialog.COLLABORATIONS
                                    }
                                },
                                subtitle = when (c) {
                                    is com.rubengb.kalena.data.library.CollaborationSplitter.State.Running -> when {
                                        c.total == 0 -> "Buscando las canciones afectadas…"
                                        c.waiting -> "Jellyfin está terminando de separar los artistas. No hace falta quedarse en esta pantalla."
                                        else -> "Pidiendo a Jellyfin que vuelva a leer las canciones… No hace falta quedarse en esta pantalla."
                                    }
                                    is com.rubengb.kalena.data.library.CollaborationSplitter.State.Done -> c.error
                                        ?: "Hecho: ${pluralEs(c.artists, "artista separado", "artistas separados")} en ${pluralEs(c.songs, "canción", "canciones")}. La música nueva se separa sola."
                                    is com.rubengb.kalena.data.library.CollaborationSplitter.State.Failed -> c.error
                                    else -> "Las canciones con varios artistas juntos («KAROL G, Judeline, rusowsky») pasan a tener un artista por nombre, cada uno con su página, en Jellyfin. Solo administradores."
                                },
                            )
                        }
                    }
                }

                SettingsCategory.PLAYER -> SettingsGroup("Aspecto del reproductor") {
                    PlayerLookSettings(s) { t -> update(t) }
                }

                SettingsCategory.NAV_BAR -> SettingsGroup("Posiciones") {
                    NavBarSetting(s) { t -> update(t) }
                }

                SettingsCategory.HOME -> {
                    SettingsGroup("Encabezado") {
                        SettingClick("Logo de Kalena", s.homeHeader.label, onClick = { dialog = Dialog.HOME_HEADER })
                    }
                    SettingsGroup("Secciones de Inicio") {
                        HomeSection.entries.forEachIndexed { i, section ->
                            if (i > 0) Divider()
                            SettingSwitch(section.title, section.description, section in s.homeSections, { on ->
                                update { it.copy(homeSections = if (on) it.homeSections + section else it.homeSections - section) }
                            })
                        }
                    }
                }

                SettingsCategory.ABOUT -> SettingsGroup("Kalena") {
                    Text(
                        ABOUT_DESCRIPTION,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Sonora.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                    Divider()
                    SettingClick("Versión", BuildConfig.VERSION_NAME, onClick = {})
                    Divider()
                    var credits by remember { mutableStateOf(false) }
                    SettingClick("Créditos", "RubenGB y JorgeLion", onClick = { credits = true })
                    if (credits) CreditsSheet(onDismiss = { credits = false })
                    Divider()
                    var licenses by remember { mutableStateOf(false) }
                    SettingClick("Licencias", "Bibliotecas de código abierto", onClick = { licenses = true })
                    if (licenses) LicensesSheet(onDismiss = { licenses = false })
                    // Temporary, while Kalena Recap is being built: what it would say so far.
                    var recapTest by remember { mutableStateOf(false) }
                    SettingClick("Kalena Recap (pruebas)", "Ver lo registrado este año", onClick = { recapTest = true })
                    if (recapTest) com.rubengb.kalena.ui.recap.RecapTestSheet(onDismiss = { recapTest = false })
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/** "Letras → Sin conexión": saved lyrics, automatic saving and storage. */
@Composable
private fun LyricsOfflineSettings(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var usage by remember { mutableStateOf((0 to 0L) to (0 to 0L)) }
    LaunchedEffect(refresh, s.lyricsCacheEnabled) { usage = container.lyrics.usage() }
    val (saved, pinned) = usage

    SettingSwitch(
        "Guardar letras en el dispositivo",
        "Las letras que se cargan se guardan para poder verlas sin conexión y no volver a descargarlas.",
        s.lyricsCacheEnabled,
        { on ->
            update { it.copy(lyricsCacheEnabled = on) }
            if (!on) scope.launch {
                container.lyrics.clearCache()
                refresh++
            }
        },
    )
    Divider()
    SettingSwitch(
        "Guardar la letra de lo que suena",
        "Al reproducir una canción se guarda su letra aunque no la abras (solo de tu servidor Jellyfin y una sola vez).",
        s.lyricsAutoSave,
        { v -> update { it.copy(lyricsAutoSave = v) } },
        enabled = s.lyricsCacheEnabled,
    )
    Divider()
    SettingClick(
        "Borrar letras guardadas",
        "${pluralEs(saved.first, "letra", "letras")} · ${formatBytes(saved.second)}",
        onClick = {
            scope.launch {
                container.lyrics.clearCache()
                refresh++
                messenger.show("Letras guardadas borradas")
            }
        },
        enabled = saved.first > 0,
    )
    SettingNote(
        "Las letras de tus canciones descargadas siempre están disponibles sin conexión " +
            "(${pluralEs(pinned.first, "letra", "letras")}) y se borran al eliminar la descarga. " +
            "Se guardan como máximo ${com.rubengb.kalena.di.AppContainer.LYRICS_CACHE_MAX} letras más; al llegar al límite se borran las que llevan más tiempo sin usarse.",
    )
}

private fun modeLabel(mode: NetworkMode) = when (mode) {
    NetworkMode.AUTO -> "Automático"
    NetworkMode.FORCE_LAN -> "Siempre casa (LAN)"
    NetworkMode.FORCE_WAN -> "Siempre exterior (WAN)"
}

private fun modeDescription(mode: NetworkMode) = when (mode) {
    NetworkMode.AUTO -> "Con Wi-Fi prueba la dirección de casa y, si no responde, la exterior. Con datos usa la exterior."
    NetworkMode.FORCE_LAN -> "Usa solo la dirección de casa (útil con VPN hacia tu red)."
    NetworkMode.FORCE_WAN -> "Usa solo la dirección exterior, también en casa."
}

@Composable
private fun EndpointsDialog(lan: String, wan: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var l by remember { mutableStateOf(lan) }
    var w by remember { mutableStateOf(wan) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Direcciones del servidor") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = l, onValueChange = { l = it }, singleLine = true,
                    label = { Text("Casa (Wi-Fi / LAN)") },
                    placeholder = { Text("http://192.168.1.100:8096") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = w, onValueChange = { w = it }, singleLine = true,
                    label = { Text("Exterior (datos / WAN)") },
                    placeholder = { Text("https://midominio.example/jellyfin") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Se comprueba que ambas direcciones pertenezcan al mismo servidor Jellyfin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(l, w) }, enabled = l.isNotBlank() || w.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}


