package com.civiceye.app.notifications

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.civiceye.app.data.local.PendingSyncDao
import com.civiceye.app.data.local.QueueItemStatus
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.repository.SyncAttemptResult
import com.civiceye.app.data.repository.WorkerRepository
import com.civiceye.app.utils.WorkerRules
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that drains the Room-backed offline queue for Module 7:
 * - Status transitions (`START_WORK`, `COMPLETE_REPAIR`)
 * - Repair evidence photo uploads (`UPLOAD_PHOTO`)
 * - Field issue reports (`REPORT_ISSUE`)
 *
 * Uses `NetworkType.CONNECTED` and `BackoffPolicy.EXPONENTIAL` (starting at 15s) so poor-signal
 * field workers never lose photos even after closing the app or restarting the phone.
 */
class WorkerSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerSyncEntryPoint {
        fun pendingSyncDao(): PendingSyncDao
        fun workerRepository(): WorkerRepository
        fun tokenStorage(): SecureTokenStorage
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, WorkerSyncEntryPoint::class.java)
        val currentUser = deps.tokenStorage().getUser() ?: return Result.success()
        val pendingDao = deps.pendingSyncDao()
        val repo = deps.workerRepository()

        val items = pendingDao.getPendingForWorker(currentUser.id)
        if (items.isEmpty()) return Result.success()

        var shouldRetry = false
        for (item in items) {
            if (!WorkerRules.shouldRetryUpload(item.attemptCount, isPermanentError = false, item.maxAttempts)) {
                pendingDao.updateProgress(
                    queueId = item.queueId,
                    status = QueueItemStatus.FAILED,
                    attempts = item.attemptCount,
                    lastError = item.lastError ?: "Exceeded maximum sync retries.",
                )
                continue
            }

            pendingDao.updateProgress(
                queueId = item.queueId,
                status = QueueItemStatus.IN_FLIGHT,
                attempts = item.attemptCount + 1,
                lastError = null,
            )

            when (repo.processQueuedAction(item)) {
                SyncAttemptResult.SUCCEEDED -> {
                    pendingDao.deleteById(item.queueId)
                }
                SyncAttemptResult.PERMANENT_FAILURE -> {
                    pendingDao.updateProgress(
                        queueId = item.queueId,
                        status = QueueItemStatus.FAILED,
                        attempts = item.attemptCount + 1,
                        lastError = "Server rejected this update (task may have changed).",
                    )
                }
                SyncAttemptResult.RETRY_LATER -> {
                    val nextAttempt = item.attemptCount + 1
                    val canRetryAgain = WorkerRules.shouldRetryUpload(nextAttempt, false, item.maxAttempts)
                    pendingDao.updateProgress(
                        queueId = item.queueId,
                        status = if (canRetryAgain) QueueItemStatus.PENDING else QueueItemStatus.FAILED,
                        attempts = nextAttempt,
                        lastError = "Waiting for reliable network connection.",
                    )
                    if (canRetryAgain) shouldRetry = true
                }
            }
        }

        return if (shouldRetry) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "civiceye_worker_upload_queue"

        /** Enqueues a single unique sync job requiring internet with exponential backoff. */
        fun enqueueSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<WorkerSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkerRules.BASE_BACKOFF_SECONDS,
                    TimeUnit.SECONDS,
                )
                .build()

            try {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request,
                )
            } catch (_: IllegalStateException) {
                // WorkManager auto-initializer may not run in local Robolectric unit tests.
            }
        }
    }
}
