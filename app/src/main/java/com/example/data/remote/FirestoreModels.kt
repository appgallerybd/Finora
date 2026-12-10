package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.local.*
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FsUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val primaryCurrency: String = "USD",
    val language: String = "en",
    val themeMode: String = "SYSTEM",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = "CASH",
    val currency: String = "USD",
    val initialBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val colorHex: String = "#16A879",
    val iconName: String = "wallet",
    val archived: Boolean = false,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = "EXPENSE",
    val iconName: String = "category",
    val colorHex: String = "#14243A",
    val defaultCategory: Boolean = false,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "EXPENSE",
    val amount: Double = 0.0,
    val currency: String = "USD",
    val exchangeRateToPrimary: Double = 1.0,
    val primaryAmount: Double = 0.0,
    val accountId: String = "",
    val toAccountId: String? = null,
    val categoryId: String = "",
    val description: String = "",
    val notes: String? = null,
    val paymentMethod: String = "Cash",
    val receiptUri: String? = null,
    val transactionDateEpoch: Long = 0L,
    val recurringInstance: Boolean = false,
    val recurringRuleId: String? = null,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsBudget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val categoryId: String? = null,
    val limitAmount: Double = 0.0,
    val currency: String = "USD",
    val period: String = "MONTHLY",
    val startDateEpoch: Long = 0L,
    val endDateEpoch: Long = 0L,
    val alert75: Boolean = true,
    val alert90: Boolean = true,
    val alert100: Boolean = true,
    val customThresholdPercent: Int = 80,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsSavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val targetAmount: Double = 0.0,
    val currentAmount: Double = 0.0,
    val currency: String = "USD",
    val targetDateEpoch: Long = 0L,
    val sourceAccountId: String? = null,
    val iconName: String = "savings",
    val colorHex: String = "#16A879",
    val completed: Boolean = false,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsSavingsContribution(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goalId: String = "",
    val accountId: String = "",
    val amount: Double = 0.0,
    val type: String = "DEPOSIT",
    val note: String? = null,
    val dateEpoch: Long = 0L,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsRecurringRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val type: String = "EXPENSE",
    val amount: Double = 0.0,
    val currency: String = "USD",
    val accountId: String = "",
    val categoryId: String = "",
    val frequency: String = "MONTHLY",
    val intervalDays: Int = 30,
    val startDateEpoch: Long = 0L,
    val endDateEpoch: Long? = null,
    val nextDueDateEpoch: Long = 0L,
    val lastProcessedDateEpoch: Long? = null,
    val reminderEnabled: Boolean = true,
    val active: Boolean = true,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsDebt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val personName: String = "",
    val type: String = "LENT",
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val currency: String = "USD",
    val accountId: String = "",
    val dueDateEpoch: Long = 0L,
    val note: String? = null,
    val reminderEnabled: Boolean = true,
    val settled: Boolean = false,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsDebtPayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val debtId: String = "",
    val accountId: String = "",
    val amount: Double = 0.0,
    val dateEpoch: Long = 0L,
    val note: String? = null,
    val deleted: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Suppress("UNCHECKED_CAST")
private fun cleanMap(raw: Map<String, Any?>): Map<String, Any> =
    raw.filterValues { it != null } as Map<String, Any>

fun AccountEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("name", name.take(60))
        put("type", type)
        put("currency", currency)
        put("initialBalance", initialBalance)
        put("currentBalance", currentBalance)
        put("colorHex", colorHex.take(16))
        put("iconName", iconName.take(40))
        put("archived", archived)
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsAccount.toEntity(syncedAt: Long): AccountEntity = AccountEntity(
    id = id,
    userId = userId,
    name = name,
    type = type,
    currency = currency,
    initialBalance = initialBalance,
    currentBalance = currentBalance,
    colorHex = colorHex,
    iconName = iconName,
    archived = archived,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: updatedAtEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun CategoryEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("name", name.take(60))
        put("type", type)
        put("iconName", iconName.take(40))
        put("colorHex", colorHex.take(16))
        put("defaultCategory", defaultCategory)
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsCategory.toEntity(syncedAt: Long): CategoryEntity = CategoryEntity(
    id = id,
    userId = userId,
    name = name,
    type = type,
    iconName = iconName,
    colorHex = colorHex,
    defaultCategory = defaultCategory,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: updatedAtEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun TransactionEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("type", type)
        put("amount", amount.coerceAtLeast(0.01))
        put("currency", currency)
        put("exchangeRateToPrimary", exchangeRateToPrimary.coerceAtLeast(0.0001))
        put("primaryAmount", primaryAmount.coerceAtLeast(0.01))
        put("accountId", accountId.take(128))
        put("toAccountId", toAccountId?.take(128))
        put("categoryId", categoryId.take(128))
        put("description", description.take(160))
        put("notes", notes?.take(500))
        put("paymentMethod", paymentMethod.take(40))
        put("receiptUri", receiptUri?.take(500))
        put("transactionDateEpoch", transactionDateEpoch.coerceAtLeast(0L))
        put("recurringInstance", recurringInstance)
        put("recurringRuleId", recurringRuleId?.take(128))
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsTransaction.toEntity(syncedAt: Long): TransactionEntity = TransactionEntity(
    id = id,
    userId = userId,
    type = type,
    amount = amount,
    currency = currency,
    exchangeRateToPrimary = exchangeRateToPrimary,
    primaryAmount = primaryAmount,
    accountId = accountId,
    toAccountId = toAccountId,
    categoryId = categoryId,
    description = description,
    notes = notes,
    paymentMethod = paymentMethod,
    receiptUri = receiptUri,
    transactionDateEpoch = transactionDateEpoch,
    recurringInstance = recurringInstance,
    recurringRuleId = recurringRuleId,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: transactionDateEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun BudgetEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("name", name.take(60))
        put("categoryId", categoryId?.take(128))
        put("limitAmount", limitAmount.coerceAtLeast(0.01))
        put("currency", currency)
        put("period", period)
        put("startDateEpoch", startDateEpoch.coerceAtLeast(0L))
        put("endDateEpoch", endDateEpoch.coerceAtLeast(startDateEpoch))
        put("alert75", alert75)
        put("alert90", alert90)
        put("alert100", alert100)
        put("customThresholdPercent", customThresholdPercent.coerceIn(10, 100))
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsBudget.toEntity(syncedAt: Long): BudgetEntity = BudgetEntity(
    id = id,
    userId = userId,
    name = name,
    categoryId = categoryId,
    limitAmount = limitAmount,
    currency = currency,
    period = period,
    startDateEpoch = startDateEpoch,
    endDateEpoch = endDateEpoch,
    alert75 = alert75,
    alert90 = alert90,
    alert100 = alert100,
    customThresholdPercent = customThresholdPercent,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: updatedAtEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun SavingsGoalEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("name", name.take(80))
        put("targetAmount", targetAmount.coerceAtLeast(0.01))
        put("currentAmount", currentAmount.coerceAtLeast(0.0))
        put("currency", currency)
        put("targetDateEpoch", targetDateEpoch.coerceAtLeast(0L))
        put("sourceAccountId", sourceAccountId?.take(128))
        put("iconName", iconName.take(40))
        put("colorHex", colorHex.take(16))
        put("completed", completed)
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsSavingsGoal.toEntity(syncedAt: Long): SavingsGoalEntity = SavingsGoalEntity(
    id = id,
    userId = userId,
    name = name,
    targetAmount = targetAmount,
    currentAmount = currentAmount,
    currency = currency,
    targetDateEpoch = targetDateEpoch,
    sourceAccountId = sourceAccountId,
    iconName = iconName,
    colorHex = colorHex,
    completed = completed,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: updatedAtEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun SavingsContributionEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("goalId", goalId.take(128))
        put("accountId", accountId.take(128))
        put("amount", amount.coerceAtLeast(0.01))
        put("type", type)
        put("note", note?.take(300))
        put("dateEpoch", dateEpoch.coerceAtLeast(0L))
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsSavingsContribution.toEntity(syncedAt: Long): SavingsContributionEntity = SavingsContributionEntity(
    id = id,
    userId = userId,
    goalId = goalId,
    accountId = accountId,
    amount = amount,
    type = type,
    note = note,
    dateEpoch = dateEpoch,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: dateEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun RecurringRuleEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("title", title.take(80))
        put("type", type)
        put("amount", amount.coerceAtLeast(0.01))
        put("currency", currency)
        put("accountId", accountId.take(128))
        put("categoryId", categoryId.take(128))
        put("frequency", frequency)
        put("intervalDays", intervalDays.coerceIn(1, 3650))
        put("startDateEpoch", startDateEpoch.coerceAtLeast(0L))
        put("endDateEpoch", endDateEpoch?.coerceAtLeast(0L))
        put("nextDueDateEpoch", nextDueDateEpoch.coerceAtLeast(0L))
        put("lastProcessedDateEpoch", lastProcessedDateEpoch?.coerceAtLeast(0L))
        put("reminderEnabled", reminderEnabled)
        put("active", active)
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsRecurringRule.toEntity(syncedAt: Long): RecurringRuleEntity = RecurringRuleEntity(
    id = id,
    userId = userId,
    title = title,
    type = type,
    amount = amount,
    currency = currency,
    accountId = accountId,
    categoryId = categoryId,
    frequency = frequency,
    intervalDays = intervalDays,
    startDateEpoch = startDateEpoch,
    endDateEpoch = endDateEpoch,
    nextDueDateEpoch = nextDueDateEpoch,
    lastProcessedDateEpoch = lastProcessedDateEpoch,
    reminderEnabled = reminderEnabled,
    active = active,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: startDateEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun DebtEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("personName", personName.take(80))
        put("type", type)
        put("totalAmount", totalAmount.coerceAtLeast(0.01))
        put("paidAmount", paidAmount.coerceAtLeast(0.0))
        put("currency", currency)
        put("accountId", accountId.take(128))
        put("dueDateEpoch", dueDateEpoch.coerceAtLeast(0L))
        put("note", note?.take(400))
        put("reminderEnabled", reminderEnabled)
        put("settled", settled)
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsDebt.toEntity(syncedAt: Long): DebtEntity = DebtEntity(
    id = id,
    userId = userId,
    personName = personName,
    type = type,
    totalAmount = totalAmount,
    paidAmount = paidAmount,
    currency = currency,
    accountId = accountId,
    dueDateEpoch = dueDateEpoch,
    note = note,
    reminderEnabled = reminderEnabled,
    settled = settled,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: updatedAtEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)

fun DebtPaymentEntity.toFirestoreMap(isUpdate: Boolean): Map<String, Any> = cleanMap(
    buildMap {
        if (!isUpdate) {
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
        }
        put("debtId", debtId.take(128))
        put("accountId", accountId.take(128))
        put("amount", amount.coerceAtLeast(0.01))
        put("dateEpoch", dateEpoch.coerceAtLeast(0L))
        put("note", note?.take(300))
        put("deleted", deleted)
        put("updatedAtEpoch", updatedAtEpoch)
        put("updatedAt", FieldValue.serverTimestamp())
    }
)

fun FsDebtPayment.toEntity(syncedAt: Long): DebtPaymentEntity = DebtPaymentEntity(
    id = id,
    userId = userId,
    debtId = debtId,
    accountId = accountId,
    amount = amount,
    dateEpoch = dateEpoch,
    note = note,
    deleted = deleted,
    syncStatus = SyncStatus.SYNCED.name,
    createdAtEpoch = createdAt?.toDate()?.time ?: dateEpoch,
    updatedAtEpoch = updatedAtEpoch,
    lastSyncedAtEpoch = syncedAt
)
