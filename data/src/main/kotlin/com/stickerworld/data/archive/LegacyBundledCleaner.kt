package com.stickerworld.data.archive

import android.content.Context
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.database.PackDao
import com.stickerworld.domain.PackOrigin
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Public packs are no longer shipped inside the APK. Old installs still have
 * BUNDLED rows from earlier versions; drop them once so the online catalog is
 * the only source of public packs.
 */
@Singleton
class LegacyBundledCleaner
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: PackDao,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) {
        suspend fun cleanLegacyBundledPacks() =
            withContext(ioDispatcher) {
                val packsRoot = File(context.filesDir, PACKS_DIRECTORY)
                for (pack in dao.getAllPacks()) {
                    if (pack.source != PackOrigin.BUNDLED.name) continue
                    dao.deleteCatalogInstallByPack(pack.id)
                    dao.deletePack(pack.id)
                    File(packsRoot, pack.id).deleteRecursively()
                }
            }

        private companion object {
            const val PACKS_DIRECTORY = "packs"
        }
    }
