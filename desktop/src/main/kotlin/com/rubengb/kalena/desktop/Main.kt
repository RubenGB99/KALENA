package com.rubengb.kalena.desktop

import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.toAwtImage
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.net.InetAddress
import androidx.compose.ui.window.Tray

/** Kalena for Windows: the main window and, while minimised and playing, the small one on top. */
fun main(args: Array<String>) {
    val store = Store()
    // One Kalena at a time (Windows 1.9.0: with the tray, opening it again from Inicio is likely):
    // a second one asks the first to come forward and goes.
    val instance = SingleInstance(store.dir)
    if (!instance.claim()) {
        instance.askToShow()
        return
    }
    val prefs = store.prefs()
    val computer = runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Windows"
    val jellyfin = Jellyfin(prefs.deviceId, computer, BuildInfo.VERSION)
    val app = AppState(store, jellyfin) { MpvEngine.find()?.let { com.rubengb.kalena.desktop.player.Orders(MpvEngine(it, prefs.volume, mediaPanel = !WindowsMedia.available())) } }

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
        // Jorge's Windows list 2, point 3: the mini player is Kalena's own window shrunk, never a
        // second one beside it. While it shows, the big window hides (one icon on the taskbar);
        // leaving it, the big one comes back as it was. Minimising is plain minimising again.
        fun close() {
            app.saveWindow(windowState.placement == WindowPlacement.Maximized)
            app.player?.close()
            exitApplication()
        }
        app.quit = ::close
        // Windows 1.9.0 (Jorge, 23-nov): closing the window leaves Kalena in the tray (when chosen):
        // the music goes on and the other devices can send it here; the tray brings it back or quits.
        // Opened by Windows with the session («Abrir Kalena al iniciar Windows», 29-dic): by the clock, quiet.
        var inTray by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(StartWithWindows.QUIET in args && app.prefs.keepInTray && app.session != null) }
        fun closeWindow() {
            if (!app.prefs.keepInTray) return close()
            app.saveWindow(windowState.placement == WindowPlacement.Maximized)
            app.putUpdateAway()
            inTray = true
        }
        var mainWindow by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<java.awt.Window?>(null) }
        fun bringBack() {
            val wasHidden = inTray
            inTray = false
            if (wasHidden) app.cameBack()
            app.miniShown = false
            windowState.isMinimized = false
            mainWindow?.let { w -> java.awt.EventQueue.invokeLater { w.toFront(); w.requestFocus() } }
        }
        // WindLion's widget of Kalena (Jorge, 1-ene): favourite, the lyrics and Kalena itself, asked from the widget.
        val widgetFavorites = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
        androidx.compose.runtime.DisposableEffect(Unit) {
            WidgetLink.orders = object : WidgetLink.Orders {
                override fun toggle() { app.player?.togglePause() }
                override fun favorite() {
                    val s = app.player?.state?.value?.current ?: return
                    if (com.rubengb.kalena.desktop.data.Radio.isRadio(s.id)) return
                    val now = widgetFavorites[s.id] ?: s.favorite
                    widgetFavorites[s.id] = !now
                    app.favorite(s.id, !now) { widgetFavorites[s.id] = it }
                }
                override fun lyrics() { bringBack(); app.fullPlayer = true }
                override fun open() { bringBack() }
            }
            WidgetLink.start()
            onDispose { WidgetLink.orders = null }
        }
        WidgetFeed(app, widgetFavorites)
        // With WindLion's widget listening, it is Kalena's mini player (Jorge, 1-ene: «que el widget de WindLion haga
        // también de mini reproductor de Kalena»): «Minirreproductor» puts Kalena away and brings the widget over the
        // windows, instead of Kalena's own small window.
        LaunchedEffect(app.miniShown) {
            if (app.miniShown && WidgetLink.connected) {
                app.miniShown = false
                windowState.isMinimized = true
                kotlinx.coroutines.delay(350)
                WidgetLink.raise()
            }
        }
        // Another Kalena opened from Inicio asks this one to come forward.
        LaunchedEffect(Unit) { instance.listen { bringBack() } }
        val trayState = androidx.compose.ui.window.rememberTrayState()
        app.notice = { title, text -> trayState.sendNotification(androidx.compose.ui.window.Notification(title, text)) }
        // (Windows gives its notices through the icon by the clock: with them on, it is there too.)
        if (app.prefs.keepInTray || (app.prefs.songNotice && !app.look.galaxy)) {
            val playing by remember { app.sounding }.collectAsState(com.rubengb.kalena.desktop.player.PlayerState())
            Tray(
                icon = icon,
                state = trayState,
                tooltip = playing.current?.let { "Kalena · ${it.title}" } ?: "Kalena",
                onAction = ::bringBack,
                menu = {
                    Item("Abrir Kalena", onClick = ::bringBack)
                    Item("Salir de Kalena", onClick = ::close)
                },
            )
        }
        // Whether there is a newer Kalena: on opening, then twice a day while open.
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(1_500)
            app.sayIfUpdated()
            // (No network yet, as when it starts with Windows: a few tries more.)
            for (n in 1..5) { app.checkForUpdate(quiet = true); kotlinx.coroutines.delay(40_000); if (app.updateAsked) break }
            while (true) {
                kotlinx.coroutines.delay(12 * 60 * 60 * 1000L)
                app.checkForUpdate(quiet = true)
            }
        }
        Window(
            onCloseRequest = ::closeWindow,
            state = windowState,
            visible = !app.miniShown && !inTray,
            title = "Kalena",
            icon = icon,
            // After the text fields: a space typed in one (Buscar) is a space, not a pause.
            onKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) return@Window false
                // Material's window has a PC program's keys (29-dic).
                if (!app.look.galaxy) return@Window app.pc.key(e.key, e.isCtrlPressed, e.isShiftPressed, e.isAltPressed)
                when {
                    e.key == Key.Spacebar -> { app.player?.togglePause(); true }
                    e.isCtrlPressed && e.key == Key.DirectionRight -> { app.player?.next(); true }
                    e.isCtrlPressed && e.key == Key.DirectionLeft -> { app.player?.previous(); true }
                    e.key == Key.Escape && app.fullPlayer -> { app.fullPlayer = false; true }
                    else -> app.scrollKeys(e.key)
                }
            },
        ) {
            // Windows list 3, point 12: in Galaxy, Kalena's bar is the window's caption.
            var merged by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            LaunchedEffect(Unit) {
                mainWindow = window
                // Without the graphics card the processor draws the whole window each time: nothing in it moves for its own sake.
                // (Asked again a little later: it falls back to it on drawing the first time.)
                launch { repeat(3) { app.slowScreen = runCatching { window.renderApi.name.contains("SOFTWARE") }.getOrDefault(false); kotlinx.coroutines.delay(2_000) } }
                window.minimumSize = java.awt.Dimension(1000, 640)
                // Windows' own bar in Kalena's colours (dark, as the design's), so the window
                // moves, snaps to half the screen, takes Win + arrows and resizes as any other.
                WindowsBar.paint(window, if (app.look.galaxy) app.look.chrome else (app.materialChrome ?: app.look.chrome))
                // Where it is, when not maximised (screen pixels), for next time.
                window.addComponentListener(object : ComponentAdapter() {
                    override fun componentMoved(e: ComponentEvent) = remember()
                    override fun componentResized(e: ComponentEvent) = remember()
                    override fun componentShown(e: ComponentEvent) = remember()
                    private fun remember() {
                        if (windowState.placement == WindowPlacement.Floating && !windowState.isMinimized) {
                            val b = window.bounds
                            app.lastBounds = WindowBounds(b.x, b.y, b.width, b.height)
                        }
                        // Galaxy's glass shows the part of the wallpaper behind the window (list 2, G2).
                        runCatching { window.contentPane.locationOnScreen }.getOrNull()?.let { app.windowOrigin = androidx.compose.ui.unit.IntOffset(it.x, it.y) }
                    }
                })
                // Without the focus the glass goes solid, as Windows' own windows do.
                window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { app.windowFocused = true }
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) { app.windowFocused = false }
                })
                runCatching { window.contentPane.locationOnScreen }.getOrNull()?.let { app.windowOrigin = androidx.compose.ui.unit.IntOffset(it.x, it.y) }
            }
            // Material: Windows' title bar takes the colours of the cover too.
            LaunchedEffect(app.materialChrome, app.look.galaxy) {
                val c = app.materialChrome
                if (!app.look.galaxy && c != null) WindowsBar.paint(window, c)
            }
            LaunchedEffect(app.look.galaxy) {
                WindowsBar.paint(window, app.look.chrome)
                merged = mergeBar(window, true)
                // Windows list 3, point 8: ⏮ ⏯ ⏭ under the taskbar's thumbnail.
                WindowsTaskbar.onButton = { id ->
                    when (id) {
                        1 -> app.player?.previous()
                        2 -> app.player?.togglePause()
                        3 -> app.player?.next()
                    }
                }
                WindowsTaskbar.install()
                // Windows' media panel is Kalena's (its window, names, cover, bar, shuffle and repeat); if it cannot
                // be, mpv tells it as before.
                // Always: WindLion's widget sends its buttons through it too, even when the panel cannot be Kalena's.
                WindowsMedia.handler = mediaOrders(app)
                (WindowChrome.hwnd ?: runCatching { com.sun.jna.platform.win32.WinDef.HWND(com.sun.jna.Native.getComponentPointer(window)) }.getOrNull())?.let { h ->
                    if (!WindowsMedia.install(h) && WindowsMedia.available()) app.engineOption("media-controls", "yes")
                }
            }
            val playing by remember { app.sounding }.collectAsState(com.rubengb.kalena.desktop.player.PlayerState())
            // «Avisar al cambiar de canción»: only while something else is in front.
            LaunchedEffect(playing.current?.id) {
                val s = playing.current
                if (s != null && playing.playing && app.prefs.songNotice && !app.look.galaxy && app.connect.controlled == null && (!app.windowFocused || windowState.isMinimized || inTray) && !app.miniShown) app.notice(s.title, s.artistLine)
            }
            LaunchedEffect(playing.playing, playing.current?.id) { WindowsTaskbar.update(playing.playing, playing.current != null) }
            MediaPanelFeed(app)
            // 8b: the cover of what plays as the thumbnail (none: Windows' picture of the window).
            LaunchedEffect(playing.current?.art) {
                val art = playing.current?.art
                val image = art?.let { app.images.load(it, 400) }?.let { runCatching { it.toAwtImage() }.getOrNull() }
                WindowsTaskbar.setCover(image)
            }
            WindowChrome.onToggleMaximize = { toggleMaximize(windowState) }
            KalenaWindow(
                app,
                WindowControls(
                    minimize = { windowState.isMinimized = true },
                    toggleMaximize = { toggleMaximize(windowState) },
                    close = ::closeWindow,
                    ownTitleBar = false,
                    merged = merged,
                    maximized = windowState.placement == WindowPlacement.Maximized,
                ),
            )
        }
        if (app.miniShown) {
            val size = DpSize(400.dp, 148.dp)
            val place = remember { miniPlace(app, size) }
            val mini = rememberWindowState(size = size, position = WindowPosition(place.x.dp, place.y.dp))
            fun leave() {
                app.miniShown = false
                windowState.isMinimized = false
            }
            Window(
                onCloseRequest = ::leave,
                state = mini,
                title = "Kalena",
                icon = icon,
                undecorated = true,
                transparent = true,
                resizable = false,
                alwaysOnTop = app.prefs.miniOnTop,
            ) {
                // «Donde lo dejé»: where it is when it goes.
                androidx.compose.runtime.DisposableEffect(Unit) {
                    onDispose {
                        val b = window.bounds
                        app.updatePrefs { it.copy(miniPlace = WindowBounds(b.x, b.y, b.width, b.height)) }
                    }
                }
                val state by (app.player?.state ?: kotlinx.coroutines.flow.MutableStateFlow(com.rubengb.kalena.desktop.player.PlayerState())).collectAsState()
                KalenaTheme(app.look, app.images, state.current?.art) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerState provides state) {
                        WindowDraggableArea {
                            if (app.look.galaxy) com.rubengb.kalena.desktop.ui.GalaxyMini(app, onExit = ::leave) else com.rubengb.kalena.desktop.ui.pc.PcMini(app, onExit = ::leave)
                        }
                    }
                }
            }
        }
        // Material (Rubén, 29-dic): the cover over other programs while Kalena is minimised or by the clock.
        val away = (windowState.isMinimized || inTray) && !app.miniShown && app.session != null
        // (Only whether it sounds and which song: the second it is at would do all this again several times a second.)
        LaunchedEffect(windowState.isMinimized, inTray) { app.away = windowState.isMinimized || inTray }
        val sounding by remember { (app.player?.state ?: kotlinx.coroutines.flow.MutableStateFlow(com.rubengb.kalena.desktop.player.PlayerState())).map { it.playing to it.current }.distinctUntilChanged() }.collectAsState(false to null)
        // Out only once music sounds with Kalena away, and until it comes back or it is put away.
        var floats by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        var putAway by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        LaunchedEffect(away) { if (!away) { floats = false; putAway = false } }
        LaunchedEffect(away, sounding.first) { if (away && sounding.first) floats = true }
        // WindLion open: its island is Kalena's floating player (Jorge, 1-ene), looked at every few seconds while away.
        // (null: not known yet, so nothing shows meanwhile: it never peeks out for a moment.)
        var island by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
        LaunchedEffect(away, app.prefs.islandYield) {
            island = if (app.prefs.islandYield) null else false
            while (away && app.prefs.islandYield) { island = WidgetLink.connected || kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { IslandApps.running() }; kotlinx.coroutines.delay(4_000) }
        }
        val wanted = away && floats && !putAway && !app.look.galaxy && app.prefs.floating && island == false && sounding.second != null
        // Something over the whole screen (a game, a video): out of its way until it ends.
        // (Not known yet: not shown, so it never blinks over a game.)
        var covered by androidx.compose.runtime.remember(wanted) { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
        LaunchedEffect(wanted) { while (wanted) { covered = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FullScreen.now() }; kotlinx.coroutines.delay(1_500) } }
        if (wanted && covered == false) {
            val side = com.rubengb.kalena.desktop.ui.pc.FLOAT_SIDE
            val place = androidx.compose.runtime.remember { floatPlace(app, side) }
            // (A dialog of nobody's: it has no button of its own on the taskbar.)
            androidx.compose.ui.window.DialogWindow(
                onCloseRequest = { putAway = true },
                state = androidx.compose.ui.window.rememberDialogState(WindowPosition(place.x.dp, place.y.dp), DpSize(side.dp, side.dp)),
                title = "Kalena", icon = icon, undecorated = true, transparent = true, resizable = false, focusable = false, alwaysOnTop = true,
            ) {
                androidx.compose.runtime.DisposableEffect(Unit) {
                    onDispose { val b = window.bounds; app.updatePrefs { it.copy(floatingPlace = WindowBounds(b.x, b.y, b.width, b.height)) } }
                }
                val state by (app.player?.state ?: kotlinx.coroutines.flow.MutableStateFlow(com.rubengb.kalena.desktop.player.PlayerState())).collectAsState()
                KalenaTheme(app.look, app.images, state.current?.art) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerState provides state) {
                        WindowDraggableArea { com.rubengb.kalena.desktop.ui.pc.PcFloat(app, onOpen = ::bringBack) { putAway = true } }
                    }
                }
            }
        }
    }
}

/** Where the cover over other programs comes out: where it was left, if it is still on a screen; else over the clock. */
private fun floatPlace(app: AppState, side: Int): java.awt.Point {
    app.prefs.floatingPlace?.let { onScreen(WindowBounds(it.x, it.y, side, side), minWidth = 100, minHeight = 100) }?.let { return java.awt.Point(it.x, it.y) }
    val area = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull() ?: Rectangle(0, 0, 1280, 800)
    return java.awt.Point(area.x + area.width - side - 4, area.y + area.height - side - 4)
}

private fun toggleMaximize(state: androidx.compose.ui.window.WindowState) {
    state.placement = if (state.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
}

/**
 * Galaxy's one bar as the window's caption (Windows list 3, point 12), or Windows' own title bar
 * (Material, or anything that does not take: then never a window without a way to move it).
 */
private suspend fun mergeBar(window: java.awt.Window, galaxy: Boolean): Boolean {
    // Installed in both styles: the taskbar's thumbnail (list 3, point 8) hears through it too.
    val installed = WindowChrome.install(window)
    if (!galaxy || !installed) {
        WindowChrome.setEnabled(false)
        return false
    }
    WindowChrome.setEnabled(true)
    // Java takes the new inside of the window a moment later.
    kotlinx.coroutines.delay(300)
    if (WindowChrome.verify(window)) return true
    WindowChrome.setEnabled(false)
    return false
}

/**
 * Where the mini player comes out (Jorge's Windows list 2, point 4): a corner of the screen's
 * work area (above the taskbar), or where it was left — only if that is still on a screen
 * (a monitor unplugged, another resolution): else the bottom right corner.
 */
private fun miniPlace(app: AppState, size: DpSize): java.awt.Point {
    val area = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull() ?: Rectangle(0, 0, 1280, 800)
    val w = size.width.value.toInt()
    val h = size.height.value.toInt()
    val gap = 12
    val corner = app.miniCorner
    if (corner == com.rubengb.kalena.desktop.data.MiniCorner.LAST) {
        app.prefs.miniPlace?.let { onScreen(WindowBounds(it.x, it.y, w, h), minWidth = 100, minHeight = 100) }?.let { return java.awt.Point(it.x, it.y) }
    }
    val left = area.x + gap
    val right = area.x + area.width - w - gap
    val top = area.y + gap
    val bottom = area.y + area.height - h - gap
    return when (corner) {
        com.rubengb.kalena.desktop.data.MiniCorner.BOTTOM_LEFT -> java.awt.Point(left, bottom)
        com.rubengb.kalena.desktop.data.MiniCorner.TOP_RIGHT -> java.awt.Point(right, top)
        com.rubengb.kalena.desktop.data.MiniCorner.TOP_LEFT -> java.awt.Point(left, top)
        else -> java.awt.Point(right, bottom)
    }
}

/**
 * [b] if most of it is on one of the screens there are now; else null (a monitor that is no
 * longer connected), and the window opens maximised on the main screen.
 */
private fun onScreen(b: WindowBounds, minWidth: Int = 400, minHeight: Int = 300): WindowBounds? {
    val r = Rectangle(b.x, b.y, b.width, b.height)
    val screens = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrNull() ?: return null
    val visible = screens.any { s -> s.intersection(r).let { !it.isEmpty && it.width * it.height >= r.width * r.height / 2 } }
    return b.takeIf { visible && b.width >= minWidth && b.height >= minHeight }
}

/** What Windows' media panel (and WindLion's island, the keys, the lock screen) asks, done by Kalena's player. */
private fun mediaOrders(app: AppState) = object : WindowsMedia.Handler {
    // (Windows asks on its own threads: everything is done on the window's, as the rest of Kalena.)
    private fun on(block: (com.rubengb.kalena.desktop.player.Player) -> Unit) { java.awt.EventQueue.invokeLater { app.player?.let(block) } }
    override fun play() = on { if (!it.state.value.playing) it.togglePause() }
    override fun pause() = on { if (it.state.value.playing) it.togglePause() }
    override fun stop() = on { if (it.state.value.playing) it.togglePause() }
    override fun next() = on { it.next() }
    override fun previous() = on { it.previous() }
    override fun seek(ms: Long) = on { it.seek(ms) }
    override fun shuffle(on: Boolean) = on { if (it.state.value.shuffle != on) it.toggleShuffle() }
    override fun repeat(mode: Int) = on { pl ->
        // Kalena's cycle is OFF → ALL → ONE: as many steps as it takes, counted from now (Connect answers later).
        val order = listOf(com.rubengb.kalena.desktop.player.Repeat.OFF, com.rubengb.kalena.desktop.player.Repeat.ALL, com.rubengb.kalena.desktop.player.Repeat.ONE)
        val want = when (mode) { 1 -> 2; 2 -> 1; else -> 0 }
        val steps = (want - order.indexOf(pl.state.value.repeat) + 3) % 3
        repeat(steps) { pl.cycleRepeat() }
    }
}

/**
 * Tells Windows' media panel what Kalena shows: this computer's music, or the controlled device's (Kalena Connect).
 * The song, play or pause, shuffle and repeat as they change; how far it is, at each of those and every 5 s.
 */
@androidx.compose.runtime.Composable
private fun MediaPanelFeed(app: AppState) {
    val flow = app.player?.state ?: return
    val state by flow.collectAsState()
    val song = state.current
    val radio = com.rubengb.kalena.desktop.data.Radio.isRadio(song?.id)
    val shown = song?.let { com.rubengb.kalena.desktop.data.Radio.shown(it, state.liveTitle) }
    val cover = remember(song?.art, radio) { if (radio) null else song?.art?.let { a -> runCatching { app.jellyfin.imageUrl(a, 800) + "&format=Jpg" }.getOrNull() } }
    fun now() = shown?.let { s ->
        val st = flow.value
        WindowsMedia.Now(
            title = s.title, artist = s.artistLine, album = if (radio) null else s.album, cover = cover,
            playing = st.playing, positionMs = st.positionMs, durationMs = st.durationMs,
            shuffle = st.shuffle, repeat = when (st.repeat) { com.rubengb.kalena.desktop.player.Repeat.ONE -> 1; com.rubengb.kalena.desktop.player.Repeat.ALL -> 2; else -> 0 },
            canPrevious = !radio, canNext = !radio && (st.index < st.queue.size - 1 || st.repeat != com.rubengb.kalena.desktop.player.Repeat.OFF), live = radio,
        )
    }
    LaunchedEffect(shown?.title, shown?.artistLine, shown?.album, cover, state.playing, state.shuffle, state.repeat, state.index, state.queue.size, state.durationMs > 0) {
        WindowsMedia.show(now())
        while (state.playing) { kotlinx.coroutines.delay(5_000); WindowsMedia.show(now()) }
    }
    // A jump (dragged, skipped back) tells the new place at once.
    val second = state.positionMs / 1000
    var told by remember { androidx.compose.runtime.mutableLongStateOf(second) }
    LaunchedEffect(second) { if (kotlin.math.abs(second - told) > 2) WindowsMedia.show(now()); told = second }
}

/** Tells WindLion's widget Kalena's style, the cover's colour, the favourite and the line of the lyrics that sounds. */
@androidx.compose.runtime.Composable
private fun WidgetFeed(app: AppState, favorites: MutableMap<String, Boolean>) {
    val flow = app.player?.state ?: return
    val state by flow.collectAsState()
    val song = state.current
    val radio = com.rubengb.kalena.desktop.data.Radio.isRadio(song?.id)
    val accent by androidx.compose.runtime.produceState<String?>(null, song?.art) {
        value = runCatching { app.images.colour(song?.art) }.getOrNull()?.let { c ->
            val argb = c.toArgb()
            "#%06X".format(argb and 0xFFFFFF)
        }
    }
    val lines by androidx.compose.runtime.produceState<List<com.rubengb.kalena.desktop.data.LyricLine>>(emptyList(), song?.id, radio) {
        value = if (song == null || radio) emptyList() else runCatching { app.jellyfin.lyrics(song.id) }.getOrDefault(emptyList())
    }
    val at = state.positionMs
    val lyric = remember(lines, at / 250) {
        val timed = lines.filter { it.startMs != null && it.text.isNotBlank() }
        timed.lastOrNull { it.startMs!! <= at + 200 }?.text
    }
    // Material: the same colours as Kalena's own mini player (surfaceContainer, primary…), from the cover that plays.
    val galaxy = app.look.galaxy
    val scheme = if (galaxy) null else com.rubengb.kalena.desktop.ui.rememberCoverScheme(app.images, song?.art)
    fun hex(c: androidx.compose.ui.graphics.Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)
    val colours = scheme?.let { s ->
        mapOf("surface" to hex(s.surfaceContainer), "primary" to hex(s.primary), "onPrimary" to hex(s.onPrimary),
            "onSurface" to hex(s.onSurface), "onSurfaceVariant" to hex(s.onSurfaceVariant), "track" to hex(s.secondaryContainer))
    } ?: emptyMap()
    val fav = song?.let { favorites[it.id] ?: it.favorite } ?: false
    // Changed in Kalena itself since: Kalena's word counts again.
    LaunchedEffect(song?.id, song?.favorite) { song?.let { favorites.remove(it.id) } }
    LaunchedEffect(galaxy, accent, fav, lyric, radio, song?.id, colours) {
        WidgetLink.show(WidgetLink.State(galaxy = galaxy, accent = accent, favorite = fav, canFavorite = song != null && !radio, lyric = lyric, radio = radio, scheme = colours))
    }
}
