package com.stickerworld.data.provider

import android.content.Context
import com.stickerworld.core.database.PackDao
import com.stickerworld.core.whatsapp.ProviderPack
import com.stickerworld.core.whatsapp.ProviderSticker
import com.stickerworld.core.whatsapp.StickerProviderDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StickerProviderDataSourceImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: PackDao,
    ) : StickerProviderDataSource {
        override fun findPack(identifier: String): ProviderPack? {
            val pack = dao.findPackByIdentifier(identifier) ?: return null
            val stickers = dao.getStickers(pack.id)
            return ProviderPack(
                identifier = pack.identifier,
                name = pack.name,
                publisher = pack.publisher,
                trayFile = pack.trayFile,
                animated = pack.animated,
                imageDataVersion = pack.imageDataVersion,
                stickers =
                    stickers.map { sticker ->
                        ProviderSticker(
                            fileName = sticker.fileName,
                            emojis = sticker.emojis,
                            accessibilityText = sticker.accessibilityText,
                            soundFileName = sticker.soundFileName,
                        )
                    },
            )
        }

        override fun contentIdentifiers(): List<String> = dao.getAllPacks().map { it.identifier }

        override fun packDirectory(identifier: String): File? {
            val pack = dao.findPackByIdentifier(identifier) ?: return null
            return File(File(context.filesDir, "packs"), pack.id)
        }
    }
