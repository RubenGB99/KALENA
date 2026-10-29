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
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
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

// ------------------------------------------------------------------------------- Bar at the top

/** Pages with a clean bar (Windows list 3, point 13): only back, Kalena and the window's buttons. */
private fun Route.clean(): Boolean = this == Route.Profile || this == Route.Settings || this == Route.Updates

/**
 * The one bar at the top (review of Windows 1.4.0, «Nueva distribución»): see-through, part of the
 * window. At the left Galaxy's back button and the two sections, Biblioteca and Radio (ZunekiKalena
 * 21, icons 26, a 36 × 4 bar under the one open: the accent, the cover's colour over the full
 * player). In the middle «Kalena», its K the logo. At the right «Buscar» as a pill, the profile's
 * picture and the window's buttons. On the profile, Ajustes and Actualizaciones, only back, Kalena
 * and the window's buttons. Where Windows still draws its own title bar (Inmersivo's fallback) the
 * logo and the window's buttons are Windows'.
 */
@Composable
fun GalaxyTopBar(app: AppState, controls: WindowControls) {
    val r = app.route
    val signedIn = app.session != null
    val state = LocalPlayerState.current
    val full = app.fullPlayer && state.current != null
    val clean = !signedIn || (!full && r.clean())
    val ownCaption = controls.merged || controls.ownTitleBar
    val searching = app.searchTerm.isNotBlank() && r == Route.Search
    // Over the full player, the bar under the section takes the cover's colour (as on the phone).
    val coverTone = coverColour(app.images, state.current?.art)
    val tabBar = if (full) Look.vivid(coverTone ?: GalaxyAccent) else GalaxyAccent
    LaunchedEffect(app.session) { if (signedIn && app.profile == null) app.loadProfile() }
    Box(
        Modifier.fillMaxWidth().height(TOP_BAR)
            .onGloballyPositioned { com.rubengb.kalena.desktop.WindowChrome.barHeightPx = it.size.height.toFloat() }
            // Moving the pointer anywhere of Kalena's: it is not on Windows' maximise button any more.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (com.rubengb.kalena.desktop.WindowChrome.maximizeHovered) com.rubengb.kalena.desktop.WindowChrome.maximizeHovered = false
                    }
                }
            },
    ) {
        TopBarLayout(
            left = {
                Row(Modifier.fillMaxHeight().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (signedIn) {
                        val canBack = app.canGoBack || full
                        GalaxyBackButton(
                            enabled = canBack,
                            // A new page: the arrow comes in again.
                            key = if (full) "full" else app.route.toString(),
                            onClick = { if (full) app.fullPlayer = false else app.back() },
                            modifier = Modifier.barHit("back"),
                        )
                    }
                    if (!clean) {
                        Spacer(Modifier.width(10.dp))
                        Row(Modifier.fillMaxHeight()) {
                            SectionTab(SectionIcon.LIBRARY, "Biblioteca", app.section == Route.Home && !searching, tabBar, Modifier.barHit("tab:lib")) { app.go(Route.Home) }
                            SectionTab(SectionIcon.RADIO, "Radio", app.section == Route.Radio && !searching, tabBar, Modifier.barHit("tab:radio")) { app.go(Route.Radio) }
                        }
                    }
                }
            },
            center = { withName ->
                if (ownCaption) KalenaWordmark(withName)
            },
            right = {
                Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    if (!clean) {
                        SearchBox(app, Modifier.width(260.dp).barHit("search"))
                        Spacer(Modifier.width(12.dp))
                        ProfilePicture(app, 36.dp, selected = r == Route.Profile, modifier = Modifier.barHit("profile")) { app.go(Route.Profile) }
                    }
                    if (ownCaption) {
                        Spacer(Modifier.width(12.dp))
                        CaptionButtons(controls)
                    } else Spacer(Modifier.width(16.dp))
                }
            },
        )
    }
}

/** Galaxy's accent on Windows (the design's, Kalena's gold): the open section, «Ver todos ›»… */
val GalaxyAccent = Color(0xFFE8B27A)

/** «Kalena» in the middle of the bar, its K the official logo (32, the logo 30); only the logo when it does not fit. */
@Composable
private fun KalenaWordmark(withName: Boolean) {
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.semantics { contentDescription = "Kalena" }) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource("kalena/kalena_logo_white.png"), null,
            modifier = Modifier.height(30.dp).padding(bottom = 3.dp),
        )
        if (withName) Text(
            "alena",
            style = androidx.compose.ui.text.TextStyle(fontFamily = Fluent.font, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, color = GalaxyText, lineHeight = 32.sp, letterSpacing = 0.2.sp),
            modifier = Modifier.padding(start = 1.dp),
        )
    }
}

/** Galaxy's text white and its grey (the design's). */
internal val GalaxyText = Color(0xFFF4F1EE)
internal val GalaxyTextSecondary = Color(0xFFB9B2AC)

/**
 * Galaxy's back button (as the phone's): a round glass, the rounded arrow coming in from the right
 * on each new page; pressed, it shrinks a little and the arrow goes left; dimmed when there is no
 * back.
 */
@Composable
private fun GalaxyBackButton(enabled: Boolean, key: Any, onClick: () -> Unit, modifier: Modifier) {
    val reduce = LocalLook.current.reduceMotion
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.92f else 1f,
        if (pressed) androidx.compose.animation.core.tween(90) else androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "backScale",
    )
    val nudge by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) -0.22f else 0f,
        if (pressed) androidx.compose.animation.core.tween(120) else androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 420f),
        label = "backNudge",
    )
    // The arrow coming in: from 45 % to the right, faded, in 380 ms after 120 ms.
    val comeIn = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(key) {
        if (reduce) return@LaunchedEffect
        comeIn.snapTo(0f)
        kotlinx.coroutines.delay(120)
        comeIn.animateTo(1f, androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.CubicBezierEasing(0f, 0f, 0.2f, 1f)))
    }
    Box(
        modifier.size(42.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.35f }
            .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(CircleShape)
            .galaxyGlass(CircleShape)
            .clickable(interactionSource = press, indication = null, enabled = enabled, onClickLabel = "Atrás", onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .semantics { contentDescription = "Atrás" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White,
            modifier = Modifier.size(24.dp).graphicsLayer {
                val w = size.width
                translationX = (1f - comeIn.value) * 0.45f * w + nudge * w
                alpha = comeIn.value
                val k = 1f + nudge * 0.36f
                scaleX = k; scaleY = k
            },
        )
    }
}

/**
 * Galaxy's frosted glass on Windows (review of 1.4.0: the bar at the bottom and «Buscar»): a dark
 * tint (#141414 at 75 %), lighter at the top, with a thin light edge.
 */
internal fun Modifier.galaxyGlass(shape: androidx.compose.ui.graphics.Shape): Modifier = this
    .background(Color(0xFF141414).copy(alpha = 0.75f), shape)
    .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.White.copy(alpha = 0.05f), 0.45f to Color.Transparent), shape)
    .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))), shape)

private enum class SectionIcon { LIBRARY, RADIO }

/**
 * A section of the bar (Biblioteca, Radio): the phone's icon (Biblioteca filled while open) and its
 * name in ZunekiKalena; under the open one, a 36 × 4 bar in [barColour].
 */
@Composable
private fun SectionTab(icon: SectionIcon, label: String, selected: Boolean, barColour: Color, modifier: Modifier, onClick: () -> Unit) {
    val colour = if (selected) GalaxyText else GalaxyTextSecondary
    val bar by androidx.compose.animation.animateColorAsState(barColour, androidx.compose.animation.core.tween(600), label = "tabBar")
    Box(
        modifier.fillMaxHeight()
            .clickable(onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when (icon) {
                SectionIcon.LIBRARY -> LibraryIcon(filled = selected, tint = colour, modifier = Modifier.size(26.dp))
                SectionIcon.RADIO -> Icon(Icons.Rounded.Radio, null, tint = colour, modifier = Modifier.size(26.dp))
            }
            Text(label, style = androidx.compose.ui.text.TextStyle(fontFamily = KalenaFont, fontWeight = FontWeight.Normal, fontSize = 21.sp, color = colour))
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(bar))
    }
}

/** The phone's «Biblioteca» icon: three spines, the last one leaning; filled while it is open. */
@Composable
private fun LibraryIcon(filled: Boolean, tint: Color, modifier: Modifier) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.8f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val corner = androidx.compose.ui.geometry.CornerRadius(1.2f * u)
        fun spine(x: Float) {
            val tl = Offset(x * u, 4.5f * u)
            val sz = Size(3.6f * u, 15f * u)
            if (filled) drawRoundRect(tint, tl, sz, corner)
            drawRoundRect(tint, tl, sz, corner, style = stroke)
        }
        spine(3.5f)
        spine(9f)
        rotate(-10f, pivot = Offset(17.6f * u, 12f * u)) { spine(15.8f) }
    }
}

/** The height of the bar at the top (list 3, point 11: 58, before 52 under Windows' own 32). */
val TOP_BAR = 58.dp

/**
 * Left, middle and right of the bar. The middle (Kalena) goes in the very middle of the window
 * while it fits between the two sides; with less room first the name goes, then the logo, and
 * the right side (the search box) narrows before anything overlaps.
 */
@Composable
private fun TopBarLayout(left: @Composable () -> Unit, center: @Composable (withName: Boolean) -> Unit, right: @Composable () -> Unit) {
    val withName: @Composable () -> Unit = { center(true) }
    val logoOnly: @Composable () -> Unit = { center(false) }
    androidx.compose.ui.layout.Layout(
        contents = listOf(left, withName, logoOnly, right),
        modifier = Modifier.fillMaxSize(),
    ) { (l, cFull, cLogo, rr), constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = 24
        val left0 = l.firstOrNull()?.measure(loose.copy(maxHeight = h))
        val leftW = left0?.width ?: 0
        val right0 = rr.firstOrNull()?.measure(loose.copy(maxWidth = (w - leftW - gap).coerceAtLeast(0), minHeight = h, maxHeight = h))
        val rightW = right0?.width ?: 0
        val full = cFull.firstOrNull()?.measure(loose)
        val logo = cLogo.firstOrNull()?.measure(loose)
        fun fits(c: androidx.compose.ui.layout.Placeable?): Boolean {
            if (c == null) return false
            val x = (w - c.width) / 2
            return x >= leftW + gap && x + c.width <= w - rightW - gap
        }
        val middle = when { fits(full) -> full; fits(logo) -> logo; else -> null }
        layout(w, h) {
            if (left0 != null) left0.place(0, (h - left0.height) / 2)
            if (right0 != null) right0.place(w - rightW, 0)
            if (middle != null) middle.place((w - middle.width) / 2, (h - middle.height) / 2)
        }
    }
}

/**
 * Minimise, maximise / restore and close, as Windows 11's. Maximise is Windows' own (its snap
 * layouts open on it) where Kalena's bar is the window's caption: Windows says when the pointer
 * is on it and when it is clicked.
 */
@Composable
private fun CaptionButtons(controls: WindowControls) {
    Row(Modifier.fillMaxHeight()) {
        CaptionButton(Icons.Rounded.Remove, "Minimizar", controls.minimize, Modifier.barHit("min"))
        val native = controls.merged
        CaptionButton(
            if (controls.maximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
            if (controls.maximized) "Restaurar" else "Maximizar",
            controls.toggleMaximize,
            Modifier.onGloballyPositioned { if (native) com.rubengb.kalena.desktop.WindowChrome.maximizeButton = it.boundsInWindow() },
            forcedHover = native && com.rubengb.kalena.desktop.WindowChrome.maximizeHovered,
            forcedPressed = native && com.rubengb.kalena.desktop.WindowChrome.maximizePressed,
        )
        CaptionButton(Icons.Rounded.Close, "Cerrar", controls.close, Modifier.barHit("close"), danger = true)
    }
}

@Composable
private fun CaptionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    danger: Boolean = false,
    forcedHover: Boolean = false,
    forcedPressed: Boolean = false,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val on = hovered || forcedHover
    Box(
        modifier.width(46.dp).fillMaxHeight()
            .background(
                when {
                    on && danger -> Color(0xFFC42B1C)
                    forcedPressed -> Color.White.copy(alpha = 0.05f)
                    on -> Color.White.copy(alpha = 0.08f)
                    else -> Color.Transparent
                },
            )
            .hoverable(hover).clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Fluent.text.copy(alpha = if (on) 1f else 0.85f), modifier = Modifier.size(16.dp))
    }
}

/** A part of the bar that is Kalena's own, not Windows' caption (where the window is dragged). */
private fun Modifier.barHit(key: String): Modifier = this.then(
    Modifier.onGloballyPositioned { c ->
        if (c.isAttached) com.rubengb.kalena.desktop.WindowChrome.interactive[key] = c.boundsInWindow()
    },
).then(BarHitRemoval(key))

/** Takes [key] off the list of Kalena's parts when it leaves the bar. */
private data class BarHitRemoval(val key: String) : androidx.compose.ui.node.ModifierNodeElement<BarHitRemovalNode>() {
    override fun create() = BarHitRemovalNode(key)
    override fun update(node: BarHitRemovalNode) { node.key = key }
}

private class BarHitRemovalNode(var key: String) : Modifier.Node() {
    override fun onDetach() { com.rubengb.kalena.desktop.WindowChrome.interactive.remove(key) }
}

/**
 * «Buscar» as Galaxy's on the phone (review of 1.4.0): a glass pill, 260 × 36, the magnifier at the
 * left; typing opens «Buscar» with what is typed; ✕ clears it.
 */
@Composable
private fun SearchBox(app: AppState, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.height(36.dp)
            .shadow(8.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(shape).galaxyGlass(shape)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Color(0xFF8E8E93), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (app.searchTerm.isEmpty()) Text("Buscar", style = Fluent.style(15, color = Color(0xFF8E8E93)))
            BasicTextField(
                app.searchTerm,
                { t ->
                    app.searchTerm = t
                    if (t.isNotBlank() && app.route != Route.Search) app.go(Route.Search)
                },
                singleLine = true,
                textStyle = Fluent.style(15, color = GalaxyText),
                cursorBrush = SolidColor(GalaxyText),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Buscar" },
            )
        }
        if (app.searchTerm.isNotEmpty()) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).clickable(onClickLabel = "Borrar búsqueda") {
                    app.searchTerm = ""
                    if (app.route == Route.Search) app.back()
                }.pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, "Borrar búsqueda", tint = Color(0xFF8E8E93), modifier = Modifier.size(14.dp))
            }
        } else Spacer(Modifier.width(8.dp))
    }
}

/** The profile's picture (or the name's first letter), round. */
@Composable
fun ProfilePicture(app: AppState, size: Dp, selected: Boolean = false, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val name = app.profile?.name ?: app.session?.userName.orEmpty()
    Box(
        modifier.size(size).clip(CircleShape)
            .then(if (selected) Modifier.border(2.dp, GalaxyAccent, CircleShape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Tu perfil", onClick = onClick).pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .semantics { contentDescription = "Tu perfil: $name" },
        contentAlignment = Alignment.Center,
    ) {
        val picture = app.profile?.picture
        if (picture != null) Cover(app.images, picture, 160, Modifier.fillMaxSize(), shape = CircleShape)
        else Box(Modifier.fillMaxSize().background(Color(0xFF6B4A2B)), contentAlignment = Alignment.Center) {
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
    // A radio station: what it says is on, as title and artist (Windows list 3, point 9).
    val song = state.current?.let { com.rubengb.kalena.desktop.data.Radio.shown(it, state.liveTitle) }
    val radio = com.rubengb.kalena.desktop.data.Radio.isRadio(song?.id)
    val p = app.player
    // Windows list 3, point 6: what is in it some 15–20 % bigger; the bar itself as it was, 120 tall
    // (Jorge, 27-oct: «las dimensiones de la barra no cambian»).
    Column(Modifier.fillMaxWidth().height(120.dp).background(Color.White.copy(alpha = 0.025f))) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
        Row(Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (radio) {
                // Live: no length, nothing to seek.
                LiveBadge(Modifier.weight(1f))
            } else {
                Text(longClock(state.positionMs), style = Fluent.style(14, color = Fluent.textSecondary))
                val f = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
                FluentSlider(f, { x -> if (state.durationMs > 0) p?.seek((x * state.durationMs).toLong()) }, Modifier.weight(1f))
                Text(longClock(state.durationMs), style = Fluent.style(14, color = Fluent.textSecondary))
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f).padding(start = 12.dp, end = 24.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // Windows list 3, point 5: with the full player open, what plays is already there, big.
                if (full) {
                    Spacer(Modifier.width(1.dp))
                } else if (song != null) {
                    Cover(app.images, song.art, 160, Modifier.size(72.dp).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp)), shape = RoundedCornerShape(4.dp),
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SubtleButton(Icons.Rounded.Shuffle, if (state.shuffle) "Desactivar aleatorio" else "Aleatorio", { p?.toggleShuffle() },
                    size = BAR_BUTTON, iconSize = BAR_ICON, tint = if (state.shuffle) Fluent.accent else Fluent.text, enabled = !radio)
                SubtleButton(Icons.Rounded.SkipPrevious, "Anterior", { p?.previous() }, size = 48.dp, iconSize = 28.dp, enabled = song != null)
                PlayRing(state.playing, enabled = song != null, size = if (full) 68.dp else 64.dp, ring = 4.5.dp) { p?.togglePause() }
                SubtleButton(Icons.Rounded.SkipNext, "Siguiente", { p?.next() }, size = 48.dp, iconSize = 28.dp, enabled = song != null)
                SubtleButton(if (state.repeat == Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    when (state.repeat) { Repeat.OFF -> "Repetir"; Repeat.ALL -> "Repetir una"; Repeat.ONE -> "No repetir" }, { p?.cycleRepeat() },
                    size = BAR_BUTTON, iconSize = BAR_ICON, tint = if (state.repeat != Repeat.OFF) Fluent.accent else Fluent.text, enabled = !radio)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                VolumeButton(app, state.volume)
                // Windows list 3, point 7: the full player closes here (or with Esc), no arrow at its top.
                if (full) SubtleButton(Icons.Rounded.CloseFullscreen, "Salir del reproductor completo", { app.fullPlayer = false }, size = BAR_BUTTON, iconSize = BAR_ICON)
                else SubtleButton(Icons.Rounded.OpenInFull, "Reproductor completo", { app.fullPlayer = true }, size = BAR_BUTTON, iconSize = BAR_ICON, enabled = song != null)
                SubtleButton(Icons.Rounded.PictureInPictureAlt, "Minirreproductor", { app.miniShown = true }, size = BAR_BUTTON, iconSize = BAR_ICON, enabled = song != null)
                MoreMenu(onLyrics = onLyrics, onQueue = onQueue, enabled = song != null)
            }
        }
    }
}

/** The player bar's buttons and their icons (Windows list 3, point 6: 44 and 24, before 40 and 20). */
private val BAR_BUTTON = 44.dp
private val BAR_ICON = 24.dp

/** Play / pause as Media Player's: a dark circle with a ring of Windows' accent and the icon white. */
@Composable
fun PlayRing(playing: Boolean, enabled: Boolean, size: Dp, ring: Dp = 3.dp, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Color.White.copy(alpha = if (hovered && enabled) 0.1f else 0.06f))
            .border(ring, if (enabled) Fluent.accent else Fluent.accent.copy(alpha = 0.4f), CircleShape)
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
        SubtleButton(icon, "Volumen $volume %", { open = true }, size = BAR_BUTTON, iconSize = BAR_ICON)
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
        SubtleButton(Icons.Rounded.MoreHoriz, "Más opciones: letra, cola y dispositivos", { open = true }, size = BAR_BUTTON, iconSize = BAR_ICON, enabled = enabled)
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
    val song = state.current?.let { com.rubengb.kalena.desktop.data.Radio.shown(it, state.liveTitle) } ?: run { app.fullPlayer = false; return }
    var tab by remember(startTab) { mutableStateOf(startTab) }
    Column(Modifier.fillMaxSize()) {
        // Windows list 3, point 7: no arrow here (it closes from the bar below, or with Esc).
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    // Windows list 3, point 5: the album, only here now (no longer in the bar below), opening its page.
                    song.album?.takeIf { it.isNotBlank() }?.let { album ->
                        Text(
                            album, style = Fluent.style(15, color = Fluent.textTertiary), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp).then(
                                song.albumId?.let { id -> Modifier.clickable(onClickLabel = "Abrir el álbum") { app.go(Route.Album(id)) }.pointerHoverIcon(PointerIcon.Hand) } ?: Modifier,
                            ),
                        )
                    }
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
    val song = state.current?.let { com.rubengb.kalena.desktop.data.Radio.shown(it, state.liveTitle) }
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
