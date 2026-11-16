package com.rubengb.kalena.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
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
import com.rubengb.kalena.R
import com.rubengb.kalena.ui.material.CoverScheme

/**
 * The home-screen widget in style Material (prototype of 2-nov, «fondo de color», Rubén): the
 * cover's Material scheme — its primary container behind, the text in its colour, play in primary
 * shaped by its state (a pill paused, a rounded square playing, as the player's), previous and
 * next tonal —, Android's 28 corners and the K in primary. The same sizes, contents and touches as
 * Galaxy's; only how it looks changes. Widgets cannot move, so no animations.
 */
internal object MaterialWidget {
    /** The scheme's colours the widget uses, from the cover saved for it (null: nothing played yet). */
    data class Colours(val bg: Color, val text: Color, val soft: Color, val primary: Color, val onPrimary: Color, val tonal: Color)

    fun colours(context: Context): Colours {
        val cover = WidgetStore.bitmap(WidgetStore.coverFile(context))
        val seed = cover?.let { runCatching { CoverScheme.seedOf(it) }.getOrNull() }
        val s = CoverScheme.dynamicScheme(seed, vivid = false)
        val on = Color(s.onPrimaryContainer)
        return Colours(Color(s.primaryContainer), on, on.copy(alpha = 0.75f), Color(s.primary), Color(s.onPrimary), on.copy(alpha = 0.14f))
    }

    @Composable
    fun Content(openPlayer: Action, openTarget: Action, openApp: Action) {
        val context = LocalContext.current
        val size = LocalSize.current
        val song = WidgetStore.song(context)
        val playlists = WidgetStore.playlists(context)
        val c = colours(context)
        val cover = WidgetStore.bitmap(WidgetStore.coverFile(context))
        val wide = size.width >= KalenaWidget.WIDE_SHORT.width
        val pad = 16
        Box(GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(c.bg).padding(pad.dp)) {
            if (wide) {
                val medium = size.height >= KalenaWidget.WIDE_MEDIUM.height
                val big = size.height >= KalenaWidget.LARGE.height
                val coverDp = if (big) 120 else if (medium) 96 else 80
                Column(GlanceModifier.fillMaxSize()) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Cover(cover, coverDp, 18, openPlayer)
                        Spacer(GlanceModifier.width(14.dp))
                        Column(GlanceModifier.defaultWeight().clickable(openPlayer)) {
                            if (medium && song?.contextName != null) Text(song.contextName.uppercase(), maxLines = 1, style = TextStyle(color = ColorProvider(c.primary), fontSize = 11.sp, fontWeight = FontWeight.Medium))
                            Text(song?.title ?: "Kalena", maxLines = 1, style = TextStyle(color = ColorProvider(c.text), fontSize = 16.sp, fontWeight = FontWeight.Bold))
                            Text(song?.artist ?: "Toca para empezar", maxLines = 1, style = TextStyle(color = ColorProvider(c.soft), fontSize = 13.sp))
                            Spacer(GlanceModifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (medium) { Tonal(R.drawable.ic_widget_previous, "Anterior", KalenaWidget.CMD_PREVIOUS, 44, c); Spacer(GlanceModifier.width(8.dp)) }
                                Play(song?.playing == true, if (medium) 72 else 60, if (medium) 44 else 40, c)
                                Spacer(GlanceModifier.width(8.dp))
                                Tonal(R.drawable.ic_widget_next, "Siguiente", KalenaWidget.CMD_NEXT, if (medium) 44 else 40, c)
                            }
                        }
                    }
                    if (playlists.isNotEmpty()) {
                        Spacer(GlanceModifier.defaultWeight())
                        val cols = if (big) 4 else 5
                        val rows = if (big) 2 else if (medium) 2 else 1
                        Playlists(playlists.take(cols * rows), cols, names = big, c)
                    }
                }
                Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) { Logo(30, c, openApp) }
            } else {
                // Small and tall: the cover (of what it plays from) and the K above, the name and play
                // together at the bottom; tall, a grid of playlists under them.
                val tall = size.height >= KalenaWidget.TALL.height
                val coverDp = (size.width.value * if (tall) 0.5f else 0.48f).toInt().coerceIn(56, 110)
                val ctxShown = song?.contextKind != null
                val ctxCover = WidgetStore.bitmap(WidgetStore.contextCoverFile(context)).takeIf { ctxShown } ?: cover
                Column(GlanceModifier.fillMaxSize()) {
                    Row(GlanceModifier.fillMaxWidth()) {
                        Cover(ctxCover, coverDp, 18, openTarget)
                        Spacer(GlanceModifier.defaultWeight())
                        Logo(30, c, openApp)
                    }
                    if (tall) Spacer(GlanceModifier.height(12.dp)) else Spacer(GlanceModifier.defaultWeight())
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(GlanceModifier.defaultWeight().clickable(openTarget)) {
                            Text(if (ctxShown) song!!.contextName ?: song.title else song?.title ?: "Kalena", maxLines = 1, style = TextStyle(color = ColorProvider(c.text), fontSize = 15.sp, fontWeight = FontWeight.Bold))
                            Text(song?.title?.takeIf { ctxShown } ?: song?.artist ?: "Toca para empezar", maxLines = 1, style = TextStyle(color = ColorProvider(c.soft), fontSize = 12.sp))
                        }
                        Spacer(GlanceModifier.width(8.dp))
                        Play(song?.playing == true, 52, 40, c)
                    }
                    if (tall && playlists.isNotEmpty()) {
                        Spacer(GlanceModifier.defaultWeight())
                        Playlists(playlists.take(4), 2, names = true, c)
                    }
                }
            }
        }
    }

    @Composable
    private fun Cover(bitmap: android.graphics.Bitmap?, dp: Int, corner: Int, open: Action) {
        Image(
            bitmap?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.kalena_logo_white),
            contentDescription = "Abrir el reproductor",
            contentScale = ContentScale.Crop,
            modifier = GlanceModifier.size(dp.dp).cornerRadius(corner.dp).clickable(open),
        )
    }

    @Composable
    private fun Logo(dp: Int, c: Colours, open: Action) {
        Image(
            ImageProvider(R.drawable.kalena_logo_white),
            contentDescription = "Abrir Kalena",
            colorFilter = ColorFilter.tint(ColorProvider(c.primary)),
            modifier = GlanceModifier.size(dp.dp).clickable(open),
        )
    }

    /** Play / pause: a pill while paused, a rounded square while playing (as the player's button). */
    @Composable
    private fun Play(playing: Boolean, w: Int, h: Int, c: Colours) {
        Box(
            GlanceModifier.width(w.dp).height(h.dp).cornerRadius(if (playing) 16.dp else (h / 2).dp).background(c.primary)
                .clickable(actionRunCallback<ControlAction>(actionParametersOf(KalenaWidget.CMD to KalenaWidget.CMD_TOGGLE))),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                ImageProvider(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play),
                contentDescription = if (playing) "Pausar" else "Reproducir",
                colorFilter = ColorFilter.tint(ColorProvider(c.onPrimary)),
                modifier = GlanceModifier.size((h * 0.55f).toInt().dp),
            )
        }
    }

    @Composable
    private fun Tonal(icon: Int, label: String, command: String, dp: Int, c: Colours) {
        Box(
            GlanceModifier.size(dp.dp).cornerRadius(16.dp).background(c.tonal)
                .clickable(actionRunCallback<ControlAction>(actionParametersOf(KalenaWidget.CMD to command))),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(icon), contentDescription = label, colorFilter = ColorFilter.tint(ColorProvider(c.text)), modifier = GlanceModifier.size((dp * 0.5f).toInt().dp))
        }
    }

    @Composable
    private fun Playlists(list: List<WidgetStore.Playlist>, perRow: Int, names: Boolean, c: Colours) {
        val context = LocalContext.current
        list.chunked(perRow).forEachIndexed { r, row ->
            if (r > 0) Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                row.forEachIndexed { i, p ->
                    if (i > 0) Spacer(GlanceModifier.width(8.dp))
                    Column(
                        GlanceModifier.defaultWeight().clickable(actionRunCallback<PlayPlaylistAction>(actionParametersOf(KalenaWidget.PLAYLIST_ID to p.id, KalenaWidget.PLAYLIST_NAME to p.name))),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val bmp = WidgetStore.bitmap(WidgetStore.playlistCoverFile(context, p.id))
                        Image(
                            bmp?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.kalena_logo_white),
                            contentDescription = "Reproducir ${p.name}",
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.fillMaxWidth().height(if (names) 60.dp else 52.dp).cornerRadius(14.dp),
                        )
                        if (names) Text(p.name, maxLines = 1, style = TextStyle(color = ColorProvider(c.soft), fontSize = 11.sp))
                    }
                }
                repeat(perRow - row.size) {
                    Spacer(GlanceModifier.width(8.dp))
                    Spacer(GlanceModifier.defaultWeight())
                }
            }
        }
    }

}
