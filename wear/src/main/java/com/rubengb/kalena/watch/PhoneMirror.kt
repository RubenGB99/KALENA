package com.rubengb.kalena.watch

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearControl
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * What plays on the phone, as a music session of Kalena's own on the watch (Jorge, 4-nov): the
 * watch face then shows Kalena as it shows Symfonium, by the app's own icon and with no grey
 * ring (the ring is the plate the face puts behind an «ongoing activity» icon, whatever icon it
 * is: Kalena's five tries all had it). Like Symfonium's watch app it is a media session with its
 * media notification; here the music is the phone's, so the session's player only reflects the
 * phone's state and sends play / pause, next and previous to the phone.
 *
 * Only while the phone plays and the watch's own speaker does not (then the speaker's session is
 * the one). A test for now: chosen as «Sesión de música» among the face icon's ways.
 * Called from anywhere (the phone's messages arrive on a background thread); the session lives
 * on the main thread.
 */
@OptIn(UnstableApi::class)
object PhoneMirror {
    private const val CHANNEL = "kalena_sonando_movil"
    private const val ID = 1208

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaSession? = null
    private var player: MirrorPlayer? = null
    private var shownKey: String? = null
    private var art: ByteArray? = null
    private var artKey: String? = null

    private val main = android.os.Handler(Looper.getMainLooper())

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    /** Shows or updates the session for [state] (the phone's, in full). */
    fun update(context: Context, state: WearState) = onMain { show(context, state) }

    private fun show(context: Context, state: WearState) {
        if (state.songId == null || !state.isPlaying || WatchSpeaker.active) {
            release(context)
            return
        }
        val app = context.applicationContext
        val p = player ?: MirrorPlayer { action ->
            scope.launch {
                // The phone's answer says what plays now (3.6.10): shown at once, as from Kalena's screen.
                runCatching { PhoneLink(app).control(WearControl(action)) }.getOrNull()?.state?.let { now ->
                    LiveState.publish(now)
                    NowPlayingIcon.sync(app, now.isPlaying && now.songId != null, now.title, now.artist)
                    NowPlayingIcon.state(app, now)
                }
            }
        }.also { player = it }
        if (session == null) {
            session = MediaSession.Builder(app, p)
                .setId("kalena-movil")
                .setSessionActivity(openKalena(app))
                .build()
        }
        p.show(state, art.takeIf { artKey == state.artKey })
        notify(app, state)
        // The cover: asked to the phone once per cover.
        val key = state.artKey
        if (key != null && key != artKey) {
            artKey = key
            art = null
            scope.launch {
                val bytes = runCatching { PhoneLink(app).art(key) }.getOrNull()?.takeIf { it.isNotEmpty() }
                if (artKey == key && bytes != null) {
                    art = bytes
                    player?.show(state, bytes)
                    notify(app, state)
                }
            }
        }
    }

    /** Only what the phone said with «music started» (title and artist): enough to show the session. */
    fun update(context: Context, title: String?, artist: String?) = onMain {
        val current = player?.mirrored
        show(context, (current ?: WearState()).copy(songId = current?.songId ?: "phone", title = title, artist = artist, isPlaying = true))
    }

    fun hide(context: Context) = onMain { release(context) }

    private fun release(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
        session?.release()
        session = null
        player?.release()
        player = null
        shownKey = null
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, state: WearState) {
        val s = session ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val key = "${state.songId}|${state.title}|${state.artist}|${art?.size}"
        if (key == shownKey) return
        shownKey = key
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Música del móvil", NotificationManager.IMPORTANCE_LOW))
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(state.title ?: "Kalena")
            .setContentText(state.artist)
            .setLargeIcon(art?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() })
            // Media style (Jorge, 10-nov): without it the watch took it for a plain notice, as a
            // WhatsApp, with no icon on the face. With it the watch makes its own entry for the
            // music, which already opens Kalena; an ongoing activity of ours on top showed a
            // second one (11-nov: «salen dos iconos»), so there is none.
            .setStyle(MediaStyleNotificationHelper.MediaStyle(s))
            .setColor(ContextCompat.getColor(context, R.color.kalena_icon_background))
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openKalena(context))
        try {
            NotificationManagerCompat.from(context).notify(ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private fun openKalena(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        1,
        Intent(context, WatchActivity::class.java)
            .putExtra(NowPlayingIcon.EXTRA_TO_TOP, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/**
 * The phone's player as the watch's session sees it: one song (what plays on the phone), playing
 * or not; play / pause, next and previous go to the phone, which then sends its new state.
 */
@OptIn(UnstableApi::class)
private class MirrorPlayer(private val send: (String) -> Unit) : SimpleBasePlayer(Looper.getMainLooper()) {
    var mirrored: WearState? = null
        private set
    private var art: ByteArray? = null

    fun show(state: WearState, art: ByteArray?) {
        this.mirrored = state
        if (art != null) this.art = art
        invalidateState()
    }

    override fun getState(): State {
        val commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
            Player.COMMAND_GET_METADATA,
            Player.COMMAND_GET_TIMELINE,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_PREVIOUS,
        ).build()
        val s = mirrored ?: return State.Builder().setAvailableCommands(commands).setPlaybackState(Player.STATE_IDLE).build()
        val metadata = MediaMetadata.Builder()
            .setTitle(s.title)
            .setArtist(s.artist)
            .apply { art?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
            .build()
        val item = MediaItemData.Builder(s.songId ?: "phone")
            .setMediaMetadata(metadata)
            .apply { if (s.durationMs > 0) setDurationUs(s.durationMs * 1000) }
            .build()
        return State.Builder()
            .setAvailableCommands(commands)
            .setPlaylist(listOf(item))
            .setCurrentMediaItemIndex(0)
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(s.isPlaying, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            .setContentPositionMs(s.positionMs.coerceAtLeast(0))
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        send(WearAction.TOGGLE)
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> send(WearAction.NEXT)
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> send(WearAction.PREVIOUS)
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()
}
