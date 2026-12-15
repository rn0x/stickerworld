package com.stickerworld.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Links a remote catalog entry to the local read-only pack installed from it. */
@Entity(
    tableName = "catalog_installs",
    indices = [Index(value = ["pack_id"], unique = true)],
)
data class CatalogInstallEntity(
    @PrimaryKey
    @ColumnInfo(name = "remote_id")
    val remoteId: String,
    @ColumnInfo(name = "pack_id")
    val packId: String,
    @ColumnInfo(name = "version")
    val version: Int,
    @ColumnInfo(name = "sha256")
    val sha256: String,
    @ColumnInfo(name = "installed_at")
    val installedAt: Long,
)
