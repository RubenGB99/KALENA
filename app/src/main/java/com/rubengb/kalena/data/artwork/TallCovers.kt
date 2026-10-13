package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

/**
 * The vertical animated cover of an album (Rubén, 13-oct): uploaded to Jellyfin as one of the
 * album's «Fondo» (Backdrop) pictures, next to its usual square «Primaria», and shown only in
 * Sonando (Móvil). An album's backdrop counts only if it is an animated file taller than wide, so
 * a usual landscape backdrop is never taken for one. The answer is remembered per album while
 * Kalena is open.
 */
class TallCovers(
    private val api: JellyfinApi,
    private val sessions: SessionManager,
    private val animated: AnimatedCovers,
) {
    private val known = ConcurrentHashMap<String, Found>()

    private class Found(val ref: ArtworkRef?)

    /** What is already known about [albumId], without asking Jellyfin. */
    fun known(albumId: String): ArtworkRef? = known[albumId]?.ref

    /** The vertical animated cover of [albumId], or null if it has none (or it cannot be read). */
    suspend fun of(albumId: String): ArtworkRef? {
        known[albumId]?.let { return it.ref }
        val found = try {
            val userId = sessions.activeSession()?.userId ?: return null
            val tags = api.item(albumId, userId).backdropImageTags.orEmpty()
            tags.withIndex().firstNotNullOfOrNull { (index, tag) ->
                val ref = ArtworkRef(albumId, tag, if (index == 0) "Backdrop" else "Backdrop/$index")
                ref.takeIf { animated.animatedSize(it)?.let { (w, h) -> isTall(w, h) } == true }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        known[albumId] = Found(found)
        return found
    }

    companion object {
        /** Taller than wide (by more than a hair, so a square one is never taken for it). */
        fun isTall(width: Int, height: Int): Boolean = width > 0 && height > width * 1.05f
    }
}
