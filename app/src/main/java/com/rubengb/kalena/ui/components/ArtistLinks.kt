package com.rubengb.kalena.ui.components

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.Sonora

/**
 * The artists of a song as in Spotify: each name opens its own artist page (not only the first
 * one). Names Jellyfin does not know as an artist are plain text. [fallback] is shown when the
 * song has no artists (the album artist, for instance).
 */
@Composable
fun ArtistLinksText(
    artists: List<ArtistRef>,
    fallback: String,
    style: TextStyle,
    color: Color,
    onArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    /** One line that moves when it does not fit (Galaxy, 22-oct, G8). */
    marquee: Boolean = false,
) {
    val text = remember(artists, fallback, onArtist) {
        buildAnnotatedString {
            if (artists.isEmpty()) append(fallback)
            artists.forEachIndexed { i, artist ->
                if (i > 0) append(", ")
                val id = artist.id
                if (id == null) {
                    append(artist.name)
                } else {
                    // No underline when pressed (Rubén, 15-oct). Its own plain style: without one,
                    // Material (since Compose 1.12) paints links in the accent colour and underlined.
                    val link = LinkAnnotation.Clickable(tag = id, styles = PlainLink) { onArtist(id) }
                    withLink(link) { append(artist.name) }
                }
            }
        }
    }
    if (marquee) MarqueeText(text, style, color, modifier)
    else Text(text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/**
 * The player's artist line (Jorge, 10-nov, Material and Galaxy): a touch goes to the artist's page,
 * or, with several, opens a short list to choose which. Artists without a page are not offered.
 */
@Composable
fun PlayerArtistLine(
    artists: List<ArtistRef>,
    fallback: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    marquee: Boolean = true,
) {
    val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
    val withPages = artists.withPages()
    var picking by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (picking) ArtistPickerSheet(withPages, onPick = { id -> picking = false; navigator.openArtist(id) }, onDismiss = { picking = false })
    val text = artists.joinToString(", ") { it.name }.ifBlank { fallback }
    val tap = when {
        withPages.size == 1 -> Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Ir al artista") { navigator.openArtist(withPages.first().id!!) }
        withPages.size > 1 -> Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Elegir artista") { picking = true }
        else -> Modifier
    }
    if (marquee) MarqueeText(text, style, color, modifier, textModifier = tap)
    else Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier.then(tap))
}

/** A link that looks like the text around it, also when focused, hovered or pressed. */
private val PlainLink = TextLinkStyles(style = SpanStyle(), focusedStyle = SpanStyle(), hoveredStyle = SpanStyle(), pressedStyle = SpanStyle())

/** The artists of a song (or album) that have a page in Jellyfin. */
fun List<ArtistRef>.withPages(): List<ArtistRef> = filter { it.id != null }.distinctBy { it.id }

/**
 * «Ir al artista» when there are several: a short list to choose which one, each with its photo,
 * in the frosted sheet of the rest of Kalena.
 */
@Composable
fun ArtistPickerSheet(artists: List<ArtistRef>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    // Material: no header over its own «Artistas» (Rubén, 11-nov, 00:18: «aquí eliminar esto»).
    KalenaSheet(onDismiss, if (Sonora.visual.material) null else SheetHeader.Plain(Icons.Rounded.Person, "Artistas", "Elige a cuál ir")) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            if (!LocalSheetTinted.current) Text(
                "Artistas",
                style = MaterialTheme.typography.titleLarge,
                color = Sonora.colors.textPrimary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            artists.withPages().forEach { artist ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clickable(role = Role.Button) { onPick(artist.id!!) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(
                        ref = ArtworkRef(artist.id!!, null),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        size = ArtSize.SMALL,
                        shape = CircleShape,
                        placeholderIcon = Icons.Rounded.Person,
                        monogram = artist.name,
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(artist.name, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
