package com.rubengb.kalena.ui.material

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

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
    /** The play button's corners, opening and closing small things. [APK] */
    fun <T> springSnappy(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    /** The cover's scale in pause, the width of the content. [APK] */
    fun <T> springSoft(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.spatial()
    /** Scale while a button is held. [APK] */
    fun <T> springPress(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    /** The side rail's width (tablet). [APK] */
    fun <T> springRail(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.spatial()
    /** Previous / next bouncing on a skip. [APK] */
    fun <T> springBounce(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    /** Opening the player from the mini: response 0.40 s, damping 0.88. [APK] + [VÍDEO] (error 0.004) */
    fun <T> springSheet(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.spatial()
    /** Letting go after holding the cover. [APK] */
    fun <T> springTilt(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.spatial()
    /** The corners of toggle buttons (13 ↔ 19 dp). [APK] */
    fun <T> springToggle(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    /** Squash while a pill or bar is pressed (scale 0.92 or 1.035), in and out. [APK] */
    fun <T> springSquishIn(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    fun <T> springSquishOut(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.fastSpatial()
    /** The bar's selected-tab indicator sliding between tabs: over-damped, 50 % at 60 ms, 95 % at 320. [VÍDEO] */
    fun <T> springIndicator(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.spatial()

    /** Entrances. [APK] */
    val EaseEmphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** Changes of state. [APK] */
    val EaseStandard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** Turning the cover over. [APK] */
    val EaseFlip = CubicBezierEasing(0.35f, 0f, 0.15f, 1f)

    /** The whole bottom area's height. [APK] */
    fun <T> tweenBarHeight(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.spatial()
    /** The top blur of the album and artist pages coming in. [APK] */
    fun <T> tweenTopBlur(): SpringSpec<T> = com.rubengb.kalena.ui.theme.Expressive.effects()
    /** The mini's progress line: 150 ms, 300 from nothing. [APK] */
    fun <T> tweenProgress(fromZero: Boolean): TweenSpec<T> = tween(if (fromZero) 300 else 150)

    /** (2π / 0.40)². */
    const val SHEET_STIFFNESS = 246.7f
}
