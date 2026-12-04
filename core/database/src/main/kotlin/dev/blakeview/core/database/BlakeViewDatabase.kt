package dev.blakeview.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.blakeview.core.database.dao.AlbumDao
import dev.blakeview.core.database.dao.HashDao
import dev.blakeview.core.database.dao.MediaDao
import dev.blakeview.core.database.dao.TrashDao
import dev.blakeview.core.database.entity.AlbumEntity
import dev.blakeview.core.database.entity.AlbumItemEntity
import dev.blakeview.core.database.entity.FileHashEntity
import dev.blakeview.core.database.entity.MediaEntity
import dev.blakeview.core.database.entity.TrashEntryEntity
import javax.inject.Singleton

@Database(
    entities = [
        MediaEntity::class,
        AlbumEntity::class,
        AlbumItemEntity::class,
        TrashEntryEntity::class,
        FileHashEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class BlakeViewDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun albumDao(): AlbumDao
    abstract fun trashDao(): TrashDao
    abstract fun hashDao(): HashDao

    companion object {
        const val NAME = "blakeview.db"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): BlakeViewDatabase =
        Room.databaseBuilder(context, BlakeViewDatabase::class.java, BlakeViewDatabase.NAME)
            // The media table is only a cache of MediaStore and can always be rebuilt.
            // Albums are user data: future schema versions must ship real migrations.
            .build()

    @Provides fun mediaDao(db: BlakeViewDatabase): MediaDao = db.mediaDao()
    @Provides fun albumDao(db: BlakeViewDatabase): AlbumDao = db.albumDao()
    @Provides fun trashDao(db: BlakeViewDatabase): TrashDao = db.trashDao()
    @Provides fun hashDao(db: BlakeViewDatabase): HashDao = db.hashDao()
}
