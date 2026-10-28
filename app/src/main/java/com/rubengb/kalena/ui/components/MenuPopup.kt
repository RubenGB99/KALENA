package com.rubengb.kalena.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.rubengb.kalena.ui.theme.DarkSonoraColors
import com.rubengb.kalena.ui.theme.ImmersiveMenu
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import com.rubengb.kalena.ui.theme.LocalSonoraColors
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.liquidGlass
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest

/*
 * Inmersivo's «⋯» menus as Apple Music's on iOS 26 (design A, Rubén 27-oct): the button grows into a
 * glass panel on its corner, with the quick actions on top and the options in groups. Drawn in
 * the app's own window (the [MenuOverlay] over everything), so its glass blurs the page behind it
 * like the tab bar's; the page itself is neither darkened nor blurred, as on iOS.
 */

/** One of the quick actions across the top of a menu (Apple's Add · Favorite · Share). */
@Stable
data class MenuQuick(
    val label: String,
    val icon: ImageVector,
    /** Its full name, for TalkBack. */
    val rowLabel: String = label,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** The menu over the app: one at a time. */
@Stable
class MenuHost {
    internal var request by mutableStateOf<MenuRequest?>(null)
    /** Where the finger last went down on the app (root coordinates) and when: song menus grow from there. */
    internal var touch: Offset = Offset.Unspecified
    internal var touchAt = 0L
}

/** Notes where the finger goes down anywhere in the app, for [AnchoredMenu] (on the root box). */
fun Modifier.menuTouches(host: MenuHost): Modifier = pointerInput(host) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val down = event.changes.firstOrNull { it.changedToDown() } ?: continue
            host.touch = down.position
            host.touchAt = System.currentTimeMillis()
        }
    }
}

internal class MenuRequest(anchor: Rect, onDismiss: () -> Unit, val anchorRadius: Float? = null) {
    var anchor by mutableStateOf(anchor)
    var open by mutableStateOf(true)
    var onDismiss by mutableStateOf(onDismiss)
    var quick by mutableStateOf<List<MenuQuick>>(emptyList())
    var content by mutableStateOf<@Composable ColumnScope.() -> Unit>({})
}

/** Given by the app's root (MainScaffold); none inside other windows (sheets), which keep the old menu. */
val LocalMenuHost = staticCompositionLocalOf<MenuHost?> { null }

/** Inside the panel: [DropdownMenuItem]s are its rows. */
internal val LocalMenuAsPopup = staticCompositionLocalOf { false }

/**
 * Asks the host for the panel while [expanded], anchored on the parent of the call (the box holding
 * the «⋯» button). Its [quick] actions and [content] are kept up to date while it is open.
 */
@Composable
internal fun PopupMenu(
    host: MenuHost,
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    quick: List<MenuQuick>,
    content: @Composable ColumnScope.() -> Unit,
) {
    var anchor by remember { mutableStateOf<Rect?>(null) }
    // A point in the anchor's box: it only reads where the box is.
    Box(Modifier.onGloballyPositioned { c -> anchor = c.parentLayoutCoordinates?.boundsInRoot() })
    var request by remember { mutableStateOf<MenuRequest?>(null) }
    val at = anchor
    if (expanded && at != null) {
        val r = request ?: MenuRequest(at, onDismissRequest).also { request = it }
        SideEffect {
            r.anchor = at
            r.onDismiss = onDismissRequest
            r.quick = quick
            r.content = content
            r.open = true
            if (host.request !== r) host.request = r
        }
    } else {
        // Closed by its caller (an option chosen, or tapped outside): it shrinks back into the button.
        SideEffect { request?.open = false; request = null }
    }
    DisposableEffect(host) {
        // The screen left while open (e.g. an option navigated away): gone at once.
        onDispose { request?.let { r -> if (host.request === r) host.request = null } }
    }
}

/**
 * A menu opened by a screen with no button of its own to hold it (a song's «⋯» in a list, a long
 * press on a card: Rubén's video of 27-oct): the same panel, growing from where the finger was:
 * out of the cover pressed when it was one ([cover]), else out of a button-sized circle under the
 * finger (the «⋯» it tapped). Shown while composed; leaving, it shrinks back there.
 */
@Composable
internal fun AnchoredMenu(
    host: MenuHost,
    onDismissRequest: () -> Unit,
    quick: List<MenuQuick>,
    /** The cover under a point and its corner radius, if there is one. */
    cover: (Offset) -> Pair<Rect, Float>?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val request = remember {
        val fresh = host.touch != Offset.Unspecified && System.currentTimeMillis() - host.touchAt < TOUCH_FRESH_MS
        val at = if (fresh) host.touch else Offset(window.width / 2f, window.height * 0.75f)
        val r = with(density) { ImmersiveMenu.TOUCH_ANCHOR.toPx() } / 2f
        val card = if (fresh) cover(at) else null
        if (card != null) MenuRequest(card.first, onDismissRequest, anchorRadius = card.second)
        else MenuRequest(Rect(at.x - r, at.y - r, at.x + r, at.y + r), onDismissRequest)
    }
    SideEffect {
        request.onDismiss = onDismissRequest
        request.quick = quick
        request.content = content
        request.open = true
        if (host.request !== request) host.request = request
    }
    // Gone from the screen (an option chosen, tapped outside, back): it shrinks into where it came from.
    DisposableEffect(host) { onDispose { request.open = false } }
}

/** A touch older than this did not open the menu (TalkBack, a key): it then grows from low in the middle. */
private const val TOUCH_FRESH_MS = 1500L

/** Draws the open menu over the app (put last in the root box). */
@Composable
fun MenuOverlay(host: MenuHost) {
    val request = host.request ?: return
    key(request) { MenuPanel(request, onGone = { if (host.request === request) host.request = null }) }
}

@Composable
private fun MenuPanel(request: MenuRequest, onGone: () -> Unit) {
    val calm = Sonora.visual.reduceMotion
    val growth = remember { Animatable(if (calm) 1f else 0f) }
    val fade = remember { Animatable(if (calm) 0f else 1f) }
    // Follows [MenuRequest.open] without waiting for a recomposition: the panel starts growing or
    // shrinking on the next frame (measured in MenuRenderTest: one frame less each way).
    LaunchedEffect(request) {
        androidx.compose.runtime.snapshotFlow { request.open }.collectLatest { open ->
            if (open) {
                if (calm) fade.animateTo(1f, tween(ImmersiveMotion.CALM_FADE_MS))
                else growth.animateTo(1f, spring(ImmersiveMenu.OPEN_DAMPING, ImmersiveMenu.OPEN_STIFFNESS))
            } else {
                if (calm) fade.animateTo(0f, tween(ImmersiveMotion.CALM_FADE_MS))
                else growth.animateTo(0f, spring(ImmersiveMenu.CLOSE_DAMPING, ImmersiveMenu.OPEN_STIFFNESS, visibilityThreshold = 0.002f))
                onGone()
            }
        }
    }
    BackHandler(enabled = request.open) { request.onDismiss() }
    val accent = Sonora.colors.accent
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            // Tapping outside closes it (and does nothing else, as on iOS).
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = request.open) { request.onDismiss() },
    ) {
        // Always dark glass, whatever the theme, as Inmersivo's menu sheet was (Rubén, 26-oct).
        CompositionLocalProvider(
            LocalSonoraColors provides DarkSonoraColors.copy(accent = accent),
            LocalContentColor provides Color.White,
            LocalSheetTinted provides true,
            LocalMenuAsSheet provides false,
            LocalMenuAsPopup provides true,
            LocalMenuHost provides null,
        ) {
            val geometry = remember { PanelGeometry() }
            Layout(
                content = {
                    // 1 · the glass, as big as the panel is at this moment
                    Box(
                        Modifier
                            .graphicsLayer { alpha = fade.value }
                            .liquidGlass(geometry.shape, elevation = 12.dp),
                    )
                    // 2 · the options, at the panel's full size, shown inside the glass only
                    Column(
                        Modifier
                            .width(ImmersiveMenu.WIDTH)
                            .drawWithContent {
                                val clip = geometry.visibleInContent
                                if (clip == null) drawContent()
                                else clipPath(Path().apply { addRoundRect(clip) }) { this@drawWithContent.drawContent() }
                            }
                            .graphicsLayer { alpha = fade.value * contentAlpha(growth.value) }
                            // Its taps are its own, never the «tap outside» behind it.
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (request.quick.isNotEmpty()) {
                            QuickRow(request.quick)
                            PopupDivider(padded = false)
                        }
                        Column(Modifier.padding(vertical = ImmersiveMenu.GROUP_PADDING)) { request.content(this) }
                    }
                },
            ) { measurables, constraints ->
                val margin = ImmersiveMenu.SCREEN_MARGIN.toPx()
                val top = insets.getTop(this).toFloat() + margin / 2
                val bottom = constraints.maxHeight - insets.getBottom(this).toFloat() - margin / 2
                val maxHeight = (bottom - top).roundToInt().coerceAtLeast(0)
                val width = ImmersiveMenu.WIDTH.roundToPx().coerceAtMost(constraints.maxWidth - (2 * margin).roundToInt())
                val content = measurables[1].measure(Constraints(minWidth = width, maxWidth = width, maxHeight = maxHeight))
                val anchor = request.anchor.translate(-origin)
                val full = panelRect(anchor, Size(width.toFloat(), content.height.toFloat()), constraints.maxWidth.toFloat(), margin, top, bottom)
                val p = growth.value
                val shown = Rect(
                    lerp(anchor.left, full.left, p), lerp(anchor.top, full.top, p),
                    lerp(anchor.right, full.right, p), lerp(anchor.bottom, full.bottom, p),
                )
                val radius = lerp(request.anchorRadius ?: (anchor.height / 2f), ImmersiveMenu.RADIUS.toPx(), p.coerceIn(0f, 1f))
                geometry.update(shown, full, radius)
                val glass = measurables[0].measure(Constraints.fixed(shown.width.roundToInt().coerceAtLeast(1), shown.height.roundToInt().coerceAtLeast(1)))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    glass.place(shown.left.roundToInt(), shown.top.roundToInt())
                    content.place(full.left.roundToInt(), full.top.roundToInt())
                }
            }
        }
    }
}

/** The options fade in over the last part of the growth (and out over the first part of the shrink). */
internal fun contentAlpha(growth: Float): Float =
    ((growth - ImmersiveMenu.CONTENT_FROM) / (1f - ImmersiveMenu.CONTENT_FROM)).coerceIn(0f, 1f)

/**
 * Where the open panel goes: on the button's corner (its top and outer side on the button's, as
 * Apple's), opening downwards from a button in the upper half and upwards from one in the lower
 * half, and towards the middle; always inside the screen.
 */
internal fun panelRect(anchor: Rect, size: Size, screenWidth: Float, margin: Float, top: Float, bottom: Float): Rect {
    val left = if (anchor.center.x >= screenWidth / 2) anchor.right - size.width else anchor.left
    val x = left.coerceIn(margin, (screenWidth - margin - size.width).coerceAtLeast(margin))
    val down = anchor.center.y <= (top + bottom) / 2
    val y = (if (down) anchor.top else anchor.bottom - size.height).coerceIn(top, (bottom - size.height).coerceAtLeast(top))
    return Rect(Offset(x, y), size)
}

/** The panel's shape as it grows, read when drawing (no recomposition per frame). */
private class PanelGeometry {
    private var shown by mutableStateOf(Rect.Zero)
    private var full by mutableStateOf(Rect.Zero)
    private var radius by mutableStateOf(0f)

    fun update(shown: Rect, full: Rect, radius: Float) {
        this.shown = shown
        this.full = full
        this.radius = radius
    }

    /** The glass's outline (its node is as big as [shown]). */
    val shape: Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
            Outline.Rounded(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius.coerceAtMost(size.minDimension / 2))))
    }

    /** What of the full panel shows, in the options' own coordinates; null once it is all open. */
    val visibleInContent: RoundRect?
        get() {
            if (shown.left <= full.left && shown.top <= full.top && shown.right >= full.right && shown.bottom >= full.bottom) return null
            val r = shown.translate(-full.topLeft)
            return RoundRect(r, CornerRadius(radius.coerceAtMost(r.minDimension / 2)))
        }
}

/** Apple's quick actions: icon over a short label, side by side. */
@Composable
private fun QuickRow(actions: List<MenuQuick>) {
    Row(Modifier.fillMaxWidth().height(ImmersiveMenu.QUICK_HEIGHT).padding(horizontal = 8.dp, vertical = 6.dp)) {
        actions.forEach { action ->
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
                    .semantics { contentDescription = action.rowLabel },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The icon's centre 28.5 pt from the panel's top (6 of them are the row's padding).
                Spacer(Modifier.height(ImmersiveMenu.QUICK_ICON_CENTRE - 6.dp - QUICK_ICON / 2))
                Icon(action.icon, contentDescription = null, tint = Color.White.copy(alpha = if (action.enabled) 1f else 0.4f), modifier = Modifier.size(QUICK_ICON))
                Spacer(Modifier.height(QUICK_LABEL_GAP))
                Text(
                    action.label,
                    color = Color.White.copy(alpha = if (action.enabled) 1f else 0.4f),
                    fontSize = ImmersiveMenu.QUICK_TEXT,
                    lineHeight = ImmersiveMenu.QUICK_TEXT * 1.2f,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

private val QUICK_ICON = 24.dp
/** From the icon's box to the label's line, so its capitals sit 47.4 pt from the panel's top. */
private val QUICK_LABEL_GAP = 4.dp

/** A row of the panel: icon, then the label (up to two lines); highlighted while pressed. */
@Composable
internal fun PopupMenuRow(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    leadingIcon: @Composable (() -> Unit)?,
    trailingIcon: @Composable (() -> Unit)?,
    enabled: Boolean,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ImmersiveMenu.ROW_HEIGHT)
            .padding(horizontal = ROW_INSET)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (leadingIcon != null) {
            Box(
                Modifier.offset(x = ImmersiveMenu.ROW_ICON_CENTRE - ROW_INSET - ImmersiveMenu.ROW_ICON / 2).size(ImmersiveMenu.ROW_ICON),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides Color.White.copy(alpha = if (enabled) 0.92f else 0.4f)) { leadingIcon() }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = ImmersiveMenu.ROW_TEXT_START - ROW_INSET, end = ImmersiveMenu.ROW_END + if (trailingIcon != null) 28.dp else 0.dp)
                .padding(vertical = 10.dp)
                // Figtree's capitals sit 1 dp lower in its line than SF's in Apple's (measured).
                .offset(y = (-1).dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White.copy(alpha = if (enabled) 1f else 0.4f)) {
                ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontSize = ImmersiveMenu.ROW_TEXT, lineHeight = ImmersiveMenu.ROW_TEXT * 1.2f)) { text() }
            }
        }
        if (trailingIcon != null) {
            Box(Modifier.align(Alignment.CenterEnd).padding(end = ImmersiveMenu.ROW_END - ROW_INSET)) { trailingIcon() }
        }
    }
}

/** The pressed highlight stays inside the panel's sides. */
private val ROW_INSET = 8.dp

/** A line between groups of options: in the panel, 26 pt in from the sides with 9 pt above and under it. */
@Composable
fun KalenaMenuDivider() {
    when {
        LocalMenuAsPopup.current -> PopupDivider(padded = true)
        LocalMenuAsSheet.current -> androidx.compose.material3.HorizontalDivider(color = Color.White.copy(alpha = 0.10f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        else -> androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
    }
}

@Composable
private fun PopupDivider(padded: Boolean) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = if (padded) ImmersiveMenu.GROUP_PADDING else 0.dp)
            .padding(horizontal = ImmersiveMenu.DIVIDER_INSET)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.14f)),
    )
}
