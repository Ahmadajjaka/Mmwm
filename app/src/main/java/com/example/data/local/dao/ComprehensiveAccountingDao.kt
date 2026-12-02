package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.local.entity.OtherAssetEntity
import com.example.data.local.entity.StocktakeItemEntity
import com.example.data.local.entity.StocktakeSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ComprehensiveAccountingDao {
    // Stocktake Sessions
    @Query("SELECT * FROM stocktake_sessions WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 100")
    fun observeStocktakeSessions(): Flow<List<StocktakeSessionEntity>>

    @Query("SELECT * FROM stocktake_sessions ORDER BY createdAt DESC")
    suspend fun getAllStocktakeSessionsOnce(): List<StocktakeSessionEntity>

    @Upsert
    suspend fun insertStocktakeSession(session: StocktakeSessionEntity)

    @Upsert
    suspend fun insertStocktakeSessions(sessions: List<StocktakeSessionEntity>)

    // Stocktake Items
    @Query("SELECT * FROM stocktake_items WHERE sessionId = :sessionId AND isDeleted = 0 ORDER BY differenceValueUsd ASC")
    suspend fun getStocktakeItemsForSession(sessionId: String): List<StocktakeItemEntity>

    @Query("SELECT * FROM stocktake_items ORDER BY createdAt DESC")
    suspend fun getAllStocktakeItemsOnce(): List<StocktakeItemEntity>

    @Upsert
    suspend fun insertStocktakeItems(items: List<StocktakeItemEntity>)

    // Other Assets
    @Query("SELECT * FROM other_assets WHERE isDeleted = 0 ORDER BY acquiredAt DESC")
    fun observeOtherAssets(): Flow<List<OtherAssetEntity>>

    @Query("SELECT * FROM other_assets ORDER BY acquiredAt DESC")
    suspend fun getAllOtherAssetsOnce(): List<OtherAssetEntity>

    @Upsert
    suspend fun insertOtherAsset(asset: OtherAssetEntity)

    @Upsert
    suspend fun insertOtherAssets(assets: List<OtherAssetEntity>)

    @Query("UPDATE other_assets SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDeleteOtherAsset(id: String, now: Long = System.currentTimeMillis())

    // Monthly Report Archives
    @Query("SELECT * FROM monthly_report_archives WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 120")
    fun observeMonthlyArchives(): Flow<List<MonthlyReportArchiveEntity>>

    @Query("SELECT * FROM monthly_report_archives WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getMonthlyArchiveById(id: String): MonthlyReportArchiveEntity?

    @Query("SELECT * FROM monthly_report_archives ORDER BY createdAt DESC")
    suspend fun getAllMonthlyArchivesOnce(): List<MonthlyReportArchiveEntity>

    @Upsert
    suspend fun upsertMonthlyArchive(archive: MonthlyReportArchiveEntity)

    @Upsert
    suspend fun insertMonthlyArchives(archives: List<MonthlyReportArchiveEntity>)

    @Query("UPDATE monthly_report_archives SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDeleteMonthlyArchive(id: String, now: Long = System.currentTimeMillis())
}
