package com.rubengb.kalena.lyricsai

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The slow part of a sync, which does not depend on the lyric: the two voices of the karaoke
 * separation (16 kHz mono) and what the alignment model hears in each. Kept for the last songs
 * so that syncing a song again (after fixing its lyric) skips straight to placing the words,
 * with exactly the same result and a fraction of the battery.
 */
class Separated(val monoA: FloatArray, val monoB: FloatArray, val a: Voice, val b: Voice)

interface SeparationCache {
    fun load(): Separated?
    fun save(separated: Separated)
}

/**
 * [SeparationCache] in files of [dir], one per song version ([key]: song, size of its file and
 * the AI's version), keeping only the [keep] most recent ones (a song takes ~30 MB).
 */
class FileSeparationCache(private val dir: File, key: String, private val keep: Int = 3) : SeparationCache {
    private val file = File(dir, key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".voces")

    override fun load(): Separated? = runCatching {
        DataInputStream(file.inputStream().buffered(1 shl 16)).use { input ->
            if (input.readInt() != MAGIC) return null
            val monoA = input.readFloats()
            val monoB = input.readFloats()
            val a = input.readVoice()
            val b = input.readVoice()
            file.setLastModified(System.currentTimeMillis())
            Separated(monoA, monoB, a, b)
        }
    }.getOrNull()

    override fun save(separated: Separated) {
        runCatching {
            dir.mkdirs()
            val part = File(dir, file.name + ".part")
            DataOutputStream(part.outputStream().buffered(1 shl 16)).use { out ->
                out.writeInt(MAGIC)
                out.writeFloats(separated.monoA)
                out.writeFloats(separated.monoB)
                out.writeVoice(separated.a)
                out.writeVoice(separated.b)
            }
            if (!part.renameTo(file)) part.delete()
            dir.listFiles { f -> f.name.endsWith(".voces") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(keep)
                ?.forEach { it.delete() }
        }
    }

    private fun DataOutputStream.writeVoice(v: Voice) {
        writeUTF(v.name)
        writeInt(v.classes)
        writeDouble(v.frameMs)
        writeFloats(v.emissions)
        writeInt(v.energy.size)
        val buffer = ByteBuffer.allocate(v.energy.size * 8).order(ByteOrder.BIG_ENDIAN)
        buffer.asDoubleBuffer().put(v.energy)
        write(buffer.array())
    }

    private fun DataInputStream.readVoice(): Voice {
        val name = readUTF()
        val classes = readInt()
        val frameMs = readDouble()
        val emissions = readFloats()
        val n = readInt()
        val bytes = ByteArray(n * 8)
        readFully(bytes)
        val energy = DoubleArray(n)
        ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN).asDoubleBuffer().get(energy)
        return Voice(name, emissions, classes, frameMs, energy)
    }

    private fun DataOutputStream.writeFloats(values: FloatArray) {
        writeInt(values.size)
        val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.BIG_ENDIAN)
        buffer.asFloatBuffer().put(values)
        write(buffer.array())
    }

    private fun DataInputStream.readFloats(): FloatArray {
        val n = readInt()
        val bytes = ByteArray(n * 4)
        readFully(bytes)
        return FloatArray(n).also { ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN).asFloatBuffer().get(it) }
    }

    private companion object {
        const val MAGIC = 0x4B414C31 // «KAL1»
    }
}
