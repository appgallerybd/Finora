package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FinoraDao {
    // --- Reactive Observations (User-Scoped, Non-Deleted) ---
    @Query("SELECT * FROM accounts WHERE userId = :userId AND deleted = 0 ORDER BY archived ASC, createdAtEpoch ASC")
    fun observeAccounts(userId: String): Flow<List<AccountEntity>>

    @Query("SELECT * FROM categories WHERE userId = :userId AND deleted = 0 ORDER BY defaultCategory DESC, name ASC")
    fun observeCategories(userId: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND deleted = 0 ORDER BY transactionDateEpoch DESC, createdAtEpoch DESC")
    fun observeTransactions(userId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND deleted = 0 ORDER BY createdAtEpoch DESC")
    fun observeBudgets(userId: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND deleted = 0 ORDER BY completed ASC, targetDateEpoch ASC")
    fun observeSavingsGoals(userId: String): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_contributions WHERE userId = :userId AND deleted = 0 ORDER BY dateEpoch DESC")
    fun observeSavingsContributions(userId: String): Flow<List<SavingsContributionEntity>>

    @Query("SELECT * FROM recurring_rules WHERE userId = :userId AND deleted = 0 ORDER BY nextDueDateEpoch ASC")
    fun observeRecurringRules(userId: String): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM debts WHERE userId = :userId AND deleted = 0 ORDER BY settled ASC, dueDateEpoch ASC")
    fun observeDebts(userId: String): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debt_payments WHERE userId = :userId AND deleted = 0 ORDER BY dateEpoch DESC")
    fun observeDebtPayments(userId: String): Flow<List<DebtPaymentEntity>>

    @Query(
        "SELECT (" +
            "(SELECT COUNT(*) FROM accounts WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM categories WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM transactions WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM budgets WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM savings_goals WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM savings_contributions WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM recurring_rules WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM debts WHERE userId = :userId AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM debt_payments WHERE userId = :userId AND syncStatus != 'SYNCED')" +
        ")"
    )
    fun observePendingSyncCount(userId: String): Flow<Int>

    // --- Point Queries ---
    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE userId = :userId")
    suspend fun getAllAccountsRaw(userId: String): List<AccountEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE userId = :userId")
    suspend fun getAllCategoriesRaw(userId: String): List<CategoryEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE userId = :userId")
    suspend fun getAllTransactionsRaw(userId: String): List<TransactionEntity>

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getBudgetById(id: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE userId = :userId")
    suspend fun getAllBudgetsRaw(userId: String): List<BudgetEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getSavingsGoalById(id: String): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goals WHERE userId = :userId")
    suspend fun getAllSavingsGoalsRaw(userId: String): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_contributions WHERE id = :id LIMIT 1")
    suspend fun getSavingsContributionById(id: String): SavingsContributionEntity?

    @Query("SELECT * FROM savings_contributions WHERE userId = :userId")
    suspend fun getAllSavingsContributionsRaw(userId: String): List<SavingsContributionEntity>

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getRecurringRuleById(id: String): RecurringRuleEntity?

    @Query("SELECT * FROM recurring_rules WHERE userId = :userId")
    suspend fun getAllRecurringRulesRaw(userId: String): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE userId = :userId AND active = 1 AND deleted = 0")
    suspend fun getActiveRecurringRules(userId: String): List<RecurringRuleEntity>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getDebtById(id: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE userId = :userId")
    suspend fun getAllDebtsRaw(userId: String): List<DebtEntity>

    @Query("SELECT * FROM debt_payments WHERE id = :id LIMIT 1")
    suspend fun getDebtPaymentById(id: String): DebtPaymentEntity?

    @Query("SELECT * FROM debt_payments WHERE userId = :userId")
    suspend fun getAllDebtPaymentsRaw(userId: String): List<DebtPaymentEntity>

    // --- Pending Sync Queries ---
    @Query("SELECT * FROM accounts WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingAccounts(userId: String): List<AccountEntity>

    @Query("SELECT * FROM categories WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingCategories(userId: String): List<CategoryEntity>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingTransactions(userId: String): List<TransactionEntity>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingBudgets(userId: String): List<BudgetEntity>

    @Query("SELECT * FROM savings_goals WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSavingsGoals(userId: String): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_contributions WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSavingsContributions(userId: String): List<SavingsContributionEntity>

    @Query("SELECT * FROM recurring_rules WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingRecurringRules(userId: String): List<RecurringRuleEntity>

    @Query("SELECT * FROM debts WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingDebts(userId: String): List<DebtEntity>

    @Query("SELECT * FROM debt_payments WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingDebtPayments(userId: String): List<DebtPaymentEntity>

    // Mark only the exact version that was uploaded. A concurrent local edit must stay pending.
    @Query("UPDATE accounts SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markAccountSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE categories SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markCategorySynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE transactions SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markTransactionSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE budgets SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markBudgetSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE savings_goals SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markSavingsGoalSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE savings_contributions SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markSavingsContributionSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE recurring_rules SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markRecurringRuleSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE debts SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markDebtSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    @Query("UPDATE debt_payments SET syncStatus = 'SYNCED', lastSyncedAtEpoch = :now WHERE userId = :userId AND id = :id AND updatedAtEpoch = :uploadedAt")
    suspend fun markDebtPaymentSynced(userId: String, id: String, uploadedAt: Long, now: Long)

    // --- Upserts ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(item: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(items: List<AccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(item: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(items: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(item: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(items: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(item: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgets(items: List<BudgetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsGoal(item: SavingsGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsGoals(items: List<SavingsGoalEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsContribution(item: SavingsContributionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsContributions(items: List<SavingsContributionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringRule(item: RecurringRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringRules(items: List<RecurringRuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebt(item: DebtEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebts(items: List<DebtEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebtPayment(item: DebtPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebtPayments(items: List<DebtPaymentEntity>)

    // --- User Wipe (Account Deletion) ---
    @Query("DELETE FROM accounts WHERE userId = :userId")
    suspend fun deleteAllAccountsForUser(userId: String)

    @Query("DELETE FROM categories WHERE userId = :userId")
    suspend fun deleteAllCategoriesForUser(userId: String)

    @Query("DELETE FROM transactions WHERE userId = :userId")
    suspend fun deleteAllTransactionsForUser(userId: String)

    @Query("DELETE FROM budgets WHERE userId = :userId")
    suspend fun deleteAllBudgetsForUser(userId: String)

    @Query("DELETE FROM savings_goals WHERE userId = :userId")
    suspend fun deleteAllSavingsGoalsForUser(userId: String)

    @Query("DELETE FROM savings_contributions WHERE userId = :userId")
    suspend fun deleteAllSavingsContributionsForUser(userId: String)

    @Query("DELETE FROM recurring_rules WHERE userId = :userId")
    suspend fun deleteAllRecurringRulesForUser(userId: String)

    @Query("DELETE FROM debts WHERE userId = :userId")
    suspend fun deleteAllDebtsForUser(userId: String)

    @Query("DELETE FROM debt_payments WHERE userId = :userId")
    suspend fun deleteAllDebtPaymentsForUser(userId: String)
}
