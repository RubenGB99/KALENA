package com.rubengb.kalena.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.rubengb.kalena.R
import com.rubengb.kalena.data.fonts.ImportedFont
import com.rubengb.kalena.data.settings.FontChoice

private val Weights = listOf(
    FontWeight.Light,
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold,
    FontWeight.Black,
)

/**
 * Bundled fonts are static instances (regular → extra bold) generated from the open-source
 * variable fonts: variable-font weights are not applied reliably to resource fonts on every
 * Android version, static files always are. Light maps to regular and black to extra bold.
 */
private fun staticFamily(regular: Int, medium: Int, semibold: Int, bold: Int, extraBold: Int): FontFamily = FontFamily(
    Font(regular, FontWeight.Light),
    Font(regular, FontWeight.Normal),
    Font(medium, FontWeight.Medium),
    Font(semibold, FontWeight.SemiBold),
    Font(bold, FontWeight.Bold),
    Font(extraBold, FontWeight.ExtraBold),
    Font(extraBold, FontWeight.Black),
)

private val Figtree by lazy { staticFamily(R.font.figtree_regular, R.font.figtree_medium, R.font.figtree_semibold, R.font.figtree_bold, R.font.figtree_extrabold) }
private val Jakarta by lazy { staticFamily(R.font.jakarta_regular, R.font.jakarta_medium, R.font.jakarta_semibold, R.font.jakarta_bold, R.font.jakarta_extrabold) }
private val Outfit by lazy { staticFamily(R.font.outfit_regular, R.font.outfit_medium, R.font.outfit_semibold, R.font.outfit_bold, R.font.outfit_extrabold) }
private val Manrope by lazy { staticFamily(R.font.manrope_regular, R.font.manrope_medium, R.font.manrope_semibold, R.font.manrope_bold, R.font.manrope_extrabold) }

/**
 * ZunekiKalena, the whole app's font (Jorge's note of 12-oct, evening): its Regular for every
 * weight from normal up (it has no bold: a bold asked for anywhere is drawn in Regular, never
 * thickened) and its Light, from Jorge's Kalena Zuneki, for the light weights, used by the
 * secondary texts (see [Sonora.lightWeight]). Characters it lacks (Japanese, Cyrillic…) are drawn
 * by Android's own fonts.
 */
val ZunekiFamily: FontFamily by lazy {
    FontFamily(
        Font(R.font.zuneki_kalena_light, FontWeight.Thin),
        Font(R.font.zuneki_kalena_light, FontWeight.ExtraLight),
        Font(R.font.zuneki_kalena_light, FontWeight.Light),
        Font(R.font.zuneki_kalena_regular, FontWeight.Normal),
        Font(R.font.zuneki_kalena_regular, FontWeight.Medium),
        Font(R.font.zuneki_kalena_regular, FontWeight.SemiBold),
        Font(R.font.zuneki_kalena_regular, FontWeight.Bold),
        Font(R.font.zuneki_kalena_regular, FontWeight.ExtraBold),
        Font(R.font.zuneki_kalena_regular, FontWeight.Black),
    )
}

/**
 * Resolves the typeface chosen in Settings. Imported fonts are used as they are: a variable
 * file serves every weight; static files are mapped by the weight detected when importing.
 */
fun fontFamilyFor(choice: FontChoice, imported: List<ImportedFont>): FontFamily = when (choice) {
    FontChoice.ZUNEKI -> ZunekiFamily
    FontChoice.FIGTREE -> Figtree
    FontChoice.JAKARTA -> Jakarta
    FontChoice.OUTFIT -> Outfit
    FontChoice.MANROPE -> Manrope
    FontChoice.SYSTEM -> FontFamily.Default
    FontChoice.CUSTOM -> importedFamily(imported) ?: ZunekiFamily
}

private fun importedFamily(fonts: List<ImportedFont>): FontFamily? {
    if (fonts.isEmpty()) return null
    val variable = fonts.firstOrNull { it.variable && !it.italic } ?: fonts.firstOrNull { it.variable }
    if (variable != null) {
        val italic = fonts.firstOrNull { it.variable && it.italic }
        return FontFamily(
            Weights.map { Font(variable.file, weight = it) } +
                (italic?.let { f -> Weights.map { Font(f.file, weight = it, style = FontStyle.Italic) } } ?: emptyList())
        )
    }
    return FontFamily(
        fonts.distinctBy { it.weight to it.italic }.map {
            Font(it.file, weight = FontWeight(it.weight), style = if (it.italic) FontStyle.Italic else FontStyle.Normal)
        }
    )
}
