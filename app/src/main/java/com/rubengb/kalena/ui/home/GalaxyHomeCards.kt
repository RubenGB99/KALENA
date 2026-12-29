package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.theme.Sonora

/*
 * Galaxy's Inicio after Jorge's mock-ups (29-dic: «a ver qué puedes hacer con las tuyas y estas»): a black
 * page, solid grey cards close together, the shortcuts as app icons, «Hecho para ti» one wide card in the
 * colour of its cover with «Reproducir», the radios as two small cards.
 */

/** The shortcuts as a phone's app icons: the cover (round for an artist) with its name under it; 4 across (8 on a tablet). */
@Composable
internal fun OneUiQuickIcons(items: List<QuickItem>, wide: Boolean, playingContextId: String?, onClick: (QuickItem) -> Unit) {
    val across = if (wide) 8 else 4
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items.take(across * 2).chunked(across).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { q ->
                    androidx.compose.runtime.key(q.kind, q.id) {
                        val artist = q.kind == ContextType.ARTIST
                        val playing = q.id == playingContextId
                        val shape = if (artist) CircleShape else RoundedCornerShape(18.dp)
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = "Abrir") { onClick(q) }
                                .semantics(mergeDescendants = true) {}.padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Artwork(
                                ref = q.artwork, localPath = q.localCover, contentDescription = null, size = ArtSize.SMALL, shape = shape,
                                monogram = if (artist) q.title else null,
                                mark = if (q.kind == ContextType.PLAYLIST && !com.rubengb.kalena.data.radio.Radio.isRadio(q.id)) com.rubengb.kalena.ui.components.CoverMark(q.title) else null,
                                modifier = Modifier.size(if (wide) 64.dp else 62.dp)
                                    .then(if (playing) Modifier.border(2.5.dp, Sonora.colors.accent, shape) else Modifier),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                q.title, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = if (playing) Sonora.colors.accent else Sonora.colors.textPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp),
                            )
                        }
                    }
                }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * «Hecho para ti» as one wide card per mix in the colour of its cover: «Hecho para ti» small, the mix's name big,
 * who is in it, «Reproducir»; its cover at the right (going round its covers); dots for the mixes under it. In a loop.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun OneUiMixPager(mixes: List<SmartMix>, wide: Boolean, onPlay: (SmartMix) -> Unit) {
    if (mixes.isEmpty()) return
    val talkBack = rememberTouchExploration()
    val loop = mixes.size > 1 && !talkBack
    val pages = if (loop) mixes.size * 1000 else mixes.size
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = if (loop) mixes.size * 500 else 0) { pages }
    if (!Sonora.visual.reduceMotion && !talkBack && mixes.size > 1) LaunchedEffect(mixes.size) {
        while (true) { kotlinx.coroutines.delay(7_000); if (!pager.isScrollInProgress) pager.animateScrollToPage(if (!pager.canScrollForward) 0 else pager.currentPage + 1) }
    }
    Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.pager.HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 12.dp), pageSpacing = 10.dp) { i ->
            val mix = mixes[i % mixes.size]
            val covers = mix.covers
            val shownAt = remember(mix.key) { mutableIntStateOf(0) }
            if (covers.size > 1 && !Sonora.visual.reduceMotion && !talkBack) LaunchedEffect(mix.key) {
                kotlinx.coroutines.delay(3_000L + (i % mixes.size) * 700L)
                while (true) { kotlinx.coroutines.delay(5_000); shownAt.intValue = (shownAt.intValue + 1) % covers.size }
            }
            val cover = covers.getOrNull(shownAt.intValue % covers.size.coerceAtLeast(1))
            val c = com.rubengb.kalena.ui.theme.rememberArtworkColors(covers.firstOrNull())
            val ground by androidx.compose.animation.animateColorAsState(c.vibrant, androidx.compose.animation.core.tween(600), label = "mixGround")
            Box(
                Modifier.fillMaxWidth().height(if (wide) 220.dp else 200.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.lerp(Color(0xFF111111), ground, 0.45f), androidx.compose.ui.graphics.lerp(Color(0xFF111111), ground, 0.75f))))
                    .clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(mix) }.semantics(mergeDescendants = true) {},
            ) {
                Row(Modifier.fillMaxSize().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hecho para ti", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                        Spacer(Modifier.height(4.dp))
                        Text(mix.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(role = Role.Button) { onPlay(mix) }.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reproducir", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    androidx.compose.animation.Crossfade(cover, label = "mixCover") { ref ->
                        Artwork(ref = ref, contentDescription = null, size = ArtSize.MEDIUM, shape = RoundedCornerShape(20.dp), modifier = Modifier.size(if (wide) 170.dp else 128.dp))
                    }
                }
            }
        }
        // Dots for the mixes (the one on show long), as the mock-up.
        if (mixes.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
            val on = pager.currentPage % mixes.size
            repeat(mixes.size.coerceAtMost(8)) { k ->
                Box(Modifier.padding(horizontal = 3.dp).height(5.dp).width(if (k == on) 18.dp else 5.dp).clip(CircleShape)
                    .background(if (k == on) Sonora.colors.textPrimary else Sonora.colors.textSecondary.copy(alpha = 0.5f)))
            }
        }
    }
}

/** The radios as small cards two across: their picture round at the top left, ▶ at the top right, the name under. */
@Composable
internal fun OneUiRadioCards(mixes: List<SmartMix>, onPlay: (SmartMix) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth > 700.dp
        val w = if (wide) 260.dp else (maxWidth - 24.dp - 10.dp) / 2
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(mixes.size, key = { "rc" + mixes[it].key }) { k ->
                val m = mixes[k]
                Column(
                    Modifier.width(w).clip(RoundedCornerShape(26.dp)).background(OneUi.block)
                        .clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(m) }.semantics(mergeDescendants = true) {}.padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Artwork(ref = m.covers.firstOrNull(), contentDescription = null, size = ArtSize.SMALL, shape = CircleShape, modifier = Modifier.size(46.dp))
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(38.dp).clip(CircleShape).background(OneUi.tile), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Sonora.colors.textPrimary, modifier = Modifier.size(22.dp))
                        }
                    }
                    Spacer(Modifier.height(34.dp))
                    Text(m.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(m.subtitle, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
