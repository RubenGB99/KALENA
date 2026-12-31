package com.rubengb.kalena.ui.settings

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.DarkSonoraColors
import com.rubengb.kalena.ui.theme.LocalSonoraColors
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Ajustes in Galaxy (Jorge, 31-dic, approved mock-up `docs/bocetos/ajustes.html`, as the settings of
 * his Samsung watch): almost black, the aurora of what plays coming in from the left and fading out to
 * the right; the options in groups on dark cards with fine lines; the icons in grey circles; what an
 * option is set to under its name in the aurora's accent, lightened (never Galaxy's blue), and the
 * switches in it too; small grey headings. On a tablet the sections on the left, the one open on the
 * right. Only the look: the sections and what each one does are Material's (the norm of 30-dic).
 */
@Composable
internal fun GalaxySettings(
    contentPadding: PaddingValues,
    category: SettingsCategory?,
    focus: String?,
    section: @Composable (SettingsCategory, String?) -> Unit,
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val playing by container.player.state.collectAsStateWithLifecycle()
    val art = playing.current?.artwork
    val tones = com.rubengb.kalena.ui.theme.rememberArtworkColors(art)
    // The aurora's own colour, lightened so it reads on the dark cards; nothing playing, a soft pink.
    val accent = if (art == null) Color(0xFFF28DB2) else lerp(tones.vivid.firstOrNull() ?: tones.vibrant, Color.White, 0.42f)
    Box(Modifier.fillMaxSize().background(GalaxySettingsGround)) {
        com.rubengb.kalena.ui.theme.CoverAurora(
            art, side = true, paused = com.rubengb.kalena.ui.theme.coverAuroraPaused(),
            fallback = { Box(Modifier.fillMaxSize().background(GalaxySettingsGround)) },
        )
        // Dark in both themes: the page is almost black, as the watch's.
        CompositionLocalProvider(LocalSonoraColors provides DarkSonoraColors.copy(accent = accent)) {
            if (com.rubengb.kalena.ui.material.settingsBeside()) GalaxySettingsPanes(contentPadding, category, focus, section)
            else if (category == null) GalaxySettingsIndex(contentPadding, null, Modifier.fillMaxSize()) { navigator.openSettings(it.name) }
            else section(category, focus)
        }
    }
}

/** The list at the left and the section at the right (a tablet lying down), as Material's. */
@Composable
private fun GalaxySettingsPanes(contentPadding: PaddingValues, category: SettingsCategory?, focus: String?, section: @Composable (SettingsCategory, String?) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(category ?: SettingsCategory.SOUND) }
    var option by rememberSaveable { mutableStateOf(focus) }
    var opening by rememberSaveable { mutableIntStateOf(0) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val list = minOf(400.dp, maxWidth * 0.4f)
        Row(Modifier.fillMaxSize()) {
            GalaxySettingsIndex(contentPadding, chosen, Modifier.width(list).fillMaxSize()) { if (it != chosen) { chosen = it; option = null; opening++ } }
            Box(Modifier.weight(1f).fillMaxSize()) {
                CompositionLocalProvider(com.rubengb.kalena.ui.material.LocalSettingsBeside provides true) {
                    val still = Sonora.visual.reduceMotion
                    androidx.compose.animation.AnimatedContent(
                        targetState = Triple(chosen, option, opening), modifier = Modifier.fillMaxSize(), label = "ajustesGalaxy",
                        // The old one out first, then the new one in: never two pages read one over the other.
                        transitionSpec = {
                            if (still) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                            else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180, delayMillis = 70)) togetherWith
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(70))
                        },
                    ) { (c, o, _) -> section(c, o) }
                }
            }
        }
    }
}

/** The sections: «Buscar un ajuste» and then the four groups (Escuchar, Tu música, Aspecto, Kalena) on dark cards. */
@Composable
private fun GalaxySettingsIndex(contentPadding: PaddingValues, chosen: SettingsCategory?, modifier: Modifier, onOpen: (SettingsCategory) -> Unit) {
    val navigator = LocalNavigator.current
    val groups = settingsHomeGroups()
    var query by rememberSaveable { mutableStateOf("") }
    SettingsSearchBack(query) { query = "" }
    val results = settingsSearchResults(query)
    // ⌕ inside a section comes here with the field ready to type.
    val typeNow = remember { GalaxySettingsSearch.pending.also { GalaxySettingsSearch.pending = false } }
    Column(modifier.verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
        SettingsTopBar("Ajustes", onBack = navigator::back, searchable = false)
        com.rubengb.kalena.ui.library.SearchField(query, { query = it }, placeholder = "Buscar un ajuste", horizontalPadding = 12.dp, autoFocus = typeNow)
        Spacer(Modifier.height(6.dp))
        if (results != null) GalaxySettingsResults(query, results)
        else groups.forEach { group ->
            Column(Modifier.galaxySettingsCard()) {
                group.rows.forEachIndexed { i, row ->
                    if (i > 0) SettingDivider()
                    GalaxyCategoryRow(row, row.category == chosen) { onOpen(row.category) }
                }
            }
        }
    }
}

/** A section in the list: its icon in a grey circle, its name and, under it in the accent, what it is set to. */
@Composable
private fun GalaxyCategoryRow(row: SettingsHomeRow, selected: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (selected) Modifier.background(Color.White.copy(alpha = 0.07f)) else Modifier)
            .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(row.category.icon, contentDescription = null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(row.category.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = Sonora.colors.textPrimary)
            row.value?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.accent, maxLines = 1) }
        }
    }
}

/** «¿Buscas algo más?» at the end of a section: options of other sections that go with it, as the watch's. */
@Composable
internal fun GalaxyMoreLinks(category: SettingsCategory) {
    val navigator = LocalNavigator.current
    val context = rememberSettingsSearchContext()
    val links = remember(category, context) {
        RELATED[category].orEmpty().mapNotNull { title -> SettingsIndex.entries.firstOrNull { it.title == title && it.category != category && it.shown(context) } }
    }
    if (links.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 18.dp)) {
        Text("¿Buscas algo más?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
        Spacer(Modifier.height(4.dp))
        links.forEach { e ->
            Text(
                e.title, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.accent,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { navigator.openSetting(e.category.name, e.title) }.padding(vertical = 6.dp),
            )
        }
    }
}

/** Galaxy's ⌕ in a section: the list's search opens ready to type. */
internal object GalaxySettingsSearch {
    var pending = false
}

/** A dark card of options (the watch's): rounded 22, almost black, over the aurora. */
internal fun Modifier.galaxySettingsCard(): Modifier =
    padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(22.dp)).background(GalaxySettingsCardColour)

internal val GalaxySettingsCardColour = Color(0xE01C1C20)
private val GalaxySettingsGround = Color(0xFF0B0B0D)

/** For each section, options of the others that go with it (every title is one of [SettingsIndex]'s). */
private val RELATED: Map<SettingsCategory, List<String>> = mapOf(
    SettingsCategory.SOUND to listOf("Calidad de descarga", "Salida de audio", "Reanudar al reconectar"),
    SettingsCategory.PLAYBACK to listOf("Crossfade", "Igualar volumen", "Botones aleatorio y repetir"),
    SettingsCategory.LYRICS to listOf("Tipografía", "Guardar en Jellyfin"),
    SettingsCategory.CACHE to listOf("Con datos móviles", "Guardar letras en el dispositivo"),
    SettingsCategory.APPEARANCE to listOf("Tamaño de la portada", "Logo de Kalena", "Aspecto de la letra"),
    SettingsCategory.PLAYER to listOf("Estilo", "Aspecto de la letra", "Mostrar letras"),
    SettingsCategory.HOME to listOf("Estilo", "Favoritos"),
    SettingsCategory.LIBRARY to listOf("Calidad de descarga", "Portadas animadas"),
    SettingsCategory.CONNECTION to listOf("Con datos móviles", "Descargar solo con Wi-Fi"),
)
