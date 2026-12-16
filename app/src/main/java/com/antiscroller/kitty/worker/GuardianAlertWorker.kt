package com.antiscroller.kitty.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.antiscroller.kitty.guardian.GuardianAlertManager
import java.util.concurrent.TimeUnit

/**
 * Delivers one guardian alert, retrying with backoff until the phone is back online. A tamper
 * attempt made in airplane mode used to be lost; WorkManager persists it across reboots instead.
 */
class GuardianAlertWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val event = inputData.getString(KEY_EVENT) ?: return Result.failure()
        val details = inputData.getString(KEY_DETAILS).orEmpty()
        // Give up after ~a day: a stale alert helps nobody, and the missed check-in alarm covers longer gaps.
        if (runAttemptCount > 15) return Result.failure()
        return if (GuardianAlertManager.dispatchBlocking(applicationContext, event, details)) Result.success() else Result.retry()
    }

    companion object {
        private const val KEY_EVENT = "event"
        private const val KEY_DETAILS = "details"

        fun enqueue(context: Context, event: String, details: String) {
            val request = OneTimeWorkRequestBuilder<GuardianAlertWorker>()
                .setInputData(workDataOf(KEY_EVENT to event, KEY_DETAILS to details))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
