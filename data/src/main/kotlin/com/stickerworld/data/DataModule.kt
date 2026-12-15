package com.stickerworld.data

import com.stickerworld.core.whatsapp.StickerProviderDataSource
import com.stickerworld.data.archive.ArchiveStickerWriter
import com.stickerworld.data.library.LibraryTransport
import com.stickerworld.data.library.RemoteLibraryRepositoryImpl
import com.stickerworld.data.library.UrlConnectionLibraryTransport
import com.stickerworld.data.media.AnimatedStickerBuilderImpl
import com.stickerworld.data.provider.StickerProviderDataSourceImpl
import com.stickerworld.data.repository.PackIntegrityRepairImpl
import com.stickerworld.data.repository.PackRepositoryImpl
import com.stickerworld.data.sound.SoundFormatMigratorImpl
import com.stickerworld.data.sound.SoundImporterImpl
import com.stickerworld.data.transfer.PackTransferImpl
import com.stickerworld.domain.AnimatedStickerBuilder
import com.stickerworld.domain.PackIntegrityRepair
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackTransfer
import com.stickerworld.domain.RemoteLibraryRepository
import com.stickerworld.domain.SoundFormatMigrator
import com.stickerworld.domain.SoundImporter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindPackRepository(repository: PackRepositoryImpl): PackRepository

    @Binds
    @Singleton
    abstract fun bindArchiveStickerWriter(repository: PackRepositoryImpl): ArchiveStickerWriter

    @Binds
    @Singleton
    abstract fun bindLibraryTransport(transport: UrlConnectionLibraryTransport): LibraryTransport

    @Binds
    @Singleton
    abstract fun bindRemoteLibraryRepository(repository: RemoteLibraryRepositoryImpl): RemoteLibraryRepository

    @Binds
    @Singleton
    abstract fun bindStickerProviderDataSource(dataSource: StickerProviderDataSourceImpl): StickerProviderDataSource

    @Binds
    @Singleton
    abstract fun bindSoundImporter(importer: SoundImporterImpl): SoundImporter

    @Binds
    @Singleton
    abstract fun bindSoundFormatMigrator(migrator: SoundFormatMigratorImpl): SoundFormatMigrator

    @Binds
    @Singleton
    abstract fun bindPackTransfer(transfer: PackTransferImpl): PackTransfer

    @Binds
    @Singleton
    abstract fun bindAnimatedStickerBuilder(builder: AnimatedStickerBuilderImpl): AnimatedStickerBuilder

    @Binds
    @Singleton
    abstract fun bindPackIntegrityRepair(repair: PackIntegrityRepairImpl): PackIntegrityRepair
}
