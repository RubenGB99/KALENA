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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
     * Albums as Apple Music (2.17.3, Rubén): on phones the cover fills the width and fades into
     * the page ([fadeTo]), with the title over its bottom, as the artist's page.
     */
    fullBleed: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) {
    val wide = LocalLayoutClass.current != LayoutClass.COMPACT
    if (fullBleed && !wide) {
        FullBleedHero(artwork, colors, title, subtitle, meta, onBack, localCover, placeholderIcon, onSubtitleClick, animateCover, badges, topActions, fadeTo, actions)
        return
    }
    // The name goes on the cover unless playlists show it «Solo debajo»; then it shows under it
    // as usual (on the cover it is never repeated under it here).
    val nameOnCover = titleOnCover && Sonora.visual.playlistNames.onCover
    Box(modifier.fillMaxWidth()) {
        ArtworkBackdrop(artwork, colors, height = if (wide) 400.dp else 520.dp, fadeTo = fadeTo, localPath = localCover)
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    IconButton(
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
                    art(Modifier.size(260.dp))
                    Spacer(Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        HeroTexts(title, subtitle, meta, onSubtitleClick, colors, TextAlign.Start, badges, nameOnCover)
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    art(Modifier.size(248.dp))
                    Spacer(Modifier.height(20.dp))
                    HeroTexts(title, subtitle, meta, onSubtitleClick, colors, TextAlign.Center, badges, nameOnCover)
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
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
    colors: ArtworkColors,
    title: String,
    subtitle: String?,
    meta: String?,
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
        Box(Modifier.fillMaxWidth().aspectRatio(1f).heightIn(max = 560.dp)) {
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
            // A little shade at the top for the buttons; the page's colour at the bottom, where
            // the title sits and the page begins.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.28f),
                        0.2f to Color.Transparent,
                        0.5f to Color.Transparent,
                        0.78f to fadeTo.copy(alpha = 0.75f),
                        1f to fadeTo,
                    )
                )
            )
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.pressScale(backSource, pressedScale = 0.92f).glass(CircleShape, strength = 0.8f),
                        interactionSource = backSource,
                    ) { BackArrowIcon(backSource, tint = Color.White) }
                }
                Spacer(Modifier.weight(1f))
                topActions()
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HeroTexts(title, subtitle, meta, onSubtitleClick, colors, TextAlign.Center, {}, false)
            }
        }
        Column(Modifier.fillMaxWidth().background(fadeTo).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = badges)
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                content = actions,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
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
) {
    val horizontal = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start
    if (titleOnCover) {
        // Shown on the cover; kept here only for TalkBack (the page's heading).
        Box(Modifier.semantics { heading(); text = AnnotatedString(title) })
    } else {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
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
fun PlayButton(onClick: () -> Unit, label: String = "Reproducir", enabled: Boolean = true, containerColor: Color = Color.White) {
    Button(
        onClick = onClick,
        enabled = enabled,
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
fun FavoriteIconButton(isFavorite: Boolean, onToggle: () -> Unit, tint: Color = Color.White) {
    // «Favoritos» off: no heart (the buttons beside it close up).
    if (!Sonora.visual.favorites) return
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    IconButton(onClick = onToggle, modifier = Modifier.pressScale(source).glass(CircleShape, strength = 0.8f), interactionSource = source) {
        FavoriteIcon(
            isFavorite = isFavorite,
            contentDescription = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
            tint = tint,
            activeTint = Sonora.colors.accent,
        )
    }
}
