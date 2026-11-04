package com.rubengb.kalena.ui.material

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.network.ConnectionState
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.settings.SettingsCategory
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Perfil in style Material (prototype, 2-nov): your photo in Expressive's 9-lobed «cookie», your
 * name and server, two figures (hours heard this month, songs in the library), «Tu <mes> en
 * Kalena» — the month's summary, which takes the old Recap's place —, the shortcuts (Estilo,
 * Calidad de audio, Ajustes, Actualizaciones, Acerca de) and «Cerrar sesión». It is a tab: the
 * bar stays.
 */
@Composable
fun MaterialProfileScreen(contentPadding: PaddingValues, onOpenMonth: (YearMonth) -> Unit) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val session = container.sessionManager.activeSession()
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    var counts by remember { mutableStateOf<com.rubengb.kalena.domain.model.LibraryCounts?>(null) }
    var editingName by remember { mutableStateOf(false) }
    if (editingName) com.rubengb.kalena.ui.profile.EditDisplayNameDialog(onDismiss = { editingName = false })
    val month = remember { YearMonth.now() }
    var plays by remember { mutableStateOf<List<ListeningLog.Play>?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }
    // Each on its own: the month's figures (on the device) never wait for the server.
    LaunchedEffect(Unit) { plays = runCatching { container.listeningLog.month(month) }.getOrDefault(emptyList()) }
    LaunchedEffect(Unit) { runCatching { container.users.refresh() } }
    LaunchedEffect(Unit) { (outcome { container.library.counts() } as? Outcome.Success)?.let { counts = it.value } }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            when (val r = container.users.setAvatar(uri)) {
                is Outcome.Success -> messenger.show(if (r.value) "Foto de perfil actualizada en Jellyfin" else "Jellyfin no permitió el cambio; la foto se guardó solo en este dispositivo")
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
    if (confirmLogout) com.rubengb.kalena.ui.components.ConfirmDialog(
        title = "¿Cerrar sesión?",
        message = "Saldrás de tu servidor de Jellyfin en este dispositivo. Se borran la caché, la cola y lo personalizado en él.",
        confirmLabel = "Cerrar sesión",
        onConfirm = { container.appScope.launch { container.sessionManager.logout { container.api.logout() } } },
        onDismiss = { confirmLogout = false },
    )
    val monthName = month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("es-ES"))

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
    ) {
        Text("Perfil", style = MaterialTitles.screen(tablet), color = scheme.onSurface, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp))
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                Box {
                    Box(Modifier.size(88.dp).clip(CookieShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                        com.rubengb.kalena.ui.profile.UserAvatar(size = 88.dp, modifier = Modifier.clip(CookieShape))
                    }
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(scheme.primary)
                            .clickable(role = Role.Button, onClickLabel = "Cambiar foto de perfil") { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.PhotoCamera, contentDescription = "Cambiar foto de perfil", tint = scheme.onPrimary, modifier = Modifier.size(16.dp)) }
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(settings.localDisplayName ?: profile?.name ?: session?.userName.orEmpty(), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val up = connection is ConnectionState.Connected
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (up) Color(0xFF6DD58C) else scheme.outline))
                        Text(
                            "Jellyfin · ${session?.serverName ?: "—"} · ${if (up) "conectado" else "sin conexión"}",
                            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
            // The same figures as Galaxy's Perfil (Jorge, 4-nov): the month's hours, songs, albums and artists.
            fun n(v: Int?) = v?.let { "%,d".format(it).replace(',', '.') } ?: "—"
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(com.rubengb.kalena.ui.profile.monthHours(plays), "este mes", Modifier.weight(1f))
                Stat(n(counts?.songs), "canciones", Modifier.weight(1f))
                Stat(n(counts?.albums), "álbumes", Modifier.weight(1f))
                Stat(n(counts?.artists), "artistas", Modifier.weight(1f))
            }
            // The month's summary (instead of the old Recap).
            MonthCard(monthName, plays, onOpen = { onOpenMonth(month) }, modifier = Modifier.padding(top = 8.dp))
            // The server, as in Galaxy's Perfil.
            Group(Modifier.padding(top = 8.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("Servidor", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    com.rubengb.kalena.ui.profile.rememberServerLines().forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Text(k, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.width(140.dp))
                            Text(v, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                        }
                    }
                    Row(
                        Modifier.padding(top = 10.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { container.endpoints.refresh() }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Text("Reconectar", style = MaterialTheme.typography.labelLarge, color = scheme.primary, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            Group(Modifier.padding(top = 8.dp)) {
                Row1(Icons.Rounded.Edit, "Cambiar nombre visible", "Solo en esta app; tu usuario de Jellyfin no cambia") { editingName = true }
                Row1(Icons.Rounded.Palette, "Estilo", "Material · Galaxy disponible") { navigator.openSettings(SettingsCategory.APPEARANCE.name) }
                Row1(Icons.Rounded.HighQuality, "Calidad de audio", "${settings.wifiQuality.label} en Wi-Fi · ${settings.mobileQuality.label} con datos") { navigator.openSettings(SettingsCategory.SOUND.name) }
            }
            Group(Modifier.padding(top = 8.dp)) {
                Row1(Icons.Rounded.Settings, "Ajustes", "Reproducción, letras, radio…") { navigator.openSettings() }
                Row1(Icons.Rounded.SystemUpdate, "Actualizaciones", "Novedades de cada versión") { navigator.openUpdates() }
                Row1(Icons.Rounded.Info, "Acerca de Kalena", "Versión ${com.rubengb.kalena.BuildConfig.VERSION_NAME}") { navigator.openSettings(SettingsCategory.ABOUT.name) }
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { confirmLogout = true }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                Text("Cerrar sesión", style = MaterialTheme.typography.labelLarge, color = scheme.primary, modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                "Kalena ${com.rubengb.kalena.BuildConfig.VERSION_NAME} · Material",
                style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
            )
        }
    }
}

/** Expressive's «cookie» with 9 lobes (the prototype's avatar). */
val CookieShape = GenericShape { size, _ ->
    val n = 9
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r0 = minOf(cx, cy)
    for (i in 0..360 step 2) {
        val t = i * PI / 180
        val r = r0 * (0.88 + 0.12 * cos(n * t))
        val x = (cx + r * cos(t)).toFloat()
        val y = (cy + r * sin(t)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainer).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = scheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2)
    }
}

/**
 * What the month's card says under its title: hours, songs and the artist heard most
 * («0 h · 1 canciones · Emilia»), or that nothing was heard yet. Shared with Galaxy's Perfil.
 */
fun monthLine(plays: List<ListeningLog.Play>?): String {
    val songs = plays?.map { it.id }?.distinct()?.size
    val topArtist = plays?.flatMap { p -> p.artists.take(1).map { it to p.ms } }?.groupBy({ it.first }, { it.second })?.maxByOrNull { it.value.sum() }?.key
    val hours = plays?.let { it.sumOf { p -> p.ms } / 3_600_000 }
    return listOfNotNull(hours?.let { "$it h" }, songs?.let { "$it canciones" }, topArtist).joinToString(" · ").ifEmpty { "Aún no has escuchado nada este mes" }
}

/** «Tu <mes> en Kalena»: the month's colours behind, what it holds, and play to open it. */
@Composable
private fun MonthCard(monthName: String, plays: List<ListeningLog.Play>?, onOpen: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.tertiaryContainer)))
            .clickable(role = Role.Button, onClickLabel = "Ver tu mes", onClick = onOpen),
    ) {
        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 80.dp, bottom = 16.dp)) {
            Text("TU RESUMEN", style = MaterialTheme.typography.labelSmall, color = scheme.onPrimaryContainer.copy(alpha = 0.8f))
            // «noviembre», «septiembre»: the title's size lets the longest months fit on a phone.
            Text("Tu $monthName en Kalena", style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750)), color = scheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                monthLine(plays),
                style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimaryContainer.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(16.dp).size(48.dp).clip(CircleShape).background(scheme.onPrimaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = scheme.primaryContainer)
        }
    }
}

@Composable
private fun Group(modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) { content() }
}

@Composable
private fun Row1(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

