package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.SettingsSection
import com.rubengb.kalena.desktop.StartWithWindows
import com.rubengb.kalena.desktop.player.Engine
import com.rubengb.kalena.desktop.ui.ProfilePicture
import com.rubengb.kalena.desktop.ui.ScrollList
import com.rubengb.kalena.desktop.ui.SettingRadio
import com.rubengb.kalena.desktop.ui.SettingRow
import com.rubengb.kalena.desktop.ui.SettingsCard
import com.rubengb.kalena.desktop.ui.SettingsGroup
import com.rubengb.kalena.desktop.ui.SettingsPage
import com.rubengb.kalena.desktop.ui.Toggle
import com.rubengb.kalena.desktop.ui.UpdatePanel
import com.rubengb.kalena.desktop.ui.icon
import kotlinx.coroutines.delay

/** What this window does not have: Galaxy's bar at the top and the rows of its Biblioteca. */
private val PAGES = SettingsSection.entries - setOf(SettingsSection.BAR, SettingsSection.LIBRARY)

/** Ajustes: its pages at the left, the one open beside (the same settings as in Galaxy, that this window has). */
@Composable
internal fun PcSettings(app: AppState) {
    val own = app.pc.ownPage
    val window = own.isNotEmpty()
    val on = app.settingsSection.takeIf { it in PAGES } ?: SettingsSection.HOME
    // Opened at a page of its own (Actualizaciones, from its notice; Radio, from Radio).
    val first = remember { app.settingsSection }
    LaunchedEffect(app.settingsSection) { if (app.settingsSection != first) app.pc.windowPage = false }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(226.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 14.dp)) {
            T("Ajustes", 24, FontWeight.ExtraBold, m = Modifier.padding(start = 8.dp, bottom = 10.dp))
            PAGES.forEach { p ->
                if (p == SettingsSection.DESIGN) {
                    Page(Icons.Rounded.DesktopWindows, "Ventana", own == "VENTANA") { app.pc.ownPage = "VENTANA" }
                    Page(Icons.Rounded.Home, "Inicio", own == "INICIO") { app.pc.ownPage = "INICIO" }
                }
                Page(if (p == SettingsSection.HOME) Icons.Rounded.Person else p.icon(), if (p == SettingsSection.HOME) "Cuenta" else p.title, !window && p == on) { app.settingsSection = p; app.pc.windowPage = false }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(S.outlineVariant))
        androidx.compose.runtime.key(on, own) {
            ScrollList(app, Modifier.fillMaxSize().padding(start = 24.dp, end = 10.dp)) {
                item {
                    Box(Modifier.padding(end = 14.dp, top = 14.dp, bottom = 20.dp).widthIn(max = 860.dp)) {
                        if (own == "INICIO") Column { T("Inicio", 28, FontWeight.ExtraBold, m = Modifier.padding(bottom = 14.dp)); HomePage(app) } else if (window) Column { T("Ventana", 28, FontWeight.ExtraBold, m = Modifier.padding(bottom = 14.dp)); WindowPage(app) } else when (on) {
                            SettingsSection.HOME -> Account(app)
                            SettingsSection.UPDATES -> UpdatePanel(app)
                            else -> Column { T(on.title, 28, FontWeight.ExtraBold, m = Modifier.padding(bottom = 14.dp)); SettingsPage(app, on) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Account(app: AppState) = Column {
    LaunchedEffect(Unit) { app.loadProfile() }
    val p = app.profile
    Row(verticalAlignment = Alignment.CenterVertically) {
        ProfilePicture(app, 84.dp); Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) { T(p?.name ?: app.session?.userName.orEmpty(), 28, FontWeight.ExtraBold); T("Usuario de Jellyfin", 13, c = S.onSurfaceVariant) }
    }
    Spacer(Modifier.height(20.dp))
    fun n(x: Int?) = x?.let { "%,d".format(java.util.Locale.forLanguageTag("es-ES"), it) } ?: "…"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(S.surfaceContainer).padding(horizontal = 16.dp, vertical = 8.dp)) {
        listOf("Servidor" to (p?.serverName ?: "…"), "Dirección" to app.session?.server.orEmpty(), "Jellyfin" to (p?.serverVersion ?: "…"), "Canciones" to n(p?.songs), "Álbumes" to n(p?.albums), "Artistas" to n(p?.artists)).forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) { T(k, 13, c = S.onSurfaceVariant, m = Modifier.width(140.dp)); T(v, 13, m = Modifier.weight(1f)) }
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(Icons.Rounded.Refresh, "Volver a conectar") { app.loadProfile(); app.pc.loadPlaylists() }
        Btn(Icons.AutoMirrored.Rounded.Logout, "Cerrar sesión") { app.signOut() }
    }
}

@Composable
private fun Page(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, here: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Row(Modifier.fillMaxWidth().height(36.dp).rowBack(hover, here).hoverable(source).tap(name, source = source, onClick = onClick).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        I(icon, 17, if (here) S.onPrimaryContainer else S.onSurfaceVariant); Spacer(Modifier.width(12.dp))
        T(name, 13, if (here) FontWeight.Bold else FontWeight.Medium, if (here) S.onPrimaryContainer else S.onSurface)
    }
}

/** A setting whose control is wide: beside its name, or under it when there is no room. */
@Composable
private fun Fitting(title: String, text: String?, control: @Composable () -> Unit) = androidx.compose.foundation.layout.BoxWithConstraints {
    if (maxWidth >= 520.dp) SettingRow(title, text, control)
    else SettingsCard { Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { T(title, 14); if (text != null) T(text, 12, c = S.onSurfaceVariant, lines = 2); Spacer(Modifier.height(8.dp)); control() } }
}

private val SIZES = listOf(90, 100, 110, 125, 150)
private val ROWS = listOf("COMPACT" to "Compactas", "NORMAL" to "Normales", "WIDE" to "Amplias")

/** What a program for a computer needs and the phone's does not (Rubén, 29-dic). */
/** Which sections Inicio shows, as on the phone. */
@Composable
private fun HomePage(app: AppState) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    com.rubengb.kalena.desktop.data.HomeSection.entries.forEach { s ->
        SettingRow(s.title, s.text) { Toggle(s.name !in app.prefs.homeHidden) { v -> app.updatePrefs { it.copy(homeHidden = if (v) it.homeHidden - s.name else it.homeHidden + s.name) } } }
    }
}

@Composable
private fun WindowPage(app: AppState) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val p = app.prefs
    SettingsGroup("Aspecto")
    Fitting("Tamaño de la interfaz", "Se suma a la escala de Windows.") { Choices(SIZES.map { "$it %" }, SIZES.indexOf(p.uiSize).coerceAtLeast(0)) { i -> app.updatePrefs { it.copy(uiSize = SIZES[i]) } } }
    Fitting("Filas de las listas", null) { Choices(ROWS.map { it.second }, ROWS.indexOfFirst { it.first == p.rows }.coerceAtLeast(0)) { i -> app.updatePrefs { it.copy(rows = ROWS[i].first) } } }
    Fitting("Columnas", "También con el botón derecho sobre sus títulos.") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Col.entries.filter { it != Col.TITLE && it != Col.LENGTH }.forEach { c ->
                val on = c.name !in p.hiddenColumns
                val source = remember { MutableInteractionSource() }
                val hover by source.collectIsHoveredAsState()
                Box(Modifier.height(30.dp).clip(RoundedCornerShape(8.dp)).background(if (on) S.primaryContainer else if (hover) S.surfaceContainerHighest else S.surfaceContainerHigh).hoverable(source)
                    .tap(c.label, source = source) { app.updatePrefs { it.copy(hiddenColumns = if (on) it.hiddenColumns + c.name else it.hiddenColumns - c.name) } }.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                    T(c.label, 12, FontWeight.SemiBold, if (on) S.onPrimaryContainer else S.onSurfaceVariant)
                }
            }
        }
    }
    SettingRow("Artistas con Apple Music", "Su foto ancha, su logo y su vídeo. A Apple solo se envían los nombres del artista y su música.") { Toggle(p.applePictures) { v -> app.updatePrefs { it.copy(applePictures = v) } } }
    SettingsGroup("Windows")
    if (StartWithWindows.possible) {
        var on by remember { mutableStateOf(StartWithWindows.isOn()) }
        SettingRow("Abrir Kalena al iniciar Windows", if (p.keepInTray) "Se queda junto al reloj, sin abrir la ventana." else null) {
            Toggle(on) { want -> if (StartWithWindows.set(want)) on = want else { on = StartWithWindows.isOn(); app.say("Windows no ha dejado cambiarlo.") } }
        }
    }
    SettingRow("Seguir junto al reloj al cerrar", "La música sigue sonando. «Salir», en su menú, la cierra del todo.") { Toggle(p.keepInTray) { v -> app.updatePrefs { it.copy(keepInTray = v) } } }
    SettingRow("Reproductor flotante", "La portada, encima de otros programas, al minimizar Kalena con música. Se esconde a pantalla completa.") { Toggle(p.floating) { v -> app.updatePrefs { it.copy(floating = v) } } }
    if (p.floating) SettingRow("Dejar el sitio a WindLion", "Con WindLion abierto, su isla hace de reproductor flotante y Kalena no saca el suyo.") { Toggle(p.islandYield) { v -> app.updatePrefs { it.copy(islandYield = v) } } }
    SettingRow("Avisar al cambiar de canción", "Un aviso de Windows mientras usas otro programa.") { Toggle(p.songNotice) { v -> app.updatePrefs { it.copy(songNotice = v) } } }
    SettingsGroup("Teclado")
    SettingRow("Atajos de teclado", "También con F1.") { Btn(null, "Ver atajos") { app.pc.keysShown = true } }
}

/** Ajustes → Sonido → Salida: the speakers or headphones it sounds through, as Windows names them. */
@Composable
fun OutputSetting(app: AppState) {
    val found by produceState<List<Engine.Output>?>(null) { while (true) { value = app.outputs(); delay(4_000) } }
    val chosen = app.prefs.audioDevice
    val list = listOf("auto" to "La de Windows") + found.orEmpty().map { it.name to it.label }
    SettingsGroup("Salida")
    SettingsCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            list.forEach { (name, label) -> SettingRadio(label, if (name == "auto") "Cambia sola al conectar unos cascos." else null, chosen == name) { app.updatePrefs { it.copy(audioDevice = name) } } }
            // Chosen before and not connected now.
            if (found != null && list.none { it.first == chosen }) SettingRadio("La elegida no está conectada", "Mientras tanto suena por la de Windows.", true) {}
        }
    }
}
