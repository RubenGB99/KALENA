package com.rubengb.kalena.ui.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/** Proposals for choosing where it sounds (Rubén, 26-dic, 23:20). Only a trial: pictures, nothing answers. 0: none. */
internal val LocalOutputTrial = androidx.compose.runtime.staticCompositionLocalOf { 0 }

private class Dev(val icon: String, val name: String, val under: String?)
private val here = Dev("headphones", "MOMENTUM 4", "Bluetooth")
private val rest = listOf(Dev("smartphone", "Este móvil", null), Dev("tablet_android", "Tablet de Rubén", "Kalena"), Dev("speaker", "Altavoz del salón", "Vinculado"))
private const val VOLUME = 0.55f

@Composable
private fun DevIcon(d: Dev, tint: Color, size: androidx.compose.ui.unit.Dp = 24.dp) {
    val v = when (d.icon) { "smartphone" -> androidx.compose.material.icons.Icons.Rounded.PhoneAndroid; "tablet_android" -> androidx.compose.material.icons.Icons.Rounded.TabletAndroid; else -> null }
    if (v != null) androidx.compose.material3.Icon(v, null, Modifier.size(size), tint) else MSym(d.icon, size = size, tint = tint)
}

/** Material 3's slider with its handle, [high] tall. */
@Composable
private fun VolumeBar(high: Int, on: Color, off: Color, modifier: Modifier = Modifier) = Canvas(modifier.fillMaxWidth().height((high + 12).dp)) {
    val h = high.dp.toPx(); val top = (size.height - h) / 2; val x = size.width * VOLUME; val gap = 6.dp.toPx(); val r = (h / 2).coerceAtMost(14.dp.toPx()); val s = 3.dp.toPx()
    fun part(l: Float, rr: Float, a: Float, b: Float, c: Color) = drawPath(androidx.compose.ui.graphics.Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(l, top, rr, top + h, CornerRadius(a), CornerRadius(b), CornerRadius(b), CornerRadius(a)))
    }, c)
    part(0f, x - gap, r, s, on); part(x + gap, size.width, s, r, off)
    drawRoundRect(on, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height), CornerRadius(2.dp.toPx()))
}

@Composable
private fun SongLine(song: Song) = Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    val scheme = MaterialTheme.colorScheme
    Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(song.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = scheme.onSurface, maxLines = 1)
        Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
    }
    MSym("graphic_eq", size = 24.dp, tint = scheme.primary)
}

/** 1 · Píldoras: the shape of Rubén's video, in Material's colours. */
@Composable
internal fun OutputPills(song: Song, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.shadow(12.dp, RoundedCornerShape(36.dp)).clip(RoundedCornerShape(36.dp)).background(scheme.surfaceContainerHigh).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SongLine(song)
        Box(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(30.dp)).background(scheme.primary.copy(alpha = 0.28f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(VOLUME + 0.05f).background(scheme.primary))
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                MSym(here.icon, fill = true, tint = scheme.onPrimary)
                Text(here.name, Modifier.weight(1f).padding(start = 14.dp), style = MaterialTheme.typography.titleMedium, color = scheme.onPrimary)
                MSym("check", tint = scheme.onSurface)
            }
        }
        rest.forEach { d ->
            Row(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(30.dp)).background(scheme.surfaceContainerHighest).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                DevIcon(d, scheme.onSurface)
                Text(d.name, Modifier.weight(1f).padding(start = 14.dp), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            }
        }
        Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            MSym("add", size = 20.dp, tint = scheme.primary); Text("Conectar otro", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        }
    }
}

/** 2 · Tarjeta de Google: the one playing big with its slider, the rest joined under it. */
@Composable
internal fun OutputCard(modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.shadow(12.dp, RoundedCornerShape(36.dp)).clip(RoundedCornerShape(36.dp)).background(scheme.surfaceContainerHigh).padding(14.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(scheme.primary).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(scheme.onPrimary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { MSym(here.icon, size = 28.dp, fill = true, tint = scheme.onPrimary) }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(here.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(700)), color = scheme.onPrimary)
                    Text("Sonando aquí · 55 %", style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.height(14.dp))
            VolumeBar(28, scheme.onPrimary, scheme.onPrimary.copy(alpha = 0.24f))
        }
        Spacer(Modifier.height(10.dp))
        val all = rest + Dev("add", "Conectar otro aparato", null)
        all.forEachIndexed { i, d ->
            val a = if (i == 0) 24.dp else 6.dp; val b = if (i == all.lastIndex) 24.dp else 6.dp
            Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 3.dp).height(58.dp).clip(RoundedCornerShape(a, a, b, b)).background(scheme.surfaceContainerHighest).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                val add = i == all.lastIndex
                DevIcon(d, if (add) scheme.primary else scheme.onSurface)
                Text(d.name, Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.titleMedium, color = if (add) scheme.primary else scheme.onSurface)
                d.under?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
            }
        }
    }
}

/** 3 · En el reproductor: as the queue, the cover small on top and the places it can sound, straight on its colour. */
@Composable
internal fun OutputPane(song: Song, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = QUEUE_COVER_AT, end = 24.dp, top = QUEUE_COVER_TOP).height(QUEUE_COVER), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(QUEUE_COVER + 14.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = scheme.onSurface, maxLines = 1)
                Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Text("Sonando en", Modifier.padding(start = 24.dp, top = 22.dp, bottom = 10.dp), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = scheme.onSurface)
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            MSym(here.icon, size = 30.dp, fill = true, tint = scheme.primary)
            Text(here.name, Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight(700)), color = scheme.onSurface)
            Text("55 %", style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
        }
        VolumeBar(40, scheme.primary, scheme.surfaceContainerHighest, Modifier.padding(horizontal = 24.dp).padding(top = 12.dp))
        Text("Cambiar a", Modifier.padding(start = 24.dp, top = 18.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = scheme.onSurface)
        (rest.take(3)).forEach { d ->
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                DevIcon(d, scheme.onSurface, 26.dp)
                Text(d.name, Modifier.weight(1f).padding(start = 18.dp), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                d.under?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
            }
        }
    }
}
