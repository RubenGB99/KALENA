package com.rubengb.kalena.data.recognition

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Test-phase record of every identification attempt, to judge how reliable the provider is
 * (right song, right version, ISRC, Spotify link, response time, errors). It only holds text
 * metadata: never audio, never the token. Kept in the app's private files, at most
 * [MAX_ENTRIES] attempts; the user can copy it or delete it from "Identificar canción".
 */
class RecognitionTrialLog(private val file: File, private val json: Json) {

    @Serializable
    data class Entry(
        val time: Long,
        val provider: String,
        /** found / no_match / error / not_sent */
        val outcome: String,
        val responseMs: Long? = null,
        val clipMs: Long? = null,
        val error: String? = null,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val releaseDate: String? = null,
        val label: String? = null,
        val isrc: String? = null,
        val durationMs: Long? = null,
        val spotifyUrl: String? = null,
        val spotifyName: String? = null,
        val spotifyArtists: String? = null,
        val spotifyAlbum: String? = null,
        val spotifyIsrc: String? = null,
        val spotifyDurationMs: Long? = null,
        /** absent / invalid_url / isrc_match / title_artist_match / mismatch */
        val spotifyCheck: String? = null,
        val spotifyOffered: Boolean = false,
        val details: Map<String, String?> = emptyMap(),
    )

    private val mutex = Mutex()
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) { mutex.withLock { _count.value = readLines().size } }

    suspend fun add(entry: Entry) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val lines = (readLines() + json.encodeToString(Entry.serializer(), entry)).takeLast(MAX_ENTRIES)
            file.parentFile?.mkdirs()
            file.writeText(lines.joinToString("\n", postfix = "\n"))
            _count.value = lines.size
        }
    }

    /** All attempts as JSON lines (one per attempt), oldest first. */
    suspend fun export(): String = withContext(Dispatchers.IO) { mutex.withLock { readLines().joinToString("\n") } }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            file.delete()
            _count.value = 0
        }
    }

    private fun readLines(): List<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()

    companion object {
        const val MAX_ENTRIES = 300
    }
}
