package com.rubengb.kalena.ui.settings

import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.R
import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.PlayerStyle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 27-dic: each option of «Ajustes» has its symbol in Material, and each symbol is in the font (one that is not is written out as text over the line). */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(application = android.app.Application::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class SettingSymbolsTest {
    @Test fun everyOptionHasOne() {
        val all = SettingsSearchContext(AppSettings(playerStyle = PlayerStyle.IMMERSIVE, collapseBars = true, onlineLyrics = true, saveOnlineLyrics = true), material = true, galaxy = false, admin = true, car = true, sdk = 36)
        val without = SettingsIndex.entries.filter { it.shown(all) }.map { it.title }.filter { it !in settingSymbols && !it.startsWith("Posición ") }
        assertEquals(emptyList<String>(), without)
    }

    @Test fun everySymbolIsInTheFont() {
        val font = androidx.core.content.res.ResourcesCompat.getFont(ApplicationProvider.getApplicationContext(), R.font.material_symbols_rounded)
        val paint = android.graphics.Paint().apply { typeface = font; textSize = 100f }
        fun isOne(name: String) = paint.measureText(name) in 90f..110f
        // (The measure tells them apart: this one is not in the font.)
        assertEquals(false, isOne("signal_cellular_alt"))
        assertEquals(emptyList<String>(), settingSymbols.values.distinct().filterNot(::isOne))
    }
}
