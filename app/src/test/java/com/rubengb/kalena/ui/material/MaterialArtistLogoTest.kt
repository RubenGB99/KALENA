package com.rubengb.kalena.ui.material

import com.rubengb.kalena.data.artwork.AppleArt
import com.rubengb.kalena.data.artwork.ArtistLook
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtworkRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 13-nov, 13:13: «actualizarme siempre a los logos de los artistas de Apple Music, no quiero
 * los que use Jellyfin, que algunos no se cambian». The logo on Material's artist page.
 */
class MaterialArtistLogoTest {
    private val apple = ArtistLook(logo = AppleArt("https://apple.example/logo/{w}x{h}{c}.{f}", 3200, 800))
    private fun artist(withLogo: Boolean) = Artist("a1", "Sabrina Carpenter", null, null, null, false, logo = if (withLogo) ArtworkRef("a1", "jt", "Logo") else null)

    @Test fun applesWhenAppleHasOne() {
        // Even with Jellyfin's own there.
        assertEquals(apple.logo!!.url(1200, png = true), materialArtistLogo(apple, artist(withLogo = true), jellyfinIsApples = false))
    }

    @Test fun neverJellyfinsOwn() {
        // Apple has none for the artist: the name, not Jellyfin's.
        assertNull(materialArtistLogo(ArtistLook(), artist(withLogo = true), jellyfinIsApples = false))
        // Apple's not there yet (or not found): not Jellyfin's own either.
        assertNull(materialArtistLogo(null, artist(withLogo = true), jellyfinIsApples = false))
    }

    @Test fun jellyfinsWhenItIsApplesSavedThere() {
        // While Apple's comes: the copy Kalena saved in Jellyfin, the same picture.
        val shown = materialArtistLogo(null, artist(withLogo = true), jellyfinIsApples = true)
        assertTrue("Jellyfin's copy of Apple's: $shown", shown != null && "a1" in shown)
    }
}
