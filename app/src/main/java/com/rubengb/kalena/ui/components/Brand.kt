package com.rubengb.kalena.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.rubengb.kalena.R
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.ui.theme.Sonora

/** Width / height of the official Kalena logo artwork (transparent margins removed). */
private const val LOGO_ASPECT = 940f / 1034f

/**
 * Official Kalena logo, drawn from the supplied artwork (never redrawn or deformed).
 * With [tint] the single official symbol (its white version, used as a shape mask) is painted
 * in that colour — this is how the logo follows the active theme. Without it, the official
 * purple ([white] = false) or white version is drawn as is.
 */
@Composable
fun KalenaLogo(size: Dp = 30.dp, modifier: Modifier = Modifier, white: Boolean = false, tint: Color? = null) {
    Image(
        painter = painterResource(if (white || tint != null) R.drawable.kalena_logo_white else R.drawable.kalena_logo),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        colorFilter = tint?.let { ColorFilter.tint(it, BlendMode.SrcIn) },
        modifier = modifier.height(size).aspectRatio(LOGO_ASPECT),
    )
}

/** Width / height of Rubén's «Kalena» name artwork (transparent margins removed). */
private const val WORDMARK_ASPECT = 1034f / 260f

/**
 * The name «Kalena», drawn from the supplied artwork exactly as it is (no font involved), in
 * [tint] (the theme's text colour by default).
 */
@Composable
fun KalenaName(height: Dp, modifier: Modifier = Modifier, tint: Color = Sonora.colors.textPrimary) {
    Image(
        painter = painterResource(R.drawable.kalena_wordmark),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(tint, BlendMode.SrcIn),
        modifier = modifier.height(height).aspectRatio(WORDMARK_ASPECT),
    )
}

/** Official colour of the Kalena logo (the default palette, and the app icon). */
val KalenaLogoColor = Color(0xFF3D7F7E)

/**
 * The logo in the accent of the active palette: the official teal with the default palette
 * (Kalena), animated when the palette changes. Only the colour is applied, never the shape.
 */
@Composable
fun ThemedKalenaLogo(size: Dp = 30.dp, modifier: Modifier = Modifier) {
    val accent by animateColorAsState(Sonora.colors.accent, tween(450), label = "logoTint")
    KalenaLogo(size = size, modifier = modifier, tint = accent)
}

/**
 * Logo (in the theme accent) + "Kalena". [large] is the login / splash size; [home] the
 * header of Home. [showText] = false shows the symbol alone.
 */
@Composable
fun SonoraWordmark(modifier: Modifier = Modifier, large: Boolean = false, home: Boolean = false, showText: Boolean = true) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Kalena"; heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 14.dp else if (home) 11.dp else 10.dp),
    ) {
        ThemedKalenaLogo(size = if (large) 52.dp else if (home) 36.dp else 30.dp)
        if (showText) KalenaName(height = if (large) 24.dp else if (home) 19.dp else 16.dp)
    }
}
