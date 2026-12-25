package com.rubengb.kalena.ui

import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import com.rubengb.kalena.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Compose 1.13 plays Android's click on every touch unless the view says no: Kalena's say no (3.14.6). */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(application = android.app.Application::class, sdk = [34])
class TouchSoundTest {
    private fun views(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { views(g.getChildAt(it)) } } ?: emptyList())

    @Test fun touchesMakeNoSound() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java)
        c.get().setTheme(R.style.Theme_Kalena)
        c.setup()
        c.get().setContent { Box {} }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val compose = views(c.get().window.decorView).filter { it.javaClass.name.startsWith("androidx.compose.ui.platform") }
        assertTrue("there is Compose in it", compose.isNotEmpty())
        compose.forEach { assertFalse(it.javaClass.name, it.isSoundEffectsEnabled) }
        assertFalse(View(ContextThemeWrapper(c.get(), R.style.Theme_Kalena), null).isSoundEffectsEnabled)
    }
}
