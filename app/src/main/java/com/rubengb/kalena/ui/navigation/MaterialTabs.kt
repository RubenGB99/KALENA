package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Dp
import com.rubengb.kalena.ui.material.MaterialSprings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The prototype's standard curve (`cubic-bezier(.2,0,0,1)`). */
private val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private fun lerpDp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t

/**
 * How folded style Material's bar is ([progress] 0 = whole, 1 = folded), as the prototype's
 * `navScroll` + `setNav`: going down a list more than 12 dp folds it, going up 12 unfolds it, and
 * near the top (under 24) it is always whole; it moves on the spatial spring (stiffness 380,
 * damping 0.8), carrying its speed when it turns back half-way.
 */
@Stable
internal class MaterialNavFold(private val scope: CoroutineScope) {
    val progress = Animatable(0f)
    var enabled = true
    var reduceMotion = false
    var stepPx = 12f
    var topPx = 24f
    private var target = 0f
    /** Whether it is folded (the target, not the animation): the new Material's pieces animate each on its own clock. */
    var folded by androidx.compose.runtime.mutableStateOf(false)
        private set
    private var acc = 0f
    /** How far down the current list is (from what it scrolled since it was opened). */
    private var y = 0f

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (!enabled) return Offset.Zero
            val dy = -consumed.y
            // Pulled past the top: it is at the top.
            if (available.y > 0f) y = 0f
            if (dy == 0f) { if (y < topPx) { acc = 0f; set(false) }; return Offset.Zero }
            y = (y + dy).coerceAtLeast(0f)
            if (y < topPx) { acc = 0f; set(false); return Offset.Zero }
            acc = if ((acc < 0f) == (dy < 0f) && acc != 0f) acc + dy else dy
            if (acc > stepPx) set(true) else if (acc < -stepPx) set(false)
            return Offset.Zero
        }
    }

    private fun set(folded: Boolean) {
        val to = if (folded) 1f else 0f
        if (to == target) return
        target = to
        this.folded = folded
        scope.launch { if (reduceMotion) progress.snapTo(to) else progress.animateTo(to, MaterialSprings.spatial()) }
    }

    init { latest = java.lang.ref.WeakReference(this) }

    /** Folds or unfolds it as a scroll would (the tests' frame-by-frame audits, on any screen). */
    @androidx.annotation.VisibleForTesting
    internal fun foldNow(folded: Boolean) = set(folded)

    companion object {
        /** The last one made (the tests reach the bar's through it). */
        @androidx.annotation.VisibleForTesting
        internal var latest: java.lang.ref.WeakReference<MaterialNavFold>? = null
    }

    /** A new screen: whole bar, at the top. */
    fun expand() {
        y = 0f
        acc = 0f
        set(false)
    }
}

/** The Material Symbol of a tab (prototype's `#nav`); null: its own drawing. */
internal fun materialSymbolOf(item: TopLevel): String? = when (item.route) {
    is HomeRoute -> "home"
    is SearchRoute -> "search"
    is RadioRoute -> "radio"
    is LibraryRoute -> "library_music"
    is OfflineRoute -> "cloud_off"
    else -> null
}
