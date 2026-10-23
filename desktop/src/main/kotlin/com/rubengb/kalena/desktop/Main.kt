package com.rubengb.kalena.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Store
import com.rubengb.kalena.desktop.player.MpvEngine
import com.rubengb.kalena.desktop.ui.KalenaTheme
import com.rubengb.kalena.desktop.ui.KalenaWindow
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.desktop.ui.MiniPlayer
import com.rubengb.kalena.desktop.ui.WindowControls
import java.awt.Cursor
import java.awt.Frame
import java.awt.MouseInfo
import java.net.InetAddress

/** Kalena for Windows: the main window and, while minimised and playing, the small one on top. */
fun main() {
    val store = Store()
    val prefs = store.prefs()
    val computer = runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Windows"
    val jellyfin = Jellyfin(prefs.deviceId, computer, BuildInfo.VERSION)
    val app = AppState(store, jellyfin) { MpvEngine.find()?.let { MpvEngine(it, prefs.volume) } }

    application {
        val windowState = rememberWindowState(size = DpSize(1440.dp, 900.dp), position = WindowPosition(Alignment.Center))
        val icon = painterResource("kalena/icon.png")
        // Minimised while something plays: the small player appears; restored, it goes.
        LaunchedEffect(windowState.isMinimized) {
            app.miniShown = windowState.isMinimized && app.player?.state?.value?.current != null
        }
        Window(
            onCloseRequest = { app.player?.close(); exitApplication() },
            state = windowState,
            title = "Kalena",
            icon = icon,
            undecorated = true,
            // After the text fields: a space typed in one (Buscar) is a space, not a pause.
            onKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) return@Window false
                when {
                    e.key == Key.Spacebar -> { app.player?.togglePause(); true }
                    e.isCtrlPressed && e.key == Key.DirectionRight -> { app.player?.next(); true }
                    e.isCtrlPressed && e.key == Key.DirectionLeft -> { app.player?.previous(); true }
                    e.key == Key.Escape && app.fullPlayer -> { app.fullPlayer = false; true }
                    else -> false
                }
            },
        ) {
            window.minimumSize = java.awt.Dimension(1100, 680)
            Box(Modifier.fillMaxSize()) {
                KalenaWindow(
                    app,
                    WindowControls(
                        minimize = { windowState.isMinimized = true },
                        toggleMaximize = {
                            windowState.placement = if (windowState.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                        },
                        close = { app.player?.close(); exitApplication() },
                        dragArea = { m, content -> WindowDraggableArea(m) { content() } },
                    ),
                )
                if (windowState.placement == WindowPlacement.Floating) ResizeEdges()
            }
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
 * The window has Kalena's own bar, so Windows gives it no borders to pull: thin areas at the
 * edges and corners resize it.
 */
@androidx.compose.runtime.Composable
private fun FrameWindowScope.ResizeEdges() {
    val w = 6.dp
    Box(Modifier.fillMaxSize()) {
        Edge(Modifier.align(Alignment.CenterEnd).width(w).fillMaxHeight(), Cursor.E_RESIZE_CURSOR, right = true)
        Edge(Modifier.align(Alignment.BottomCenter).height(w).fillMaxWidth(), Cursor.S_RESIZE_CURSOR, bottom = true)
        Edge(Modifier.align(Alignment.CenterStart).width(w).fillMaxHeight(), Cursor.W_RESIZE_CURSOR, left = true)
        Edge(Modifier.align(Alignment.BottomEnd).size(14.dp), Cursor.SE_RESIZE_CURSOR, right = true, bottom = true)
        Edge(Modifier.align(Alignment.BottomStart).size(14.dp), Cursor.SW_RESIZE_CURSOR, left = true, bottom = true)
    }
}

@androidx.compose.runtime.Composable
private fun FrameWindowScope.Edge(modifier: Modifier, cursor: Int, left: Boolean = false, right: Boolean = false, bottom: Boolean = false) {
    val frame: Frame = window
    Box(
        modifier
            .pointerHoverIcon(PointerIcon(Cursor(cursor)))
            .pointerInput(Unit) {
                var start: java.awt.Point? = null
                var bounds: java.awt.Rectangle? = null
                detectDragGesturesCompat(
                    onStart = { start = MouseInfo.getPointerInfo().location; bounds = frame.bounds },
                    onDrag = {
                        val s = start ?: return@detectDragGesturesCompat
                        val b = bounds ?: return@detectDragGesturesCompat
                        val now = MouseInfo.getPointerInfo().location
                        val dx = now.x - s.x
                        val dy = now.y - s.y
                        val min = frame.minimumSize
                        var x = b.x
                        var width = b.width
                        if (right) width = maxOf(min.width, b.width + dx)
                        if (left) {
                            width = maxOf(min.width, b.width - dx)
                            x = b.x + (b.width - width)
                        }
                        val height = if (bottom) maxOf(min.height, b.height + dy) else b.height
                        frame.setBounds(x, b.y, width, height)
                    },
                )
            },
    )
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectDragGesturesCompat(onStart: () -> Unit, onDrag: () -> Unit) {
    detectDragGestures(onDragStart = { _ -> onStart() }) { change: androidx.compose.ui.input.pointer.PointerInputChange, _: androidx.compose.ui.geometry.Offset ->
        change.consume()
        onDrag()
    }
}
