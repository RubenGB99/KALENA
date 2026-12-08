package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
                // 3.6.50: 360 Reality Audio (Jorge's Housewife, MPEG-H 3D Audio at 48 kHz).
                QualityBadge(f("mpegh_3d_audio", null, 48_000, SpatialFormat.REALITY_360), PlayerUiState()) {}
            }
        }
        shot("badges")
    }

    /** 3.6.50: the swap frame by frame (Apple Music's, Jorge's video): Lossless out, 360 in, every 20 ms. */
    @Test fun swap() {
        assumeTrue(System.getProperty("shots") != null)
        fun f(codec: String, depth: Int?, rate: Int?, spatial: SpatialFormat = SpatialFormat.NONE) = FileAudioInfo(codec, codec, null, 900_000, depth, rate, 2, "stereo", spatial, null)
        var file by androidx.compose.runtime.mutableStateOf(f("flac", 16, 44_100))
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            androidx.compose.foundation.layout.Box(Modifier.padding(16.dp).size(220.dp, 40.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                com.rubengb.kalena.ui.components.QualitySwap(com.rubengb.kalena.domain.model.AudioQualityFormatter.tagText(file, null), file) { QualityBadge(it, PlayerUiState()) {} }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        file = f("mpegh_3d_audio", null, 48_000, SpatialFormat.REALITY_360)
        for (i in 0..18) {
            compose.mainClock.advanceTimeBy(20)
            shot("badge_swap_%02d".format(i))
        }
    }
}
