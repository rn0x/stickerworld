package com.stickerworld.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): StickerWorldDatabase =
        Room.databaseBuilder(
            context,
            StickerWorldDatabase::class.java,
            StickerWorldDatabase.NAME,
        ).addMigrations(MIGRATION_1_2)
            .build()

    val MIGRATION_1_2 =
        object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_installs` (" +
                        "`remote_id` TEXT NOT NULL, `pack_id` TEXT NOT NULL, " +
                        "`version` INTEGER NOT NULL, `sha256` TEXT NOT NULL, " +
                        "`installed_at` INTEGER NOT NULL, PRIMARY KEY(`remote_id`))",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_catalog_installs_pack_id` " +
                        "ON `catalog_installs` (`pack_id`)",
                )
            }
        }

    @Provides
    fun providePackDao(database: StickerWorldDatabase): PackDao = database.packDao()
}
