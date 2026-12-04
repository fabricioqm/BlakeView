package dev.blakeview

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import dev.blakeview.core.data.sync.MediaSyncController
import dev.blakeview.core.ui.image.BlakeViewImageLoader
import javax.inject.Inject

@HiltAndroidApp
class BlakeViewApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var syncController: MediaSyncController

    override fun onCreate() {
        super.onCreate()
        // Keeps the local index in sync with MediaStore while the app is visible.
        syncController.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = BlakeViewImageLoader.create(context)
}
