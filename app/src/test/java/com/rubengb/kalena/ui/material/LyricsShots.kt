package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The lyrics' card and the lyrics whole in style Material (the prototype's `.lycard` and `.lyfull`). */
open class LyricsShots : MaterialShots() {
    private var lines = listOf("City lights are fading out", "But I still hear your voice", "Every road I take tonight", "Leads me back to you", "Hold on, hold on", "Don't let the morning come too soon", "We were dancing on the edge")

    private fun inject(repo: LyricsRepository, id: String) {
        val lyrics = Lyrics(lines.mapIndexed { i, t -> LyricLine(t, i * 4_000L, emptyList()) }, LyricsSync.LINE, "Prueba")
        val entry = Class.forName("com.rubengb.kalena.data.repository.LyricsRepository\$Entry").getDeclaredConstructor(LyricsResult::class.java, Long::class.javaPrimitiveType).apply { isAccessible = true }
            .newInstance(LyricsResult.Found(lyrics), System.currentTimeMillis())
        val f = LyricsRepository::class.java.getDeclaredField("memory").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(repo) as android.util.LruCache<String, Any>).put(id, entry)
    }

    private fun render(name: String, full: Boolean, controls: Boolean = false) {
        assumeTrue(System.getProperty("shots") != null)
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id); 0 }
            Box(Modifier.fillMaxSize()) {
                if (full && controls) MaterialLyricsFull(s, from = { null }, onClosed = {}, state = c.player.state.value, menu = listOf(MenuEntry("share", "Compartir") {}))
                else if (full) MaterialLyricsFull(s, from = { null }, onClosed = {})
                else MaterialLyricsCard(s, onOpen = {})
            }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot(name)
    }

    @Test fun card() = render("lyrics_card", false)

    @Test fun cardLong() {
        lines = listOf("City lights are fading out and I'm still dancing alone in the middle of the night", "But I still hear your voice calling my name across the empty street", "Short")
        render("lyrics_card_long", false)
    }

    @Test fun full() = render("lyrics_full", true)

    /** 3.3.0: as Galaxy's, the open lyrics keep the bar, the controls and the ⋮. */
    @Test fun fullWithControls() = render("lyrics_full_controles", true, controls = true)
}
