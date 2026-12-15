package com.stickerworld.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stickers",
    foreignKeys = [
        ForeignKey(
            entity = PackEntity::class,
            parentColumns = ["id"],
            childColumns = ["pack_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["pack_id"]),
        Index(value = ["pack_id", "file_name"], unique = true),
    ],
)
data class StickerEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "pack_id")
    val packId: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "sound_file_name")
    val soundFileName: String?,
    @ColumnInfo(name = "emojis")
    val emojis: String,
    @ColumnInfo(name = "accessibility_text")
    val accessibilityText: String?,
    @ColumnInfo(name = "width")
    val width: Int,
    @ColumnInfo(name = "height")
    val height: Int,
    @ColumnInfo(name = "bytes")
    val bytes: Long,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "frame_count")
    val frameCount: Int,
    @ColumnInfo(name = "sort_index")
    val sortIndex: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
