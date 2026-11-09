package com.rubengb.kalena.ui.components

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.R

/**
 * Android's launch logo in the colour of the palette in use (Jorge's list of 8-nov: «modificar el
 * icono para que vaya acorde a la paleta, así evitamos el salto raro de color»). The launch screen
 * cannot be drawn by the app, so there is one per palette (Theme.Kalena.Splash.*): while Kalena runs
 * it picks the one nearest to its colour (Galaxy's accent, Material's primary) for the next launches
 * (SplashScreen.setSplashScreenTheme, Android 13+), and remembers it, so the opening starts from
 * that very colour. Android 12 and earlier keep Kalena's teal.
 */
object SplashTint {
    private class Tint(val key: String, val colour: Color, val style: Int)

    private val TINTS = listOf(
        Tint("kalena", Color(0xFF3D7F7E), R.style.Theme_Kalena_Splash_Kalena),
        Tint("sunset", Color(0xFFFF4F7B), R.style.Theme_Kalena_Splash_Sunset),
        Tint("aurora", Color(0xFF34D399), R.style.Theme_Kalena_Splash_Aurora),
        Tint("ocean", Color(0xFF3B82F6), R.style.Theme_Kalena_Splash_Ocean),
        Tint("violet", Color(0xFFA855F7), R.style.Theme_Kalena_Splash_Violet),
        Tint("amber", Color(0xFFFFB020), R.style.Theme_Kalena_Splash_Amber),
        Tint("lime", Color(0xFF84CC16), R.style.Theme_Kalena_Splash_Lime),
        Tint("cherry", Color(0xFFEF4444), R.style.Theme_Kalena_Splash_Cherry),
        Tint("graphite", Color(0xFFD4D4DC), R.style.Theme_Kalena_Splash_Graphite),
    )
    private const val PREFS = "kalena_splash"
    private const val KEY = "tint"

    private fun saved(context: Context): Tint {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return TINTS[0]
        val key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return TINTS.firstOrNull { it.key == key } ?: TINTS[0]
    }

    /** The colour Android's launch logo had this time (the opening starts from it). */
    fun launchColour(context: Context): Color = saved(context).colour

    /** Kalena's colour is [colour] now: the next launches show the logo in the nearest palette's. */
    fun follow(activity: Activity, colour: Color) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val near = TINTS.minBy { distance(it.colour, colour) }
        if (near.key == saved(activity).key) return
        runCatching { activity.splashScreen.setSplashScreenTheme(near.style) }.onSuccess {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, near.key).apply()
        }
    }

    /** How far apart two colours look (redmean, good enough to tell the palettes apart). */
    private fun distance(a: Color, b: Color): Float {
        val r = (a.red + b.red) / 2f
        val dr = a.red - b.red; val dg = a.green - b.green; val db = a.blue - b.blue
        return (2 + r) * dr * dr + 4 * dg * dg + (3 - r) * db * db
    }
}
