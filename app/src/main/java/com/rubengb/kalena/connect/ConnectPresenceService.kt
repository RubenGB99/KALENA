package com.rubengb.kalena.connect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.MainActivity
import com.rubengb.kalena.R
import com.rubengb.kalena.player.ArtworkProvider
import coil3.toBitmap
import coil3.request.allowHardware
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Kalena Connect with Kalena closed (3.4.0, Jorge, 23-nov: «si pongo una canción en cualquier
 * dispositivo con Kalena que en tiempo real también salga en los demás, aunque esté bloqueado,
 * Kalena cerrada o en segundo plano, o con la pantalla apagada»).
 *
 * A foreground service (Android asks for its notification to be shown while it runs) that keeps
 * Kalena Connect awake: the socket with Jellyfin stays open and the other devices are watched as
 * if Kalena were on screen. While nothing plays here its notification says it is connected; when
 * another device plays and Kalena follows it, the notification becomes that music's — cover,
 * title, artist and its buttons, also on the lock screen — and the buttons act on that device.
 * Music playing here has its own notification (PlaybackService): this one goes quiet meanwhile.
 *
 * Ajustes → Kalena Connect → «Seguir con Kalena cerrada» turns it on and off (on by default).
 */
class ConnectPresenceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
    private var artFor: String? = null
    private var art: Bitmap? = null
    private var shown: Shown? = null

    /** What the notification shows now (it is rebuilt only when this changes). */
    private data class Shown(
        val device: String?,
        val songId: String?,
        val title: String?,
        val artist: String?,
        val playing: Boolean,
        val durationMs: Long,
        val hasArt: Boolean,
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        channel(this)
        // Android may refuse it (12+: started again by itself with Kalena in the background): then
        // it simply stops; Kalena starts it again when it is on screen or the phone starts.
        if (!goForeground(idleNotification())) {
            stopSelf()
            return
        }
        val container = (application as KalenaApp).container
        container.connect.setBackgroundAwake(true)
        scope.launch {
            combine(container.connect.controlling, container.player.state, container.player.localState) { device, state, local ->
                // Only the music of another device: what plays (or is about to play) here has the
                // player's own notification. Same rule as PlaybackService.showingRemote.
                val remote = device != null && !local.playWhenReady && state.current != null
                Shown(
                    device = if (remote) device?.name else null,
                    songId = if (remote) state.current?.id else null,
                    title = if (remote) state.current?.title else null,
                    artist = if (remote) state.current?.artistLine else null,
                    playing = remote && state.isPlaying,
                    durationMs = if (remote) state.durationMs else 0L,
                    hasArt = false,
                ) to state.current?.artwork
            }.distinctUntilChanged().collect { (s, artwork) ->
                if (s.songId != null && s.songId != artFor) {
                    artFor = s.songId
                    art = null
                    if (artwork != null) scope.launch {
                        val bitmap = loadArt(ArtworkProvider.uriFor(artwork))
                        if (artFor == s.songId) {
                            art = bitmap
                            shown?.let { show(it.copy(hasArt = bitmap != null)) }
                        }
                    }
                }
                show(s.copy(hasArt = art != null))
            }
        }
        // The position on the lock screen follows the other device's (its jumps, its corrections).
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(3_000)
                val s = shown ?: continue
                if (s.songId == null) continue
                session?.setPlaybackState(playbackState(s.playing))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> remote { it.togglePlayPause() }
            ACTION_NEXT -> remote { it.next() }
            ACTION_PREVIOUS -> remote { it.previous() }
        }
        // Not started again by Android on its own: from the background it may not let (12+);
        // Kalena on screen and the phone starting do it.
        return START_NOT_STICKY
    }

    /** A button acts only while another device is followed (never on this one's paused queue). */
    private fun remote(act: (com.rubengb.kalena.player.PlayerConnection) -> Unit) {
        val container = (application as KalenaApp).container
        if (container.connect.controlling.value == null) return
        act(container.player)
    }

    override fun onDestroy() {
        (application as KalenaApp).container.connect.setBackgroundAwake(false)
        (application as KalenaApp).container.connect.remoteCardShown.value = false
        session?.release()
        session = null
        scope.cancel()
        super.onDestroy()
    }

    private fun show(s: Shown) {
        if (s == shown) return
        val before = shown
        shown = s
        val manager = getSystemService(NotificationManager::class.java) ?: return
        // The watch's face shows the music of the other device too (as it does what plays here).
        val wasRemote = before?.songId != null
        if (s.songId != null) (application as KalenaApp).container.wearNowPlaying.update(s.playing, s.title, s.artist)
        else if (wasRemote && !(application as KalenaApp).container.player.localState.value.isPlaying) (application as KalenaApp).container.wearNowPlaying.update(false, null, null)
        val notification = if (s.songId == null) {
            session?.isActive = false
            idleNotification()
        } else musicNotification(s)
        manager.notify(NOTIFICATION_ID, notification)
        (application as KalenaApp).container.connect.remoteCardShown.value = s.songId != null
    }

    private fun goForeground(notification: Notification): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (_: Exception) {
        false
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(name: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, ConnectPresenceService::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Nothing plays elsewhere: a quiet line, «Kalena Connect conectado». */
    private fun idleNotification(): Notification = Notification.Builder(this, IDLE_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("Kalena Connect conectado")
        .setContentText("Lo que suene en tus otros dispositivos aparecerá aquí")
        .setContentIntent(openApp())
        .setOngoing(true)
        .setShowWhen(false)
        .setCategory(Notification.CATEGORY_SERVICE)
        .build()

    /** Another device plays: its music, with its buttons, as a media notification (also on the lock screen). */
    private fun musicNotification(s: Shown): Notification {
        val ms = session ?: MediaSession(this, "KalenaConnect").also { created ->
            created.setCallback(object : MediaSession.Callback() {
                // «Play» and «pause» (a headset's) only when they change something.
                override fun onPlay() { remote { p -> if (!p.state.value.isPlaying) p.togglePlayPause() } }
                override fun onPause() { remote { p -> if (p.state.value.isPlaying) p.togglePlayPause() } }
                override fun onSkipToNext() { remote { it.next() } }
                override fun onSkipToPrevious() { remote { it.previous() } }
                override fun onSeekTo(pos: Long) { remote { it.seekTo(pos) } }
            })
            created.setSessionActivity(openApp())
            session = created
        }
        ms.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, s.title.orEmpty())
                .putString(MediaMetadata.METADATA_KEY_ARTIST, s.artist.orEmpty())
                .putLong(MediaMetadata.METADATA_KEY_DURATION, s.durationMs)
                .apply { art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                .build(),
        )
        ms.setPlaybackState(playbackState(s.playing))
        ms.isActive = true
        val playPause = if (s.playing) {
            Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_widget_pause), "Pausa", action(ACTION_PLAY_PAUSE, 2)).build()
        } else {
            Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_widget_play), "Reproducir", action(ACTION_PLAY_PAUSE, 2)).build()
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(s.title)
            .setContentText(listOfNotNull(s.artist, s.device?.let { "Sonando en «$it»" }).joinToString(" · "))
            .setSubText(s.device?.let { "En $it" })
            .apply { art?.let { setLargeIcon(it) } }
            .setContentIntent(openApp())
            .setOngoing(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_widget_previous), "Anterior", action(ACTION_PREVIOUS, 1)).build())
            .addAction(playPause)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_widget_next), "Siguiente", action(ACTION_NEXT, 3)).build())
            .setStyle(Notification.MediaStyle().setMediaSession(ms.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun playbackState(playing: Boolean): PlaybackState = PlaybackState.Builder()
        .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO)
        .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, (application as KalenaApp).container.player.position.value, if (playing) 1f else 0f)
        .build()

    /** The cover (from Kalena's own artwork provider, as the player's notification) as a picture. */
    private suspend fun loadArt(uri: android.net.Uri): Bitmap? = runCatching {
        val loader = coil3.SingletonImageLoader.get(this)
        val request = coil3.request.ImageRequest.Builder(this).data(uri).size(512).allowHardware(false).build()
        (loader.execute(request) as? coil3.request.SuccessResult)?.image?.toBitmap()
    }.getOrNull()

    companion object {
        private const val CHANNEL_ID = "kalena_connect"
        /**
         * The quiet line while nothing plays elsewhere (Jorge, 23-nov: «sin notificación, como en
         * Spotify»): the lowest importance — no icon up in the bar, no sound, folded at the very
         * bottom of the list; Android lets turn it off too, and Kalena Connect keeps working.
         */
        const val IDLE_CHANNEL_ID = "kalena_connect_idle"
        private const val NOTIFICATION_ID = 4711
        private const val ACTION_PLAY_PAUSE = "com.rubengb.kalena.connect.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.rubengb.kalena.connect.NEXT"
        private const val ACTION_PREVIOUS = "com.rubengb.kalena.connect.PREVIOUS"

        private fun channel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(IDLE_CHANNEL_ID) == null) manager.createNotificationChannel(
                NotificationChannel(IDLE_CHANNEL_ID, "Kalena Connect en espera", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Kalena Connect atento con Kalena cerrada (se puede desactivar: sigue funcionando)"
                    setShowBadge(false)
                },
            )
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Kalena Connect", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Lo que suena en tus otros dispositivos, con Kalena cerrada"
                    setShowBadge(false)
                },
            )
        }

        /** Starts it (only from where Android lets: Kalena on screen, or the phone just started). */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ConnectPresenceService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ConnectPresenceService::class.java))
        }
    }
}

/** The phone or tablet just started (or Kalena was updated): Kalena Connect goes on with Kalena closed, if it is on. */
class ConnectBootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val container = (context.applicationContext as? KalenaApp)?.container ?: return
        // The saved setting (not the default while it is still being read).
        val done = goAsync()
        container.appScope.launch {
            try {
                if (container.settings.load().connectInBackground) ConnectPresenceService.start(context)
            } finally {
                done.finish()
            }
        }
    }
}
