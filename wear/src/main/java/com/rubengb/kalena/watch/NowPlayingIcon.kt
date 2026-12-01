package com.rubengb.kalena.watch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearNowPlaying
import com.rubengb.kalena.wearlink.WearPaths
import com.rubengb.kalena.wearlink.WearState

/**
 * Kalena's icon on the watch face while music plays (1.2.0, Jorge's note): Kalena on the watch
 * announces its own ongoing activity, so the face shows its icon and tapping it opens Kalena,
 * at the top, on the cover. When the music stops the icon goes. Wear OS may also keep its own
 * media control; the watch has a setting so it does not open by itself.
 */
object NowPlayingIcon {
    private const val CHANNEL = "kalena_sonando"
    private const val ID = 1207
    /** Opened from the watch face's icon: Kalena goes to the top. */
    const val EXTRA_TO_TOP = "kalena_to_top"

    @Volatile private var shown: Pair<String?, String?>? = null
    @Volatile private var last: Pair<String?, String?>? = null

    /**
     * Which way the icon is given to the watch face — a test (Jorge's review of 2.57.0): the grey
     * ring Samsung's face draws around Kalena's icon is still there after the launcher icon and a
     * round icon of its own, while Symfonium's watch app has none; on Jorge's captures the face
     * draws Kalena's circle smaller than its slot and fills the rest grey. Chosen in the watch's
     * «Ajustes»; once Jorge sees which one comes out clean, only that one stays.
     */
    val VARIANTS = listOf("Círculo", "Círculo grande", "Cuadrado grande", "Del aviso", "Fondo negro", "Ninguno", "Sesión de música")
    private const val PREFS = "kalena"
    private const val KEY_VARIANT = "now_playing_icon_variant"

    // Jorge, 11-nov: «Sesión de música» is the one without the grey ring that opens Kalena; it is
    // the only one now (the test's choice in «Ajustes» is gone).
    @Suppress("UNUSED_PARAMETER")
    fun variant(context: Context): Int = MIRROR

    /** Changes the way and, if music is playing, shows the icon again at once that way. */
    fun setVariant(context: Context, value: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_VARIANT, value).apply()
        bridging(context)
        val now = last ?: return
        hide(context)
        show(context, now.first, now.second)
    }

    /** Shows or hides the icon to match what plays on the phone (only when it changes). */
    fun sync(context: Context, playing: Boolean, title: String?, artist: String?) {
        if (playing) show(context, title, artist) else hide(context)
    }

    /** «Ninguno»: Kalena puts nothing of its own on the face (see [show]). */
    private const val NONE = 5
    /** «Sesión de música»: what plays on the phone as a music session on the watch ([PhoneMirror]). */
    private const val MIRROR = 6

    /** The phone's whole state (cover, playing or not), for «Sesión de música». */
    fun state(context: Context, state: WearState) {
        if (variant(context) == MIRROR) PhoneMirror.update(context, state)
    }

    /**
     * «Sesión de música» (Jorge, 4-nov): the watch also showed the phone's own notice of the music,
     * copied by Wear OS («GRAN VÍA · Kalena», with the grey ring, opening the watch's player) under
     * Kalena's. With it the copies of the phone's notices are off (the watch app has its own); with
     * any other way, on as always. Same package on phone and watch, so this is Kalena's own setting.
     */
    fun bridging(context: Context) {
        runCatching {
            androidx.wear.phone.interactions.notifications.BridgingManager.fromContext(context).setConfig(
                androidx.wear.phone.interactions.notifications.BridgingConfig.Builder(context, variant(context) != MIRROR).build(),
            )
        }
    }

    private fun show(context: Context, title: String?, artist: String?) {
        last = title to artist
        // Symfonium's watch app (its APK, Jorge 3-nov) has no ongoing activity at all: the «S» on
        // the face, with no grey plate, is its launcher icon, which the system shows for the music
        // playing. A test of the same here: no icon of Kalena's own, to see what the face shows.
        if (variant(context) == NONE) {
            hide(context)
            return
        }
        if (variant(context) == MIRROR) {
            bridging(context)
            NotificationManagerCompat.from(context).cancel(ID)
            shown = null
            PhoneMirror.update(context, title, artist)
            return
        }
        if (shown == (title to artist)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Música sonando", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, WatchActivity::class.java)
                .putExtra(EXTRA_TO_TOP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val name = title ?: "Kalena"
        val builder = NotificationCompat.Builder(context, CHANNEL)
            // The new icon, as in the app list (Jorge's note of 13-oct, night), not the old white logo.
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            // Kalena's colour (Jorge's review of 2.46.0): without one, Samsung's face puts a light
            // grey circle behind the icon, seen as a ring around it (Samsung Music, which gives its
            // colour, has none). With it, that circle is Kalena's colour and the ring disappears.
            .setColor(ContextCompat.getColor(context, R.color.kalena_icon_background))
            .setContentTitle(name)
            .setContentText(artist)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
        val status = Status.Builder().addTemplate("#title#").addPart("title", Status.TextPart(name)).build()
        val ongoing = OngoingActivity.Builder(context, ID, builder)
            .setTouchIntent(open)
            .setStatus(status)
        when (variant(context)) {
            // A full circle of Kalena's colour with the white logo (Jorge's list of 26-oct, point 3).
            0 -> ongoing.setStaticIcon(R.drawable.ic_now_playing)
            // The circle drawn past the icon's edges: shrunk by the face, it still fills its slot.
            1 -> ongoing.setStaticIcon(R.drawable.ic_now_playing_big)
            // The same, a square: no transparent corners at all; the face cuts it round.
            2 -> ongoing.setStaticIcon(R.drawable.ic_now_playing_square)
            // Black with a teal K, like Symfonium's (Jorge, 3-nov): its icon has a black background
            // and the face shows it with no grey ring.
            4 -> ongoing.setStaticIcon(R.drawable.ic_now_playing_black)
            // None of its own: the face takes the notice's small icon on Kalena's colour.
            else -> Unit
        }
        ongoing.build().apply(context)
        try {
            NotificationManagerCompat.from(context).notify(ID, builder.build())
            shown = title to artist
        } catch (_: SecurityException) {
        }
    }

    private fun hide(context: Context) {
        // Always (cheap): after Kalena restarts on the watch it does not know what it showed.
        NotificationManagerCompat.from(context).cancel(ID)
        shown = null
        PhoneMirror.hide(context)
    }
}

/**
 * Receives what the phone sends unasked: «music started / stopped» (1.2.0) and, since 1.3.0, the
 * whole state the moment it changes, for Kalena's screen if it is open and for the last song.
 */
class NowPlayingListener : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            WearPaths.NOW_PLAYING -> {
                val now = runCatching { WearJson.decodeFromString(WearNowPlaying.serializer(), event.data.decodeToString()) }.getOrNull() ?: return
                NowPlayingIcon.sync(applicationContext, now.playing, now.title, now.artist)
            }
            WearPaths.STATE_NOW -> {
                val state = runCatching { WearJson.decodeFromString(com.rubengb.kalena.wearlink.WearState.serializer(), event.data.decodeToString()) }.getOrNull() ?: return
                NowPlayingIcon.sync(applicationContext, state.isPlaying && state.songId != null, state.title, state.artist)
                NowPlayingIcon.state(applicationContext, state)
                LastSong.remember(applicationContext, state)
                LiveState.publish(state)
                PhoneWatchdog.heard(applicationContext, state)
            }
        }
    }
}
