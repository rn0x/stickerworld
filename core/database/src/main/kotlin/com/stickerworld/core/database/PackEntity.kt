package com.stickerworld.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "packs",
    indices = [Index(value = ["identifier"], unique = true)],
)
data class PackEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "identifier")
    val identifier: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "publisher")
    val publisher: String,
    @ColumnInfo(name = "animated")
    val animated: Boolean,
    @ColumnInfo(name = "tray_file")
    val trayFile: String,
    @ColumnInfo(name = "image_data_version")
    val imageDataVersion: String,
    @ColumnInfo(name = "source")
    val source: String,
    @ColumnInfo(name = "sort_index")
    val sortIndex: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "added_to_whatsapp")
    val addedToWhatsapp: Boolean,
    @ColumnInfo(name = "added_to_business")
    val addedToBusiness: Boolean,
    @ColumnInfo(name = "last_checked_at")
    val lastCheckedAt: Long?,
)
