package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * «Fotos y logos de Apple Music» (2.17.0, Rubén: «habrá que cambiar todas las fotos de todos los
 * artistas que tengo, y poner los logos quien lo tenga»). Goes through every artist and, for each
 * one Apple Music has (same name and one of its albums there), saves in Jellyfin its photo, its
 * wide header picture as background and its logo when it has one. The others stay as they are.
 * Needs an administrator; the pictures replaced cannot be brought back from Kalena.
 */
class ArtistPhotos(
    private val api: JellyfinApi,
    private val library: LibraryRepository,
    private val looks: AppleLooks,
    private val client: OkHttpClient,
    private val scope: CoroutineScope,
) {
    data class Progress(
        val running: Boolean,
        val done: Int,
        val total: Int,
        val photos: Int = 0,
        val logos: Int = 0,
        val error: String? = null,
    )

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { run() }
    }

    fun stop() {
        job?.cancel()
        _progress.value = _progress.value?.copy(running = false)
    }

    private suspend fun run() {
        _progress.value = Progress(running = true, done = 0, total = 0)
        val artists = try {
            library.albumArtistsWithAlbums()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _progress.value = Progress(running = false, done = 0, total = 0, error = "No se pudo leer la lista de artistas de Jellyfin.")
            return
        }
        var photos = 0
        var logos = 0
        artists.forEachIndexed { i, (artist, albums) ->
            try {
                val look = looks.artist(artist.id, artist.name, albums)
                if (look != null) {
                    look.photo?.let { if (save(artist.id, "Primary", it.url(1500), png = false)) photos++ }
                    look.wide?.let { save(artist.id, "Backdrop", it.url(1920), png = false) }
                    look.logo?.let { if (save(artist.id, "Logo", it.url(1600, png = true), png = true)) logos++ }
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
        library.invalidate()
        _progress.value = Progress(running = false, done = artists.size, total = artists.size, photos = photos, logos = logos)
    }

    /** Downloads [url] and saves it as the artist's picture of [type] in Jellyfin. */
    private suspend fun save(artistId: String, type: String, url: String, png: Boolean): Boolean {
        val bytes = withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).build()).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
        } ?: return false
        val body = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            .toRequestBody((if (png) "image/png" else "image/jpeg").toMediaType())
        return api.uploadItemImage(artistId, type, 0, body).isSuccessful
    }
}
