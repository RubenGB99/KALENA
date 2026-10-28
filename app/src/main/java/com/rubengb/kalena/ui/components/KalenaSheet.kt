package com.rubengb.kalena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Close
import kotlinx.coroutines.launch
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.DarkSonoraColors
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.LocalSonoraColors
import com.rubengb.kalena.ui.theme.Sonora

/*
 * Kalena's menus (Rubén's reform of Inmersivo, 26-oct): one sheet for every menu of the app. With
 * Inmersivo it is of frosted glass (dark and see-through over the screen behind, blurred) and has
 * a header with its picture, title and a second line; menus with no picture an icon in a
 * see-through square. With Galaxy and in Coche every menu stays exactly as it was (the frosted
 * sheet, or the drop-down menu).
 */

/** What a menu's header shows (Inmersivo). */
sealed interface SheetHeader {
    /** A song or album (square), an artist (round, [circle]) or a playlist (its own picture too). */
    data class Picture(
        val ref: ArtworkRef?,
        val title: String,
        val subtitle: String? = null,
        val circle: Boolean = false,
        val localPath: String? = null,
        val placeholder: ImageVector = Icons.Rounded.MusicNote,
        val mark: CoverMark? = null,
    ) : SheetHeader

    /** A menu with no picture: an icon in a see-through square. */
    data class Plain(val icon: ImageVector, val title: String, val subtitle: String? = null) : SheetHeader
}

/** True inside Inmersivo's tinted sheet: each sheet's own old header steps aside for [SheetHeader]. */
val LocalSheetTinted = staticCompositionLocalOf { false }

/** Inside a [KalenaMenu] shown as a sheet: its items are the sheet's rows. */
internal val LocalMenuAsSheet = staticCompositionLocalOf { false }

/**
 * Inmersivo's menus are of frosted glass (Rubén, 26-oct: «cristal esmerilado… difuminado a lo que
 * tenga detrás en vez de colores»): a dark, see-through sheet over the screen behind it blurred.
 * Where Android cannot blur behind a window (before Android 12, or with it switched off, e.g. to
 * save battery) the glass is almost solid, so the menu still reads well.
 */
private val GlassTint = Color(0xFF15151C)
private const val GLASS_ALPHA = 0.55f
private const val GLASS_SOLID_ALPHA = 0.94f
private val GLASS_BLUR = 40.dp

/**
 * Whether menus are Inmersivo's tinted sheets: the Inmersivo style, and not in Coche (which, like
 * Galaxy, keeps its menus as they were).
 */
@Composable
internal fun tintedMenus(): Boolean {
    if (Sonora.visual.galaxy) return false
    val settings = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.settings.current
    val large = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    return settings.effectiveScreenMode(large) != com.rubengb.kalena.data.settings.ScreenMode.CAR
}

/** A bottom sheet for a menu: of frosted glass, with [header], in Inmersivo; Kalena's frosted one in Galaxy and Coche. */
@Composable
fun KalenaSheet(onDismissRequest: () -> Unit, header: SheetHeader?, content: @Composable ColumnScope.() -> Unit) {
    // A sheet is its own window: its covers are not cards of the page (CardTransform).
    // A sheet is another window: menus opened inside it stay sheets ([LocalMenuHost] draws in the app's).
    CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null, LocalMenuHost provides null) {
        SheetWindow(onDismissRequest, header, content)
    }
}

@Composable
private fun SheetWindow(onDismissRequest: () -> Unit, header: SheetHeader?, content: @Composable ColumnScope.() -> Unit) {
    if (!tintedMenus()) {
        ModalBottomSheet(onDismissRequest = onDismissRequest, containerColor = com.rubengb.kalena.ui.theme.frostedSurface(Sonora.colors)) {
            com.rubengb.kalena.ui.theme.FrostedBackdrop()
            content()
        }
        return
    }
    // The same live check as FrostedBackdrop's: the glass and its blur change together.
    val blur = com.rubengb.kalena.ui.theme.rememberCrossWindowBlurEnabled()
    val accent = Sonora.colors.accent
    val state = androidx.compose.material3.rememberModalBottomSheetState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Its X slides it down first, as dragging it does (dismissed at once, it vanished).
    val close: () -> Unit = { scope.launch { state.hide() }.invokeOnCompletion { onDismissRequest() } }
    // As iOS 26's sheets (Apple Music, Rubén 28-oct): floating a little inside the screen's edges,
    // rounded all round, with the grabber, and a bar with its title in the middle and an X.
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = state,
        modifier = Modifier
            .padding(horizontal = com.rubengb.kalena.ui.theme.ImmersiveSheet.INSET)
            .navigationBarsPadding()
            .padding(bottom = com.rubengb.kalena.ui.theme.ImmersiveSheet.INSET),
        shape = RoundedCornerShape(com.rubengb.kalena.ui.theme.ImmersiveSheet.RADIUS),
        containerColor = GlassTint.copy(alpha = if (blur) GLASS_ALPHA else GLASS_SOLID_ALPHA),
        contentColor = Color.White,
        // Little dark over the screen behind: it is its blur that sets the menu apart.
        scrimColor = Color.Black.copy(alpha = if (blur) 0.12f else 0.32f),
        dragHandle = { Grabber() },
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) },
    ) {
        com.rubengb.kalena.ui.theme.FrostedBackdrop(GLASS_BLUR)
        // Always dark glass, whatever the theme: its texts and icons light.
        CompositionLocalProvider(
            LocalSonoraColors provides DarkSonoraColors.copy(accent = accent),
            LocalContentColor provides Color.White,
            LocalSheetTinted provides true,
        ) {
            if (header != null) SheetBar(header, close)
            content()
        }
    }
}

/** iOS's grabber: a short rounded bar at the sheet's top. */
@Composable
private fun Grabber() {
    Box(
        Modifier
            .padding(top = com.rubengb.kalena.ui.theme.ImmersiveSheet.GRABBER_TOP)
            .size(com.rubengb.kalena.ui.theme.ImmersiveSheet.GRABBER_WIDTH, com.rubengb.kalena.ui.theme.ImmersiveSheet.GRABBER_HEIGHT)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.3f)),
    )
}

/**
 * The sheet's bar, as iOS 26's: a round glass X on the left, the title (and a second line) in the
 * middle, as wide on both sides so it stays centred.
 */
@Composable
private fun SheetBar(header: SheetHeader, close: () -> Unit) {
    val title = when (header) { is SheetHeader.Picture -> header.title; is SheetHeader.Plain -> header.title }
    val subtitle = when (header) { is SheetHeader.Picture -> header.subtitle; is SheetHeader.Plain -> header.subtitle }
    val bar = com.rubengb.kalena.ui.theme.ImmersiveSheet
    Row(
        Modifier.fillMaxWidth().heightIn(min = bar.BAR_HEIGHT).padding(horizontal = bar.BAR_SIDE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(bar.CLOSE)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable(role = Role.Button, onClickLabel = "Cerrar", onClick = close),
            contentAlignment = Alignment.Center,
        ) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = bar.TITLE, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.size(bar.CLOSE))
    }
    Spacer(Modifier.height(bar.BAR_BELOW))
}

/**
 * A screen's «⋯» or sort menu. In Inmersivo, a glass panel that grows out of its button (Apple
 * Music's on iOS 26, Rubén 27-oct; [PopupMenu]) with [quick] actions across its top; inside another
 * window (a sheet) still Inmersivo's frosted sheet with [header]. In Galaxy and Coche the
 * drop-down menu, as it was. [quick] only shows in the panel: a menu's [content] gives the same
 * actions as rows elsewhere (check [isMenuPanel]).
 * Call it inside the box that holds its button: the panel is anchored on that box.
 */
@Composable
fun KalenaMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    header: SheetHeader?,
    quick: List<MenuQuick> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!tintedMenus()) {
        androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, content = content)
        return
    }
    val host = LocalMenuHost.current
    if (host != null) {
        PopupMenu(host, expanded, onDismissRequest, quick, content)
        return
    }
    if (!expanded) return
    KalenaSheet(onDismissRequest, header) {
        CompositionLocalProvider(LocalMenuAsSheet provides true) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) { content() }
        }
    }
}

/** A [DropdownMenuItem] as one of the sheet's rows (icon, then the label). */
@Composable
internal fun SheetMenuRow(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    leadingIcon: @Composable (() -> Unit)?,
    trailingIcon: @Composable (() -> Unit)?,
    enabled: Boolean,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides Color.White.copy(alpha = 0.8f)) { leadingIcon() }
            Spacer(Modifier.width(20.dp))
        }
        Box(Modifier.weight(1f)) {
            ProvideTextStyle(MaterialTheme.typography.bodyLarge) { text() }
        }
        if (trailingIcon != null) trailingIcon()
    }
}

/** True inside Inmersivo's menu panel: its quick actions are on top, so they are not repeated as rows. */
val isMenuPanel: Boolean
    @Composable get() = LocalMenuAsPopup.current
