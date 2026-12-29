package com.rubengb.kalena.desktop

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg

/**
 * «Abrir Kalena al iniciar Windows» (29-dic): Windows' own list of what opens with the user's session
 * (HKCU\…\CurrentVersion\Run), the one its Task Manager shows. Read from Windows each time: if it is
 * turned off there, here too. Only in the installed Kalena (jpackage says where its program is).
 */
object StartWithWindows {
    private const val KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    /** Where the Task Manager keeps what it has turned off: the first byte even when it is on. */
    private const val APPROVED = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\StartupApproved\\Run"
    private const val NAME = "Kalena"
    /** Opened by Windows: it stays by the clock, without its window over the desktop. */
    const val QUIET = "--en-la-bandeja"

    private val program: String? get() = System.getProperty("jpackage.app-path")?.takeIf { it.endsWith(".exe", ignoreCase = true) }
    val possible: Boolean get() = System.getProperty("os.name").orEmpty().startsWith("Windows") && program != null

    internal fun order(program: String) = "\"$program\" $QUIET"
    /** What Windows keeps for a program allowed or not ([data], null: nothing said, allowed). */
    internal fun allowed(data: ByteArray?): Boolean = data == null || data.isEmpty() || data[0].toInt() and 1 == 0

    fun isOn(): Boolean = possible && runCatching {
        Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, KEY, NAME) &&
            allowed(if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, APPROVED, NAME)) Advapi32Util.registryGetBinaryValue(WinReg.HKEY_CURRENT_USER, APPROVED, NAME) else null)
    }.getOrDefault(false)

    /** True if it is now as asked. */
    fun set(on: Boolean): Boolean {
        val exe = program ?: return false
        return runCatching {
            if (on) {
                Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, KEY, NAME, order(exe))
                // Turned off before in the Task Manager: asked for here, it is allowed again.
                if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, APPROVED, NAME)) Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, APPROVED, NAME)
            } else if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, KEY, NAME)) Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, KEY, NAME)
        }.isSuccess && isOn() == on
    }
}
