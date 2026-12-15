package com.rubengb.kalena.ui.material

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.materialkolor.hct.Hct
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeVibrant
import com.materialkolor.dynamiccolor.ColorSpec
import com.rubengb.kalena.ui.theme.extract
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Measure (Rubén, 15-dic: «los colores en Material me resultan muy aleatorios»): for real covers
 * (-Dportadas=<dir>), the colours Material takes today and the proposed ones, written as JSON.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ColourMeasure {
    @Test fun measure() {
        val dir = (System.getProperty("portadas") ?: System.getenv("PORTADAS"))?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)
        fun hex(c: Color) = hex(c.toArgb())
        val out = StringBuilder("[\n")
        dir!!.listFiles { f -> f.extension in setOf("jpg", "png") }!!.sortedBy { it.name }.forEachIndexed { i, f ->
            val bmp = BitmapFactory.decodeFile(f.path)
            val small = android.graphics.Bitmap.createScaledBitmap(bmp, 96, 96, true)
            val ac = extract(small)
            val score = CoverScheme.seedOf(bmp)
            val base = Color(0xFF2B2930.toInt())
            val cardNow = stageTone(ac.vibrant, 0.42f).copy(alpha = 0.62f).compositeOver(base)
            val toneSeed = ac.tone.toArgb()
            fun roles(s: DynamicScheme) = listOf(s.primary, s.secondary, s.tertiary, s.primaryContainer, s.surfaceContainerHigh).map(::hex)
            val vib = score?.let { roles(SchemeVibrant(Hct.fromInt(it), isDark = true, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021)) }
            val con = roles(SchemeContent(Hct.fromInt(toneSeed), isDark = true, contrastLevel = 0.0, specVersion = ColorSpec.SpecVersion.SPEC_2021))
            val cardNew = stageTone(ac.tone, 0.42f).copy(alpha = 0.62f).compositeOver(base)
            if (i > 0) out.append(",\n")
            out.append("""{"file":"${f.name}","vibrant":"${hex(ac.vibrant)}","tone":"${hex(ac.tone)}","dominant":"${hex(ac.dominant)}","score":"${score?.let(::hex)}","cardNow":"${hex(cardNow)}","cardNew":"${hex(cardNew)}","schemeNow":${vib?.joinToString(",", "[", "]") { "\"$it\"" }},"schemeNew":${con.joinToString(",", "[", "]") { "\"$it\"" }}}""")
        }
        out.append("\n]\n")
        File((System.getProperty("portadas") ?: System.getenv("PORTADAS")), "medidas.json").writeText(out.toString())
    }
}
