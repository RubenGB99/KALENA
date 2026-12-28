package com.rubengb.kalena.ui.material

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Test

/**
 * What is rebuilt in each frame of the app's movements (Rubén, 28-dic: «siento que van a 30 fps»):
 * a movement should only move layers; whatever is composed again in most of its frames is work
 * the phone has 8 ms for. Writes build/fluidez_*.txt. A tool to measure with, not a check: only with KALENA_MEDIR=1.
 */
@OptIn(InternalComposeTracingApi::class)
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class FluidityShots : LibraryListShots() {
    override val coverColours = true
    override val only: String? = null
    @org.junit.Before fun mine() = org.junit.Assume.assumeTrue(System.getenv("KALENA_MEDIR") != null && testName.methodName in setOf("movements", "samples"))
    protected open val name = "movil"
    private val counts = HashMap<String, Int>()
    private val inFrame = HashMap<String, Int>()
    private val stack = ArrayDeque<LongArray>(); private val names = ArrayDeque<String>()
    private val self = HashMap<String, Long>(); private val whole = HashMap<String, Long>(); private var composed = 0L
    private val report = StringBuilder()

    private fun measure(what: String, frames: Int = 26, each: (Int) -> Unit = {}) {
        val inFrames = HashMap<String, Int>(); val total = HashMap<String, Int>(); val perFrame = ArrayList<Int>(); val ms = ArrayList<Long>()
        repeat(frames) { f ->
            inFrame.clear(); self.clear(); whole.clear(); composed = 0; each(f)
            val t = System.nanoTime()
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(16); compose.waitForIdle()
            ms += (System.nanoTime() - t) / 1_000_000
            perFrame += inFrame.values.sum()
            if (ms.last() >= 25) {
                report.append("\n  ** $what, fotograma $f: ${ms.last()} ms, componer ${composed / 1_000_000} ms\n     en total: ")
                whole.entries.filter { "rubengb" in it.key }.sortedByDescending { it.value }.take(28).forEach { report.append("${it.value / 1_000_000} ${it.key.replace("com.rubengb.kalena.ui.", "").take(90)} | ") }
                report.append("\n     propio: "); self.entries.sortedByDescending { it.value }.take(16).forEach { report.append("${it.value / 1_000_000} ${it.key.replace("com.rubengb.kalena.ui.", "").take(80)} | ") }
            }
            inFrame.forEach { (k, v) -> inFrames.merge(k, 1, Int::plus); total.merge(k, v, Int::plus) }
        }
        report.append("\n=== $what: piezas por fotograma $perFrame\n    ms $ms\n")
        total.entries.filter { (inFrames[it.key] ?: 0) >= frames / 4 }.sortedByDescending { it.value }.take(45).forEach { report.append("%5d en %2d fotogramas  %s\n".format(it.value, inFrames[it.key], it.key)) }
    }

    /** Where the time of the slow frame goes: the main thread's stack, every ms, over many openings. */
    @Test fun samples() {
        app(); settle(40); compose.mainClock.autoAdvance = false
        val main = arrayOfNulls<Thread>(1); compose.runOnUiThread { main[0] = Thread.currentThread() }
        val on = java.util.concurrent.atomic.AtomicBoolean(false); val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val seen = HashMap<String, Int>(); var n = 0
        val t = Thread { while (!stop.get()) { if (on.get()) { val st = main[0]!!.stackTrace; n++; st.map { it.className.substringBefore('$').substringAfterLast("androidx.compose.").replace("com.rubengb.kalena.ui.", "K:") + "." + it.methodName.substringBefore('$') }.toSet().forEach { seen.merge(it, 1, Int::plus) } }; Thread.sleep(1) } }.apply { start() }
        fun phase(f: () -> Unit, frames: Int) { on.set(true); f(); repeat(frames) { compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }; on.set(false); settle(45) }
        repeat(14) { k ->
            if (k == 4) { seen.clear(); n = 0 }
            phase({ compose.onAllNodesWithText("Radical Optimism").onFirst().performClick() }, 5)
            phase({ compose.runOnUiThread { back!!.onBackPressed() } }, 4)
        }
        stop.set(true); t.join()
        java.io.File("build/muestras_$name.txt").writeText("muestras $n\n" + seen.entries.sortedByDescending { it.value }.take(420).joinToString("\n") { "%5.1f%%  %s".format(100.0 * it.value / n, it.key) })
    }

    @Test fun movements() {
        app(); settle(40)
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { stack.addLast(longArrayOf(System.nanoTime(), 0L)); names.addLast(info); if ("rubengb" in info) inFrame.merge(info.replace("com.rubengb.kalena.ui.", ""), 1, Int::plus) }
            override fun traceEventEnd() {
                val (t, inner) = stack.removeLastOrNull() ?: return
                val all = System.nanoTime() - t; val n = names.removeLast()
                self.merge(n, all - inner, Long::plus); whole.merge(n, all, Long::plus)
                stack.lastOrNull()?.let { it[1] += all } ?: run { composed += all }
            }
            override fun isTraceInProgress() = true
        })
        compose.mainClock.autoAdvance = false
        measure("quieta, sonando", 12)
        val h = compose.onRoot().fetchSemanticsNode().size
        compose.onRoot().performTouchInput { down(Offset(h.width * 0.4f, h.height * 0.6f)) }
        measure("bajar por la lista (recoge la barra)", 24) { compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(0f, -28f)) } }
        compose.onRoot().performTouchInput { up() }; measure("la lista sigue sola", 20)
        compose.onRoot().performTouchInput { down(Offset(h.width * 0.4f, h.height * 0.4f)) }
        measure("subir (vuelve la barra)", 24) { compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(0f, 40f)) } }
        compose.onRoot().performTouchInput { up() }; settle(60)
        repeat(3) { pass -> if (pass > 0) report.append("\n##### pasada $pass\n")
        compose.onAllNodesWithText("Radical Optimism").onFirst().performClick(); measure("abrir un álbum", 34)
        settle(30); compose.runOnUiThread { back!!.onBackPressed() }; measure("volver", 30)
        settle(40); compose.onAllNodesWithContentDescription("Buscar").onFirst().performClick(); measure("cambiar de sección", 26)
        settle(40); compose.runOnIdle { open.value++ }; measure("abrir el reproductor", 34)
        settle(40); compose.runOnUiThread { back!!.onBackPressed() }; measure("cerrar el reproductor", 34)
        settle(40); compose.onAllNodesWithContentDescription("Biblioteca").onFirst().performClick(); measure("volver a Biblioteca", 26); settle(40)
        }
        java.io.File("build/fluidez_$name.txt").writeText(report.toString())
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-hdpi")
class FluidityTabletShots : FluidityShots() { override val tablet = true; override val name = "tablet" }
