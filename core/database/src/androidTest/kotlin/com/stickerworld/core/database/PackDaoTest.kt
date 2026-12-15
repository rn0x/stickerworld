package com.stickerworld.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PackDaoTest {
    private lateinit var database: StickerWorldDatabase
    private lateinit var dao: PackDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room.inMemoryDatabaseBuilder(context, StickerWorldDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = database.packDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun pack(
        id: String = "pack-1",
        identifier: String = "stw_test",
    ): PackEntity =
        PackEntity(
            id = id,
            identifier = identifier,
            name = "Test pack",
            publisher = "Sticker World",
            animated = false,
            trayFile = "tray.png",
            imageDataVersion = "v1",
            source = "CREATED",
            sortIndex = 0,
            createdAt = 1L,
            updatedAt = 1L,
            addedToWhatsapp = false,
            addedToBusiness = false,
            lastCheckedAt = null,
        )

    private fun sticker(
        id: String,
        packId: String,
        index: Int,
    ): StickerEntity =
        StickerEntity(
            id = id,
            packId = packId,
            fileName = "%03d.webp".format(index),
            soundFileName = null,
            emojis = "😀",
            accessibilityText = "Sticker",
            width = 512,
            height = 512,
            bytes = 1000,
            durationMs = 0,
            frameCount = 1,
            sortIndex = index,
            createdAt = 1L,
        )

    @Test
    fun packsAndStickersArePersisted() =
        kotlinx.coroutines.runBlocking {
            dao.insertPack(pack())
            dao.insertSticker(sticker("s1", "pack-1", 1))
            dao.insertSticker(sticker("s2", "pack-1", 2))

            val stored = dao.getPack("pack-1")
            assertNotNull(stored)
            assertEquals(2, dao.loadStickers("pack-1").size)
            assertEquals(2, dao.countStickers("pack-1"))
            assertEquals("stw_test", dao.findPackByIdentifier("stw_test")?.identifier)
        }

    @Test
    fun deletingAPackCascadesToStickers() =
        kotlinx.coroutines.runBlocking {
            dao.insertPack(pack())
            dao.insertSticker(sticker("s1", "pack-1", 1))

            dao.deletePack("pack-1")

            assertEquals(0, dao.loadStickers("pack-1").size)
            assertEquals(0, dao.countStickers("pack-1"))
        }
}
