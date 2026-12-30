/*
 * Background price checks, which send the notifications.
 *
 * There is one alarm at a time, set for an exact clock time (e.g. 5:00, 6:00,
 * 7:00 for "every hour"); each run schedules the next one. Android's periodic
 * jobs can't do that: they drift and run whenever the system likes.
 *
 * alarm -> PriceCheckReceiver -> PriceCheckService (a job, because a receiver
 * may not run long enough for slow requests and retries)
 */
package com.tala.tala

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import androidx.core.app.AlarmManagerCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PRICE_CHECK_ID = 18
private const val EXTRA_REGULAR = "regular"

/** The scheduled check, so it can be put back after the phone restarts. */
private val nextTimeKey = longPreferencesKey("next_price_check_time")
private val nextRegularKey = booleanPreferencesKey("next_price_check_regular")

/**
 * (Re)schedules the next background check from the saved settings, or
 * cancels it if everything is off. Called at start-up, on each run and
 * whenever a setting changes.
 */
suspend fun scheduleNextPriceCheck(context: Context) {
    val settings = loadNotificationSettings(context)
    val next = nextPriceCheck(
        now = System.currentTimeMillis(),
        interval = settings.interval,
        anchor = settings.anchor,
        negativeBubbleAlert = settings.negativeBubbleAlert,
    )
    context.store.write {
        if (next == null) {
            it.remove(nextTimeKey)
            it.remove(nextRegularKey)
        } else {
            it[nextTimeKey] = next.time
            it[nextRegularKey] = next.regular
        }
    }
    setAlarm(context, next)
}

/** Sets the alarm for [check], replacing the previous one; null cancels it. */
private fun setAlarm(context: Context, check: PriceCheck?) {
    val alarms = context.getSystemService(AlarmManager::class.java)
    val intent = PendingIntent.getBroadcast(
        context,
        PRICE_CHECK_ID,
        Intent(context, PriceCheckReceiver::class.java)
            .putExtra(EXTRA_REGULAR, check?.regular ?: false),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    if (check == null) {
        alarms.cancel(intent)
        return
    }
    // Both kinds also fire when the phone is idle (Doze). Without the
    // exact-alarm permission an exact alarm isn't allowed, so fall back to an
    // inexact one (may arrive a few minutes late).
    if (AlarmManagerCompat.canScheduleExactAlarms(alarms)) {
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, check.time, intent)
    } else {
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, check.time, intent)
    }
}

/** The alarm went off: hand over to [PriceCheckService]. */
class PriceCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val extras = PersistableBundle().apply {
            putBoolean(EXTRA_REGULAR, intent.getBooleanExtra(EXTRA_REGULAR, false))
        }

        fun job() = JobInfo.Builder(
            PRICE_CHECK_ID,
            ComponentName(context, PriceCheckService::class.java),
        ).setExtras(extras)

        val expedited = Build.VERSION.SDK_INT >= 31 &&
            scheduler.schedule(job().setExpedited(true).build()) == JobScheduler.RESULT_SUCCESS
        if (!expedited) scheduler.schedule(job().setOverrideDeadline(0).build())
    }
}

/** Runs one price check, even when the app is closed. */
class PriceCheckService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            try {
                // First, so the next run is lined up whatever happens to this one.
                scheduleNextPriceCheck(applicationContext)
                runPriceCheck(applicationContext, params.extras.getBoolean(EXTRA_REGULAR))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Background price check failed", e)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

private suspend fun runPriceCheck(context: Context, regular: Boolean) {
    val settings = loadNotificationSettings(context)
    val showRegular = regular && settings.interval != NotificationInterval.OFF
    if (!showRegular && !settings.negativeBubbleAlert) return

    val prices = fetchPricesWithRetry()
    if (showRegular) showGold18Notification(context, prices)
    if (settings.negativeBubbleAlert) checkNegativeBubble(context, prices)
}

/** Right after the phone wakes up the network may need a moment. */
private suspend fun fetchPricesWithRetry(attempts: Int = 3): Prices {
    repeat(attempts - 1) {
        try {
            return fetchPrices()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Fetching prices failed (attempt ${it + 1}), retrying", e)
            delay(20_000)
        }
    }
    return fetchPrices()
}

/** Alarms are lost when the phone restarts. */
class RestoreAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val time = app.store.read(nextTimeKey)
                if (intent.action == Intent.ACTION_BOOT_COMPLETED && time != null) {
                    // If it was missed while the phone was off, it goes off right away.
                    setAlarm(app, PriceCheck(time, app.store.read(nextRegularKey) ?: false))
                } else {
                    scheduleNextPriceCheck(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
