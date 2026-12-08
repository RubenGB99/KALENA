package com.rubengb.kalena.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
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

/**
 * The widget's layout (3.6.35, Jorge, 6-dic: «que llene el espacio», «siempre con botones», «letras
 * y botones más grandes», «A continuación» in the big one, and the look of the style in use). One
 * layout for both styles — what it shows, its touches and its sizes are the same — and a [WidgetLook]
 * per style for how it looks: Galaxy (Galaxia's black with the cover's glows, see-through buttons)
 * and Material (the cover's Material scheme).
 *
 * Everything is measured from the widget's real size ([size], exact): the cover, the letters and the
 * buttons grow with it, play is always there, and what is left below is filled — «A continuación»
 * (the next songs) when it is big, then the playlists in squares as big as the width allows.
 */
internal enum class WidgetStyle { GALAXY, MATERIAL }

/** How one style draws the same pieces. */
internal class WidgetLook(
    val corner: Int,
    val padding: Int,
    val text: Color,
    val soft: Color,
    /** The play button: its colour and its icon's. */
    val play: Color,
    val onPlay: Color,
    /** Previous and next; the rows of «A continuación». */
    val tonal: Color,
    val onTonal: Color,
    val rows: Color,
    val accent: Color,
    val logoTint: Color?,
    /** Material: play is a pill paused and a rounded square playing (as the player's). */
    val shapedPlay: Boolean,
    val tileCorner: Int,
    /** Material: the name of what it plays from in capitals (as it had). */
    val contextUpper: Boolean,
    /** Behind everything: a picture (Galaxy's glows) or a colour. */
    val backgroundImage: Bitmap?,
    val background: Color,
    /** Galaxy: a hairline round the edge, as Galaxy's glass bars (null: none). */
    val edge: Color? = null,
)

internal object WidgetLayout {
    @Composable
    fun Body(look: WidgetLook, size: DpSize, openPlayer: Action, openTarget: Action, openApp: Action) {
        val context = LocalContext.current
        val song = WidgetStore.song(context)
        val playlists = WidgetStore.playlists(context)
        val cover = WidgetStore.bitmap(WidgetStore.coverFile(context))
        // The hairline: a ring of [WidgetLook.edge] one dp wide, the widget inside it.
        val inset = if (look.edge != null) 1 else 0
        val inner = (look.corner - inset).coerceAtLeast(1)
        val ring = GlanceModifier.fillMaxSize().cornerRadius(look.corner.dp).let { m -> look.edge?.let { m.background(it).padding(inset.dp) } ?: m }
        Box(ring) {
        val shell = GlanceModifier.fillMaxSize().cornerRadius(inner.dp)
        Box(if (look.backgroundImage == null) shell.background(look.background) else shell) {
            look.backgroundImage?.let {
                Image(ImageProvider(it), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = GlanceModifier.fillMaxSize().cornerRadius(inner.dp))
            }
            Box(GlanceModifier.fillMaxSize().padding(look.padding.dp)) {
                val w = size.width.value - look.padding * 2 - inset * 2
                val h = size.height.value - look.padding * 2 - inset * 2
                if (size.width >= WIDE) Wide(look, w, h, song, playlists, cover, openPlayer, openApp)
                // Narrow shows the song (3.6.41), so touching it opens the player (review), not the playlist.
                else Narrow(look, w, h, song, playlists, cover, openPlayer, openApp)
            }
        }
        }
    }

    /** How tall a line of [sp] letters is, in dp, with the phone's text size (independent review). */
    private fun line(sp: Float, scale: Float) = sp * 1.36f * scale

    /** The three buttons' width, in buttons (as [Controls] draws them). */
    private fun controlsWidth(look: WidgetLook) = if (look.shapedPlay) 1.2f * (2 * SIDE_W + PLAY_W + 2 * PILL_GAP) else 1.2f + 2.4f / GALAXY_PLAY * 1.2f

    /**
     * Wide, as Spotify's (Jorge's comparison, 6-dic): the playlists at the bottom across the whole
     * width, «A continuación» above them when there is a queue and room, and the rest of the height
     * for the song — the cover as big as it fits, the letters and buttons with it, centred — so no
     * empty band is left. One launcher row: everything in a single line.
     */
    @Composable
    private fun Wide(look: WidgetLook, w: Float, h: Float, song: WidgetStore.Song?, playlists: List<WidgetStore.Playlist>, cover: Bitmap?, openPlayer: Action, openApp: Action) {
        val fs = LocalContext.current.resources.configuration.fontScale
        if (h < 100f) return OneRow(look, w, h, song, cover, openPlayer, openApp)
        // The playlists: as many to a row as there are (up to what the width takes), squares.
        val n = playlists.size
        val perRow = minOf(n, (w / 80f).toInt().coerceIn(4, 6)).coerceAtLeast(1)
        val names = true
        val nameH = line(12f, fs)
        // At most 40 % of the height for them (the song keeps the rest).
        val bandMax = h * 0.42f
        var tile = (w - perRow * TILE_GAP) / perRow
        if (tile + nameH > bandMax) tile = bandMax - nameH
        val showNames = names && tile >= 56f
        val tileH = tile + if (showNames) nameH else 0f
        val wantedRows = if (n == 0) 0 else (n + perRow - 1) / perRow
        val headerMin = 96f
        var rows = 0
        if (tile >= 40f) {
            rows = minOf(wantedRows, ((bandMax + TILE_GAP) / (tileH + TILE_GAP)).toInt().coerceAtLeast(0), 5)
            if (rows == 0 && h - headerMin - GAP >= tileH) rows = 1
        }
        val bandH = if (rows > 0) rows * tileH + (rows - 1) * TILE_GAP + GAP else 0f
        // «A continuación»: what fits between the song (at least [headerMin]) and the playlists.
        val next = song?.upNext.orEmpty()
        val nextHeader = line(13f, fs) + 6f
        val nextRows = if (next.isEmpty() || h < NEXT_MIN_HEIGHT) 0
            else ((h - headerMin - bandH - GAP - nextHeader) / (NEXT_ROW + 4f)).toInt().coerceIn(0, minOf(MAX_NEXT, next.size))
        val nextH = if (nextRows > 0) nextHeader + nextRows * (NEXT_ROW + 4f) + GAP else 0f
        val headerH = (h - bandH - nextH).coerceAtLeast(56f)
        // The song in what is left: the cover as big as it fits.
        val coverDp = minOf(headerH, w * 0.45f).coerceIn(56f, 190f)
        val titleSp = (coverDp / 6.5f).coerceIn(15f, 24f)
        val ctxSp = if (look.contextUpper) 11f else titleSp * 0.6f
        val showCtx = song?.contextName != null && headerH >= 110f
        val textsDp = (if (showCtx) line(ctxSp, fs) else 0f) + line(titleSp, fs) + line(titleSp * 0.78f, fs)
        val rightW = w - coverDp - 14f
        val button = minOf((coverDp * 0.34f).coerceIn(34f, 58f), rightW / controlsWidth(look), (headerH - textsDp - 6f) / 1.42f).coerceAtLeast(minOf(26f, rightW / controlsWidth(look)))
        Column(GlanceModifier.fillMaxSize()) {
            Box(GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.CenterStart) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CoverImage(cover, coverDp, look, openPlayer)
                    Spacer(GlanceModifier.width(14.dp))
                    Column(GlanceModifier.defaultWeight()) {
                        // (Room on the right for the logo, top right.)
                        Column(GlanceModifier.fillMaxWidth().padding(end = 34.dp).clickable(openPlayer)) {
                            if (showCtx) {
                                val name = song!!.contextName!!
                                Text(if (look.contextUpper) name.uppercase() else name, maxLines = 1, style = TextStyle(color = ColorProvider(look.accent), fontSize = ctxSp.sp, fontWeight = FontWeight.Medium))
                            }
                            Text(song?.title ?: "Kalena", maxLines = 1, style = TextStyle(color = ColorProvider(look.text), fontSize = titleSp.sp, fontWeight = FontWeight.Bold))
                            Text(song?.artist ?: "Toca para empezar", maxLines = 1, style = TextStyle(color = ColorProvider(look.soft), fontSize = (titleSp * 0.78f).sp))
                        }
                        Spacer(GlanceModifier.height((button * 0.22f).dp))
                        Controls(look, song?.playing == true, button)
                    }
                }
            }
            if (nextRows > 0) {
                UpNext(look, next.take(nextRows), artist = w >= 220)
                Spacer(GlanceModifier.height(GAP.dp))
            }
            if (rows > 0) {
                Playlists(look, playlists.take(rows * perRow), perRow, tile, showNames)
            }
        }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) { Logo(look, 30, openApp) }
    }

    /** One launcher row, as Spotify's: cover, the song, play, next and the logo in a single line. */
    @Composable
    private fun OneRow(look: WidgetLook, w: Float, h: Float, song: WidgetStore.Song?, cover: Bitmap?, openPlayer: Action, openApp: Action) {
        val fs = LocalContext.current.resources.configuration.fontScale
        // (The narrowest wide one, 250 dp: a smaller cover leaves the song room to be read.)
        val coverDp = minOf(h, w * 0.24f).coerceIn(40f, 90f)
        val titleSp = 16f
        val button = minOf(h * 0.62f, 52f)
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(cover, coverDp, look, openPlayer)
            Spacer(GlanceModifier.width(12.dp))
            Column(GlanceModifier.defaultWeight().clickable(openPlayer)) {
                Text(song?.title ?: "Kalena", maxLines = 1, style = TextStyle(color = ColorProvider(look.text), fontSize = titleSp.sp, fontWeight = FontWeight.Bold))
                Text(song?.artist ?: "Toca para empezar", maxLines = 1, style = TextStyle(color = ColorProvider(look.soft), fontSize = (titleSp * 0.8f).sp))
            }
            Spacer(GlanceModifier.width(8.dp))
            PlayButton(look, song?.playing == true, button)
            // Next only with room for the name too (the narrowest wide one keeps play alone).
            if (w >= 300f) {
                Spacer(GlanceModifier.width(6.dp))
                Box(GlanceModifier.size(button.dp).clickable(WidgetTouches.next(LocalContext.current)), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(R.drawable.ic_widget_next), contentDescription = "Siguiente", colorFilter = ColorFilter.tint(ColorProvider(look.text)), modifier = GlanceModifier.size((button * 0.55f).dp))
                }
            }
            Spacer(GlanceModifier.width(6.dp))
            Logo(look, 28, openApp)
        }
    }

    /** Narrow: the cover (of what it plays from) and the logo; the name; the buttons; below, what fits. */
    @Composable
    private fun Narrow(look: WidgetLook, w: Float, h: Float, song: WidgetStore.Song?, playlists: List<WidgetStore.Playlist>, cover: Bitmap?, openTarget: Action, openApp: Action) {
        val context = LocalContext.current
        val fs = context.resources.configuration.fontScale
        // 3.6.41 (Jorge, 7-dic, his phone): the song in big and its artist under it, with its own
        // cover (the playlist's name in big hid the artist).
        val shown = cover
        val titleSp = (w / 9.5f).coerceIn(14f, 19f)
        val name = song?.title ?: "Kalena"
        val sub = song?.artist ?: "Toca para empezar"
        val textsDp = line(titleSp, fs) + line(titleSp * 0.8f, fs)
        // Previous and next from 100 inside (Jorge, 7-dic: at his 2x2 only play was there).
        val withSides = w >= 100
        // Very short (one launcher row, independent review): no room for a cover — the name with the
        // logo, and play under it, all inside.
        if (h < textsDp + 8f + 36f + 30f) {
            val small = 14f
            val play = (h - line(small, fs) - line(small * 0.8f, fs) - 6f).coerceIn(26f, 44f)
            Column(GlanceModifier.fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Column(GlanceModifier.defaultWeight().clickable(openTarget)) {
                        Text(name, maxLines = 1, style = TextStyle(color = ColorProvider(look.text), fontSize = small.sp, fontWeight = FontWeight.Bold))
                        Text(sub, maxLines = 1, style = TextStyle(color = ColorProvider(look.soft), fontSize = (small * 0.8f).sp))
                    }
                    Logo(look, 22, openApp)
                }
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.fillMaxWidth()) {
                    Spacer(GlanceModifier.defaultWeight())
                    // The three, play shrunk to fit them (review: at 170×125 only play was there).
                    if (withSides) Controls(look, song?.playing == true, minOf(play / 1.2f, w / controlsWidth(look)).coerceAtLeast(22f))
                    else PlayButton(look, song?.playing == true, play)
                }
            }
            return
        }
        // The cover never pushes the buttons out (Jorge's video, 6-dic): what is left after the
        // name and the buttons (play is the tallest, 1.2 buttons), at most half the width; too
        // short for a cover of 44, the buttons shrink first (squeezed, they came out as flat pills).
        val wanted = (w * 0.24f).coerceIn(38f, 52f)
        val button = minOf(wanted, if (withSides) w / controlsWidth(look) else w, (h - textsDp - 16f - 44f) / 1.2f).coerceAtLeast(if (withSides) 22f else 28f)
        val playH = if (withSides) button * 1.2f else button
        // The cover takes what would be left empty (Jorge, 7-dic: a hole between the names and the
        // buttons), up to the width beside the logo; with room for more below, as before.
        val logo = 22
        // SLACK: on Jorge's phone (8-dic) the column came out about 1 dp taller than the sum (each
        // piece rounded to pixels, the texts' real height), and the last row, the buttons, was
        // squeezed: their tops and bottoms cut flat. A few dp spare, left below the buttons.
        val fitted = h - textsDp - playH - 16f - SLACK
        val base = minOf(w * 0.5f, fitted).coerceIn(30f, 130f)
        val coverDp = if (h - base - 16f - textsDp - playH - SLACK - GAP >= 56f) base
            else minOf(fitted, w - logo - 8f).coerceAtLeast(30f)
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth()) {
                CoverImage(shown, coverDp, look, openTarget)
                Spacer(GlanceModifier.defaultWeight())
                Logo(look, logo, openApp)
            }
            Spacer(GlanceModifier.height(8.dp))
            Column(GlanceModifier.fillMaxWidth().clickable(openTarget)) {
                Text(name, maxLines = 1, style = TextStyle(color = ColorProvider(look.text), fontSize = titleSp.sp, fontWeight = FontWeight.Bold))
                Text(sub, maxLines = 1, style = TextStyle(color = ColorProvider(look.soft), fontSize = (titleSp * 0.8f).sp))
            }
            Spacer(GlanceModifier.height(8.dp))
            // Previous and next too when they fit; play always.
            if (withSides) Controls(look, song?.playing == true, button) else Row(GlanceModifier.fillMaxWidth()) {
                Spacer(GlanceModifier.defaultWeight())
                PlayButton(look, song?.playing == true, button)
            }
            val left = h - coverDp - 8 - textsDp - 8 - playH - SLACK - GAP
            if (left >= 56) {
                Spacer(GlanceModifier.height(GAP.dp))
                Lower(look, w, left, song, playlists, columnsHint = 2)
            }
        }
    }

    /**
     * Below the song, filling [height]: «A continuación» (up to three songs) when there is room for it
     * and some playlist rows, then the playlists in squares.
     */
    @Composable
    private fun Lower(look: WidgetLook, w: Float, height: Float, song: WidgetStore.Song?, playlists: List<WidgetStore.Playlist>, columnsHint: Int) {
        // In columns of their own: a widget's row or column draws ten pieces at most (Glance drops
        // the rest; the playlists went missing in the first shots).
        Column(GlanceModifier.fillMaxWidth()) {
            var left = height
            val next = song?.upNext.orEmpty()
            val cols = columnsHint
            // Every square with half a gap each side (gaps as padding: see [Playlists]).
            val tile = (w - cols * TILE_GAP) / cols
            val fs = LocalContext.current.resources.configuration.fontScale
            var names = tile >= 60
            var tileH = tile + if (names) line(12f, fs) else 0f
            // «A continuación» only with room left for a row of playlists too (when there are any).
            val needForPlaylists = if (playlists.isEmpty()) 0f else tileH + GAP
            val header = line(13f, fs) + 6f
            val nextRows = if (next.isEmpty() || height < NEXT_MIN_HEIGHT) 0 else ((left - needForPlaylists - header) / (NEXT_ROW + 4f)).toInt().coerceIn(0, minOf(MAX_NEXT, next.size))
            if (nextRows > 0) {
                UpNext(look, next.take(nextRows), artist = w >= 220)
                left -= header + nextRows * (NEXT_ROW + 4f) + GAP
                Spacer(GlanceModifier.height(GAP.dp))
            }
            if (playlists.isEmpty()) return@Column
            var rows = ((left + TILE_GAP) / (tileH + TILE_GAP)).toInt()
            // Not room with their names: the squares alone.
            if (rows == 0 && names) {
                names = false
                tileH = tile
                rows = ((left + TILE_GAP) / (tileH + TILE_GAP)).toInt()
            }
            // Still not a row (a wide widget of two rows, measured in the shots): smaller squares,
            // more of them, as tall as what is left.
            var perRow = cols
            var size = tile
            if (rows <= 0 && left >= 44f) {
                perRow = kotlin.math.ceil(w / (left + TILE_GAP)).toInt().coerceIn(cols, 6)
                size = (w - perRow * TILE_GAP) / perRow
                rows = if (size <= left) 1 else 0
            }
            if (rows <= 0) return@Column
            Playlists(look, playlists.take(rows.coerceAtMost(5) * perRow), perRow, size, names)
        }
    }

    @Composable
    private fun UpNext(look: WidgetLook, next: List<WidgetStore.UpNext>, artist: Boolean) {
        Column(GlanceModifier.fillMaxWidth()) {
            Text("A continuación", maxLines = 1, style = TextStyle(color = ColorProvider(look.soft), fontSize = 13.sp, fontWeight = FontWeight.Medium))
            Spacer(GlanceModifier.height(6.dp))
            next.forEachIndexed { i, n ->
                Row(
                    GlanceModifier.fillMaxWidth().padding(top = if (i > 0) 4.dp else 0.dp),
                ) {
                    Row(
                        GlanceModifier.fillMaxWidth().height(NEXT_ROW.dp).cornerRadius(12.dp).background(look.rows).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(n.title, maxLines = 1, style = TextStyle(color = ColorProvider(look.text), fontSize = 14.sp, fontWeight = FontWeight.Medium), modifier = GlanceModifier.defaultWeight())
                        // Narrow: the title alone (with the artist beside it, it was cut to «…»).
                        if (artist) Text(n.artist, maxLines = 1, style = TextStyle(color = ColorProvider(look.soft), fontSize = 12.sp), modifier = GlanceModifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun Playlists(look: WidgetLook, list: List<WidgetStore.Playlist>, perRow: Int, tile: Float, names: Boolean) {
        val context = LocalContext.current
        Column(GlanceModifier.fillMaxWidth()) {
            list.chunked(perRow).forEachIndexed { r, row ->
                // Gaps as padding, not pieces of their own (the ten-piece limit, again).
                Row(GlanceModifier.fillMaxWidth().padding(top = if (r > 0) TILE_GAP.dp else 0.dp)) {
                    row.forEachIndexed { i, p ->
                        Column(
                            GlanceModifier.defaultWeight().padding(horizontal = (TILE_GAP / 2).dp).clickable(
                                WidgetTouches.playlist(context, p.id, p.name),
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val bmp = WidgetStore.bitmap(WidgetStore.playlistCoverFile(context, p.id))
                            // Squares always (with few playlists the cell is wider than the square fits in height).
                            Image(
                                bmp?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.kalena_logo_white),
                                contentDescription = "Reproducir ${p.name}",
                                contentScale = ContentScale.Crop,
                                modifier = GlanceModifier.size(tile.dp).cornerRadius(look.tileCorner.dp),
                            )
                            if (names) Text(p.name, maxLines = 1, style = TextStyle(color = ColorProvider(look.soft), fontSize = 12.sp))
                        }
                    }
                    // Room kept for the missing ones, so the squares keep their size.
                    repeat(perRow - row.size) { Spacer(GlanceModifier.defaultWeight()) }
                }
            }
        }
    }

    @Composable
    private fun Controls(look: WidgetLook, playing: Boolean, button: Float) {
        // Jorge, 7-dic, with a capture of each: the same group as the player's. The row is as tall
        // as play (button × 1.2) in both styles. Material: three pills of one height, 68 / 112 / 68
        // wide for 76 high with 8 between (MaterialTransport). Galaxy: three translucent circles,
        // play 1.36 times the others.
        val h = button * 1.2f
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (look.shapedPlay) {
                Secondary(look, R.drawable.ic_widget_previous, "Anterior", KalenaWidget.CMD_PREVIOUS, h * SIDE_W, h)
                Spacer(GlanceModifier.width((h * PILL_GAP).dp))
                PlayButton(look, playing, h)
                Spacer(GlanceModifier.width((h * PILL_GAP).dp))
                Secondary(look, R.drawable.ic_widget_next, "Siguiente", KalenaWidget.CMD_NEXT, h * SIDE_W, h)
            } else {
                val side = h / GALAXY_PLAY
                Secondary(look, R.drawable.ic_widget_previous, "Anterior", KalenaWidget.CMD_PREVIOUS, side, side)
                Spacer(GlanceModifier.width((side * 0.2f).dp))
                PlayButton(look, playing, h)
                Spacer(GlanceModifier.width((side * 0.2f).dp))
                Secondary(look, R.drawable.ic_widget_next, "Siguiente", KalenaWidget.CMD_NEXT, side, side)
            }
        }
    }

    /** Material's group (68 / 112 / 68 for 76 high, 8 apart) and Galaxy's play against its sides. */
    private const val SIDE_W = 68f / 76f
    private const val PLAY_W = 112f / 76f
    private const val PILL_GAP = 8f / 76f
    private const val GALAXY_PLAY = 1.36f

    /** Spare height under the narrow widget's buttons, so rounding never squeezes them (Jorge, 8-dic). */
    private const val SLACK = 4f

    @Composable
    private fun PlayButton(look: WidgetLook, playing: Boolean, dp: Float) {
        // Always round ends (a pill in Material, a circle in Galaxy), as the player's group.
        val width = if (look.shapedPlay) dp * PLAY_W else dp
        Box(
            GlanceModifier.width(width.dp).height(dp.dp).cornerRadius((dp / 2).dp).background(look.play)
                .clickable(WidgetTouches.playPause(LocalContext.current, playing)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                ImageProvider(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play),
                contentDescription = if (playing) "Pausar" else "Reproducir",
                colorFilter = ColorFilter.tint(ColorProvider(look.onPlay)),
                modifier = GlanceModifier.size((dp * if (look.shapedPlay) 0.45f else 0.5f).dp),
            )
        }
    }

    @Composable
    private fun Secondary(look: WidgetLook, icon: Int, label: String, command: String, width: Float, height: Float) {
        Box(
            GlanceModifier.width(width.dp).height(height.dp).cornerRadius((minOf(width, height) / 2).dp).background(look.tonal)
                .clickable(if (command == KalenaWidget.CMD_NEXT) WidgetTouches.next(LocalContext.current) else WidgetTouches.previous(LocalContext.current)),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(icon), contentDescription = label, colorFilter = ColorFilter.tint(ColorProvider(look.onTonal)), modifier = GlanceModifier.size((height * if (look.shapedPlay) 0.33f else 0.6f).dp))
        }
    }

    @Composable
    private fun CoverImage(bitmap: Bitmap?, dp: Float, look: WidgetLook, open: Action) {
        Image(
            bitmap?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.kalena_logo_white),
            contentDescription = "Abrir el reproductor",
            contentScale = ContentScale.Crop,
            modifier = GlanceModifier.size(dp.dp).cornerRadius((look.tileCorner + 2).dp).clickable(open),
        )
    }

    @Composable
    private fun Logo(look: WidgetLook, dp: Int, open: Action) {
        Image(
            ImageProvider(R.drawable.kalena_logo_white),
            contentDescription = "Abrir Kalena",
            colorFilter = look.logoTint?.let { ColorFilter.tint(ColorProvider(it)) },
            modifier = GlanceModifier.size(dp.dp).clickable(open),
        )
    }

    /** Wide from here (the old «WIDE_SHORT»). */
    val WIDE = 250.dp
    private const val GAP = 12f
    private const val TILE_GAP = 8f
    private const val NEXT_ROW = 40f
    /** Up to six of the next songs: what fills the big widget (Jorge, 6-dic, his video: hueco abajo). */
    private const val MAX_NEXT = 6
    /** «A continuación» only in the big one (as Jorge asked). */
    private const val NEXT_MIN_HEIGHT = 150f

    /** The style the app is in now. */
    fun style(context: Context): WidgetStyle {
        val style = (context.applicationContext as? com.rubengb.kalena.KalenaApp)?.container?.settings?.current?.playerStyle
        return if (style == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE) WidgetStyle.MATERIAL else WidgetStyle.GALAXY
    }

    /** The look of [style], from what is saved for the widget (the cover, its colour). */
    fun look(context: Context, style: WidgetStyle): WidgetLook {
        return when (style) {
            WidgetStyle.GALAXY -> WidgetLook(
                corner = 24, padding = 14,
                text = Color.White, soft = Color.White.copy(alpha = 0.7f),
                play = Color.White.copy(alpha = 0.2f), onPlay = Color.White,
                tonal = Color.White.copy(alpha = 0.14f), onTonal = Color.White,
                rows = Color.White.copy(alpha = 0.08f), accent = Color.White.copy(alpha = 0.85f),
                logoTint = null, shapedPlay = false, tileCorner = 12, contextUpper = false,
                backgroundImage = WidgetStore.galaxyBackdrop(context),
                background = Color(0xFF0B0C0F),
                edge = Color.White.copy(alpha = 0.12f),
            )
            WidgetStyle.MATERIAL -> {
                val c = MaterialWidget.colours(context)
                WidgetLook(
                    corner = 28, padding = 16,
                    // Texts and the K white / grey in both styles (Jorge, 7-dic); the buttons keep the cover's tones.
                    text = Color.White, soft = Color.White.copy(alpha = 0.7f),
                    play = c.primary, onPlay = c.onPrimary,
                    tonal = c.tonal, onTonal = c.text,
                    rows = c.tonal, accent = Color.White.copy(alpha = 0.85f),
                    logoTint = null, shapedPlay = true, tileCorner = 14, contextUpper = true,
                    backgroundImage = null, background = c.bg,
                )
            }
        }
    }
}
