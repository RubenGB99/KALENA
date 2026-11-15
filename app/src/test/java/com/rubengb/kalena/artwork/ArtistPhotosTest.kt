package com.rubengb.kalena.artwork

import com.rubengb.kalena.data.artwork.AppleLooks
import com.rubengb.kalena.data.artwork.ArtistPhotos
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.17.4: Apple Music's artist pictures kept up to date in Jellyfin, sent only when needed. */
class ArtistPhotosTest {

    private val url = "https://example.com/a/1500x1500bb.jpg"

    @Test
    fun sentWhenJellyfinHasNone() {
        assertTrue(ArtistPhotos.needsUpload(null, url, tagNow = null))
        assertTrue(ArtistPhotos.needsUpload(ArtistPhotos.Saved(url, "t1"), url, tagNow = null))
    }

    @Test
    fun sentWhenKalenaNeverSentOne() {
        assertTrue(ArtistPhotos.needsUpload(null, url, tagNow = "theirs"))
    }

    @Test
    fun sentWhenAppleChangedIt() {
        assertTrue(ArtistPhotos.needsUpload(ArtistPhotos.Saved("https://example.com/old/1500x1500bb.jpg", "t1"), url, tagNow = "t1"))
    }

    @Test
    fun sentWhenSomethingElseReplacedIt() {
        assertTrue(ArtistPhotos.needsUpload(ArtistPhotos.Saved(url, "t1"), url, tagNow = "t2"))
    }

    @Test
    fun notSentWhenNothingChanged() {
        assertFalse(ArtistPhotos.needsUpload(ArtistPhotos.Saved(url, "t1"), url, tagNow = "t1"))
        // Jellyfin's tag after sending unknown: the picture there counts as Kalena's.
        assertFalse(ArtistPhotos.needsUpload(ArtistPhotos.Saved(url, null), url, tagNow = "t9"))
    }

    @Test
    fun secondaryArtistsOnlyByANameHardToShare() {
        assertTrue(AppleLooks.uniqueEnough("Rosalía"))
        assertTrue(AppleLooks.uniqueEnough("Bad Bunny"))
        assertFalse(AppleLooks.uniqueEnough("Nova"))
        assertFalse(AppleLooks.uniqueEnough("JID"))
    }

    /** Rubén, 13-nov, 13:13: «no quiero los que use Jellyfin». Whether Jellyfin's logo is the one Kalena saved from Apple. */
    @Test
    fun jellyfinsLogoIsApplesOnlyWhenKalenaSavedIt() {
        assertTrue(ArtistPhotos.isOurs(ArtistPhotos.Saved(url, "t1"), "t1"))
        assertTrue(ArtistPhotos.isOurs(ArtistPhotos.Saved(url, null), "t9"))
        // Jellyfin's own (Kalena never saved one), or replaced since (another tag), or none at all.
        assertFalse(ArtistPhotos.isOurs(null, "theirs"))
        assertFalse(ArtistPhotos.isOurs(ArtistPhotos.Saved(url, "t1"), "t2"))
        assertFalse(ArtistPhotos.isOurs(ArtistPhotos.Saved(url, "t1"), null))
    }
}
