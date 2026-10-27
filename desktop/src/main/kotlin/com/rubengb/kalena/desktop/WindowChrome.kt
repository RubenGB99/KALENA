package com.rubengb.kalena.desktop

import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.win32.StdCallLibrary
import java.util.concurrent.ConcurrentHashMap

/**
 * One bar at the top (Jorge's «Kalena para Windows · Lista 3», point 12): Kalena's bar of sections
 * takes the place of Windows' title bar, as Spotify or Media Player, and Windows still treats it
 * as its own. The window keeps Windows' frame; only its caption goes (WM_NCCALCSIZE), and Windows
 * is told which parts of Kalena's bar are «caption» (WM_NCHITTEST): there the window is dragged,
 * snapped to the screen's edges and double-clicked to maximise; the top edge resizes it; Kalena's
 * maximise button is Windows' own one for it (HTMAXBUTTON), so Windows 11's snap layouts open on
 * it. Every other part of the bar (back, sections, search, profile, minimise, close) is Kalena's.
 *
 * Only on Windows. Anything that fails leaves Windows' own title bar as it was (list 1), never a
 * window that cannot be moved: [install] says whether it took, and [verify] whether Windows and
 * Java agree on the window's new inside.
 */
object WindowChrome {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    /** Kalena's bar is the window's caption now (Galaxy, once installed and verified). */
    @Volatile var enabled = false
        private set

    /** The height of Kalena's bar, in the window's pixels (the band Windows may drag by). */
    @Volatile var barHeightPx = 0f

    /** Parts of Kalena's bar that are Kalena's own (buttons, sections, search…), in window pixels. */
    val interactive = ConcurrentHashMap<Any, Rect>()

    /** Kalena's maximise button, in window pixels: Windows' own one for its snap layouts. */
    @Volatile var maximizeButton: Rect? = null

    /** The pointer is on the maximise button (Windows tells it, not Compose: it is the caption's). */
    var maximizeHovered by mutableStateOf(false)
    var maximizePressed by mutableStateOf(false)

    /** Maximise or restore (set by the window). */
    @Volatile var onToggleMaximize: () -> Unit = {}

    /** The window, once [install]ed. */
    var hwnd: WinDef.HWND? = null
        private set

    /**
     * Messages for others (the taskbar's thumbnail, list 3 point 8): called first for each one, on
     * Windows' own thread; a value back means it was handled (that is the answer to Windows).
     */
    @Volatile var extra: ((hwnd: WinDef.HWND, msg: Int, wParam: Long, lParam: Long) -> Long?)? = null
    private var previous: Pointer? = null
    // Kept here: Windows calls it for as long as the window lives.
    private var proc: WndProc? = null

    @Suppress("FunctionName")
    private interface User32 : StdCallLibrary {
        fun SetWindowLongPtrW(hwnd: WinDef.HWND, index: Int, proc: WndProc): Pointer?
        fun CallWindowProcW(previous: Pointer, hwnd: WinDef.HWND, msg: Int, wParam: WinDef.WPARAM, lParam: WinDef.LPARAM): WinDef.LRESULT
        fun ScreenToClient(hwnd: WinDef.HWND, point: WinDef.POINT): Boolean
        fun IsZoomed(hwnd: WinDef.HWND): Boolean
        fun GetDpiForWindow(hwnd: WinDef.HWND): Int
        fun GetSystemMetricsForDpi(index: Int, dpi: Int): Int
        fun SetWindowPos(hwnd: WinDef.HWND, after: WinDef.HWND?, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Boolean
    }

    private interface WndProc : StdCallLibrary.StdCallCallback {
        fun callback(hwnd: WinDef.HWND, msg: Int, wParam: WinDef.WPARAM, lParam: WinDef.LPARAM): WinDef.LRESULT
    }

    private val user32: User32? by lazy {
        if (!windows) null else runCatching { Native.load("user32", User32::class.java) }.getOrNull()
    }

    /** Takes over the window's messages (still off: see [setEnabled]). False if it could not. */
    fun install(window: java.awt.Window): Boolean {
        if (previous != null) return true
        val api = user32 ?: return false
        return runCatching {
            val h = WinDef.HWND(Pointer(Native.getComponentID(window)))
            val p = object : WndProc {
                override fun callback(hwnd: WinDef.HWND, msg: Int, wParam: WinDef.WPARAM, lParam: WinDef.LPARAM): WinDef.LRESULT =
                    try {
                        handle(api, hwnd, msg, wParam, lParam)
                    } catch (_: Throwable) {
                        api.CallWindowProcW(previous!!, hwnd, msg, wParam, lParam)
                    }
            }
            proc = p
            val old = api.SetWindowLongPtrW(h, GWLP_WNDPROC, p) ?: return false
            previous = old
            hwnd = h
            true
        }.getOrDefault(false)
    }

    /** Kalena's bar as the caption ([on]) or Windows' own title bar back. */
    fun setEnabled(on: Boolean) {
        val api = user32 ?: return
        val h = hwnd ?: return
        if (enabled == on) return
        enabled = on
        if (!on) { maximizeHovered = false; maximizePressed = false }
        runCatching { api.SetWindowPos(h, null, 0, 0, 0, 0, SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED) }
    }

    /**
     * Whether Java took the window's new inside: no caption left above Kalena's bar. If not (a Java
     * that does not ask Windows again), Kalena's content would sit under an empty band: Windows'
     * own title bar comes back instead.
     */
    fun verify(window: java.awt.Window): Boolean {
        if (!enabled) return false
        val top = window.insets.top
        // Maximised, the frame's thickness stays above (a few pixels); a caption is far more.
        return top <= 16
    }

    private fun handle(api: User32, hwnd: WinDef.HWND, msg: Int, wParam: WinDef.WPARAM, lParam: WinDef.LPARAM): WinDef.LRESULT {
        val prev = previous!!
        extra?.let { hook ->
            val handled = runCatching { hook(hwnd, msg, wParam.toLong(), lParam.toLong()) }.getOrNull()
            if (handled != null) return WinDef.LRESULT(handled)
        }
        if (!enabled) return api.CallWindowProcW(prev, hwnd, msg, wParam, lParam)
        when (msg) {
            WM_NCCALCSIZE -> if (wParam.toLong() != 0L) {
                // Windows works out the frame; then the top is put back where the window starts,
                // so the caption goes and the sides and bottom keep Windows' borders for resizing.
                val rect = Pointer(lParam.toLong())
                val top = rect.getInt(4)
                api.CallWindowProcW(prev, hwnd, msg, wParam, lParam)
                // Maximised, the window reaches past the screen by its frame: kept inside it.
                rect.setInt(4, if (api.IsZoomed(hwnd)) top + frame(api, hwnd) else top)
                return WinDef.LRESULT(0)
            }
            WM_NCHITTEST -> {
                val hit = api.CallWindowProcW(prev, hwnd, msg, wParam, lParam).toInt()
                if (hit != HTCLIENT) return WinDef.LRESULT(hit.toLong())
                val l = lParam.toLong()
                val point = WinDef.POINT((l and 0xFFFF).toShort().toInt(), ((l shr 16) and 0xFFFF).toShort().toInt())
                api.ScreenToClient(hwnd, point)
                return WinDef.LRESULT(hitTest(point.x.toFloat(), point.y.toFloat(), resizeBand = if (api.IsZoomed(hwnd)) 0 else frame(api, hwnd)).toLong())
            }
            WM_NCMOUSEMOVE -> if (wParam.toInt() == HTMAXBUTTON) {
                maximizeHovered = true
                return api.CallWindowProcW(prev, hwnd, msg, wParam, lParam)
            } else {
                maximizeHovered = false; maximizePressed = false
            }
            WM_NCMOUSELEAVE -> { maximizeHovered = false; maximizePressed = false }
            // Windows' own handling of its maximise button would draw the old one: Kalena's does it.
            WM_NCLBUTTONDOWN -> if (wParam.toInt() == HTMAXBUTTON) {
                maximizePressed = true
                return WinDef.LRESULT(0)
            }
            WM_NCLBUTTONUP -> if (wParam.toInt() == HTMAXBUTTON) {
                val wasPressed = maximizePressed
                maximizePressed = false
                if (wasPressed) java.awt.EventQueue.invokeLater { onToggleMaximize() }
                return WinDef.LRESULT(0)
            }
        }
        return api.CallWindowProcW(prev, hwnd, msg, wParam, lParam)
    }

    /** What a point of the window's inside is (pixels from its top left). */
    internal fun hitTest(x: Float, y: Float, resizeBand: Int): Int {
        if (y < resizeBand) return HTTOP
        if (y >= barHeightPx) return HTCLIENT
        if (maximizeButton?.contains(Offset(x, y)) == true) return HTMAXBUTTON
        if (interactive.values.any { it.contains(Offset(x, y)) }) return HTCLIENT
        return HTCAPTION
    }

    /** The frame's thickness at the window's scale (Windows' resize border). */
    private fun frame(api: User32, hwnd: WinDef.HWND): Int = runCatching {
        val dpi = api.GetDpiForWindow(hwnd).takeIf { it > 0 } ?: 96
        api.GetSystemMetricsForDpi(SM_CYFRAME, dpi) + api.GetSystemMetricsForDpi(SM_CXPADDEDBORDER, dpi)
    }.getOrDefault(8)

    private const val GWLP_WNDPROC = -4
    private const val WM_NCCALCSIZE = 0x0083
    private const val WM_NCHITTEST = 0x0084
    private const val WM_NCMOUSEMOVE = 0x00A0
    private const val WM_NCLBUTTONDOWN = 0x00A1
    private const val WM_NCLBUTTONUP = 0x00A2
    private const val WM_NCMOUSELEAVE = 0x02A2
    internal const val HTCLIENT = 1
    internal const val HTCAPTION = 2
    internal const val HTMAXBUTTON = 9
    internal const val HTTOP = 12
    private const val SM_CYFRAME = 33
    private const val SM_CXPADDEDBORDER = 92
    private const val SWP_NOSIZE = 0x0001
    private const val SWP_NOMOVE = 0x0002
    private const val SWP_NOZORDER = 0x0004
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_FRAMECHANGED = 0x0020
}
