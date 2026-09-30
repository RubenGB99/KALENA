package com.rubengb.sonora.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.rubengb.sonora.R
import com.rubengb.sonora.data.fonts.ImportedFont
import com.rubengb.sonora.data.settings.FontChoice

private val Weights = listOf(
    FontWeight.Light,
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold,
    FontWeight.Black,
)

/** A bundled variable font: one file, instanced at every weight the app uses. */
private fun variableFamily(res: Int): FontFamily = FontFamily(Weights.map { Font(res, weight = it) })

private val Figtree by lazy { variableFamily(R.font.figtree) }
private val Jakarta by lazy { variableFamily(R.font.plus_jakarta_sans) }
private val Outfit by lazy { variableFamily(R.font.outfit) }
private val Manrope by lazy { variableFamily(R.font.manrope) }

/**
 * Resolves the typeface chosen in Settings. Imported fonts are used as they are: a variable
 * file serves every weight; static files are mapped by the weight detected when importing.
 */
fun fontFamilyFor(choice: FontChoice, imported: List<ImportedFont>): FontFamily = when (choice) {
    FontChoice.FIGTREE -> Figtree
    FontChoice.JAKARTA -> Jakarta
    FontChoice.OUTFIT -> Outfit
    FontChoice.MANROPE -> Manrope
    FontChoice.SYSTEM -> FontFamily.Default
    FontChoice.CUSTOM -> importedFamily(imported) ?: Figtree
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
