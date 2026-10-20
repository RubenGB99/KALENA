package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.theme.fitsHeaderFont
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeaderFontTest {
    @Test
    fun headersFitTheFontWhole() {
        listOf("Inicio", "Buscar", "Biblioteca", "Identificar canción", "Inicio y barra", "Descargas y espacio", "Servidor y biblioteca", "Estilo y tema", "Acerca de Kalena", "Actualizaciones", "Kalena Connect", "Sin conexión", "Ajustes")
            .forEach { assertTrue(it, fitsHeaderFont(it)) }
        // A missing letter keeps the app's font for the whole title.
        assertFalse(fitsHeaderFont("Straße"))
        assertFalse(fitsHeaderFont("Ørsted"))
    }
}
