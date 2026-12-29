package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.BuildInfo
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.MiniCorner
import com.rubengb.kalena.desktop.data.NavSection
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.PlaylistNames
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.ViewPref
import com.rubengb.kalena.desktop.data.clock

// --------------------------------------------------------------------------- Playlist covers

/**
 * A playlist's cover as on the phone (Windows list 2, G7): a thin frame of the cover's own
 * colour with a soft glow, Kalena's official logo (white, see-through) at the top right and,
 * with «Nombre de las playlists» on the cover (point 2), the name big over a soft dark shade. The
 * number of songs never goes over the cover.
 */
@Composable
fun PlaylistCover(app: AppState, art: Art?, name: String, modifier: Modifier = Modifier, big: Boolean = false, showName: Boolean = app.playlistNames.onCover) {
    val frame = Look.vivid(coverColour(app.images, art) ?: Color(0xFF6E6E6E))
    val radius = if (big) 14.dp else 12.dp
    BoxWithConstraints(
        modifier.shadow(if (big) 18.dp else 10.dp, RoundedCornerShape(radius), ambientColor = frame, spotColor = frame)
            .clip(RoundedCornerShape(radius))
            .border(if (big) 3.dp else 2.dp, frame, RoundedCornerShape(radius)),
    ) {
        val w = maxWidth
        Cover(app.images, art, if (big) 600 else 400, Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp), description = "Portada de $name")
        val inset = (w * 0.065f).coerceIn(8.dp, 16.dp)
        if (showName && w >= 96.dp) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.66f))))
            Text(
                name,
                // Windows list 3, point 4: bigger (16 % of the width, up to 48, before 11 % and 30) and in
                // ZunekiKalena, as on the phone (one weight: no bold).
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = KalenaFont,
                    fontWeight = FontWeight.Normal,
                    fontSize = nameSize(w).sp,
                    lineHeight = (nameSize(w) * 1.08f).sp,
                    color = Color.White,
                    shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 6f),
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = inset, end = inset, bottom = inset),
            )
        }
        if (w >= 48.dp) {
            Image(
                painterResource("kalena/kalena_logo_white.png"), null,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = inset, end = inset).size((w * 0.13f).coerceIn(12.dp, 32.dp)),
                alpha = 0.85f,
            )
        }
    }
}

/** The size of a playlist's name over its cover [w] wide (Windows list 3, point 4). */
internal fun nameSize(w: Dp): Float = (w.value * 0.16f).coerceIn(14f, 48f)

// -------------------------------------------------------------------------- Visualización

/** The «Visualización» of [section] (Windows list 2, G6). */
fun AppState.view(section: String): ViewPref = prefs.views[section] ?: ViewPref()

fun AppState.setView(section: String, v: ViewPref) = updatePrefs { it.copy(views = it.views + (section to v)) }

/** The space between the things of a grid, as «Espaciado» says. */
fun ViewPref.gap(): Dp = when (spacing) { "COMPACT" -> 8.dp; "WIDE" -> 28.dp; else -> 16.dp }

/**
 * «Visualización» (Windows list 2, G6, as the phone's): a button that opens Windows' flyout with
 * the mode, the order (playlists), the columns and the spacing; the one chosen in the accent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ViewButton(app: AppState, section: String, label: String, orders: Boolean, shown: () -> List<String> = { emptyList() }) {
    var open by remember { mutableStateOf(false) }
    val v = app.view(section)
    Box {
        Row(
            Modifier.height(32.dp).clip(RoundedCornerShape(4.dp)).background(Fluent.control).border(1.dp, Fluent.controlStroke, RoundedCornerShape(4.dp))
                .clickable(onClickLabel = "Visualización") { open = true }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.GridView, null, tint = Fluent.text, modifier = Modifier.size(14.dp))
            Text("Visualización", style = Fluent.style(14))
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Fluent.text, modifier = Modifier.size(14.dp))
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Color(0xFF2C2C2C)) {
            Column(Modifier.width(380.dp).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Visualización · $label", style = Fluent.style(18, FontWeight.SemiBold))
                Group("Modo", listOf("GRID" to "Cuadrícula", "LIST" to "Lista"), v.mode) { app.setView(section, v.copy(mode = it)) }
                // The phone's six orders, shared with it (Windows list 3, point 10).
                if (orders) {
                    Group("Orden", com.rubengb.kalena.desktop.data.PlaylistSort.entries.map { it.name to it.label }, app.playlistOrder.sort.name) { picked ->
                        app.setPlaylistSort(com.rubengb.kalena.desktop.data.PlaylistSort.valueOf(picked), shown())
                    }
                    if (app.playlistOrder.sort == com.rubengb.kalena.desktop.data.PlaylistSort.CUSTOM) {
                        Text("Arrastra las playlists para ordenarlas.", style = Fluent.style(12, color = Fluent.textSecondary))
                    }
                }
                if (v.mode == "GRID") {
                    Group("Columnas", listOf(0, 3, 4, 5, 6, 8).map { it.toString() to if (it == 0) "Automático" else it.toString() }, v.columns.toString()) {
                        app.setView(section, v.copy(columns = it.toInt()))
                    }
                    Group("Espaciado", listOf("COMPACT" to "Compacto", "NORMAL" to "Normal", "WIDE" to "Amplio"), v.spacing) { app.setView(section, v.copy(spacing = it)) }
                }
                Text(if (orders) "El orden es el mismo que en el móvil; lo demás se guarda solo para ${label.lowercase()}." else "Se guarda solo para ${label.lowercase()}.",
                    style = Fluent.style(12, color = Fluent.textSecondary))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Group(title: String, options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = Fluent.style(13, color = Fluent.textSecondary))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (key, label) -> Choice(label, key == selected) { onPick(key) } }
        }
    }
}

/** A Windows toggle button: filled with the accent when chosen. */
@Composable
fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(30.dp).clip(RoundedCornerShape(4.dp))
            .background(if (selected) LocalLook.current.highlight else Fluent.control)
            .then(if (selected) Modifier else Modifier.border(1.dp, Fluent.controlStroke, RoundedCornerShape(4.dp)))
            .clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Fluent.style(13, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) Fluent.onAccent else Fluent.text))
    }
}

// ------------------------------------------------------------------------ Album / playlist top

/**
 * The top of an album or a playlist in Galaxy (Windows list 2, G8): the cover (a playlist's with
 * its frame and logo), its kind, the name (not repeated beside a playlist's cover when it is
 * written on it, point 2), the artist, the numbers, «Reproducir» in the accent, «Aleatorio».
 */
@Composable
fun GalaxyCollectionHeader(
    app: AppState,
    art: Art?,
    kind: String,
    title: String,
    artist: String?,
    meta: String,
    playlist: Boolean,
    favorite: Boolean?,
    onFavorite: () -> Unit,
    onArtist: (() -> Unit)?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    /** False when the cover is already big at the right (Windows list 3, point 3). */
    showCover: Boolean = true,
) {
    Row(Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
        if (showCover) {
            if (playlist) PlaylistCover(app, art, title, Modifier.size(200.dp), big = true)
            else Cover(app.images, art, 600, Modifier.size(200.dp).shadow(8.dp, RoundedCornerShape(8.dp)), shape = RoundedCornerShape(8.dp), description = "Carátula de $title")
            Spacer(Modifier.width(28.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(kind, style = Fluent.style(12, color = Fluent.textSecondary))
            val nameOnCover = playlist && app.playlistNames.onCover
            if (!nameOnCover || app.playlistNames.nameBelow) {
                Text(title, style = Fluent.style(40, FontWeight.SemiBold).copy(lineHeight = 52.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (artist != null) Text(artist, style = Fluent.style(16, FontWeight.SemiBold, Fluent.text),
                modifier = if (onArtist != null) Modifier.clickable(onClick = onArtist).pointerHoverIcon(PointerIcon.Hand) else Modifier)
            Text(meta, style = Fluent.style(14, color = Fluent.textSecondary))
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTextButton(Icons.Rounded.PlayArrow, "Reproducir", onPlay, accent = true)
                IconTextButton(Icons.Rounded.Shuffle, "Aleatorio", onShuffle, accent = false)
                if (favorite != null) IconTextButton(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (favorite) "En favoritos" else "Favorito", onFavorite, accent = false,
                )
            }
        }
    }
}

/**
 * An album's or an artist's page with its picture big and fixed at the right (Windows list 3,
 * point 3): the page scrolls at the left and the picture stays. In a narrow window there is no
 * room for both: [content] gets false and shows the picture at its top, as before.
 */
@Composable
fun WithSidePicture(app: AppState, art: Art?, description: String, content: @Composable (pictureAtSide: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < SIDE_PICTURE_FROM) {
            content(false)
            return@BoxWithConstraints
        }
        val size = minOf(maxWidth * 0.36f, 560.dp, maxHeight - 48.dp).coerceAtLeast(240.dp)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) { content(true) }
            Box(Modifier.padding(start = 8.dp, top = 24.dp, end = 48.dp)) {
                Cover(app.images, art, 900, Modifier.size(size).shadow(16.dp, RoundedCornerShape(12.dp)), shape = RoundedCornerShape(12.dp), description = description)
            }
        }
    }
}

/** From this width the picture goes at the side (below it, at the top). */
private val SIDE_PICTURE_FROM = 1100.dp

/** A Windows button with an icon and its text ([accent]: the main one, filled). */
@Composable
fun IconTextButton(icon: ImageVector, label: String, onClick: () -> Unit, accent: Boolean) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(4.dp))
            .background(if (accent) LocalLook.current.highlight.copy(alpha = if (hovered) 0.9f else 1f) else if (hovered) Fluent.controlHover else Fluent.control)
            .then(if (accent) Modifier else Modifier.border(1.dp, Fluent.controlStroke, RoundedCornerShape(4.dp)))
            .hoverable(hover).clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = if (accent) Fluent.onAccent else Fluent.text, modifier = Modifier.size(14.dp))
        Text(label, style = Fluent.style(14, color = if (accent) Fluent.onAccent else Fluent.text))
    }
}

// --------------------------------------------------------------------------- Song table

/** The heads of [SongTableRow]'s columns. */
@Composable
fun SongTableHead() {
    Row(
        Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("#", style = Fluent.style(12, color = Fluent.textSecondary), modifier = Modifier.width(40.dp))
        Text("Título", style = Fluent.style(12, color = Fluent.textSecondary), modifier = Modifier.weight(3f))
        Text("Artista", style = Fluent.style(12, color = Fluent.textSecondary), modifier = Modifier.weight(2f))
        Text("Álbum", style = Fluent.style(12, color = Fluent.textSecondary), modifier = Modifier.weight(2f))
        Text("Duración", style = Fluent.style(12, color = Fluent.textSecondary), modifier = Modifier.width(64.dp))
        Spacer(Modifier.width(40.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
}

/**
 * A song of a playlist as a row of Windows 11's lists (Windows list 2, G8): number, small cover and
 * title, artist, album and length; the one playing in the accent colour (not the orange of before).
 */
@Composable
fun SongTableRow(app: AppState, number: Int, song: Song, onPlay: () -> Unit) {
    val playing = LocalPlayerState.current.current?.id == song.id
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val colour = if (playing) LocalLook.current.highlight else Fluent.text
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(4.dp))
            .background(if (playing || hovered) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .hoverable(hover).clickable(onClickLabel = "Reproducir ${song.title}", onClick = onPlay)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(40.dp)) {
            if (playing) Icon(Icons.Rounded.GraphicEq, "Sonando", tint = LocalLook.current.highlight, modifier = Modifier.size(16.dp))
            else Text(number.toString(), style = Fluent.style(13, color = Fluent.textSecondary))
        }
        Row(Modifier.weight(3f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cover(app.images, song.art, 96, Modifier.size(36.dp), shape = RoundedCornerShape(4.dp))
            Text(song.title, style = Fluent.style(14, color = colour), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(song.artistLine, style = Fluent.style(13, color = if (playing) colour else Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2f))
        Text(song.album.orEmpty(), style = Fluent.style(13, color = if (playing) colour else Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2f))
        Text(clock(song.durationMs), style = Fluent.style(13, color = if (playing) colour else Fluent.textSecondary), modifier = Modifier.width(64.dp))
        Box(Modifier.width(40.dp)) { SongMenu(app, song) }
    }
}

// ------------------------------------------------------------------------------ Profile

/**
 * The profile, as on the phone (Windows list 2, point 5; in both styles): the picture big, the
 * name with its tick, «Usuario de Jellyfin», how much music there is, the server and the account.
 */
@Composable
fun ProfileScreen(app: AppState) {
    val p = app.profile
    val name = p?.name ?: app.session?.userName.orEmpty()
    // Galaxy (review of Windows 1.4.0): centred, at most 1120 wide, in Galaxy's gold.
    val galaxy = LocalLook.current.galaxy
    val accent = if (galaxy) GalaxyAccent else LocalLook.current.highlight
    // The «Inicio» of Ajustes (Jorge, 12-nov: Ajustes as Windows' own, «Inicio sería la pantalla de Perfil»).
    val centred: Modifier = Modifier.widthIn(max = 1100.dp)
    ScrollList(app, Modifier.fillMaxSize().padding(start = 8.dp, end = 32.dp, top = 8.dp)) {
        item {
            Row(centred, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(112.dp)) {
                    ProfilePicture(app, 112.dp)
                    // Changing the picture is done in Jellyfin for now (Windows cannot pick it here yet).
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(36.dp).clip(CircleShape).background(accent).border(2.dp, GalaxyBlack, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.CameraAlt, "Cambiar foto de perfil", tint = Fluent.onAccent, modifier = Modifier.size(16.dp)) }
                }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(name, style = Fluent.style(32, FontWeight.SemiBold))
                        Icon(Icons.Rounded.Verified, "Verificado", tint = accent, modifier = Modifier.size(24.dp))
                    }
                    Text("Usuario de Jellyfin: ${app.session?.userName.orEmpty()}", style = Fluent.style(14, color = Fluent.textSecondary))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Count(p?.songs, "canciones")
                    Count(p?.albums, "álbumes")
                    Count(p?.artists, "artistas")
                }
            }
        }
        item {
            Row(centred.fillMaxWidth().padding(top = 30.dp, bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Servidor", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 4.dp))
                    SettingsCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            InfoLine("Nombre", p?.serverName ?: "…")
                            InfoLine("Versión de Jellyfin", p?.serverVersion ?: "…")
                            InfoLine("Conexión", if (p != null) "Conectado" else "Comprobando…")
                        }
                    }
                    Box(Modifier.padding(top = 8.dp)) { IconTextButton(Icons.Rounded.Refresh, "Reconectar", { app.loadProfile() }, accent = false) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Cuenta", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 4.dp))
                    ActionRow(Icons.Rounded.Edit, "Cambiar nombre visible", "Desde Jellyfin, por ahora") { app.say("Se cambia desde Jellyfin, por ahora.") }
                    ActionRow(Icons.Rounded.Download, "Actualizaciones", "Kalena para Windows ${BuildInfo.VERSION}") { app.settingsSection = com.rubengb.kalena.desktop.SettingsSection.UPDATES }
                    ActionRow(Icons.AutoMirrored.Rounded.Logout, "Cerrar sesión", null, danger = true) { app.signOut() }
                }
            }
        }
    }
}

@Composable
private fun Count(n: Int?, label: String) {
    SettingsCard(Modifier.width(140.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(n?.toString() ?: "…", style = Fluent.style(28, FontWeight.SemiBold))
            Text(label, style = Fluent.style(13, color = Fluent.textSecondary))
        }
    }
}

@Composable
private fun InfoLine(key: String, value: String) {
    Row {
        Text(key, style = Fluent.style(14, color = Fluent.textSecondary), modifier = Modifier.width(180.dp))
        Text(value, style = Fluent.style(14))
    }
}

/** Windows' card of a settings page. */
@Composable
fun SettingsCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Galaxy (review of Windows 1.4.0): rounder, with a faint light edge, as the design.
    // Material (23-nov): rounder still, on its container, with its outline.
    val scheme = LocalLook.current.scheme
    val shape = RoundedCornerShape(if (scheme != null) 16.dp else 8.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(scheme?.surfaceContainer ?: Color.White.copy(alpha = 0.05f)).border(1.dp, scheme?.outlineVariant?.copy(alpha = 0.6f) ?: Color.White.copy(alpha = 0.06f), shape)) { content() }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String?, danger: Boolean = false, onClick: () -> Unit) {
    val colour = if (danger) Fluent.critical else Fluent.text
    SettingsCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClickLabel = title, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, null, tint = colour, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = Fluent.style(14, color = colour))
                if (subtitle != null) Text(subtitle, style = Fluent.style(12, color = Fluent.textSecondary))
            }
            // The «›» of the design: it opens something (both styles, 23-nov).
            Text("›", style = Fluent.style(18, color = Color(0xFF8E8E93)))
        }
    }
}

// ----------------------------------------------------------------------------- Ajustes

/**
 * Ajustes → «Biblioteca» (the playlists' names) and «Minirreproductor» (Windows list 2, points 2 and 4), as
 * Windows' Settings: general, the same for Galaxy and Material.
 */
/** Which part of [GeneralSettings] a page of Ajustes shows (Jorge, 12-nov: Ajustes as Windows' own). */
enum class GeneralPart { BAR, LIBRARY, MINI }

@Composable
fun GeneralSettings(app: AppState, part: GeneralPart) {
    Column(Modifier.widthIn(max = 1000.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Jorge's list of 8-nov: Galaxy's sections at the top can be chosen again (four places), and
        // the rows of its «Biblioteca», as the phone's «Apartados».
        if (part == GeneralPart.BAR) {
            SettingsCard {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Las secciones de la barra de arriba, de izquierda a derecha. Con «Nada» ese sitio queda libre.", style = Fluent.style(12, color = Fluent.textSecondary))
                    val places = app.prefs.galaxyTabs
                    places.forEachIndexed { i, now ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Posición ${i + 1}", style = Fluent.style(14), modifier = Modifier.weight(1f))
                            val others = places.filterIndexed { j, _ -> j != i }.toSet() - "NADA"
                            Dropdown(
                                com.rubengb.kalena.desktop.data.GalaxyTab.entries.filter { it.name !in others }.map { it.name to it.label },
                                now,
                            ) { pick ->
                                val next = places.toMutableList().also { it[i] = pick }
                                if (next.all { it == "NADA" }) app.say("Al menos un sitio tiene que tener una sección")
                                else app.updatePrefs { it.copy(galaxyTabs = next) }
                            }
                        }
                    }
                }
            }
        }
        if (part == GeneralPart.LIBRARY) {
            Text("Apartados", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 4.dp))
            com.rubengb.kalena.desktop.data.LibraryRow.entries.forEach { row ->
                SettingsCard {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(row.label, style = Fluent.style(14), modifier = Modifier.weight(1f))
                        val hidden = app.prefs.libraryHidden
                        Toggle(row.name !in hidden) { on ->
                            val next = if (on) hidden - row.name else hidden + row.name
                            if (next.size >= com.rubengb.kalena.desktop.data.LibraryRow.entries.size) app.say("Al menos un apartado tiene que quedar")
                            else app.updatePrefs { it.copy(libraryHidden = next) }
                        }
                    }
                }
            }
        }
        if (part == GeneralPart.LIBRARY) {
        Text("Playlists", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        SettingsCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Nombre de las playlists", style = Fluent.style(14))
                Text("Sobre la portada, debajo o en los dos sitios.", style = Fluent.style(12, color = Fluent.textSecondary))
                PlaylistNames.entries.forEach { o ->
                    Radio(o.label, o.description, app.playlistNames == o) { app.updatePrefs { it.copy(playlistNames = o.name) } }
                }
            }
        }
        }
        if (part == GeneralPart.MINI) {
        SettingsCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Dónde sale", style = Fluent.style(14))
                MiniCorner.entries.forEach { c ->
                    Radio(c.label, c.description, app.miniCorner == c) { app.updatePrefs { it.copy(miniCorner = c.name) } }
                }
            }
        }
        SettingsCard {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Siempre encima", style = Fluent.style(14))
                    Text("El mini se queda por encima de las demás ventanas.", style = Fluent.style(12, color = Fluent.textSecondary))
                }
                Toggle(app.prefs.miniOnTop) { on -> app.updatePrefs { it.copy(miniOnTop = on) } }
            }
        }
        // Windows 1.9.0 (Jorge, 23-nov): Kalena Connect with the window closed. (Material: in its page «Ventana».)
        if (app.look.galaxy) SettingsCard {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Seguir en la bandeja al cerrar", style = Fluent.style(14))
                    Text("Al cerrar la ventana, Kalena se queda junto al reloj de Windows: la música sigue sonando y tus otros dispositivos pueden mandarle música. «Salir» en su menú la cierra del todo.", style = Fluent.style(12, color = Fluent.textSecondary))
                }
                Toggle(app.prefs.keepInTray) { on -> app.updatePrefs { it.copy(keepInTray = on) } }
            }
        }
        }
    }
}

/** Windows' radio button, for the pages of Ajustes. */
@Composable
internal fun SettingRadio(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) = Radio(title, subtitle, selected, onClick)

/** Windows' ComboBox, for the pages of Ajustes. */
@Composable
internal fun SettingDropdown(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) = Dropdown(options, selected, onPick)

@Composable
private fun Radio(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = title, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(20.dp).clip(CircleShape)
                .then(if (selected) Modifier.border(5.dp, LocalLook.current.highlight, CircleShape).background(Color.Black) else Modifier.border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)),
        )
        Column {
            Text(title, style = Fluent.style(14))
            if (subtitle != null) Text(subtitle, style = Fluent.style(12, color = Fluent.textSecondary))
        }
    }
}

/** Windows' toggle switch. */
@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (on) "Activado" else "Desactivado", style = Fluent.style(14, color = Fluent.textSecondary))
        Box(
            Modifier.size(40.dp, 20.dp).clip(RoundedCornerShape(10.dp))
                .background(if (on) LocalLook.current.highlight else Color.Transparent)
                .then(if (on) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(10.dp)))
                .clickable(onClickLabel = if (on) "Desactivar" else "Activar") { onChange(!on) }
                .padding(horizontal = 4.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(if (on) Color.Black else Color.White.copy(alpha = 0.8f)))
        }
    }
}

/** Windows' ComboBox. */
@Composable
private fun Dropdown(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.widthIn(min = 200.dp).height(32.dp).clip(RoundedCornerShape(4.dp)).background(Fluent.control)
                .border(1.dp, Fluent.controlStroke, RoundedCornerShape(4.dp)).clickable { open = true }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(options.firstOrNull { it.first == selected }?.second ?: selected, style = Fluent.style(14))
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Fluent.text, modifier = Modifier.size(14.dp))
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Color(0xFF2C2C2C)) {
            options.forEach { (key, label) ->
                DropdownMenuItem(text = { Text(label, style = Fluent.style(14, if (key == selected) FontWeight.SemiBold else FontWeight.Normal)) }, onClick = { open = false; onPick(key) })
            }
        }
    }
}

