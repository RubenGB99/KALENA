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
 * Kalena's home-screen widget (Jorge's note of 16-oct, point 14, after Spotify's in One UI): a
 * rounded card of the cover's main colour (darkened just enough for white text) with Kalena's logo
 * at the top right. One widget that shows more as it grows: the cover, title and artist with
 * play/pause; tall, two playlists under them; wide, the controls beside them and a row of
 * playlists; bigger, five playlists, and the biggest two rows of them with their names. The same
 * in both styles, with no animations (widgets cannot have them) and no time bar (it would wake the
 * phone every second): it changes only when something does.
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
        val playlists = WidgetStore.playlists(context)
        val colour = Color(song?.colour ?: DEFAULT_COLOUR)
        val cover = WidgetStore.bitmap(WidgetStore.coverFile(context))
        val wide = size.width >= WIDE_SHORT.width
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
        // Style Material (3.0.0): its own look (prototype of 2-nov); Galaxy's stays as it is.
        val material = (context.applicationContext as? com.rubengb.kalena.KalenaApp)?.container?.settings?.current?.playerStyle ==
            com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE
        if (material) {
            MaterialWidget.Content(openPlayer, openTarget, openApp)
            return
        }
        Box(
            GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(colour).padding(14.dp),
        ) {
            Column(GlanceModifier.fillMaxSize()) {
                if (wide) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        CoverImage(cover, if (size.height >= WIDE_MEDIUM.height) 84 else 72, openPlayer)
                        Spacer(GlanceModifier.width(12.dp))
                        Column(GlanceModifier.defaultWeight()) {
                            Texts(song, openPlayer)
                            Spacer(GlanceModifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (size.height >= WIDE_MEDIUM.height) {
                                    ControlButton(R.drawable.ic_widget_previous, "Anterior", CMD_PREVIOUS)
                                    Spacer(GlanceModifier.width(6.dp))
                                }
                                PlayButton(song?.playing == true)
                                Spacer(GlanceModifier.width(6.dp))
                                ControlButton(R.drawable.ic_widget_next, "Siguiente", CMD_NEXT)
                            }
                        }
                    }
                    val count = when {
                        size.height >= LARGE.height -> 10
                        size.height >= WIDE_MEDIUM.height -> 5
                        else -> 4
                    }
                    if (playlists.isNotEmpty()) {
                        Spacer(GlanceModifier.height(10.dp))
                        PlaylistRows(playlists.take(count), perRow = if (count == 4) 4 else 5, names = size.height >= LARGE.height)
                    }
                } else {
                    // As Spotify's (Rubén, 19-oct and 20-oct): the cover of what plays top left, at
                    // the share of the width Spotify's has; Kalena's white logo top right; the name
                    // and what it is right under the cover; play alone at the bottom right.
                    val coverDp = (size.width.value * 0.43f).toInt().coerceIn(56, 110)
                    val badgeDp = 36
                    Row(GlanceModifier.fillMaxWidth()) {
                        CoverImage(WidgetStore.bitmap(WidgetStore.contextCoverFile(context)).takeIf { song?.contextKind != null } ?: cover, coverDp, openTarget)
                        Spacer(GlanceModifier.defaultWeight())
                        LogoBadge(badgeDp, openApp)
                    }
                    val tall = size.height >= TALL.height
                    Spacer(GlanceModifier.height(10.dp))
                    Column(GlanceModifier.fillMaxWidth().clickable(openTarget)) {
                        Text(
                            song?.contextName ?: song?.title ?: "Kalena",
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(Color.White), fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        )
                        Text(
                            when (song?.contextKind) {
                                WidgetUpdater.KIND_PLAYLIST -> "Playlist"
                                WidgetUpdater.KIND_ALBUM -> "Álbum"
                                else -> song?.artist ?: "Toca para empezar"
                            },
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.75f)), fontSize = 13.sp),
                        )
                    }
                    Spacer(if (tall) GlanceModifier.height(8.dp) else GlanceModifier.defaultWeight())
                    Row(GlanceModifier.fillMaxWidth()) {
                        Spacer(GlanceModifier.defaultWeight())
                        PlayButton(song?.playing == true, 44)
                    }
                    if (tall && playlists.isNotEmpty()) {
                        Spacer(GlanceModifier.height(12.dp))
                        PlaylistRows(playlists.take(2), perRow = 2, names = false)
                    }
                }
            }
            // Wide: Kalena's logo, top right, opens Kalena as usual (the square one has it in its row).
            if (wide) Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) { LogoBadge(36, openApp) }
        }
    }

    /** Kalena's white logo, as before but bigger (the size of Spotify's badge, Rubén, 19-oct). */
    @Composable
    private fun LogoBadge(dp: Int, open: androidx.glance.action.Action) {
        Image(
            ImageProvider(R.drawable.kalena_logo_white),
            contentDescription = "Abrir Kalena",
            modifier = GlanceModifier.size(dp.dp).clickable(open),
        )
    }

    @Composable
    private fun CoverImage(cover: android.graphics.Bitmap?, sizeDp: Int, open: androidx.glance.action.Action) {
        val provider = cover?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.kalena_logo_white)
        Image(
            provider,
            contentDescription = "Abrir el reproductor",
            contentScale = ContentScale.Crop,
            modifier = GlanceModifier.size(sizeDp.dp).cornerRadius(12.dp).clickable(open),
        )
    }

    @Composable
    private fun Texts(song: WidgetStore.Song?, open: androidx.glance.action.Action) {
        Column(GlanceModifier.clickable(open)) {
            Text(
                song?.title ?: "Kalena",
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                song?.artist ?: "Toca para empezar",
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.75f)), fontSize = 12.sp),
            )
        }
    }

    @Composable
    private fun PlayButton(playing: Boolean, dp: Int = 40) {
        Box(
            GlanceModifier.size(dp.dp).cornerRadius((dp / 2).dp).background(Color.White)
                .clickable(actionRunCallback<ControlAction>(actionParametersOf(CMD to CMD_TOGGLE))),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                ImageProvider(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play),
                contentDescription = if (playing) "Pausar" else "Reproducir",
                colorFilter = ColorFilter.tint(ColorProvider(Color.Black)),
                modifier = GlanceModifier.size((dp * 0.55f).toInt().dp),
            )
        }
    }

    @Composable
    private fun ControlButton(icon: Int, label: String, command: String) {
        Box(
            GlanceModifier.size(36.dp).cornerRadius(18.dp).background(Color.White.copy(alpha = 0.16f))
                .clickable(actionRunCallback<ControlAction>(actionParametersOf(CMD to command))),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(icon), contentDescription = label, colorFilter = ColorFilter.tint(ColorProvider(Color.White)), modifier = GlanceModifier.size(20.dp))
        }
    }

    @Composable
    private fun PlaylistRows(list: List<WidgetStore.Playlist>, perRow: Int, names: Boolean) {
        val context = LocalContext.current
        list.chunked(perRow).forEachIndexed { r, row ->
            if (r > 0) Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                row.forEachIndexed { i, p ->
                    if (i > 0) Spacer(GlanceModifier.width(8.dp))
                    Column(
                        GlanceModifier.defaultWeight().clickable(
                            actionRunCallback<PlayPlaylistAction>(actionParametersOf(PLAYLIST_ID to p.id, PLAYLIST_NAME to p.name)),
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val bmp = WidgetStore.bitmap(WidgetStore.playlistCoverFile(context, p.id))
                        Image(
                            bmp?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.kalena_logo_white),
                            contentDescription = "Reproducir ${p.name}",
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.fillMaxWidth().height(if (names) 52.dp else 48.dp).cornerRadius(10.dp),
                        )
                        if (names) Text(p.name, maxLines = 1, style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.85f)), fontSize = 11.sp))
                    }
                }
                // Room kept for the missing ones, so the covers keep their size.
                repeat(perRow - row.size) {
                    Spacer(GlanceModifier.width(8.dp))
                    Spacer(GlanceModifier.defaultWeight())
                }
            }
        }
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
