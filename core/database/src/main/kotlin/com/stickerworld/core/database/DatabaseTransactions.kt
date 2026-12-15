package com.stickerworld.core.database

import androidx.room.withTransaction

/**
 * Runs [block] in one Room transaction. A sticker save touches several rows
 * (sticker, pack flags, image_data_version); without this a failure halfway
 * left a row pointing at files that were already deleted.
 *
 * Named `transaction` rather than `runInTransaction` so it never resolves to
 * the blocking `RoomDatabase.runInTransaction(Runnable)` member.
 */
suspend fun <T> StickerWorldDatabase.transaction(block: suspend () -> T): T = withTransaction(block)
