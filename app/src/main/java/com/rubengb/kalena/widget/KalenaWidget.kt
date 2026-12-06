package com.rubengb.kalena.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.MainActivity
import com.rubengb.kalena.R
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext

/**
 * Kalena's home-screen widget (Jorge's note of 16-oct, point 14; 3.6.35, Jorge, 6-dic): the song,
 * its buttons and, as it grows, «A continuación» and the playlists, filling its space; how it is
 * laid out, [WidgetLayout]; how it looks, the style in use (Galaxy, Material or Kalena). No
 * animations (widgets cannot have them) and no time bar (it would wake the phone every second): it
 * changes only when something does.
 */
class KalenaWidget : GlanceAppWidget() {
    // Drawn at its real size (2.34.1): the cover is a share of the widget's own width, as
    // Spotify's, whatever the launcher's grid (with size buckets it came out small).
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            // Drawn again on every change (see [WidgetStore.changes]), also while Glance keeps it alive.
            val change by WidgetStore.changes.collectAsState()
            androidx.compose.runtime.key(change) { GlanceTheme { Content() } }
        }
    }

    @Composable
    private fun Content() {
        val context = LocalContext.current
        val size = LocalSize.current
        val song = WidgetStore.song(context)
        // Each launch with its own address, so Android never mixes them up (same screen, other extras).
        val openPlayer = actionStartActivity(
            Intent(context, MainActivity::class.java).setData(android.net.Uri.parse("kalena://widget/player"))
                .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        // What plays from: its page (the playlist or the album); a lone song, the player.
        val openTarget = when {
            song?.contextKind != null && song.contextId != null -> actionStartActivity(
                Intent(context, MainActivity::class.java)
                    .setData(android.net.Uri.parse("kalena://widget/${song.contextKind}/${song.contextId}"))
                    .putExtra(MainActivity.EXTRA_OPEN_KIND, song.contextKind)
                    .putExtra(MainActivity.EXTRA_OPEN_ID, song.contextId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            else -> openPlayer
        }
        val openApp = actionStartActivity(
            Intent(context, MainActivity::class.java).setData(android.net.Uri.parse("kalena://widget/app")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        // 3.6.35 (Jorge, 6-dic): one layout for all the styles, each with its own look.
        val style = WidgetLayout.style(context)
        WidgetLayout.Body(WidgetLayout.look(context, style), size, openPlayer, openTarget, openApp)
    }

    companion object {
        val TALL = DpSize(110.dp, 240.dp)
        val WIDE_SHORT = DpSize(250.dp, 110.dp)
        val WIDE_MEDIUM = DpSize(250.dp, 180.dp)
        val LARGE = DpSize(250.dp, 290.dp)
        /** While nothing has played yet: dark, with Kalena's logo. */
        const val DEFAULT_COLOUR = 0xFF1C1D21.toInt()
        val CMD = ActionParameters.Key<String>("cmd")
        val PLAYLIST_ID = ActionParameters.Key<String>("playlist")
        val PLAYLIST_NAME = ActionParameters.Key<String>("playlistName")
        const val CMD_TOGGLE = "toggle"
        const val CMD_NEXT = "next"
        const val CMD_PREVIOUS = "previous"
    }
}

class KalenaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KalenaWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        (context.applicationContext as? KalenaApp)?.container?.widgetUpdater?.refreshNow()
    }
}

/** Play/pause, next and previous from the widget, through Kalena's own player. */
class ControlAction : ActionCallback {
    // Glance runs this off the main thread; Kalena's player only takes calls on it.
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { run(context, parameters) }

    private suspend fun run(context: Context, parameters: ActionParameters) {
        val player = (context.applicationContext as KalenaApp).container.player
        if (!player.ensureConnected()) return
        when (parameters[KalenaWidget.CMD]) {
            KalenaWidget.CMD_TOGGLE -> {
                // Kalena closed: what played last (the queue it keeps), from where it was.
                if (player.state.value.current == null) {
                    kotlinx.coroutines.withTimeoutOrNull(4_000) { player.state.first { it.current != null } } ?: return
                    player.togglePlayPause()
                } else player.togglePlayPause()
            }
            KalenaWidget.CMD_NEXT -> player.next()
            KalenaWidget.CMD_PREVIOUS -> player.previous()
        }
    }
}

/** Touching a playlist starts it. */
class PlayPlaylistAction : ActionCallback {
    // On the main thread, as ControlAction.
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { run(context, parameters) }

    private suspend fun run(context: Context, parameters: ActionParameters) {
        val id = parameters[KalenaWidget.PLAYLIST_ID] ?: return
        val container = (context.applicationContext as KalenaApp).container
        if (!container.player.ensureConnected()) return
        val songs = runCatching { container.library.playlistSongs(id).distinctBy { it.id } }.getOrNull().orEmpty()
        if (songs.isEmpty()) return
        container.player.play(songs, 0, PlaybackContext(ContextType.PLAYLIST, id, parameters[KalenaWidget.PLAYLIST_NAME]))
    }
}
