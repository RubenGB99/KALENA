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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.DarkSonoraColors
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.LocalSonoraColors
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.deepTone
import com.rubengb.kalena.ui.theme.rememberArtworkColors

/*
 * Kalena's menus (Rubén's reform of Inmersivo, 26-oct): one sheet for every menu of the app. With
 * Inmersivo it is tinted with the colour of what it opens on (a dark tone of it with its vivid
 * colour over it, ≈ 28 %) and has a header with its picture, title and a second line; menus with
 * no picture take a fixed blue and an icon in a see-through square. With Galaxy every menu stays
 * exactly as it was (the frosted sheet, or the drop-down menu).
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

/** The tint of the menus with no picture. */
private val PlainSheetBlue = Color(0xFF3D7BFF)

/** How much of the vivid colour lies over the dark tone. */
private const val SHEET_VIVID = 0.28f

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

/** A bottom sheet for a menu: tinted, with [header], in Inmersivo; Kalena's frosted one in Galaxy and Coche. */
@Composable
fun KalenaSheet(onDismissRequest: () -> Unit, header: SheetHeader?, content: @Composable ColumnScope.() -> Unit) {
    if (!tintedMenus()) {
        ModalBottomSheet(onDismissRequest = onDismissRequest, containerColor = com.rubengb.kalena.ui.theme.frostedSurface(Sonora.colors)) {
            com.rubengb.kalena.ui.theme.FrostedBackdrop()
            content()
        }
        return
    }
    val vivid = when (header) {
        is SheetHeader.Picture -> rememberArtworkColors(
            header.ref,
            localPath = header.localPath,
            fallback = ArtworkColors.Default.copy(bars = List(4) { PlainSheetBlue }, signature = PlainSheetBlue),
        ).signature
        else -> PlainSheetBlue
    }
    val surface = lerp(deepTone(vivid), vivid, SHEET_VIVID)
    val accent = Sonora.colors.accent
    ModalBottomSheet(onDismissRequest = onDismissRequest, containerColor = surface, contentColor = Color.White) {
        // Always dark, whatever the theme: its texts and icons light.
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
