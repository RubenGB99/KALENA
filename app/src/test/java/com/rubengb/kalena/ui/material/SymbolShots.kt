package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Material Symbols drawn from the bundled font: outlined and filled. */
class SymbolShots : MaterialShots() {
    @Test fun symbols() {
        assumeTrue(System.getProperty("shots") != null)
        val names = listOf("home", "search", "radio", "library_music", "play_arrow", "pause", "skip_next", "push_pin", "favorite", "more_vert", "shuffle", "repeat")
        setMaterial(0xFF6750A4.toInt()) {
            Column(Modifier.padding(16.dp)) {
                Row { names.forEach { MSym(it, Modifier.padding(4.dp), tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurface) } }
                Row { names.forEach { MSym(it, Modifier.padding(4.dp), fill = true, weight = 500, tint = androidx.compose.material3.MaterialTheme.colorScheme.primary) } }
            }
        }
        compose.waitForIdle()
        shot("symbols")
    }
}
