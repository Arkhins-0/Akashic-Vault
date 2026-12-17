package com.arkhins.akashic.android

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arkhins.akashic.ui.birthdayCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Birthday reminders while Akashic is closed: Android wakes this about once an hour, no network needed, and
 * [birthdayCheck] gives the day's reminders once, at the time set in Contacts settings.
 */
class BirthdayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AkashicApplication ?: return Result.success()
        runCatching { withContext(Dispatchers.Main) { birthdayCheck(app.state) } }
        return Result.success()
    }

    companion object {
        private const val NAME = "akashic-birthdays"

        /** Starts the wake-up, or stops it. Starting it again leaves a running one as it is. */
        fun schedule(context: Context, on: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!on) { work.cancelUniqueWork(NAME); return }
            work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<BirthdayWorker>(1, TimeUnit.HOURS).build())
        }
    }
}
