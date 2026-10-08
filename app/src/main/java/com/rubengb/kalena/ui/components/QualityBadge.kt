package com.rubengb.kalena.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
            Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_dolby_atmos),
                    contentDescription = "Dolby Atmos",
                    tint = color,
                    modifier = Modifier.height(12.dp).width(12.dp * ATMOS_ASPECT),
                )
            }
            return@Row
        }
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Width / height of the Dolby Atmos logo (its drawable's viewport). */
private const val ATMOS_ASPECT = 3778f / 537f
