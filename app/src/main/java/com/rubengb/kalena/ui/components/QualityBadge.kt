package com.rubengb.kalena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.R
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Compact TIDAL-style quality indicator ("FLAC • 24-bit/96 kHz • Hi-Res"). Only receives
 * verified labels; tapping opens the detailed panel.
 */
@Composable
fun QualityBadge(
    label: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.GraphicEq,
) {
    val hiRes = label.contains("Hi-Res")
    val color = tint ?: if (hiRes) Sonora.colors.hiRes else Sonora.colors.textSecondary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Ver detalles de calidad", onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label == AudioQualityFormatter.DOLBY_ATMOS) {
            // The Dolby Atmos logo in place of the words, as tall as the text of other badges.
            // Centred on its letters: the tail of the «y» hangs below them, so the logo is moved
            // down by half of it to sit in the middle of the pill.
            Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_dolby_atmos),
                    contentDescription = "Dolby Atmos",
                    // White, or black on a light background (Rubén, 15-oct): never gold.
                    tint = tint ?: atmosTint(Sonora.colors.background),
                    modifier = Modifier
                        .offset(y = ATMOS_HEIGHT * ATMOS_DESCENDER / 2)
                        .height(ATMOS_HEIGHT)
                        .width(ATMOS_HEIGHT * ATMOS_ASPECT),
                )
            }
            return@Row
        }
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/**
 * The player's quality tag (Rubén's pictures of 15-oct): a thin pill, almost transparent inside
 * with a more visible edge; at its start a small square (the official Hi-Res Audio logo for a
 * Hi-Res file, a disc for any other lossless one, the format in letters for the rest) and then the
 * resolution ("24 Bit / 96 kHz") or the format. Dolby Atmos is its logo alone. Tapping it opens the
 * details.
 */
@Composable
fun QualityTag(
    file: com.rubengb.kalena.domain.model.FileAudioInfo?,
    delivery: com.rubengb.kalena.domain.model.StreamDelivery?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    /** What is behind the tag: the Dolby Atmos logo turns black on a light one. */
    background: Color = Color.Black,
) {
    val text = AudioQualityFormatter.tagText(file, delivery) ?: return
    val hiRes = AudioQualityFormatter.tagIsHiRes(file, delivery)
    val atmos = text == AudioQualityFormatter.DOLBY_ATMOS
    val chip = AudioQualityFormatter.tagChip(file, delivery)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color.White.copy(alpha = TAG_FILL))
            .border(1.dp, Color.White.copy(alpha = TAG_EDGE), shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Ver detalles de calidad", onClick = onClick) else Modifier)
            .height(TAG_HEIGHT)
            // Far enough in that the square sits clear of the pill's rounded end.
            .padding(start = if (atmos) 10.dp else 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (atmos) {
            Box(Modifier.height(TAG_HEIGHT), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_dolby_atmos),
                    contentDescription = "Dolby Atmos",
                    tint = atmosTint(background),
                    modifier = Modifier
                        .offset(y = ATMOS_HEIGHT * ATMOS_DESCENDER / 2)
                        .height(ATMOS_HEIGHT)
                        .width(ATMOS_HEIGHT * ATMOS_ASPECT),
                )
            }
            return@Row
        }
        val square = Modifier.size(CHIP).clip(RoundedCornerShape(3.dp))
        if (hiRes) {
            // The official logo, as it is (Jorge: always the official images).
            // Whole, never clipped: its corners are part of the logo (Rubén, 15-oct).
            androidx.compose.foundation.Image(painterResource(R.drawable.ic_hires_audio), contentDescription = "Hi-Res Audio", modifier = Modifier.size(CHIP))
        } else {
            Box(square.background(Color.White.copy(alpha = CHIP_FILL)), contentAlignment = Alignment.Center) {
                if (chip == null) {
                    // A disc: lossless, CD quality or so.
                    androidx.compose.foundation.Canvas(Modifier.size(CHIP)) {
                        val c = center
                        drawCircle(Color.White, radius = size.minDimension * 0.31f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(size.minDimension * 0.1f))
                        drawCircle(Color.White, radius = size.minDimension * 0.09f, center = c)
                    }
                } else {
                    Text(
                        chip,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(6.5f, androidx.compose.ui.unit.TextUnitType.Sp), letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.width(7.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** The Dolby Atmos logo on [background]: white, or black when the background is light (Rubén, 15-oct). */
fun atmosTint(background: Color): Color =
    if (background.luminance() > 0.5f) Color.Black else Color.White

/** The tag: this tall, almost transparent inside, its edge more visible (Rubén's pictures). */
private val TAG_HEIGHT = 24.dp
private const val TAG_FILL = 0.07f
private const val TAG_EDGE = 0.22f
/** The square at the start of the tag, and how much white fills it. */
private val CHIP = 16.dp
private const val CHIP_FILL = 0.22f

private val ATMOS_HEIGHT = 12.dp

/** Width / height of the Dolby Atmos logo (its drawable's viewport). */
private const val ATMOS_ASPECT = 3778f / 537f

/** Part of the logo's height below the letters (the tail of the «y»: rows 413–537 of 537). */
private const val ATMOS_DESCENDER = 124f / 537f
