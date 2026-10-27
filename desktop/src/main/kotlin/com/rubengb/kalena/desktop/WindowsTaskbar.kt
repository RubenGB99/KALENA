package com.rubengb.kalena.desktop

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.BasicStroke
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Kalena's thumbnail on Windows' taskbar (Jorge's «Kalena para Windows · Lista 3», point 8), as
 * Spotify's or Media Player's: under it ⏮ ⏯ ⏭ (Windows' «thumbnail toolbar», ITaskbarList3), and
 * (8b) the cover of what plays as the thumbnail itself (DWM's «iconic» thumbnail). Only on Windows;
 * anything that does not take leaves the thumbnail as Windows draws it, never Kalena stopped.
 */
object WindowsTaskbar {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    /** ⏮ (1), ⏯ (2), ⏭ (3), clicked under the thumbnail (Windows' thread: see [install]). */
    @Volatile var onButton: (Int) -> Unit = {}

    private var taskbar: Pointer? = null
    private var hwnd: WinDef.HWND? = null
    private var icons: Map<String, Pointer> = emptyMap()
    private var buttonsAdded = false
    private var taskbarCreated = 0
    @Volatile private var playing = false
    @Volatile private var hasSong = false
    @Volatile private var cover: BufferedImage? = null

    @Suppress("FunctionName")
    private interface Ole32 : StdCallLibrary {
        fun CoInitializeEx(reserved: Pointer?, coInit: Int): Int
        fun CoCreateInstance(clsid: Pointer, outer: Pointer?, context: Int, iid: Pointer, out: PointerByReference): Int
    }

    @Suppress("FunctionName")
    private interface User32 : StdCallLibrary {
        fun LoadImageW(instance: Pointer?, name: WString, type: Int, cx: Int, cy: Int, flags: Int): Pointer?
        fun RegisterWindowMessageW(name: WString): Int
    }

    @Suppress("FunctionName")
    private interface Gdi32 : StdCallLibrary {
        fun CreateDIBSection(dc: Pointer?, info: Pointer, usage: Int, bits: PointerByReference, section: Pointer?, offset: Int): Pointer?
        fun DeleteObject(obj: Pointer): Boolean
    }

    @Suppress("FunctionName")
    private interface Dwm : StdCallLibrary {
        fun DwmSetWindowAttribute(hwnd: WinDef.HWND, attribute: Int, value: IntByReference, size: Int): Int
        fun DwmSetIconicThumbnail(hwnd: WinDef.HWND, bitmap: Pointer, flags: Int): Int
        fun DwmInvalidateIconicBitmaps(hwnd: WinDef.HWND): Int
    }

    private val ole32 by lazy { if (!windows) null else runCatching { Native.load("ole32", Ole32::class.java) }.getOrNull() }
    private val user32 by lazy { if (!windows) null else runCatching { Native.load("user32", User32::class.java) }.getOrNull() }
    private val gdi32 by lazy { if (!windows) null else runCatching { Native.load("gdi32", Gdi32::class.java) }.getOrNull() }
    private val dwm by lazy { if (!windows) null else runCatching { Native.load("dwmapi", Dwm::class.java) }.getOrNull() }

    /**
     * Sets the thumbnail up for Kalena's window (WindowChrome installed: it hears the clicks and
     * Windows' asks). On the window's event thread (COM). False if it could not.
     */
    fun install(): Boolean {
        if (taskbar != null) return true
        val h = WindowChrome.hwnd ?: return false
        val ole = ole32 ?: return false
        val user = user32 ?: return false
        return runCatching {
            ole.CoInitializeEx(null, COINIT_APARTMENTTHREADED)
            val out = PointerByReference()
            val hr = ole.CoCreateInstance(guid(CLSID_TASKBAR_LIST), null, CLSCTX_INPROC_SERVER, guid(IID_TASKBAR_LIST3), out)
            if (hr != 0 || out.value == null) return false
            val t = out.value
            if (com(t, HR_INIT) != 0) return false
            taskbar = t
            hwnd = h
            taskbarCreated = user.RegisterWindowMessageW(WString("TaskbarButtonCreated"))
            icons = listOf("prev", "play", "pause", "next").associateWith { name -> loadIcon(user, name) ?: return false }
            WindowChrome.extra = ::onMessage
            addButtons()
            true
        }.getOrDefault(false)
    }

    /** What plays now: the buttons follow (⏯ shows ⏸ while it plays; all off with nothing). */
    fun update(playing: Boolean, hasSong: Boolean) {
        if (this.playing == playing && this.hasSong == hasSong) return
        this.playing = playing
        this.hasSong = hasSong
        if (buttonsAdded) runCatching { setButtons(add = false) }
    }

    /**
     * 8b: [image] (the cover of what plays) as the thumbnail; null: Windows' own picture of the
     * window again.
     */
    fun setCover(image: BufferedImage?) {
        cover = image
        val api = dwm ?: return
        val h = hwnd ?: return
        runCatching {
            val on = if (image != null) 1 else 0
            api.DwmSetWindowAttribute(h, DWMWA_FORCE_ICONIC_REPRESENTATION, IntByReference(on), 4)
            api.DwmSetWindowAttribute(h, DWMWA_HAS_ICONIC_BITMAP, IntByReference(on), 4)
            if (image != null) api.DwmInvalidateIconicBitmaps(h)
        }
    }

    /** Windows' messages for the thumbnail (on Windows' own thread). */
    private fun onMessage(h: WinDef.HWND, msg: Int, wParam: Long, lParam: Long): Long? {
        when {
            msg == WM_COMMAND && (wParam shr 16 and 0xFFFF).toInt() == THBN_CLICKED -> {
                val id = (wParam and 0xFFFF).toInt()
                java.awt.EventQueue.invokeLater { onButton(id) }
                return 0
            }
            // The taskbar's button was made again (Explorer restarted, the window shown again).
            msg == taskbarCreated && taskbarCreated != 0 -> {
                java.awt.EventQueue.invokeLater { buttonsAdded = false; runCatching { addButtons() } }
            }
            msg == WM_DWMSENDICONICTHUMBNAIL -> {
                val image = cover ?: return null
                val maxW = (lParam shr 16 and 0xFFFF).toInt()
                val maxH = (lParam and 0xFFFF).toInt()
                if (sendThumbnail(h, image, maxW, maxH)) return 0
            }
        }
        return null
    }

    private fun addButtons() {
        if (buttonsAdded || taskbar == null) return
        if (setButtons(add = true)) buttonsAdded = true
    }

    /** The three buttons, added or brought up to date. */
    private fun setButtons(add: Boolean): Boolean {
        val t = taskbar ?: return false
        val h = hwnd ?: return false
        val buttons = Memory(THUMBBUTTON_SIZE * 3L).apply { clear() }
        fun put(i: Int, id: Int, icon: String, tip: String, enabled: Boolean) {
            val base = THUMBBUTTON_SIZE * i.toLong()
            buttons.setInt(base, THB_ICON or THB_TOOLTIP or THB_FLAGS)
            buttons.setInt(base + 4, id)
            buttons.setPointer(base + 16, icons.getValue(icon))
            buttons.setWideString(base + 24, tip.take(259))
            buttons.setInt(base + 544, if (enabled) THBF_ENABLED else THBF_DISABLED)
        }
        put(0, 1, "prev", "Anterior", hasSong)
        put(1, 2, if (playing) "pause" else "play", if (playing) "Pausa" else "Reproducir", hasSong)
        put(2, 3, "next", "Siguiente", hasSong)
        return com(t, if (add) THUMB_BAR_ADD_BUTTONS else THUMB_BAR_UPDATE_BUTTONS, h.pointer, 3, buttons) == 0
    }

    /** The cover fitted in [maxW]×[maxH] as a 32-bit bitmap, handed to Windows. */
    private fun sendThumbnail(h: WinDef.HWND, image: BufferedImage, maxW: Int, maxH: Int): Boolean {
        val gdi = gdi32 ?: return false
        val api = dwm ?: return false
        val side = minOf(maxW, maxH).coerceAtLeast(16)
        val scaled = BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB)
        scaled.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(image, 0, 0, side, side, null)
            dispose()
        }
        // BITMAPINFOHEADER: 40 bytes; top-down (negative height), 32 bits, no compression.
        val info = Memory(44).apply {
            clear()
            setInt(0, 40); setInt(4, side); setInt(8, -side); setShort(12, 1); setShort(14, 32)
        }
        val bits = PointerByReference()
        val bitmap = gdi.CreateDIBSection(null, info, 0, bits, null, 0) ?: return false
        try {
            val px = IntArray(side * side)
            scaled.getRGB(0, 0, side, side, px, 0, side)
            // Opaque cover: ARGB as Windows' BGRA in memory, nothing to premultiply.
            bits.value.write(0, px, 0, px.size)
            return api.DwmSetIconicThumbnail(h, bitmap, 0) == 0
        } finally {
            gdi.DeleteObject(bitmap)
        }
    }

    /** One of the buttons' icons (white, as Windows' own), drawn here and loaded by Windows. */
    private fun loadIcon(user: User32, name: String): Pointer? {
        val size = 32
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        img.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            color = java.awt.Color.WHITE
            stroke = BasicStroke(3f)
            fun triangle(x0: Float, x1: Float) = Path2D.Float().apply { moveTo(x0, 7f); lineTo(x1, 16f); lineTo(x0, 25f); closePath() }
            when (name) {
                "play" -> fill(triangle(10f, 25f))
                "pause" -> { fillRect(9, 7, 5, 18); fillRect(18, 7, 5, 18) }
                "next" -> { fill(triangle(7f, 21f)); fillRect(22, 7, 3, 18) }
                "prev" -> { fill(triangle(25f, 11f)); fillRect(7, 7, 3, 18) }
            }
            dispose()
        }
        val png = ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
        // An .ico with the PNG inside (Windows Vista and later read them).
        val ico = ByteArrayOutputStream().apply {
            fun le16(v: Int) { write(v and 0xFF); write(v shr 8 and 0xFF) }
            fun le32(v: Int) { le16(v and 0xFFFF); le16(v ushr 16) }
            le16(0); le16(1); le16(1)
            write(size); write(size); write(0); write(0); le16(1); le16(32); le32(png.size); le32(22)
            write(png)
        }.toByteArray()
        val file = File(System.getProperty("java.io.tmpdir"), "Kalena-miniatura-$name.ico")
        file.writeBytes(ico)
        return user.LoadImageW(null, WString(file.absolutePath), IMAGE_ICON, 0, 0, LR_LOADFROMFILE)
    }

    /** Calls method [index] of a COM object (its table of functions), [args] after the object itself. */
    private fun com(obj: Pointer, index: Int, vararg args: Any?): Int {
        val table = obj.getPointer(0)
        val f = Function.getFunction(table.getPointer(index.toLong() * Native.POINTER_SIZE), Function.ALT_CONVENTION)
        return f.invokeInt(arrayOf(obj, *args))
    }

    /** A GUID as Windows keeps it in memory. */
    private fun guid(text: String): Memory {
        val u = UUID.fromString(text)
        val msb = u.mostSignificantBits
        val lsb = u.leastSignificantBits
        return Memory(16).apply {
            setInt(0, (msb ushr 32).toInt())
            setShort(4, (msb ushr 16 and 0xFFFF).toShort())
            setShort(6, (msb and 0xFFFF).toShort())
            for (i in 0 until 8) setByte(8L + i, (lsb ushr (56 - 8 * i) and 0xFF).toByte())
        }
    }

    private const val CLSID_TASKBAR_LIST = "56FDF344-FD6D-11d0-958A-006097C9A090"
    private const val IID_TASKBAR_LIST3 = "EA1AFB91-9E28-4B86-90E9-9E9F8A5EEFAF"
    private const val COINIT_APARTMENTTHREADED = 2
    private const val CLSCTX_INPROC_SERVER = 1
    // ITaskbarList3's methods, by their place (IUnknown 0–2, ITaskbarList 3–7, ITaskbarList2 8).
    private const val HR_INIT = 3
    private const val THUMB_BAR_ADD_BUTTONS = 15
    private const val THUMB_BAR_UPDATE_BUTTONS = 16
    // THUMBBUTTON on 64 bits: mask, id, bitmap, (pad), icon, tip[260], flags; 552 bytes.
    private const val THUMBBUTTON_SIZE = 552
    private const val THB_ICON = 0x2
    private const val THB_TOOLTIP = 0x4
    private const val THB_FLAGS = 0x8
    private const val THBF_ENABLED = 0
    private const val THBF_DISABLED = 1
    private const val THBN_CLICKED = 0x1800
    private const val WM_COMMAND = 0x0111
    private const val WM_DWMSENDICONICTHUMBNAIL = 0x0323
    private const val DWMWA_FORCE_ICONIC_REPRESENTATION = 7
    private const val DWMWA_HAS_ICONIC_BITMAP = 10
    private const val IMAGE_ICON = 1
    private const val LR_LOADFROMFILE = 0x10
}
