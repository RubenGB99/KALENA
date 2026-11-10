package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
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
 *
 * Only Jellyfin's answers are kept (a photo, or that there is none). A failed question (no
 * connection yet, a timeout, the server busy) is not (Rubén, 10-nov: «a veces me sale la típica
 * imagen con las iniciales»): kept, it left that artist with initials until Kalena was closed.
 */
class ArtistPhotoByName(
    private val lookup: suspend (name: String, userId: String) -> BaseItemDto,
    private val userId: () -> String?,
) {
    constructor(api: JellyfinApi, session: SessionManager) : this(
        lookup = { name, user -> api.artistByName(name, user) },
        userId = { session.activeSession()?.userId },
    )

    private val known = ConcurrentHashMap<String, Result>()
    private val slots = Semaphore(4)

    private class Result(val ref: ArtworkRef?)

    /**
     * [backdrop] (style Material, Rubén 3-nov: «los artistas ni cargan»): with no photo, the
     * artist's background picture, the one their page shows, cropped to the card.
     */
    suspend fun photo(name: String, backdrop: Boolean = false): ArtworkRef? {
        val key = (if (backdrop) "b:" else "") + name.trim().lowercase()
        if (key.isEmpty()) return null
        known[key]?.let { return it.ref }
        val user = userId() ?: return null
        return slots.withPermit {
            known[key]?.let { return@withPermit it.ref }
            try {
                val dto = lookup(name.trim(), user)
                val ref = dto.imageTags?.get("Primary")?.let { ArtworkRef(dto.id, it) }
                    ?: if (backdrop) dto.backdropImageTags?.firstOrNull()?.let { ArtworkRef(dto.id, it, "Backdrop") } else null
                known[key] = Result(ref)
                ref
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Jellyfin says there is no such artist: that is an answer. Anything else is not.
                if ((e as? retrofit2.HttpException)?.code() == 404) known[key] = Result(null)
                null
            }
        }
    }

    /** Whether [name] has been answered already (a later question would not ask Jellyfin). */
    fun isKnown(name: String, backdrop: Boolean = false): Boolean = known.containsKey((if (backdrop) "b:" else "") + name.trim().lowercase())
}
