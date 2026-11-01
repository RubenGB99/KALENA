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
     * round icon of its own, while Symfonium's watch app has none. Chosen in the watch's
     * «Ajustes»; once Jorge sees which one comes out clean, only that one stays.
     */
    val VARIANTS = listOf("Círculo", "Cuadrado", "Imagen", "Del aviso")
    private const val PREFS = "kalena"
    private const val KEY_VARIANT = "now_playing_icon_variant"

    fun variant(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_VARIANT, 0).coerceIn(0, VARIANTS.lastIndex)

    /** Changes the way and, if music is playing, shows the icon again at once that way. */
    fun setVariant(context: Context, value: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_VARIANT, value).apply()
        val now = last ?: return
        hide(context)
        show(context, now.first, now.second)
    }

    /** Shows or hides the icon to match what plays on the phone (only when it changes). */
    fun sync(context: Context, playing: Boolean, title: String?, artist: String?) {
        if (playing) show(context, title, artist) else hide(context)
    }

    private fun show(context: Context, title: String?, artist: String?) {
        last = title to artist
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
            // A full square, no transparent corners: the face cuts it round.
            1 -> ongoing.setStaticIcon(R.drawable.ic_now_playing_square)
            // The same square drawn into a picture, as apps that hand over a bitmap.
            2 -> ongoing.setStaticIcon(squareBitmap(context))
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

    private fun squareBitmap(context: Context): android.graphics.drawable.Icon {
        val size = 144
        val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_now_playing_square)!!
        drawable.setBounds(0, 0, size, size)
        drawable.draw(android.graphics.Canvas(bitmap))
        return android.graphics.drawable.Icon.createWithBitmap(bitmap)
    }

    private fun hide(context: Context) {
        // Always (cheap): after Kalena restarts on the watch it does not know what it showed.
        NotificationManagerCompat.from(context).cancel(ID)
        shown = null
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
                LastSong.remember(applicationContext, state)
                LiveState.publish(state)
            }
        }
    }
}
