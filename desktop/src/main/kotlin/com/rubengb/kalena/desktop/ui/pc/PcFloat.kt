package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.LibraryTab
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.data.SearchResults
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.ui.Cover
import com.rubengb.kalena.desktop.ui.DragOrder
import com.rubengb.kalena.desktop.ui.ListScrollbar
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.desktop.ui.barHit
import com.rubengb.kalena.desktop.ui.dragToOrder
import com.rubengb.kalena.desktop.ui.failureText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.ui.graphics.Brush
import com.rubengb.kalena.desktop.player.PlayerState
import androidx.compose.material.icons.rounded.Pause

/* PROPUESTAS (Rubén, 29-dic): lo que suena, encima de otros programas, con Kalena minimizada. */

@Composable
private fun Small(app: AppState, state: PlayerState, k: Float = 1f, tint: Color = S.onSurface, filled: Boolean = true) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((4 * k).dp)) {
    Tool(Icons.Rounded.SkipPrevious, "Anterior", (22 * k).toInt(), (32 * k).dp, tint = tint) { app.player?.previous() }
    Box(Modifier.size((if (filled) 44 * k else 36 * k).dp, (34 * k).dp).clip(RoundedCornerShape((11 * k).dp)).background(if (filled) S.primary else Color.Transparent).tap("Pausa") { app.player?.togglePause() }, contentAlignment = Alignment.Center) {
        I(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, (22 * k).toInt(), if (filled) S.onPrimary else tint)
    }
    Tool(Icons.Rounded.SkipNext, "Siguiente", (22 * k).toInt(), (32 * k).dp, tint = tint) { app.player?.next() }
}

private fun part(s: PlayerState) = if (s.durationMs > 0) (s.positionMs.toFloat() / s.durationMs).coerceIn(0f, 1f) else 0f

@Composable
private fun Modifier.floating(shape: androidx.compose.ui.graphics.Shape) = shadow(18.dp, shape).clip(shape).background(S.surfaceContainer).border(1.dp, Color.White.copy(alpha = 0.10f), shape)

/** 1. Una pastilla fina; con el ratón encima, los botones ocupan el sitio del texto. */
@Composable
fun FloatPill(app: AppState, over: Boolean) = WithStill {
    val st = LocalStill.current; val song = st.current ?: return@WithStill
    Box(Modifier.width(290.dp).height(60.dp).floating(RoundedCornerShape(30.dp))) {
        Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                val f = part(LocalPlayerState.current); val c = S.primary; val r = S.surfaceContainerHighest
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = 2.5.dp.toPx(); val st2 = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(r, size.minDimension / 2 - w / 2, style = st2)
                    drawArc(c, -90f, 360f * f, false, Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = st2)
                }
                SoftCover(app, song.art, 256, Modifier.size(35.dp), CircleShape)
            }
            Spacer(Modifier.width(11.dp))
            if (over) { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Small(app, st) }; Tool(Icons.Rounded.OpenInFull, "Abrir Kalena", 14, 26.dp) {} }
            else { Column(Modifier.weight(1f)) { T(song.title, 14, FontWeight.Bold); T(song.artistLine, 12, c = S.onSurfaceVariant) }; I(Icons.Rounded.GraphicEq, 18, S.primary) }
        }
    }
}

/** 2. Una tarjeta con el color de la portada, siempre con sus botones. */
@Composable
fun FloatCard(app: AppState, over: Boolean) = WithStill {
    val st = LocalStill.current; val song = st.current ?: return@WithStill
    Box(Modifier.width(348.dp).height(112.dp).floating(RoundedCornerShape(20.dp))) {
        Glow(app.images, song.art, 1f, null); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftCover(app, song.art, 256, Modifier.size(88.dp), RoundedCornerShape(12.dp)); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                T(song.title, 15, FontWeight.Bold, Color.White, Modifier.padding(end = if (over) 44.dp else 0.dp)); T(song.artistLine, 12, c = Color.White.copy(alpha = 0.75f))
                Spacer(Modifier.height(7.dp)); Small(app, st, 1f, Color.White)
            }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.18f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(part(LocalPlayerState.current)).background(S.primary)) }
        if (over) Row(Modifier.align(Alignment.TopEnd).padding(7.dp)) { Tool(Icons.Rounded.OpenInFull, "Abrir Kalena", 13, 24.dp, tint = Color.White) {}; Tool(Icons.Rounded.Close, "Quitar", 15, 24.dp, tint = Color.White) {} }
    }
}

/** 3. Solo la portada; con el ratón encima, los botones sobre ella. */
@Composable
fun FloatCover(app: AppState, over: Boolean) = WithStill {
    val st = LocalStill.current; val song = st.current ?: return@WithStill
    Box(Modifier.size(190.dp).floating(RoundedCornerShape(22.dp))) {
        SoftCover(app, song.art, 512, Modifier.fillMaxSize(), RoundedCornerShape(22.dp))
        if (over) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.82f)))))
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) { Tool(Icons.Rounded.OpenInFull, "Abrir Kalena", 14, 26.dp, tint = Color.White) {}; Tool(Icons.Rounded.Close, "Quitar", 16, 26.dp, tint = Color.White) {} }
            Column(Modifier.align(Alignment.BottomCenter).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(song.title, 14, FontWeight.Bold, Color.White); T(song.artistLine, 12, c = Color.White.copy(alpha = 0.75f)); Spacer(Modifier.height(8.dp)); Small(app, st, 1.1f, Color.White)
            }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.35f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(part(LocalPlayerState.current)).background(S.primary)) }
    }
}

/** 4. La tarjeta con la frase que se canta. */
@Composable
fun FloatLyric(app: AppState, over: Boolean, line: String) = WithStill {
    val st = LocalStill.current; val song = st.current ?: return@WithStill
    Box(Modifier.width(400.dp).height(92.dp).floating(RoundedCornerShape(20.dp))) {
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftCover(app, song.art, 256, Modifier.size(66.dp), RoundedCornerShape(11.dp)); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                T("${song.title} · ${song.artistLine}", 12, FontWeight.Medium, S.onSurfaceVariant)
                Spacer(Modifier.height(5.dp))
                if (over) Row(verticalAlignment = Alignment.CenterVertically) { Small(app, st); Spacer(Modifier.weight(1f)); Tool(Icons.Rounded.OpenInFull, "Abrir Kalena", 14, 26.dp) {}; Tool(Icons.Rounded.Close, "Quitar", 16, 26.dp) {} }
                else T(line, 17, FontWeight.Bold, S.primary)
            }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(S.surfaceContainerHighest)) { Box(Modifier.fillMaxHeight().fillMaxWidth(part(LocalPlayerState.current)).background(S.primary)) }
    }
}

/** Un escritorio cualquiera, con otro programa abierto, para verlo en su sitio. */
@Composable
fun FloatStage(app: AppState, name: String, what: @Composable (over: Boolean) -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    Column(Modifier.fillMaxSize().background(Color(0xFF0B0B0C))) {
        Box(Modifier.fillMaxWidth().height(480.dp).background(Brush.linearGradient(listOf(Color(0xFF27405F), Color(0xFF5B7FA6), Color(0xFF9DB6CC))))) {
            Column(Modifier.padding(start = 44.dp, top = 34.dp).width(690.dp).height(420.dp).shadow(20.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).background(Color(0xFFF6F7F9))) {
                Row(Modifier.fillMaxWidth().height(34.dp).background(Color(0xFFE3E7EC)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { T("Otro programa", 12, c = Color(0xFF4A5058), m = Modifier.weight(1f)); T("–   □   ✕", 12, c = Color(0xFF4A5058)) }
                Column(Modifier.padding(34.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) { Box(Modifier.width(260.dp).height(18.dp).background(Color(0xFFB9C0C9))); listOf(600, 570, 610, 420, 0, 590, 610, 540, 300).forEach { Box(Modifier.width(it.dp).height(9.dp).background(Color(0xFFD9DEE4))) } }
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp).background(Color(0xF01C2430)).padding(end = 18.dp)) {
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(6) { Box(Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = if (it == 3) 0.55f else 0.22f))) } }
                T("23:29", 12, c = Color.White, m = Modifier.align(Alignment.CenterEnd))
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 58.dp)) { what(false) }
        }
        T(name, 21, FontWeight.ExtraBold, Color.White, Modifier.padding(start = 28.dp, top = 20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp), Arrangement.spacedBy(24.dp)) {
            listOf("Sin tocarlo" to false, "Con el ratón encima" to true).forEach { (t, o) -> Column(Modifier.weight(1f)) {
                T(t, 14, c = Color.White.copy(alpha = 0.65f)); Spacer(Modifier.height(12.dp))
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * 1.12f)) { what(o) }
            } }
        }
    }
}
