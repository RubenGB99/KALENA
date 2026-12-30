package com.rubengb.kalena.desktop

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import kotlinx.coroutines.delay

/**
 * One Kalena at a time (Windows 1.9.0): the first holds a lock on a file of Kalena's folder; a
 * second one finds it held, leaves a note asking the first to come forward, and goes. The first
 * looks for that note every half second.
 */
class SingleInstance(dir: File) {
    private val lockFile = File(dir, "kalena.lock")
    private val showFile = File(dir, "kalena.show")
    private var lock: FileLock? = null

    /** True when this is the only Kalena (it keeps the lock until it closes). */
    fun claim(): Boolean = try {
        lockFile.parentFile?.mkdirs()
        val channel = RandomAccessFile(lockFile, "rw").channel
        lock = channel.tryLock()
        lock != null
    } catch (_: Exception) {
        // Without a way to know, it opens (never a Kalena that cannot open).
        true
    }

    fun askToShow() {
        runCatching { showFile.writeText(System.currentTimeMillis().toString()) }
    }

    /** Calls [show] each time a second Kalena asks (runs until its scope ends). */
    suspend fun listen(show: () -> Unit) {
        runCatching { showFile.delete() }
        while (true) {
            delay(500)
            // (The disk, never from the window's thread.)
            if (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { showFile.exists().also { if (it) runCatching { showFile.delete() } } }) show()
        }
    }
}
