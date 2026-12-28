package com.rubengb.kalena

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.core.content.ContextCompat
import com.rubengb.kalena.ui.SonoraRoot
import com.rubengb.kalena.ui.navigation.LayoutClass
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val container get() = (application as KalenaApp).container

    /** Incremented when the notification / lock screen asks to open the full player. */
    private val openPlayerRequests = MutableStateFlow(0)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Every touch, before anyone takes it: the screen at its highest rate while things move (see [com.rubengb.kalena.ui.ScreenMotion]). */
    override fun dispatchTouchEvent(event: android.view.MotionEvent?): Boolean {
        com.rubengb.kalena.ui.ScreenMotion.poke()
        return super.dispatchTouchEvent(event)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Kalena closed by an error a moment ago: it is shown first, to send it (2.33.1).
        com.rubengb.kalena.core.CrashLog.recent(this)?.let { error ->
            showingCrash = true
            com.rubengb.kalena.core.CrashLog.show(this, error) {
                // Everything starts as usual (it was held back in KalenaApp).
                startActivity(intent)
                finish()
            }
            return
        }
        // Cold start: the opening animation takes over from Android's launch screen.
        com.rubengb.kalena.ui.components.StartIntroState.onActivityCreated(this, restored = savedInstanceState != null)
        handleIntent(intent)
        requestNotificationPermissionIfNeeded()
        followScreenModeOrientation()
        setContent {
            val windowSize = calculateWindowSizeClass(this)
            val layout = when (windowSize.widthSizeClass) {
                WindowWidthSizeClass.Compact -> LayoutClass.COMPACT
                WindowWidthSizeClass.Medium -> LayoutClass.MEDIUM
                else -> LayoutClass.EXPANDED
            }
            SonoraRoot(
                container = container,
                layout = layout,
                openPlayerRequests = openPlayerRequests,
                onDarkTheme = { dark ->
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                },
            )
        }
    }

    /** The last error's screen is shown: nothing of Kalena runs. */
    private var showingCrash = false

    /** Only re-probe after a real background interval, not on rotation/configuration changes. */
    private val endpointRefreshAfterBackgroundMs = 30_000L

    override fun onStart() {
        super.onStart()
        if (showingCrash) return
        // A long background interval can leave a previously selected endpoint stale even
        // when Android still reports the same default network. Avoid probing on every onStart:
        // it also runs during configuration changes, and a transient probe failure must not
        // interrupt a healthy session just because the app was briefly covered.
        // Kept by the app, not by this window: opening Kalena again after closing it (the app
        // stays alive for the music) is a background interval too (Jorge's review of 2.57.0).
        val stoppedAt = container.stoppedAtElapsedRealtime
        container.stoppedAtElapsedRealtime = 0L
        if (stoppedAt != 0L &&
            SystemClock.elapsedRealtime() - stoppedAt >= endpointRefreshAfterBackgroundMs
        ) {
            // Closing a connection may write to the network: never on the main thread.
            container.appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                container.forgetIdleConnections()
                container.endpoints.refreshPreservingCurrent()
            }
            // Playlists may have changed on another device meanwhile (the check in the song lists).
            container.playlistMembership.refresh()
        }
        container.player.connect()
        container.offline.resumeIfPending()
    }

    override fun onStop() {
        super.onStop()
        if (showingCrash) return
        container.stoppedAtElapsedRealtime = SystemClock.elapsedRealtime()
        container.player.release()
    }

    /**
     * Móvil → always portrait; Tablet and Coche → always landscape (either side), whatever the
     * system auto-rotate setting. Read from the stored settings so it is applied once, without
     * a first rotation with placeholder values.
     */
    private fun followScreenModeOrientation() {
        val large = resources.configuration.smallestScreenWidthDp >= 600
        lifecycleScope.launch {
            container.settings.stored
                .map { it.effectiveScreenMode(large) }
                .distinctUntilChanged()
                .collect { mode ->
                    val wanted = when (mode) {
                        com.rubengb.kalena.data.settings.ScreenMode.MOBILE -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        com.rubengb.kalena.data.settings.ScreenMode.TABLET,
                        com.rubengb.kalena.data.settings.ScreenMode.CAR -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                    if (requestedOrientation != wanted) requestedOrientation = wanted
                }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The last error's screen is shown: Kalena isn't started yet (the widget opening a page).
        if (showingCrash) return
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        // The widget: the playlist or album it shows (Rubén, 19-oct).
        val kind = intent?.getStringExtra(EXTRA_OPEN_KIND)
        val id = intent?.getStringExtra(EXTRA_OPEN_ID)
        if (kind != null && id != null) {
            intent.removeExtra(EXTRA_OPEN_KIND)
            container.openRequests.value = kind to id
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerRequests.value = openPlayerRequests.value + 1
        }
        // Tapped the "nueva versión" notification: show the update window.
        if (intent?.getBooleanExtra(EXTRA_SHOW_UPDATE, false) == true) {
            intent.removeExtra(EXTRA_SHOW_UPDATE)
            container.updates.checkNow()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "sonora.open_player"
        const val EXTRA_SHOW_UPDATE = "kalena.show_update"
        /** Opens a page: the kind ("playlist", "album") and its id (the widget). */
        const val EXTRA_OPEN_KIND = "kalena.open_kind"
        const val EXTRA_OPEN_ID = "kalena.open_id"
    }
}
