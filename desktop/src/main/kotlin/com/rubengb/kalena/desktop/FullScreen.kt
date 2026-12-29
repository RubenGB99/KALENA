package com.rubengb.kalena.desktop

import com.sun.jna.Native
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary

/** Whether something else has the whole screen (a game, a video, a presentation), as Windows says it. */
object FullScreen {
    @Suppress("FunctionName")
    private interface Shell32 : StdCallLibrary { fun SHQueryUserNotificationState(state: IntByReference): Int }

    private val shell by lazy { if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) null else runCatching { Native.load("shell32", Shell32::class.java) }.getOrNull() }

    fun now(): Boolean = runCatching { val s = IntByReference(); shell?.SHQueryUserNotificationState(s) == 0 && busy(s.value) }.getOrDefault(false)

    /** QUNS_BUSY, QUNS_RUNNING_D3D_FULL_SCREEN and QUNS_PRESENTATION_MODE. */
    internal fun busy(state: Int) = state in 2..4
}
