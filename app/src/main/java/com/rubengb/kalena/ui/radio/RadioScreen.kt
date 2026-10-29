package com.rubengb.kalena.ui.radio

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.MessageState
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsCategory
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Radio (Jorge's list of 26-oct): only the stations added in Ajustes → Radio, as logo and name,
 * in their order. One tap and it sounds; previous and next in the player change station. No
 * searching here: that is in Ajustes → Radio.
 */
@Composable
fun RadioScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    val player by container.player.localState.collectAsStateWithLifecycle()
    // The list of Kalena's stations; the first time, the ones of the start are added.
    var seeding by remember { mutableStateOf(stations.isEmpty()) }
    LaunchedEffect(Unit) {
        container.radio.refresh()
        seeding = false
    }
    val openSettings = { navigator.openSettings(SettingsCategory.RADIO.name) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Radio",
                style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, "Radio"),
                color = Sonora.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (stations.isNotEmpty()) {
                com.rubengb.kalena.ui.components.IconButton(onClick = openSettings) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar emisoras", tint = Sonora.colors.textSecondary)
                }
            }
        }
        when {
            stations.isEmpty() && seeding -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Sonora.colors.accent)
            }
            stations.isEmpty() -> MessageState(
                Icons.Rounded.Radio,
                "Sin emisoras",
                "Añade emisoras desde Ajustes → Radio.",
                "Ir a Ajustes → Radio",
                openSettings,
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(stations, key = { _, s -> s.uuid }) { index, station ->
                    val current = player.current?.id == Radio.PREFIX + station.uuid
                    StationCard(station, current, current && player.isPlaying) {
                        container.player.playRadio(stations, index)
                    }
                }
                item(key = "note", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Emisoras de Radio Browser. Anterior y siguiente cambian de emisora.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StationCard(station: RadioStation, current: Boolean, playing: Boolean, onClick: () -> Unit) {
    val colors = Sonora.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Escuchar", onClick = onClick)
            .semantics(mergeDescendants = true) {},
    ) {
        Box {
            StationLogo(
                station,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .then(if (current) Modifier.border(3.dp, colors.accent, KalenaShapes.art) else Modifier),
                ArtSize.LARGE,
            )
            if (playing) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = "Sonando",
                    tint = colors.accent,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            station.shownName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (current) colors.accent else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (current) {
            Text(Radio.LIVE, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1)
        }
    }
}

/** A station's logo (its own, from Radio Browser), or a radio when it has none. */
@Composable
internal fun StationLogo(station: RadioStation, modifier: Modifier, size: ArtSize = ArtSize.SMALL) {
    Artwork(
        ref = Radio.song(station).artwork,
        contentDescription = null,
        modifier = modifier,
        size = size,
        shape = KalenaShapes.art,
        placeholderIcon = Icons.Rounded.Radio,
    )
}
