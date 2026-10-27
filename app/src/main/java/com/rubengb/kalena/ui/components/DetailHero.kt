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
    /**
     * Albums and playlists as Apple Music since iOS 26.4 (Rubén, 27-oct, design A): on phones the
     * whole page in the cover's colour ([fadeTo]) and the cover centred over it; [description] under
     * the buttons. An animated cover keeps [fullBleed], as Apple's.
     */
    centered: Boolean = false,
    description: String? = null,
    /**
     * «Galaxia» (Jorge's note of 14-oct): the cover in its card, never across the page, and behind
     * it still glows of its colours that fade out just before the buttons (the page black below).
     */
    galaxy: Boolean = false,
    /** Albums: the name in Kalena's own font, also under the cover (Rubén's note of 19-oct, point 4). */
    titleFont: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) {
    val wide = LocalLayoutClass.current != LayoutClass.COMPACT
    if (centered && !fullBleed && !wide && !galaxy) {
        CenteredHero(artwork, title, subtitle, meta, description, onBack, localCover, placeholderIcon, onSubtitleClick, animateCover, titleOnCover, badges, topActions, actions)
        return
    }
    if (fullBleed && !wide && !galaxy) {
        FullBleedHero(artwork, title, subtitle, meta, description, onBack, localCover, placeholderIcon, onSubtitleClick, animateCover, badges, topActions, fadeTo, actions)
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
        if (galaxy && wide) {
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
        } else {
            ArtworkBackdrop(artwork, colors, height = if (wide) 400.dp else 520.dp, fadeTo = fadeTo, localPath = localCover)
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    androidx.compose.material3.IconButton(
                        onClick = onBack,
                        modifier = Modifier.pressScale(backSource, pressedScale = 0.92f).glass(CircleShape, strength = 0.8f),
                        interactionSource = backSource,
                    ) {
                        BackArrowIcon(backSource, tint = Color.White)
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
                Spacer(Modifier.weight(1f))
                topActions()
            }
            val art: @Composable (Modifier) -> Unit = { m ->
                Artwork(
                    ref = artwork,
                    localPath = localCover,
                    contentDescription = "Portada de $title",
                    modifier = m.shadow(24.dp, if (circular) CircleShape else KalenaShapes.art, ambientColor = colors.vibrant, spotColor = colors.vibrant),
                    size = ArtSize.LARGE,
                    shape = if (circular) CircleShape else KalenaShapes.art,
                    placeholderIcon = placeholderIcon,
                    mark = if (titleOnCover) CoverMark(if (nameOnCover) title else null, outline = true) else null,
                    monogram = monogram,
                    animate = animateCover,
                )
            }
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

/** [DetailHero] with [centered]: Apple Music's album and playlist page since iOS 26.4, measured ([ImmersiveDetail]). */
@Composable
private fun CenteredHero(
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
    titleOnCover: Boolean,
    badges: @Composable RowScope.() -> Unit,
    topActions: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val d = com.rubengb.kalena.ui.theme.ImmersiveDetail
    val nameOnCover = titleOnCover && Sonora.visual.playlistNames.onCover
    Column(Modifier.fillMaxWidth().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                androidx.compose.material3.IconButton(
                    onClick = onBack,
                    modifier = Modifier.pressScale(backSource, pressedScale = 0.92f).glass(CircleShape, strength = 0.8f),
                    interactionSource = backSource,
                ) { BackArrowIcon(backSource, tint = Color.White) }
            } else {
                Spacer(Modifier.height(48.dp))
            }
            Spacer(Modifier.weight(1f))
            topActions()
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = d.COVER_TOP - COVER_ROW_EXTRA)) {
            val side = (maxWidth * d.COVER_SHARE).coerceAtMost(d.COVER_MAX)
            val shape = RoundedCornerShape(d.COVER_RADIUS)
            Artwork(
                ref = artwork,
                localPath = localCover,
                contentDescription = "Portada de $title",
                modifier = Modifier.align(Alignment.Center).size(side).shadow(28.dp, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f)),
                size = ArtSize.LARGE,
                shape = shape,
                placeholderIcon = placeholderIcon,
                mark = if (titleOnCover) CoverMark(if (nameOnCover) title else null, outline = false) else null,
                animate = animateCover,
            )
        }
        val titleStyle = MaterialTheme.typography.titleLarge.copy(fontSize = d.TITLE, lineHeight = d.TITLE * LINE, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        val subtitleStyle = titleStyle.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal)
        val metaStyle = MaterialTheme.typography.labelMedium.copy(fontSize = d.META, lineHeight = d.META * LINE)
        // Each gap goes from capitals to capitals, as measured: less what the lines hold above them.
        Spacer(Modifier.height(d.COVER_TO_TITLE_CAPS - TITLE_ABOVE_CAPS))
        if (nameOnCover) {
            Box(Modifier.semantics { heading(); text = AnnotatedString(title) })
        } else {
            Text(
                title, style = titleStyle, color = Color.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle, style = subtitleStyle, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = (d.TITLE_TO_SUBTITLE - line(d.TITLE)).coerceAtLeast(0.dp))
                    .padding(horizontal = 24.dp)
                    .then(if (onSubtitleClick != null) Modifier.clickable(role = Role.Button, onClick = onSubtitleClick) else Modifier),
            )
        }
        if (!meta.isNullOrBlank()) {
            Text(
                meta, style = metaStyle, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center, maxLines = 2,
                modifier = Modifier
                    .padding(top = (d.SUBTITLE_TO_META - line(d.TITLE) + above(d.TITLE) - above(d.META) + META_CORRECTION).coerceAtLeast(0.dp))
                    .padding(horizontal = 24.dp),
            )
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = badges)
        Spacer(Modifier.height((d.META_TO_BUTTONS - (line(d.META) - above(d.META)) - 6.dp).coerceAtLeast(4.dp)))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(d.BUTTON_GAP, Alignment.CenterHorizontally),
            content = actions,
        )
        if (!description.isNullOrBlank()) {
            var open by remember(description) { androidx.compose.runtime.mutableStateOf(false) }
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = if (open) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = d.BUTTONS_TO_NOTES - 6.dp)
                    .clickable(role = Role.Button, onClickLabel = if (open) "Mostrar menos" else "Mostrar más") { open = !open }
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(d.BUTTONS_TO_LIST))
    }
}

/** The texts' line height, as a share of their size. */
private const val LINE = 1.25f
private fun line(size: androidx.compose.ui.unit.TextUnit): androidx.compose.ui.unit.Dp = (size.value * LINE).dp
/** Over a line's capitals: half the line less half the capitals (Figtree's are 0.7 of the size). */
private fun above(size: androidx.compose.ui.unit.TextUnit): androidx.compose.ui.unit.Dp = ((size.value * LINE - size.value * 0.7f) / 2f).dp
/**
 * Measured in DetailRenderTest (27-oct): a 20.5 sp line starts its capitals 3.6 dp down (not the
 * 5.6 the halves give), and the details came 1 dp high.
 */
private val TITLE_ABOVE_CAPS = 3.6.dp
private val META_CORRECTION = 1.dp
/** Our back button's row ends this much lower than Apple's (48 dp button, 4 dp padding: 6 dp more). */
private val COVER_ROW_EXTRA = 6.dp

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
fun RoundAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit, enabled: Boolean = true, tint: Color = Color.White, size: androidx.compose.ui.unit.Dp = 52.dp) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size).pressScale(source).glass(CircleShape, strength = 0.8f),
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
            color = Color.White,
            textAlign = align,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(horizontal).semantics { heading() },
        )
    }
    if (!subtitle.isNullOrBlank()) {
        Text(
            subtitle,
            style = if (titleOnCover) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = colors.vibrant,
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
            color = Color.White.copy(alpha = 0.7f),
            textAlign = align,
            modifier = Modifier.align(horizontal).padding(top = 4.dp),
        )
    }
    Row(Modifier.align(horizontal).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = badges)
}

@Composable
fun PlayButton(onClick: () -> Unit, label: String = "Reproducir", enabled: Boolean = true, containerColor: Color = Color.White, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = Color.Black),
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
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White),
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
