package com.example.data.remote

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.Data
import androidx.work.WorkManager
import com.example.data.local.FinoraDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinoraRepository
import java.util.concurrent.TimeUnit

class FinoraSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID) ?: return Result.failure()
        val auth = SupabaseAuthClient(applicationContext)
        if (auth.currentUser()?.id != userId) return Result.success()
        val dao = FinoraDatabase.getInstance(applicationContext).finoraDao()
        val sync = SupabaseSyncService(applicationContext, SupabaseDatabaseClient(auth))
        val repository = FinoraRepository(
            context = applicationContext,
            dao = dao,
            syncService = sync,
            prefs = UserPreferencesRepository(applicationContext)
        )
        return repository.syncNow(userId).fold(
            onSuccess = { Result.success() },
            onFailure = { error ->
                if (runAttemptCount < 8) Result.retry() else Result.failure(
                    androidx.work.Data.Builder().putString("error", error.message).build()
                )
            }
        )
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun enqueueNow(context: Context, userId: String) {
            val request = OneTimeWorkRequestBuilder<FinoraSyncWorker>()
                .setInputData(Data.Builder().putString(KEY_USER_ID, userId).build())
                .setConstraints(constraints())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "finora-sync-$userId", ExistingWorkPolicy.APPEND_OR_REPLACE, request
            )
        }

        fun schedulePeriodic(context: Context, userId: String) {
            val request = PeriodicWorkRequestBuilder<FinoraSyncWorker>(6, TimeUnit.HOURS)
                .setInputData(Data.Builder().putString(KEY_USER_ID, userId).build())
                .setConstraints(constraints())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "finora-periodic-sync-$userId", ExistingPeriodicWorkPolicy.UPDATE, request
            )
        }

        fun cancel(context: Context, userId: String) {
            WorkManager.getInstance(context).cancelUniqueWork("finora-sync-$userId")
            WorkManager.getInstance(context).cancelUniqueWork("finora-periodic-sync-$userId")
        }
    }
}
