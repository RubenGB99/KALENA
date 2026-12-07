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
        // Three, as Jorge has (6-dic).
        WidgetStore.savePlaylists(context, lists.take(3).mapIndexed { i, (name, _) -> WidgetStore.Playlist("p$i", name) })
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
        fun render(): Bitmap {
            val bmp = Bitmap.createBitmap(wpx + margin * 2, hpx + margin * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            // A wallpaper as Jorge's (sea blue to sunset), so the corners and the colours are seen.
            canvas.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, bmp.height.toFloat(), 0xFF4A86A8.toInt(), 0xFF6FA0B0.toInt(), Shader.TileMode.CLAMP) })
            // Palm leaves as his (violet strokes), so what shows through a see-through background is seen.
            val leaf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A3570.toInt(); strokeWidth = bmp.width / 28f; strokeCap = Paint.Cap.ROUND }
            for (i in 0 until 9) {
                val x0 = bmp.width * (0.55f + i * 0.06f)
                canvas.drawLine(bmp.width * 0.95f, bmp.height * 0.1f, x0 - bmp.width * 0.5f, bmp.height * (0.05f + i * 0.09f), leaf)
            }
            canvas.translate(margin.toFloat(), margin.toFloat())
            view.draw(canvas)
            return bmp
        }
        val out = render()
        // Drawn without a GPU here, Android does not cut what a widget rounds (its corners, the
        // buttons, the covers): Jorge saw it all square (6-dic). Rounded as on the phone: for each
        // rounded piece, innermost first, its corners take what is behind it.
        val rounded = ArrayList<Pair<View, Int>>()
        fun walk(v: View, depth: Int) {
            if (v.clipToOutline) rounded += v to depth
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), depth + 1)
        }
        walk(view, 0)
        for ((v, _) in rounded.sortedByDescending { it.second }) {
            val outline = android.graphics.Outline()
            v.outlineProvider?.getOutline(v, outline) ?: continue
            val radius = outline.radius
            if (radius <= 0f || v.width == 0 || v.height == 0) continue
            val rect = android.graphics.Rect()
            if (!outline.getRect(rect)) rect.set(0, 0, v.width, v.height)
            var x = 0
            var y = 0
            var p: View? = v
            while (p != null && p !== parent) {
                x += p.left
                y += p.top
                p = p.parent as? View
            }
            val was = v.visibility
            v.visibility = View.INVISIBLE
            val behind = render()
            v.visibility = was
            val left = margin + x + rect.left
            val top = margin + y + rect.top
            val path = android.graphics.Path().apply {
                addRoundRect(android.graphics.RectF(left.toFloat(), top.toFloat(), (left + rect.width()).toFloat(), (top + rect.height()).toFloat()), radius, radius, android.graphics.Path.Direction.CW)
            }
            val mask = android.graphics.Region().apply {
                setPath(path, android.graphics.Region(left, top, left + rect.width(), top + rect.height()))
            }
            for (py in top until top + rect.height()) for (px in left until left + rect.width()) {
                if (px < 0 || py < 0 || px >= out.width || py >= out.height) continue
                if (!mask.contains(px, py)) out.setPixel(px, py, behind.getPixel(px, py))
            }
        }
        val dir = File("build/material-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun all(style: WidgetStyle, tag: String) {
        assumeTrue(System.getProperty("shots") != null)
        fill()
        shot(style, "widget_${tag}_2x2", 170, 170)
        // Jorge's, from his phone (7-dic).
        shot(style, "widget_${tag}_2x2_jorge", 140, 165)
        shot(style, "widget_${tag}_3x2", 230, 160)
        shot(style, "widget_${tag}_4x1", 360, 110)
        shot(style, "widget_${tag}_4x2", 360, 200)
        shot(style, "widget_${tag}_4x4", 360, 420)
        shot(style, "widget_${tag}_4x6", 360, 620)
        shot(style, "widget_${tag}_2x4", 170, 420)
        // The shortest (review): one launcher row.
        shot(style, "widget_${tag}_1x1", 110, 110)
        shot(style, "widget_${tag}_2x1", 200, 110)
        shot(style, "widget_${tag}_2x1_alto", 170, 125)
        shot(style, "widget_${tag}_3x1", 250, 110)
    }

    @Test fun galaxy() = all(WidgetStyle.GALAXY, "galaxy")

    /** 3.6.41, for Jorge: the three backgrounds proposed for Galaxy, at his size and two more. */
    @Test fun galaxyBackgrounds() {
        assumeTrue(System.getProperty("shots") != null)
        fill()
        try {
            for (b in WidgetStore.GalaxyBackground.values()) {
                WidgetStore.galaxyBackground = b
                val tag = "fondo_" + b.name.lowercase()
                shot(WidgetStyle.GALAXY, "widget_${tag}_2x2_jorge", 140, 165)
                shot(WidgetStyle.GALAXY, "widget_${tag}_4x2", 360, 200)
                shot(WidgetStyle.GALAXY, "widget_${tag}_4x4", 360, 420)
            }
        } finally {
            WidgetStore.galaxyBackground = WidgetStore.GalaxyBackground.GALAXIA
        }
    }
    @Test fun material() = all(WidgetStyle.MATERIAL, "material")
}
