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
    val hiRes = label.contains("Hi-Res") || label.contains("Atmos")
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
                    tint = color,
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
 * The player's quality tag (Rubén, 15-oct, after another player's «Hi-Res AUDIO 24 Bit / 44.1 kHz»,
 * slimmer): a thin filled pill with the official Hi-Res Audio logo, when the file is Hi-Res, and
 * its resolution ("24 Bit / 96 kHz"); the codec and bitrate for the rest, the Dolby Atmos logo for
 * Atmos. Tapping it opens the details.
 */
@Composable
fun QualityTag(
    file: com.rubengb.kalena.domain.model.FileAudioInfo?,
    delivery: com.rubengb.kalena.domain.model.StreamDelivery?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val text = AudioQualityFormatter.tagText(file, delivery) ?: return
    val hiRes = AudioQualityFormatter.tagIsHiRes(file, delivery)
    val atmos = text == AudioQualityFormatter.DOLBY_ATMOS
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = TAG_FILL))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Ver detalles de calidad", onClick = onClick) else Modifier)
            .height(TAG_HEIGHT)
            .padding(start = if (hiRes) 4.dp else 9.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (atmos) {
            Box(Modifier.height(TAG_HEIGHT), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_dolby_atmos),
                    contentDescription = "Dolby Atmos",
                    tint = Sonora.colors.hiRes,
                    modifier = Modifier
                        .offset(y = ATMOS_HEIGHT * ATMOS_DESCENDER / 2)
                        .height(ATMOS_HEIGHT)
                        .width(ATMOS_HEIGHT * ATMOS_ASPECT),
                )
            }
            return@Row
        }
        if (hiRes) {
            // The official logo, as it is (Jorge: always the official images).
            androidx.compose.foundation.Image(
                painterResource(R.drawable.ic_hires_audio),
                contentDescription = "Hi-Res Audio",
                modifier = Modifier.size(TAG_HEIGHT - 6.dp).clip(RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** The tag: this tall, filled with white this faint (no border: slimmer than the old badge). */
private val TAG_HEIGHT = 22.dp
private const val TAG_FILL = 0.14f

private val ATMOS_HEIGHT = 12.dp

/** Width / height of the Dolby Atmos logo (its drawable's viewport). */
private const val ATMOS_ASPECT = 3778f / 537f

/** Part of the logo's height below the letters (the tail of the «y»: rows 413–537 of 537). */
private const val ATMOS_DESCENDER = 124f / 537f
