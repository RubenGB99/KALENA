package com.rubengb.kalena.player.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import java.io.File
import java.util.concurrent.Executors

/**
 * 3.6.13 (Jorge, 5-dic: «en móvil y tablet las canciones tienen como micro cortes en el sonido y
 * en modo coche algunas directamente no tienen sonido»): what the player did with the sound, song
 * by song, newest first. Kept in a file of the phone (the last [capacity] lines), so what happened
 * in the car can still be read at home. Only what plays and how: never the server's address,
 * tokens nor anything of the account.
 */
class SoundLog(
    private val file: File?,
    private val capacity: Int = 400,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Entry(val at: Long, val text: String)

    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    /** One writer, off the audio and main threads: the log never holds the music up. */
    private val writer = if (file != null) Executors.newSingleThreadExecutor { r -> Thread(r, "kalena-sound-log").apply { isDaemon = true } } else null

    fun add(text: String) {
        _entries.updateAndGet { (listOf(Entry(clock(), text)) + it).take(capacity) }
        save()
    }

    fun clear() {
        _entries.value = emptyList()
        save()
    }

    /** Waits for the file to be written (tests). */
    internal fun awaitWrites() {
        writer?.submit {}?.get()
    }

    /** Writes what the log holds when the writer gets to it: never an older list after a newer one. */
    private fun save() {
        val target = file ?: return
        writer?.execute {
            val entries = _entries.value
            try {
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, target.name + ".tmp")
                tmp.writeText(entries.joinToString("\n") { "${it.at}\t${it.text.replace('\n', ' ')}" })
                tmp.renameTo(target)
            } catch (_: Exception) {
                // A log that could not be written is only a log: the music goes on.
            }
        }
    }

    private fun load(): List<Entry> = try {
        file?.takeIf { it.exists() }?.readLines()?.mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) null else line.substring(0, tab).toLongOrNull()?.let { Entry(it, line.substring(tab + 1)) }
        }?.take(capacity).orEmpty()
    } catch (_: Exception) {
        emptyList()
    }

    companion object {
        /** «1:05» for a position in milliseconds. */
        fun time(ms: Long): String {
            val s = (ms.coerceAtLeast(0) / 1000)
            return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
        }
    }
}
