package com.rubengb.sonora.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.rubengb.sonora.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.sonora.ui.theme.Sonora

/** Width / height of the official KALENA logo artwork (transparent margins removed). */
private const val LOGO_ASPECT = 940f / 1034f

/**
 * Official KALENA logo, drawn from the supplied artwork as is (no recolouring or effects).
 * [white] selects the official white version for places where the purple one lacks contrast.
 */
@Composable
fun KalenaLogo(size: Dp = 30.dp, modifier: Modifier = Modifier, white: Boolean = false) {
    Image(
        painter = painterResource(if (white) R.drawable.kalena_logo_white else R.drawable.kalena_logo),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.height(size).aspectRatio(LOGO_ASPECT),
    )
}

/** Logo + "KALENA" in capitals. */
@Composable
fun SonoraWordmark(modifier: Modifier = Modifier, large: Boolean = false) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "KALENA"; heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 14.dp else 10.dp),
    ) {
        KalenaLogo(size = if (large) 52.dp else 30.dp)
        Text(
            "KALENA",
            style = (if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge).copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = if (large) 6.sp else 3.5.sp,
            ),
            color = Sonora.colors.textPrimary,
        )
    }
}
