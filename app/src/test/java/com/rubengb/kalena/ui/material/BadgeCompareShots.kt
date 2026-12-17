package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.player.PlayerUiState
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Rubén, 17-dic: the quality tags (player and pages) in Material, with their logos, before and after. */
class BadgeCompareShots : MaterialShots() {
    @Test fun tags() {
        assumeTrue(System.getProperty("shots") != null)
        fun f(codec: String, depth: Int?, rate: Int?, spatial: SpatialFormat = SpatialFormat.NONE) = FileAudioInfo(codec, codec, null, 900_000, depth, rate, 2, "stereo", spatial, null)
        val files = listOf(f("flac", 24, 48_000), f("flac", 16, 44_100), f("eac3", 16, 48_000, SpatialFormat.DOLBY_ATMOS), f("mpegh_3d_audio", null, 48_000, SpatialFormat.REALITY_360), f("mp3", null, 44_100))
        setMaterial(0xFFB4635A.toInt()) {
            Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Reproductor", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    files.forEach { QualityBadge(it, PlayerUiState()) {} }
                }
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Álbum y canción", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    files.forEach { com.rubengb.kalena.ui.components.QualityTag(it, null) }
                }
            }
        }
        shot("badge_compare")
    }
}
