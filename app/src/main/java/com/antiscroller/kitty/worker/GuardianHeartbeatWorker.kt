package com.antiscroller.kitty.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.guardian.GuardianAlertManager
import com.antiscroller.kitty.service.KittyAccessibilityService
import android.provider.Settings
import android.content.ComponentName
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager worker that acts as a "Dead Man's Switch".
 * Regularly pings the guardian endpoint with a heartbeat. If the child device
 * goes completely offline or is force-uninstalled, missing heartbeats alert the guardian.
 */
class GuardianHeartbeatWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val dataManager = ScrollDataManager.getInstance(applicationContext)

        if (!dataManager.isChildModeEnabled) {
            Log.d(TAG, "Child mode is not active; skipping heartbeat ping.")
            return Result.success()
        }

        // A heartbeat alone said "shield running" even with the curtain service switched off.
        val problem = shieldProblem(applicationContext)
        if (problem != null && !dataManager.isShieldOffReported) {
            if (GuardianAlertManager.dispatchBlocking(applicationContext, GuardianAlertManager.EVENT_SHIELD_OFF, problem)) {
                dataManager.isShieldOffReported = true
            }
        } else if (problem == null) {
            dataManager.isShieldOffReported = false
        }

        Log.i(TAG, "Dispatching guardian periodic heartbeat...")
        GuardianAlertManager.dispatchBlocking(applicationContext, GuardianAlertManager.EVENT_HEARTBEAT, "Periodic keepalive ping")
        return Result.success()
    }

    companion object {
        private const val TAG = "GuardianHeartbeatWorker"

        /** Why the curtain can't work right now, or null when it can. */
        fun shieldProblem(context: Context): String? {
            val service = ComponentName(context, KittyAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return when {
                enabled.split(':').none { ComponentName.unflattenFromString(it) == service } -> "the Clawse accessibility service was turned off."
                !Settings.canDrawOverlays(context) -> "the \"Display over other apps\" permission was removed."
                else -> null
            }
        }
        private const val WORK_NAME = "guardian_heartbeat_worker"

        fun scheduleHeartbeat(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<GuardianHeartbeatWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
            Log.i(TAG, "Guardian heartbeat worker scheduled (15 min interval)")
        }

        fun cancelHeartbeat(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.i(TAG, "Guardian heartbeat worker cancelled")
        }
    }
}
