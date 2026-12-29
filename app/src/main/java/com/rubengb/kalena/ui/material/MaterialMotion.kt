package com.rubengb.kalena.ui.material

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * The motion table of Rubén's brief of 15-nov («Material inspirado en Cider», section 1): every
 * animation of the new Material names one of these. [APK]: read from Cider's code, exact.
 * [VÍDEO]: measured frame by frame on 120 Hz recordings (± 8 ms). Springs as Compose's
 * `spring(dampingRatio, stiffness)`; a «response» r is a stiffness of (2π / r)².
 */
// Rubén, 16-dic («toda la experiencia Material nueva, hasta las animaciones de todo»): the springs
// of Cider are now Material 3 Expressive's ([com.rubengb.kalena.ui.theme.Expressive]): spatial for
// what moves or changes shape, effects for colour. The names stay (they say what each is for).
object MaterialMotion {
    /** Every change of colour: background, accent, icons, the bar's tint. [APK] */
    fun <T> springColor(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.effects()
    /** Squash while a pill or bar is pressed (scale 0.92 or 1.035), in and out. [APK] */
    fun <T> springSquishIn(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    fun <T> springSquishOut(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    /** The bar's selected-tab indicator sliding between tabs: over-damped, 50 % at 60 ms, 95 % at 320. [VÍDEO] */
    fun <T> springIndicator(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.spatial()
}
