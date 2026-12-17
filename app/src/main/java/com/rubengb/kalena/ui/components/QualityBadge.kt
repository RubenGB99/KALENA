package com.rubengb.kalena.ui.components

import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.R
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.StreamDelivery

/** What sits in the small square at the start of a quality tag. */
sealed interface TagLead {
    /** The official Hi-Res Audio logo (its one-colour version). */
    data object HiRes : TagLead
    /** The rings of 360 Reality Audio (one colour, as the other logos). */
    data object Reality360 : TagLead
    /** A disc: lossless, CD quality or so. */
    data object Disc : TagLead
    /** The format in a few letters (MP3, AAC…). */
    data class Letters(val text: String) : TagLead
    /** An icon (e.g. «Sin conexión»). */
    data class Symbol(val icon: ImageVector) : TagLead
    data object None : TagLead
}

/**
 * Kalena's quality tag, everywhere (Rubén's pictures of 15-oct): a thin pill, almost transparent
 * inside with a more visible edge; at its start a small square ([TagLead]) and then the text. In
 * [content] colour: white over covers and the player, the theme's text colour on sheets.
 */
@Composable
fun QualityPill(
    lead: TagLead,
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: Color = Color.White,
) {
    val material = com.rubengb.kalena.ui.theme.Sonora.visual.material
    // Material 3.8.0: the logos and words in the tonal pill's colour, the words in Google Sans Flex.
    @Suppress("NAME_SHADOWING")
    val content = if (material) MaterialTheme.colorScheme.onSecondaryContainer else content
    PillFrame(modifier, onClick, content, start = if (lead == TagLead.None) (if (material) 12.dp else 10.dp) else if (material) 9.dp else 6.dp) {
        val square = Modifier.size(CHIP).clip(RoundedCornerShape(3.dp))
        when (lead) {
            // The official logo, whole (Jorge: always the official images; Rubén: never cut), in its
            // one-colour version and in [content] colour like Dolby Atmos's (Rubén, 15-oct: white,
            // or black on light, instead of gold).
            TagLead.HiRes -> Icon(painterResource(R.drawable.ic_hires_audio), contentDescription = "Hi-Res Audio", tint = content, modifier = Modifier.size(CHIP))
            TagLead.Reality360 -> Icon(painterResource(R.drawable.ic_360_reality_audio), contentDescription = null, tint = content, modifier = Modifier.size(CHIP))
            TagLead.Disc -> Box(square.background(content.copy(alpha = CHIP_FILL))) {
                Canvas(Modifier.size(CHIP)) {
                    drawCircle(content, radius = size.minDimension * 0.31f, center = center, style = Stroke(size.minDimension * 0.1f))
                    drawCircle(content, radius = size.minDimension * 0.09f, center = center)
                }
            }
            is TagLead.Letters -> Box(square.background(content.copy(alpha = CHIP_FILL)), contentAlignment = Alignment.Center) {
                Text(
                    lead.text,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = TextUnit(6.5f, TextUnitType.Sp), letterSpacing = TextUnit.Unspecified),
                    fontWeight = FontWeight.Bold,
                    color = content,
                    maxLines = 1,
                )
            }
            is TagLead.Symbol -> Icon(lead.icon, contentDescription = null, tint = content, modifier = Modifier.size(CHIP - 2.dp))
            TagLead.None -> Unit
        }
        if (lead != TagLead.None) Spacer(Modifier.width(7.dp))
        Text(
            text,
            style = if (material) MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(600)) else MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = if (material) content else content.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The Dolby Atmos logo alone in the pill, in [content] colour (white, or black on light; never gold). */
@Composable
fun AtmosTag(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: Color = Color.White) {
    @Suppress("NAME_SHADOWING")
    val content = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) MaterialTheme.colorScheme.onSecondaryContainer else content
    PillFrame(modifier, onClick, content, start = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) 12.dp else 10.dp) {
        Box(Modifier.height(TAG_HEIGHT), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_dolby_atmos),
                contentDescription = "Dolby Atmos",
                tint = content,
                // Centred on its letters: the tail of the «y» hangs below them.
                modifier = Modifier
                    .offset(y = ATMOS_HEIGHT * ATMOS_DESCENDER / 2)
                    .height(ATMOS_HEIGHT)
                    .width(ATMOS_HEIGHT * ATMOS_ASPECT),
            )
        }
    }
}

/**
 * The quality tag of a file as it is played: the Hi-Res Audio logo and its resolution ("24 Bit /
 * 96 kHz") when Hi-Res, a disc and the resolution for other lossless files, the format for the rest,
 * the Dolby Atmos logo for Atmos. Nothing when the quality is not known.
 */
@Composable
fun QualityTag(
    file: FileAudioInfo?,
    delivery: StreamDelivery?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: Color = Color.White,
) {
    val text = AudioQualityFormatter.tagText(file, delivery) ?: return
    if (text == AudioQualityFormatter.DOLBY_ATMOS) {
        AtmosTag(modifier, onClick, content)
        return
    }
    val lead = when {
        text == AudioQualityFormatter.REALITY_360 -> TagLead.Reality360
        AudioQualityFormatter.tagIsHiRes(file, delivery) -> TagLead.HiRes
        else -> AudioQualityFormatter.tagChip(file, delivery)?.let { TagLead.Letters(it) } ?: TagLead.Disc
    }
    QualityPill(lead, text, modifier, onClick, content)
}

/**
 * Inmersivo's player (Rubén's reform, 26-oct): its pills of glass, a more visible frosted fill
 * (white ≈ 20 %) and no edge. The logos inside stay the official ones, whole and of one colour.
 */
val LocalGlassPills = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The glass pill's fill. */
internal const val GLASS_FILL = 0.2f

@Composable
private fun PillFrame(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    content: Color,
    start: androidx.compose.ui.unit.Dp,
    inside: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    // Material 3.8.0 (Rubén, 17-dic: «estilo Material pero manteniendo los logos»): a tonal pill, no
    // outline (the prototype's framed tag before); pressed, it squeezes and its corners tighten.
    val material = com.rubengb.kalena.ui.theme.Sonora.visual.material
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val press = if (material && onClick != null) com.rubengb.kalena.ui.material.pressAmount(source) else 0f
    val shape = if (material) RoundedCornerShape(14.dp - 6.dp * press) else RoundedCornerShape(50)
    val glass = LocalGlassPills.current
    Row(
        modifier = modifier
            .then(if (material) Modifier.squeeze(press, 0.94f) else Modifier)
            .clip(shape)
            .background(if (material) androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer else content.copy(alpha = if (glass) GLASS_FILL else TAG_FILL))
            .then(
                when {
                    material -> Modifier
                    glass -> Modifier
                    else -> Modifier.border(1.dp, content.copy(alpha = TAG_EDGE), shape)
                },
            )
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = if (material) androidx.compose.material3.ripple() else androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClickLabel = "Ver detalles de calidad", onClick = onClick) else Modifier)
            .height(if (material) 28.dp else TAG_HEIGHT)
            // Far enough in that the square sits clear of the pill's rounded end.
            .padding(start = start, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = inside,
    )
}

/** The tag: this tall, almost transparent inside, its edge more visible (Rubén's pictures). */
private val TAG_HEIGHT = 24.dp

/** How tall the quality pills are (the player keeps their room before they come). */
val QUALITY_PILL_HEIGHT = TAG_HEIGHT
private const val TAG_FILL = 0.07f
private const val TAG_EDGE = 0.22f
/** The square at the start of the tag, and how much it is filled. */
private val CHIP = 16.dp
private const val CHIP_FILL = 0.22f

private val ATMOS_HEIGHT = 12.dp

/** Width / height of the Dolby Atmos logo (its drawable's viewport). */
private const val ATMOS_ASPECT = 3778f / 537f

/** Part of the logo's height below the letters (the tail of the «y»: rows 413–537 of 537). */
private const val ATMOS_DESCENDER = 124f / 537f

/**
 * The quality tag changing with the song as Apple Music's (Jorge's video, 8-dic, measured frame by
 * frame at 30 fps): the old one goes in about 130 ms, fading, blurring and shrinking a little
 * towards its centre; nothing while the new song's file is not known; the new one comes in about
 * 170 ms, from blurred and faint to sharp. [key] is what the tag says: the same tag from one song
 * to the next does not move. [value] is what draws it, kept until the old one has gone.
 */
@Composable
fun <V> QualitySwap(key: Any?, value: V, modifier: Modifier = Modifier, content: @Composable (V) -> Unit) {
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    var shownKey by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(key) }
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(value) }
    val seen = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    // Only the old one shrinks; the new one comes at its size (the video).
    var leaving by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val latest by androidx.compose.runtime.rememberUpdatedState(value)
    androidx.compose.runtime.LaunchedEffect(key) {
        // Back to the tag shown (A, nothing, A again before it had gone): it comes back whole.
        if (key == shownKey) {
            leaving = false
            if (seen.value < 1f) seen.animateTo(1f, androidx.compose.animation.core.tween(SWAP_IN_MS, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            return@LaunchedEffect
        }
        if (reduce) { shownKey = key; shown = latest; seen.snapTo(1f); return@LaunchedEffect }
        if (shownKey != null) {
            leaving = true
            seen.animateTo(0f, androidx.compose.animation.core.tween(SWAP_OUT_MS, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        }
        leaving = false
        shownKey = key
        shown = latest
        if (key != null) {
            seen.snapTo(0f)
            seen.animateTo(1f, androidx.compose.animation.core.tween(SWAP_IN_MS, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
        }
    }
    if (shownKey == null) return
    Box(
        modifier
            .swapLayer({ seen.value }, { leaving })
            .then(if (seen.value < 1f) Modifier.blur(SWAP_BLUR * (1f - seen.value), androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier),
    ) {
        // The same tag with fresher data draws it at once (no animation).
        content(if (key == shownKey) value else shown)
    }
}

/** Fading with a little shrink towards the centre while it goes (0.9 at the end, as the video). */
private fun Modifier.swapLayer(seen: () -> Float, leaving: () -> Boolean): Modifier = this.then(
    Modifier.graphicsLayer {
        val v = seen()
        alpha = v
        val k = if (leaving()) 1f - SWAP_SHRINK * (1f - v) else 1f
        scaleX = k
        scaleY = k
    },
)

private const val SWAP_OUT_MS = 130
private const val SWAP_IN_MS = 170
private const val SWAP_SHRINK = 0.1f
private val SWAP_BLUR = 6.dp
