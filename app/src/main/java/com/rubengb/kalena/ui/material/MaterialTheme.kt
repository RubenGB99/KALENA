package com.rubengb.kalena.ui.material

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.R
import com.rubengb.kalena.domain.model.ArtworkRef

/**
 * Google Sans Flex, the typeface of the prototype (variable: weight and optical size; Latin
 * subset, the width, slant and roundness axes fixed at their defaults — docs/licencias). Each
 * weight the design uses is one instance of the same file, its optical size following the text
 * size as the browser did in the prototype (font-optical-sizing: auto).
 */
@OptIn(ExperimentalTextApi::class)
private fun flex(weight: Int, opsz: Float) = Font(
    R.font.google_sans_flex,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", opsz)),
)

/** Text and titles (optical size 18 up to the screen titles' 32–36). */
val GoogleSansFlex = FontFamily(
    flex(400, 18f), flex(500, 18f), flex(580, 16f), flex(600, 18f), flex(620, 20f), flex(700, 18f), flex(750, 32f), flex(760, 14f),
)

/** Material's typeface where a style is built by hand: Google Sans Flex, or the one chosen in Ajustes → Diseño. */
val LocalMaterialFamily = androidx.compose.runtime.staticCompositionLocalOf { GoogleSansFlex }

val materialFamily: FontFamily
    @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalMaterialFamily.current

/** The prototype's sizes and weights (src.html, 2-nov), role by role. */
// The prototype never spaces its letters except where it says so (CSS «normal»): no Material
// default tracking here, or every line comes out wider than the prototype's.
fun materialTypography(f: FontFamily = GoogleSansFlex) = Typography(
    // Screen titles («Buscar», «Radio»…): 750 32/40 (tablet 36, see [MaterialTitles])
    displaySmall = TextStyle(fontFamily = f, fontWeight = FontWeight(750), fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = f, fontWeight = FontWeight(750), fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = f, fontWeight = FontWeight(750), fontSize = 24.sp, lineHeight = 32.sp),
    // Section headings: weight 620
    titleLarge = TextStyle(fontFamily = f, fontWeight = FontWeight(620), fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = f, fontWeight = FontWeight(500), fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = f, fontWeight = FontWeight(500), fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = f, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = f, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = f, fontWeight = FontWeight(400), fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = f, fontWeight = FontWeight(500), fontSize = 14.sp, lineHeight = 20.sp),
    // Navigation labels: 580, the current one 760 (see [MaterialTitles.navSelected])
    labelMedium = TextStyle(fontFamily = f, fontWeight = FontWeight(580), fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = f, fontWeight = FontWeight(500), fontSize = 11.sp, lineHeight = 16.sp),
)

/** The few styles of the prototype that are not a Material role. */
object MaterialTitles {
    @androidx.compose.runtime.Composable
    fun screen(tablet: Boolean) = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(750), fontSize = if (tablet) 36.sp else 32.sp, lineHeight = if (tablet) 44.sp else 40.sp, letterSpacing = (-0.4).sp)
    val navSelected: TextStyle
        @androidx.compose.runtime.Composable get() = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(760), fontSize = 12.sp, lineHeight = 16.sp)
}

/** Material 3 Expressive's corner scale (the prototype's cards 16–28, sheets 28). */
val MaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Style Material's theme: the colours of [playing] (see [rememberCoverColorScheme]), Google Sans
 * Flex and Expressive's shapes. Galaxy and the other modes never come in here.
 */
@Composable
fun KalenaMaterialTheme(playing: ArtworkRef?, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = rememberCoverColorScheme(playing),
        typography = materialTypography(),
        shapes = MaterialShapes,
        content = content,
    )
}
