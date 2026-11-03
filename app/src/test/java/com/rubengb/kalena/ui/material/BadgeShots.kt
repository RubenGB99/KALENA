package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.player.PlayerUiState
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The player's quality badge with the official Dolby Atmos and Hi-Res logos. */
class BadgeShots : MaterialShots() {
    @Test fun badges() {
        assumeTrue(System.getProperty("shots") != null)
        fun f(codec: String, depth: Int?, rate: Int?, spatial: SpatialFormat = SpatialFormat.NONE) = FileAudioInfo(codec, codec, null, 900_000, depth, rate, 2, "stereo", spatial, null)
        setMaterial(0xFFE91E63.toInt()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                QualityBadge(f("eac3", 16, 48_000, SpatialFormat.DOLBY_ATMOS), PlayerUiState()) {}
                QualityBadge(f("flac", 24, 96_000), PlayerUiState()) {}
                QualityBadge(f("flac", 16, 44_100), PlayerUiState()) {}
                QualityBadge(f("mp3", null, 44_100), PlayerUiState()) {}
            }
        }
        shot("badges")
    }
}
