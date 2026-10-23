package com.rubengb.kalena.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window

/**
 * Windows' own window bar in Kalena's colours (Windows 11: its background and its text; Windows
 * 10: dark). Outside Windows, or on an older one, nothing changes.
 */
object WindowsBar {
    private interface Dwm : StdCallLibrary {
        fun DwmSetWindowAttribute(hwnd: WinDef.HWND, attribute: Int, value: IntByReference, size: Int): Int
    }

    private val dwm: Dwm? by lazy {
        if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) null
        else runCatching { Native.load("dwmapi", Dwm::class.java) }.getOrNull()
    }

    private const val USE_IMMERSIVE_DARK_MODE = 20
    private const val CAPTION_COLOR = 35
    private const val TEXT_COLOR = 36

    fun paint(window: Window, background: Color) {
        val api = dwm ?: return
        runCatching {
            val hwnd = WinDef.HWND(Pointer(Native.getComponentID(window)))
            api.DwmSetWindowAttribute(hwnd, USE_IMMERSIVE_DARK_MODE, IntByReference(1), 4)
            api.DwmSetWindowAttribute(hwnd, CAPTION_COLOR, IntByReference(colorRef(background)), 4)
            api.DwmSetWindowAttribute(hwnd, TEXT_COLOR, IntByReference(colorRef(Color.White.copy(alpha = 0.85f))), 4)
        }
    }

    /** Windows' COLORREF: 0x00BBGGRR. */
    private fun colorRef(c: Color): Int {
        val argb = c.toArgb()
        val r = argb shr 16 and 0xFF
        val g = argb shr 8 and 0xFF
        val b = argb and 0xFF
        return (b shl 16) or (g shl 8) or r
    }
}
