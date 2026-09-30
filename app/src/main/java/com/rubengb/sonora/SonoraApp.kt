package com.rubengb.sonora

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.rubengb.sonora.di.AppContainer

class SonoraApp : Application(), ImageLoaderFactory {

    /** Lazy so that the ArtworkProvider (created before onCreate) can reach it safely. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container // eager init: starts network monitoring, session restore and sync
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}
