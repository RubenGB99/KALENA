package com.rubengb.kalena.ui.material

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.BuildConfig
import com.rubengb.kalena.data.settings.PlayerStyle
import com.rubengb.kalena.data.settings.StreamQuality
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsCategory
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * Ajustes in style Material, exactly the prototype's pages (`PAGES`, `settings_css`): a page bar
 * (back arrow and the title 750 24/32), the body with 16 at the sides, groups of rows on
 * surface-container with 24 corners and a hairline between rows (outline-variant at 60 %); a row
 * is 12 × 16 with its icon in a 40 square of 12 corners in secondary-container, the title body-l,
 * the summary body-m and a chevron, a switch or a radio dot at the end; headings in title-m primary.
 * The values are the app's own settings.
 */

private val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** `.sp-bar`: the back arrow (48) and the page's title, 750 24/32. */
@Composable
fun MaterialPageBar(title: String, onBack: () -> Unit, behavior: androidx.compose.material3.TopAppBarScrollBehavior? = null) {
    // Material 3 Expressive's flexible top app bar (Rubén, 16-dic: «que no quede nada sin cambiar»):
    // the title big under the arrow, shrinking into the bar beside it as the page goes up.
    if (behavior != null) {
        val scheme = MaterialTheme.colorScheme
        androidx.compose.material3.MediumFlexibleTopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
            navigationIcon = { IconButton48("arrow_back", "Atrás", tint = scheme.onSurface, onClick = onBack) },
            scrollBehavior = behavior,
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = scheme.surface, scrolledContainerColor = scheme.surface, titleContentColor = scheme.onSurface),
        )
        return
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton48("arrow_back", "Atrás", tint = MaterialTheme.colorScheme.onSurface, onClick = onBack)
        Text(title, style = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(750), fontSize = 24.sp, lineHeight = 32.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
    }
}

/** `.s-h`: a heading over a group (title-m in primary; 22 above, 8 below, 4 in). */
@Composable
fun MaterialSettingsHeading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 22.dp, bottom = 8.dp).semantics { heading() })
}

/** `.s-note`: a note (body-m, on-surface-variant). */
@Composable
fun MaterialSettingsNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp))
}

/** `.sgroup`: rows on surface-container with 24 corners, 8 above; the rows draw their own hairline. */
@Composable
fun MaterialSettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer), content = content)
}

/** The hairline between two rows of a group. */
@Composable
fun MaterialRowDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)))
}

/** `.srow`: icon (optional), title and summary, and what goes at its end. */
@Composable
fun MaterialSettingRow(
    title: String,
    summary: String?,
    icon: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    end: (@Composable () -> Unit)? = { MSym("chevron_right", tint = MaterialTheme.colorScheme.onSurfaceVariant) },
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.38f }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
            MSym(icon, tint = scheme.onSecondaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
            // Whole (audit of 13-nov: cut at two lines, «Tipografía de las letras», «Posición de las
            // letras», «Igualar volumen», «Buscar letras en lrc.red»… ended in «....» unread).
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        end?.invoke()
    }
}

/** Material 3's switch, the row toggling it (3.8.5: the official one). */
@Composable
fun MaterialSwitch(on: Boolean, interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null) {
    // 3.8.5 (Rubén, 17-dic: «lo que pueda llevar Material le pones el Material nuevo con sus animaciones»):
    // Material 3's own switch (the handle grows when on and while pressed, with its tick), not a drawing of it.
    androidx.compose.material3.Switch(
        checked = on,
        onCheckedChange = null,
        interactionSource = interactionSource,
        thumbContent = if (on) { { MSym("check", size = androidx.compose.material3.SwitchDefaults.IconSize, tint = MaterialTheme.colorScheme.primary) } } else null,
    )
}

/** A row with a switch at its end; the whole row toggles it. */
@Composable
fun MaterialSwitchRow(title: String, summary: String?, on: Boolean, icon: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    MaterialSettingRow(
        title, summary, icon,
        // The row's press reaches the switch, whose handle grows as Material's does.
        modifier = Modifier.toggleable(value = on, enabled = enabled, role = Role.Switch, interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, onValueChange = onChange),
        enabled = enabled,
        end = { MaterialSwitch(on, source) },
    )
}

/** Material 3's radio button, the row choosing it (3.8.5: the official one). */
@Composable
fun MaterialRadioDot(on: Boolean) {
    // 3.8.5: Material 3's own radio button (its dot grows in), the row choosing it.
    androidx.compose.material3.RadioButton(selected = on, onClick = null)
}

/** A row of a list of choices (`.srow.radio`): its texts and the dot. */
@Composable
fun MaterialChoiceRow(title: String, summary: String?, on: Boolean, onClick: () -> Unit) {
    MaterialSettingRow(title, summary, null, Modifier.selectable(selected = on, role = Role.RadioButton, onClick = onClick), end = { MaterialRadioDot(on) })
}

/** Material 3 Expressive's slider (3.8.5: the official one). */
@Composable
fun MaterialSlider(value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // 3.8.5 (Rubén, 17-dic): Material 3 Expressive's own slider: the thick track, the bar of a handle
    // that narrows while held, the gap around it and the stop dots of each step.
    androidx.compose.material3.Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        steps = steps.coerceAtLeast(0),
        enabled = enabled,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
    )
}

/** `.seg`: segmented buttons (40 high, an outline, the chosen one in secondary-container with a tick). */
@Composable
fun <T> MaterialSegmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, scheme.outlineVariant, RoundedCornerShape(20.dp))) {
        options.forEachIndexed { i, o ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxSize().weight(0.001f).background(scheme.outlineVariant))
            val on = o == selected
            val tick by animateDpAsState(if (on) 18.dp else 0.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "segTick")
            Row(
                Modifier.weight(1f).fillMaxSize().background(if (on) scheme.secondaryContainer else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(o) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(tick).clip(RoundedCornerShape(0.dp))) { if (tick > 0.dp) MSym("check", size = 18.dp, tint = scheme.onSecondaryContainer) }
                if (tick > 0.dp) Spacer(Modifier.width(6.dp))
                Text(label(o), style = MaterialTheme.typography.labelLarge, color = if (on) scheme.onSecondaryContainer else scheme.onSurface)
            }
        }
    }
}

/** A settings page in style Material: the bar and a scrolling body with 16 at the sides. */
@Composable
fun MaterialSettingsPage(title: String, contentPadding: PaddingValues, onBack: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val bar = androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().nestedScroll(bar.nestedScrollConnection)) {
        // 3.8.5 (the review of the rest of Material): on the tablet the arrow and the title go over the
        // centred column too (as Perfil, audit of 13-nov: not the title at the far left and the rest centred).
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxWidth()) { MaterialPageBar(title, onBack, bar) }
        }
        // At most 720 wide, centred (on a tablet the rows went from edge to edge, 1250 wide: the
        // limit came after filling the screen and did nothing; audit of 13-nov).
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
                content = body,
            )
        }
    }
}

/** Whether «Ajustes» keeps its list beside the section: the tablet lying down (by the screen's width: by the page's it jumped as the player opened beside it). */
@Composable
internal fun settingsBeside(): Boolean = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT &&
    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 1100

/** The section is drawn beside the list: its page has no arrow of its own. */
internal val LocalSettingsBeside = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The title of a section beside the list. */
@Composable
internal fun MaterialPaneTitle(title: String) = Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    Text(title, Modifier.widthIn(max = 752.dp).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight(800)), color = MaterialTheme.colorScheme.onSurface)
}

/**
 * «Ajustes» in style Material (3.16.5; Rubén, 26-dic: «la 3 con todo bien ordenado en su categoría»):
 * the same list as Galaxy's (`settingsHomeGroups`), a line for each section with what it is set to
 * at its end, no boxes and no explanations.
 */
@Composable
fun MaterialSettingsHome(contentPadding: PaddingValues) {
    val navigator = LocalNavigator.current
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.TopCenter) {
        SettingsList(contentPadding, null, Modifier.widthIn(max = 720.dp).fillMaxWidth(), { navigator.openSettings(it.name) }) { navigator.openSetting(it.category.name, it.title) }
    }
}

/** The list at the left and the section at the right (tablet lying down): choosing one opens it there, with nothing to go back from. */
@Composable
internal fun MaterialSettingsPanes(contentPadding: PaddingValues, category: SettingsCategory?, focus: String?, section: @Composable (SettingsCategory, String?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var chosen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(category ?: SettingsCategory.SOUND) }
    var option by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(focus) }
    // Each opening is a new one: the same option searched twice lights up twice.
    var opening by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    fun open(c: SettingsCategory, o: String?) { if (c != chosen || o != null) { chosen = c; option = o; opening++ } }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(scheme.surface)) {
        val list = minOf(400.dp, maxWidth * 0.4f)
        Row(Modifier.fillMaxSize()) {
            SettingsList(contentPadding, chosen, Modifier.width(list), { open(it, null) }) { open(it.category, it.title) }
            // (Under the clock's bar; the section's page asks for no room for it again.)
            Box(Modifier.weight(1f).fillMaxSize().statusBarsPadding().padding(top = 12.dp, end = 24.dp).clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(scheme.surfaceContainerLow)) {
                MaterialTheme(colorScheme = remember(scheme) { scheme.copy(surface = scheme.surfaceContainerLow, surfaceContainer = scheme.surfaceContainerHigh) }, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalSettingsBeside provides true) {
                        val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
                        androidx.compose.animation.AnimatedContent(
                            targetState = Triple(chosen, option, opening), modifier = Modifier.fillMaxSize(), label = "ajustes",
                            // The old one out first, then the new one in: never two pages read one over the other.
                            transitionSpec = {
                                if (still) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                else (fadeIn(tween(180, delayMillis = 70)) + slideInVertically(tween(240, delayMillis = 70, easing = Standard)) { it / 40 }) togetherWith fadeOut(tween(70))
                            },
                        ) { (c, o, _) -> section(c, o) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsList(contentPadding: PaddingValues, chosen: SettingsCategory?, modifier: Modifier, onOpen: (SettingsCategory) -> Unit, onFound: (com.rubengb.kalena.ui.settings.SettingsEntry) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val navigator = LocalNavigator.current
    val groups = com.rubengb.kalena.ui.settings.settingsHomeGroups()
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    com.rubengb.kalena.ui.settings.SettingsSearchBack(query) { query = "" }
    val results = com.rubengb.kalena.ui.settings.settingsSearchResults(query)
    val tablet = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    Column(modifier.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton48("arrow_back", "Atrás", tint = scheme.onSurface, onClick = navigator::back)
            Text("Ajustes", Modifier.padding(start = 6.dp).semantics { heading() }, style = MaterialTitles.screen(tablet), color = scheme.onSurface, maxLines = 1)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
            MaterialSettingsSearchBar(query, { query = it }, Modifier.padding(horizontal = 4.dp).padding(top = 8.dp))
            if (results != null) {
                if (results.isEmpty()) Box(Modifier.padding(horizontal = 4.dp, vertical = 12.dp)) { MaterialSettingsNote(com.rubengb.kalena.ui.settings.noSettingsFound(query)) }
                else {
                    SettingsListHead(if (results.size == 1) "1 resultado" else "${results.size} resultados")
                    results.forEach { e -> SettingsLine(e.category.symbol, e.title, e.path, null, false, false) { onFound(e) } }
                }
            } else groups.forEach { group ->
                SettingsListHead(group.title)
                group.rows.forEach { row -> SettingsLine(row.category.symbol, row.category.title, null, row.value, row.category == chosen, chosen == null) { onOpen(row.category) } }
            }
        }
    }
}

@Composable
private fun SettingsListHead(text: String) =
    Text(text, Modifier.padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)

/** One line of the list: its symbol, its name ([under]: where a result is) and what it is set to. */
@Composable
private fun SettingsLine(symbol: String, title: String, under: String?, value: String?, on: Boolean, chevron: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ground by animateColorAsState(if (on) scheme.surfaceContainerHighest else scheme.surfaceContainerHighest.copy(alpha = 0f), com.rubengb.kalena.ui.theme.Expressive.effects(), label = "settingsLine")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(22.dp)).background(ground)
            .then(if (chevron || under != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.selectable(selected = on, role = Role.Tab, onClick = onClick))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MSym(symbol, size = 26.dp, fill = on, tint = if (on) scheme.primary else scheme.onSurface)
        // (The name whole, on two lines if it has to; the value gives way.)
        Column(Modifier.weight(1f).padding(start = 18.dp, end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = scheme.onSurface)
            if (under != null) Text(under, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        if (value != null) Text(value, Modifier.widthIn(max = 130.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (chevron) MSym("chevron_right", Modifier.padding(start = 6.dp), size = 22.dp, tint = scheme.onSurfaceVariant)
    }
}

/** Material 3's search bar for «Ajustes» (3.6.20): a 56 dp pill in surface-container-high, as Buscar's. */
@Composable
fun MaterialSettingsSearchBar(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Row(
        modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainerHigh).clickable { focusRequester.requestFocus() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(start = 4.dp).size(48.dp), contentAlignment = Alignment.Center) {
            MSym("search", tint = scheme.onSurface)
        }
        Box(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Buscar en Ajustes", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) IconButton48("close", "Borrar búsqueda") { onQuery("") }
    }
}

/** The key of the prototype's «Calidad de audio» page (Material only). */
const val QUALITY_PAGE = "MATERIAL_QUALITY"

/** The prototype's «Calidad de audio»: a note, then «En Wi-Fi» and «Con datos móviles» as lists of choices. */
@Composable
fun MaterialQualityPage(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val s by container.settings.settings.collectAsStateWithLifecycle()
    MaterialSettingsPage("Calidad de audio", contentPadding, onBack = navigator::back) {
        MaterialSettingsNote("Kalena siempre pide a tu servidor la mejor calidad que puede reproducir tu móvil.")
        MaterialSettingsHeading("En Wi-Fi")
        MaterialSettingsGroup {
            StreamQuality.entries.forEachIndexed { i, q ->
                if (i > 0) MaterialRowDivider()
                MaterialChoiceRow(q.label, q.description, s.wifiQuality == q) { scope.launch { container.settings.update { it.copy(wifiQuality = q) } } }
            }
        }
        MaterialSettingsHeading("Con datos móviles")
        MaterialSettingsGroup {
            StreamQuality.entries.forEachIndexed { i, q ->
                if (i > 0) MaterialRowDivider()
                MaterialChoiceRow(q.label, q.description, s.mobileQuality == q) { scope.launch { container.settings.update { it.copy(mobileQuality = q) } } }
            }
        }
    }
}

/**
 * The prototype's «Estilo» sheet: its heading and note, the two styles as cards (24 corners on
 * surface-container, the chosen one ringed in primary on secondary-container) with a preview of
 * each, and «Listo». Choosing Galaxy changes the whole app to it.
 */
@Composable
fun MaterialStyleSheet(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val s by container.settings.settings.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(s.playerStyle) }
    MaterialSheet(onDismiss = {
        if (chosen != s.playerStyle) scope.launch { container.settings.update { it.copy(playerStyle = chosen) } }
        onDismiss()
    }) { close ->
        val scheme = MaterialTheme.colorScheme
        Text("Estilo", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight(600)), color = scheme.onSurface)
        Text("Cambia el aspecto de toda la aplicación.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StyleCard(PlayerStyle.IMMERSIVE, "Material", "Material 3 Expressive · colores de la portada", chosen == PlayerStyle.IMMERSIVE, Modifier.weight(1f)) { chosen = PlayerStyle.IMMERSIVE }
            StyleCard(PlayerStyle.GALAXY, "Galaxy", "El estilo One UI de Kalena", chosen == PlayerStyle.GALAXY, Modifier.weight(1f)) { chosen = PlayerStyle.GALAXY }
        }
        MaterialButton("Listo", null, filled = true, onClick = close, modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
    }
}

@Composable
private fun StyleCard(style: PlayerStyle, name: String, desc: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) scheme.secondaryContainer else scheme.surfaceContainer, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "stileBg")
    val ring by animateColorAsState(if (on) scheme.primary else Color.Transparent, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "stileRing")
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(bg).border(2.dp, ring, RoundedCornerShape(24.dp))
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick).padding(12.dp),
    ) {
        val galaxy = style == PlayerStyle.GALAXY
        Column(
            Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(16.dp)).background(if (galaxy) Color.Black else scheme.surface).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val a = if (galaxy) Color(0xFF2A2A2E) else scheme.primaryContainer
            val b = if (galaxy) Color(0xFF2A2A2E) else scheme.secondaryContainer
            val c = if (galaxy) Color(0xFF3E91FF) else scheme.primary
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(if (galaxy) 6.dp else 18.dp)).background(a))
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(if (galaxy) 6.dp else 14.dp)).background(b))
            Box(Modifier.fillMaxWidth(0.6f).weight(1f).clip(RoundedCornerShape(if (galaxy) 6.dp else 20.dp)).background(c))
        }
        Text(name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.padding(top = 10.dp))
        Text(desc, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(500)), color = scheme.onSurfaceVariant)
    }
}

@Suppress("unused") private val keep: Dp = 0.dp
@Suppress("unused") private val keepSpring = spring<Float>()
@Suppress("unused") private val keepStd = Standard
