package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.Artist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * «Fotos y logos de Apple Music» (2.17.0, Rubén: «habrá que cambiar todas las fotos de todos los
 * artistas que tengo, y poner los logos quien lo tenga»). Goes through every artist and, for each
 * one Apple Music has (same name and one of its albums there), saves in Jellyfin its photo, its
 * wide header picture as background and its logo when it has one. The others stay as they are.
 * Needs an administrator.
 *
 * Kept up to date (2.17.4, Rubén: «que se vaya actualizando conforme Apple Music las cambie»):
 * what was saved is remembered (Apple's picture and the tag Jellyfin gave it), so a picture is
 * only sent again when Apple Music changed it, when Jellyfin has none, or when something else
 * (Jellyfin's own image download) put another one there. [syncOne] does it for one artist when
 * its page opens; [ArtistPhotosWorker] goes through all of them once a week.
 */
class ArtistPhotos(
    private val api: JellyfinApi,
    private val library: LibraryRepository,
    private val looks: AppleLooks,
    private val client: OkHttpClient,
    private val session: SessionManager,
    private val store: JsonDiskCache?,
    private val scope: CoroutineScope,
    /** Which of Apple's pictures to put in Jellyfin (Ajustes, Jorge's note of 16-oct, point 11). */
    private val pictures: () -> Set<com.rubengb.kalena.data.settings.ApplePicture> = { com.rubengb.kalena.data.settings.ApplePicture.entries.toSet() },
    /** Style Galaxy: a photo changed by hand is kept (Jorge, 11-nov: Apple's prevails only in Material). */
    private val galaxy: () -> Boolean = { false },
) {
    /** Who «Cambiar» goes through (point 11). */
    sealed interface Who {
        /** The artists with no photo in Jellyfin, or whose logo there is not Apple's (the default). */
        data object WithoutPhoto : Who
        data object All : Who
        data class Chosen(val ids: Set<String>) : Who
    }

    data class Progress(
        val running: Boolean,
        val done: Int,
        val total: Int,
        val photos: Int = 0,
        val logos: Int = 0,
        val error: String? = null,
    )

    /** What Kalena saved for one picture of an artist: Apple's address and Jellyfin's tag for it. */
    @Serializable
    internal data class Saved(val url: String, val tag: String?)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()
    private var job: Job? = null
    /** One artist at a time (the page and the whole run may meet on the same one). */
    private val lock = Mutex()

    fun start(who: Who = Who.All, kinds: Set<com.rubengb.kalena.data.settings.ApplePicture> = pictures()) {
        if (job?.isActive == true) return
        job = scope.launch { runAll(AppleLooks.FOUND_KEEP_MS, who, kinds) }
    }

    /** The artists to choose from in «Elegir artistas» (name and id, by name). */
    suspend fun artists(): List<Artist> = library.artistsWithMusic().map { it.artist }

    fun stop() {
        job?.cancel()
        _progress.value = _progress.value?.copy(running = false)
    }

    /** The whole library, as the weekly check does it (Apple looked at again after a week). */
    suspend fun runWeekly() {
        if (job?.isActive == true) return
        runAll(AppleLooks.WEEK_MS, Who.All, pictures())
    }

    /**
     * Whether the logo Jellyfin has for [artist] is Apple Music's, the one Kalena saved there (and
     * Jellyfin has not replaced it since): Material shows no other (Rubén, 13-nov, 13:13:
     * «actualizarme siempre a los logos de los artistas de Apple Music, no quiero los que use
     * Jellyfin»).
     */
    suspend fun isApplesLogo(artist: Artist): Boolean {
        val tag = artist.logo?.tag ?: return false
        return isOurs(store?.get("${artist.id}:$LOGO", Saved.serializer()), tag)
    }

    /** Apple Music is known (from what is kept) not to have [artist], or to have it without a logo. */
    private suspend fun knownWithoutLogo(artist: Artist): Boolean {
        val known = looks.knownArtist(artist.id) ?: return false
        return known.look?.logo == null
    }

    /**
     * Artists whose photo Kalena has just put in Jellyfin, with its new tag (3.5.1). The lists
     * already shown keep the artist as they read it, without a photo: they take it from here at
     * once (Jorge's video of 24-nov: C.C. Catch stayed as «CC» in Artistas, while its page, which
     * had sent the photo, showed it, until Kalena was opened again).
     */
    val freshPhotos = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String>>(emptyMap())

    /** One artist, when its page opens with Apple's [look] at hand: only what is missing or changed. */
    fun syncOne(artist: Artist, look: ArtistLook) {
        scope.launch {
            try {
                val sent = sync(artist, look, pictures())
                if (sent.photos + sent.logos + sent.others > 0) library.invalidate()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Next time.
            }
        }
    }

    private suspend fun runAll(maxAgeMs: Long, who: Who, kinds: Set<com.rubengb.kalena.data.settings.ApplePicture>) {
        if (kinds.isEmpty()) return
        _progress.value = Progress(running = true, done = 0, total = 0)
        val artists = try {
            library.artistsWithMusic().filter { m ->
                when (who) {
                    Who.All -> true
                    // And those whose logo in Jellyfin is not Apple's (Rubén, 13-nov: «no quiero los
                    // que use Jellyfin»; with a photo, they were left with Jellyfin's).
                    // Only in Material: Galaxy goes through those without a photo, as it did
                    // (Jorge's style; independent review, 15-nov). And not the artists Apple Music
                    // is already known to have no logo for: they were gone through every time.
                    Who.WithoutPhoto -> m.artist.artwork == null || (
                        !galaxy() && com.rubengb.kalena.data.settings.ApplePicture.LOGO in kinds &&
                            !isApplesLogo(m.artist) && !knownWithoutLogo(m.artist)
                        )
                    is Who.Chosen -> m.artist.id in who.ids
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _progress.value = Progress(running = false, done = 0, total = 0, error = "No se pudo leer la lista de artistas de Jellyfin.")
            return
        }
        var photos = 0
        var logos = 0
        var changed = false
        artists.forEachIndexed { i, (artist, albums, songs) ->
            try {
                val look = looks.artist(artist.id, artist.name, albums, maxAgeMs, songs)
                if (look != null) {
                    val sent = sync(artist, look, kinds)
                    photos += sent.photos
                    logos += sent.logos
                    if (sent.photos + sent.logos + sent.others > 0) changed = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // This artist stays as it was; on with the next one.
            }
            _progress.value = Progress(running = true, done = i + 1, total = artists.size, photos = photos, logos = logos)
            // Gently: Apple's pages and the server, one artist at a time.
            delay(300)
        }
        if (changed) library.invalidate()
        _progress.value = Progress(running = false, done = artists.size, total = artists.size, photos = photos, logos = logos)
    }

    private data class Sent(val photos: Int, val logos: Int, val others: Int)

    /** Saves in Jellyfin each of Apple's pictures of [artist] that is missing there or changed. */
    private suspend fun sync(artist: Artist, look: ArtistLook, allKinds: Set<com.rubengb.kalena.data.settings.ApplePicture>): Sent = lock.withLock {
        // Its Apple pictures taken away (3.6.9): never put again.
        if (com.rubengb.kalena.data.edit.NoApplePictures.has(artist.id)) return@withLock Sent(0, 0, 0)
        // A photo changed by hand (Jorge, 10-nov) is not replaced by Apple's (nor its wide one). In
        // both styles since 3.5.0 (Jorge, 18-nov: «la única diferencia entre Galaxy y Material sea el
        // aspecto»; 24-nov, Omega: Material's page showed Apple's picture of another artist of the
        // same name over the one he had chosen, while the list showed his).
        val kinds = if (com.rubengb.kalena.data.edit.CustomArtistPhotos.has(artist.id)) {
            allKinds - com.rubengb.kalena.data.settings.ApplePicture.PHOTO - com.rubengb.kalena.data.settings.ApplePicture.WIDE
        } else allKinds
        val wanted = listOfNotNull(
            look.photo?.takeIf { com.rubengb.kalena.data.settings.ApplePicture.PHOTO in kinds }?.let { Triple(PRIMARY, it.url(1500), artist.artwork?.tag) },
            look.wide?.takeIf { com.rubengb.kalena.data.settings.ApplePicture.WIDE in kinds }?.let { Triple(BACKDROP, it.url(1920), artist.backdrop?.tag) },
            look.logo?.takeIf { com.rubengb.kalena.data.settings.ApplePicture.LOGO in kinds }?.let { Triple(LOGO, it.url(1600, png = true), artist.logo?.tag) },
        )
        var photos = 0
        var logos = 0
        var others = 0
        for ((type, url, tagNow) in wanted) {
            val key = "${artist.id}:$type"
            val saved = store?.get(key, Saved.serializer())
            if (!needsUpload(saved, url, tagNow)) continue
            if (!upload(artist.id, type, url, png = type == LOGO)) continue
            val newTag = tagAfterUpload(artist.id, type)
            store?.put(key, Saved.serializer(), Saved(url, newTag))
            if (type == PRIMARY) freshPhotos.value = freshPhotos.value + (artist.id to (newTag ?: "k${System.currentTimeMillis()}"))
            when (type) {
                PRIMARY -> photos++
                LOGO -> logos++
                else -> others++
            }
        }
        Sent(photos, logos, others)
    }

    /**
     * «Quitar imágenes de Apple Music» (3.6.9, Jorge, 26-nov: Justice's page in Jellyfin's own app
     * never loads, and only it has Kalena's pictures of one of 22 artists of that name): removes from
     * Jellyfin the artist's photo, wide pictures (all of them) and logo, whoever put them (the dialog
     * says so: on this device it is not known which device sent them), except a photo changed by hand
     * and, with it, the wide picture (as [sync], which leaves both). What was removed is forgotten
     * here; the artist is marked (before) so they are never put again. True when Jellyfin took every
     * removal (a picture already missing counts as removed).
     */
    suspend fun removeApplePictures(artistId: String): Boolean = lock.withLock {
        val byHand = com.rubengb.kalena.data.edit.CustomArtistPhotos.has(artistId)
        val wides = if (byHand) 0 else runCatching {
            val userId = session.activeSession()?.userId ?: return@runCatching 1
            api.item(artistId, userId).backdropImageTags?.size ?: 0
        }.getOrDefault(1)
        val removals = buildList {
            if (!byHand) add(PRIMARY to 0)
            // From the last: removing one moves those after it down.
            for (i in wides - 1 downTo 0) add(BACKDROP to i)
            add(LOGO to 0)
        }
        var ok = true
        for ((type, index) in removals) {
            val r = runCatching { api.deleteItemImage(artistId, type, index) }.getOrNull()
            if (r != null && (r.isSuccessful || r.code() == 404)) store?.remove("$artistId:$type") else ok = false
        }
        freshPhotos.value = freshPhotos.value - artistId
        library.invalidate()
        ok
    }

    /** Jellyfin's tag for the picture of [type] just saved, to notice later if it is replaced. */
    private suspend fun tagAfterUpload(artistId: String, type: String): String? = try {
        val userId = session.activeSession()?.userId ?: return null
        val item = api.item(artistId, userId)
        if (type == BACKDROP) item.backdropImageTags?.firstOrNull() else item.imageTags?.get(type)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Downloads [url] and saves it as the artist's picture of [type] in Jellyfin. */
    private suspend fun upload(artistId: String, type: String, url: String, png: Boolean): Boolean {
        val bytes = withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).build()).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
        } ?: return false
        val body = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            .toRequestBody((if (png) "image/png" else "image/jpeg").toMediaType())
        return api.uploadItemImage(artistId, type, 0, body).isSuccessful
    }

    companion object {
        private const val PRIMARY = "Primary"
        private const val BACKDROP = "Backdrop"
        private const val LOGO = "Logo"

        /**
         * Whether Apple's picture [url] has to be sent: Jellyfin has none ([tagNow] null), Kalena
         * never sent one, Apple changed it, or Jellyfin's is not the one Kalena sent (its tag
         * changed). When Jellyfin's tag after sending was not known, a picture there counts as ours.
         */
        /**
         * Whether Jellyfin's picture (its tag [tagNow]) is the one Kalena saved ([saved]): saved and
         * not replaced since (a tag unknown after saving counts as Kalena's, as in [needsUpload]).
         */
        internal fun isOurs(saved: Saved?, tagNow: String?): Boolean =
            tagNow != null && saved != null && (saved.tag == null || saved.tag == tagNow)

        internal fun needsUpload(saved: Saved?, url: String, tagNow: String?): Boolean = when {
            tagNow == null -> true
            saved == null -> true
            saved.url != url -> true
            saved.tag != null && saved.tag != tagNow -> true
            else -> false
        }
    }
}
