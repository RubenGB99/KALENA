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
import androidx.compose.ui.unit.em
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

/**
 * Kalena's own typeface (3.9.0, Rubén, 21-dic: of four characters seen in the real app he chose «las
 * portadas mandan», with calm colours and a touch of the cover): Google Sans Flex for the text
 * (400–580) and Bricolage Grotesque ExtraBold (OFL, docs/licencias) for everything bold: titles,
 * names, the chosen tab. Material's default; another typeface can still be chosen in Ajustes → Diseño.
 */
val KalenaFamily: FontFamily get() = if (kalenaFontEverywhere) BricolageEverywhere else KalenaTitles

private val KalenaTitles = FontFamily(
    listOf(flex(400, 18f), flex(500, 18f), flex(580, 16f)) +
        listOf(600, 620, 700, 750, 760, 800, 900).map { w -> Font(R.font.bricolage_grotesque_extrabold, FontWeight(w)) },
)

/**
 * PROPUESTA (21-dic, Rubén: «¿cómo quedaría con la nueva fuente por todas partes?»): Bricolage
 * Grotesque also for the text, each weight its own. Only for the pictures; goes when he decides.
 */
var kalenaFontEverywhere = false

private val BricolageEverywhere = FontFamily(
    Font(R.font.bricolage_grotesque_regular, FontWeight(400)),
    Font(R.font.bricolage_grotesque_medium, FontWeight(500)),
    Font(R.font.bricolage_grotesque_medium, FontWeight(580)),
    Font(R.font.bricolage_grotesque_semibold, FontWeight(600)),
    Font(R.font.bricolage_grotesque_semibold, FontWeight(620)),
    Font(R.font.bricolage_grotesque_bold, FontWeight(700)),
    Font(R.font.bricolage_grotesque_extrabold, FontWeight(750)),
    Font(R.font.bricolage_grotesque_extrabold, FontWeight(760)),
    Font(R.font.bricolage_grotesque_extrabold, FontWeight(800)),
    Font(R.font.bricolage_grotesque_extrabold, FontWeight(900)),
)

/** Material's typeface where a style is built by hand: Kalena's, or the one chosen in Ajustes → Diseño. */
val LocalMaterialFamily = androidx.compose.runtime.staticCompositionLocalOf { KalenaFamily }

/** Kalena's titles are bigger and tighter (3.9.0): only in its own typeface. */
private fun TextStyle.kalenaTitle(f: FontFamily): TextStyle =
    if (f !== KalenaFamily && f !== KalenaTitles && f !== BricolageEverywhere) this else copy(fontSize = fontSize * 1.3f, lineHeight = lineHeight * 1.3f, letterSpacing = (-0.03).em)

val materialFamily: FontFamily
    @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalMaterialFamily.current

/** The prototype's sizes and weights (src.html, 2-nov), role by role. */
// The prototype never spaces its letters except where it says so (CSS «normal»): no Material
// default tracking here, or every line comes out wider than the prototype's.
fun materialTypography(f: FontFamily = KalenaFamily): Typography = baseMaterialTypography(f).let { t ->
    t.copy(
        displaySmall = t.displaySmall.kalenaTitle(f), headlineMedium = t.headlineMedium.kalenaTitle(f),
        headlineSmall = t.headlineSmall.kalenaTitle(f), titleLarge = t.titleLarge.kalenaTitle(f),
    )
}

private fun baseMaterialTypography(f: FontFamily) = Typography(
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
    fun screen(tablet: Boolean) = TextStyle(fontFamily = materialFamily, fontWeight = FontWeight(750), fontSize = if (tablet) 36.sp else 32.sp, lineHeight = if (tablet) 44.sp else 40.sp, letterSpacing = (-0.4).sp).kalenaTitle(materialFamily)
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
