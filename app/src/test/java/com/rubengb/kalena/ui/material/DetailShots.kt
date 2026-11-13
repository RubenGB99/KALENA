package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Column
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The album / artist / playlist header in style Material. */
open class DetailShots : MaterialShots() {
    @Test fun albumHeader() {
        assumeTrue(System.getProperty("shots") != null)
        setMaterial(0xFFE91E63.toInt()) {
            Column {
                com.rubengb.kalena.ui.components.DetailHero(
                    artwork = null, colors = com.rubengb.kalena.ui.theme.ArtworkColors.Default, title = "Romance", subtitle = "Camila Cabello",
                    meta = "Álbum · 2019 · 14 canciones", onBack = {},
                ) {
                    com.rubengb.kalena.ui.components.PlayButton(onClick = {})
                    com.rubengb.kalena.ui.components.ShuffleButton(onClick = {})
                }
            }
        }
        compose.waitForIdle()
        shot("album_header")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class DetailShotsTablet : DetailShots() {
    override val tablet = true
}
