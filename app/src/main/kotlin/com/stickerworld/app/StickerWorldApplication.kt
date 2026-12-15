package com.stickerworld.app

import android.app.Application
import com.stickerworld.core.common.di.ApplicationScope
import com.stickerworld.core.common.logging.AppLogging
import com.stickerworld.data.archive.LegacyBundledCleaner
import com.stickerworld.domain.PackIntegrityRepair
import com.stickerworld.domain.RemoteLibraryRepository
import com.stickerworld.domain.SoundFormatMigrator
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class StickerWorldApplication : Application() {
    @Inject
    lateinit var legacyBundledCleaner: LegacyBundledCleaner

    @Inject
    lateinit var soundFormatMigrator: SoundFormatMigrator

    @Inject
    lateinit var packIntegrityRepair: PackIntegrityRepair

    @Inject
    lateinit var remoteLibraryRepository: RemoteLibraryRepository

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        AppLogging.plant(isDebuggable = BuildConfig.DEBUG)
        remoteLibraryRepository.start()
        applicationScope.launch {
            legacyBundledCleaner.cleanLegacyBundledPacks()
            soundFormatMigrator.migrateLegacySounds()
            packIntegrityRepair.repairPacks()
        }
    }
}
