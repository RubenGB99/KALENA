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
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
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

/**
 * Settings are grouped by category: the main screen lists the categories (with a short summary
 * of their current values) and each one opens its own screen with only the related options.
 * Ordered again in 3.16.5 (Rubén, 26-dic): Escuchar (Sonido, Reproducción, Letras, Radio), Tu
 * música (Biblioteca, Descargas y espacio), Aspecto (Diseño, Reproductor, Inicio y barra) and
 * Kalena (Servidor, Acerca de Kalena), every option with one short line saying what it does.
 */
/** [symbol]: the same icon in Material Symbols, for the list in style Material. */
enum class SettingsCategory(val title: String, val icon: ImageVector, val symbol: String) {
    SOUND("Sonido", Icons.Rounded.GraphicEq, "graphic_eq"),
    PLAYBACK("Reproducción", Icons.Rounded.PlayArrow, "play_arrow"),
    LYRICS("Letras", Icons.Rounded.FormatQuote, "lyrics"),
    CACHE("Descargas y espacio", Icons.Rounded.DownloadDone, "download_done"),
    APPEARANCE("Diseño", Icons.Rounded.Palette, "palette"),
    PLAYER("Reproductor", Icons.Rounded.Album, "album"),
    HOME("Inicio y barra", Icons.Rounded.Home, "home"),
    RADIO("Radio", Icons.Rounded.Radio, "radio"),
    /** Jorge's list of 8-nov: the library's own category (its tabs, Apple Music's pictures, collaborations). */
    LIBRARY("Biblioteca", Icons.Rounded.LibraryMusic, "library_music"),
    CONNECTION("Servidor", Icons.Rounded.Wifi, "wifi"),
    ABOUT("Acerca de Kalena", Icons.Rounded.Info, "info");

    companion object {
        fun from(key: String?): SettingsCategory? = entries.firstOrNull { it.name == key }
    }
}

private enum class Dialog { NONE, SWIPE_RIGHT, SWIPE_LEFT, ENDPOINTS, MODE, WIFI_Q, MOBILE_Q, NORMALIZATION, THEME, GALAXY_COLORS, HOME_HEADER, SCREEN_MODE, PLAYLIST_NAMES, APPLE_PHOTOS, MOTION_COVERS, PLAYS_RESET, COLLABORATIONS, GENRES_RESTORE, CONNECTION_LOG, SOUND_LOG }

@Composable
fun SettingsScreen(contentPadding: PaddingValues, category: String? = null, focus: String? = null) {
    val cat = SettingsCategory.from(category)
    // Material (prototype): its own «Ajustes» and «Calidad de audio»; the rest of the pages are the
    // app's, drawn with the prototype's pieces (see SettingsComponents).
    // «Sin poder revisar» (3.1.7), both styles.
    if (category == LYRICS_REVIEW_PAGE) { LyricsReviewPage(contentPadding); return }
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material) {
        // The tablet lying down (3.16.5): the list stays at the left and the section opens beside it.
        if (com.rubengb.kalena.ui.material.settingsBeside()) {
            com.rubengb.kalena.ui.material.MaterialSettingsPanes(contentPadding, cat, focus) { c, f -> SettingsSection(c, contentPadding, f) }
            return
        }
        if (cat == null) { com.rubengb.kalena.ui.material.MaterialSettingsHome(contentPadding); return }
    }
    // Galaxy (Jorge, 31-dic): the watch's settings over the aurora; on a tablet, the list beside.
    if (Sonora.visual.galaxyNew) { GalaxySettings(contentPadding, cat, focus) { c, f -> SettingsSection(c, contentPadding, f) }; return }
    if (cat == null) SettingsHome(contentPadding) else SettingsSection(cat, contentPadding, focus)
}

@Composable
private fun SettingsSection(cat: SettingsCategory, contentPadding: PaddingValues, focus: String?) {
    when (cat) {
        // A list that is dragged and searched: its own page, not the usual groups of options.
        SettingsCategory.RADIO -> androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
            if (!Sonora.visual.material) { com.rubengb.kalena.ui.radio.RadioSettings(contentPadding) { SettingsHeader(SettingsCategory.RADIO.title) }; return@Box }
            // Material: as wide and with the same title as the other sections (27-dic).
            val bar = if (com.rubengb.kalena.ui.material.LocalSettingsBeside.current) null else androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
            Column(Modifier.widthIn(max = 752.dp).fillMaxSize().then(if (bar != null) Modifier.nestedScroll(bar.nestedScrollConnection) else Modifier)) {
                SettingsHeader(SettingsCategory.RADIO.title, bar)
                com.rubengb.kalena.ui.radio.RadioSettings(contentPadding) {}
            }
        }
        else -> androidx.compose.runtime.CompositionLocalProvider(LocalSettingsFocus provides focus) { SettingsCategoryScreen(cat, contentPadding) }
    }
}

/** Header with back arrow, shared by the main screen and every category. */
@Composable
private fun SettingsHeader(title: String, behavior: androidx.compose.material3.TopAppBarScrollBehavior? = null) {
    val navigator = LocalNavigator.current
    SettingsTopBar(title, onBack = navigator::back, behavior = behavior)
}

/** The heading of a section with one group only: in Material its page's big title already says it. */
@Composable
private fun onlyGroup(title: String) = if (Sonora.visual.material) "" else title

/** Biblioteca's tabs in Material, in the order Rubén chose (27-dic); «Fijados», the row on top, first. */
private val MATERIAL_TABS = listOf(com.rubengb.kalena.data.settings.LibrarySection.PINNED, com.rubengb.kalena.data.settings.LibrarySection.ALL, com.rubengb.kalena.data.settings.LibrarySection.ARTISTS, com.rubengb.kalena.data.settings.LibrarySection.ALBUMS, com.rubengb.kalena.data.settings.LibrarySection.SONGS, com.rubengb.kalena.data.settings.LibrarySection.PLAYLISTS)

/** One row of the main «Ajustes» list: a category and a summary of its current values. */
data class SettingsHomeRow(
    val category: SettingsCategory,
    val summary: String,
    /** What it is set to, in a word or two (Material, at the end of its line). */
    val value: String? = null,
)

/** A group of the main list: its heading and its rows. */
data class SettingsHomeGroup(val title: String, val rows: List<SettingsHomeRow>)

/**
 * The main «Ajustes» list, the same in every style (Jorge, 3-nov: «los de Galaxy», so Galaxy and
 * Material are not two apps): Escuchar, Tu música, Aspecto and Kalena. Each style draws it its own way —
 * Galaxy in [SettingsHome], Material in `MaterialSettingsHome`.
 */
/**
 * 3.8.17: Material has no «Negro (AMOLED)» (Rubén, 21-dic): a theme saved as it reads, and is,
 * «Oscuro». Coche (not Material's look, not touched) keeps it: [car] is the screen in Coche.
 */
internal fun com.rubengb.kalena.data.settings.AppSettings.materialNoBlack(car: Boolean) =
    playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE && !car

internal fun com.rubengb.kalena.data.settings.AppSettings.shownTheme(car: Boolean = false): ThemeMode =
    if (materialNoBlack(car) && theme == ThemeMode.BLACK) ThemeMode.DARK else theme

@Composable
fun settingsHomeGroups(): List<SettingsHomeGroup> {
    val container = LocalAppContainer.current
    val s by container.settings.settings.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    val mode = s.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600)
    val modeLabel = mode.label
    val modeCar = mode == com.rubengb.kalena.data.settings.ScreenMode.CAR
    val sections = s.homeSections.count { s.favorites || it != com.rubengb.kalena.data.settings.HomeSection.FAVORITES }
    val tabs = s.librarySections.count { !it.materialOnly }
    val online = connection is com.rubengb.kalena.data.network.ConnectionState.Connected
    // 3.16.5 (Rubén, 26-dic: «con todo bien ordenado en su categoría»): what is heard, your music, how it looks and Kalena.
    return listOf(
        SettingsHomeGroup(
            "Escuchar",
            listOf(
                SettingsHomeRow(
                    SettingsCategory.SOUND,
                    "${s.wifiQuality.label} · Crossfade\u00A0${if (s.crossfadeEnabled) "${s.crossfadeSeconds}\u00A0s" else "no"} · Ecualizador\u00A0${if (s.eqEnabled) "sí" else "no"}",
                    s.wifiQuality.label,
                ),
                SettingsHomeRow(SettingsCategory.PLAYBACK, "Reproducción automática\u00A0${if (s.continueWithInstantMix) "sí" else "no"} · auriculares · gestos", if (s.continueWithInstantMix) "Automática" else null),
                SettingsHomeRow(SettingsCategory.LYRICS, "Cómo se ven y de dónde salen", if (s.showLyrics) s.lyricsLook.label.removePrefix("Como ") else "Ocultas"),
                SettingsHomeRow(
                    SettingsCategory.RADIO,
                    if (stations.isEmpty()) "Emisoras de Kalena en directo" else stations.joinToString(" · ") { it.shownName },
                    pluralEs(stations.size, "emisora", "emisoras").takeIf { stations.isNotEmpty() },
                ),
            ),
        ),
        SettingsHomeGroup(
            "Tu música",
            listOf(
                SettingsHomeRow(SettingsCategory.LIBRARY, "$tabs pestañas · favoritos · fotos y logos de Apple Music", pluralEs(tabs, "pestaña", "pestañas")),
                SettingsHomeRow(
                    SettingsCategory.CACHE,
                    if (s.autoCacheEnabled) "Descargas · caché de ${cacheLabel(s.autoCacheLimitMb)}" else "Descargas · caché desactivada",
                    if (s.autoCacheEnabled) cacheLabel(s.autoCacheLimitMb) else "Sin caché",
                ),
            ),
        ),
        SettingsHomeGroup(
            "Aspecto",
            listOf(
                SettingsHomeRow(SettingsCategory.APPEARANCE, "${s.playerStyle.label} · ${s.shownTheme(modeCar).label} · $modeLabel", s.shownTheme(modeCar).label),
                SettingsHomeRow(SettingsCategory.PLAYER, "Portada, controles y barra de progreso"),
                SettingsHomeRow(
                    SettingsCategory.HOME,
                    "$sections de ${com.rubengb.kalena.data.settings.HomeSection.entries.size - if (s.favorites) 0 else 1} secciones · " +
                        NavSection.shown(s.navSlots).joinToString(" · ") { it.label },
                    pluralEs(sections, "sección", "secciones"),
                ),
            ),
        ),
        SettingsHomeGroup(
            "Kalena",
            listOf(
                SettingsHomeRow(SettingsCategory.CONNECTION, connectionText(connection), if (online) "Conectado" else "Sin conexión"),
                SettingsHomeRow(SettingsCategory.ABOUT, "Versión ${BuildConfig.VERSION_NAME}", BuildConfig.VERSION_NAME),
            ),
        ),
    )
}

@Composable
private fun SettingsHome(contentPadding: PaddingValues) {
    val navigator = LocalNavigator.current
    val open: (SettingsCategory) -> Unit = { navigator.openSettings(it.name) }
    val groups = settingsHomeGroups()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        SettingsHeader("Ajustes")
        // The search (3.6.20, Jorge, 5-dic): Galaxy's frosted field, as in Buscar and the Biblioteca.
        var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        SettingsSearchBack(query) { query = "" }
        com.rubengb.kalena.ui.library.SearchField(query, { query = it }, placeholder = "Buscar en Ajustes", horizontalPadding = 16.dp)
        val results = settingsSearchResults(query)
        if (results != null) {
            GalaxySettingsResults(query, results)
        } else groups.forEach { group ->
            SettingsGroup(group.title) {
                group.rows.forEachIndexed { i, row ->
                    if (i > 0) Divider()
                    CategoryRow(row.category, row.summary, open)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Divider() = SettingDivider()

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
        Dialog.CONNECTION_LOG -> ConnectionLogDialog(container.endpoints.log, onDismiss = { dialog = Dialog.NONE })
        Dialog.SOUND_LOG -> SoundLogDialog(container.soundLog, onDismiss = { dialog = Dialog.NONE })
        // «Portadas animadas de Apple Music» (3.6.0, Jorge, 24-nov): one to see first, or all.
        Dialog.MOTION_COVERS -> MotionCoversDialog(
            onTrial = { dialog = Dialog.NONE; container.motionCovers.start(trial = true) },
            onAll = { dialog = Dialog.NONE; container.motionCovers.start(trial = false) },
            onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.GENRES_RESTORE -> com.rubengb.kalena.ui.components.ConfirmDialog(
            "Restaurar géneros originales", "Las canciones que ha cambiado Kalena en este dispositivo recuperan en Jellyfin el género que tenían.", "Restaurar",
            onConfirm = {
                dialog = Dialog.NONE
                container.appScope.launch {
                    container.settings.update { it.copy(genresToJellyfin = false) }
                    val r = container.appleGenres.restoreInJellyfin()
                    messenger.show(
                        (if (r.done == 1) "1 canción restaurada" else "${r.done} canciones restauradas") +
                            if (r.left > 0) ", ${r.left} sin respuesta de Jellyfin. Inténtalo de nuevo." else "",
                    )
                }
            },
            onDismiss = { dialog = Dialog.NONE }, icon = "history",
        )
        Dialog.PLAYS_RESET -> PlaysResetDialog(onReset = { dialog = Dialog.NONE; container.playsReset.start() }, onDismiss = { dialog = Dialog.NONE })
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
            "Igualar volumen", NormalizationMode.entries, s.normalization, { it.label }, { it.description },
            onSelect = { m -> update { it.copy(normalization = m) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.THEME -> ChoiceDialog(
            // 3.8.17 (Rubén, 21-dic: «el modo amoled quítalo»): Material has no «Negro (AMOLED)»; Galaxy
            // (Jorge's) keeps it.
            "Tema", if (s.materialNoBlack(screenMode == com.rubengb.kalena.data.settings.ScreenMode.CAR)) ThemeMode.entries - ThemeMode.BLACK else ThemeMode.entries, s.shownTheme(screenMode == com.rubengb.kalena.data.settings.ScreenMode.CAR), { it.label },
            onSelect = { t -> update { it.copy(theme = t) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.GALAXY_COLORS -> ChoiceDialog(
            "Colores de Galaxy", com.rubengb.kalena.data.settings.GalaxyColors.entries, s.galaxyColors, { it.label }, { it.description },
            onSelect = { c -> update { it.copy(galaxyColors = c) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.SCREEN_MODE -> ChoiceDialog(
            "Modo de pantalla", com.rubengb.kalena.data.settings.ScreenMode.entries, screenMode, { it.label }, { it.description },
            onSelect = { m -> update { it.copy(screenMode = m) } }, onDismiss = { dialog = Dialog.NONE },
        )
        // Material has its own (Jorge, 4-nov: the option did nothing there), so Galaxy's stays.
        Dialog.HOME_HEADER -> ChoiceDialog(
            "Encabezado de Inicio", com.rubengb.kalena.data.settings.HomeHeaderStyle.entries,
            if (s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE) s.materialHomeHeader else s.homeHeader, { it.label },
            onSelect = { h -> update { if (it.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE) it.copy(materialHomeHeader = h) else it.copy(homeHeader = h) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.SWIPE_RIGHT, Dialog.SWIPE_LEFT -> {
            val right = dialog == Dialog.SWIPE_RIGHT
            val none = com.rubengb.kalena.data.settings.SwipeAction.NONE
            ChoiceDialog(
                if (right) "Deslizar a la derecha" else "Deslizar a la izquierda",
                com.rubengb.kalena.data.settings.SwipeAction.entries,
                if (right) s.swipeRight else s.swipeLeft,
                { it.label },
                // The same action on both sides: the other side goes to «Ninguna».
                onSelect = { v ->
                    update {
                        if (right) it.copy(swipeRight = v, swipeLeft = if (v != none && it.swipeLeft == v) none else it.swipeLeft)
                        else it.copy(swipeLeft = v, swipeRight = if (v != none && it.swipeRight == v) none else it.swipeRight)
                    }
                },
                onDismiss = { dialog = Dialog.NONE },
            )
        }
        Dialog.PLAYLIST_NAMES -> ChoiceDialog(
            "Nombre de las playlists", com.rubengb.kalena.data.settings.PlaylistNameStyle.entries, s.playlistNames, { it.label }, { it.description },
            onSelect = { v -> update { it.copy(playlistNames = v) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.APPLE_PHOTOS -> ApplePhotosDialog(
            initial = s.applePictures,
            loadArtists = { container.artistPhotos.artists() },
            onStart = { kinds, who ->
                dialog = Dialog.NONE
                // The ticks are kept: «Mantener al día» puts in only these kinds too.
                update { it.copy(applePictures = kinds) }
                container.artistPhotos.start(who, kinds)
            },
            onDismiss = { dialog = Dialog.NONE },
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
        Dialog.NONE -> Unit
    }

    // The back button stays at the top while the options scroll. In Material its title is big and
    // shrinks into the bar as they go up (Material 3 Expressive's flexible bar, 3.7.0).
    // Beside the list there is no bar: with its behavior still listening it kept every drag up for itself.
    val bar = if (Sonora.visual.material && !com.rubengb.kalena.ui.material.LocalSettingsBeside.current) androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior() else null
    Column(Modifier.fillMaxSize().statusBarsPadding().then(if (bar != null) Modifier.nestedScroll(bar.nestedScrollConnection) else Modifier)) {
        SettingsHeader(category.title, bar)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // Material: at most 752 wide, centred, as Ajustes' first page (on a tablet the rows went
          // from edge to edge; audit of 13-nov). Galaxy as it was.
          Column(if (com.rubengb.kalena.ui.theme.Sonora.visual.material) Modifier.widthIn(max = 752.dp).fillMaxWidth() else Modifier.fillMaxWidth()) {
            when (category) {
                SettingsCategory.SOUND -> {
                    SettingsGroup("Calidad") {
                        SettingClick("Con Wi-Fi", s.wifiQuality.label, onClick = { dialog = Dialog.WIFI_Q }, subtitle = "«Original»: el archivo sin recomprimir.", toldInside = true)
                        Divider()
                        SettingClick("Con datos móviles", s.mobileQuality.label, onClick = { dialog = Dialog.MOBILE_Q }, subtitle = null)
                    }
                    SettingsGroup("Volumen y paso entre canciones") {
                        SettingClick("Igualar volumen", s.normalization.label, onClick = { dialog = Dialog.NORMALIZATION }, subtitle = "Normaliza el volumen entre canciones.", toldInside = true)
                        Divider()
                        SettingSlider(
                            title = "Crossfade",
                            valueLabel = if (s.crossfadeSeconds == 0) "Desactivado" else "${s.crossfadeSeconds} s",
                            value = s.crossfadeSeconds.toFloat(),
                            range = 0f..12f,
                            steps = 11,
                            onChange = { v -> update { it.copy(crossfadeSeconds = v.toInt()) } },
                            subtitle = null,
                            enabled = !s.bitPerfect,
                        )
                        SettingSwitch(
                            "Respetar álbumes continuos",
                            "Sin fundido en álbumes sin pausas y directos.",
                            s.crossfadeSkipContinuousAlbums,
                            { v -> update { it.copy(crossfadeSkipContinuousAlbums = v) } },
                            enabled = s.crossfadeEnabled,
                        )
                    }
                    SettingsGroup("Para expertos") {
                        SettingClick(
                            "Ecualizador",
                            if (s.eqEnabled) "Activado" else "Desactivado",
                            onClick = navigator::openEqualizer,
                            enabled = !s.bitPerfect,
                            subtitle = if (s.bitPerfect) "No disponible con bit-perfect." else null,
                        )
                        Divider()
                        if (Build.VERSION.SDK_INT >= 34) {
                            SettingSwitch(
                                "Bit-perfect USB",
                                "Salida sin procesar a un DAC USB. Desactiva ecualizador, normalización y crossfade.",
                                s.bitPerfect,
                                { v -> update { it.copy(bitPerfect = v) } },
                            )
                        } else {
                            SettingNote("Requiere Android 14 o superior.")
                        }
                        Divider()
                        // 3.6.13 (Jorge, 5-dic: micro cortes, y canciones sin sonido en el coche).
                        SettingClick(
                            "Registro del sonido",
                            null,
                            onClick = { dialog = Dialog.SOUND_LOG },
                            subtitle = "Diagnóstico de cortes y silencios.",
                        )
                    }
                }

                SettingsCategory.PLAYBACK -> {
                    SettingsGroup("Al acabar") {
                        SettingSwitch(
                            "Reproducción automática",
                            "Al terminar la cola, continúa con música similar.",
                            s.continueWithInstantMix,
                            { v -> update { it.copy(continueWithInstantMix = v) } },
                        )
                    }
                    SettingsGroup("Auriculares") {
                        SettingSwitch(
                            "Reanudar al reconectar",
                            "Reanuda al reconectar los auriculares (hasta 30 min).",
                            s.resumeOnHeadsetReconnect,
                            { v -> update { it.copy(resumeOnHeadsetReconnect = v) } },
                        )
                        Divider()
                        SettingSwitch(
                            "Seguir la música con los auriculares",
                            "Continúa aquí lo que sonaba en otro dispositivo al cambiar los auriculares.",
                            s.followHeadphones,
                            { v -> update { it.copy(followHeadphones = v) } },
                        )
                    }
                    // Coche (3.6.30, Jorge, 4-dic): Kalena Connect on or off, only for the car
                    // (also at the foot of the car's side bar).
                    if (rememberSettingsSearchContext().car) SettingsGroup("Coche") {
                        SettingSwitch(
                            "Kalena Connect en el coche",
                            "Desactivado, en modo Coche este dispositivo no aparece en Connect.",
                            s.carConnect,
                            { v -> update { it.copy(carConnect = v) } },
                        )
                    }
                    // Jorge's note of 16-oct, point 9.
                    SettingsGroup("Gestos en las listas") {
                        SettingClick("Deslizar a la derecha", s.swipeRight.label, onClick = { dialog = Dialog.SWIPE_RIGHT }, subtitle = null)
                        Divider()
                        SettingClick("Deslizar a la izquierda", s.swipeLeft.label, onClick = { dialog = Dialog.SWIPE_LEFT }, subtitle = null)
                    }
                }

                SettingsCategory.LYRICS -> {
                    SettingsGroup("Cómo se ven") {
                        LyricsLookSettings(s) { t -> update(t) }
                    }
                    // Not in Material since 3.19.40 (Rubén, 29-dic: his lyrics are put by hand in Jellyfin).
                    if (s.playerStyle != com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE) {
                        SettingsGroup("De dónde salen") {
                            SettingSwitch(
                                "Buscar letras en lrc.red",
                                "Letras mejor sincronizadas. Solo se envían título y artista.",
                                s.onlineLyrics,
                                { v ->
                                    update { it.copy(onlineLyrics = v) }
                                    container.lyrics.invalidate()
                                },
                            )
                            if (s.onlineLyrics) {
                                Divider()
                                SettingSwitch(
                                    "Guardar en Jellyfin",
                                    "Guarda en el servidor las letras mejoradas.",
                                    s.saveOnlineLyrics,
                                    { v -> update { it.copy(saveOnlineLyrics = v) } },
                                )
                            }
                        }
                        // «Mejorar todas las letras» (3.1.3), while there is something to do.
                        LyricsUpgradeSetting(s.onlineLyrics, s.saveOnlineLyrics)
                    }
                    SettingsGroup("Letras sin conexión") {
                        LyricsOfflineSettings(s) { t -> update(t) }
                    }
                }

                SettingsCategory.CACHE -> {
                    CacheSettings(s) { t -> update(t) }
                }

                SettingsCategory.APPEARANCE -> {
                    SettingsGroup("Apariencia") {
                        PlayerStyleSetting(s) { t -> update(t) }
                        // Since 4-nov Material has a palette and a typeface of its own (Jorge: «añádelo
                        // también en Material»); since 3.3.0 the theme too (Jorge, 18-nov: claro y oscuro).
                        val materialStyle = s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE
                        Divider()
                        SettingClick("Tema", s.shownTheme(screenMode == com.rubengb.kalena.data.settings.ScreenMode.CAR).label, onClick = { dialog = Dialog.THEME }, subtitle = null)
                        Divider()
                        PaletteSetting(s, material = materialStyle) { t -> update(t) }
                        Divider()
                        // Galaxy only (Jorge's look; Material has its own colours from the cover).
                        if (!materialStyle && screenMode != com.rubengb.kalena.data.settings.ScreenMode.CAR) {
                            SettingClick("Colores de Galaxy", s.galaxyColors.label, onClick = { dialog = Dialog.GALAXY_COLORS }, subtitle = s.galaxyColors.description)
                            Divider()
                        }
                        FontSetting(s, material = materialStyle) { t -> update(t) }
                        if (materialStyle) {
                            Divider()
                            // «Siempre es oscuro» removed (15-dic review): Material has had light theme since 3.3.0.
                            if (Sonora.visual.material) SettingNote("La paleta y la tipografía solo afectan a Material.")
                            else Text("La paleta y la tipografía solo afectan a Material.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, modifier = Modifier.padding(16.dp))
                        }
                    }
                    SettingsGroup("Pantalla y movimiento") {
                        SettingClick(
                            "Modo de pantalla",
                            screenMode.label,
                            onClick = { dialog = Dialog.SCREEN_MODE },
                            subtitle = null,
                        )
                        Divider()
                        SettingSwitch("Reducir movimiento", null, s.reduceMotion, { v -> update { it.copy(reduceMotion = v) } })
                    }
                    SettingsGroup("Portadas y vídeos") {
                        SettingSwitch("Portadas animadas", null, s.animatedCovers, { v -> update { it.copy(animatedCovers = v) } })
                        Divider()
                        // Jorge, 12-nov: the albums' moving covers from Apple Music, found by Kalena.
                        SettingClick(
                            "Portadas animadas de Apple Music",
                            s.appleMotion.label,
                            onClick = {
                                val all = com.rubengb.kalena.data.settings.AppleMotion.entries
                                update { it.copy(appleMotion = all[(all.indexOf(it.appleMotion) + 1) % all.size]) }
                            },
                            arrow = false,
                            subtitle = null,
                        )
                        // «Páginas como Apple Music» and «Modo inmersivo» are gone (Jorge's note of 16-oct,
                        // point 3): Inmersivo always has them, Galaxy never.
                        if (s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE) {
                            Divider()
                            SettingSwitch(
                                "Vídeo del artista en el móvil",
                                "Sin sonido. En tablet se muestra siempre.",
                                s.artistVideoPhone,
                                { v -> update { it.copy(artistVideoPhone = v) } },
                            )
                        }
                    }
                }

                SettingsCategory.RADIO -> Unit // its own page (SettingsScreen)

                SettingsCategory.PLAYER -> SettingsGroup(onlyGroup("Opciones del reproductor")) {
                    PlayerLookSettings(s) { t -> update(t) }
                }

                SettingsCategory.HOME -> {
                    SettingsGroup("Inicio") {
                        SettingClick("Logo de Kalena", (if (s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE) s.materialHomeHeader else s.homeHeader).label, onClick = { dialog = Dialog.HOME_HEADER }, subtitle = null)
                        // With «Favoritos» off, its Home section goes too (Jorge, 11-nov): it is hidden
                        // there anyway, and its switch here only confused.
                        HomeSection.entries.filter { s.favorites || it != HomeSection.FAVORITES }.forEach { section ->
                            Divider()
                            SettingSwitch(section.title, section.description, section in s.homeSections, { on ->
                                update { it.copy(homeSections = if (on) it.homeSections + section else it.homeSections - section) }
                            })
                        }
                    }
                    SettingsGroup("Barra de abajo") {
                        NavBarSetting(s) { t -> update(t) }
                        Divider()
                        // Jorge's list of 26-oct, point 2.
                        SettingSwitch("Compactar barras al desplazar", null, s.collapseBars, { on ->
                            update { it.copy(collapseBars = on) }
                        })
                        // Jorge's list of 8-nov: what the button on the left of the folded bar is.
                        if (s.collapseBars) {
                            Divider()
                            var choosing by remember { mutableStateOf(false) }
                            val left = s.compactLeft
                            SettingClick(
                                "Botón de la izquierda al compactar",
                                if (left == null) "La página en la que estás" else "Interactivo: ${left.label}",
                                onClick = { choosing = true },
                                subtitle = null,
                            )
                            if (choosing) {
                                val sections = NavSection.shown(s.navSlots).filter { it != NavSection.IDENTIFY }
                                ChoiceDialog(
                                    title = "Botón de la izquierda",
                                    options = listOf<NavSection?>(null) + sections,
                                    selected = left,
                                    label = { it?.let { n -> "Interactivo: ${n.label}" } ?: "La página en la que estás" },
                                    onSelect = { pick -> update { it.copy(compactLeft = pick) }; choosing = false },
                                    onDismiss = { choosing = false },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.LIBRARY -> {
                    // Jorge, 4-nov: «opción de desactivar apartados de la página de la biblioteca»
                    // (phone and tablet, both styles). At least one tab stays on.
                    SettingsGroup("Pestañas") {
                        val material = s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE
                        val tabsOn = s.librarySections.count { !it.materialOnly }
                        val last = "Tiene que quedar al menos un apartado."
                        val shown = com.rubengb.kalena.data.settings.LibrarySection.entries.filter { material || s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY || !it.materialOnly }
                        SettingTiles(across = 4) {
                            // (Material: in the order of Biblioteca's own tabs, Rubén, 27-dic.)
                            // (Galaxy too since 3.19.0: its tabs go in Material's order.)
                            (if (Sonora.visual.material || Sonora.visual.galaxyNew) shown.sortedBy { MATERIAL_TABS.indexOf(it) } else shown).forEachIndexed { i, section ->
                                if (i > 0) Divider()
                                val on = section in s.librarySections
                                val only = on && !section.materialOnly && tabsOn == 1
                                SettingSwitch(
                                    section.title,
                                    // (Material says it under the tiles: inside, the tile would grow and push the others.)
                                    if (only && !Sonora.visual.material) last else section.description,
                                    on,
                                    { v -> update { it.copy(librarySections = if (v) it.librarySections + section else it.librarySections - section) } },
                                    enabled = !only,
                                )
                            }
                        }
                        if (Sonora.visual.material && tabsOn == 1) SettingNote(last)
                    }
                    // (3.16.5: from «Reproducción» and «Inicio y barra».)
                    SettingsGroup("Favoritos y playlists") {
                        SettingSwitch(
                            "Favoritos",
                            "Desactivado, se ocultan sin borrarse.",
                            s.favorites,
                            { v -> update { it.copy(favorites = v) } },
                        )
                        Divider()
                        SettingClick("Nombre de las playlists", s.playlistNames.label, onClick = { dialog = Dialog.PLAYLIST_NAMES }, subtitle = null)
                    }
                    // «Revisar la biblioteca» (Material, Rubén 13-nov, 22:21: «quiero que lo mires todo»);
                    // in Galaxy too since 3.5.1 (Jorge, 18-nov: only the look differs between them).
                    if (s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE || s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY) SettingsGroup("Revisar") {
                        LibraryReportRow()
                    }
                    // Jorge's list of 8-nov: Apple Music's pictures and the collaborations, here (they
                    // were under «Servidor y biblioteca»). Only for an administrator of Jellyfin.
                    val profile by container.users.profile.collectAsStateWithLifecycle()
                    val admin = profile?.isAdministrator == true
                    if (admin) SettingsGroup("Apple Music y colaboraciones") {
                        run {
                            val progress by container.artistPhotos.progress.collectAsStateWithLifecycle()
                            val p = progress
                            SettingClick(
                                "Fotos y logos de Apple Music",
                                if (p?.running == true && p.total > 0) "${p.done}/${p.total}" else null,
                                onClick = { if (p?.running == true) container.artistPhotos.stop() else dialog = Dialog.APPLE_PHOTOS },
                                toldInside = p == null,
                                subtitle = when {
                                    p == null -> "Guarda en el servidor las fotos y logos de Apple Music de tus artistas."
                                    p.error != null -> p.error
                                    p.running && p.total == 0 -> "Leyendo tus artistas…"
                                    p.running -> "Cambiando… ${pluralEs(p.photos, "foto", "fotos")} y ${pluralEs(p.logos, "logo", "logos")} hasta ahora. Toca para parar."
                                    p.done < p.total -> "Parado en ${p.done} de ${p.total}: ${pluralEs(p.photos, "foto", "fotos")} y ${pluralEs(p.logos, "logo", "logos")} cambiados. Toca para volver a empezar."
                                    else -> "Hecho: ${pluralEs(p.photos, "foto", "fotos")} y ${pluralEs(p.logos, "logo", "logos")} de ${p.total} artistas."
                                },
                            )
                            Divider()
                            val motion by container.motionCovers.progress.collectAsStateWithLifecycle()
                            val m = motion
                            // Its own name since 3.7.0 (Rubén, 16-dic: nothing twice in Ajustes): «Diseño»
                            // has «Portadas animadas de Apple Music», which ones to show.
                            SettingClick(
                                "Guardar portadas animadas en Jellyfin",
                                if (m?.running == true && m.total > 0) "${m.done}/${m.total}" else null,
                                onClick = { if (m?.running == true) container.motionCovers.stop() else dialog = Dialog.MOTION_COVERS },
                                toldInside = m == null,
                                subtitle = motionCoversSubtitle(m, s.appleSync),
                            )
                            Divider()
                            SettingSwitch(
                                "Mantener al día con Apple Music",
                                "Semanalmente, con Wi-Fi.",
                                s.appleSync,
                                { v -> update { it.copy(appleSync = v) } },
                            )
                            // 3.12.5 (Rubén, 23-dic): Apple Music's genre of each song, in Jellyfin too.
                            Divider()
                            SettingSwitch(
                                "Guardar géneros en Jellyfin",
                                "Sustituye el género de cada canción por el de Apple Music. No modifica los archivos y se puede deshacer en este dispositivo.",
                                s.genresToJellyfin,
                                { v -> container.appScope.launch { container.settings.update { it.copy(genresToJellyfin = v) }; if (v) container.appleGenres.start(again = true) } },
                            )
                            val genresVersion by container.appleGenres.version.collectAsStateWithLifecycle()
                            val changedGenres by androidx.compose.runtime.produceState(0, genresVersion, s.genresToJellyfin) { value = container.genreWriter.changed() }
                            if (changedGenres > 0) {
                                Divider()
                                val restoring by container.appleGenres.restoring.collectAsStateWithLifecycle()
                                SettingClick("Restaurar géneros originales", if (restoring) "Restaurando…" else if (changedGenres == 1) "1 canción" else "$changedGenres canciones", onClick = { if (!restoring) dialog = Dialog.GENRES_RESTORE })
                            }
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
                                toldInside = c !is com.rubengb.kalena.data.library.CollaborationSplitter.State.Running && c !is com.rubengb.kalena.data.library.CollaborationSplitter.State.Done && c !is com.rubengb.kalena.data.library.CollaborationSplitter.State.Failed,
                                subtitle = when (c) {
                                    is com.rubengb.kalena.data.library.CollaborationSplitter.State.Running -> when {
                                        c.total == 0 -> "Buscando las canciones afectadas…"
                                        c.waiting -> "Jellyfin está terminando de separar los artistas. Puedes salir de esta pantalla."
                                        else -> "Pidiendo a Jellyfin que vuelva a leer las canciones… Puedes salir de esta pantalla."
                                    }
                                    is com.rubengb.kalena.data.library.CollaborationSplitter.State.Done -> c.error
                                        ?: "Hecho: ${pluralEs(c.artists, "artista separado", "artistas separados")} en ${pluralEs(c.songs, "canción", "canciones")}. La música nueva se separa sola."
                                    is com.rubengb.kalena.data.library.CollaborationSplitter.State.Failed -> c.error
                                    else -> "Un artista por nombre en las canciones con varios juntos, cada uno con su página."
                                },
                            )
                        }
                    }
                    // «Reiniciar reproducciones» (Rubén, 15-oct; 3.6.45, Jorge, 7-dic: always there,
                    // as many times as wanted — it was once only).
                    val reset by container.playsReset.progress.collectAsStateWithLifecycle()
                    LaunchedEffect(reset?.ok) {
                        if (reset?.ok == true && !container.playsReset.announced) {
                            container.playsReset.announced = true
                            messenger.show("Reproducciones reiniciadas")
                        }
                    }
                    SettingsGroup("Reproducciones") {
                        run {
                            val r = reset
                            SettingClick(
                                "Reiniciar todas las reproducciones",
                                if (r?.running == true && r.total > 0) "${r.done}/${r.total}" else null,
                                onClick = { if (r?.running != true) dialog = Dialog.PLAYS_RESET },
                                toldInside = r?.running != true && r?.error == null,
                                subtitle = when {
                                    r?.running == true && r.total == 0 -> "Buscando las canciones escuchadas…"
                                    r?.running == true -> "Reiniciando… Puedes salir de esta pantalla."
                                    r?.error != null -> r.error
                                    else -> "Pone a 0 las reproducciones y borra el historial de Kalena."
                                },
                            )
                        }
                    }
                }

                SettingsCategory.CONNECTION -> {
                    SettingsGroup(onlyGroup("Servidor")) {
                        SettingClick("Estado", connectionText(connection), onClick = { container.endpoints.refresh() }, subtitle = "Toca para comprobar.", arrow = false)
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
                            subtitle = "Casa, exterior o automática.",
                            toldInside = true,
                            enabled = EndpointPolicy.availableModes(lan, wan).size > 1,
                        )
                        Divider()
                        SettingClick("Nombre del servidor", (session as? com.rubengb.kalena.data.session.SessionState.Active)?.session?.serverName ?: "—", onClick = {}, opens = false)
                        Divider()
                        SettingClick(
                            "Últimos intentos de conexión",
                            null,
                            onClick = { dialog = Dialog.CONNECTION_LOG },
                            subtitle = "Diagnóstico de conexión.",
                        )
                        if (wan != null && !wan.isHttps) {
                            SettingNote("⚠ La dirección exterior usa HTTP sin cifrar: el token y la música viajan sin protección. Usa HTTPS (por ejemplo, con un proxy inverso).")
                        }
                    }
                }

                SettingsCategory.ABOUT -> SettingsGroup(onlyGroup("Kalena")) {
                    if (Sonora.visual.material) SettingNote(ABOUT_DESCRIPTION) else Text(
                        ABOUT_DESCRIPTION,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Sonora.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                    Divider()
                    SettingClick("Versión", BuildConfig.VERSION_NAME, onClick = {}, opens = false)
                    Divider()
                    var credits by remember { mutableStateOf(false) }
                    SettingClick("Créditos", "RubenGB y JorgeLion", onClick = { credits = true })
                    if (credits) CreditsSheet(onDismiss = { credits = false })
                    Divider()
                    var licenses by remember { mutableStateOf(false) }
                    SettingClick("Licencias", "Bibliotecas de código abierto", onClick = { licenses = true })
                    if (licenses) LicensesSheet(onDismiss = { licenses = false })
                }
            }
          }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/** "Letras → Letras sin conexión": saved lyrics, automatic saving and storage. */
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
        "Para verlas sin conexión.",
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
        "Aunque no abras la letra.",
        s.lyricsAutoSave,
        { v -> update { it.copy(lyricsAutoSave = v) } },
        enabled = s.lyricsCacheEnabled,
    )
    Divider()
    SettingClick(
        "Borrar letras guardadas",
        "${pluralEs(saved.first, "letra", "letras")} · ${formatBytes(saved.second)}",
        arrow = false,
        onClick = {
            scope.launch {
                container.lyrics.clearCache()
                refresh++
                messenger.show("Letras guardadas borradas")
            }
        },
        subtitle = "No afecta a las descargas.",
        enabled = saved.first > 0,
    )
    SettingNote(
        "Las letras de las descargas (${pinned.first}) siempre están disponibles sin conexión. " +
            "Se guardan hasta ${com.rubengb.kalena.di.AppContainer.LYRICS_CACHE_MAX} más; al llegar al límite se borran las menos usadas.",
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
private fun SoundLogDialog(log: com.rubengb.kalena.player.audio.SoundLog, onDismiss: () -> Unit) {
    val entries by log.entries.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val format = remember { java.text.SimpleDateFormat("d/M HH:mm:ss", java.util.Locale("es", "ES")) }
    val text = remember(entries) {
        "Kalena ${BuildConfig.VERSION_NAME} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}\n" +
            entries.joinToString("\n") { format.format(java.util.Date(it.at)) + "  " + it.text }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("graphic_eq") } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Registro del sonido") },
        text = {
            if (entries.isEmpty()) {
                if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogNote("Todavía no hay nada: se apunta mientras suena la música.")
                else Text("Todavía no hay nada: se apunta mientras suena la música.", color = Sonora.colors.textSecondary)
            } else {
                // Material 3.8.0 (Rubén, 17-dic): the entries in a soft block, the times in the theme's colour.
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).then(logBlock())) {
                    items(entries.size) { i ->
                        val e = entries[i]
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(format.format(java.util.Date(e.at)), style = MaterialTheme.typography.labelSmall, color = if (Sonora.visual.material) MaterialTheme.colorScheme.primary else Sonora.colors.textSecondary)
                            Text(e.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val share = {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_SUBJECT, "Registro del sonido de Kalena")
                    .putExtra(android.content.Intent.EXTRA_TEXT, text)
                context.startActivity(android.content.Intent.createChooser(send, "Enviar el registro").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            if (entries.isNotEmpty()) {
                if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogButton("Enviar", share) else TextButton(onClick = share) { Text("Enviar") }
            } else TextButton(onClick = onDismiss) { Text("Cerrar") }
        },
        dismissButton = {
            if (entries.isNotEmpty()) Row {
                TextButton(onClick = { log.clear() }) { Text("Borrar") }
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }
        },
    )
}

@Composable
private fun ConnectionLogDialog(log: com.rubengb.kalena.data.network.ConnectionLog, onDismiss: () -> Unit) {
    val entries by log.entries.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val format = remember { java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale("es", "ES")) }
    val text = entries.joinToString("\n") { format.format(java.util.Date(it.at)) + "  " + it.text }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("history") } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Últimos intentos de conexión") },
        text = {
            if (entries.isEmpty()) {
                if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogNote("Todavía nada desde que se abrió Kalena.")
                else Text("Todavía nada desde que se abrió Kalena.", color = Sonora.colors.textSecondary)
            } else {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).then(logBlock())) {
                    items(entries.size) { i ->
                        val e = entries[i]
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(format.format(java.util.Date(e.at)), style = MaterialTheme.typography.labelMedium, color = if (Sonora.visual.material) MaterialTheme.colorScheme.primary else Sonora.colors.textSecondary)
                            Spacer(Modifier.width(10.dp))
                            Text(e.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        dismissButton = {
            if (entries.isNotEmpty()) TextButton(onClick = {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText("Conexión de Kalena", text))
            }) { Text("Copiar") }
        },
    )
}

@Composable
private fun EndpointsDialog(lan: String, wan: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var l by remember { mutableStateOf(lan) }
    var w by remember { mutableStateOf(wan) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("dns") } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Direcciones del servidor") },
        text = if (Sonora.visual.material) {
            { MaterialEndpointsBody(l, { l = it }, w, { w = it }) }
        } else { {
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
        } },
        confirmButton = {
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogButton("Guardar", { onSave(l, w) }, enabled = l.isNotBlank() || w.isNotBlank())
            else TextButton(onClick = { onSave(l, w) }, enabled = l.isNotBlank() || w.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}




/**
 * «Revisar la biblioteca»: goes through the whole library and writes down what does not come out
 * (albums not found in Apple Music, moving covers not shown, artists without Apple's photo or logo,
 * songs without lyrics); then «Enviar informe» shares the file (only names).
 */
@Composable
private fun LibraryReportRow() {
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val state by container.libraryReport.state.collectAsStateWithLifecycle()
    val st = state
    SettingClick(
        "Revisar la biblioteca",
        if (st is com.rubengb.kalena.data.library.LibraryReport.State.Running && st.total > 0) "${st.done}/${st.total}" else null,
        arrow = false,
        onClick = {
            when (st) {
                is com.rubengb.kalena.data.library.LibraryReport.State.Running -> container.libraryReport.stop()
                is com.rubengb.kalena.data.library.LibraryReport.State.Done -> shareReport(context, st.file)
                else -> container.libraryReport.start()
            }
        },
        subtitle = when (st) {
            null -> "Detecta problemas en álbumes, portadas, fotos, logos y letras y genera un informe (solo incluye nombres)."
            is com.rubengb.kalena.data.library.LibraryReport.State.Running -> "${st.stage.removeSuffix("…")}… Toca para parar."
            is com.rubengb.kalena.data.library.LibraryReport.State.Done -> "${st.summary} Toca para enviar el informe."
            is com.rubengb.kalena.data.library.LibraryReport.State.Failed -> st.message
        },
    )
    if (st is com.rubengb.kalena.data.library.LibraryReport.State.Done || st is com.rubengb.kalena.data.library.LibraryReport.State.Failed) {
        Divider()
        SettingClick("Revisar otra vez", null, onClick = { container.libraryReport.start() }, subtitle = null, arrow = false)
    }
}

private fun shareReport(context: android.content.Context, file: java.io.File) {
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.recapshare", file)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            putExtra(android.content.Intent.EXTRA_SUBJECT, "Informe de la biblioteca de Kalena")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(send, "Enviar informe").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** What «Portadas animadas de Apple Music» says under its name (3.6.0). */
private fun motionCoversSubtitle(m: com.rubengb.kalena.data.artwork.MotionCovers.Progress?, keepUp: Boolean): String {
    val now = m?.album?.let { " · «$it»" }.orEmpty()
    val unchecked = if (m != null && m.failed > 0) " ${pluralEs(m.failed, "álbum no se pudo comprobar", "álbumes no se pudieron comprobar")} (sin respuesta de Apple o de Jellyfin)." else ""
    return when {
        m == null -> "Guarda en el servidor las portadas animadas de Apple Music."
        m.error != null -> m.error
        m.running && m.total == 0 -> "Leyendo tus álbumes…"
        m.running && m.trial -> "Buscando un álbum con portada animada… (${m.done}/${m.total})$now. Toca para parar."
        m.running -> "Poniendo… ${pluralEs(m.made, "puesta", "puestas")} hasta ahora$now. Toca para parar."
        m.trial && m.made > 0 -> "Puesta en «${m.album}». Mírala y, si te gusta, toca para poner las demás."
        m.trial && m.done < m.total -> "Parado. Toca para volver a empezar."
        m.trial -> "No se encontró ningún álbum nuevo para poner.$unchecked"
        m.done < m.total -> "Parado en ${m.done} de ${m.total}: ${pluralEs(m.made, "puesta", "puestas")}. Toca para seguir."
        else -> "Hecho: ${pluralEs(m.made, "portada animada puesta", "portadas animadas puestas")}.$unchecked" +
            if (keepUp) " Las de los álbumes nuevos se ponen solas con «Mantener al día»." else ""
    }
}

/**
 * «Guardar portadas animadas en Jellyfin» (3.6.0, Jorge, 24-nov): one to see first, or all.
 * Material 3 Expressive (Rubén, 17-dic): a picture over the title, what it does and what it costs
 * in cards, «Probar con uno» tonal and «Todos» filled.
 */
@Composable
internal fun MotionCoversDialog(onTrial: () -> Unit, onAll: () -> Unit, onDismiss: () -> Unit) {
    val material = Sonora.visual.material
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("animation") } } else null,
        title = { Text("Guardar portadas animadas en Jellyfin", textAlign = if (material) androidx.compose.ui.text.style.TextAlign.Center else null) },
        text = {
            if (material) {
                androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Kalena pone como portada de cada álbum de Jellyfin su portada animada de Apple Music (unos 8 segundos que se repiten sin saltos) " +
                            "y su primer fotograma como «Miniatura», como cuando se ponen a mano.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    )
                    com.rubengb.kalena.ui.material.MaterialDialogNote("Solo en los álbumes cuya portada es la misma imagen que la de Apple Music y no se mueve ya.")
                    com.rubengb.kalena.ui.material.MaterialDialogNote("Cada álbum tarda un poco y ocupa hasta 10 MB en el servidor: mejor con Wi-Fi y cargando.", symbol = "warning", warning = true)
                    Text("«Probar con uno» pone solo la primera que encuentre, para verla antes de hacer las demás.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Text(
                    "Kalena pone como portada de cada álbum de Jellyfin su portada animada de Apple Music (unos 8 segundos que se repiten sin saltos) " +
                        "y su primer fotograma como «Miniatura», como cuando se ponen a mano. Solo en los álbumes cuya portada es la misma imagen " +
                        "que la de Apple Music y no se mueve ya. Cada álbum tarda un poco y ocupa hasta 10 MB en el servidor: mejor con Wi-Fi y cargando.\n\n" +
                        "«Probar con uno» pone solo la primera que encuentre, para verla antes de hacer las demás.",
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = if (material) androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp) else androidx.compose.foundation.layout.Arrangement.Start) {
                if (material) {
                    androidx.compose.material3.FilledTonalButton(onClick = onTrial, shapes = androidx.compose.material3.ButtonDefaults.shapes()) { Text("Probar con uno") }
                    com.rubengb.kalena.ui.material.MaterialDialogButton("Todos", onAll)
                } else {
                    androidx.compose.material3.TextButton(onClick = onTrial) { Text("Probar con uno") }
                    androidx.compose.material3.TextButton(onClick = onAll) { Text("Todos") }
                }
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/**
 * «¿Reiniciar todas las reproducciones?». Material 3 Expressive (Rubén, 17-dic): a red picture,
 * what stays in a card, «No se puede deshacer» marked, and a red «Reiniciar».
 */
@Composable
internal fun PlaysResetDialog(onReset: () -> Unit, onDismiss: () -> Unit) {
    val material = Sonora.visual.material
    val what = "Todas tus canciones y artistas volverán a 0 reproducciones en Jellyfin («Reproducciones», «Más escuchadas» y «Escuchado recientemente» quedan vacíos) " +
        "y se borrará el historial de Kalena (el de «En este día»), en todos tus dispositivos."
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("restart_alt", danger = true) } } else null,
        title = { Text("¿Reiniciar todas las reproducciones?", textAlign = if (material) androidx.compose.ui.text.style.TextAlign.Center else null) },
        text = {
            if (material) {
                androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    Text(what, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    com.rubengb.kalena.ui.material.MaterialDialogNote("Tu música, playlists y favoritos no se tocan.")
                    com.rubengb.kalena.ui.material.MaterialDialogNote("No se puede deshacer.", symbol = "warning", warning = true)
                }
            } else Text("$what Tu música, playlists y favoritos no se tocan. No se puede deshacer.")
        },
        confirmButton = {
            if (material) com.rubengb.kalena.ui.material.MaterialDialogButton("Reiniciar", onReset, danger = true)
            else androidx.compose.material3.TextButton(onClick = onReset) { Text("Reiniciar") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Material 3.8.0: the logs' entries in a soft block (nothing in the other styles). */
@Composable
private fun logBlock(): Modifier =
    if (Sonora.visual.material) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 14.dp, vertical = 8.dp)
    else Modifier

/** Material 3 Expressive (Rubén, 17-dic): the two addresses as soft blocks and the note in a card. */
@Composable
internal fun MaterialEndpointsBody(lan: String, onLan: (String) -> Unit, wan: String, onWan: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
        com.rubengb.kalena.ui.material.MaterialDialogField(lan, onLan, label = "Casa (Wi-Fi / LAN)", placeholder = "http://192.168.1.100:8096", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        com.rubengb.kalena.ui.material.MaterialDialogField(wan, onWan, label = "Exterior (datos / WAN)", placeholder = "https://midominio.example/jellyfin", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        com.rubengb.kalena.ui.material.MaterialDialogNote("Se comprueba que ambas direcciones pertenezcan al mismo servidor Jellyfin.")
    }
}
