package com.rubengb.kalena.ui.theme

/**
 * Rubén, 16-dic: «muéstrame vídeo de cómo funcionarían las nuevas vs las viejas». A trial of
 * Material 3 Expressive's springs ([androidx.compose.material3.MotionScheme.expressive]) for
 * Kalena's own motions (the player opening and closing, the ⋮ menus), off: only the shots turn it
 * on, to film both. Nothing in the app changes until he chooses.
 */
internal object MotionTrial {
    @Volatile var expressive = false

    /** Material 3 Expressive's default spatial spring (damping 0.8, stiffness 380): the player's card. */
    fun <T> defaultSpatial() = androidx.compose.animation.core.spring<T>(dampingRatio = 0.8f, stiffness = 380f)

    /** Its fast spatial spring (0.6, 800): small things, a menu growing. */
    fun <T> fastSpatial() = androidx.compose.animation.core.spring<T>(dampingRatio = 0.6f, stiffness = 800f)

    /** Its fast effects spring (1, 3800): fades. */
    fun <T> fastEffects() = androidx.compose.animation.core.spring<T>(dampingRatio = 1f, stiffness = 3800f)
}
