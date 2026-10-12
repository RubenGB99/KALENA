package com.rubengb.kalena.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.ui.theme.LyricsFamilies
import com.rubengb.kalena.ui.theme.lyricsStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsFontTest {
    private val families = LyricsFamilies(FontFamily.Serif, FontFamily.Monospace, displayImported = false, textImported = false)

    @Test
    fun bigLyricsUseTheBigFontAndSmallOnesTheSmallOne() {
        val big = lyricsStyle(TextStyle(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp), families)
        assertEquals(FontFamily.Serif, big.fontFamily)
        assertEquals(FontWeight.ExtraBold, big.fontWeight)
        assertEquals(0f, big.letterSpacing.value, 0f)
        val unsynced = lyricsStyle(TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold), families)
        assertEquals(FontFamily.Serif, unsynced.fontFamily)
        assertEquals(FontWeight.Bold, unsynced.fontWeight)
        val preview = lyricsStyle(TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), families)
        assertEquals(FontFamily.Monospace, preview.fontFamily)
        assertEquals(FontWeight.Bold, preview.fontWeight)
        val backgroundVocals = lyricsStyle(TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold), families, secondary = true)
        assertEquals(FontFamily.Monospace, backgroundVocals.fontFamily)
    }
}
