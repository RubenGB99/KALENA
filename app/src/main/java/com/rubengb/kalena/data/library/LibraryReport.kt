package com.rubengb.kalena.data.library

import com.rubengb.kalena.data.artwork.AppleArt
import com.rubengb.kalena.data.artwork.AppleLooks
import com.rubengb.kalena.data.artwork.ArtistPhotos
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * «Revisar la biblioteca» (Rubén, 13-nov, 22:20: «si ayer no viste algo dudo que lo veas hoy»;
 * 22:21: «yo quiero que lo mires todo todito todo»). The tests use made-up songs, so what fails
 * with his own albums and artists was only found by him, one at a time. This goes through his whole
 * library, on his phone, as Kalena would show it, and writes down what does not come out: albums
 * not found in Apple Music, moving covers there that are not shown and why, artists without
 * Apple's photo or logo, songs without lyrics. Only names go in the file (no server, no ids, no
 * keys), for him to send.
 */
class LibraryReport(
    private val library: LibraryRepository,
    private val looks: AppleLooks,
    private val photos: ArtistPhotos,
    private val dir: File,
    private val scope: CoroutineScope,
    /** Whether Apple's moving cover (by its first picture) is the same picture as the album's cover. */
    private val sameCover: suspend (AppleArt, ArtworkRef?) -> Boolean?,
    private val version: String,
) {
    sealed interface State {
        data class Running(val stage: String, val done: Int, val total: Int) : State
        data class Done(val file: File, val summary: String) : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                run()
            } catch (e: CancellationException) {
                // Only this run's: stopped and started again at once, the new one's stays.
                if (job === coroutineContext[Job]) _state.value = null
                throw e
            } catch (e: Exception) {
                _state.value = State.Failed("No se pudo terminar: ${com.rubengb.kalena.core.AppError.from(e).message}")
            }
        }
    }

    fun stop() {
        job?.cancel()
        _state.value = null
    }

    private suspend fun run() {
        val out = StringBuilder()
        val now = java.time.LocalDateTime.now().withNano(0).withSecond(0).toString().replace('T', ' ')
        out.appendLine("Informe de la biblioteca de Kalena $version · $now")
        out.appendLine()

        // Albums.
        _state.value = State.Running("Leyendo tus álbumes…", 0, 0)
        val albums = library.allAlbums()
        val notFound = ArrayList<String>()
        val unchecked = ArrayList<String>()
        val otherName = ArrayList<String>()
        val moving = ArrayList<String>()
        val notShown = ArrayList<String>()
        var found = 0
        albums.forEachIndexed { i, a ->
            _state.value = State.Running("Álbumes en Apple Music", i, albums.size)
            val artist = a.artists.firstOrNull()?.name.orEmpty()
            val line = "$artist — ${a.title}"
            if (artist.isBlank()) { notFound += "${a.title} (sin artista en Jellyfin)"; return@forEachIndexed }
            // Apple not answering (no connection, «too many questions») is not «not in Apple
            // Music» (independent review, 15-nov): asked once more after a pause, else said apart.
            var match: com.rubengb.kalena.data.artwork.AlbumMatch? = null
            var failed = false
            for (attempt in 0..1) {
                failed = false
                match = guard { looks.albumMatch(a.id, a.title, artist, failed = { failed = true }) }
                if (!failed) break
                if (attempt == 0) delay(RETRY_PAUSE_MS)
            }
            if (match == null) { if (failed) unchecked += line else notFound += line; return@forEachIndexed }
            found++
            if (!AppleLooks.same(match.name, a.title)) otherName += "$line → en Apple: «${match.name}»"
            val video = guard { looks.albumVideo(a.id, a.title, artist) } ?: return@forEachIndexed
            when (guard { video.isOf { sameCover(it, a.artwork) } }) {
                true -> moving += line
                false -> if (!video.otherEdition) notShown += line + if (a.artwork == null) " (sin portada en Jellyfin)" else " (la portada de Jellyfin es otra imagen)"
                null -> notShown += "$line (no se pudo comparar la portada)"
            }
        }
        out.appendLine("ÁLBUMES: ${albums.size} · encontrados en Apple Music ${found} · con portada animada que se muestra ${moving.size}")
        section(out, "Álbumes que no se encuentran en Apple Music", notFound)
        if (unchecked.isNotEmpty()) section(out, "Álbumes que no se pudieron comprobar (Apple no respondió; revisar otra vez más tarde)", unchecked)
        section(out, "Álbumes encontrados con otro nombre (comprobar que es la misma edición)", otherName)
        section(out, "Portada animada en Apple Music que no se muestra", notShown)
        section(out, "Portada animada que se muestra", moving)

        // Artists.
        _state.value = State.Running("Leyendo tus artistas…", 0, 0)
        val artists = library.artistsWithMusic()
        val artistMissing = ArrayList<String>()
        val noPhoto = ArrayList<String>()
        val logoNotApples = ArrayList<String>()
        val noLogoInApple = ArrayList<String>()
        // 3.5.1 (Jorge, 24-nov: «no tendré que ir artista por artista…»): what to look at.
        val namesakes = ArrayList<String>()
        var artistFound = 0
        artists.forEachIndexed { i, m ->
            _state.value = State.Running("Artistas en Apple Music", i, artists.size)
            val look = guard { looks.artist(m.artist.id, m.artist.name, m.albums, AppleLooks.FOUND_KEEP_MS, m.songs) }
            if (look == null) { artistMissing += m.artist.name + if (m.albums.isEmpty()) " (sin álbumes propios)" else ""; return@forEachIndexed }
            artistFound++
            if (m.artist.artwork == null) noPhoto += m.artist.name + if (look.photo != null) " (Apple sí tiene foto)" else ""
            if (look.namesakes > 0 && !com.rubengb.kalena.data.edit.CustomArtistPhotos.has(m.artist.id)) {
                namesakes += m.artist.name + " (${look.namesakes + 1} con ese nombre en Apple Music)"
            }
            if (look.logo == null) noLogoInApple += m.artist.name
            else if (guard { photos.isApplesLogo(m.artist) } != true) logoNotApples += m.artist.name
        }
        out.appendLine()
        out.appendLine("ARTISTAS: ${artists.size} · encontrados en Apple Music $artistFound")
        section(out, "Artistas que no se encuentran en Apple Music", artistMissing)
        section(out, "Artistas sin foto en Jellyfin", noPhoto)
        section(out, "Artistas con otros del mismo nombre en Apple Music (mirar que la foto sea la suya; si no, cambiarla a mano)", namesakes)
        section(out, "Artistas con logo en Apple Music que no tienen el de Apple en Jellyfin", logoNotApples)
        section(out, "Artistas sin logo en Apple Music (sale su nombre)", noLogoInApple)

        // Lyrics.
        _state.value = State.Running("Leyendo tus canciones…", 0, 0)
        val songs = library.allSongsBare()
        val noLyrics = songs.filter { it.hasLyrics != true }.map { "${it.artistLine} — ${it.title}" }.sorted()
        out.appendLine()
        out.appendLine("CANCIONES: ${songs.size} · sin letra en Jellyfin ${noLyrics.size}")
        section(out, "Canciones sin letra en Jellyfin", noLyrics)

        dir.mkdirs()
        val file = File(dir, "informe-kalena.txt")
        file.writeText(out.toString())
        _state.value = State.Done(
            file,
            "${notFound.size} álbumes sin encontrar, ${notShown.size} portadas animadas sin mostrar, " +
                "${artistMissing.size} artistas sin encontrar, ${noLyrics.size} canciones sin letra.",
        )
    }

    private companion object {
        const val RETRY_PAUSE_MS = 5_000L
    }

    private fun section(out: StringBuilder, title: String, lines: List<String>) {
        out.appendLine()
        out.appendLine("$title (${lines.size}):")
        if (lines.isEmpty()) out.appendLine("  ninguno")
        lines.forEach { out.appendLine("  - $it") }
    }

    /** One album or artist that fails (no connection, Apple changed its pages) does not stop the rest. */
    private suspend fun <T> guard(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
