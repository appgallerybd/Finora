package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.preferences.UserSettings
import com.example.data.repository.FinoraRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class DashboardTimeFilter {
    TODAY, THIS_WEEK, THIS_MONTH, THIS_YEAR, CUSTOM
}

data class FinoraUiState(
    val isInitializing: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val savingsContributions: List<SavingsContributionEntity> = emptyList(),
    val recurringRules: List<RecurringRuleEntity> = emptyList(),
    val debts: List<DebtEntity> = emptyList(),
    val debtPayments: List<DebtPaymentEntity> = emptyList(),
    val pendingSyncCount: Int = 0,
    val syncHealth: SyncHealth = SyncHealth.SYNCED,
    val syncError: String? = null,
    val bannerMessage: String? = null
)

class FinoraViewModel(
    val repository: FinoraRepository,
    val currentUserId: String,
    val displayName: String,
    val email: String?,
    val photoUrl: String?
) : ViewModel() {

    private val _isInitializing = MutableStateFlow(true)
    private val _bannerMessage = MutableStateFlow<String?>(null)

    private val coreDataFlow = combine(
        repository.prefs.settings,
        repository.observeAccounts(currentUserId),
        repository.observeCategories(currentUserId),
        repository.observeTransactions(currentUserId),
        repository.observeBudgets(currentUserId)
    ) { settings, accounts, categories, transactions, budgets ->
        CoreDataBundle(settings, accounts, categories, transactions, budgets)
    }

    private val extraDataFlow = combine(
        repository.observeSavingsGoals(currentUserId),
        repository.observeSavingsContributions(currentUserId),
        repository.observeRecurringRules(currentUserId),
        repository.observeDebts(currentUserId),
        repository.observeDebtPayments(currentUserId)
    ) { goals, contribs, rules, debts, payments ->
        ExtraDataBundle(goals, contribs, rules, debts, payments)
    }

    private val syncMetaFlow = combine(
        repository.observePendingSyncCount(currentUserId),
        repository.syncHealth,
        repository.syncMessage,
        _isInitializing,
        _bannerMessage
    ) { pending, health, syncMsg, init, banner ->
        SyncMetaBundle(pending, health, syncMsg, init, banner)
    }

    val uiState: StateFlow<FinoraUiState> = combine(
        coreDataFlow,
        extraDataFlow,
        syncMetaFlow
    ) { core, extra, syncMeta ->
        FinoraUiState(
            isInitializing = syncMeta.isInitializing,
            settings = core.settings,
            accounts = core.accounts,
            categories = core.categories,
            transactions = core.transactions,
            budgets = core.budgets,
            savingsGoals = extra.goals,
            savingsContributions = extra.contributions,
            recurringRules = extra.rules,
            debts = extra.debts,
            debtPayments = extra.payments,
            pendingSyncCount = syncMeta.pendingCount,
            syncHealth = syncMeta.health,
            syncError = syncMeta.syncMessage,
            bannerMessage = syncMeta.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FinoraUiState()
    )

    init {
        viewModelScope.launch {
            repository.initializeUserSession(
                userId = currentUserId,
                displayName = displayName,
                email = email,
                photoUrl = photoUrl
            )
            _isInitializing.value = false
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(msg: String) {
        _bannerMessage.value = msg
    }

    fun syncNow() {
        viewModelScope.launch {
            val res = repository.syncNow(currentUserId)
            res.onFailure { _bannerMessage.value = it.localizedMessage ?: "Sync failed" }
        }
    }

    fun saveTransaction(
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
    ) {
        viewModelScope.launch {
            val res = repository.saveTransaction(
                scope = viewModelScope,
                userId = currentUserId,
                existingId = existingId,
                type = type,
                amount = amount,
                currency = currency,
                accountId = accountId,
                toAccountId = toAccountId,
                categoryId = categoryId,
                description = description,
                notes = notes,
                paymentMethod = paymentMethod,
                receiptUri = receiptUri,
                dateEpoch = dateEpoch
            )
            res.onFailure { _bannerMessage.value = it.localizedMessage ?: "Failed to save transaction" }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteTransaction(viewModelScope, currentUserId, id)
        }
    }

    fun saveAccount(
        existingId: String?,
        name: String,
        type: AccountType,
        currency: String,
        initialBalance: Double,
        colorHex: String,
        iconName: String
    ) {
        viewModelScope.launch {
            repository.saveAccount(
                scope = viewModelScope,
                userId = currentUserId,
                existingId = existingId,
                name = name,
                type = type,
                currency = currency,
                initialBalance = initialBalance,
                colorHex = colorHex,
                iconName = iconName
            ).onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun toggleArchiveAccount(accountId: String) {
        viewModelScope.launch {
            repository.toggleArchiveAccount(viewModelScope, currentUserId, accountId)
        }
    }

    fun saveCategory(existingId: String?, name: String, type: CategoryType, iconName: String, colorHex: String) {
        viewModelScope.launch {
            repository.saveCategory(viewModelScope, currentUserId, existingId, name, type, iconName, colorHex)
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch {
            repository.deleteCategory(viewModelScope, currentUserId, id)
        }
    }

    fun saveBudget(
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
    ) {
        viewModelScope.launch {
            repository.saveBudget(
                viewModelScope, currentUserId, existingId, name, categoryId, limitAmount,
                currency, period, startDateEpoch, endDateEpoch, alert75, alert90, alert100, customThresholdPercent
            ).onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun deleteBudget(id: String) {
        viewModelScope.launch { repository.deleteBudget(viewModelScope, currentUserId, id) }
    }

    fun saveSavingsGoal(
        existingId: String?,
        name: String,
        targetAmount: Double,
        currency: String,
        targetDateEpoch: Long,
        sourceAccountId: String?
    ) {
        viewModelScope.launch {
            repository.saveSavingsGoal(viewModelScope, currentUserId, existingId, name, targetAmount, currency, targetDateEpoch, sourceAccountId)
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun contributeToGoal(goalId: String, accountId: String, amount: Double, type: ContributionType, note: String?) {
        viewModelScope.launch {
            repository.contributeToSavingsGoal(viewModelScope, currentUserId, goalId, accountId, amount, type, note)
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun deleteGoal(id: String) {
        viewModelScope.launch { repository.deleteSavingsGoal(viewModelScope, currentUserId, id) }
    }

    fun saveRecurringRule(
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
    ) {
        viewModelScope.launch {
            repository.saveRecurringRule(
                viewModelScope, currentUserId, existingId, title, type, amount, currency,
                accountId, categoryId, frequency, intervalDays, startDateEpoch, endDateEpoch, reminderEnabled, active
            ).onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun toggleRecurringActive(id: String) {
        viewModelScope.launch { repository.toggleRecurringActive(viewModelScope, currentUserId, id) }
    }

    fun deleteRecurringRule(id: String) {
        viewModelScope.launch { repository.deleteRecurringRule(viewModelScope, currentUserId, id) }
    }

    fun processDueRecurringNow() {
        viewModelScope.launch {
            val count = repository.processDueRecurringRules(viewModelScope, currentUserId)
            _bannerMessage.value = if (count > 0) "Processed $count recurring transactions" else "No recurring items due"
        }
    }

    fun saveDebt(
        existingId: String?,
        personName: String,
        type: DebtType,
        totalAmount: Double,
        currency: String,
        accountId: String,
        dueDateEpoch: Long,
        note: String?,
        reminderEnabled: Boolean
    ) {
        viewModelScope.launch {
            repository.saveDebt(viewModelScope, currentUserId, existingId, personName, type, totalAmount, currency, accountId, dueDateEpoch, note, reminderEnabled)
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun recordDebtPayment(debtId: String, accountId: String, amount: Double, note: String?) {
        viewModelScope.launch {
            repository.recordDebtPayment(viewModelScope, currentUserId, debtId, accountId, amount, note)
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun deleteDebt(id: String) {
        viewModelScope.launch { repository.deleteDebt(viewModelScope, currentUserId, id) }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            repository.prefs.setLanguage(lang)
            repository.updateCloudPreferences(currentUserId, repository.prefs.settings.first())
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Cloud preferences will sync when online" }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.prefs.setThemeMode(mode)
            repository.updateCloudPreferences(currentUserId, repository.prefs.settings.first())
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Cloud preferences will sync when online" }
        }
    }

    fun setPrimaryCurrency(currency: SupportedCurrency) {
        viewModelScope.launch {
            repository.prefs.setPrimaryCurrency(currency)
            repository.updateCloudPreferences(currentUserId, repository.prefs.settings.first())
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Cloud preferences will sync when online" }
        }
    }

    fun setAppLock(enabled: Boolean, pinHash: String? = null, biometric: Boolean? = null) {
        viewModelScope.launch {
            repository.prefs.setAppLock(enabled, pinHash, biometric)
        }
    }

    fun setNotificationSettings(
        master: Boolean? = null,
        budget: Boolean? = null,
        recurring: Boolean? = null,
        debt: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.prefs.setNotificationSettings(master, budget, recurring, debt)
        }
    }

    fun deleteAllData(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.wipeAllUserData(currentUserId)
                .onSuccess { onComplete() }
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    private data class CoreDataBundle(
        val settings: UserSettings,
        val accounts: List<AccountEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<TransactionEntity>,
        val budgets: List<BudgetEntity>
    )

    private data class ExtraDataBundle(
        val goals: List<SavingsGoalEntity>,
        val contributions: List<SavingsContributionEntity>,
        val rules: List<RecurringRuleEntity>,
        val debts: List<DebtEntity>,
        val payments: List<DebtPaymentEntity>
    )

    private data class SyncMetaBundle(
        val pendingCount: Int,
        val health: SyncHealth,
        val syncMessage: String?,
        val isInitializing: Boolean,
        val banner: String?
    )
}
