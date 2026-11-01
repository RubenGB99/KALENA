package com.rubengb.kalena.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind

/*
 * The watch on its own, 1.8.0 (Jorge's note of 21-oct, 2A): its own session in Jellyfin, the
 * music kept on it (quality, space, removing) and «Descargar» on a playlist or album.
 */

/**
 * «Ajustes» of the watch: its session in Jellyfin (connect with a code the phone approves, or
 * close it), the quality of the downloads, how much they take and how much is left, how the
 * downloading goes, each kept list (with ✕ to remove it) and «Borrar todas».
 */
@Composable
fun WatchSettingsScreen(
    ui: WatchUi,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onQuality: (Int) -> Unit,
    onRemove: (kind: String, id: String) -> Unit,
    onRemoveAll: () -> Unit,
) {
    val context = LocalContext.current
    val list = rememberScalingLazyListState()
    var confirmAll by remember { mutableStateOf(false) }
    val used = remember(ui.downloads) { Downloads.usedBytes(context) }
    val free = remember(ui.downloads) { Downloads.freeBytes(context) }
    val update by WatchUpdater.state.collectAsState()
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { Text("Ajustes", style = kalenaStyle(22.sp)) }
            // A newer Kalena for the watch: first of all, where it is seen at once.
            updateOffer(update)?.let { u -> item { UpdateCard(u, update is WatchUpdateState.Failed) { WatchUpdater.download(context) } } }
            item { Label("Jellyfin en el reloj") }
            val account = ui.account
            if (account != null) {
                item {
                    Text(
                        "Conectado como ${account.userName}",
                        fontSize = 14.sp, color = Color.White, textAlign = TextAlign.Center,
                    )
                }
                item { Choice("Desconectar", danger = true, onClick = onDisconnect) }
            } else {
                item {
                    Text(
                        "Para escuchar y descargar música sin el móvil. El móvil aprueba la conexión; el reloj no guarda ninguna contraseña.",
                        fontSize = 12.sp, color = WatchColors.TextSecondary, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }
                item { Choice("Conectar el reloj", onClick = onConnect) }
            }
            // Test (Jorge's review of 2.57.0): which way of giving the icon to the watch face
            // comes out without the grey ring; once known, only that one stays and this goes.
            item { Label("Icono en la esfera (prueba)") }
            item {
                var picked by remember { mutableStateOf(NowPlayingIcon.variant(context)) }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    NowPlayingIcon.VARIANTS.forEachIndexed { i, name ->
                        val on = picked == i
                        Box(
                            Modifier.clip(RoundedCornerShape(16.dp))
                                .background(if (on) WatchColors.Accent else WatchColors.Surface)
                                .clickable(role = Role.RadioButton, onClickLabel = name) {
                                    picked = i
                                    NowPlayingIcon.setVariant(context, i)
                                }
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                        ) { Text("${i + 1}", fontSize = 14.sp, color = if (on) Color.Black else Color.White) }
                    }
                }
            }
            item { Hint("Con música sonando, toca un número y mira la esfera: ¿sale sin el aro gris?") }
            item { Label("Descargas") }
            item {
                Text("Calidad", fontSize = 13.sp, color = WatchColors.TextSecondary)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Downloads.QUALITIES.forEach { kbps ->
                        val on = ui.downloads.kbps == kbps
                        Box(
                            Modifier.clip(RoundedCornerShape(16.dp))
                                .background(if (on) WatchColors.Accent else WatchColors.Surface)
                                .clickable(role = Role.RadioButton, onClickLabel = "$kbps kbps") { onQuality(kbps) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) { Text("$kbps", fontSize = 14.sp, color = if (on) Color.Black else Color.White) }
                    }
                }
            }
            item {
                Text(
                    "Ocupan ${Downloads.megabytes(used)} · Quedan ${Downloads.megabytes(free)} libres",
                    fontSize = 12.sp, color = WatchColors.TextSecondary, textAlign = TextAlign.Center,
                )
            }
            ui.downloadProgress?.let { p ->
                item {
                    Text(
                        "Descargando ${p.done + 1} de ${p.total} · ${p.listName}",
                        fontSize = 12.sp, color = WatchColors.Accent, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val lists = ui.downloads.lists
            if (lists.isEmpty()) {
                item { Hint("Nada descargado. Abre una playlist o un álbum y pulsa «Descargar».") }
            } else {
                items(lists, key = { "dl:${it.kind}:${it.id}" }) { d ->
                    Row(
                        Modifier.fillMaxWidth().fitRound().heightIn(min = 52.dp).padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ItemTile(d.kind, d.id, size = 36.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = kalenaStyle(14.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val ready = ui.downloads.ready(d)
                            Text(
                                d.problem ?: if (d.songIds.isEmpty()) "Esperando wifi y carga" else "$ready de ${d.songIds.size}",
                                fontSize = 11.sp,
                                color = if (d.problem != null) Color(0xFFFF8A80) else WatchColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Quitar del reloj") { onRemove(d.kind, d.id) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, contentDescription = "Quitar «${d.name}» del reloj", tint = WatchColors.TextSecondary, modifier = Modifier.size(18.dp)) }
                    }
                }
                item {
                    if (confirmAll) Choice("¿Borrar todo? Toca para confirmar", danger = true) {
                        confirmAll = false
                        onRemoveAll()
                    } else Choice("Borrar todas", danger = true) { confirmAll = true }
                }
            }
            item {
                Text(
                    "Se descargan una a una, solo con wifi y con el reloj cargando.",
                    fontSize = 11.sp, color = WatchColors.TextSecondary, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
            item { Label("Kalena para el reloj") }
            item {
                Text(
                    "Versión ${installedVersion(context)}" + when (update) {
                        WatchUpdateState.Checking -> " · buscando…"
                        WatchUpdateState.UpToDate -> " · estás al día"
                        else -> ""
                    },
                    fontSize = 13.sp, color = WatchColors.TextSecondary, textAlign = TextAlign.Center,
                )
            }
            (update as? WatchUpdateState.Failed)?.takeIf { it.update == null }?.let { f -> item { Hint(f.message) } }
            item { Choice("Buscar actualizaciones") { WatchUpdater.check(context) } }
        }
        // Downloading or installing: the progress round the screen's edge, over everything.
        if (update is WatchUpdateState.Downloading || update is WatchUpdateState.Installing) UpdateProgress(update)
    }
}

private fun installedVersion(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty().substringBefore('-')

@Composable
private fun Label(text: String) {
    Text(text, style = kalenaStyle(15.sp), color = WatchColors.Accent, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Choice(text: String, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fitRound().heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(WatchColors.Surface)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 14.sp, color = if (danger) Color(0xFFFF8A80) else Color.White, textAlign = TextAlign.Center) }
}

/** Connecting the watch: the code while the phone approves it, then done or why not. */
@Composable
fun ConnectingOverlay(step: WatchAccount.Step, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable(enabled = step !is WatchAccount.Step.Asking && step !is WatchAccount.Step.Code, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (step) {
                WatchAccount.Step.Asking -> Text("Conectando…", style = kalenaStyle(18.sp), color = Color.White)
                is WatchAccount.Step.Code -> {
                    Text("Aprobando en el móvil", fontSize = 13.sp, color = WatchColors.TextSecondary)
                    Text(step.code, style = kalenaStyle(28.sp), color = WatchColors.Accent)
                }
                is WatchAccount.Step.Done -> {
                    Text("Reloj conectado", style = kalenaStyle(18.sp), color = WatchColors.Accent)
                    Text(step.userName, fontSize = 13.sp, color = Color.White)
                    Spacer(Modifier.size(8.dp))
                    Text("Toca para seguir", fontSize = 11.sp, color = WatchColors.TextSecondary)
                }
                is WatchAccount.Step.Failed -> {
                    Text(step.message, fontSize = 14.sp, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.size(8.dp))
                    Text("Toca para cerrar", fontSize = 11.sp, color = WatchColors.TextSecondary)
                }
            }
        }
    }
}

/**
 * «Descargar»: what it would take and what is left (or why it cannot: no session, no room), with
 * «Descargar» and «Cancelar». Said before starting, never halfway.
 */
@Composable
fun DownloadAskOverlay(ask: DownloadAsk, onConfirm: () -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.94f)), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(horizontal = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(ask.name, style = kalenaStyle(16.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.size(6.dp))
            val plan = ask.plan
            val text = when {
                ask.problem != null -> ask.problem
                plan == null -> "Calculando el espacio…"
                !plan.fits -> "No cabe: hacen falta ${Downloads.megabytes(plan.needBytes)} y quedan ${Downloads.megabytes(plan.freeBytes)}."
                else -> "${songsLabel(plan.songs)}, unos ${Downloads.megabytes(plan.needBytes)}. Quedan ${Downloads.megabytes(plan.freeBytes)}. Se descarga con wifi y el reloj cargando."
            }
            Text(text, fontSize = 13.sp, color = WatchColors.TextSecondary, textAlign = TextAlign.Center)
            Spacer(Modifier.size(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(WatchColors.Surface).clickable(role = Role.Button, onClick = onClose)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) { Text("Cancelar", fontSize = 14.sp, color = Color.White) }
                if (plan?.fits == true && ask.problem == null) {
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(WatchColors.Accent).clickable(role = Role.Button, onClick = onConfirm)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) { Text("Descargar", fontSize = 14.sp, color = Color.Black) }
                }
            }
        }
    }
}

/** The download button of a playlist or album: «Descargar», how it goes, or done (✓). */
@Composable
fun DownloadButton(
    ui: WatchUi,
    kind: String,
    id: String,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    /** Galaxy's playlist page (24-oct, G2): the size of the play button next to it. */
    size: androidx.compose.ui.unit.Dp = 52.dp,
) {
    val kept = ui.downloads.list(kind, id)
    val done = kept != null && kept.songIds.isNotEmpty() && ui.downloads.ready(kept) == kept.songIds.size
    var confirm by remember(kind, id) { mutableStateOf(false) }
    Box(
        Modifier.size(size).clip(CircleShape).background(if (kept != null) WatchColors.Accent.copy(alpha = 0.25f) else WatchColors.Surface)
            .clickable(role = Role.Button, onClickLabel = if (kept == null) "Descargar en el reloj" else "Quitar del reloj") {
                when {
                    kept == null -> onDownload()
                    confirm -> {
                        confirm = false
                        onRemove()
                    }
                    else -> confirm = true
                }
            }
            .semantics { contentDescription = if (kept == null) "Descargar" else if (done) "Descargada" else "Descargando" },
        contentAlignment = Alignment.Center,
    ) {
        when {
            confirm -> Icon(Icons.Rounded.Close, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(size * 0.46f))
            kept == null -> Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.46f))
            else -> Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(size * 0.46f))
        }
    }
}

/** «Descargas» on the start: the lists kept on the watch (all there is without the phone). */
@Composable
fun DownloadedRow(item: WearItem, playing: Boolean, onClick: () -> Unit) {
    ItemRow(item = item, playing = playing, onClick = onClick)
}

/** The kept lists as rows of the start. */
fun DownloadIndex.asItems(): List<WearItem> = lists.map { d ->
    val ready = ready(d)
    WearItem(d.kind, d.id, d.name, if (d.songIds.isEmpty()) "Pendiente" else if (ready < d.songIds.size) "$ready de ${d.songIds.size} en el reloj" else "${songsLabel(ready)} en el reloj")
}

/** «Ajustes» of the watch: a round button, at the end of the start. */
@Composable
fun SettingsShortcut(onClick: () -> Unit) {
    Box(
        Modifier.padding(top = 10.dp).size(48.dp).clip(CircleShape).background(WatchColors.Surface)
            .clickable(role = Role.Button, onClickLabel = "Ajustes del reloj", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Settings, contentDescription = "Ajustes", tint = Color.White, modifier = Modifier.size(24.dp))
        // A newer Kalena for the watch: a dot, as the watch's own apps say there is something new.
        val update by WatchUpdater.state.collectAsState()
        if (updateOffer(update) != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 7.dp).size(9.dp).clip(CircleShape).background(WatchColors.Accent)
                .semantics { contentDescription = "Hay una actualización" })
        }
    }
}

/** Kinds that can be kept on the watch. */
fun downloadable(kind: String): Boolean = kind == WearKind.PLAYLIST || kind == WearKind.ALBUM
