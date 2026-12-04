package dev.blakeview.core.data.repository

import android.content.Context
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.blakeview.core.data.di.IoDispatcher
import dev.blakeview.core.model.VolumeStats
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Capacity of internal storage and SD card (read locally with StatFs, no permission needed). */
@Singleton
class StorageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun volumes(): List<VolumeStats> = withContext(io) {
        val manager = context.getSystemService(StorageManager::class.java)
        manager.storageVolumes.mapNotNull { volume ->
            val dir = volume.directory ?: return@mapNotNull null
            runCatching {
                val stat = StatFs(dir.path)
                VolumeStats(
                    volumeName = if (volume.isPrimary) MediaStore.VOLUME_EXTERNAL_PRIMARY
                    else volume.mediaStoreVolumeName ?: dir.name.lowercase(),
                    label = volume.getDescription(context),
                    isPrimary = volume.isPrimary,
                    isRemovable = volume.isRemovable,
                    totalBytes = stat.totalBytes,
                    freeBytes = stat.availableBytes,
                )
            }.getOrNull()
        }
    }
}
