package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "stocktake_sessions",
    indices = [
        Index("statusMode"),
        Index("createdAt"),
        Index("isDeleted")
    ]
)
data class StocktakeSessionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val statusMode: String, // PREVIEW_ONLY, RECONCILED
    val totalItemsCount: Int,
    val matchedItemsCount: Int,
    val varianceItemsCount: Int,
    val shortageUsd: Double,
    val surplusUsd: Double,
    val netVarianceUsd: Double,
    val exchangeRateAtStocktake: Double,
    val note: String? = null,
    val performedByUserId: String,
    val performedByUserName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "stocktake_items",
    foreignKeys = [
        ForeignKey(
            entity = StocktakeSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("sessionId"),
        Index("productId"),
        Index("isDeleted")
    ]
)
data class StocktakeItemEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val productId: String,
    val productName: String,
    val sku: String,
    val unitName: String,
    val systemQty: Double,
    val countedQtyInput: Double,
    val countedUnitName: String,
    val countedQtyInBaseUnit: Double,
    val differenceQty: Double,
    val unitCostUsd: Double,
    val differenceValueUsd: Double,
    val appliedAdjustment: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "other_assets",
    indices = [
        Index("assetType"),
        Index("acquiredAt"),
        Index("isDeleted")
    ]
)
data class OtherAssetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val assetType: String,
    val amountOriginal: Double,
    val currency: String = "USD",
    val exchangeRateAtCreation: Double,
    val amountUsd: Double,
    val note: String? = null,
    val acquiredAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "monthly_report_archives",
    indices = [
        Index("periodKey"),
        Index("periodMode"),
        Index("createdAt"),
        Index("isDeleted")
    ]
)
data class MonthlyReportArchiveEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val periodKey: String,
    val title: String,
    val periodMode: String,
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val exchangeRate: Double,
    val totalSalesUsd: Double,
    val totalPurchasesUsd: Double,
    val grossProfitUsd: Double,
    val netProfitUsd: Double,
    val operatingExpensesUsd: Double,
    val withdrawalsUsd: Double,
    val cashBalanceUsd: Double,
    val inventoryValueUsd: Double,
    val totalCapitalUsd: Double,
    val snapshotJson: String,
    val pdfPath: String? = null,
    val createdByUserName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdBy: String,
    val isDeleted: Boolean = false
)
