package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.BuildInfo
import com.rubengb.kalena.desktop.SettingsSection
import com.rubengb.kalena.desktop.data.StreamQuality

/**
 * Ajustes as Windows' own Settings (Jorge, 12-nov: «los ajustes que tiene Android (excepto lo que no
 * sea compatible o no tenga sentido en Windows) pero la disposición con los Ajustes de Windows;
 * Inicio sería la pantalla de Perfil»): at the left the user (picture, name, server) and the list
 * of pages, the one open marked with Windows' accent bar; at the right the page, its title big and
 * its settings in cards. Of the phone's, what Windows can do: Sonido (calidad, normalizar, modo
 * exclusivo), Reproducción (automática), Diseño, Barra de arriba, Biblioteca, Radio, plus what is
 * Windows' own (Minirreproductor, Almacenamiento, Actualizaciones). Not here: what needs the phone
 * (auriculares, gestos, coche, vídeo del artista) or what mpv cannot do yet (crossfade, ecualizador).
 */
@Composable
fun SettingsWindow(app: AppState) {
    val section = app.settingsSection
    Row(Modifier.fillMaxSize().padding(start = 16.dp, top = 8.dp)) {
        Column(Modifier.width(300.dp).fillMaxHeight().padding(end = 16.dp)) {
            // The user, as Windows' Settings shows the account at the top (a click opens «Inicio»).
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Inicio") { app.settingsSection = SettingsSection.HOME }
                    .pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProfilePicture(app, 64.dp)
                Column(Modifier.weight(1f)) {
                    Text(app.profile?.name ?: app.session?.userName.orEmpty(), style = Fluent.style(16, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.profile?.serverName ?: app.session?.server.orEmpty(), style = Fluent.style(13, color = Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            SettingsSection.entries.forEach { s ->
                NavRow(s.icon(), s.tint(), s.title, s == section) { app.settingsSection = s }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when (section) {
                SettingsSection.HOME -> ProfileScreen(app)
                SettingsSection.UPDATES -> ScrollList(app, Modifier.fillMaxSize().padding(start = 8.dp, end = 32.dp)) {
                    item { UpdatePanel(app, Modifier.padding(bottom = 32.dp)) }
                }
                else -> ScrollList(app, Modifier.fillMaxSize().padding(start = 8.dp, end = 32.dp)) {
                    item { Text(section.title, style = Fluent.style(28, FontWeight.SemiBold), modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)) }
                    item { Box(Modifier.widthIn(max = 1000.dp)) { SettingsPage(app, section) } }
                    item { Spacer(Modifier.height(32.dp)) }
                }
            }
        }
    }
}

/** Windows' coloured icons of its Settings list, one tone per page. */
internal fun SettingsSection.icon(): ImageVector = when (this) {
    SettingsSection.HOME -> Icons.Rounded.Home
    SettingsSection.SOUND -> Icons.Rounded.GraphicEq
    SettingsSection.PLAYBACK -> Icons.Rounded.PlayArrow
    SettingsSection.DESIGN -> Icons.Rounded.Palette
    SettingsSection.BAR -> Icons.Rounded.ViewDay
    SettingsSection.LIBRARY -> Icons.Rounded.LibraryMusic
    SettingsSection.RADIO -> Icons.Rounded.Radio
    SettingsSection.MINI -> Icons.Rounded.PictureInPictureAlt
    SettingsSection.STORAGE -> Icons.Rounded.Storage
    SettingsSection.ABOUT -> Icons.Rounded.Info
    SettingsSection.UPDATES -> Icons.Rounded.Sync
}

private fun SettingsSection.tint(): Color = when (this) {
    SettingsSection.HOME -> Color(0xFFF2B36B)
    SettingsSection.SOUND -> Color(0xFF6CC4F5)
    SettingsSection.PLAYBACK -> Color(0xFF7FD47A)
    SettingsSection.DESIGN -> Color(0xFFF08AB4)
    SettingsSection.BAR -> Color(0xFF9FA8F7)
    SettingsSection.LIBRARY -> Color(0xFFE59B5A)
    SettingsSection.RADIO -> Color(0xFFEF6F6F)
    SettingsSection.MINI -> Color(0xFF5FD1C4)
    SettingsSection.STORAGE -> Color(0xFFB9B9B9)
    SettingsSection.ABOUT -> Color(0xFF8AB6F9)
    SettingsSection.UPDATES -> Color(0xFF3FA3F0)
}

/** A row of the list: Windows' grey when open, with the accent's short bar at its left. */
@Composable
private fun NavRow(icon: ImageVector, tint: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.fillMaxWidth().height(40.dp).padding(vertical = 2.dp).clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color.White.copy(alpha = 0.07f) else if (hovered) Color.White.copy(alpha = 0.04f) else Color.Transparent)
            .hoverable(hover).clickable(onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand),
    ) {
        if (selected) Box(Modifier.align(Alignment.CenterStart).width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(LocalLook.current.highlight))
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Text(label, style = Fluent.style(14))
        }
    }
}

/** A card with a title, an explanation and, at its right, its control. */
@Composable
internal fun SettingRow(title: String, text: String?, control: @Composable () -> Unit) {
    SettingsCard {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(title, style = Fluent.style(14))
                if (text != null) Text(text, style = Fluent.style(12, color = Fluent.textSecondary))
            }
            control()
        }
    }
}

@Composable
internal fun SettingsGroup(title: String) = Group(title)

@Composable
private fun Group(title: String) {
    Text(title, style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
}

@Composable
internal fun SettingsPage(app: AppState, section: SettingsSection) {
    val p = app.prefs
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (section) {
            SettingsSection.SOUND -> {
                Group("Calidad")
                SettingsCard {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text("Calidad al reproducir", style = Fluent.style(14))
                        Text("«Original» es el archivo tal cual, sin pérdida. Menos calidad gasta menos datos.", style = Fluent.style(12, color = Fluent.textSecondary))
                        StreamQuality.entries.forEach { q ->
                            SettingRadio(q.label, q.description, p.streamQuality == q.name) { app.updatePrefs { it.copy(streamQuality = q.name) } }
                        }
                    }
                }
                // Material's window for a PC (29-dic): where it sounds.
                if (!app.look.galaxy) com.rubengb.kalena.desktop.ui.pc.OutputSetting(app)
                Group("Volumen")
                SettingRow("Normalizar volumen", "Que todas las canciones suenen igual de fuerte (con la ganancia de cada archivo).") {
                    Toggle(p.normalize) { on -> app.updatePrefs { it.copy(normalize = on) } }
                }
                Group("Para expertos")
                SettingRow("Modo exclusivo", "Windows deja la salida de sonido solo para Kalena, sin mezclar ni cambiar el formato (WASAPI exclusivo). Se aplica desde la siguiente canción.") {
                    Toggle(p.exclusive) { on -> app.updatePrefs { it.copy(exclusive = on) } }
                }
            }
            SettingsSection.PLAYBACK -> {
                Group("Al acabar")
                SettingRow("Reproducción automática", "Cuando se acaba la cola, sigue con canciones parecidas (la mezcla instantánea de Jellyfin).") {
                    Toggle(p.autoplay) { on -> app.updatePrefs { it.copy(autoplay = on) } }
                }
            }
            SettingsSection.DESIGN -> {
                Group("Estilo")
                SettingsCard {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        SettingRadio("Galaxy", "Oscuro, con el color de la carátula y las letras de Kalena.", p.galaxy) { app.setStyle(true) }
                        SettingRadio("Material", "Los colores de la carátula, como Material 3.", !p.galaxy) { app.setStyle(false) }
                    }
                }
                Group("Pantalla y movimiento")
                SettingRow("Reducir movimiento", if (p.galaxy) "Menos animaciones: las ondas de la barra no se mueven." else "Sin animaciones: todo cambia al momento.") {
                    Toggle(p.reduceMotion) { on -> app.setReduceMotion(on) }
                }
            }
            SettingsSection.BAR -> GeneralSettings(app, GeneralPart.BAR)
            SettingsSection.LIBRARY -> GeneralSettings(app, GeneralPart.LIBRARY)
            SettingsSection.MINI -> GeneralSettings(app, GeneralPart.MINI)
            SettingsSection.RADIO -> RadioSettings(app)
            SettingsSection.STORAGE -> {
                var bytes by remember { mutableLongStateOf(app.images.diskBytes()) }
                Group("Carátulas")
                SettingRow("Carátulas guardadas en este equipo", "${megabytes(bytes)}. Se guardan para que se vean al momento; si las borras, vuelven de Jellyfin cuando hagan falta.") {
                    FluentButton("Borrar", { app.images.clearDisk(); bytes = app.images.diskBytes(); app.say("Carátulas borradas") })
                }
            }
            SettingsSection.ABOUT -> {
                Group("Kalena")
                SettingRow("Kalena para Windows", "Versión ${BuildInfo.VERSION}") {}
                SettingRow("Servidor", listOfNotNull(app.profile?.serverName, app.profile?.serverVersion?.let { "Jellyfin $it" }).joinToString(" · ").ifBlank { app.session?.server.orEmpty() }) {}
                Group("Licencias")
                SettingRow("Reproductor", "mpv (GPL / LGPL)") {}
                SettingRow("Tipografías", "Bricolage Grotesque (SIL Open Font License) · ZunekiKalena") {}
            }
            SettingsSection.HOME, SettingsSection.UPDATES -> Unit
        }
    }
}

private fun megabytes(bytes: Long): String = when {
    bytes < 1024 * 1024 -> "Menos de 1 MB"
    else -> "%.0f MB".format(bytes / 1024.0 / 1024.0)
}
