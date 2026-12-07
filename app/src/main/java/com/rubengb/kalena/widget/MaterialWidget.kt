package com.rubengb.kalena.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rubengb.kalena.R
import com.rubengb.kalena.ui.material.CoverScheme

/**
 * The home-screen widget in style Material (prototype of 2-nov, «fondo de color», Rubén): the
 * cover's Material scheme — its primary container behind, the text in its colour, play in primary
 * always a pill (3.6.45, as the player's group), previous and
 * next tonal —, Android's 28 corners and the K and texts white / grey (3.6.45). The same sizes, contents and touches as
 * Galaxy's; only how it looks changes. Widgets cannot move, so no animations.
 */
internal object MaterialWidget {
    /** The scheme's colours the widget uses, from the cover saved for it (null: nothing played yet). */
    data class Colours(val bg: Color, val text: Color, val soft: Color, val primary: Color, val onPrimary: Color, val tonal: Color)

    fun colours(context: Context): Colours {
        val cover = WidgetStore.bitmap(WidgetStore.coverFile(context))
        val seed = cover?.let { runCatching { CoverScheme.seedOf(it) }.getOrNull() }
        val s = CoverScheme.dynamicScheme(seed, vivid = false)
        // No cover yet: the grey scheme's container is light grey, and the texts are white since
        // 3.6.45 (Jorge), so a dark grey behind and white buttons' tones (independent review).
        if (seed == null) {
            val white = Color.White
            return Colours(Color(s.surfaceContainerHigh), white, white.copy(alpha = 0.75f), Color(s.primary), Color(s.onPrimary), white.copy(alpha = 0.14f))
        }
        val on = Color(s.onPrimaryContainer)
        return Colours(Color(s.primaryContainer), on, on.copy(alpha = 0.75f), Color(s.primary), Color(s.onPrimary), on.copy(alpha = 0.14f))
    }
}
