package com.rubengb.kalena.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * Inmersivo's design language (Rubén's reform of 27-oct: «la estética One UI y la portada circular
 * del mini son un poco del pasado»). Every time, curve, scale and radius of the reform is here, so
 * they can be tuned in one place and the rest of Inmersivo (phase 2) can use them. Only Inmersivo
 * reads these: Galaxy keeps its own values (Jorge's rule of 16-oct).
 *
 * Springs follow iOS (WWDC23 «Animate with springs»): a spring is described by its duration
 * (response) and bounce; Compose's stiffness is (2π / response)² and its damping ratio 1 − bounce.
 * Apple's `.smooth` (0.5 s, no bounce) is the default here: critically damped, nothing overshoots.
 */
object ImmersiveMotion {
    /** iOS `.smooth`: response 0.5 s, bounce 0 → (2π / 0.5)² ≈ 158. */
    const val SMOOTH_STIFFNESS = 158f

    /** A quicker spring for small things (response 0.35 s, bounce 0 → (2π / 0.35)² ≈ 322). */
    const val QUICK_STIFFNESS = 322f

    fun <T> smooth(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1f, stiffness = SMOOTH_STIFFNESS, visibilityThreshold = visibilityThreshold)

    fun <T> quick(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1f, stiffness = QUICK_STIFFNESS, visibilityThreshold = visibilityThreshold)

    /** iOS's ease-in-out (UIView.AnimationCurve.easeInOut): fades and dissolves. */
    val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    /** iOS's ease-out: things settling (a fade ending, a pill opening). */
    val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

    // ── Cover (§3) ──────────────────────────────────────────────────────────────────────────────
    /** Change of song: the cover leaving grows to this and fades… */
    const val COVER_OUT_SCALE = 1.08f

    /** …while the new one comes from this to 1. */
    const val COVER_IN_SCALE = 0.94f

    /** How long the dissolve between two covers takes. */
    const val COVER_CHANGE_MS = 420

    /** The new cover is fully opaque by this share of the dissolve (it never shows a hole). */
    const val COVER_IN_OPAQUE_AT = 0.6f

    /** Paused, the cover sinks to this… */
    const val PAUSED_SCALE = 0.97f

    /** …and keeps this much of its shadow. */
    const val PAUSED_SHADOW = 0.1f

    // ── Title and artist (§4) ───────────────────────────────────────────────────────────────────
    /** The old texts fade out in this… */
    const val TEXT_OUT_MS = 180

    /** …and the new title fades in, starting this much later… */
    const val TEXT_IN_DELAY = 120
    const val TEXT_IN_MS = 300

    /** …and the artist this much after the title. */
    const val ARTIST_DELAY = 60

    // ── Background (§2) ─────────────────────────────────────────────────────────────────────────
    /** The background of the next song comes in with this long fade. */
    const val BACKDROP_CHANGE_MS = 1_200

    /** On pause the background's drift brakes over this, and gets going again over [BACKDROP_START_MS]. */
    const val BACKDROP_BRAKE_MS = 1_800
    const val BACKDROP_START_MS = 1_200

    /** «Reducir movimiento»: a short fade instead of anything that moves or scales. */
    const val CALM_FADE_MS = 160

    // ── Progress bar and controls (§5) ──────────────────────────────────────────────────────────
    /** A pressed button shrinks to this… */
    const val PRESS_SCALE = 0.9f

    /** …while a see-through circle lights up behind it in this and fades in [FLASH_OUT_MS] when let go. */
    const val FLASH_IN_MS = 90
    const val FLASH_OUT_MS = 320

    /** How lit that circle is at most. */
    const val FLASH_ALPHA = 0.16f

    /** Play/pause: how long its symbol takes to morph into the other. */
    const val PLAY_MORPH_MS = 300

    /** The glass box of what is on (shuffle, repeat, lyrics, queue) comes in from this scale. */
    const val GLASS_BOX_FROM = 0.8f

    // ── Bottom row (§6) ─────────────────────────────────────────────────────────────────────────
    /** The output's name fades in over this, sliding in this far (dp). */
    const val OUTPUT_NAME_MS = 220
    const val OUTPUT_NAME_SHIFT = 6
}

/** Inmersivo's shapes and sizes (the reform's radii; [KalenaShapes] keeps the rest of Kalena's). */
object ImmersiveShapes {
    /** The mini-player's glass (§9). */
    val MINI_RADIUS = 14.dp

    /** The glass box behind what is on (shuffle, repeat, lyrics, queue). */
    val GLASS_BOX_RADIUS = 12.dp
    val GLASS_BOX_SIZE = 40.dp

    /** How white the frosted glass of the player's boxes and pills is (over the blurred cover). */
    const val GLASS_FILL = 0.18f

    /** The progress bar: thin at rest, thick while touched (§5)… */
    val BAR_THIN = 4.dp
    val BAR_THICK = 12.dp

    /** …stretching this much to each side, while the times move aside by [TIMES_SHIFT]. */
    val BAR_STRETCH = 6.dp
    val TIMES_SHIFT = 4.dp

    /** The part still to play: see-through white. */
    const val BAR_REST_ALPHA = 0.28f

    /** The bar's times: this see-through at rest, white while touched. */
    const val TIMES_ALPHA = 0.6f

    /** The player's buttons: the icons of previous / next and play / pause, and their touch targets. */
    val SKIP_ICON = 40.dp
    val SKIP_TOUCH = 64.dp
    val PLAY_ICON = 52.dp
    val PLAY_TOUCH = 76.dp

    /** Every icon of the bottom row (§6), the same size. */
    val ROW_ICON = 24.dp

    /** The output's glass pill. */
    val OUTPUT_PILL_HEIGHT = 32.dp
}

/** Inmersivo's player layout on a phone (§1): every gap is a share of the player's height. */
object ImmersiveLayout {
    /**
     * Each extra gap between the player's parts, added to their own margins (≈ 10 dp on an 844 dp
     * phone, ≈ 8 dp on a 640 dp one). On a short phone the cover gives way, never the controls.
     */
    const val GAP = 0.012f

    /** The background's vignette: how dark the corners get, and where the darkening starts (share of the radius). */
    const val VIGNETTE_ALPHA = 0.55f
    const val VIGNETTE_START = 0.45f
}
