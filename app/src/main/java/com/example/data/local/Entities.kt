package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "accounts",
    indices = [Index("userId"), Index("syncStatus")]
)
data class AccountEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val type: String, // AccountType.name
    val currency: String,
    val initialBalance: Double,
    val currentBalance: Double,
    val colorHex: String,
    val iconName: String,
    val archived: Boolean = false,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "categories",
    indices = [Index("userId"), Index("type"), Index("syncStatus")]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val type: String, // CategoryType.name
    val iconName: String,
    val colorHex: String,
    val defaultCategory: Boolean = false,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "transactions",
    indices = [
        Index("userId"),
        Index("accountId"),
        Index("categoryId"),
        Index("transactionDateEpoch"),
        Index("syncStatus")
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val type: String, // TransactionType.name
    val amount: Double,
    val currency: String,
    val exchangeRateToPrimary: Double,
    val primaryAmount: Double,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String,
    val description: String,
    val notes: String? = null,
    val paymentMethod: String,
    val receiptUri: String? = null,
    val transactionDateEpoch: Long,
    val recurringInstance: Boolean = false,
    val recurringRuleId: String? = null,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "budgets",
    indices = [Index("userId"), Index("categoryId"), Index("syncStatus")]
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val categoryId: String? = null,
    val limitAmount: Double,
    val currency: String,
    val period: String, // BudgetPeriod.name
    val startDateEpoch: Long,
    val endDateEpoch: Long,
    val alert75: Boolean = true,
    val alert90: Boolean = true,
    val alert100: Boolean = true,
    val customThresholdPercent: Int = 80,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "savings_goals",
    indices = [Index("userId"), Index("syncStatus")]
)
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val targetAmount: Double,
    val currentAmount: Double,
    val currency: String,
    val targetDateEpoch: Long,
    val sourceAccountId: String? = null,
    val iconName: String,
    val colorHex: String,
    val completed: Boolean = false,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "savings_contributions",
    indices = [Index("userId"), Index("goalId"), Index("syncStatus")]
)
data class SavingsContributionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val goalId: String,
    val accountId: String,
    val amount: Double,
    val type: String, // ContributionType.name
    val note: String? = null,
    val dateEpoch: Long,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "recurring_rules",
    indices = [Index("userId"), Index("nextDueDateEpoch"), Index("syncStatus")]
)
data class RecurringRuleEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val type: String, // INCOME or EXPENSE
    val amount: Double,
    val currency: String,
    val accountId: String,
    val categoryId: String,
    val frequency: String, // RecurringFrequency.name
    val intervalDays: Int = 30,
    val startDateEpoch: Long,
    val endDateEpoch: Long? = null,
    val nextDueDateEpoch: Long,
    val lastProcessedDateEpoch: Long? = null,
    val reminderEnabled: Boolean = true,
    val active: Boolean = true,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "debts",
    indices = [Index("userId"), Index("dueDateEpoch"), Index("syncStatus")]
)
data class DebtEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val personName: String,
    val type: String, // DebtType.name
    val totalAmount: Double,
    val paidAmount: Double = 0.0,
    val currency: String,
    val accountId: String,
    val dueDateEpoch: Long,
    val note: String? = null,
    val reminderEnabled: Boolean = true,
    val settled: Boolean = false,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)

@Entity(
    tableName = "debt_payments",
    indices = [Index("userId"), Index("debtId"), Index("syncStatus")]
)
data class DebtPaymentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val debtId: String,
    val accountId: String,
    val amount: Double,
    val dateEpoch: Long,
    val note: String? = null,
    val deleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_UPSERT.name,
    val createdAtEpoch: Long,
    val updatedAtEpoch: Long,
    val lastSyncedAtEpoch: Long? = null
)
