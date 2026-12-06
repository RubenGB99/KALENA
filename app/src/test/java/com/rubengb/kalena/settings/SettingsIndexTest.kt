package com.rubengb.kalena.settings

import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.PlayerStyle
import com.rubengb.kalena.ui.settings.SettingsCategory
import com.rubengb.kalena.ui.settings.SettingsIndex
import com.rubengb.kalena.ui.settings.SettingsSearchContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 3.6.20 (Jorge, 5-dic): the search of «Ajustes». */
class SettingsIndexTest {
    private fun context(
        settings: AppSettings = AppSettings(),
        material: Boolean = false,
        galaxy: Boolean = true,
        admin: Boolean = false,
    ) = SettingsSearchContext(settings, material = material, galaxy = galaxy, admin = admin, car = false, sdk = 35)

    @Test fun findsByNameWithoutAccentsOrCase() {
        val found = SettingsIndex.search("CROSSFADE", context())
        assertEquals("Crossfade", found.first().title)
        assertEquals("Sonido › Volumen y paso entre canciones", found.first().path)
        assertEquals("Reproducción automática", SettingsIndex.search("reproduccion autom", context()).first().title)
    }

    @Test fun findsInTheExplanationToo() {
        // «DAC» is only in the explanation of «Bit-perfect USB».
        assertEquals(listOf("Bit-perfect USB"), SettingsIndex.search("dac", context()).map { it.title })
    }

    @Test fun theNameComesBeforeTheExplanation() {
        val found = SettingsIndex.search("letras", context())
        val byName = found.map { "letras" in SettingsIndex.normalize(it.title) }
        // Some found only by what they say («Borrar letras guardadas» is by name; «Guardar en
        // Jellyfin» only by its explanation), and every one found by name goes first.
        assertTrue(found.map { it.title }.toString(), byName.first() && byName.contains(false))
        assertEquals(found.map { it.title }.toString(), byName.sortedDescending(), byName)
    }

    @Test fun onlyWhatTheSectionShowsNow() {
        // Material hides the player's own look and the lyrics' size; Galaxy has no karaoke.
        assertTrue(SettingsIndex.search("tamaño de la portada", context(material = true, galaxy = false)).isEmpty())
        assertEquals(1, SettingsIndex.search("tamaño de la portada", context()).size)
        assertTrue(SettingsIndex.search("karaoke", context()).isEmpty())
        assertEquals(1, SettingsIndex.search("karaoke", context(settings = AppSettings(playerStyle = PlayerStyle.IMMERSIVE), material = true, galaxy = false)).size)
        // Apple Music's tools are for an administrator of Jellyfin.
        assertTrue(SettingsIndex.search("separar colaboraciones", context()).isEmpty())
        assertEquals(1, SettingsIndex.search("separar colaboraciones", context(admin = true)).size)
    }

    @Test fun blankFindsNothing() {
        assertTrue(SettingsIndex.search("   ", context()).isEmpty())
        assertTrue(SettingsIndex.search("zzzz", context()).isEmpty())
    }

    @Test fun noSectionHasTheSameOptionTwice() {
        val twice = SettingsIndex.entries.groupBy { it.category to it.title }.filterValues { it.size > 1 }.keys
        assertTrue(twice.toString(), twice.isEmpty())
        assertTrue(SettingsIndex.entries.none { it.category == SettingsCategory.RADIO })
    }

    /**
     * Every option written in the settings' pages is in the index, so a new one is never missing
     * from the search. Those not reachable from a section (the equalizer's own page, the
     * test builds' Recap, rows that only appear after an action) are left aside on purpose.
     */
    @Test fun everyOptionOfTheSettingsIsInTheIndex() {
        val notSearched = setOf(
            "Activar ecualizador", // the equalizer's own page
            "Kalena Recap (pruebas)", // test builds only
            "Revisar otra vez", // only after «Revisar la biblioteca»
        )
        val call = Regex("""\b(?:SettingSwitch|SettingClick|SettingSlider|SettingFocusTarget)\(\s*(?:title\s*=\s*)?"((?:[^"\\$]|\\.)*)"""")
        val dir = File("src/main/java/com/rubengb/kalena/ui/settings")
        assertTrue("no encuentro ${dir.absolutePath}", dir.isDirectory)
        val written = dir.listFiles()!!.filter { it.extension == "kt" }
            .flatMap { f -> call.findAll(f.readText()).map { it.groupValues[1] }.toList() }
            .toSet() - notSearched
        val indexed = SettingsIndex.entries.map { it.title }.toSet()
        val missing = written - indexed
        assertTrue("Opciones sin meter en SettingsIndex: $missing", missing.isEmpty())
        assertTrue(written.size > 60)
    }
}
