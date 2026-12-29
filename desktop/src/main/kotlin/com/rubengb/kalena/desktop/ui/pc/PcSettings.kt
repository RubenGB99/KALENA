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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.SettingsSection
import com.rubengb.kalena.desktop.ui.ProfilePicture
import com.rubengb.kalena.desktop.ui.ScrollList
import com.rubengb.kalena.desktop.ui.SettingsPage
import com.rubengb.kalena.desktop.ui.UpdatePanel
import com.rubengb.kalena.desktop.ui.icon

/** What this window does not have: Galaxy's bar at the top and the rows of its Biblioteca. */
private val PAGES = SettingsSection.entries - setOf(SettingsSection.BAR, SettingsSection.LIBRARY)

/** Ajustes: its pages at the left, the one open beside (the same settings as in Galaxy, that this window has). */
@Composable
internal fun PcSettings(app: AppState) {
    val on = app.settingsSection.takeIf { it in PAGES } ?: SettingsSection.HOME
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(226.dp).fillMaxHeight().padding(horizontal = 10.dp, vertical = 14.dp)) {
            T("Ajustes", 24, FontWeight.ExtraBold, m = Modifier.padding(start = 8.dp, bottom = 10.dp))
            PAGES.forEach { p ->
                val source = remember { MutableInteractionSource() }
                val hover by source.collectIsHoveredAsState()
                val here = p == on
                val name = if (p == SettingsSection.HOME) "Cuenta" else p.title
                Row(Modifier.fillMaxWidth().height(36.dp).rowBack(hover, here).hoverable(source).tap(name, source = source) { app.settingsSection = p }.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    I(if (p == SettingsSection.HOME) Icons.Rounded.Person else p.icon(), 17, if (here) S.onPrimaryContainer else S.onSurfaceVariant); Spacer(Modifier.width(12.dp))
                    T(name, 13, if (here) FontWeight.Bold else FontWeight.Medium, if (here) S.onPrimaryContainer else S.onSurface)
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(S.outlineVariant))
        androidx.compose.runtime.key(on) {
            ScrollList(app, Modifier.fillMaxSize().padding(start = 24.dp, end = 10.dp)) {
                item {
                    Box(Modifier.padding(end = 14.dp, top = 14.dp, bottom = 20.dp).widthIn(max = 860.dp)) {
                        when (on) {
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
