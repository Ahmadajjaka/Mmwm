package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.data.local.entity.AdvisorMessageEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.SettingEntity
import com.example.data.local.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE isDeleted = 0 ORDER BY CASE WHEN role = 'ADMIN' THEN 0 ELSE 1 END, name ASC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE isDeleted = 0 AND isActive = 1 ORDER BY CASE WHEN role = 'ADMIN' THEN 0 ELSE 1 END, name ASC")
    fun observeActiveUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE role = 'ADMIN' AND isDeleted = 0 LIMIT 1")
    suspend fun getAdminUser(): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getUserById(id: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND isDeleted = 0")
    suspend fun countAdmins(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("UPDATE users SET isActive = :active, updatedAt = :updatedAt WHERE id = :id AND role != 'ADMIN'")
    suspend fun setWorkerActive(id: String, active: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE users SET isDeleted = 1, isActive = 0, updatedAt = :updatedAt WHERE id = :id AND role != 'ADMIN'")
    suspend fun softDeleteWorker(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE users SET firebaseUid = NULL, firebaseEmail = NULL, updatedAt = :updatedAt WHERE role = 'ADMIN'")
    suspend fun clearAdminFirebaseLink(updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM users ORDER BY createdAt ASC")
    suspend fun getAllUsersOnce(): List<UserEntity>

    @Upsert
    suspend fun upsertUsers(users: List<UserEntity>)
}

@Dao
interface SystemDao {
    // Settings
    @Query("SELECT * FROM settings WHERE isDeleted = 0")
    fun observeSettings(): Flow<List<SettingEntity>>

    @Query("SELECT * FROM settings WHERE settingKey = :key AND isDeleted = 0 LIMIT 1")
    suspend fun getSetting(key: String): SettingEntity?

    @Upsert
    suspend fun upsertSetting(setting: SettingEntity)

    // Audit Log (Append-Only — no UPDATE or DELETE methods exposed)
    @Query("SELECT * FROM audit_log WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 500")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_log WHERE isDeleted = 0 AND createdAt BETWEEN :startMillis AND :endMillis ORDER BY createdAt DESC")
    suspend fun getAuditLogsInRangeOnce(startMillis: Long, endMillis: Long): List<AuditLogEntity>

    @Query("SELECT COUNT(*) FROM audit_log WHERE isDeleted = 0 AND isUnusual = 1")
    fun observeUnusualAuditCount(): Flow<Int>

    @Upsert
    suspend fun insertAuditLog(log: AuditLogEntity)

    // Notifications
    @Query("SELECT * FROM notifications WHERE isDeleted = 0 ORDER BY isRead ASC, createdAt DESC LIMIT 200")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE isDeleted = 0 AND isRead = 0")
    fun observeUnreadNotificationCount(): Flow<Int>

    @Upsert
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1, updatedAt = :now WHERE id = :id")
    suspend fun markNotificationRead(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE notifications SET isRead = 1, updatedAt = :now WHERE isRead = 0")
    suspend fun markAllNotificationsRead(now: Long = System.currentTimeMillis())

    // Backups Log
    @Query("SELECT * FROM backups_log WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 100")
    fun observeBackups(): Flow<List<BackupLogEntity>>

    @Query("SELECT * FROM backups_log WHERE isDeleted = 0 AND backupType IN ('LOCAL', 'AUTO_LOCAL') AND status = 'SUCCESS' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLastSuccessfulLocalBackup(): BackupLogEntity?

    @Query("SELECT * FROM backups_log WHERE isDeleted = 0 AND backupType IN ('GOOGLE_DRIVE', 'AUTO_DRIVE', 'FIREBASE', 'AUTO_FIREBASE') AND status = 'SUCCESS' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLastSuccessfulCloudBackup(): BackupLogEntity?

    @Upsert
    suspend fun insertBackupLog(log: BackupLogEntity)

    @Query("DELETE FROM backups_log WHERE createdAt < :cutoffMs")
    suspend fun deleteBackupLogsOlderThan(cutoffMs: Long): Int

    // SQLite Diagnostics & Counts
    @RawQuery
    suspend fun runRawIntQuery(query: SupportSQLiteQuery): Int

    @RawQuery
    suspend fun runRawLongQuery(query: SupportSQLiteQuery): Long

    @RawQuery
    suspend fun runRawStringQuery(query: SupportSQLiteQuery): String?

    @Query("SELECT COUNT(*) FROM products WHERE isDeleted = 0")
    suspend fun countProducts(): Long

    @Query("SELECT COUNT(*) FROM customers WHERE isDeleted = 0")
    suspend fun countCustomers(): Long

    @Query("SELECT COUNT(*) FROM suppliers WHERE isDeleted = 0")
    suspend fun countSuppliers(): Long

    @Query("SELECT COUNT(*) FROM sales_invoices WHERE isDeleted = 0")
    suspend fun countSalesInvoices(): Long

    @Query("SELECT COUNT(*) FROM purchase_invoices WHERE isDeleted = 0")
    suspend fun countPurchaseInvoices(): Long

    @Query("SELECT COUNT(*) FROM stock_movements WHERE isDeleted = 0")
    suspend fun countStockMovements(): Long

    @Query("SELECT COUNT(*) FROM debts WHERE isDeleted = 0")
    suspend fun countDebts(): Long

    @Query("SELECT COUNT(*) FROM notifications WHERE isDeleted = 0")
    suspend fun countNotifications(): Long

    @Query("SELECT COUNT(*) FROM expenses WHERE isDeleted = 0")
    suspend fun countExpenses(): Long

    @Query("SELECT * FROM settings ORDER BY settingKey ASC")
    suspend fun getAllSettingsOnce(): List<SettingEntity>

    @Upsert
    suspend fun upsertSettings(settings: List<SettingEntity>)

    @Query("SELECT * FROM audit_log ORDER BY createdAt DESC")
    suspend fun getAllAuditLogsOnce(): List<AuditLogEntity>

    @Upsert
    suspend fun insertAuditLogs(logs: List<AuditLogEntity>)

    @Query("SELECT * FROM notifications ORDER BY createdAt DESC")
    suspend fun getAllNotificationsOnce(): List<NotificationEntity>

    @Upsert
    suspend fun insertNotifications(notifications: List<NotificationEntity>)

    @Query("SELECT * FROM backups_log ORDER BY createdAt DESC")
    suspend fun getAllBackupLogsOnce(): List<BackupLogEntity>

    @Upsert
    suspend fun insertBackupLogs(logs: List<BackupLogEntity>)

    // Local Smart Advisor Chat History
    @Query("SELECT * FROM advisor_messages WHERE isDeleted = 0 ORDER BY createdAt ASC LIMIT 200")
    fun observeAdvisorMessages(): Flow<List<AdvisorMessageEntity>>

    @Query("SELECT * FROM advisor_messages WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentAdvisorMessagesOnce(limit: Int): List<AdvisorMessageEntity>

    @Upsert
    suspend fun insertAdvisorMessage(message: AdvisorMessageEntity)

    @Query("DELETE FROM advisor_messages")
    suspend fun clearAdvisorMessages()
}
