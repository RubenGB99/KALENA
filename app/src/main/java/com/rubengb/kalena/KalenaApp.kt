package com.rubengb.kalena

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.rubengb.kalena.di.AppContainer
import kotlinx.coroutines.launch

class KalenaApp : Application(), SingletonImageLoader.Factory {

    /** Lazy so that the ArtworkProvider (created before onCreate) can reach it safely. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        com.rubengb.kalena.core.CrashLog.install(this)
        // Closed by an error a moment ago: nothing starts until its screen is seen (MainActivity).
        if (com.rubengb.kalena.core.CrashLog.recent(this) != null) return
        container // eager init: starts network monitoring, session restore and sync
        // Inicio's sections change each time Kalena is opened (Inmersivo, 27-oct).
        com.rubengb.kalena.ui.home.HomeSession.install()
        com.rubengb.kalena.data.update.UpdateCheckWorker.schedule(this)
        com.rubengb.kalena.data.artwork.ArtistPhotosWorker.schedule(this)
        // Albums' genres from Apple Music (Buscar, Inicio's moods; Rubén, 27-oct).
        container.appScope.launch { container.appleGenres.load() }
        com.rubengb.kalena.data.artwork.AppleGenresWorker.start(this)
        removeLyricsAi()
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
