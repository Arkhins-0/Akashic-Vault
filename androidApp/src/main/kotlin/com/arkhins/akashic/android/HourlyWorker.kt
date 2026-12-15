package com.arkhins.akashic.android

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arkhins.akashic.ui.hourlyCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * The hourly check, started by Android about once an hour while there is a network, whether or
 * not Akashic is open. What it looks at is in [hourlyCheck]; this only gives it a moment to run.
 */
class HourlyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AkashicApplication ?: return Result.success()
        // On the main thread, like every other change to the app's state.
        runCatching { withContext(Dispatchers.Main) { hourlyCheck(app.state) { app.updater.newerVersion() } } }
        return Result.success()
    }

    companion object {
        private const val NAME = "akashic-hourly"

        /** Starts the hourly wake-up, or stops it. Starting it again leaves a running one as it is. */
        fun schedule(context: Context, on: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!on) { work.cancelUniqueWork(NAME); return }
            val request = PeriodicWorkRequestBuilder<HourlyWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
