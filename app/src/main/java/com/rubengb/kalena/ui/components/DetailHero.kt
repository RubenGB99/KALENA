package com.rubengb.kalena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass

/**
 * Immersive header for album / artist / playlist pages: large artwork over a backdrop
 * derived from it, title, contextual subtitle and the primary actions.
 */
@Composable
fun DetailHero(
    artwork: ArtworkRef?,
    colors: ArtworkColors,
    title: String,
    subtitle: String?,
    meta: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    localCover: String? = null,
    circular: Boolean = false,
    placeholderIcon: ImageVector = Icons.Rounded.MusicNote,
    onSubtitleClick: (() -> Unit)? = null,
    /** Playlists: the title is written on the cover (with Kalena's logo), not repeated under it. */
    titleOnCover: Boolean = false,
    /** Albums and songs: an animated cover moves (playlists and artists keep it still). */
    animateCover: Boolean = false,
    /** Artists: initials of this name stand in for a missing photo. */
    monogram: String? = null,
    badges: @Composable RowScope.() -> Unit = {},
    /** Secondary actions shown at the top-right of the header (e.g. an overflow menu). */
    topActions: @Composable RowScope.() -> Unit = {},
    /** The colour the backdrop fades into (the page's). */
    fadeTo: Color = Sonora.colors.background,
    /**
     * Albums as Apple Music (2.17.3, Rubén; as its 2026 album page): on phones the cover fills the
     * width and fades into the page ([fadeTo]); title, artist, details and the buttons sit centred
     * over its bottom, and [description] (the album's notes) follows, folded to three lines.
     */
    fullBleed: Boolean = false,
    description: String? = null,
    /**
     * «Galaxia» (Jorge's note of 14-oct): the cover in its card, never across the page, and behind
     * it still glows of its colours that fade out just before the buttons (the page black below).
     */
    galaxy: Boolean = false,
    /** Albums: the name in Kalena's own font, also under the cover (Rubén's note of 19-oct, point 4). */
    titleFont: Boolean = false,
    /** Over the cover (an album: its moving cover from Apple Music, Rubén 13-nov). */
    overCover: (@Composable (Modifier) -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    val wide = LocalLayoutClass.current != LayoutClass.COMPACT
    if (fullBleed && !wide && !galaxy) {
        FullBleedHero(artwork, title, subtitle, meta, description, onBack, localCover, placeholderIcon, onSubtitleClick, animateCover, badges, topActions, fadeTo, actions, overCover)
        return
    }
    // The name goes on the cover unless playlists show it «Solo debajo»; then it shows under it
    // as usual (on the cover it is never repeated under it here).
    val nameOnCover = titleOnCover && Sonora.visual.playlistNames.onCover
    // Galaxia: where the buttons start (from the top of the header), for the glows to end there.
    var heroCoords by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    var buttonsTop by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.unit.Dp?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measureButtons = if (!galaxy) Modifier else Modifier.onGloballyPositioned { row ->
        heroCoords?.takeIf { it.isAttached }?.let { hero ->
            buttonsTop = with(density) { hero.localPositionOf(row, androidx.compose.ui.geometry.Offset.Zero).y.toDp() }
        }
    }
    // Galaxy on a tablet (G6): where the cover is in the header, for its glow to sit behind it.
    var coverRect by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var heroHeight by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val measureCover = if (!galaxy || !wide) Modifier else Modifier.onGloballyPositioned { c ->
        heroCoords?.takeIf { it.isAttached }?.let { hero -> coverRect = hero.localBoundingBoxOf(c) }
    }
    Box(modifier.fillMaxWidth().then(if (galaxy) Modifier.onGloballyPositioned { heroCoords = it; heroHeight = it.size.height.toFloat() } else Modifier)) {
        if (galaxy && Sonora.visual.galaxyNew) {
            // Nothing: the page's own aurora is behind (GalaxyCoverGround, Jorge 30-dic).
        } else if (galaxy && wide) {
            val c = coverRect
            val fadeTo = c?.let { minOf(it.bottom + it.width * 0.3f, heroHeight) } ?: heroHeight
            com.rubengb.kalena.ui.theme.GalaxyCoverGlow(
                main = colors.tone,
                cover = c,
                fadeFrom = fadeTo - (c?.width ?: 0f) * 0.4f,
                fadeTo = fadeTo,
                motion = !Sonora.visual.reduceMotion,
                modifier = Modifier.matchParentSize(),
            )
        } else if (galaxy) {
            com.rubengb.kalena.ui.theme.GalaxyBackdrop(
                colors.glows,
                if (wide) com.rubengb.kalena.ui.theme.GalaxyLayout.PAGE_WIDE else com.rubengb.kalena.ui.theme.GalaxyLayout.PAGE,
                motion = false,
                modifier = Modifier.matchParentSize(),
                fadeEnd = buttonsTop ?: (if (wide) 400.dp else 520.dp),
            )
        } else if (!Sonora.visual.material) {
            ArtworkBackdrop(artwork, colors, height = if (wide) 400.dp else 520.dp, fadeTo = fadeTo, localPath = localCover)
        }
        // Material (prototype): the page's own surface, no blurred cover behind.
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    androidx.compose.material3.IconButton(
                        onClick = onBack,
                        modifier = Modifier.pressScale(backSource, pressedScale = 0.92f).then(if (Sonora.visual.material) Modifier else Modifier.glass(CircleShape, strength = 0.8f)),
                        interactionSource = backSource,
                    ) {
                        BackArrowIcon(backSource, tint = if (Sonora.visual.material) MaterialTheme.colorScheme.onSurface else Color.White)
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
                Spacer(Modifier.weight(1f))
                topActions()
            }
            val art: @Composable (Modifier) -> Unit = { m -> Box(m) {
                Artwork(
                    ref = artwork,
                    localPath = localCover,
                    contentDescription = "Portada de $title",
                    modifier = Modifier.matchParentSize().shadow(if (Sonora.visual.material) 16.dp else 24.dp, heroShape(circular), ambientColor = if (Sonora.visual.material) Color.Black else colors.vibrant, spotColor = if (Sonora.visual.material) Color.Black else colors.vibrant),
                    size = ArtSize.LARGE,
                    shape = heroShape(circular),
                    placeholderIcon = placeholderIcon,
                    mark = if (titleOnCover) CoverMark(if (nameOnCover) title else null, outline = true) else null,
                    monogram = monogram,
                    animate = animateCover,
                )
                overCover?.invoke(Modifier.matchParentSize().clip(heroShape(circular)))
            } }
            if (wide) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    art(Modifier.size(260.dp).then(measureCover))
                    Spacer(Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        HeroTexts(title, subtitle, meta, onSubtitleClick, colors, TextAlign.Start, badges, nameOnCover, titleFont)
                        Spacer(Modifier.height(16.dp))
                        Row(measureButtons, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    art(Modifier.size(248.dp))
                    Spacer(Modifier.height(20.dp))
                    HeroTexts(title, subtitle, meta, onSubtitleClick, colors, TextAlign.Center, badges, nameOnCover, titleFont)
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth().then(measureButtons),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        content = actions,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun FullBleedHero(
    artwork: ArtworkRef?,
    title: String,
    subtitle: String?,
    meta: String?,
    description: String?,
    onBack: (() -> Unit)?,
    localCover: String?,
    placeholderIcon: ImageVector,
    onSubtitleClick: (() -> Unit)?,
    animateCover: Boolean,
    badges: @Composable RowScope.() -> Unit,
    topActions: @Composable RowScope.() -> Unit,
    fadeTo: Color,
    actions: @Composable RowScope.() -> Unit,
    overCover: (@Composable (Modifier) -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        // Taller than wide, as Apple's: the cover (cropped at the sides) reaches the buttons.
        Box(Modifier.fillMaxWidth().aspectRatio(0.78f).heightIn(max = 680.dp)) {
            Artwork(
                ref = artwork,
                localPath = localCover,
                contentDescription = "Portada de $title",
                modifier = Modifier.fillMaxSize(),
                size = ArtSize.XL,
                shape = RectangleShape,
                placeholderIcon = placeholderIcon,
                animate = animateCover,
            )
            overCover?.invoke(Modifier.fillMaxSize())
            // A little shade at the top for the buttons; from the middle down the cover melts into
            // the page's colour, so the title and the buttons read on it.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.25f),
                        0.16f to Color.Transparent,
                        0.42f to Color.Transparent,
                        0.66f to fadeTo.copy(alpha = 0.55f),
                        0.84f to fadeTo.copy(alpha = 0.92f),
                        1f to fadeTo,
                    )
                )
            )
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    androidx.compose.material3.IconButton(
                        onClick = onBack,
                        modifier = Modifier.pressScale(backSource, pressedScale = 0.92f).glass(CircleShape, strength = 0.8f),
                        interactionSource = backSource,
                    ) { BackArrowIcon(backSource, tint = Color.White) }
                }
                Spacer(Modifier.weight(1f))
                topActions()
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Inmersivo's album page: the app's font (ZunekiKalena only in the screens' titles, Rubén, 19-oct).
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (onSubtitleClick != null) Modifier.clickable(role = Role.Button, onClick = onSubtitleClick) else Modifier,
                    )
                }
                if (!meta.isNullOrBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = badges)
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    content = actions,
                )
            }
        }
        if (!description.isNullOrBlank()) {
            var open by remember(description) { androidx.compose.runtime.mutableStateOf(false) }
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = if (open) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(fadeTo)
                    .clickable(role = Role.Button, onClickLabel = if (open) "Mostrar menos" else "Mostrar más") { open = !open }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        Spacer(Modifier.fillMaxWidth().height(8.dp).background(fadeTo))
    }
}

/** Apple Music's round button beside «Reproducir» (shuffle, favourite…): an icon on frosted glass. */
@Composable
fun RoundAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit, enabled: Boolean = true, tint: Color = Color.White) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(52.dp).pressScale(source).glass(CircleShape, strength = 0.8f),
        interactionSource = source,
    ) { Icon(icon, contentDescription = contentDescription, tint = tint) }
}

@Composable
private fun ColumnScope.HeroTexts(
    title: String,
    subtitle: String?,
    meta: String?,
    onSubtitleClick: (() -> Unit)?,
    colors: ArtworkColors,
    align: TextAlign,
    badges: @Composable RowScope.() -> Unit,
    titleOnCover: Boolean,
    titleFont: Boolean = false,
) {
    val horizontal = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start
    if (titleOnCover) {
        // Shown on the cover; kept here only for TalkBack (the page's heading).
        Box(Modifier.semantics { heading(); text = AnnotatedString(title) })
    } else {
        Text(
            title,
            style = if (titleFont) com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineMedium, title) else MaterialTheme.typography.headlineMedium,
            color = if (Sonora.visual.material) MaterialTheme.colorScheme.onSurface else Color.White,
            textAlign = align,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(horizontal).semantics { heading() },
            // Galaxy (Jorge, 21-dic, as Material's artist name): a long title gets smaller until it fits, not «…».
            autoSize = if (Sonora.visual.galaxyNew) androidx.compose.foundation.text.TextAutoSize.StepBased(
                minFontSize = 16.sp, maxFontSize = MaterialTheme.typography.headlineMedium.fontSize, stepSize = 0.5.sp,
            ) else null,
        )
    }
    if (!subtitle.isNullOrBlank()) {
        Text(
            subtitle,
            style = if (titleOnCover) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = if (Sonora.visual.material) MaterialTheme.colorScheme.primary else colors.vibrant,
            textAlign = align,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(horizontal)
                .padding(top = if (titleOnCover) 0.dp else 4.dp)
                .then(if (onSubtitleClick != null) Modifier.clickable(role = Role.Button, onClick = onSubtitleClick) else Modifier),
        )
    }
    if (!meta.isNullOrBlank()) {
        Text(
            meta,
            style = MaterialTheme.typography.bodySmall,
            color = if (Sonora.visual.material) MaterialTheme.colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.7f),
            textAlign = align,
            modifier = Modifier.align(horizontal).padding(top = 4.dp),
        )
    }
    Row(Modifier.align(horizontal).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = badges)
}

/** The header's cover: Material's 28 corners (prototype), Kalena's adaptive ones otherwise. */
@Composable
private fun heroShape(circular: Boolean): androidx.compose.ui.graphics.Shape =
    if (circular) CircleShape else if (Sonora.visual.material) RoundedCornerShape(28.dp) else KalenaShapes.art

@Composable
fun PlayButton(onClick: () -> Unit, label: String = "Reproducir", enabled: Boolean = true, containerColor: Color = Color.White, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        // Material (prototype): filled in the scheme's primary.
        colors = if (Sonora.visual.material) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
            else ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = Color.Black),
        shape = RoundedCornerShape(50),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun ShuffleButton(onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        // Material: tonal (secondary container).
        colors = if (Sonora.visual.material) ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
            else ButtonDefaults.filledTonalButtonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Icon(Icons.Rounded.Shuffle, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("Aleatorio", style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun FavoriteIconButton(isFavorite: Boolean, onToggle: () -> Unit, tint: Color = Color.White, modifier: Modifier = Modifier) {
    // «Favoritos» off: no heart (the buttons beside it close up).
    if (!Sonora.visual.favorites) return
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.IconButton(onClick = onToggle, modifier = modifier.pressScale(source).glass(CircleShape, strength = 0.8f), interactionSource = source) {
        FavoriteIcon(
            isFavorite = isFavorite,
            contentDescription = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
            tint = tint,
            activeTint = Sonora.colors.accent,
        )
    }
}
