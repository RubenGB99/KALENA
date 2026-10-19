package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * The photo of an artist whose card has none, from another card of the same name (Rubén's note of
 * 19-oct: Lola Indigo had her photo in Jellyfin but not in Kalena). Jellyfin makes a card for an
 * artist in each library their music is in; the one in the lists may have no photo while another
 * has it. Asking Jellyfin for the artist by name gives that one, as its own web does. Asked once
 * per name while Kalena is open, a few at a time.
 */
class ArtistPhotoByName(private val api: JellyfinApi, private val session: SessionManager) {
    private val known = ConcurrentHashMap<String, Result>()
    private val slots = Semaphore(3)

    private class Result(val ref: ArtworkRef?)

    suspend fun photo(name: String): ArtworkRef? {
        val key = name.trim().lowercase()
        if (key.isEmpty()) return null
        known[key]?.let { return it.ref }
        val userId = session.activeSession()?.userId ?: return null
        return slots.withPermit {
            known[key]?.let { return@withPermit it.ref }
            val ref = try {
                val dto = api.artistByName(name.trim(), userId)
                dto.imageTags?.get("Primary")?.let { ArtworkRef(dto.id, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            known[key] = Result(ref)
            ref
        }
    }
}
