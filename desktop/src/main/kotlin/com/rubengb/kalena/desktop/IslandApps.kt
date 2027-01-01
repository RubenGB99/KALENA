package com.rubengb.kalena.desktop

/**
 * Other programs that already show Kalena's song over the desktop (Jorge, 1-ene: WindLion's island, which reads
 * Windows' media panel): while one is open, Kalena does not put its own floating cover next to it.
 */
object IslandApps {
    private val names = listOf("windlion")

    /** One of them is running now. */
    fun running(): Boolean = runCatching {
        ProcessHandle.allProcesses().anyMatch { p ->
            val cmd = p.info().command().orElse("").substringAfterLast('\\').substringAfterLast('/').lowercase()
            names.any { cmd.contains(it) }
        }
    }.getOrDefault(false)
}
