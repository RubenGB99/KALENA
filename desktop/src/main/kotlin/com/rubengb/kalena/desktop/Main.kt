package com.rubengb.kalena.desktop

import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Store
import com.rubengb.kalena.desktop.data.WindowBounds
import com.rubengb.kalena.desktop.player.MpvEngine
import com.rubengb.kalena.desktop.ui.KalenaTheme
import com.rubengb.kalena.desktop.ui.KalenaWindow
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.desktop.ui.MiniPlayer
import com.rubengb.kalena.desktop.ui.WindowControls
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.net.InetAddress

/** Kalena for Windows: the main window and, while minimised and playing, the small one on top. */
fun main() {
    val store = Store()
    val prefs = store.prefs()
    val computer = runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Windows"
    val jellyfin = Jellyfin(prefs.deviceId, computer, BuildInfo.VERSION)
    val app = AppState(store, jellyfin) { MpvEngine.find()?.let { MpvEngine(it, prefs.volume) } }

    application {
        // Jorge's list 1, point 2: the first time maximised inside the work area (the taskbar
        // stays visible); then as it was left, put back on a screen if that one is gone.
        val saved = prefs.windowBounds?.let { onScreen(it) }
        val windowState = rememberWindowState(
            placement = if (prefs.maximized || saved == null) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = saved?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1280.dp, 800.dp),
            position = saved?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition(Alignment.Center),
        )
        val icon = painterResource("kalena/icon.png")
        // Minimised while something plays: the small player appears; restored, it goes.
        LaunchedEffect(windowState.isMinimized) {
            app.miniShown = windowState.isMinimized && app.player?.state?.value?.current != null
        }
        fun close() {
            app.saveWindow(windowState.placement == WindowPlacement.Maximized)
            app.player?.close()
            exitApplication()
        }
        app.quit = ::close
        // Whether there is a newer Kalena: a while after opening, then twice a day while open.
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(8_000)
            while (true) {
                app.checkForUpdate(quiet = true)
                kotlinx.coroutines.delay(12 * 60 * 60 * 1000L)
            }
        }
        Window(
            onCloseRequest = ::close,
            state = windowState,
            title = "Kalena",
            icon = icon,
            // After the text fields: a space typed in one (Buscar) is a space, not a pause.
            onKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) return@Window false
                when {
                    e.key == Key.Spacebar -> { app.player?.togglePause(); true }
                    e.isCtrlPressed && e.key == Key.DirectionRight -> { app.player?.next(); true }
                    e.isCtrlPressed && e.key == Key.DirectionLeft -> { app.player?.previous(); true }
                    e.key == Key.Escape && app.fullPlayer -> { app.fullPlayer = false; true }
                    else -> app.scrollKeys(e.key)
                }
            },
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = java.awt.Dimension(1000, 640)
                // Windows' own bar in Kalena's colours (dark, as the design's), so the window
                // moves, snaps to half the screen, takes Win + arrows and resizes as any other.
                WindowsBar.paint(window, app.look.chrome)
                // Where it is, when not maximised (screen pixels), for next time.
                window.addComponentListener(object : ComponentAdapter() {
                    override fun componentMoved(e: ComponentEvent) = remember()
                    override fun componentResized(e: ComponentEvent) = remember()
                    private fun remember() {
                        if (windowState.placement == WindowPlacement.Floating && !windowState.isMinimized) {
                            val b = window.bounds
                            app.lastBounds = WindowBounds(b.x, b.y, b.width, b.height)
                        }
                    }
                })
            }
            LaunchedEffect(app.look.galaxy) { WindowsBar.paint(window, app.look.chrome) }
            KalenaWindow(app, WindowControls(ownTitleBar = false))
        }
        if (app.miniShown) {
            val mini = rememberWindowState(size = DpSize(400.dp, 132.dp), position = WindowPosition(Alignment.BottomEnd))
            Window(
                onCloseRequest = { app.miniShown = false },
                state = mini,
                title = "Kalena",
                icon = icon,
                undecorated = true,
                transparent = true,
                resizable = false,
                alwaysOnTop = true,
            ) {
                val state by (app.player?.state ?: kotlinx.coroutines.flow.MutableStateFlow(com.rubengb.kalena.desktop.player.PlayerState())).collectAsState()
                KalenaTheme(app.look) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerState provides state) {
                        WindowDraggableArea {
                            MiniPlayer(app, onOpen = {
                                app.miniShown = false
                                windowState.isMinimized = false
                            }, onClose = { app.miniShown = false })
                        }
                    }
                }
            }
        }
    }
}

/**
 * [b] if most of it is on one of the screens there are now; else null (a monitor that is no
 * longer connected), and the window opens maximised on the main screen.
 */
private fun onScreen(b: WindowBounds): WindowBounds? {
    val r = Rectangle(b.x, b.y, b.width, b.height)
    val screens = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrNull() ?: return null
    val visible = screens.any { s -> s.intersection(r).let { !it.isEmpty && it.width * it.height >= r.width * r.height / 2 } }
    return b.takeIf { visible && b.width >= 400 && b.height >= 300 }
}
