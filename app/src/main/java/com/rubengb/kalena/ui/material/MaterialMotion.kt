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
object MaterialMotion {
    /** Every change of colour: background, accent, icons, the bar's tint. [APK] */
    fun <T> springColor(): SpringSpec<T> = spring(1.0f, 800f)
    /** The play button's corners, opening and closing small things. [APK] */
    fun <T> springSnappy(): SpringSpec<T> = spring(0.9f, 700f)
    /** The cover's scale in pause, the width of the content. [APK] */
    fun <T> springSoft(): SpringSpec<T> = spring(0.9f, 300f)
    /** Scale while a button is held. [APK] */
    fun <T> springPress(): SpringSpec<T> = spring(0.9f, 1400f)
    /** The side rail's width (tablet). [APK] */
    fun <T> springRail(): SpringSpec<T> = spring(0.9f, 600f)
    /** Previous / next bouncing on a skip. [APK] */
    fun <T> springBounce(): SpringSpec<T> = spring(0.4f, 700f)
    /** Opening the player from the mini: response 0.40 s, damping 0.88. [APK] + [VÍDEO] (error 0.004) */
    fun <T> springSheet(): SpringSpec<T> = spring(0.88f, SHEET_STIFFNESS)
    /** Letting go after holding the cover. [APK] */
    fun <T> springTilt(): SpringSpec<T> = spring(0.68f, 850f)
    /** The corners of toggle buttons (13 ↔ 19 dp). [APK] */
    fun <T> springToggle(): SpringSpec<T> = spring(0.58f, 420f)
    /** Squash while a pill or bar is pressed (scale 0.92 or 1.035), in and out. [APK] */
    fun <T> springSquishIn(): SpringSpec<T> = spring(1.0f, 2200f)
    fun <T> springSquishOut(): SpringSpec<T> = spring(0.45f, 600f)
    /** The bar's selected-tab indicator sliding between tabs: over-damped, 50 % at 60 ms, 95 % at 320. [VÍDEO] */
    fun <T> springIndicator(): SpringSpec<T> = spring(1.0f, 1124f)

    /** Entrances. [APK] */
    val EaseEmphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** Changes of state. [APK] */
    val EaseStandard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** Turning the cover over. [APK] */
    val EaseFlip = CubicBezierEasing(0.35f, 0f, 0.15f, 1f)

    /** The whole bottom area's height. [APK] */
    fun <T> tweenBarHeight(): TweenSpec<T> = tween(350, easing = FastOutSlowInEasing)
    /** The top blur of the album and artist pages coming in. [APK] */
    fun <T> tweenTopBlur(): TweenSpec<T> = tween(300)
    /** The mini's progress line: 150 ms, 300 from nothing. [APK] */
    fun <T> tweenProgress(fromZero: Boolean): TweenSpec<T> = tween(if (fromZero) 300 else 150)

    /** (2π / 0.40)². */
    const val SHEET_STIFFNESS = 246.7f
}
