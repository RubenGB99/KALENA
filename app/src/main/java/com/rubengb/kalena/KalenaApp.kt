package com.rubengb.kalena

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.rubengb.kalena.di.AppContainer

class KalenaApp : Application(), ImageLoaderFactory {

    /** Lazy so that the ArtworkProvider (created before onCreate) can reach it safely. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container // eager init: starts network monitoring, session restore and sync
        com.rubengb.kalena.data.update.UpdateCheckWorker.schedule(this)
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}
