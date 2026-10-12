package com.rubengb.kalena.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Tight, bold headings in the style of modern streaming apps; all sizes scale with system font size.
 * With ZunekiKalena ([zuneki]) there is no bold (Jorge's note of 12-oct, evening): every style is
 * its Regular and the titles stand out by a little more size instead.
 */
fun sonoraTypography(Base: FontFamily, zuneki: Boolean = false): Typography =
    if (zuneki) zunekiTypography(baseTypography(Base)) else baseTypography(Base)

private fun zunekiTypography(t: Typography): Typography {
    fun TextStyle.regular(size: Float = fontSize.value, line: Float = lineHeight.value) =
        copy(fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = line.sp, fontSynthesis = FontSynthesis.None)
    return t.copy(
        displayLarge = t.displayLarge.regular(),
        displayMedium = t.displayMedium.regular(),
        displaySmall = t.displaySmall.regular(),
        headlineLarge = t.headlineLarge.regular(),
        headlineMedium = t.headlineMedium.regular(),
        headlineSmall = t.headlineSmall.regular(),
        titleLarge = t.titleLarge.regular(21f, 26f),
        titleMedium = t.titleMedium.regular(17f, 22f),
        titleSmall = t.titleSmall.regular(15f, 19f),
        bodyLarge = t.bodyLarge.regular(),
        bodyMedium = t.bodyMedium.regular(),
        bodySmall = t.bodySmall.regular(),
        labelLarge = t.labelLarge.regular(),
        labelMedium = t.labelMedium.regular(),
        labelSmall = t.labelSmall.regular(),
    )
}

private fun baseTypography(Base: FontFamily): Typography = Typography(
    displaySmall = TextStyle(fontFamily = Base, fontWeight = FontWeight.Black, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Base, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = Base, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = Base, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = Base, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Base, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = Base, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Base, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = Base, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
    displayLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.Black, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontFamily = Base, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1).sp),
)
