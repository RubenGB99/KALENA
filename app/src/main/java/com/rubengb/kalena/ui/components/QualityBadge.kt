package com.rubengb.kalena.ui.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val shape = RoundedCornerShape(50)
    PillFrame(modifier, onClick, content, start = if (lead == TagLead.None) 10.dp else 6.dp) {
        val square = Modifier.size(CHIP).clip(RoundedCornerShape(3.dp))
        when (lead) {
            // The official logo, whole (Jorge: always the official images; Rubén: never cut), in its
            // one-colour version and in [content] colour like Dolby Atmos's (Rubén, 15-oct: white,
            // or black on light, instead of gold).
            TagLead.HiRes -> Icon(painterResource(R.drawable.ic_hires_audio), contentDescription = "Hi-Res Audio", tint = content, modifier = Modifier.size(CHIP))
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
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = content.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The Dolby Atmos logo alone in the pill, in [content] colour (white, or black on light; never gold). */
@Composable
fun AtmosTag(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: Color = Color.White) {
    PillFrame(modifier, onClick, content, start = 10.dp) {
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
    // Material (prototype): a small framed tag (corners 8), no fill, the scheme's outline.
    val material = com.rubengb.kalena.ui.theme.Sonora.visual.material
    val shape = if (material) RoundedCornerShape(8.dp) else RoundedCornerShape(50)
    val glass = LocalGlassPills.current
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (material) Color.Transparent else content.copy(alpha = if (glass) GLASS_FILL else TAG_FILL))
            .then(
                when {
                    material -> Modifier.border(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant, shape)
                    glass -> Modifier
                    else -> Modifier.border(1.dp, content.copy(alpha = TAG_EDGE), shape)
                },
            )
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Ver detalles de calidad", onClick = onClick) else Modifier)
            .height(TAG_HEIGHT)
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
