package com.rubengb.kalena

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.rubengb.kalena.di.AppContainer

class KalenaApp : Application(), SingletonImageLoader.Factory {

    /** Lazy so that the ArtworkProvider (created before onCreate) can reach it safely. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        com.rubengb.kalena.core.CrashLog.install(this)
        // Closed by an error a moment ago: nothing starts until its screen is seen (MainActivity).
        if (com.rubengb.kalena.core.CrashLog.recent(this) != null) return
        container // eager init: starts network monitoring, session restore and sync
        // Inicio's first covers (its pills) from the phone into memory while the screen is built.
        container.appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val feed = container.library.cachedHomeFeed() ?: return@runCatching
                val pills = feed.quickAccess.filter { it.localCover == null }
                com.rubengb.kalena.data.artwork.ArtworkPrefetch.warm(
                    this@KalenaApp, container.imageLoader,
                    pills.mapNotNull { it.artwork },
                    com.rubengb.kalena.ui.components.ArtSize.SMALL.px,
                    software = pills.filter { it.kind == com.rubengb.kalena.domain.model.ContextType.ARTIST }.mapNotNull { it.artwork }.toSet(),
                )
            }
        }
        com.rubengb.kalena.data.update.UpdateCheckWorker.schedule(this)
        com.rubengb.kalena.data.artwork.ArtistPhotosWorker.schedule(this)
        com.rubengb.kalena.data.artwork.MotionCoversWorker.schedule(this)
        removeLyricsAi()
        // Changed to Material (or lrc.red turned off or on): the lyrics just seen are asked again.
        container.appScope.launch {
            // (From the value saved: until it is read the settings are the defaults.)
            val saved = container.settings.load().lyricsFromInternet
            container.settings.settings.map { it.lyricsFromInternet }.dropWhile { it != saved }.distinctUntilChanged().drop(1).collect { on ->
                container.lyrics.invalidate()
                if (on) runCatching { com.rubengb.kalena.data.lyrics.LyricsUpgradeWorker.resume(this@KalenaApp, container.lyricsUpgrade) }
            }
        }
        // «Mejorar todas las letras» going on and waiting for its turn: Kalena on screen starts it now (3.1.4).
        container.appScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                    container.appScope.launch {
                        runCatching { com.rubengb.kalena.data.lyrics.LyricsUpgradeWorker.resume(this@KalenaApp, container.lyricsUpgrade) }
                    }
                }
            })
        }
    }

    /**
     * The lyrics editor's AI and «Karaoke para toda la biblioteca» were removed in 2.14.0: their
     * pending work is cancelled and what they left on the device (the AI models, ~860 MB, results
     * and settings) is deleted. Lyrics already saved in Jellyfin are not touched.
     */
    private fun removeLyricsAi() {
        val wm = androidx.work.WorkManager.getInstance(this)
        listOf("lyrics-ai", "library-lyrics", "library-lyrics-ai").forEach { wm.cancelAllWorkByTag(it) }
        listOf("letras-biblioteca", "letras-biblioteca-diario", "letras-biblioteca-ia").forEach { wm.cancelUniqueWork(it) }
        Thread {
            listOf(java.io.File(filesDir, "ia"), java.io.File(filesDir, "letras-biblioteca"), java.io.File(cacheDir, "ia"))
                .forEach { if (it.exists()) it.deleteRecursively() }
            listOf("lyrics_ai", "library_lyrics").forEach { deleteSharedPreferences(it) }
        }.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = container.imageLoader
}
