package com.rubengb.kalena.widget

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 3.6.35, for Jorge: the widget at the sizes of his video (6-dic) in Galaxy and Material —
 * small, small and taller, wide and short, wide and medium, big, and tall and narrow — over a
 * wallpaper-like background. Drawn as Android draws a widget (the RemoteViews it becomes).
 */
@OptIn(androidx.glance.ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w400dp-h820dp-xxhdpi")
class WidgetShots {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private class TestWidget(val style: WidgetStyle) : GlanceAppWidget() {
        override val sizeMode = SizeMode.Exact
        override suspend fun provideGlance(context: Context, id: GlanceId) {
            provideContent {
                val open = actionStartActivity(Intent(Intent.ACTION_VIEW))
                WidgetLayout.Body(WidgetLayout.look(context, style), LocalSize.current, open, open, open)
            }
        }
    }

    private fun art(hue: Float, px: Int = 300): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val a = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.7f, 0.85f))
        val b = android.graphics.Color.HSVToColor(floatArrayOf((hue + 40) % 360, 0.8f, 0.35f))
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, px.toFloat(), px.toFloat(), a, b, Shader.TileMode.CLAMP) })
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px / 22f; color = android.graphics.Color.argb(110, 255, 255, 255) }
        for (r in 1..5) c.drawCircle(px / 2f, px / 2f, r * px / 11f, ring)
        return bmp
    }

    private fun fill(playing: Boolean = true) {
        WidgetStore.saveBitmap(WidgetStore.coverFile(context), art(28f))
        WidgetStore.saveBitmap(WidgetStore.contextCoverFile(context), art(300f))
        val lists = listOf("RadioFest" to 300f, "Mi Música" to 330f, "ClassicFest" to 270f, "Verano 2026" to 20f, "Para el coche" to 200f)
        lists.forEachIndexed { i, (name, hue) -> WidgetStore.saveBitmap(WidgetStore.playlistCoverFile(context, "p$i"), art(hue, 160)) }
        WidgetStore.savePlaylists(context, lists.mapIndexed { i, (name, _) -> WidgetStore.Playlist("p$i", name) })
        WidgetStore.saveSong(
            context,
            WidgetStore.Song(
                "s1", "Last Thing You Need", "Grand Theft Auto IV, Morgan Wallen", playing, 0xFF5B4E8C.toInt(),
                contextKind = WidgetUpdater.KIND_PLAYLIST, contextId = "p1", contextName = "Mi Música",
                upNext = listOf(
                    WidgetStore.UpNext("Espresso", "Sabrina Carpenter"),
                    WidgetStore.UpNext("Flower In A Hurricane", "Justice, Tame Impala"),
                    WidgetStore.UpNext("luther", "Kendrick Lamar, SZA"),
                ),
            ),
        )
    }

    /** Draws [style]'s widget at [w]×[h] dp on a wallpaper and saves it as [name]. */
    private fun shot(style: WidgetStyle, name: String, w: Int, h: Int) {
        val density = context.resources.displayMetrics.density
        val views = kotlinx.coroutines.runBlocking { TestWidget(style).compose(context, size = DpSize(w.dp, h.dp)) }
        val parent = FrameLayout(context)
        val view: View = views.apply(context, parent) as View
        val wpx = (w * density).toInt()
        val hpx = (h * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(wpx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hpx, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, wpx, hpx)
        val margin = (24 * density).toInt()
        val out = Bitmap.createBitmap(wpx + margin * 2, hpx + margin * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        // A wallpaper as Jorge's (sea blue to sunset), so the corners and the colours are seen.
        canvas.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, out.height.toFloat(), 0xFF3E7FA8.toInt(), 0xFFE9A36B.toInt(), Shader.TileMode.CLAMP) })
        canvas.translate(margin.toFloat(), margin.toFloat())
        view.draw(canvas)
        val dir = File("build/material-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun all(style: WidgetStyle, tag: String) {
        assumeTrue(System.getProperty("shots") != null)
        fill()
        shot(style, "widget_${tag}_2x2", 170, 170)
        shot(style, "widget_${tag}_3x2", 230, 160)
        shot(style, "widget_${tag}_4x1", 360, 110)
        shot(style, "widget_${tag}_4x2", 360, 200)
        shot(style, "widget_${tag}_4x4", 360, 420)
        shot(style, "widget_${tag}_4x6", 360, 620)
        shot(style, "widget_${tag}_2x4", 170, 420)
    }

    @Test fun galaxy() = all(WidgetStyle.GALAXY, "galaxy")
    @Test fun material() = all(WidgetStyle.MATERIAL, "material")
}
