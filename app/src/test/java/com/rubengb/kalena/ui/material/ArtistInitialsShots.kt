package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.artworkRetryDelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 10-nov: «que cargue las imágenes bien por todos lados, que a veces me sale la típica
 * imagen con las iniciales de los artistas». An artist's picture while it is asked for, and once
 * it is known that there is none (here there is no server: every question fails).
 */
class ArtistInitialsShots : MaterialShots() {
    private fun initials() = compose.onAllNodesWithText("CC").fetchSemanticsNodes().size

    /** A picture loader whose server never answers (the photo «on its way»), or always fails. */
    private fun server(fails: Boolean) {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(ctx).components {
                add(coil3.intercept.Interceptor { chain ->
                    if (!fails) kotlinx.coroutines.awaitCancellation()
                    coil3.request.ErrorResult(null, chain.request, java.io.IOException("no server"))
                })
            }.build(),
        )
    }

    private fun show() = setMaterial(null) {
        Artwork(ArtworkRef("ar-camila", null), contentDescription = null, modifier = Modifier.size(96.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = "Camila Cabello")
    }

    @Test fun noInitialsWhileThePhotoIsComing() {
        server(fails = false)
        compose.mainClock.autoAdvance = false
        show()
        // Before, the initials were there from the first frame while the photo came.
        val seen = (1..30).map { compose.mainClock.advanceTimeBy(16); Thread.sleep(5); initials() }
        println("initials while the photo comes, frame by frame: $seen")
        assertTrue("no initials while the photo is on its way: $seen", seen.all { it == 0 })
    }

    @Test fun initialsOnceThereIsNoPhoto() {
        server(fails = true)
        compose.mainClock.autoAdvance = false
        show()
        var shown = false
        for (i in 0 until 200) {
            compose.mainClock.advanceTimeBy(50)
            Thread.sleep(10)
            if (initials() > 0) { shown = true; println("initials after ${(i + 1) * 50} ms of clock"); break }
        }
        assertTrue("once it failed, the initials", shown)
    }

    @Test fun picturesThatFailAreAskedAgainLessAndLessOften() {
        assertEquals(listOf(4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), (0..5).map { artworkRetryDelay(it) })
    }
}
