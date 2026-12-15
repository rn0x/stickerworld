package com.stickerworld.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            StickerWorldDatabase::class.java,
        )

    @Test
    fun migrate1To2CreatesCatalogInstalls() {
        helper.createDatabase(TEST_DB, 1).close()
        val database = helper.runMigrationsAndValidate(TEST_DB, 2, true, DatabaseModule.MIGRATION_1_2)
        database.query("SELECT name FROM sqlite_master WHERE type='table' AND name='catalog_installs'").use { cursor ->
            assertTrue(cursor.moveToFirst())
        }
        database.close()
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
