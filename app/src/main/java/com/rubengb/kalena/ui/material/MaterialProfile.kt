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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * name and server, two figures (hours heard this month, songs in the library), «Estadísticas
 * de escucha» (3.1.0, in place of «Tu <mes> en Kalena»), the shortcuts (Ajustes,
 * Actualizaciones, Acerca de) and «Cerrar sesión». It is a tab: the
 * bar stays.
 */
@Composable
fun MaterialProfileScreen(contentPadding: PaddingValues) {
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
    ) {
        // «Estadísticas de escucha» as an icon at the top right (Rubén, 10-nov, 13:21: «mejor que sea
        // un icono en el perfil arriba a la derecha»), level with the title.
        // Over the column below, not at the screen's edges (tablet: the title at the far left and the
        // rest in a centred column of 640, audit of 13-nov; on a phone the same).
        Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Perfil", style = MaterialTitles.screen(tablet), color = scheme.onSurface, modifier = Modifier.weight(1f))
            // 3.8.5: Material 3 Expressive's tonal icon button (squares up while pressed).
            val statsPress = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            androidx.compose.material3.FilledTonalIconButton(
                onClick = { navigator.openStats() },
                shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                interactionSource = statsPress,
                modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(48.dp).pressOf(statsPress) }.semantics { contentDescription = com.rubengb.kalena.ui.stats.StatsText.TITLE },
            ) { MSym("bar_chart", tint = scheme.onSecondaryContainer) }
        }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(settings.localDisplayName ?: profile?.name ?: session?.userName.orEmpty(), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        // Administrators: Galaxy's badge (3.3.0).
                        if (profile?.isAdministrator == true) MSym("verified", size = 20.dp, fill = true, tint = scheme.primary, modifier = Modifier.padding(start = 6.dp).semantics { contentDescription = "Administrador" })
                    }
                    // Who you are in Jellyfin, as Galaxy says it (the name here may be one of your own).
                    (profile?.name ?: session?.userName)?.takeIf { it.isNotBlank() }?.let { user ->
                        Text("Usuario de Jellyfin: $user", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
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
            MaterialProfileStats(com.rubengb.kalena.ui.profile.monthHours(plays), counts?.songs, counts?.albums, counts?.artists)
            Group(Modifier.padding(top = 8.dp)) {
                Row1(Icons.Rounded.Edit, "Cambiar nombre visible", "Solo en esta app; tu usuario de Jellyfin no cambia") { editingName = true }
                // No Estilo or Calidad de audio here (Jorge, 4-nov): both are in Ajustes.
            }
            Group(Modifier.padding(top = 8.dp)) {
                Row1(Icons.Rounded.Settings, "Ajustes", "Reproducción, letras, radio…") { navigator.openSettings() }
                // The installed version and its state, a dot when a new one is out (as Galaxy's, 3.3.0).
                val updates = container.updates
                val upState by updates.state.collectAsStateWithLifecycle()
                val latest by updates.latest.collectAsStateWithLifecycle()
                val newer = latest?.let { com.rubengb.kalena.data.update.UpdateRules.compare(it.version, updates.currentVersion) > 0 } == true
                val upStatus = com.rubengb.kalena.ui.update.updateStatusText(upState, latest, updates.currentVersion)
                Row1(Icons.Rounded.SystemUpdate, "Actualizaciones", upStatus ?: "Versión ${updates.currentVersion}", dot = newer) { navigator.openUpdates() }
                Row1(Icons.Rounded.Info, "Acerca de Kalena", "Versión ${com.rubengb.kalena.BuildConfig.VERSION_NAME}") { navigator.openSettings(SettingsCategory.ABOUT.name) }
            }
            // 3.8.5: Material 3 Expressive's text button (its corners tighten while pressed).
            com.rubengb.kalena.ui.components.TextButton(
                onClick = { confirmLogout = true },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp),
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

/** The month's hours, songs, albums and artists, four boxes of the same size whatever the numbers. */
@Composable
internal fun MaterialProfileStats(
    hours: String, songs: Int?, albums: Int?, artists: Int?,
    // Rubén, 22-dic: «en móvil abreviado y en tablet sin abreviar» (12,3 mil / 12.345).
    abbreviate: Boolean = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT,
) {
    fun n(v: Int?) = v?.let { if (abbreviate) shortCount(it) else "%,d".format(it).replace(',', '.') } ?: "—"
    // Each box as tall as the tallest (all the same, with a big number shrunk in one of them).
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(hours, "este mes", Modifier.weight(1f).fillMaxHeight(), 0)
        Stat(n(songs), "canciones", Modifier.weight(1f).fillMaxHeight(), 1)
        Stat(n(albums), "álbumes", Modifier.weight(1f).fillMaxHeight(), 2)
        Stat(n(artists), "artistas", Modifier.weight(1f).fillMaxHeight(), 3)
    }
}

/** 12.345 → «12,3 mil», 1.234.567 → «1,2 M» (as Spotify and YouTube); under 10.000, whole. */
internal fun shortCount(v: Int): String {
    fun one(x: Double) = if (x >= 100 || x % 1.0 < 0.05) "%d".format(x.toLong()) else "%.1f".format(java.util.Locale.forLanguageTag("es-ES"), x)
    return when {
        v >= 1_000_000 -> one(v / 100_000 / 10.0) + " M"
        v >= 10_000 -> one(v / 100 / 10.0) + " mil"
        else -> "%,d".format(v).replace(',', '.')
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier, index: Int) {
    val scheme = MaterialTheme.colorScheme
    // The new Material (16-nov, «con más color»): each figure in its own colour of the scheme,
    // the month's hours in the strongest; numbers bigger and heavier.
    val (bg, fg) = when (index) {
        0 -> scheme.primary to scheme.onPrimary
        1 -> scheme.secondaryContainer to scheme.onSecondaryContainer
        2 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurface
    }
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 14.dp, vertical = 12.dp)) {
        // Smaller as it grows, never out of its box nor the box any bigger (Rubén, 22-dic: «si el
        // número es muy grande se vaya haciendo más pequeño… para que no se distorsione el recuadro»).
        // Its line keeps the full size's height, so every box stays as tall with any number.
        Box(Modifier.fillMaxWidth().height(with(androidx.compose.ui.platform.LocalDensity.current) { MaterialTheme.typography.titleLarge.lineHeight.toDp() }), contentAlignment = Alignment.CenterStart) {
            androidx.compose.foundation.text.BasicText(
                value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(750), color = fg), maxLines = 1, softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize, stepSize = 0.5.sp),
            )
        }
        // One line always (Rubén, 22-dic: «canciones» broke into «cancione / s»): a little smaller when it does not fit.
        androidx.compose.foundation.text.BasicText(
            label, style = MaterialTheme.typography.bodySmall.copy(color = fg.copy(alpha = 0.8f)), maxLines = 1, softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.bodySmall.fontSize, stepSize = 0.25.sp),
        )
    }
}

@Composable
private fun Group(modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) { content() }
}

@Composable
private fun Row1(icon: ImageVector, title: String, subtitle: String, dot: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
            }
            // A new version is out (Galaxy's dot, 3.3.0).
            if (dot) Box(
                Modifier.align(Alignment.TopEnd).size(10.dp).clip(CircleShape).background(scheme.primary)
                    .semantics { contentDescription = "Hay una versión nueva" },
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) // 2 lines: «…tu usuario de Jellyfi…» was cut on the phone (15-dic review)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

