package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.DailySummaryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.MonthlySummaryEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import kotlinx.coroutines.flow.Flow

data class AmountDailyRollupRow(
    val dateKey: String,
    val totalUsd: Double
)

@Dao
interface FinanceDao {
    // Payments
    @Query("SELECT * FROM payments WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE partyId = :partyId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observePaymentsForParty(partyId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE invoiceId = :invoiceId AND isDeleted = 0 ORDER BY createdAt ASC")
    suspend fun getPaymentsByInvoiceId(invoiceId: String): List<PaymentEntity>

    @Upsert
    suspend fun insertPayment(payment: PaymentEntity)

    // Debts
    @Query("SELECT * FROM debts WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE partyId = :partyId AND status != 'SETTLED' AND isDeleted = 0 ORDER BY createdAt ASC")
    suspend fun getOpenDebtsForParty(partyId: String): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getDebtById(id: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE invoiceId = :invoiceId AND isDeleted = 0 ORDER BY createdAt ASC")
    suspend fun getDebtsByInvoiceId(invoiceId: String): List<DebtEntity>

    @Upsert
    suspend fun insertDebt(debt: DebtEntity)

    @Update
    suspend fun updateDebt(debt: DebtEntity)

    @Query(
        """
        SELECT COUNT(*) FROM debts
        WHERE isDeleted = 0 AND status != 'SETTLED' AND remainingAmountUsd > 0.005
          AND dueDateAt IS NOT NULL AND dueDateAt <= :dueCutoffMillis
        """
    )
    suspend fun getDueOrUpcomingDebtsCountOnce(dueCutoffMillis: Long): Int

    @Query(
        """
        SELECT * FROM debts
        WHERE isDeleted = 0 AND status != 'SETTLED' AND remainingAmountUsd > 0.005
          AND dueDateAt IS NOT NULL AND dueDateAt <= :dueCutoffMillis
        ORDER BY dueDateAt ASC
        LIMIT :limit
        """
    )
    suspend fun getDueOrUpcomingDebtsOnce(dueCutoffMillis: Long, limit: Int): List<DebtEntity>

    @Query("UPDATE debts SET dueDateAt = :dueDateAt, updatedAt = :now WHERE id = :debtId")
    suspend fun updateDebtDueDate(debtId: String, dueDateAt: Long?, now: Long = System.currentTimeMillis())

    // Expenses
    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY expenseDateAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Upsert
    suspend fun insertExpense(expense: ExpenseEntity)

    @Query("UPDATE expenses SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDeleteExpense(id: String, now: Long = System.currentTimeMillis())

    // Owner Withdrawals
    @Query("SELECT * FROM owner_withdrawals WHERE isDeleted = 0 ORDER BY withdrawalDateAt DESC")
    fun observeWithdrawals(): Flow<List<OwnerWithdrawalEntity>>

    @Upsert
    suspend fun insertWithdrawal(withdrawal: OwnerWithdrawalEntity)

    // Capital
    @Query("SELECT * FROM capital WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeCapital(): Flow<List<CapitalEntity>>

    @Upsert
    suspend fun insertCapital(capital: CapitalEntity)

    // Cash Closings
    @Query("SELECT * FROM cash_closings WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeCashClosings(): Flow<List<CashClosingEntity>>

    @Upsert
    suspend fun insertCashClosing(closing: CashClosingEntity)

    // Daily & Monthly Summaries
    @Query("SELECT * FROM daily_summary WHERE isDeleted = 0 ORDER BY dateKey DESC LIMIT 90")
    fun observeDailySummaries(): Flow<List<DailySummaryEntity>>

    @Upsert
    suspend fun upsertDailySummary(summary: DailySummaryEntity)

    @Query("SELECT * FROM monthly_summary WHERE isDeleted = 0 ORDER BY monthKey DESC LIMIT 24")
    fun observeMonthlySummaries(): Flow<List<MonthlySummaryEntity>>

    @Upsert
    suspend fun upsertMonthlySummary(summary: MonthlySummaryEntity)

    // Full snapshot & JSON portability queries
    @Query("SELECT * FROM payments ORDER BY createdAt DESC")
    suspend fun getAllPaymentsOnce(): List<PaymentEntity>

    @Upsert
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Query("SELECT * FROM debts ORDER BY createdAt DESC")
    suspend fun getAllDebtsOnce(): List<DebtEntity>

    @Upsert
    suspend fun insertDebts(debts: List<DebtEntity>)

    @Query("SELECT * FROM expenses ORDER BY expenseDateAt DESC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Upsert
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Query("SELECT * FROM owner_withdrawals ORDER BY withdrawalDateAt DESC")
    suspend fun getAllWithdrawalsOnce(): List<OwnerWithdrawalEntity>

    @Upsert
    suspend fun insertWithdrawals(withdrawals: List<OwnerWithdrawalEntity>)

    @Query("SELECT * FROM capital ORDER BY createdAt DESC")
    suspend fun getAllCapitalOnce(): List<CapitalEntity>

    @Upsert
    suspend fun insertCapitalEntries(entries: List<CapitalEntity>)

    @Query("SELECT * FROM cash_closings ORDER BY createdAt DESC")
    suspend fun getAllCashClosingsOnce(): List<CashClosingEntity>

    @Upsert
    suspend fun insertCashClosings(closings: List<CashClosingEntity>)

    @Query("SELECT * FROM daily_summary ORDER BY dateKey DESC")
    suspend fun getAllDailySummariesOnce(): List<DailySummaryEntity>

    @Upsert
    suspend fun insertDailySummaries(summaries: List<DailySummaryEntity>)

    @Query("SELECT * FROM monthly_summary ORDER BY monthKey DESC")
    suspend fun getAllMonthlySummariesOnce(): List<MonthlySummaryEntity>

    @Upsert
    suspend fun insertMonthlySummaries(summaries: List<MonthlySummaryEntity>)

    @Query("SELECT * FROM debts WHERE isDeleted = 0 AND status != 'SETTLED' AND remainingAmountUsd > 0.005 ORDER BY COALESCE(dueDateAt, createdAt) ASC LIMIT :limit")
    suspend fun getTopOpenDebtsOnce(limit: Int): List<DebtEntity>

    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY expenseDateAt DESC LIMIT :limit")
    suspend fun getRecentExpensesOnce(limit: Int): List<ExpenseEntity>

    // Scalability v7: Rollup queries & streaming backup chunks
    @Query("SELECT * FROM daily_summary WHERE isDeleted = 0 AND dateKey >= :startDateKey AND dateKey <= :endDateKey ORDER BY dateKey ASC")
    suspend fun getDailySummariesBetweenOnce(startDateKey: String, endDateKey: String): List<DailySummaryEntity>

    @Query("SELECT COALESCE(SUM(amountUsd), 0.0) FROM expenses WHERE isDeleted = 0 AND expenseDateAt >= :startMillis AND expenseDateAt <= :endMillis")
    suspend fun getExpensesSumBetweenOnce(startMillis: Long, endMillis: Long): Double

    @Query("SELECT COALESCE(SUM(amountUsd), 0.0) FROM owner_withdrawals WHERE isDeleted = 0 AND withdrawalDateAt >= :startMillis AND withdrawalDateAt <= :endMillis")
    suspend fun getWithdrawalsSumBetweenOnce(startMillis: Long, endMillis: Long): Double

    @Query(
        """
        SELECT
            date(expenseDateAt / 1000, 'unixepoch', 'localtime') AS dateKey,
            COALESCE(SUM(amountUsd), 0.0) AS totalUsd
        FROM expenses
        WHERE isDeleted = 0 AND expenseDateAt >= :startMillis AND expenseDateAt <= :endMillis
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    suspend fun getExpensesDailyRollupRangeOnce(startMillis: Long, endMillis: Long): List<AmountDailyRollupRow>

    @Query(
        """
        SELECT
            date(withdrawalDateAt / 1000, 'unixepoch', 'localtime') AS dateKey,
            COALESCE(SUM(amountUsd), 0.0) AS totalUsd
        FROM owner_withdrawals
        WHERE isDeleted = 0 AND withdrawalDateAt >= :startMillis AND withdrawalDateAt <= :endMillis
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    suspend fun getWithdrawalsDailyRollupRangeOnce(startMillis: Long, endMillis: Long): List<AmountDailyRollupRow>

    @Query("SELECT * FROM payments ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getPaymentsChunk(limit: Int, offset: Int): List<PaymentEntity>

    @Query("SELECT * FROM debts ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getDebtsChunk(limit: Int, offset: Int): List<DebtEntity>

    @Query("SELECT * FROM expenses ORDER BY expenseDateAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getExpensesChunk(limit: Int, offset: Int): List<ExpenseEntity>

    @Query("SELECT * FROM owner_withdrawals ORDER BY withdrawalDateAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getWithdrawalsChunk(limit: Int, offset: Int): List<OwnerWithdrawalEntity>
}
