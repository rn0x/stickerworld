package com.stickerworld.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [PackEntity::class, StickerEntity::class, CatalogInstallEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class StickerWorldDatabase : RoomDatabase() {
    abstract fun packDao(): PackDao

    companion object {
        const val NAME = "stickerworld.db"
    }
}
