package com.rubengb.kalena.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import com.rubengb.kalena.ui.theme.KalenaShapes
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.Extras
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.data.network.ConnectionState
import com.rubengb.kalena.data.network.EndpointKind
import com.rubengb.kalena.data.network.NetworkType
import com.rubengb.kalena.data.sync.SyncStatus
import com.rubengb.kalena.domain.model.LibraryCounts
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.launch
import java.io.File

/**
 * Profile picture: local customisation first, then the Jellyfin user image, then the initial.
 * The last known profile is restored from disk at start-up and the image comes from Coil's disk
 * cache, so the photo is there from the first frame; if a load fails (server not reachable yet)
 * it is retried automatically as soon as the connection is ready.
 */
@Composable
fun UserAvatar(size: Dp, modifier: Modifier = Modifier, decorative: Boolean = false) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val name = settings.localDisplayName ?: profile?.name ?: container.sessionManager.activeSession()?.userName.orEmpty()
    val local = settings.localAvatarPath
    val remote = profile?.let { p -> p.imageTag?.let { JellyfinUrls.userImage(p.id, it) } }
    val data: Any? = local?.let { File(it.substringBefore('?')) } ?: remote
    var failed by remember(data) { mutableStateOf(false) }
    var loaded by remember(data) { mutableStateOf(false) }
    var attempt by remember(data) { mutableIntStateOf(0) }
    val connected = connection is com.rubengb.kalena.data.network.ConnectionState.Connected
    LaunchedEffect(failed, connected) {
        if (failed && connected) {
            failed = false
            attempt++
        }
    }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Sonora.colors.accent, Sonora.colors.accentSecondary))),
        contentAlignment = Alignment.Center,
    ) {
        // The initial only stands in when the user has no photo (never while it is loading or
        // while the profile is still being restored).
        if ((data == null && profile != null) || (failed && !loaded)) {
            Text(
                name.take(1).uppercase(),
                style = if (size > 60.dp) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
        }
        if (data != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(data)
                    .apply { if (local != null) memoryCacheKey(local) }
                    // A new attempt makes Coil load again; it does not change the cache key.
                    .apply { extras[ProfileAttempt] = attempt }
                    .crossfade(true)
                    .build(),
                contentDescription = if (decorative) null else "Foto de perfil de $name",
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true; failed = false },
                onError = { failed = true },
                modifier = Modifier.size(size),
            )
        }
    }
}

@Composable
fun ProfileScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val syncStatus by container.sync.status.collectAsStateWithLifecycle()
    val session = container.sessionManager.activeSession()
    var counts by remember { mutableStateOf<LibraryCounts?>(null) }
    var editingName by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    // «Tu <mes> en Kalena», as in Material (Jorge, 3-nov): this month's listening, on the device.
    val month = remember { java.time.YearMonth.now() }
    var plays by remember { mutableStateOf<List<com.rubengb.kalena.data.recap.ListeningLog.Play>?>(null) }
    var story by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { plays = runCatching { container.listeningLog.month(month) }.getOrDefault(emptyList()) }
    if (story) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { story = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) { com.rubengb.kalena.ui.material.MaterialMonthStory(month, onClose = { story = false }) }
    }

    LaunchedEffect(Unit) {
        container.users.refresh()
        val r = outcome { container.library.counts() }
        if (r is Outcome.Success) counts = r.value
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            when (val r = container.users.setAvatar(uri)) {
                is Outcome.Success -> messenger.show(
                    if (r.value) "Foto de perfil actualizada en Jellyfin" else "Jellyfin no permitió el cambio; la foto se guardó solo en este dispositivo"
                )
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
    if (editingName) EditDisplayNameDialog(onDismiss = { editingName = false })
    if (confirmLogout) {
        ConfirmDialog(
            title = "Cerrar sesión",
            message = "Se cerrará la sesión en este dispositivo y se borrarán la caché, la cola y las personalizaciones locales.",
            confirmLabel = "Cerrar sesión",
            onConfirm = {
                container.appScope.launch {
                    container.sessionManager.logout { container.api.logout() }
                }
            },
            onDismiss = { confirmLogout = false },
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Box {
                UserAvatar(size = 112.dp)
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Sonora.colors.accent)
                        .clickable(role = Role.Button, onClickLabel = "Cambiar foto de perfil") {
                            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PhotoCamera, contentDescription = "Cambiar foto de perfil", tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    settings.localDisplayName ?: profile?.name ?: session?.userName.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Sonora.colors.textPrimary,
                )
                if (profile?.isAdministrator == true) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Verified, contentDescription = "Administrador", tint = Sonora.colors.accent, modifier = Modifier.size(20.dp))
                }
            }
            Text(
                "Usuario de Jellyfin: ${profile?.name ?: session?.userName.orEmpty()}",
                style = MaterialTheme.typography.bodyMedium,
                color = Sonora.colors.textSecondary,
            )
            Spacer(Modifier.height(20.dp))

            counts?.let { c ->
                Row(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().glass(KalenaShapes.container).padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // The same figures in Galaxy and Material (Jorge, 4-nov): this month's hours too.
                    StatText(monthHours(plays), "horas este mes")
                    Stat(c.songs, "canciones")
                    Stat(c.albums, "álbumes")
                    Stat(c.artists, "artistas")
                }
                Spacer(Modifier.height(16.dp))
            }

            MonthCard(month, plays, onOpen = { story = true })
            Spacer(Modifier.height(16.dp))

            Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().glass(KalenaShapes.container).padding(16.dp)) {
                Text("Servidor", style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary)
                Spacer(Modifier.height(6.dp))
                val connected = connection as? ConnectionState.Connected
                ProfileLine("Nombre", connected?.endpoint?.serverName ?: session?.serverName ?: "—")
                connected?.endpoint?.serverVersion?.let { ProfileLine("Versión de Jellyfin", it) }
                ProfileLine("Conexión", connectionText(connection))
                ProfileLine(
                    "Sincronización",
                    when (syncStatus) {
                        SyncStatus.CONNECTED -> "En tiempo real (WebSocket)"
                        SyncStatus.CONNECTING -> "Conectando…"
                        SyncStatus.DISCONNECTED -> "Sin conexión en tiempo real"
                    },
                )
                TextButton(onClick = { container.endpoints.refresh() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Reconectar")
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().glass(KalenaShapes.container)) {
                // The same rows as Material's Perfil (Jorge, 4-nov: Perfil and Ajustes alike in both).
                ProfileAction(Icons.Rounded.Edit, "Cambiar nombre visible") { editingName = true }
                HorizontalDivider(color = Sonora.colors.divider)
                ProfileAction(Icons.Rounded.Palette, "Estilo") { navigator.openSettings(com.rubengb.kalena.ui.settings.SettingsCategory.APPEARANCE.name) }
                HorizontalDivider(color = Sonora.colors.divider)
                ProfileAction(Icons.Rounded.HighQuality, "Calidad de audio") { navigator.openSettings(com.rubengb.kalena.ui.settings.SettingsCategory.SOUND.name) }
                HorizontalDivider(color = Sonora.colors.divider)
                ProfileAction(Icons.Rounded.Settings, "Ajustes") { navigator.openSettings() }
                HorizontalDivider(color = Sonora.colors.divider)
                UpdatesAction { navigator.openUpdates() }
                HorizontalDivider(color = Sonora.colors.divider)
                ProfileAction(Icons.Rounded.Info, "Acerca de Kalena") { navigator.openSettings(com.rubengb.kalena.ui.settings.SettingsCategory.ABOUT.name) }
                HorizontalDivider(color = Sonora.colors.divider)
                ProfileAction(Icons.AutoMirrored.Rounded.Logout, "Cerrar sesión", danger = true) { confirmLogout = true }
            }
        }
        // No tab bar here: the same back arrow as Settings returns to the previous screen.
        com.rubengb.kalena.ui.settings.SettingsBackButton(
            onBack = navigator::back,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 12.dp, top = 8.dp),
        )
    }
}

fun connectionText(state: ConnectionState): String = when (state) {
    is ConnectionState.Connected -> {
        val via = if (state.endpoint.kind == EndpointKind.LAN) "Red local (LAN)" else "Exterior (WAN)"
        val net = when (state.network) {
            NetworkType.WIFI -> "Wi-Fi"
            NetworkType.CELLULAR -> "datos móviles"
            NetworkType.ETHERNET -> "Ethernet"
            NetworkType.VPN -> "VPN"
            else -> "red"
        }
        "$via por $net · ${state.endpoint.latencyMs} ms"
    }
    is ConnectionState.Resolving -> "Buscando el servidor…"
    ConnectionState.Offline -> "Sin conexión"
    ConnectionState.NotConfigured -> "Sin configurar"
    is ConnectionState.Unreachable -> "No disponible: ${state.error.message}"
}

/** This month's hours as Perfil shows them («0,7 h», «12 h»); «—» while they are read. */
fun monthHours(plays: List<com.rubengb.kalena.data.recap.ListeningLog.Play>?): String =
    plays?.let { list -> list.sumOf { it.ms } / 3_600_000.0 }?.let { if (it >= 10) "${it.toInt()} h" else String.format(java.util.Locale.ROOT, "%.1f h", it).replace('.', ',') } ?: "—"

@Composable
private fun StatText(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
    }
}

/** The server as Perfil shows it, the same in both styles: name, Jellyfin's version, the connection and the live sync. */
@Composable
fun rememberServerLines(): List<Pair<String, String>> {
    val container = LocalAppContainer.current
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val syncStatus by container.sync.status.collectAsStateWithLifecycle()
    val session = container.sessionManager.activeSession()
    val connected = connection as? ConnectionState.Connected
    return listOfNotNull(
        "Nombre" to (connected?.endpoint?.serverName ?: session?.serverName ?: "—"),
        connected?.endpoint?.serverVersion?.let { "Versión de Jellyfin" to it },
        "Conexión" to connectionText(connection),
        "Sincronización" to when (syncStatus) {
            SyncStatus.CONNECTED -> "En tiempo real (WebSocket)"
            SyncStatus.CONNECTING -> "Conectando…"
            SyncStatus.DISCONNECTED -> "Sin conexión en tiempo real"
        },
    )
}

/** «Nombre visible»: shown only in this app; the Jellyfin user name does not change. Both styles. */
@Composable
fun EditDisplayNameDialog(onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    run {
        var text by remember { mutableStateOf(settings.localDisplayName ?: profile?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { onDismiss() },
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Nombre visible") },
            text = {
                Column {
                    Text(
                        "Se muestra solo en esta app. Tu nombre de usuario de Jellyfin no cambia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { container.users.setLocalDisplayName(text) }
                    onDismiss()
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch { container.users.setLocalDisplayName(null) }
                    onDismiss()
                }) { Text("Usar el de Jellyfin") }
            },
        )
    }
}

@Composable
private fun Stat(value: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("%,d".format(value).replace(',', '.'), style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
    }
}

/**
 * «Tu <mes> en Kalena» in Galaxy (Jorge, 3-nov, from Material's Perfil): a card in Kalena's
 * accent fading darker, «TU RESUMEN», the title, hours · songs · artist and a play button; it
 * opens the month's stories, as in Material.
 */
@Composable
private fun MonthCard(month: java.time.YearMonth, plays: List<com.rubengb.kalena.data.recap.ListeningLog.Play>?, onOpen: () -> Unit) {
    val accent = Sonora.colors.accent
    val name = month.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale.forLanguageTag("es-ES"))
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(128.dp)
            .clip(KalenaShapes.container)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.18f))))
            .clickable(role = Role.Button, onClickLabel = "Ver tu mes", onClick = onOpen),
    ) {
        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 80.dp, bottom = 16.dp)) {
            Text("TU RESUMEN", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
            Text(
                "Tu $name en Kalena",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                com.rubengb.kalena.ui.material.monthLine(plays),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(16.dp).size(48.dp).clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = accent) }
    }
}

@Composable
private fun ProfileLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, modifier = Modifier.width(130.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary)
    }
}

/** «Actualizaciones»: the installed version and its state, with a dot when a new one is out. */
@Composable
private fun UpdatesAction(onClick: () -> Unit) {
    val updates = LocalAppContainer.current.updates
    val state by updates.state.collectAsStateWithLifecycle()
    val latest by updates.latest.collectAsStateWithLifecycle()
    val current = updates.currentVersion
    val newer = latest?.let { com.rubengb.kalena.data.update.UpdateRules.compare(it.version, current) > 0 } == true
    val status = com.rubengb.kalena.ui.update.updateStatusText(state, latest, current)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = Sonora.colors.textSecondary)
            if (newer) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(9.dp).clip(CircleShape).background(Sonora.colors.accent)
                        .semantics { contentDescription = "Hay una versión nueva" },
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("Actualizaciones", style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary)
            Text(
                listOfNotNull("Versión $current", status).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (newer) Sonora.colors.accent else Sonora.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ProfileAction(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) Sonora.colors.danger else Sonora.colors.textSecondary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (danger) Sonora.colors.danger else Sonora.colors.textPrimary)
    }
}

/** Which try at loading the profile photo this is (only to load it again). */
private val ProfileAttempt = Extras.Key(default = 0)
