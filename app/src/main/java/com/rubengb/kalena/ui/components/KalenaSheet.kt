package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.widthIn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
private fun tintedMenus(): Boolean {
    if (Sonora.visual.galaxy) return false
    val settings = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.settings.current
    val large = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    return settings.effectiveScreenMode(large) != com.rubengb.kalena.data.settings.ScreenMode.CAR
}

/** A bottom sheet for a menu: of frosted glass, with [header], in Inmersivo; Kalena's frosted one in Galaxy and Coche. */
@Composable
fun KalenaSheet(onDismissRequest: () -> Unit, header: SheetHeader?, content: @Composable ColumnScope.() -> Unit) {
    // A sheet is its own window: its covers are not cards of the page (CardTransform).
    CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
        SheetWindow(onDismissRequest, header, content)
    }
}

@Composable
private fun SheetWindow(onDismissRequest: () -> Unit, header: SheetHeader?, content: @Composable ColumnScope.() -> Unit) {
    // Style Material: the prototype's sheet (surface-container-low, 28 corners, handle), its rows
    // in body-l as the prototype's menus.
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialSheet(onDismissRequest) {
            if (header != null) MaterialSheetHeader(header)
            val t = MaterialTheme.typography
            MaterialTheme(typography = t.copy(labelLarge = t.bodyLarge)) {
                // With a header, the sheets' own old title steps aside, as in the tinted sheet
                // (3.1.7: «Créditos», «Licencias», «Calidad de audio» showed their name twice).
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, LocalSheetTinted provides (header != null)) { content() }
            }
        }
        return
    }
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
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = GlassTint.copy(alpha = if (blur) GLASS_ALPHA else GLASS_SOLID_ALPHA),
        contentColor = Color.White,
        // Little dark over the screen behind: it is its blur that sets the menu apart.
        scrimColor = Color.Black.copy(alpha = if (blur) 0.12f else 0.32f),
    ) {
        com.rubengb.kalena.ui.theme.FrostedBackdrop(GLASS_BLUR)
        // Always dark glass, whatever the theme: its texts and icons light.
        CompositionLocalProvider(
            LocalSonoraColors provides DarkSonoraColors.copy(accent = accent),
            LocalContentColor provides Color.White,
            LocalSheetTinted provides true,
        ) {
            if (header != null) {
                SheetHeaderRow(header)
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 6.dp))
            }
            content()
        }
    }
}

@Composable
private fun SheetHeaderRow(header: SheetHeader) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val title: String
        val subtitle: String?
        when (header) {
            is SheetHeader.Picture -> {
                Artwork(
                    header.ref,
                    localPath = header.localPath,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    size = ArtSize.SMALL,
                    shape = if (header.circle) CircleShape else KalenaShapes.art,
                    placeholderIcon = header.placeholder,
                    mark = header.mark,
                    monogram = if (header.circle) header.title else null,
                )
                title = header.title
                subtitle = header.subtitle
            }
            is SheetHeader.Plain -> {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(header.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                title = header.title
                subtitle = header.subtitle
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A screen's «⋯» or sort menu: in Inmersivo a [KalenaSheet] with [header] whose rows are the
 * [DropdownMenuItem]s inside; in Galaxy the drop-down menu, as it was.
 */
@Composable
fun KalenaMenu(expanded: Boolean, onDismissRequest: () -> Unit, header: SheetHeader?, content: @Composable ColumnScope.() -> Unit) {
    // Style Material: the prototype's pop-up menu (16 corners, surface-container-highest, rows in body-l).
    if (Sonora.visual.material) {
        val t = MaterialTheme.typography
        MaterialTheme(typography = t.copy(labelLarge = t.bodyLarge)) {
            androidx.compose.material3.DropdownMenu(
                expanded = expanded,
                onDismissRequest = onDismissRequest,
                // Material 3 Expressive's menu shape (16-dic).
                shape = androidx.compose.material3.MenuDefaults.standaloneGroupShape,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 10.dp,
                modifier = Modifier.widthIn(min = 200.dp),
                content = content,
            )
        }
        return
    }
    if (!tintedMenus()) {
        androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, content = content)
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

/** Style Material's header of a sheet: the picture 56 (12 corners; artists round), title-m and body-m. */
@Composable
private fun MaterialSheetHeader(header: SheetHeader) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        val title: String
        val subtitle: String?
        when (header) {
            is SheetHeader.Picture -> {
                Artwork(
                    header.ref, localPath = header.localPath, contentDescription = null, modifier = Modifier.size(56.dp), size = ArtSize.SMALL,
                    shape = if (header.circle) CircleShape else RoundedCornerShape(12.dp), placeholderIcon = header.placeholder, mark = header.mark,
                    monogram = if (header.circle) header.title else null,
                )
                title = header.title
                subtitle = header.subtitle
            }
            is SheetHeader.Plain -> {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(header.icon, contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(24.dp))
                }
                title = header.title
                subtitle = header.subtitle
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
