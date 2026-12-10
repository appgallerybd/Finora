package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.R
import com.example.data.local.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncService(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUserId(expectedUid: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing.")
        check(uid == expectedUid) { "Signed-in user mismatch during Firestore operation." }
        return uid
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun ensureOrFetchProfile(
        userId: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
        defaultCurrency: String,
        defaultLanguage: String,
        defaultTheme: String
    ): Result<FsUserProfile> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(FsUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("displayName", displayName.ifBlank { "Finora User" }.take(80))
                if (!email.isNullOrBlank()) put("email", email.take(160))
                if (!photoUrl.isNullOrBlank()) put("photoUrl", photoUrl.take(500))
                put("primaryCurrency", defaultCurrency)
                put("language", defaultLanguage)
                put("themeMode", defaultTheme)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            val created = docRef.get().await()
                .toObject(FsUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: FsUserProfile(
                    id = uid,
                    userId = uid,
                    displayName = displayName,
                    email = email,
                    photoUrl = photoUrl,
                    primaryCurrency = defaultCurrency,
                    language = defaultLanguage,
                    themeMode = defaultTheme
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        userId: String,
        primaryCurrency: String,
        language: String,
        themeMode: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "primaryCurrency" to primaryCurrency,
                    "language" to language,
                    "themeMode" to themeMode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun hasRemoteUserData(userId: String): Result<Boolean> {
        val path = "users/$userId/categories"
        return try {
            val uid = requireUserId(userId)
            val cats = db.collection("users").document(uid).collection("categories").limit(1).get().await()
            val accs = db.collection("users").document(uid).collection("accounts").limit(1).get().await()
            Result.success(!cats.isEmpty || !accs.isEmpty)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    private suspend fun upsertDocumentSafely(
        docRef: DocumentReference,
        createMap: () -> Map<String, Any>,
        updateMap: () -> Map<String, Any>,
        previouslySynced: Boolean
    ) {
        if (previouslySynced) {
            try {
                docRef.update(updateMap()).await()
                return
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.NOT_FOUND) throw e
            }
        }
        val exists = docRef.get().await().exists()
        if (exists) {
            docRef.update(updateMap()).await()
        } else {
            docRef.set(createMap()).await()
        }
    }

    suspend fun pushPendingToCloud(userId: String, dao: FinoraDao): Result<Int> {
        val basePath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val userDoc = db.collection("users").document(uid)
            val now = System.currentTimeMillis()
            var pushed = 0

            for (acc in dao.getPendingAccounts(uid)) {
                val ref = userDoc.collection("accounts").document(acc.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { acc.toFirestoreMap(isUpdate = false) },
                    updateMap = { acc.toFirestoreMap(isUpdate = true) },
                    previouslySynced = acc.lastSyncedAtEpoch != null
                )
                dao.upsertAccount(acc.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (cat in dao.getPendingCategories(uid)) {
                val ref = userDoc.collection("categories").document(cat.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { cat.toFirestoreMap(isUpdate = false) },
                    updateMap = { cat.toFirestoreMap(isUpdate = true) },
                    previouslySynced = cat.lastSyncedAtEpoch != null
                )
                dao.upsertCategory(cat.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (tx in dao.getPendingTransactions(uid)) {
                val ref = userDoc.collection("transactions").document(tx.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { tx.toFirestoreMap(isUpdate = false) },
                    updateMap = { tx.toFirestoreMap(isUpdate = true) },
                    previouslySynced = tx.lastSyncedAtEpoch != null
                )
                dao.upsertTransaction(tx.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (budget in dao.getPendingBudgets(uid)) {
                val ref = userDoc.collection("budgets").document(budget.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { budget.toFirestoreMap(isUpdate = false) },
                    updateMap = { budget.toFirestoreMap(isUpdate = true) },
                    previouslySynced = budget.lastSyncedAtEpoch != null
                )
                dao.upsertBudget(budget.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (goal in dao.getPendingSavingsGoals(uid)) {
                val ref = userDoc.collection("savings_goals").document(goal.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { goal.toFirestoreMap(isUpdate = false) },
                    updateMap = { goal.toFirestoreMap(isUpdate = true) },
                    previouslySynced = goal.lastSyncedAtEpoch != null
                )
                dao.upsertSavingsGoal(goal.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (contrib in dao.getPendingSavingsContributions(uid)) {
                val ref = userDoc.collection("savings_contributions").document(contrib.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { contrib.toFirestoreMap(isUpdate = false) },
                    updateMap = { contrib.toFirestoreMap(isUpdate = true) },
                    previouslySynced = contrib.lastSyncedAtEpoch != null
                )
                dao.upsertSavingsContribution(contrib.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (rule in dao.getPendingRecurringRules(uid)) {
                val ref = userDoc.collection("recurring_rules").document(rule.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { rule.toFirestoreMap(isUpdate = false) },
                    updateMap = { rule.toFirestoreMap(isUpdate = true) },
                    previouslySynced = rule.lastSyncedAtEpoch != null
                )
                dao.upsertRecurringRule(rule.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (debt in dao.getPendingDebts(uid)) {
                val ref = userDoc.collection("debts").document(debt.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { debt.toFirestoreMap(isUpdate = false) },
                    updateMap = { debt.toFirestoreMap(isUpdate = true) },
                    previouslySynced = debt.lastSyncedAtEpoch != null
                )
                dao.upsertDebt(debt.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            for (payment in dao.getPendingDebtPayments(uid)) {
                val ref = userDoc.collection("debt_payments").document(payment.id)
                upsertDocumentSafely(
                    docRef = ref,
                    createMap = { payment.toFirestoreMap(isUpdate = false) },
                    updateMap = { payment.toFirestoreMap(isUpdate = true) },
                    previouslySynced = payment.lastSyncedAtEpoch != null
                )
                dao.upsertDebtPayment(payment.copy(syncStatus = SyncStatus.SYNCED.name, lastSyncedAtEpoch = now))
                pushed++
            }

            Result.success(pushed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun pullAllFromCloud(userId: String, dao: FinoraDao): Result<Int> {
        val basePath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val userDoc = db.collection("users").document(uid)
            val now = System.currentTimeMillis()
            var pulled = 0

            // Accounts
            val remoteAccounts = userDoc.collection("accounts").get().await()
                .toObjects(FsAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localAccountMap = dao.getAllAccountsRaw(uid).associateBy { it.id }
            val mergedAccounts = remoteAccounts.mapNotNull { fs ->
                val local = localAccountMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedAccounts.isNotEmpty()) {
                dao.upsertAccounts(mergedAccounts)
                pulled += mergedAccounts.size
            }

            // Categories
            val remoteCats = userDoc.collection("categories").get().await()
                .toObjects(FsCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localCatMap = dao.getAllCategoriesRaw(uid).associateBy { it.id }
            val mergedCats = remoteCats.mapNotNull { fs ->
                val local = localCatMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedCats.isNotEmpty()) {
                dao.upsertCategories(mergedCats)
                pulled += mergedCats.size
            }

            // Transactions
            val remoteTxs = userDoc.collection("transactions").get().await()
                .toObjects(FsTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localTxMap = dao.getAllTransactionsRaw(uid).associateBy { it.id }
            val mergedTxs = remoteTxs.mapNotNull { fs ->
                val local = localTxMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedTxs.isNotEmpty()) {
                dao.upsertTransactions(mergedTxs)
                pulled += mergedTxs.size
            }

            // Budgets
            val remoteBudgets = userDoc.collection("budgets").get().await()
                .toObjects(FsBudget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localBudgetMap = dao.getAllBudgetsRaw(uid).associateBy { it.id }
            val mergedBudgets = remoteBudgets.mapNotNull { fs ->
                val local = localBudgetMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedBudgets.isNotEmpty()) {
                dao.upsertBudgets(mergedBudgets)
                pulled += mergedBudgets.size
            }

            // Savings Goals
            val remoteGoals = userDoc.collection("savings_goals").get().await()
                .toObjects(FsSavingsGoal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localGoalMap = dao.getAllSavingsGoalsRaw(uid).associateBy { it.id }
            val mergedGoals = remoteGoals.mapNotNull { fs ->
                val local = localGoalMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedGoals.isNotEmpty()) {
                dao.upsertSavingsGoals(mergedGoals)
                pulled += mergedGoals.size
            }

            // Savings Contributions
            val remoteContribs = userDoc.collection("savings_contributions").get().await()
                .toObjects(FsSavingsContribution::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localContribMap = dao.getAllSavingsContributionsRaw(uid).associateBy { it.id }
            val mergedContribs = remoteContribs.mapNotNull { fs ->
                val local = localContribMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedContribs.isNotEmpty()) {
                dao.upsertSavingsContributions(mergedContribs)
                pulled += mergedContribs.size
            }

            // Recurring Rules
            val remoteRules = userDoc.collection("recurring_rules").get().await()
                .toObjects(FsRecurringRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localRuleMap = dao.getAllRecurringRulesRaw(uid).associateBy { it.id }
            val mergedRules = remoteRules.mapNotNull { fs ->
                val local = localRuleMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedRules.isNotEmpty()) {
                dao.upsertRecurringRules(mergedRules)
                pulled += mergedRules.size
            }

            // Debts
            val remoteDebts = userDoc.collection("debts").get().await()
                .toObjects(FsDebt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localDebtMap = dao.getAllDebtsRaw(uid).associateBy { it.id }
            val mergedDebts = remoteDebts.mapNotNull { fs ->
                val local = localDebtMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedDebts.isNotEmpty()) {
                dao.upsertDebts(mergedDebts)
                pulled += mergedDebts.size
            }

            // Debt Payments
            val remotePayments = userDoc.collection("debt_payments").get().await()
                .toObjects(FsDebtPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localPaymentMap = dao.getAllDebtPaymentsRaw(uid).associateBy { it.id }
            val mergedPayments = remotePayments.mapNotNull { fs ->
                val local = localPaymentMap[fs.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || fs.updatedAtEpoch > local.updatedAtEpoch) {
                    fs.toEntity(now)
                } else null
            }
            if (mergedPayments.isNotEmpty()) {
                dao.upsertDebtPayments(mergedPayments)
                pulled += mergedPayments.size
            }

            Result.success(pulled)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, basePath)
            Result.failure(e)
        }
    }

    fun observeRemoteTransactions(userId: String): Flow<List<FsTransaction>> {
        val path = "users/$userId/transactions"
        return db.collection("users").document(userId).collection("transactions")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FsTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun deleteAllUserData(userId: String): Result<Unit> {
        val basePath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val userDoc = db.collection("users").document(uid)
            val collections = listOf(
                "accounts", "categories", "transactions", "budgets",
                "savings_goals", "savings_contributions", "recurring_rules",
                "debts", "debt_payments"
            )
            for (col in collections) {
                val docs = userDoc.collection(col).get().await()
                for (doc in docs.documents) {
                    doc.reference.delete().await()
                }
            }
            userDoc.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, basePath)
            Result.failure(e)
        }
    }
}
