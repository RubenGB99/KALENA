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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
 * Perfil in style Material (3.16.0, Rubén chose «la 3» of three): your card (photo in Expressive's
 * 9-lobed «cookie», name, server, the month's hours and the library's figures) and the options as
 * tiles: Ajustes, Actualizaciones, your name here, Acerca de; and «Cerrar sesión». It is a tab: the
 * bar stays. On the tablet lying down, the card at the left and the options beside it.
 */
@Composable
fun MaterialProfileScreen(
    contentPadding: PaddingValues,
    /** The library's figures, if known already (they are asked for all the same). */
    known: com.rubengb.kalena.domain.model.LibraryCounts? = null,
) {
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
    var counts by remember { mutableStateOf(known) }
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
        message = "Se borrarán la caché, la cola y la configuración de este dispositivo.",
        confirmLabel = "Cerrar sesión",
        onConfirm = { container.appScope.launch { container.sessionManager.logout { container.api.logout() } } },
        onDismiss = { confirmLogout = false },
    )

    val name = settings.localDisplayName ?: profile?.name ?: session?.userName.orEmpty()
    val updates = container.updates
    val upState by updates.state.collectAsStateWithLifecycle()
    val latest by updates.latest.collectAsStateWithLifecycle()
    // The installed version's state, a dot when a new one is out (as Galaxy's, 3.3.0).
    val newer = latest?.let { com.rubengb.kalena.data.update.UpdateRules.compare(it.version, updates.currentVersion) > 0 } == true
    val upStatus = com.rubengb.kalena.ui.update.updateStatusText(upState, latest, updates.currentVersion)
    val card: @Composable (Modifier, Boolean) -> Unit = { m, big ->
        ProfileCard(
            name = name, admin = profile?.isAdministrator == true, user = profile?.name ?: session?.userName, server = session?.serverName ?: (connection as? ConnectionState.Connected)?.endpoint?.serverName, connected = connection is ConnectionState.Connected, big = big, modifier = m,
            onPhoto = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        ) {
            // The same figures as Galaxy's Perfil (Jorge, 4-nov): the month's hours, songs, albums and artists.
            MaterialProfileStats(com.rubengb.kalena.ui.profile.monthHours(plays), counts?.songs, counts?.albums, counts?.artists)
        }
    }
    // [fill]: as tall as the card beside them (tablet).
    val options: @Composable (Modifier, Boolean) -> Unit = { m, fill ->
        Column(m, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // No Estilo or Calidad de audio here (Jorge, 4-nov): both are in Ajustes.
            TileRow(if (fill) Modifier.weight(1f) else Modifier) { t ->
                Tile("settings", "Ajustes", "A tu gusto", t) { navigator.openSettings() }
                Tile("system_update", "Actualizaciones", upStatus ?: "Versión ${updates.currentVersion}", t, dot = newer) { navigator.openUpdates() }
            }
            TileRow(if (fill) Modifier.weight(1f) else Modifier) { t ->
                Tile("edit", "Nombre visible", name.ifBlank { "Solo en Kalena" }, t) { editingName = true }
                Tile("info", "Acerca de", "Versión ${com.rubengb.kalena.BuildConfig.VERSION_NAME}", t) { navigator.openSettings(SettingsCategory.ABOUT.name) }
            }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainer).clickable(role = Role.Button) { confirmLogout = true }.padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Cerrar sesión", style = MaterialTheme.typography.titleMedium, color = scheme.error) }
        }
    }
    Box(Modifier.fillMaxSize()) {
        // Side by side where both fit well (the tablet lying down, also with the player open beside it); else one
        // under the other, in a column. By the screen's width: by the page's it jumped as that player opened.
        val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 1100
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
            val side = if (tablet) 24.dp else 16.dp
            val column = if (wide) Modifier.fillMaxWidth() else Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp + side * 2).fillMaxWidth()
            // (3.13.10, Jorge, 24-dic: without «Estadísticas de escucha», the row keeps its height.)
            Row(column.padding(start = side, end = side, top = 12.dp, bottom = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Perfil", style = MaterialTitles.screen(tablet), color = scheme.onSurface, modifier = Modifier.weight(1f).semantics { heading() })
            }
            if (wide) Row(column.padding(horizontal = side, vertical = 16.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                card(Modifier.weight(1f).fillMaxHeight(), true)
                options(Modifier.weight(1f).fillMaxHeight(), true)
            } else {
                card(column.padding(horizontal = side, vertical = 8.dp), false)
                options(column.padding(horizontal = side).padding(top = 12.dp), false)
            }
        }
    }
}

/**
 * Your card (3.16.0; Rubén, 26-dic: «la 3», without covers): your photo, your name and your library's
 * figures, on a ground of the app's colour (the player's: [playerGround]).
 */
@Composable
private fun ProfileCard(
    name: String, admin: Boolean, user: String?, server: String?, connected: Boolean, big: Boolean, modifier: Modifier, onPhoto: () -> Unit, figures: @Composable () -> Unit,
) {
    val plain = MaterialTheme.colorScheme
    val ground = remember(plain) { plain.playerGround() }
    val scheme = remember(plain) { plain.onPlayerGround() }
    val shape = RoundedCornerShape(36.dp)
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Column(modifier.clip(shape).background(Brush.linearGradient(listOf(ground.top, ground.middle))).padding(if (big) 28.dp else 24.dp)) {
            Row(Modifier.fillMaxWidth()) {
                val side = if (big) 136.dp else 108.dp
                Box {
                    com.rubengb.kalena.ui.profile.UserAvatar(size = side, modifier = Modifier.clip(CookieShape))
                    // (Its touch is bigger than it, 48, and goes a little out of the photo's corner.)
                    val badge = if (big) 38.dp else 32.dp
                    Box(
                        Modifier.align(Alignment.BottomEnd).offset(x = (48.dp - badge) / 2, y = (48.dp - badge) / 2).size(48.dp).clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Cambiar", onClick = onPhoto).semantics { contentDescription = "Cambiar foto de perfil" },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(badge).clip(CircleShape).background(scheme.onSurface), contentAlignment = Alignment.Center) { MSym("photo_camera", size = if (big) 20.dp else 17.dp, fill = true, tint = scheme.surface) } }
                }
                Spacer(Modifier.weight(1f))
                Text("Kalena", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(850)), color = scheme.onSurface)
            }
            if (big) Spacer(Modifier.weight(1f))
            Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight(800)), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (admin) MSym("verified", size = 24.dp, fill = true, tint = scheme.primary, modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = "Administrador" })
            }
            // Who you are in Jellyfin (the name above may be one of your own), and whether it answers.
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (connected) (if (plain.surface.luminance() < 0.5f) Color(0xFF6DD58C) else Color(0xFF1E8E3E)) else scheme.outline))
                val who = listOfNotNull(user?.takeIf { it.isNotBlank() }, server?.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { "Jellyfin" }
                Text(
                    if (connected) who else "Sin conexión · $who", style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).semantics { if (connected) contentDescription = "Conectado: $who" },
                )
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().padding(vertical = 20.dp).height(2.dp)) {
                drawLine(
                    scheme.onSurface.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(0f, size.height / 2), androidx.compose.ui.geometry.Offset(size.width, size.height / 2), 2.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx())),
                )
            }
            figures()
        }
    }
}

/** Two tiles of the same height, whatever their texts. */
@Composable
private fun TileRow(modifier: Modifier, content: @Composable (Modifier) -> Unit) =
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) { content(Modifier.weight(1f).fillMaxHeight()) }

@Composable
private fun Tile(icon: String, title: String, subtitle: String, modifier: Modifier, dot: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.heightIn(min = 124.dp).clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainer).clickable(role = Role.Button, onClick = onClick).padding(18.dp)) {
        Box {
            MSym(icon, size = 28.dp, tint = scheme.onSurface)
            // A new version is out (Galaxy's dot, 3.3.0).
            if (dot) Box(Modifier.align(Alignment.TopEnd).size(10.dp).clip(CircleShape).background(scheme.primary).semantics { contentDescription = "Hay una versión nueva" })
        }
        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
        // (One line, smaller if it does not fit: «Actualizaciones» on a small phone or with big letters.)
        androidx.compose.foundation.text.BasicText(
            title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700), color = scheme.onSurface), maxLines = 1, softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleMedium.fontSize, stepSize = 0.5.sp),
        )
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

/** The month's hours, songs, albums and artists: four columns alike whatever the numbers (no coloured boxes since 3.16.0). */
@Composable
internal fun MaterialProfileStats(
    hours: String, songs: Int?, albums: Int?, artists: Int?,
    // Rubén, 22-dic: «mejor abreviado en los dos sitios» (12,3 mil, 1,2 M), móvil y tablet.
    abbreviate: Boolean = true,
) {
    fun n(v: Int?) = v?.let { if (abbreviate) shortCount(it) else "%,d".format(it).replace(',', '.') } ?: "—"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(hours, "este mes", Modifier.weight(1f))
        Stat(n(songs), "canciones", Modifier.weight(1f))
        Stat(n(albums), "álbumes", Modifier.weight(1f))
        Stat(n(artists), "artistas", Modifier.weight(1f))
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
private fun Stat(value: String, label: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Smaller as it grows, never out of its column (Rubén, 22-dic: «si el número es muy grande se
        // vaya haciendo más pequeño»). Its line keeps the full size's height, so all four stay level.
        Box(Modifier.fillMaxWidth().height(with(androidx.compose.ui.platform.LocalDensity.current) { MaterialTheme.typography.titleLarge.lineHeight.toDp() }), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.text.BasicText(
                value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(800), color = scheme.onSurface), maxLines = 1, softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize, stepSize = 0.5.sp),
            )
        }
        // One line always (Rubén, 22-dic: «canciones» broke into «cancione / s»): a little smaller when it does not fit.
        androidx.compose.foundation.text.BasicText(
            label, style = MaterialTheme.typography.bodySmall.copy(color = scheme.onSurfaceVariant), maxLines = 1, softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.bodySmall.fontSize, stepSize = 0.25.sp),
        )
    }
}
