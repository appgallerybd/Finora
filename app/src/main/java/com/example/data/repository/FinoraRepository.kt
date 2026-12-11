package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.*
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.data.remote.SupabaseSyncService
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.remote.FinoraSyncWorker
import java.util.Calendar
import java.util.UUID

private object FinoraSyncCoordinator { val mutex = Mutex() }

class FinoraRepository(
    private val context: Context,
    private val dao: FinoraDao,
    private val syncService: SupabaseSyncService,
    val prefs: UserPreferencesRepository
) {
    private val syncMutex = FinoraSyncCoordinator.mutex
    private val _syncHealth = MutableStateFlow(SyncHealth.SYNCED)
    val syncHealth: StateFlow<SyncHealth> = _syncHealth.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    fun observeAccounts(userId: String): Flow<List<AccountEntity>> = dao.observeAccounts(userId)
    fun observeCategories(userId: String): Flow<List<CategoryEntity>> = dao.observeCategories(userId)
    fun observeTransactions(userId: String): Flow<List<TransactionEntity>> = dao.observeTransactions(userId)
    fun observeBudgets(userId: String): Flow<List<BudgetEntity>> = dao.observeBudgets(userId)
    fun observeSavingsGoals(userId: String): Flow<List<SavingsGoalEntity>> = dao.observeSavingsGoals(userId)
    fun observeSavingsContributions(userId: String): Flow<List<SavingsContributionEntity>> = dao.observeSavingsContributions(userId)
    fun observeRecurringRules(userId: String): Flow<List<RecurringRuleEntity>> = dao.observeRecurringRules(userId)
    fun observeDebts(userId: String): Flow<List<DebtEntity>> = dao.observeDebts(userId)
    fun observeDebtPayments(userId: String): Flow<List<DebtPaymentEntity>> = dao.observeDebtPayments(userId)
    fun observePendingSyncCount(userId: String): Flow<Int> = dao.observePendingSyncCount(userId)

    suspend fun initializeUserSession(
        userId: String,
        displayName: String,
        email: String?,
        photoUrl: String?
    ) {
        syncMutex.withLock {
            val currentSettings = prefs.settings.first()
            var cloudReady = false

            if (syncService.isOnline()) {
                _syncHealth.value = SyncHealth.SYNCING
                val profileResult = syncService.ensureOrFetchProfile(
                    userId = userId,
                    displayName = displayName,
                    email = email,
                    photoUrl = photoUrl,
                    defaultCurrency = currentSettings.primaryCurrency.code,
                    defaultLanguage = currentSettings.language.code,
                    defaultTheme = currentSettings.themeMode.name
                )
                if (profileResult.isSuccess) {
                    val profile = profileResult.getOrThrow()
                    prefs.setPrimaryCurrency(SupportedCurrency.fromCode(profile.primaryCurrency))
                    prefs.setLanguage(AppLanguage.fromCode(profile.language))
                    prefs.setThemeMode(ThemeMode.safeValueOf(profile.themeMode))
                    val pushResult = syncService.pushPendingToCloud(userId, dao)
                    val pullResult = if (pushResult.isSuccess) {
                        syncService.pullAllFromCloud(userId, dao)
                    } else Result.failure(pushResult.exceptionOrNull() ?: IllegalStateException("Initial upload failed"))
                    cloudReady = pushResult.isSuccess && pullResult.isSuccess
                    if (!cloudReady) {
                        val failure = pushResult.exceptionOrNull() ?: pullResult.exceptionOrNull()
                        _syncMessage.value = failure?.localizedMessage ?: "Initial cloud sync failed"
                    }
                } else {
                    _syncMessage.value = profileResult.exceptionOrNull()?.localizedMessage
                        ?: "Could not load your cloud profile"
                }
                _syncHealth.value = if (cloudReady) SyncHealth.SYNCED else SyncHealth.SYNC_FAILED
            } else {
                _syncHealth.value = SyncHealth.OFFLINE
            }

            // Never seed defaults merely because a remote read failed; that can duplicate
            // a returning user's existing cloud data.
            val existingCats = dao.getAllCategoriesRaw(userId)
            val existingAccounts = dao.getAllAccountsRaw(userId)
            if (existingCats.isEmpty() && existingAccounts.isEmpty()) {
                val maySeed = if (syncService.isOnline()) {
                    val remoteResult = syncService.hasRemoteUserData(userId)
                    if (remoteResult.isFailure) {
                        _syncHealth.value = SyncHealth.SYNC_FAILED
                        _syncMessage.value = remoteResult.exceptionOrNull()?.localizedMessage
                            ?: "Could not check existing cloud data"
                        false
                    } else !remoteResult.getOrThrow()
                } else {
                    // Keep first-run onboarding available offline; seed records remain pending.
                    true
                }
                if (maySeed) {
                    val currency = prefs.settings.first().primaryCurrency.code
                    seedDefaultsForNewUser(userId, currency)
                }
            }

            processDueRecurringRulesInternal(userId)
            if (syncService.isOnline()) {
                val finalPush = syncService.pushPendingToCloud(userId, dao)
                if (finalPush.isSuccess && cloudReady) {
                    prefs.setLastSyncedAt(System.currentTimeMillis())
                    _syncHealth.value = SyncHealth.SYNCED
                    _syncMessage.value = null
                } else {
                    _syncHealth.value = SyncHealth.SYNC_FAILED
                    if (finalPush.isFailure) {
                        _syncMessage.value = finalPush.exceptionOrNull()?.localizedMessage
                    }
                }
            }
        }
    }

    suspend fun syncNow(userId: String): Result<Unit> = syncMutex.withLock {
        if (!syncService.isOnline()) {
            _syncHealth.value = SyncHealth.OFFLINE
            return Result.failure(IllegalStateException("Device is offline. Changes are saved locally."))
        }
        _syncHealth.value = SyncHealth.SYNCING
        return try {
            val push = syncService.pushPendingToCloud(userId, dao)
            val pull = if (push.isSuccess) syncService.pullAllFromCloud(userId, dao)
                else Result.failure(push.exceptionOrNull() ?: Exception("Upload failed"))
            val settings = prefs.settings.first()
            val profile = if (push.isSuccess && pull.isSuccess) {
                syncService.updateProfilePreferences(
                    userId,
                    settings.primaryCurrency.code,
                    settings.language.code,
                    settings.themeMode.name
                )
            } else Result.failure(pull.exceptionOrNull() ?: Exception("Download failed"))
            if (push.isSuccess && pull.isSuccess && profile.isSuccess) {
                prefs.setLastSyncedAt(System.currentTimeMillis())
                _syncHealth.value = SyncHealth.SYNCED
                _syncMessage.value = null
                Result.success(Unit)
            } else {
                val err = push.exceptionOrNull() ?: pull.exceptionOrNull()
                    ?: profile.exceptionOrNull() ?: Exception("Sync failed")
                _syncHealth.value = SyncHealth.SYNC_FAILED
                _syncMessage.value = err.localizedMessage
                Result.failure(err)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _syncHealth.value = SyncHealth.SYNC_FAILED
            _syncMessage.value = e.localizedMessage
            Result.failure(e)
        }
    }

    private fun triggerBackgroundSync(scope: CoroutineScope, userId: String) {
        FinoraSyncWorker.enqueueNow(context, userId)
    }

    // --- Transactions & Transfers ---
    suspend fun saveTransaction(
        scope: CoroutineScope,
        userId: String,
        existingId: String?,
        type: TransactionType,
        amount: Double,
        currency: String,
        accountId: String,
        toAccountId: String?,
        categoryId: String,
        description: String,
        notes: String?,
        paymentMethod: String,
        receiptUri: String?,
        dateEpoch: Long
    ): Result<Unit> {
        return try {
            require(amount > 0.0) { "Amount must be greater than zero" }
            val primaryCurrency = prefs.settings.first().primaryCurrency.code
            val rate = SupportedCurrency.convertRate(currency, primaryCurrency)
            val primaryAmt = amount * rate
            val now = System.currentTimeMillis()

            val oldTx = existingId?.let { dao.getTransactionById(it) }
            if (oldTx != null) {
                revertTransactionBalance(oldTx, now)
            }

            val tx = TransactionEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                userId = userId,
                type = type.name,
                amount = amount,
                currency = currency,
                exchangeRateToPrimary = rate,
                primaryAmount = primaryAmt,
                accountId = accountId,
                toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                categoryId = if (type == TransactionType.TRANSFER) "" else categoryId,
                description = description.trim().take(160),
                notes = notes?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                paymentMethod = paymentMethod.trim().ifBlank { "Cash" }.take(40),
                receiptUri = receiptUri?.takeIf { it.isNotBlank() }?.take(500),
                transactionDateEpoch = dateEpoch,
                recurringInstance = oldTx?.recurringInstance ?: false,
                recurringRuleId = oldTx?.recurringRuleId,
                deleted = false,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                createdAtEpoch = oldTx?.createdAtEpoch ?: now,
                updatedAtEpoch = now,
                lastSyncedAtEpoch = oldTx?.lastSyncedAtEpoch
            )

            applyTransactionBalance(tx, now)
            dao.upsertTransaction(tx)
            evaluateBudgetAlerts(userId)
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FinoraRepo", "Failed to save transaction", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(scope: CoroutineScope, userId: String, transactionId: String): Result<Unit> {
        return try {
            val existing = dao.getTransactionById(transactionId) ?: return Result.success(Unit)
            val now = System.currentTimeMillis()
            revertTransactionBalance(existing, now)
            dao.upsertTransaction(
                existing.copy(
                    deleted = true,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    updatedAtEpoch = now
                )
            )
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun applyTransactionBalance(tx: TransactionEntity, now: Long) {
        val sourceAcc = dao.getAccountById(tx.accountId) ?: return
        val amountInSource = tx.amount * SupportedCurrency.convertRate(tx.currency, sourceAcc.currency)
        when (TransactionType.safeValueOf(tx.type)) {
            TransactionType.INCOME -> {
                dao.upsertAccount(
                    sourceAcc.copy(
                        currentBalance = sourceAcc.currentBalance + amountInSource,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        updatedAtEpoch = now
                    )
                )
            }
            TransactionType.EXPENSE -> {
                dao.upsertAccount(
                    sourceAcc.copy(
                        currentBalance = sourceAcc.currentBalance - amountInSource,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        updatedAtEpoch = now
                    )
                )
            }
            TransactionType.TRANSFER -> {
                dao.upsertAccount(
                    sourceAcc.copy(
                        currentBalance = sourceAcc.currentBalance - amountInSource,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        updatedAtEpoch = now
                    )
                )
                val destId = tx.toAccountId
                if (!destId.isNullOrBlank()) {
                    val destAcc = dao.getAccountById(destId)
                    if (destAcc != null) {
                        val amountInDest = tx.amount * SupportedCurrency.convertRate(tx.currency, destAcc.currency)
                        dao.upsertAccount(
                            destAcc.copy(
                                currentBalance = destAcc.currentBalance + amountInDest,
                                syncStatus = SyncStatus.PENDING_UPSERT.name,
                                updatedAtEpoch = now
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun revertTransactionBalance(tx: TransactionEntity, now: Long) {
        val sourceAcc = dao.getAccountById(tx.accountId) ?: return
        val amountInSource = tx.amount * SupportedCurrency.convertRate(tx.currency, sourceAcc.currency)
        when (TransactionType.safeValueOf(tx.type)) {
            TransactionType.INCOME -> {
                dao.upsertAccount(
                    sourceAcc.copy(
                        currentBalance = sourceAcc.currentBalance - amountInSource,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        updatedAtEpoch = now
                    )
                )
            }
            TransactionType.EXPENSE -> {
                dao.upsertAccount(
                    sourceAcc.copy(
                        currentBalance = sourceAcc.currentBalance + amountInSource,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        updatedAtEpoch = now
                    )
                )
            }
            TransactionType.TRANSFER -> {
                dao.upsertAccount(
                    sourceAcc.copy(
                        currentBalance = sourceAcc.currentBalance + amountInSource,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        updatedAtEpoch = now
                    )
                )
                val destId = tx.toAccountId
                if (!destId.isNullOrBlank()) {
                    val destAcc = dao.getAccountById(destId)
                    if (destAcc != null) {
                        val amountInDest = tx.amount * SupportedCurrency.convertRate(tx.currency, destAcc.currency)
                        dao.upsertAccount(
                            destAcc.copy(
                                currentBalance = destAcc.currentBalance - amountInDest,
                                syncStatus = SyncStatus.PENDING_UPSERT.name,
                                updatedAtEpoch = now
                            )
                        )
                    }
                }
            }
        }
    }

    // --- Accounts ---
    suspend fun saveAccount(
        scope: CoroutineScope,
        userId: String,
        existingId: String?,
        name: String,
        type: AccountType,
        currency: String,
        initialBalance: Double,
        colorHex: String,
        iconName: String,
        archived: Boolean = false
    ): Result<Unit> {
        return try {
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Account name cannot be empty" }
            val now = System.currentTimeMillis()
            val old = existingId?.let { dao.getAccountById(it) }
            val newCurrentBalance = if (old != null) {
                old.currentBalance + (initialBalance - old.initialBalance)
            } else initialBalance
            val entity = AccountEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                userId = userId,
                name = cleanName,
                type = type.name,
                currency = currency,
                initialBalance = initialBalance,
                currentBalance = newCurrentBalance,
                colorHex = colorHex,
                iconName = iconName,
                archived = archived,
                deleted = false,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                createdAtEpoch = old?.createdAtEpoch ?: now,
                updatedAtEpoch = now,
                lastSyncedAtEpoch = old?.lastSyncedAtEpoch
            )
            dao.upsertAccount(entity)
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleArchiveAccount(scope: CoroutineScope, userId: String, accountId: String) {
        val acc = dao.getAccountById(accountId) ?: return
        val now = System.currentTimeMillis()
        dao.upsertAccount(
            acc.copy(
                archived = !acc.archived,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                updatedAtEpoch = now
            )
        )
        triggerBackgroundSync(scope, userId)
    }

    // --- Categories ---
    suspend fun saveCategory(
        scope: CoroutineScope,
        userId: String,
        existingId: String?,
        name: String,
        type: CategoryType,
        iconName: String,
        colorHex: String
    ): Result<Unit> {
        return try {
            val clean = name.trim().take(60)
            require(clean.isNotEmpty()) { "Category name cannot be empty" }
            val now = System.currentTimeMillis()
            val old = existingId?.let { dao.getCategoryById(it) }
            dao.upsertCategory(
                CategoryEntity(
                    id = existingId ?: UUID.randomUUID().toString(),
                    userId = userId,
                    name = clean,
                    type = type.name,
                    iconName = iconName,
                    colorHex = colorHex,
                    defaultCategory = old?.defaultCategory ?: false,
                    deleted = false,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    createdAtEpoch = old?.createdAtEpoch ?: now,
                    updatedAtEpoch = now,
                    lastSyncedAtEpoch = old?.lastSyncedAtEpoch
                )
            )
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(scope: CoroutineScope, userId: String, categoryId: String) {
        val cat = dao.getCategoryById(categoryId) ?: return
        val now = System.currentTimeMillis()
        dao.upsertCategory(
            cat.copy(
                deleted = true,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                updatedAtEpoch = now
            )
        )
        triggerBackgroundSync(scope, userId)
    }

    // --- Budgets ---
    suspend fun saveBudget(
        scope: CoroutineScope,
        userId: String,
        existingId: String?,
        name: String,
        categoryId: String?,
        limitAmount: Double,
        currency: String,
        period: BudgetPeriod,
        startDateEpoch: Long,
        endDateEpoch: Long,
        alert75: Boolean,
        alert90: Boolean,
        alert100: Boolean,
        customThresholdPercent: Int
    ): Result<Unit> {
        return try {
            val clean = name.trim().take(60)
            require(clean.isNotEmpty() && limitAmount > 0.0) { "Invalid budget name or limit" }
            val now = System.currentTimeMillis()
            val old = existingId?.let { dao.getBudgetById(it) }
            dao.upsertBudget(
                BudgetEntity(
                    id = existingId ?: UUID.randomUUID().toString(),
                    userId = userId,
                    name = clean,
                    categoryId = categoryId?.takeIf { it.isNotBlank() },
                    limitAmount = limitAmount,
                    currency = currency,
                    period = period.name,
                    startDateEpoch = startDateEpoch,
                    endDateEpoch = maxOf(startDateEpoch, endDateEpoch),
                    alert75 = alert75,
                    alert90 = alert90,
                    alert100 = alert100,
                    customThresholdPercent = customThresholdPercent.coerceIn(10, 100),
                    deleted = false,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    createdAtEpoch = old?.createdAtEpoch ?: now,
                    updatedAtEpoch = now,
                    lastSyncedAtEpoch = old?.lastSyncedAtEpoch
                )
            )
            evaluateBudgetAlerts(userId)
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(scope: CoroutineScope, userId: String, budgetId: String) {
        val old = dao.getBudgetById(budgetId) ?: return
        dao.upsertBudget(
            old.copy(
                deleted = true,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                updatedAtEpoch = System.currentTimeMillis()
            )
        )
        triggerBackgroundSync(scope, userId)
    }

    // --- Savings Goals ---
    suspend fun saveSavingsGoal(
        scope: CoroutineScope,
        userId: String,
        existingId: String?,
        name: String,
        targetAmount: Double,
        currency: String,
        targetDateEpoch: Long,
        sourceAccountId: String?,
        iconName: String = "savings",
        colorHex: String = "#16A879"
    ): Result<Unit> {
        return try {
            val clean = name.trim().take(80)
            require(clean.isNotEmpty() && targetAmount > 0.0) { "Invalid goal name or target" }
            val now = System.currentTimeMillis()
            val old = existingId?.let { dao.getSavingsGoalById(it) }
            val current = old?.currentAmount ?: 0.0
            dao.upsertSavingsGoal(
                SavingsGoalEntity(
                    id = existingId ?: UUID.randomUUID().toString(),
                    userId = userId,
                    name = clean,
                    targetAmount = targetAmount,
                    currentAmount = current,
                    currency = currency,
                    targetDateEpoch = targetDateEpoch,
                    sourceAccountId = sourceAccountId,
                    iconName = iconName,
                    colorHex = colorHex,
                    completed = current >= targetAmount,
                    deleted = false,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    createdAtEpoch = old?.createdAtEpoch ?: now,
                    updatedAtEpoch = now,
                    lastSyncedAtEpoch = old?.lastSyncedAtEpoch
                )
            )
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun contributeToSavingsGoal(
        scope: CoroutineScope,
        userId: String,
        goalId: String,
        accountId: String,
        amount: Double,
        type: ContributionType,
        note: String?
    ): Result<Unit> {
        return try {
            require(amount > 0.0) { "Contribution must be positive" }
            val goal = dao.getSavingsGoalById(goalId) ?: error("Goal not found")
            val acc = dao.getAccountById(accountId) ?: error("Account not found")
            val now = System.currentTimeMillis()
            val amountInAcc = amount * SupportedCurrency.convertRate(goal.currency, acc.currency)

            val newGoalAmt = if (type == ContributionType.DEPOSIT) {
                goal.currentAmount + amount
            } else {
                (goal.currentAmount - amount).coerceAtLeast(0.0)
            }
            val newAccBalance = if (type == ContributionType.DEPOSIT) {
                acc.currentBalance - amountInAcc
            } else {
                acc.currentBalance + amountInAcc
            }

            dao.upsertAccount(
                acc.copy(
                    currentBalance = newAccBalance,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    updatedAtEpoch = now
                )
            )
            dao.upsertSavingsGoal(
                goal.copy(
                    currentAmount = newGoalAmt,
                    completed = newGoalAmt >= goal.targetAmount,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    updatedAtEpoch = now
                )
            )
            dao.upsertSavingsContribution(
                SavingsContributionEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    goalId = goalId,
                    accountId = accountId,
                    amount = amount,
                    type = type.name,
                    note = note?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                    dateEpoch = now,
                    deleted = false,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    createdAtEpoch = now,
                    updatedAtEpoch = now
                )
            )
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSavingsGoal(scope: CoroutineScope, userId: String, goalId: String) {
        val goal = dao.getSavingsGoalById(goalId) ?: return
        dao.upsertSavingsGoal(
            goal.copy(
                deleted = true,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                updatedAtEpoch = System.currentTimeMillis()
            )
        )
        triggerBackgroundSync(scope, userId)
    }

    // --- Recurring Transactions ---
    suspend fun saveRecurringRule(
        scope: CoroutineScope,
        userId: String,
        existingId: String?,
        title: String,
        type: TransactionType,
        amount: Double,
        currency: String,
        accountId: String,
        categoryId: String,
        frequency: RecurringFrequency,
        intervalDays: Int,
        startDateEpoch: Long,
        endDateEpoch: Long?,
        reminderEnabled: Boolean,
        active: Boolean
    ): Result<Unit> {
        return try {
            val clean = title.trim().take(80)
            require(clean.isNotEmpty() && amount > 0.0) { "Invalid recurring title or amount" }
            val now = System.currentTimeMillis()
            val old = existingId?.let { dao.getRecurringRuleById(it) }
            dao.upsertRecurringRule(
                RecurringRuleEntity(
                    id = existingId ?: UUID.randomUUID().toString(),
                    userId = userId,
                    title = clean,
                    type = if (type == TransactionType.INCOME) TransactionType.INCOME.name else TransactionType.EXPENSE.name,
                    amount = amount,
                    currency = currency,
                    accountId = accountId,
                    categoryId = categoryId,
                    frequency = frequency.name,
                    intervalDays = intervalDays.coerceIn(1, 3650),
                    startDateEpoch = startDateEpoch,
                    endDateEpoch = endDateEpoch,
                    nextDueDateEpoch = old?.nextDueDateEpoch ?: startDateEpoch,
                    lastProcessedDateEpoch = old?.lastProcessedDateEpoch,
                    reminderEnabled = reminderEnabled,
                    active = active,
                    deleted = false,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    createdAtEpoch = old?.createdAtEpoch ?: now,
                    updatedAtEpoch = now,
                    lastSyncedAtEpoch = old?.lastSyncedAtEpoch
                )
            )
            processDueRecurringRulesInternal(userId)
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleRecurringActive(scope: CoroutineScope, userId: String, ruleId: String) {
        val rule = dao.getRecurringRuleById(ruleId) ?: return
        dao.upsertRecurringRule(
            rule.copy(
                active = !rule.active,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                updatedAtEpoch = System.currentTimeMillis()
            )
        )
        triggerBackgroundSync(scope, userId)
    }

    suspend fun deleteRecurringRule(scope: CoroutineScope, userId: String, ruleId: String) {
        val rule = dao.getRecurringRuleById(ruleId) ?: return
        dao.upsertRecurringRule(
            rule.copy(
                deleted = true,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                updatedAtEpoch = System.currentTimeMillis()
            )
        )
        triggerBackgroundSync(scope, userId)
    }

    suspend fun processDueRecurringRules(scope: CoroutineScope, userId: String): Int {
        val count = processDueRecurringRulesInternal(userId)
        if (count > 0) {
            evaluateBudgetAlerts(userId)
            triggerBackgroundSync(scope, userId)
        }
        return count
    }

    private suspend fun processDueRecurringRulesInternal(userId: String): Int {
        val now = System.currentTimeMillis()
        val settings = prefs.settings.first()
        val primaryCurrency = settings.primaryCurrency.code
        val activeRules = dao.getActiveRecurringRules(userId)
        var createdCount = 0

        for (rule in activeRules) {
            var due = rule.nextDueDateEpoch
            var lastProcessed = rule.lastProcessedDateEpoch
            var iterations = 0
            while (due <= now && (rule.endDateEpoch == null || due <= rule.endDateEpoch) && iterations < 24) {
                iterations++
                val deterministicId = UUID.nameUUIDFromBytes("rec:${rule.id}:$due".toByteArray()).toString()
                if (dao.getTransactionById(deterministicId) == null) {
                    val rate = SupportedCurrency.convertRate(rule.currency, primaryCurrency)
                    val tx = TransactionEntity(
                        id = deterministicId,
                        userId = userId,
                        type = rule.type,
                        amount = rule.amount,
                        currency = rule.currency,
                        exchangeRateToPrimary = rate,
                        primaryAmount = rule.amount * rate,
                        accountId = rule.accountId,
                        categoryId = rule.categoryId,
                        description = rule.title,
                        notes = "Auto-generated recurring entry",
                        paymentMethod = "Recurring",
                        transactionDateEpoch = due,
                        recurringInstance = true,
                        recurringRuleId = rule.id,
                        deleted = false,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        createdAtEpoch = now,
                        updatedAtEpoch = now
                    )
                    applyTransactionBalance(tx, now)
                    dao.upsertTransaction(tx)
                    createdCount++
                    if (rule.reminderEnabled && settings.notificationsEnabled && settings.recurringAlertsEnabled) {
                        NotificationHelper.showAlert(
                            context,
                            deterministicId.hashCode(),
                            "Recurring ${rule.type.lowercase().replaceFirstChar { it.uppercase() }}",
                            "${rule.title}: ${CurrencyFormatter.format(rule.amount, rule.currency)}"
                        )
                    }
                }
                lastProcessed = due
                due = computeNextDueDate(due, RecurringFrequency.safeValueOf(rule.frequency), rule.intervalDays)
            }

            if (due != rule.nextDueDateEpoch || lastProcessed != rule.lastProcessedDateEpoch) {
                dao.upsertRecurringRule(
                    rule.copy(
                        nextDueDateEpoch = due,
                        lastProcessedDateEpoch = lastProcessed,
                        syncStatus = SyncStatus.PENDING_UPSERT.name,
                        updatedAtEpoch = now
                    )
                )
            }
        }
        return createdCount
    }

    private fun computeNextDueDate(currentEpoch: Long, freq: RecurringFrequency, intervalDays: Int): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = currentEpoch }
        when (freq) {
            RecurringFrequency.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
            RecurringFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            RecurringFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            RecurringFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
            RecurringFrequency.CUSTOM_DAYS -> cal.add(Calendar.DAY_OF_YEAR, intervalDays.coerceAtLeast(1))
        }
        return cal.timeInMillis
    }

    // --- Debts & Loans ---
    suspend fun saveDebt(
        scope: CoroutineScope,
        userId: String,
        existingId: String?,
        personName: String,
        type: DebtType,
        totalAmount: Double,
        currency: String,
        accountId: String,
        dueDateEpoch: Long,
        note: String?,
        reminderEnabled: Boolean
    ): Result<Unit> {
        return try {
            val clean = personName.trim().take(80)
            require(clean.isNotEmpty() && totalAmount > 0.0) { "Invalid person or amount" }
            val now = System.currentTimeMillis()
            val old = existingId?.let { dao.getDebtById(it) }
            val paid = old?.paidAmount ?: 0.0
            dao.upsertDebt(
                DebtEntity(
                    id = existingId ?: UUID.randomUUID().toString(),
                    userId = userId,
                    personName = clean,
                    type = type.name,
                    totalAmount = totalAmount,
                    paidAmount = paid,
                    currency = currency,
                    accountId = accountId,
                    dueDateEpoch = dueDateEpoch,
                    note = note?.trim()?.takeIf { it.isNotBlank() }?.take(400),
                    reminderEnabled = reminderEnabled,
                    settled = paid >= totalAmount,
                    deleted = false,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    createdAtEpoch = old?.createdAtEpoch ?: now,
                    updatedAtEpoch = now,
                    lastSyncedAtEpoch = old?.lastSyncedAtEpoch
                )
            )
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordDebtPayment(
        scope: CoroutineScope,
        userId: String,
        debtId: String,
        accountId: String,
        amount: Double,
        note: String?
    ): Result<Unit> {
        return try {
            require(amount > 0.0) { "Payment amount must be positive" }
            val debt = dao.getDebtById(debtId) ?: error("Debt record not found")
            val acc = dao.getAccountById(accountId) ?: error("Account not found")
            val now = System.currentTimeMillis()
            val remaining = (debt.totalAmount - debt.paidAmount).coerceAtLeast(0.0)
            val applied = amount.coerceAtMost(remaining).takeIf { it > 0.0 } ?: amount
            val amountInAcc = applied * SupportedCurrency.convertRate(debt.currency, acc.currency)

            val newAccBalance = if (DebtType.safeValueOf(debt.type) == DebtType.LENT) {
                acc.currentBalance + amountInAcc
            } else {
                acc.currentBalance - amountInAcc
            }
            val newPaid = debt.paidAmount + applied

            dao.upsertAccount(
                acc.copy(
                    currentBalance = newAccBalance,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    updatedAtEpoch = now
                )
            )
            dao.upsertDebt(
                debt.copy(
                    paidAmount = newPaid,
                    settled = newPaid >= debt.totalAmount - 0.005,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    updatedAtEpoch = now
                )
            )
            dao.upsertDebtPayment(
                DebtPaymentEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    debtId = debtId,
                    accountId = accountId,
                    amount = applied,
                    dateEpoch = now,
                    note = note?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                    deleted = false,
                    syncStatus = SyncStatus.PENDING_UPSERT.name,
                    createdAtEpoch = now,
                    updatedAtEpoch = now
                )
            )
            triggerBackgroundSync(scope, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteDebt(scope: CoroutineScope, userId: String, debtId: String) {
        val debt = dao.getDebtById(debtId) ?: return
        dao.upsertDebt(
            debt.copy(
                deleted = true,
                syncStatus = SyncStatus.PENDING_UPSERT.name,
                updatedAtEpoch = System.currentTimeMillis()
            )
        )
        triggerBackgroundSync(scope, userId)
    }

    // --- Budget Alert Evaluator ---
    private suspend fun evaluateBudgetAlerts(userId: String) {
        val settings: UserSettings = prefs.settings.first()
        if (!settings.notificationsEnabled || !settings.budgetAlertsEnabled) return

        val budgets = dao.getAllBudgetsRaw(userId).filter { !it.deleted }
        val txs = dao.getAllTransactionsRaw(userId).filter { !it.deleted && it.type == TransactionType.EXPENSE.name }

        for (budget in budgets) {
            val spentInBudgetCurrency = txs
                .filter { tx ->
                    tx.transactionDateEpoch in budget.startDateEpoch..budget.endDateEpoch &&
                        (budget.categoryId == null || tx.categoryId == budget.categoryId)
                }
                .sumOf { tx ->
                    tx.amount * SupportedCurrency.convertRate(tx.currency, budget.currency)
                }
            val pct = ((spentInBudgetCurrency / budget.limitAmount) * 100.0).toInt()
            val thresholds = buildList {
                if (budget.alert100) add(100)
                if (budget.alert90) add(90)
                if (budget.alert75) add(75)
                add(budget.customThresholdPercent)
            }.distinct().sortedDescending()

            for (th in thresholds) {
                if (pct >= th) {
                    val alertKey = "${budget.id}:${budget.startDateEpoch}:$th"
                    if (!settings.firedAlertKeys.contains(alertKey)) {
                        prefs.markAlertFired(alertKey)
                        val msg = "${budget.name} has reached $pct% (${CurrencyFormatter.format(spentInBudgetCurrency, budget.currency)} / ${CurrencyFormatter.format(budget.limitAmount, budget.currency)})"
                        NotificationHelper.showAlert(context, alertKey.hashCode(), "Finora Budget Alert", msg)
                    }
                    break
                }
            }
        }
    }

    suspend fun updateCloudPreferences(userId: String, settings: UserSettings): Result<Unit> {
        if (!syncService.isOnline()) {
            FinoraSyncWorker.enqueueNow(context, userId)
            return Result.failure(IllegalStateException("Settings saved locally. Cloud update queued for when the network returns."))
        }
        val result = syncService.updateProfilePreferences(
            userId = userId,
            primaryCurrency = settings.primaryCurrency.code,
            language = settings.language.code,
            themeMode = settings.themeMode.name
        )
        if (result.isFailure) {
            FinoraSyncWorker.enqueueNow(context, userId)
            _syncMessage.value = result.exceptionOrNull()?.localizedMessage
        }
        return result
    }

    suspend fun wipeAllUserData(userId: String): Result<Unit> {
        return try {
            if (!syncService.isOnline()) {
                return Result.failure(IllegalStateException("Connect to the internet before deleting all cloud data. No data was deleted."))
            }
            syncService.deleteAllUserData(userId).getOrThrow()
            dao.deleteAllDebtPaymentsForUser(userId)
            dao.deleteAllDebtsForUser(userId)
            dao.deleteAllRecurringRulesForUser(userId)
            dao.deleteAllSavingsContributionsForUser(userId)
            dao.deleteAllSavingsGoalsForUser(userId)
            dao.deleteAllBudgetsForUser(userId)
            dao.deleteAllTransactionsForUser(userId)
            dao.deleteAllCategoriesForUser(userId)
            dao.deleteAllAccountsForUser(userId)
            prefs.clearUserSpecificState()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun seedDefaultsForNewUser(userId: String, currency: String) {
        val now = System.currentTimeMillis()
        val defaultAccounts = listOf(
            AccountEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                name = "Cash Wallet",
                type = AccountType.CASH.name,
                currency = currency,
                initialBalance = 0.0,
                currentBalance = 0.0,
                colorHex = "#16A879",
                iconName = "payments",
                createdAtEpoch = now,
                updatedAtEpoch = now
            ),
            AccountEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                name = "Bank Account",
                type = AccountType.BANK.name,
                currency = currency,
                initialBalance = 0.0,
                currentBalance = 0.0,
                colorHex = "#14243A",
                iconName = "account_balance",
                createdAtEpoch = now,
                updatedAtEpoch = now
            )
        )
        dao.upsertAccounts(defaultAccounts)

        val incomeCategories = listOf(
            Triple("Salary", "work", "#16A879"),
            Triple("Business", "storefront", "#0EA5E9"),
            Triple("Freelancing", "laptop", "#8B5CF6"),
            Triple("Investment Returns", "trending_up", "#10B981"),
            Triple("Rental Income", "home", "#F59E0B"),
            Triple("Gifts", "card_giftcard", "#EC4899"),
            Triple("Interest", "savings", "#14B8A6"),
            Triple("Other Income", "attach_money", "#64748B")
        ).map { (name, icon, color) ->
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                name = name,
                type = CategoryType.INCOME.name,
                iconName = icon,
                colorHex = color,
                defaultCategory = true,
                createdAtEpoch = now,
                updatedAtEpoch = now
            )
        }

        val expenseCategories = listOf(
            Triple("Food & Dining", "restaurant", "#E5484D"),
            Triple("Groceries", "shopping_cart", "#F97316"),
            Triple("Transportation", "directions_car", "#3B82F6"),
            Triple("Shopping", "shopping_bag", "#EC4899"),
            Triple("Rent", "home", "#8B5CF6"),
            Triple("Utilities", "bolt", "#EAB308"),
            Triple("Education", "school", "#06B6D4"),
            Triple("Healthcare", "medical_services", "#EF4444"),
            Triple("Entertainment", "movie", "#A855F7"),
            Triple("Travel", "flight", "#0EA5E9"),
            Triple("Family", "family_restroom", "#F43F5E"),
            Triple("Personal Care", "spa", "#14B8A6"),
            Triple("Internet & Mobile", "wifi", "#6366F1"),
            Triple("Subscriptions", "subscriptions", "#D946EF"),
            Triple("Other Expenses", "receipt_long", "#64748B")
        ).map { (name, icon, color) ->
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                name = name,
                type = CategoryType.EXPENSE.name,
                iconName = icon,
                colorHex = color,
                defaultCategory = true,
                createdAtEpoch = now,
                updatedAtEpoch = now
            )
        }

        dao.upsertCategories(incomeCategories + expenseCategories)
    }
}
