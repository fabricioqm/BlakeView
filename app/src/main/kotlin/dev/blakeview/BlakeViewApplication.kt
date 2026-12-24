package dev.blakeview

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import dev.blakeview.core.data.di.ApplicationScope
import dev.blakeview.core.data.settings.BackgroundRotation
import dev.blakeview.core.data.sync.MediaSyncController
import dev.blakeview.core.ui.image.BlakeViewImageLoader
import dev.blakeview.feature.viewer.editor.EditorCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class BlakeViewApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var syncController: MediaSyncController
    @Inject lateinit var backgroundRotation: BackgroundRotation
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Keeps the local index in sync with MediaStore while the app is visible.
        syncController.start()
        backgroundRotation.start()
        // Videos left behind if an export was cut short. Only what is older than this launch.
        val launchedAt = System.currentTimeMillis()
        appScope.launch(Dispatchers.IO) { EditorCache.clear(this@BlakeViewApplication, before = launchedAt) }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = BlakeViewImageLoader.create(context)
}
