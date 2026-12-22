package com.example.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.AppContainer
import com.example.data.repository.OperationsSyncRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class KarobarSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = AppContainer.shared(applicationContext)
        val uid = container.auth.currentUser?.uid ?: return Result.success()
        val opsRepo = container.operationsRepository as? OperationsSyncRepository
            ?: return Result.success()

        val businessId = inputData.getString(KEY_BUSINESS_ID)?.takeIf { it.isNotBlank() }
            ?: container.preferencesRepository.preferencesFlow.first().activeBusinessId

        val userOpsOutcome = opsRepo.flushUserLevelOutbox(uid)
        if (businessId.isBlank()) {
            return if (userOpsOutcome.isSuccess) Result.success() else Result.retry()
        }

        val outcome = opsRepo.syncPendingAndPullFromCloud(uid, businessId)
        return if (outcome.isSuccess && userOpsOutcome.isSuccess) {
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        const val KEY_BUSINESS_ID = "business_id"
        private const val PERIODIC_WORK_NAME = "karobar_periodic_sync"
        private const val IMMEDIATE_WORK_PREFIX = "karobar_immediate_sync_"

        private val networkConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun schedulePeriodicSync(context: Context, intervalMinutes: Int = 15) {
            runCatching {
                val safeInterval = intervalMinutes.coerceAtLeast(15).toLong()
                val request = PeriodicWorkRequestBuilder<KarobarSyncWorker>(safeInterval, TimeUnit.MINUTES)
                    .setConstraints(networkConstraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            }
        }

        fun enqueueImmediateSync(context: Context, businessId: String = "") {
            runCatching {
                val data = androidx.work.workDataOf(KEY_BUSINESS_ID to businessId)
                val request = OneTimeWorkRequestBuilder<KarobarSyncWorker>()
                    .setConstraints(networkConstraints)
                    .setInputData(data)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    "$IMMEDIATE_WORK_PREFIX${businessId.ifBlank { "global" }}",
                    ExistingWorkPolicy.KEEP,
                    request
                )
            }
        }
    }
}
