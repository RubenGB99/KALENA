package com.rubengb.kalena.ui.identify

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icon of «Identificar canción»: a music note with a sound wave at each side (it replaces the
 * ear). Drawn in black like any icon; [androidx.compose.material3.Icon] tints it.
 */
val IdentifyIcon: ImageVector by lazy {
    ImageVector.Builder(name = "KalenaIdentify", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        // Material's rounded music note, a little smaller and centred.
        .addGroup(name = "note", scaleX = 0.66f, scaleY = 0.66f, pivotX = 12f, pivotY = 12f)
        .addPath(
            pathData = addPathNodes("M12 5v8.55c-0.94-0.54-2.1-0.75-3.33-0.32-1.34 0.48-2.37 1.67-2.61 3.07-0.46 2.74 1.86 5.08 4.59 4.65 1.96-0.31 3.35-2.11 3.35-4.1V7h2c1.1 0 2-0.9 2-2s-0.9-2-2-2h-2c-1.1 0-2 0.9-2 2z"),
            fill = SolidColor(Color.Black),
        )
        .clearGroup()
        // One wave at each side.
        .addPath(
            pathData = addPathNodes("M5.6 7.2 Q3 12 5.6 16.8"),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        )
        .addPath(
            pathData = addPathNodes("M18.4 7.2 Q21 12 18.4 16.8"),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        )
        .build()
}
