/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.control

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class RemoteControlWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val client = RemoteControlClient(applicationContext)
        if (!client.isConfigured) return Result.success()
        if (!client.isEnrolled) {
            val registration = client.registerSavedSources()
            if (!registration.ok) {
                Log.w(TAG, "TV registration failed: ${registration.message}")
                return Result.retry()
            }
            if (!client.isEnrolled) return Result.success()
        }
        val result = client.poll()
        if (!result.ok && client.isEnrolled) {
            Log.w(TAG, "Remote-control check failed: ${result.message}")
            return Result.retry()
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "OpenTVControl"
        private const val PERIODIC_NAME = "opentv-remote-control"
        private const val IMMEDIATE_NAME = "opentv-remote-control-now"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RemoteControlWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun syncNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<RemoteControlWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(IMMEDIATE_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
