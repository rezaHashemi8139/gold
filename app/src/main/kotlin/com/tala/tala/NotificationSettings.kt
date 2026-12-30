package com.tala.tala

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * How often the regular gold price notification is sent.
 *
 * Every frequency is a multiple of 15 minutes, so all of them line up with
 * the negative-bubble check grid (see NotificationSchedule.kt).
 */
enum class NotificationInterval(
    /** What's saved on the phone. Don't change these. */
    val savedName: String,
    /** null = regular notifications are off. */
    val frequency: Duration?,
    /** Shown in the settings page. */
    val label: String,
) {
    EVERY_15_MINUTES("every15Minutes", 15.minutes, "هر ۱۵ دقیقه"),
    EVERY_30_MINUTES("every30Minutes", 30.minutes, "هر ۳۰ دقیقه"),
    EVERY_45_MINUTES("every45Minutes", 45.minutes, "هر ۴۵ دقیقه"),
    HOURLY("hourly", 1.hours, "هر ساعت"),
    EVERY_2_HOURS("every2Hours", 2.hours, "هر ۲ ساعت"),
    EVERY_5_HOURS("every5Hours", 5.hours, "هر ۵ ساعت"),
    EVERY_10_HOURS("every10Hours", 10.hours, "هر ۱۰ ساعت"),
    EVERY_12_HOURS("every12Hours", 12.hours, "هر ۱۲ ساعت"),
    OFF("off", null, "خاموش");

    companion object {
        val DEFAULT = HOURLY

        fun fromSaved(name: String?) = entries.firstOrNull { it.savedName == name } ?: DEFAULT
    }
}

private val intervalKey = stringPreferencesKey("notification_interval")
private val anchorKey = longPreferencesKey("notification_anchor")
private val negativeAlertKey = booleanPreferencesKey("negative_bubble_alert_enabled")

/**
 * Used when no anchor was ever saved. Any full hour works for intervals that
 * divide an hour or a day (15m … 1h, 2h, 12h).
 */
private fun defaultAnchor() = GregorianCalendar(2024, Calendar.JANUARY, 1).timeInMillis

/** The start of the hour after [now], e.g. 13:20 -> 14:00. */
fun nextFullHour(now: Long): Long = Calendar.getInstance().apply {
    timeInMillis = now
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    add(Calendar.HOUR_OF_DAY, 1)
}.timeInMillis

class NotificationSettings(
    val interval: NotificationInterval,
    /** The moment the regular schedule is counted from (always on a full hour). */
    val anchor: Long,
    /** Whether the "bubble turned negative" alert is on. On by default. */
    val negativeBubbleAlert: Boolean,
)

suspend fun loadNotificationSettings(context: Context) = NotificationSettings(
    interval = NotificationInterval.fromSaved(context.store.read(intervalKey)),
    anchor = context.store.read(anchorKey) ?: defaultAnchor(),
    negativeBubbleAlert = context.store.read(negativeAlertKey) ?: true,
)

/**
 * Saves the interval and restarts its schedule at the next full hour, so
 * e.g. "every 5 hours" picked at 13:20 notifies at 14:00, 19:00, 00:00 …
 */
suspend fun saveNotificationInterval(
    context: Context,
    interval: NotificationInterval,
    now: Long = System.currentTimeMillis(),
) = context.store.write {
    it[intervalKey] = interval.savedName
    it[anchorKey] = nextFullHour(now)
}

suspend fun saveNegativeBubbleAlertEnabled(context: Context, enabled: Boolean) =
    context.store.write { it[negativeAlertKey] = enabled }
