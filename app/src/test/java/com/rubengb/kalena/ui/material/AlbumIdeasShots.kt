package com.rubengb.kalena.ui.material

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.junit.Assume.assumeTrue
import org.junit.Test

open class AlbumIdeasShots : MaterialShots() {
    @Test fun ideas() {
        val dir = System.getenv("KALENA_REAL_COVERS"); assumeTrue(System.getProperty("shots") != null && dir != null)
        val songs = listOf("Miss possessive" to "2:18", "2 hands" to "3:12", "Revolving door" to "3:00", "bloodonmyhands" to "2:57", "Dear god" to "2:29", "Purple lace bra" to "2:50", "Sports car" to "2:45", "Signs" to "2:45", "I know love" to "2:27", "Like I do" to "2:52", "It's ok I'm ok" to "2:36", "No I'm not in love" to "2:32", "Means I care" to "2:36", "Greenlight" to "3:22", "Nostalgia" to "3:01")
        val a = AlbumIdea("So Close To What", "Tate McRae", "Álbum · 2025 · 15 canciones · 41 min", "$dir/soclosetowhat.png", Color(0xFF3D2F30), songs, 6, listOf("THINK LATER" to "$dir/thinklater.png", "i used to think i could fly" to "$dir/iusedtothink.png", "So Close To What (Deluxe)" to "$dir/soclosedeluxe.png"))
        var k by mutableIntStateOf(1)
        setMaterial(0xFF8D6E63.toInt()) { AlbumIdeaPage(k, a) }
        for (i in 1..3) { compose.runOnIdle { k = i }; compose.waitForIdle(); shot("album_idea$i") }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AlbumIdeasTabletShots : AlbumIdeasShots() { override val tablet = true }
