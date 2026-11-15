package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import coil3.request.transformations
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberArtworkColors

/**
 * «Más color (prueba)» (Rubén, 14-nov, 00:27: «me gusta Material pero siento que está soso
 * respecto a algunas apps de música actuales»; 00:30: in the app itself, not a mock-up, «la app
 * oficial no sigue al artefacto»). The first layer: the playing cover's own colour, deep enough
 * for white text on it, across the top of Inicio and the player, passing to a new cover's as the
 * song changes (the colours animate, see [rememberArtworkColors]). Off, nothing changes.
 */
object MaterialVivid {
    /**
     * The cover's colour as a background: its hue, saturation kept between 35 and 80 % (a grey
     * cover stays grey), and dark (value 0.42 at most), so white text keeps its contrast.
     */
    fun deep(c: ArtworkColors): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.dominant.toArgb(), hsv)
        val grey = hsv[1] < 0.12f
        hsv[1] = if (grey) hsv[1] else hsv[1].coerceIn(0.35f, 0.80f)
        hsv[2] = minOf(hsv[2], 0.42f).coerceAtLeast(0.18f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
}

/** The playing song's cover colours, or null when «Más color» is off (or nothing plays). */
@Composable
fun rememberVividColors(): ArtworkColors? {
    if (!Sonora.visual.vivid) return null
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val art = state.current?.artwork ?: return null
    return rememberArtworkColors(art)
}

/**
 * Inicio with «Más color»: the playing cover's colour glowing at the top of the page (460 high,
 * deep to transparent), fading as the page scrolls away from it ([list]). Nothing when it is off.
 */
@Composable
fun MaterialVividGlow(list: LazyListState) {
    val c = rememberVividColors() ?: return
    val deep = MaterialVivid.deep(c)
    Box(
        Modifier.fillMaxWidth().height(460.dp).graphicsLayer {
            val first = list.firstVisibleItemIndex
            val off = list.firstVisibleItemScrollOffset
            alpha = if (first > 0) 0f else (1f - off / 600f).coerceIn(0f, 1f)
        }.background(Brush.verticalGradient(0f to deep, 0.55f to deep.copy(alpha = 0.45f), 1f to Color.Transparent)),
    )
}

/** The playing song's cover colours for the player's background (A, B and C), or null. */
@Composable
fun rememberPlayerColours(): ArtworkColors? {
    if (!Sonora.visual.playerColour) return null
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val art = state.current?.artwork ?: return null
    return rememberArtworkColors(art)
}

/**
 * B and C: the playing cover, very small and stretched (soft by itself; blurred too from Android
 * 12), across the whole player, under a veil of its own deep colour so the text reads, passing
 * to the next cover's as the song changes.
 */
@Composable
fun MaterialPlayerImage(colours: ArtworkColors) {
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val art = state.current?.artwork
    val deep = MaterialVivid.deep(colours)
    androidx.compose.animation.Crossfade(art, animationSpec = androidx.compose.animation.core.tween(600), label = "playerImage") { ref ->
        MaterialSoftCover(ref, androidx.compose.ui.graphics.lerp(deep, Color.Black, 0.35f), Modifier.fillMaxSize())
    }
}

/**
 * B and C, Inicio: what plays (or played last), big at the top: its cover blurred behind, the cover
 * 120 with play/pause on its corner, «SONANDO» or «LO ÚLTIMO», the title (19, bold, two lines) and the artist.
 * Tapped, the player opens. Nothing when nothing is in the player.
 */
@Composable
fun MaterialNowPlayingHero() {
    if (!Sonora.visual.homeFeatured) return
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current ?: return
    val colours = rememberArtworkColors(song.artwork)
    val deep = MaterialVivid.deep(colours)
    val expand = LocalExpandPlayer.current
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(172.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .background(deep)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Abrir el reproductor", onClick = expand),
    ) {
        androidx.compose.animation.Crossfade(song.artwork, animationSpec = androidx.compose.animation.core.tween(600), label = "heroImage") { ref ->
            MaterialSoftCover(ref, androidx.compose.ui.graphics.lerp(deep, Color.Black, 0.3f), Modifier.fillMaxSize())
        }
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxSize().padding(20.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp),
        ) {
            // The cover, with play/pause on its corner (beside the words they were left too narrow
            // for a title: «SUPERES / TRELLA»).
            androidx.compose.foundation.layout.Box(Modifier.size(120.dp)) {
                com.rubengb.kalena.ui.components.Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(120.dp), size = com.rubengb.kalena.ui.components.ArtSize.MEDIUM, shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                androidx.compose.foundation.layout.Box(
                    Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(6.dp).size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(scheme.primary)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (state.isPlaying) "Pausar" else "Reproducir") { container.player.togglePlayPause() },
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { MSym(if (state.isPlaying) "pause" else "play_arrow", tint = scheme.onPrimary) }
            }
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(
                    if (state.isPlaying) "SONANDO" else "LO ÚLTIMO",
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp)),
                    color = Color.White.copy(alpha = 0.75f),
                )
                androidx.compose.material3.Text(song.title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700), fontSize = androidx.compose.ui.unit.TextUnit(19f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Color.White, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                androidx.compose.material3.Text(song.artistLine, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A cover as a soft background: blurred in the picture itself ([SoftenCover]), so it looks the
 * same on every Android (and in the tests' pictures), and a little more with the system's blur
 * from Android 12. [veil] darkens it top to bottom so white text reads on it.
 */
@Composable
fun MaterialSoftCover(ref: com.rubengb.kalena.domain.model.ArtworkRef?, veil: Color, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.foundation.layout.Box(modifier.background(veil)) {
        if (ref != null) coil3.compose.AsyncImage(
            model = coil3.request.ImageRequest.Builder(context)
                .data(com.rubengb.kalena.data.jellyfin.JellyfinUrls.image(ref.itemId, ref.tag, 96, ref.type)).size(96)
                .transformations(SoftenCover).build(),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.25f; scaleY = 1.25f }
                .then(if (android.os.Build.VERSION.SDK_INT >= 31) Modifier.blur(24.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier),
        )
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(0f to veil.copy(alpha = 0.25f), 0.5f to veil.copy(alpha = 0.55f), 1f to veil.copy(alpha = 0.92f))),
        )
    }
}

/**
 * Blurs a cover in the picture itself: down to 8 px and back up to 64, three times, each step with
 * smooth filtering (a box blur, without the steps a single stretch from a tiny picture leaves).
 */
internal object SoftenCover : coil3.transform.Transformation() {
    override val cacheKey = "kalena.soften.v1"
    override suspend fun transform(input: android.graphics.Bitmap, size: coil3.size.Size): android.graphics.Bitmap {
        var b = input.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        repeat(3) {
            val small = android.graphics.Bitmap.createScaledBitmap(b, 8, 8, true)
            val mid = android.graphics.Bitmap.createScaledBitmap(small, 24, 24, true)
            b = android.graphics.Bitmap.createScaledBitmap(mid, 64, 64, true)
        }
        return b
    }
}

/**
 * The top of Inicio in the second round of designs (15-nov): Color tonal, a greeting on a block
 * of primary container; Editorial, a big title. Nothing in the others.
 */
@Composable
fun MaterialLookHeader() {
    val v = Sonora.visual
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val type = androidx.compose.material3.MaterialTheme.typography
    if (v.tonal) {
        val container = LocalAppContainer.current
        val state by container.player.state.collectAsStateWithLifecycle()
        val hour = java.time.LocalTime.now().hour
        val hello = when (hour) { in 6..13 -> "Buenos días"; in 14..20 -> "Buenas tardes"; else -> "Buenas noches" }
        val song = state.current
        androidx.compose.foundation.layout.Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                .background(scheme.primaryContainer)
                .padding(horizontal = 24.dp, vertical = 22.dp),
        ) {
            androidx.compose.material3.Text(hello, style = type.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onPrimaryContainer)
            androidx.compose.material3.Text(
                if (song != null) "Sonando: ${song.title} · ${song.artistLine}" else "¿Qué te apetece escuchar?",
                style = type.bodyLarge, color = scheme.onPrimaryContainer.copy(alpha = 0.8f), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            )
        }
    } else if (v.editorial) {
        androidx.compose.material3.Text(
            "Escuchar ahora",
            style = type.displaySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(800)),
            color = scheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
        )
    }
}

/**
 * Editorial (15-nov): the recent things as Material's carousel (multi-browse: one big, the next
 * smaller, as Google's Material 3 carousel), each picture with its name over the bottom.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MaterialQuickCarousel(items: List<com.rubengb.kalena.data.repository.QuickItem>, onClick: (com.rubengb.kalena.data.repository.QuickItem) -> Unit) {
    if (items.isEmpty()) return
    val state = androidx.compose.material3.carousel.rememberCarouselState { items.size }
    androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = 200.dp,
        itemSpacing = 8.dp,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        modifier = Modifier.fillMaxWidth().height(232.dp),
    ) { i ->
        val item = items[i]
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().maskClip(androidx.compose.material3.MaterialTheme.shapes.extraLarge)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = item.title) { onClick(item) },
        ) {
            com.rubengb.kalena.ui.components.Artwork(
                ref = item.artwork, localPath = item.localCover, contentDescription = null,
                modifier = Modifier.fillMaxSize(), size = com.rubengb.kalena.ui.components.ArtSize.LARGE,
                shape = androidx.compose.ui.graphics.RectangleShape,
                monogram = if (item.kind == com.rubengb.kalena.domain.model.ContextType.ARTIST) item.title else null,
            )
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))),
            )
            androidx.compose.material3.Text(
                item.title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)),
                color = Color.White, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                // Only on the big ones: on a narrow one the name was cut («agine Dragons»).
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(14.dp).graphicsLayer {
                    val info = carouselItemDrawInfo
                    alpha = if (info.maxSize > info.minSize) (((info.size - info.minSize) / (info.maxSize - info.minSize) - 0.85f) / 0.15f).coerceIn(0f, 1f) else 1f
                },
            )
        }
    }
}
