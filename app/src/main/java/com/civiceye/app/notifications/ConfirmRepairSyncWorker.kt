package com.civiceye.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.repository.VerificationRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * WorkManager worker that flushes offline-queued citizen Confirm / Dispute Repair answers
 * once connectivity returns (Module 11).
 */
class ConfirmRepairSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ConfirmRepairSyncEntryPoint {
        fun verificationRepository(): VerificationRepository
        fun tokenStorage(): SecureTokenStorage
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(
            applicationContext,
            ConfirmRepairSyncEntryPoint::class.java,
        )
        // Only flush when a valid user session is active.
        deps.tokenStorage().getUser() ?: return Result.success()
        deps.verificationRepository().flushPendingConfirmations()
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "civiceye_confirm_repair_sync"
    }
}
