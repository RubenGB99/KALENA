package com.rubengb.kalena.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.player.PlaybackService
import kotlinx.coroutines.launch

/**
 * How the widget's touches reach Kalena (3.6.37). Jorge's Samsung with Android 17 never delivered
 * the widget's callbacks (Glance's broadcast: «Registro del sonido» showed no «Widget: tocado» at
 * all) while opening Kalena from the cover did work. So nothing goes through that way any more:
 * - the buttons are media buttons sent to the player's service, as the music notification's own
 *   (Media3 handles them, and it brings back the last queue if nothing is loaded);
 * - a playlist opens [WidgetPlayActivity], invisible, which starts it and closes.
 */
internal object WidgetTouches {
    const val EXTRA_FROM_WIDGET = "com.rubengb.kalena.widget.FROM_WIDGET"

    /** A media key for the player's service. Play while stopped starts it in the foreground (as Media3's own notification). */
    fun mediaButton(context: Context, keyCode: Int, foreground: Boolean): Action {
        val intent = Intent(context, PlaybackService::class.java)
            .setAction(Intent.ACTION_MEDIA_BUTTON)
            // Each key its own address, so Android never mixes their pending intents.
            .setData(android.net.Uri.parse("kalena://widget/key/$keyCode"))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            .putExtra(EXTRA_FROM_WIDGET, true)
        return actionStartService(intent, isForegroundService = foreground)
    }

    /**
     * In the foreground only when there is something to bring back (something played before):
     * started in the foreground with nothing to play, Android closes Kalena (review).
     */
    fun playPause(context: Context, playing: Boolean) =
        mediaButton(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, foreground = !playing && WidgetStore.song(context) != null)
    fun next(context: Context) = mediaButton(context, KeyEvent.KEYCODE_MEDIA_NEXT, foreground = false)
    fun previous(context: Context) = mediaButton(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, foreground = false)

    fun playlist(context: Context, id: String, name: String): Action = actionStartActivity(
        Intent(context, WidgetPlayActivity::class.java)
            .setData(android.net.Uri.parse("kalena://widget/play-playlist/$id"))
            .putExtra(WidgetPlayActivity.EXTRA_ID, id)
            .putExtra(WidgetPlayActivity.EXTRA_NAME, name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
    )
}

/**
 * Starts a playlist from the widget without opening Kalena: no window of its own (transparent), it
 * stays only until the playlist is playing (Kalena is "in use" meanwhile, so Android lets the player
 * start), twelve seconds at most.
 */
class WidgetPlayActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Made again (the screen turned): the first one already started it.
        if (savedInstanceState != null) return finishQuietly()
        val id = intent.getStringExtra(EXTRA_ID)
        val name = intent.getStringExtra(EXTRA_NAME)
        val app = applicationContext as? KalenaApp
        if (id == null || app == null) return finishQuietly()
        widgetLog(this, "Widget: tocada la playlist «$name»")
        val container = app.container
        container.appScope.launch {
            try {
                val songs = runCatching { container.library.playlistSongs(id).distinctBy { it.id } }
                    .onFailure { widgetLog(app, "Widget: no se pudieron leer sus canciones — ${it.message}") }
                    .getOrNull().orEmpty()
                if (songs.isEmpty()) {
                    widgetLog(app, "Widget: la playlist no tiene canciones (o no se pudieron leer)")
                    return@launch
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (!container.player.ensureConnected()) return@withContext widgetLog(app, "Widget: no se pudo conectar con el reproductor")
                    container.player.play(songs, 0, PlaybackContext(ContextType.PLAYLIST, id, name))
                    widgetLog(app, "Widget: a reproducir ${songs.size} canciones")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                widgetLog(app, "Widget: fallo — ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                runOnUiThread { finishQuietly() }
            }
        }
        // Never stays: twelve seconds at most (reading the playlist and connecting can take a while,
        // and it must stay until the music starts).
        window.decorView.postDelayed({ finishQuietly() }, 12_000)
    }

    private fun finishQuietly() {
        if (isFinishing) return
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_ID = "playlist"
        const val EXTRA_NAME = "name"
    }
}
