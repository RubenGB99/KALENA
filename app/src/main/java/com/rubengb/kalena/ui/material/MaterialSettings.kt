package com.rubengb.kalena.ui.material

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

/**
 * The prototype's Material 3 switch: 52 × 32, a 2 border; off, surface-container-highest with a
 * 16 handle in outline-variant at the left; on, primary with a 24 handle in on-primary showing a
 * tick. The handle moves on the prototype's overshooting curve (300 ms), the colours in 200.
 */
@Composable
fun MaterialSwitch(on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val back = cubicOvershoot
    val x by animateDpAsState(if (on) 22.dp else 6.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "swX")
    val d by animateDpAsState(if (on) 24.dp else 16.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "swD")
    val track by animateColorAsState(if (on) scheme.primary else scheme.surfaceContainerHighest, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "swTrack")
    val border by animateColorAsState(if (on) scheme.primary else scheme.outlineVariant, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "swBorder")
    val knob by animateColorAsState(if (on) scheme.onPrimary else scheme.outlineVariant, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "swKnob")
    Box(Modifier.size(52.dp, 32.dp).clip(RoundedCornerShape(16.dp)).background(track).border(2.dp, border, RoundedCornerShape(16.dp))) {
        Box(Modifier.align(Alignment.CenterStart).offset(x = x - 2.dp).size(d).clip(CircleShape).background(knob), contentAlignment = Alignment.Center) {
            if (on) MSym("check", size = 16.dp, tint = scheme.primary)
        }
    }
}

/** `cubic-bezier(.34, 1.3, .64, 1)`: the switch's handle overshoots a little. */
private val cubicOvershoot = CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f)

/** A row with a switch at its end; the whole row toggles it. */
@Composable
fun MaterialSwitchRow(title: String, summary: String?, on: Boolean, icon: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    MaterialSettingRow(
        title, summary, icon,
        modifier = Modifier.toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        enabled = enabled,
        end = { MaterialSwitch(on) },
    )
}

/** `.rdo`: a 20 ring (2) in on-surface-variant; chosen, in primary with a dot popping in. */
@Composable
fun MaterialRadioDot(on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val ring by animateColorAsState(if (on) scheme.primary else scheme.onSurfaceVariant, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "rdo")
    val pop = remember { Animatable(if (on) 1f else 0f) }
    LaunchedEffect(on) { if (on) { pop.snapTo(0f); pop.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial()) } else pop.snapTo(0f) }
    Box(Modifier.size(20.dp).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(10.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(CircleShape).background(scheme.primary))
    }
}

/** A row of a list of choices (`.srow.radio`): its texts and the dot. */
@Composable
fun MaterialChoiceRow(title: String, summary: String?, on: Boolean, onClick: () -> Unit) {
    MaterialSettingRow(title, summary, null, Modifier.selectable(selected = on, role = Role.RadioButton, onClick = onClick), end = { MaterialRadioDot(on) })
}

/**
 * The prototype's slider: a 16-high track (8 corners), primary up to the value and
 * secondary-container after; the thumb a 4 × 40 bar in primary ringed by 6 of the group's colour.
 */
@Composable
fun MaterialSlider(value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val span = range.endInclusive - range.start
    fun snap(f: Float): Float {
        val raw = range.start + f.coerceIn(0f, 1f) * span
        if (steps <= 0) return raw
        val n = steps + 1
        return range.start + (((raw - range.start) / span) * n).roundToInt() / n.toFloat() * span
    }
    Canvas(
        modifier.fillMaxWidth().height(40.dp)
            .semantics { contentDescription = label; stateDescription = value.roundToInt().toString() }
            .then(if (enabled) Modifier
                .pointerInput(range) { detectTapGestures { o -> onChange(snap(o.x / size.width)) } }
                .pointerInput(range) { detectHorizontalDragGestures { ch, _ -> ch.consume(); onChange(snap(ch.position.x / size.width)) } }
            else Modifier),
    ) {
        val f = ((value - range.start) / span).coerceIn(0f, 1f)
        val h = 16.dp.toPx()
        val top = (size.height - h) / 2
        val x = 2.dp.toPx() + f * (size.width - 4.dp.toPx())
        drawRoundRect(scheme.secondaryContainer, Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, h), CornerRadius(h / 2))
        if (x > 0f) drawRoundRect(scheme.primary, Offset(0f, top), androidx.compose.ui.geometry.Size(x, h), CornerRadius(h / 2))
        val ring = 6.dp.toPx()
        drawRoundRect(scheme.surfaceContainer, Offset(x - 2.dp.toPx() - ring, 0f), androidx.compose.ui.geometry.Size(4.dp.toPx() + 2 * ring, size.height), CornerRadius(2.dp.toPx() + ring))
        drawRoundRect(scheme.primary, Offset(x - 2.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height), CornerRadius(2.dp.toPx()))
    }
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
        MaterialPageBar(title, onBack, bar)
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

/**
 * «Ajustes» in style Material: the same list as Galaxy (`settingsHomeGroups`: Música, Aspecto,
 * Cuenta — Jorge, 3-nov, so the two styles are not two apps) drawn with the prototype's pieces:
 * a heading in primary over each group of rows on surface-container, each row with its symbol in
 * a 40 square, its summary and a chevron. Every row opens the same page as in Galaxy.
 */
@Composable
fun MaterialSettingsHome(contentPadding: PaddingValues) {
    val navigator = LocalNavigator.current
    val groups = com.rubengb.kalena.ui.settings.settingsHomeGroups()
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    com.rubengb.kalena.ui.settings.SettingsSearchBack(query) { query = "" }
    val results = com.rubengb.kalena.ui.settings.settingsSearchResults(query)
    MaterialSettingsPage("Ajustes", contentPadding, onBack = navigator::back) {
        // The search (3.6.20, Jorge, 5-dic): Material 3's search bar, as in Buscar.
        MaterialSettingsSearchBar(query, { query = it }, Modifier.padding(top = 8.dp))
        if (results != null) {
            if (results.isEmpty()) {
                MaterialSettingsNote(com.rubengb.kalena.ui.settings.noSettingsFound(query))
            } else {
                MaterialSettingsHeading(if (results.size == 1) "1 resultado" else "${results.size} resultados")
                MaterialSettingsGroup {
                    results.forEachIndexed { i, entry ->
                        if (i > 0) MaterialRowDivider()
                        MaterialSettingRow(
                            entry.title,
                            entry.path,
                            entry.category.symbol,
                            Modifier.clickable(role = Role.Button) { navigator.openSetting(entry.category.name, entry.title) },
                        )
                    }
                }
            }
            return@MaterialSettingsPage
        }
        groups.forEach { group ->
            MaterialSettingsHeading(group.title)
            MaterialSettingsGroup {
                group.rows.forEachIndexed { i, row ->
                    if (i > 0) MaterialRowDivider()
                    MaterialSettingRow(
                        row.category.title,
                        row.summary,
                        row.category.symbol,
                        Modifier.clickable(role = Role.Button) { navigator.openSettings(row.category.name) },
                    )
                }
            }
        }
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
        if (query.isNotEmpty()) Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { onQuery("") }.semantics { contentDescription = "Borrar búsqueda" },
            contentAlignment = Alignment.Center,
        ) { MSym("close", tint = scheme.onSurfaceVariant) }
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
