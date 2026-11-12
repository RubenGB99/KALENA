package com.rubengb.kalena.ui.navigation

import org.robolectric.annotation.Config

/**
 * [CardCoverShots] on a tablet held sideways, laid out as Kalena does there (Rubén, 12-nov, 02:37:
 * «¿en tablet está todo bien adaptado?»; the video of the cover flying from two places was on his
 * tablet).
 */
@Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CardCoverTabletShots : CardCoverShots() {
    override val layoutClass = LayoutClass.EXPANDED
}
