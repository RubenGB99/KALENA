package com.rubengb.kalena.data.genres

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * What each song had in Jellyfin before Kalena changed its genre ([GenreWriter]). It is the only
 * copy, so it is not a cache: every note is added at the end of a file (nothing already written is ever
 * written again) and is on the disk for sure when [add] returns; when it cannot be, [add] throws
 * and the song is not changed. A line cut short (no room, phone off) spoils only itself.
 */
class GenreOriginals(private val dir: File) {
    /**
     * [genres]: what it had. [locked]: Kalena locked its genres (false: they already were). [put]: the genres
     * Kalena has put, to tell a genre changed by hand later. [back]: no longer to be restored.
     */
    @Serializable
    data class Note(val id: String, val genres: List<String> = emptyList(), val locked: Boolean = false, val put: List<String> = emptyList(), val back: Boolean = false)

    private val json = Json { ignoreUnknownKeys = true }
    private var known: Pair<String, HashMap<String, Note>>? = null

    private fun file(server: String) = File(dir, "genres-before-apple-" + server.filter { it.isLetterOrDigit() } + ".jsonl")

    /** Song id → its note. Throws when the file is there and cannot be read. */
    @Synchronized
    fun all(server: String): Map<String, Note> = HashMap(read(server))

    private fun read(server: String): HashMap<String, Note> {
        known?.takeIf { it.first == server }?.let { return it.second }
        val notes = HashMap<String, Note>()
        val f = file(server)
        if (f.exists()) f.forEachLine { line ->
            runCatching { json.decodeFromString(Note.serializer(), line) }.getOrNull()?.let { notes.take(it) }
        }
        known = server to notes
        return notes
    }

    /** The first note of a song is the good one: later ones only add what Kalena put. */
    private fun HashMap<String, Note>.take(n: Note) {
        if (n.back) { remove(n.id); return }
        val had = this[n.id]
        this[n.id] = had?.copy(put = (had.put + n.put).distinct()) ?: n
    }

    @Synchronized
    fun add(server: String, notes: List<Note>) {
        if (notes.isEmpty()) return
        val now = read(server)
        dir.mkdirs()
        val f = file(server)
        // After a line cut short, on a line of its own.
        val cut = f.length() > 0 && RandomAccessFile(f, "r").use { it.seek(it.length() - 1); it.read() != '\n'.code }
        FileOutputStream(f, true).use { out ->
            out.write(((if (cut) "\n" else "") + notes.joinToString("") { json.encodeToString(Note.serializer(), it) + "\n" }).toByteArray())
            out.fd.sync()
        }
        notes.forEach { now.take(it) }
        // Everything put back: nothing to keep.
        if (now.isEmpty()) f.delete()
    }
}
