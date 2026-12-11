package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.*
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException

data class SupabaseUserProfile(
    val primaryCurrency: String,
    val language: String,
    val themeMode: String
)

/** Offline-first Room <-> Supabase PostgREST synchronizer. */
class SupabaseSyncService(
    private val context: Context,
    private val api: SupabaseDatabaseClient
) {
    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun ensureOrFetchProfile(
        userId: String, displayName: String, email: String?, photoUrl: String?,
        defaultCurrency: String, defaultLanguage: String, defaultTheme: String
    ): Result<SupabaseUserProfile> = runCatching {
        val existing = api.select("profiles", userId).getOrThrow()
        if (existing.length() > 0) {
            val row = existing.getJSONObject(0)
            SupabaseUserProfile(
                row.optString("primary_currency", defaultCurrency),
                row.optString("language", defaultLanguage),
                row.optString("theme_mode", defaultTheme)
            )
        } else {
            val row = JSONObject()
                .put("user_id", userId)
                .put("display_name", displayName.ifBlank { "Finora User" }.take(80))
                .put("email", email)
                .put("photo_url", photoUrl)
                .put("primary_currency", defaultCurrency)
                .put("language", defaultLanguage)
                .put("theme_mode", defaultTheme)
            api.upsertProfile(userId, row).getOrThrow()
            SupabaseUserProfile(defaultCurrency, defaultLanguage, defaultTheme)
        }
    }

    suspend fun updateProfilePreferences(
        userId: String, primaryCurrency: String, language: String, themeMode: String
    ): Result<Unit> = api.patchProfile(
        userId,
        JSONObject()
            .put("primary_currency", primaryCurrency)
            .put("language", language)
            .put("theme_mode", themeMode)
    )

    suspend fun hasRemoteUserData(userId: String): Result<Boolean> = runCatching {
        val tables = listOf(
            "accounts", "categories", "transactions", "budgets",
            "savings_goals", "savings_contributions", "recurring_rules",
            "debts", "debt_payments"
        )
        for (table in tables) {
            if (api.selectAll(table, userId).getOrThrow().length() > 0) return@runCatching true
        }
        false
    }

    suspend fun pushPendingToCloud(userId: String, dao: FinoraDao): Result<Int> = runCatching {
        var total = 0
        val now = System.currentTimeMillis()
        val batchSize = 100

        val accounts = dao.getPendingAccounts(userId)
        accounts.chunked(batchSize).forEach { batch ->
            api.upsert("accounts", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markAccountSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += accounts.size

        val categories = dao.getPendingCategories(userId)
        categories.chunked(batchSize).forEach { batch ->
            api.upsert("categories", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markCategorySynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += categories.size

        val transactions = dao.getPendingTransactions(userId)
        transactions.chunked(batchSize).forEach { batch ->
            api.upsert("transactions", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markTransactionSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += transactions.size

        val budgets = dao.getPendingBudgets(userId)
        budgets.chunked(batchSize).forEach { batch ->
            api.upsert("budgets", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markBudgetSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += budgets.size

        val goals = dao.getPendingSavingsGoals(userId)
        goals.chunked(batchSize).forEach { batch ->
            api.upsert("savings_goals", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markSavingsGoalSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += goals.size

        val contributions = dao.getPendingSavingsContributions(userId)
        contributions.chunked(batchSize).forEach { batch ->
            api.upsert("savings_contributions", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markSavingsContributionSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += contributions.size

        val rules = dao.getPendingRecurringRules(userId)
        rules.chunked(batchSize).forEach { batch ->
            api.upsert("recurring_rules", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markRecurringRuleSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += rules.size

        val debts = dao.getPendingDebts(userId)
        debts.chunked(batchSize).forEach { batch ->
            api.upsert("debts", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markDebtSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += debts.size

        val payments = dao.getPendingDebtPayments(userId)
        payments.chunked(batchSize).forEach { batch ->
            api.upsert("debt_payments", userId, JSONArray(batch.map { it.toJson() })).getOrThrow()
            batch.forEach { dao.markDebtPaymentSynced(userId, it.id, it.updatedAtEpoch, now) }
        }
        total += payments.size
        total
    }

    suspend fun pullAllFromCloud(userId: String, dao: FinoraDao): Result<Int> = runCatching {
        val now = System.currentTimeMillis()
        var count = 0
        suspend fun rows(table: String) = api.selectAll(table, userId).getOrThrow()
        val remoteAccounts = rows("accounts").toObjects { it.toAccount(userId, now) }
        count += merge(remoteAccounts, dao.getAllAccountsRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertAccounts(it) })
        val remoteCategories = rows("categories").toObjects { it.toCategory(userId, now) }
        count += merge(remoteCategories, dao.getAllCategoriesRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertCategories(it) })
        val remoteTransactions = rows("transactions").toObjects { it.toTransaction(userId, now) }
        count += merge(remoteTransactions, dao.getAllTransactionsRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertTransactions(it) })
        val remoteBudgets = rows("budgets").toObjects { it.toBudget(userId, now) }
        count += merge(remoteBudgets, dao.getAllBudgetsRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertBudgets(it) })
        val remoteGoals = rows("savings_goals").toObjects { it.toGoal(userId, now) }
        count += merge(remoteGoals, dao.getAllSavingsGoalsRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertSavingsGoals(it) })
        val remoteContribs = rows("savings_contributions").toObjects { it.toContribution(userId, now) }
        count += merge(remoteContribs, dao.getAllSavingsContributionsRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertSavingsContributions(it) })
        val remoteRules = rows("recurring_rules").toObjects { it.toRule(userId, now) }
        count += merge(remoteRules, dao.getAllRecurringRulesRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertRecurringRules(it) })
        val remoteDebts = rows("debts").toObjects { it.toDebt(userId, now) }
        count += merge(remoteDebts, dao.getAllDebtsRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertDebts(it) })
        val remotePayments = rows("debt_payments").toObjects { it.toDebtPayment(userId, now) }
        count += merge(remotePayments, dao.getAllDebtPaymentsRaw(userId), { it.id }, { it.syncStatus }, { it.updatedAtEpoch }, { it.updatedAtEpoch }, { dao.upsertDebtPayments(it) })
        count
    }

    private suspend fun <T> merge(
        remote: List<T>, local: List<T>, id: (T)->String, status: (T)->String,
        remoteTime: (T)->Long, localTime: (T)->Long, save: suspend (List<T>)->Unit
    ): Int {
        val localById = local.associateBy(id)
        val chosen = remote.filter { item ->
            val old = localById[id(item)]
            old == null || (status(old) == SyncStatus.SYNCED.name && remoteTime(item) > localTime(old))
        }
        if (chosen.isNotEmpty()) save(chosen)
        return chosen.size
    }

    suspend fun deleteAllUserData(userId: String): Result<Unit> = runCatching {
        listOf("debt_payments","debts","recurring_rules","savings_contributions","savings_goals","budgets","transactions","categories","accounts","profiles")
            .forEach { api.deleteUserRows(it, userId).getOrThrow() }
    }

    private fun <T> JSONArray.toObjects(convert: (JSONObject)->T): List<T> =
        (0 until length()).map { convert(getJSONObject(it)) }

    private fun AccountEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("name",name).put("type",type).put("currency",currency).put("initial_balance",initialBalance).put("current_balance",currentBalance).put("color_hex",colorHex).put("icon_name",iconName).put("archived",archived).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun CategoryEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("name",name).put("type",type).put("icon_name",iconName).put("color_hex",colorHex).put("default_category",defaultCategory).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun TransactionEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("type",type).put("amount",amount).put("currency",currency).put("exchange_rate_to_primary",exchangeRateToPrimary).put("primary_amount",primaryAmount).put("account_id",accountId).put("to_account_id",toAccountId ?: JSONObject.NULL).put("category_id",categoryId).put("description",description).put("notes",notes ?: JSONObject.NULL).put("payment_method",paymentMethod).put("receipt_uri",receiptUri ?: JSONObject.NULL).put("transaction_date_epoch",transactionDateEpoch).put("recurring_instance",recurringInstance).put("recurring_rule_id",recurringRuleId ?: JSONObject.NULL).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun BudgetEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("name",name).put("category_id",categoryId ?: JSONObject.NULL).put("limit_amount",limitAmount).put("currency",currency).put("period",period).put("start_date_epoch",startDateEpoch).put("end_date_epoch",endDateEpoch ?: JSONObject.NULL).put("alert75",alert75).put("alert90",alert90).put("alert100",alert100).put("custom_threshold_percent",customThresholdPercent).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun SavingsGoalEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("name",name).put("target_amount",targetAmount).put("current_amount",currentAmount).put("currency",currency).put("target_date_epoch",targetDateEpoch).put("source_account_id",sourceAccountId ?: JSONObject.NULL).put("icon_name",iconName).put("color_hex",colorHex).put("completed",completed).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun SavingsContributionEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("goal_id",goalId).put("account_id",accountId).put("amount",amount).put("type",type).put("note",note ?: JSONObject.NULL).put("date_epoch",dateEpoch).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun RecurringRuleEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("title",title).put("type",type).put("amount",amount).put("currency",currency).put("account_id",accountId).put("category_id",categoryId).put("frequency",frequency).put("interval_days",intervalDays).put("start_date_epoch",startDateEpoch).put("end_date_epoch",endDateEpoch).put("next_due_date_epoch",nextDueDateEpoch).put("last_processed_date_epoch",lastProcessedDateEpoch ?: JSONObject.NULL).put("reminder_enabled",reminderEnabled).put("active",active).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun DebtEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("person_name",personName).put("type",type).put("total_amount",totalAmount).put("paid_amount",paidAmount).put("currency",currency).put("account_id",accountId).put("due_date_epoch",dueDateEpoch).put("note",note).put("reminder_enabled",reminderEnabled).put("settled",settled).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)
    private fun DebtPaymentEntity.toJson() = JSONObject().put("user_id",userId).put("id",id).put("debt_id",debtId).put("account_id",accountId).put("amount",amount).put("date_epoch",dateEpoch).put("note",note).put("deleted",deleted).put("created_at_epoch",createdAtEpoch).put("updated_at_epoch",updatedAtEpoch)

    private fun JSONObject.str(key:String, default:String="")=optString(key,default).takeUnless{it=="null"} ?: default
    private fun JSONObject.long(key:String)=optLong(key,0L)
    private fun JSONObject.double(key:String)=optDouble(key,0.0)
    private fun JSONObject.bool(key:String, default:Boolean=false)=if(has(key)&&!isNull(key)) optBoolean(key,default) else default
    private fun JSONObject.nullableString(key:String)=if(isNull(key)) null else optString(key).takeIf{it.isNotBlank()}
    private fun JSONObject.nullableLong(key:String)=if(isNull(key)) null else optLong(key)
    private fun JSONObject.toAccount(uid:String,now:Long)=AccountEntity(str("id"),uid,str("name"),str("type","CASH"),str("currency","USD"),double("initial_balance"),double("current_balance"),str("color_hex","#16A879"),str("icon_name","wallet"),bool("archived"),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toCategory(uid:String,now:Long)=CategoryEntity(str("id"),uid,str("name"),str("type","EXPENSE"),str("icon_name","category"),str("color_hex","#14243A"),bool("default_category"),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toTransaction(uid:String,now:Long)=TransactionEntity(str("id"),uid,str("type","EXPENSE"),double("amount"),str("currency","USD"),double("exchange_rate_to_primary").takeIf{it!=0.0}?:1.0,double("primary_amount"),str("account_id"),nullableString("to_account_id"),str("category_id"),str("description"),nullableString("notes"),str("payment_method","Cash"),nullableString("receipt_uri"),long("transaction_date_epoch"),bool("recurring_instance"),nullableString("recurring_rule_id"),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toBudget(uid:String,now:Long)=BudgetEntity(str("id"),uid,str("name"),nullableString("category_id"),double("limit_amount"),str("currency","USD"),str("period","MONTHLY"),long("start_date_epoch"),long("end_date_epoch"),bool("alert75",true),bool("alert90",true),bool("alert100",true),optInt("custom_threshold_percent",80),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toGoal(uid:String,now:Long)=SavingsGoalEntity(str("id"),uid,str("name"),double("target_amount"),double("current_amount"),str("currency","USD"),long("target_date_epoch"),nullableString("source_account_id"),str("icon_name","savings"),str("color_hex","#16A879"),bool("completed"),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toContribution(uid:String,now:Long)=SavingsContributionEntity(str("id"),uid,str("goal_id"),str("account_id"),double("amount"),str("type","DEPOSIT"),nullableString("note"),long("date_epoch"),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toRule(uid:String,now:Long)=RecurringRuleEntity(str("id"),uid,str("title"),str("type","EXPENSE"),double("amount"),str("currency","USD"),str("account_id"),str("category_id"),str("frequency","MONTHLY"),optInt("interval_days",30),long("start_date_epoch"),nullableLong("end_date_epoch"),long("next_due_date_epoch"),nullableLong("last_processed_date_epoch"),bool("reminder_enabled",true),bool("active",true),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toDebt(uid:String,now:Long)=DebtEntity(str("id"),uid,str("person_name"),str("type","LENT"),double("total_amount"),double("paid_amount"),str("currency","USD"),str("account_id"),long("due_date_epoch"),nullableString("note"),bool("reminder_enabled",true),bool("settled"),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
    private fun JSONObject.toDebtPayment(uid:String,now:Long)=DebtPaymentEntity(str("id"),uid,str("debt_id"),str("account_id"),double("amount"),long("date_epoch"),nullableString("note"),bool("deleted"),SyncStatus.SYNCED.name,long("created_at_epoch"),long("updated_at_epoch"),now)
}
