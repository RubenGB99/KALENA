package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.LibraryTab
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.NavSection
import com.rubengb.kalena.desktop.player.Repeat
import kotlin.math.roundToInt

/*
 * Galaxy on Windows speaks Windows 11 (Jorge's «Kalena para Windows · Lista 2», 25/26-oct; his
 * canvas «Kalena para Windows», boards «Windows 11 · …»): no waves and no aurora; Windows' accent
 * colour for what stands out; a frosted glass over the whole window like the taskbar's; the bar of
 * sections under the title bar as Amazon Music's, and the player at the bottom as Windows' own
 * Media Player. Inmersivo keeps its own look.
 */

// ------------------------------------------------------------------------------------ Glass

/**
 * The desktop's wallpaper, read once, very small (a few dozen pixels: drawn big it is already
 * as blurred as Windows' glass, and costs nothing to draw). Null outside Windows, when there is
 * none, or when it cannot be read.
 */
internal object Wallpaper {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    val image: ImageBitmap? by lazy { if (!windows) null else runCatching { read() }.getOrNull() }

    /** Windows' «Efectos de transparencia» (Personalización → Colores); on when unknown. */
    val transparency: Boolean by lazy {
        if (!windows) false
        else runCatching {
            com.sun.jna.platform.win32.Advapi32Util.registryGetIntValue(
                com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER,
                "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "EnableTransparency",
            ) != 0
        }.getOrDefault(true)
    }

    private fun read(): ImageBitmap? {
        val reg = com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER
        val chosen = runCatching {
            com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(reg, "Control Panel\\Desktop", "WallPaper")
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }?.takeIf { it.isFile }
        // Slide shows and Windows Spotlight: the copy Windows keeps of the one showing.
        val transcoded = System.getenv("APPDATA")?.let { java.io.File(it, "Microsoft\\Windows\\Themes\\TranscodedWallpaper") }?.takeIf { it.isFile }
        val file = chosen ?: transcoded ?: return null
        val full = javax.imageio.ImageIO.read(file) ?: return null
        val w = 96
        val h = (full.height * w / full.width.toFloat()).roundToInt().coerceAtLeast(1)
        val small = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val g = small.createGraphics()
        g.drawImage(full.getScaledInstance(w, h, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null)
        g.dispose()
        return small.toComposeImageBitmap()
    }
}

/** Windows 11's dark, where there is no glass (the window without focus, transparency off). */
internal val GlassSolid = Color(0xFF202020)

/**
 * Behind everything in Galaxy (Windows list 2, G2): frosted glass over the whole window, the same
 * as the taskbar's — the wallpaper very blurred and darkened (#1E1E1E at 90 %), only just showing
 * through, lined up with where the window is on the screen. Without focus, or with transparency
 * off in Windows, it is the solid grey Windows uses then.
 */
@Composable
fun GlassBackdrop(app: AppState, modifier: Modifier = Modifier) {
    val image = Wallpaper.image
    val glass = image != null && Wallpaper.transparency && app.windowFocused
    val density = LocalDensity.current.density
    Canvas(modifier.fillMaxSize()) {
        drawRect(GlassSolid)
        if (!glass || image == null) return@Canvas
        val screen = runCatching { java.awt.Toolkit.getDefaultToolkit().screenSize }.getOrNull() ?: return@Canvas
        // The wallpaper fills the screen (cropped as Windows' «Rellenar»), drawn where the screen is.
        val sw = screen.width * density
        val sh = screen.height * density
        val scale = maxOf(sw / image.width, sh / image.height)
        val dw = image.width * scale
        val dh = image.height * scale
        val origin = app.windowOrigin
        drawImage(
            image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(((sw - dw) / 2 - origin.x * density).roundToInt(), ((sh - dh) / 2 - origin.y * density).roundToInt()),
            dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
            filterQuality = FilterQuality.High,
        )
        drawRect(Color(0xFF1E1E1E).copy(alpha = 0.9f))
    }
}

// ------------------------------------------------------------------------------- Bar of sections

private fun NavSection.icon(): ImageVector = when (this) {
    NavSection.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
    NavSection.ARTISTAS -> Icons.Rounded.Person
    NavSection.ALBUMES -> Icons.Rounded.Album
    NavSection.CANCIONES, NavSection.NADA -> Icons.Rounded.MusicNote
}

private fun NavSection.route(): Route = when (this) {
    NavSection.PLAYLISTS -> Route.Playlists
    NavSection.ARTISTAS -> Route.Library(LibraryTab.ARTISTS)
    NavSection.ALBUMES -> Route.Library(LibraryTab.ALBUMS)
    NavSection.CANCIONES, NavSection.NADA -> Route.Library(LibraryTab.SONGS)
}

/** Whether [r] belongs to this section (a playlist's page to «Playlists», an album's to «Álbumes»…). */
private fun NavSection.owns(r: Route): Boolean = when (this) {
    NavSection.PLAYLISTS -> r == Route.Playlists || r is Route.Playlist
    NavSection.ARTISTAS -> (r is Route.Library && r.tab == LibraryTab.ARTISTS) || r is Route.Artist
    NavSection.ALBUMES -> (r is Route.Library && r.tab == LibraryTab.ALBUMS) || r is Route.Album
    NavSection.CANCIONES -> r is Route.Library && r.tab == LibraryTab.SONGS
    NavSection.NADA -> false
}

/**
 * Under Windows' title bar (Windows list 2, G3, as Amazon Music): back, the sections chosen in
 * Ajustes → Inicio y barra (text 16, icons 20, a small pill of the accent under the one open),
 * then «Buscar» and the profile's picture. The section's name is only here, not again below.
 */
@Composable
fun SectionBar(app: AppState) {
    val r = app.route
    LaunchedEffect(app.session) { if (app.session != null && app.profile == null) app.loadProfile() }
    Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SubtleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", app::back, enabled = app.canGoBack, size = 40.dp, iconSize = 16.dp)
        Spacer(Modifier.width(16.dp))
        Row(Modifier.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            app.navSections.forEach { s -> NavTab(s.icon(), s.label, s.owns(r)) { app.go(s.route()) } }
        }
        Spacer(Modifier.weight(1f))
        SearchBox(app, Modifier.width(320.dp))
        Spacer(Modifier.width(12.dp))
        ProfilePicture(app, 36.dp, selected = r == Route.Profile) { app.go(Route.Profile) }
    }
}

@Composable
private fun NavTab(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.fillMaxHeight().padding(vertical = 4.dp).clip(RoundedCornerShape(4.dp))
            .background(if (hovered && !selected) Fluent.control else Color.Transparent)
            .hoverable(hover).clickable(onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = if (selected) Fluent.text else Fluent.textSecondary, modifier = Modifier.size(20.dp))
            Text(label, style = Fluent.style(16, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) Fluent.text else Fluent.textSecondary))
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(20.dp, 3.dp).clip(RoundedCornerShape(2.dp)).background(Fluent.accent))
    }
}

/** Windows' search box: typing in it opens «Buscar» with what is typed. */
@Composable
private fun SearchBox(app: AppState, modifier: Modifier) {
    Row(
        modifier.height(32.dp).clip(RoundedCornerShape(4.dp)).background(Fluent.control)
            .border(1.dp, Fluent.controlStroke, RoundedCornerShape(4.dp))
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (app.searchTerm.isEmpty()) Text("Buscar", style = Fluent.style(14, color = Fluent.textTertiary))
            BasicTextField(
                app.searchTerm,
                { t ->
                    app.searchTerm = t
                    if (t.isNotBlank() && app.route != Route.Search) app.go(Route.Search)
                },
                singleLine = true,
                textStyle = Fluent.style(14),
                cursorBrush = SolidColor(Fluent.text),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Buscar" },
            )
        }
        Icon(Icons.Rounded.Search, null, tint = Fluent.textSecondary, modifier = Modifier.size(16.dp))
    }
}

/** The profile's picture (or the name's first letter), round. */
@Composable
fun ProfilePicture(app: AppState, size: Dp, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val name = app.profile?.name ?: app.session?.userName.orEmpty()
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(if (selected) Modifier.border(2.dp, Fluent.accent, CircleShape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Tu perfil", onClick = onClick).pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .semantics { contentDescription = "Tu perfil: $name" },
        contentAlignment = Alignment.Center,
    ) {
        val picture = app.profile?.picture
        if (picture != null) Cover(app.images, picture, 160, Modifier.fillMaxSize(), shape = CircleShape)
        else Box(Modifier.fillMaxSize().background(Color(0xFF5C4A2E)), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), style = Fluent.style((size.value * 0.4f).roundToInt(), FontWeight.SemiBold))
        }
    }
}

// ------------------------------------------------------------------------------- Small pieces

/** A Windows button with only an icon: no background until the pointer is over it. */
@Composable
fun SubtleButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color = Fluent.text,
    modifier: Modifier = Modifier,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        modifier.size(size).clip(RoundedCornerShape(4.dp))
            .background(if (hovered && enabled) Fluent.control else Color.Transparent)
            .hoverable(hover)
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.36f), modifier = Modifier.size(iconSize))
    }
}

/**
 * Windows 11's slider (the bar of progress and the volume): a 4 dp line, the played part in the
 * accent, and a 20 dp dark knob with a dot of the accent; dragged or clicked anywhere.
 */
@Composable
fun FluentSlider(fraction: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, onDone: () -> Unit = {}, label: String = "Progreso") {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = (dragging ?: fraction).coerceIn(0f, 1f)
    // The gestures live as long as the slider: they call the latest functions, not the first ones.
    val changeNow by androidx.compose.runtime.rememberUpdatedState(onChange)
    val done by androidx.compose.runtime.rememberUpdatedState(onDone)
    BoxWithConstraints(
        modifier.height(20.dp)
            .pointerInput(Unit) {
                detectTapGestures { p -> changeNow((p.x / size.width).coerceIn(0f, 1f)); done() }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { p -> dragging = (p.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragging?.let { changeNow(it) }; dragging = null; done() },
                    onDragCancel = { dragging = null },
                ) { change, _ ->
                    change.consume()
                    dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = "$label: ${(shown * 100).roundToInt()} %" },
        contentAlignment = Alignment.CenterStart,
    ) {
        val w = maxWidth
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Fluent.track))
        Box(Modifier.width(w * shown).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Fluent.accent))
        Box(
            Modifier.offset(x = (w * shown - 10.dp).coerceIn(0.dp, (w - 20.dp).coerceAtLeast(0.dp))).size(20.dp).clip(CircleShape)
                .background(Color(0xFF454545)).border(1.dp, Color(0x17FFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(if (dragging != null) 14.dp else 12.dp).clip(CircleShape).background(Fluent.accent))
        }
    }
}

// ----------------------------------------------------------------------------- Player bar

/**
 * The player at the bottom, all along the window (Windows list 2, G4, as Windows' Media Player):
 * the bar of progress on top with the time at both ends (0:01:11 · 0:03:44); under it the cover,
 * the title big and «artists • album»; in the middle shuffle, previous, play / pause (a dark
 * circle with a ring of the accent), next and repeat; at the right the volume, the full player,
 * the mini player and «⋯» (lyrics, queue and where it plays).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerBar(app: AppState, full: Boolean = false, onLyrics: () -> Unit = {}, onQueue: () -> Unit = {}) {
    val state = LocalPlayerState.current
    val song = state.current
    val p = app.player
    Column(Modifier.fillMaxWidth().height(120.dp).background(Color.White.copy(alpha = 0.025f))) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
        Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(longClock(state.positionMs), style = Fluent.style(13, color = Fluent.textSecondary))
            val f = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            FluentSlider(f, { x -> if (state.durationMs > 0) p?.seek((x * state.durationMs).toLong()) }, Modifier.weight(1f))
            Text(longClock(state.durationMs), style = Fluent.style(13, color = Fluent.textSecondary))
        }
        Row(Modifier.fillMaxWidth().weight(1f).padding(start = 12.dp, end = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (song != null) {
                    Cover(app.images, song.art, 160, Modifier.size(64.dp).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp)), shape = RoundedCornerShape(4.dp),
                        description = "Carátula de ${song.album ?: song.title}")
                    Column(Modifier.weight(1f)) {
                        // A title that does not fit moves, as on the phone, instead of being cut.
                        Text(song.title, style = Fluent.style(20, FontWeight.SemiBold), maxLines = 1, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                        Text(listOfNotNull(song.artists.joinToString("; ").ifBlank { null }, song.album).joinToString(" • "),
                            style = Fluent.style(14, color = Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Text(app.playerProblem ?: "Elige una canción para empezar", style = Fluent.style(14, color = Fluent.textSecondary))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SubtleButton(Icons.Rounded.Shuffle, if (state.shuffle) "Desactivar aleatorio" else "Aleatorio", { p?.toggleShuffle() },
                    tint = if (state.shuffle) Fluent.accent else Fluent.text)
                SubtleButton(Icons.Rounded.SkipPrevious, "Anterior", { p?.previous() }, iconSize = 24.dp, enabled = song != null)
                PlayRing(state.playing, enabled = song != null, size = if (full) 60.dp else 56.dp) { p?.togglePause() }
                SubtleButton(Icons.Rounded.SkipNext, "Siguiente", { p?.next() }, iconSize = 24.dp, enabled = song != null)
                SubtleButton(if (state.repeat == Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    when (state.repeat) { Repeat.OFF -> "Repetir"; Repeat.ALL -> "Repetir una"; Repeat.ONE -> "No repetir" }, { p?.cycleRepeat() },
                    tint = if (state.repeat != Repeat.OFF) Fluent.accent else Fluent.text)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                VolumeButton(app, state.volume)
                if (full) SubtleButton(Icons.Rounded.CloseFullscreen, "Salir del reproductor completo", { app.fullPlayer = false })
                else SubtleButton(Icons.Rounded.OpenInFull, "Reproductor completo", { app.fullPlayer = true }, enabled = song != null)
                SubtleButton(Icons.Rounded.PictureInPictureAlt, "Minirreproductor", { app.miniShown = true }, enabled = song != null)
                MoreMenu(onLyrics = onLyrics, onQueue = onQueue, enabled = song != null)
            }
        }
    }
}

/** Play / pause as Media Player's: a dark circle with a ring of Windows' accent and the icon white. */
@Composable
fun PlayRing(playing: Boolean, enabled: Boolean, size: Dp, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Color.White.copy(alpha = if (hovered && enabled) 0.1f else 0.06f))
            .border(3.dp, if (enabled) Fluent.accent else Fluent.accent.copy(alpha = 0.4f), CircleShape)
            .hoverable(hover)
            .clickable(enabled = enabled, onClickLabel = if (playing) "Pausa" else "Reproducir", onClick = onClick)
            .semantics { contentDescription = if (playing) "Pausa" else "Reproducir" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(size * 0.42f))
    }
}

/** The volume: its icon; a click opens Windows' slider for it. */
@Composable
private fun VolumeButton(app: AppState, volume: Int) {
    var open by remember { mutableStateOf(false) }
    Box {
        val icon = when {
            volume == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
            volume < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
            else -> Icons.AutoMirrored.Rounded.VolumeUp
        }
        SubtleButton(icon, "Volumen $volume %", { open = true })
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Color(0xFF2C2C2C)) {
            Row(Modifier.width(260.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Fluent.text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(12.dp))
                FluentSlider(volume / 100f, { app.player?.setVolume((it * 100).roundToInt()) }, Modifier.weight(1f),
                    onDone = { app.saveVolume(app.player?.state?.value?.volume ?: 100) }, label = "Volumen")
                Text("$volume", style = Fluent.style(14), modifier = Modifier.padding(start = 12.dp).widthIn(min = 28.dp))
            }
        }
    }
}

/** «⋯»: Letra, Cola and where it plays (Windows list 2, G4: they live here now). */
@Composable
private fun MoreMenu(onLyrics: () -> Unit, onQueue: () -> Unit, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        SubtleButton(Icons.Rounded.MoreHoriz, "Más opciones: letra, cola y dispositivos", { open = true }, enabled = enabled)
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Color(0xFF2C2C2C)) {
            DropdownMenuItem(text = { Text("Letra", style = Fluent.style(14)) }, leadingIcon = { Icon(Icons.Rounded.FormatQuote, null, tint = Fluent.text) },
                onClick = { open = false; onLyrics() })
            DropdownMenuItem(text = { Text("Cola", style = Fluent.style(14)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = Fluent.text) },
                onClick = { open = false; onQueue() })
            DropdownMenuItem(
                text = { Column { Text("Reproducir en", style = Fluent.style(12, color = Fluent.textSecondary)); Text("Este equipo", style = Fluent.style(14)) } },
                leadingIcon = { Icon(Icons.Rounded.DesktopWindows, null, tint = Fluent.text) },
                trailingIcon = { Icon(Icons.Rounded.Check, null, tint = Fluent.accent) },
                onClick = { open = false },
            )
        }
    }
}

/** «0:01:11», as Media Player writes times. */
fun longClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 3600}:${((s % 3600) / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
}

// ---------------------------------------------------------------------------- Full player

/**
 * The full player in Galaxy (Windows list 2, G5): the cover big at the left with the title and the
 * artist under it, the lyrics at the right aligned to the right (as Amazon Music), the line being
 * sung bright; and the same player bar at the bottom. «Cola» shows the queue in place of the lyrics.
 */
@Composable
fun GalaxyFullPlayer(app: AppState, startTab: Int) {
    val state = LocalPlayerState.current
    val song = state.current ?: run { app.fullPlayer = false; return }
    var tab by remember(startTab) { mutableStateOf(startTab) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SubtleButton(Icons.Rounded.KeyboardArrowDown, "Cerrar reproductor", { app.fullPlayer = false })
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ToggleChip("Letra", tab == 0) { tab = 0 }
                ToggleChip("Cola", tab == 1) { tab = 1 }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = 64.dp, end = 64.dp, top = 8.dp, bottom = 24.dp)) {
            val cover = minOf(480.dp, maxHeight - 120.dp, maxWidth * 0.4f).coerceAtLeast(160.dp)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(cover)) {
                    Cover(app.images, song.art, 900, Modifier.size(cover), shape = RoundedCornerShape(8.dp), description = "Carátula de ${song.album ?: song.title}")
                    Spacer(Modifier.height(20.dp))
                    Text(song.title, style = Fluent.style(32, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(song.artistLine, style = Fluent.style(18, color = Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(64.dp))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (tab == 0) LyricsView(app, song, state, Fluent.accent, alignEnd = true) else QueueView(app, state)
                }
            }
        }
        PlayerBar(app, full = true, onLyrics = { tab = 0 }, onQueue = { tab = 1 })
    }
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(32.dp).clip(RoundedCornerShape(4.dp))
            .background(if (selected) Fluent.controlHover else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Fluent.style(14, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) Fluent.text else Fluent.textSecondary))
        if (selected) Box(Modifier.align(Alignment.BottomCenter).size(16.dp, 3.dp).clip(RoundedCornerShape(2.dp)).background(Fluent.accent))
    }
}

// ----------------------------------------------------------------------------- Mini player

/**
 * Galaxy's mini player (Windows list 2, point 3: Kalena's own window, shrunk): the cover, the
 * title and artist, previous / play / next, Windows' slider, and at the top right «Siempre
 * encima» (the pin, in the accent when on) and «Salir del minirreproductor». No ✕: being the
 * same window, it would close Kalena and stop the music.
 */
@Composable
fun GalaxyMini(app: AppState, onExit: () -> Unit) {
    val state = LocalPlayerState.current
    val song = state.current
    val p = app.player
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(GlassSolid).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))) {
        Row(Modifier.align(Alignment.TopEnd).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val onTop = app.prefs.miniOnTop
            SubtleButton(Icons.Rounded.PushPin, if (onTop) "Siempre encima: activado" else "Siempre encima: desactivado",
                { app.updatePrefs { it.copy(miniOnTop = !onTop) } }, size = 32.dp, iconSize = 14.dp, tint = if (onTop) Fluent.accent else Fluent.textSecondary)
            SubtleButton(Icons.Rounded.OpenInFull, "Salir del minirreproductor", onExit, size = 32.dp, iconSize = 14.dp, tint = Fluent.textSecondary)
        }
        if (song == null) {
            Text("Nada sonando", style = Fluent.style(14, color = Fluent.textSecondary), modifier = Modifier.align(Alignment.Center))
            return@Box
        }
        Row(Modifier.padding(start = 16.dp, top = 16.dp, end = 136.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cover(app.images, song.art, 160, Modifier.size(64.dp), shape = RoundedCornerShape(6.dp), description = "Carátula de ${song.album ?: song.title}")
            Column {
                Text(song.title, style = Fluent.style(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artistLine, style = Fluent.style(12, color = Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(top = 38.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SubtleButton(Icons.Rounded.SkipPrevious, "Anterior", { p?.previous() }, size = 32.dp, iconSize = 18.dp)
            PlayRing(state.playing, enabled = true, size = 36.dp) { p?.togglePause() }
            SubtleButton(Icons.Rounded.SkipNext, "Siguiente", { p?.next() }, size = 32.dp, iconSize = 18.dp)
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(clockShort(state.positionMs), style = Fluent.style(11, color = Fluent.textSecondary))
            val f = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            FluentSlider(f, { x -> if (state.durationMs > 0) p?.seek((x * state.durationMs).toLong()) }, Modifier.weight(1f))
            Text(clockShort(state.durationMs), style = Fluent.style(11, color = Fluent.textSecondary))
        }
    }
}

private fun clockShort(ms: Long) = com.rubengb.kalena.desktop.data.clock(ms)
