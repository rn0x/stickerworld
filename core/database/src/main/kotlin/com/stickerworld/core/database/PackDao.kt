package com.stickerworld.core.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class PackWithCount(
    @Embedded val pack: PackEntity,
    val stickerCount: Int,
)

@Suppress("TooManyFunctions") // One DAO for the small pack schema.
@Dao
interface PackDao {
    @Query(
        """
        SELECT p.*, (SELECT COUNT(*) FROM stickers s WHERE s.pack_id = p.id) AS stickerCount
        FROM packs p
        ORDER BY p.updated_at DESC
        """,
    )
    fun observePacks(): Flow<List<PackWithCount>>

    @Query("SELECT * FROM packs WHERE id = :packId")
    fun observePack(packId: String): Flow<PackEntity?>

    @Query("SELECT * FROM stickers WHERE pack_id = :packId ORDER BY sort_index ASC")
    fun observeStickers(packId: String): Flow<List<StickerEntity>>

    @Query("SELECT * FROM packs WHERE id = :packId")
    suspend fun getPack(packId: String): PackEntity?

    @Query("SELECT * FROM packs WHERE identifier = :identifier")
    fun findPackByIdentifier(identifier: String): PackEntity?

    @Query("SELECT * FROM packs ORDER BY sort_index ASC, created_at ASC")
    fun getAllPacks(): List<PackEntity>

    @Query("SELECT * FROM stickers WHERE pack_id = :packId ORDER BY sort_index ASC")
    fun getStickers(packId: String): List<StickerEntity>

    @Query("SELECT * FROM stickers WHERE pack_id = :packId ORDER BY sort_index ASC")
    suspend fun loadStickers(packId: String): List<StickerEntity>

    @Query("SELECT COUNT(*) FROM stickers WHERE pack_id = :packId")
    suspend fun countStickers(packId: String): Int

    @Query("SELECT COUNT(*) FROM packs WHERE source = :source")
    suspend fun countBySource(source: String): Int

    @Query("SELECT * FROM packs WHERE name = :name AND source = :source LIMIT 1")
    suspend fun findByNameAndSource(
        name: String,
        source: String,
    ): PackEntity?

    @Query("SELECT * FROM stickers WHERE id = :stickerId")
    suspend fun getSticker(stickerId: String): StickerEntity?

    @Query("SELECT * FROM stickers WHERE sound_file_name LIKE '%.opus'")
    suspend fun findOpusSounds(): List<StickerEntity>

    @Query(
        "SELECT * FROM stickers WHERE sound_file_name IS NOT NULL " +
            "AND sound_file_name NOT LIKE '%.opus'",
    )
    suspend fun findLegacySounds(): List<StickerEntity>

    @Query("UPDATE stickers SET sound_file_name = :fileName WHERE id = :stickerId")
    suspend fun updateSoundFileName(
        stickerId: String,
        fileName: String,
    )

    @Query("UPDATE stickers SET sound_file_name = NULL WHERE id = :stickerId")
    suspend fun clearSoundFileName(stickerId: String)

    @Insert
    suspend fun insertPack(pack: PackEntity)

    @Insert
    suspend fun insertSticker(sticker: StickerEntity)

    @Update
    suspend fun updatePack(pack: PackEntity)

    @Query(
        """
        UPDATE packs
        SET image_data_version = :version, updated_at = :updatedAt
        WHERE id = :packId
        """,
    )
    suspend fun updateVersion(
        packId: String,
        version: String,
        updatedAt: Long,
    )

    @Query(
        "UPDATE packs SET added_to_whatsapp = 1, added_to_business = :business, " +
            "last_checked_at = :now WHERE id = :packId",
    )
    suspend fun markAddedToWhatsApp(
        packId: String,
        business: Boolean,
        now: Long,
    )

    @Query("DELETE FROM stickers WHERE id = :stickerId")
    suspend fun deleteSticker(stickerId: String)

    @Query("DELETE FROM packs WHERE id = :packId")
    suspend fun deletePack(packId: String)

    @Query("SELECT * FROM catalog_installs")
    fun observeCatalogInstalls(): Flow<List<CatalogInstallEntity>>

    @Query("SELECT * FROM catalog_installs")
    suspend fun getCatalogInstalls(): List<CatalogInstallEntity>

    @Query("SELECT * FROM catalog_installs WHERE remote_id = :remoteId LIMIT 1")
    suspend fun findCatalogInstall(remoteId: String): CatalogInstallEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogInstall(install: CatalogInstallEntity)

    @Query("DELETE FROM catalog_installs WHERE remote_id = :remoteId")
    suspend fun deleteCatalogInstall(remoteId: String)

    @Query("DELETE FROM catalog_installs WHERE pack_id = :packId")
    suspend fun deleteCatalogInstallByPack(packId: String)
}
