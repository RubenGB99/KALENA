package com.rubengb.kalena.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where Inmersivo's «⋯» panel opens, and when its options show (MenuPopup). */
class MenuGeometryTest {
    private val size = Size(252f, 300f)
    private val screen = 402f
    private val margin = 16f

    @Test fun topRightButtonOpensDownOnItsCorner() {
        val r = panelRect(Rect(Offset(342f, 61.7f), Size(44f, 44f)), size, screen, margin, top = 40f, bottom = 850f)
        assertEquals(386f, r.right, 0.01f)
        assertEquals(61.7f, r.top, 0.01f)
    }

    @Test fun bottomLeftButtonOpensUpwards() {
        val r = panelRect(Rect(Offset(20f, 780f), Size(44f, 44f)), size, screen, margin, top = 40f, bottom = 850f)
        assertEquals(20f, r.left, 0.01f)
        assertEquals(824f, r.bottom, 0.01f)
    }

    @Test fun alwaysInsideTheScreen() {
        val r = panelRect(Rect(Offset(380f, 600f), Size(44f, 44f)), Size(252f, 700f), screen, margin, top = 40f, bottom = 850f)
        assertEquals(true, r.right <= screen - margin + 0.01f)
        assertEquals(40f, r.top, 0.01f)
    }

    @Test fun optionsShowOverTheLastPartOfTheGrowth() {
        assertEquals(0f, contentAlpha(0.5f), 0f)
        assertEquals(0f, contentAlpha(0.85f), 0.001f)
        assertEquals(0.5f, contentAlpha(0.925f), 0.001f)
        assertEquals(1f, contentAlpha(1.02f), 0f)
    }
}
