package com.rubengb.kalena.ui.navigation

import com.rubengb.kalena.ui.material.chosen
import com.rubengb.kalena.ui.material.onChosen

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.material.MaterialSprings
import com.rubengb.kalena.ui.material.MaterialTitles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The prototype's standard curve (`cubic-bezier(.2,0,0,1)`). */
private val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private fun lerpDp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t

/**
 * Style Material's tab, the prototype's `#nav button`: the icon in a 56 × 32 pill whose tonal
 * fill (secondary-container) grows from its middle when the tab is chosen (scaleX 0 → 1 in 350 ms
 * on the standard curve, fading in in 200), the icon filled and on-secondary-container then; its
 * label under it, 4 below (label-m 580, the chosen one 760 in on-surface). Perfil is your photo
 * (26) in a 36 round selection that grows from 40 % (`.pill.round`).
 *
 * While the bar folds ([fold] 0 → 1), the gap and the label go (the label fades 2.2 × as fast) and
 * the chosen tab's pill becomes the 44 round button of the folded bar (16 → 22 corners).
 */
@Composable
internal fun MaterialTabItem(item: TopLevel, selected: Boolean, navigator: AppNavigator, modifier: Modifier, fold: () -> Float = { 0f }) {
    val scheme = MaterialTheme.colorScheme
    val grow by animateFloatAsState(if (selected) 1f else if (item.isProfile) 0.4f else 0f, com.rubengb.kalena.ui.theme.Expressive.spatial(), label = "pillGrow")
    val shown by animateFloatAsState(if (selected) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "pillShown")
    val tint by animateColorAsState(if (selected) scheme.onChosen else scheme.onSurfaceVariant, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "tabTint")
    val f = fold().coerceIn(0f, 1f)
    Column(
        modifier
            .fillMaxHeight()
            .selectable(selected = selected, role = Role.Tab, onClick = { item.openPage?.invoke(navigator) ?: navigator.openTab(item.route) })
            .semantics { contentDescription = item.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        // No labels and bigger icons since Jorge's list of 8-nov («quitar texto y ampliar iconos»,
        // the look as it was): the icons as big as Galaxy's (30, the photo 40), the pill with them.
        if (item.isProfile) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { scaleX = grow; scaleY = grow; alpha = shown }.clip(CircleShape).background(scheme.chosen))
                com.rubengb.kalena.ui.profile.UserAvatar(size = 40.dp, decorative = true)
            }
        } else {
            val w = if (selected) lerpDp(64.dp, 48.dp, f) else 64.dp
            val h = if (selected) lerpDp(40.dp, 48.dp, f) else 40.dp
            val r = lerpDp(20.dp, 24.dp, f)
            Box(Modifier.width(w).height(h), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { scaleX = grow; alpha = shown }.clip(RoundedCornerShape(r)).background(scheme.chosen))
                // Material Symbols, as the prototype: outlined, the chosen one filled at weight 500.
                val sym = materialSymbolOf(item)
                if (sym != null) com.rubengb.kalena.ui.material.MSym(sym, size = 30.dp, fill = selected, weight = if (selected) 500 else 400, tint = tint)
                else Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp))
            }
        }
    }
}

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
