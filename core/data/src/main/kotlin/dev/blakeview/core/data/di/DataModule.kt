package dev.blakeview.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.blakeview.core.data.mediastore.MediaStoreGateway
import dev.blakeview.core.data.mediastore.MediaStoreSource

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    abstract fun mediaStoreGateway(source: MediaStoreSource): MediaStoreGateway
}
