package com.rubengb.kalena.data.edit

/** The artists whose Apple Music pictures were taken away on the phone («kalena-noapple» in Jellyfin): not here either. */
object NoApplePictures {
    @Volatile var ids: Set<String> = emptySet()
    fun has(artistId: String?) = artistId != null && artistId in ids
}

/** (The phone's own list of photos changed by hand stays on the phone.) */
object CustomArtistPhotos {
    fun has(@Suppress("UNUSED_PARAMETER") artistId: String?) = false
}
