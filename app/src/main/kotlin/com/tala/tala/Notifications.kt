package com.tala.tala

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Tints the notification icon in the notification shade. */
private const val NOTIFICATION_GOLD = 0xFFD4AF37.toInt()

data class NotificationText(val title: String, val body: String)

/** Title and body for the 18k gold notification. */
fun gold18NotificationText(p: Prices) = NotificationText(
    title = "طلای ۱۸ عیار: ${formatNumber(p.gold18)} تومان",
    body = "قیمت واقعی: ${formatNumber(p.realGold18)} تومان\n${p.bubble18.text()}",
)

/** Title and body for the "bubble turned negative" alert. */
fun negativeBubbleAlertText(p: Prices) = NotificationText(
    title = "حباب طلای ۱۸ عیار منفی شد!",
    body = "قیمت بازار: ${formatNumber(p.gold18)} تومان\n" +
        "قیمت واقعی: ${formatNumber(p.realGold18)} تومان\n" +
        p.bubble18.text(),
)

/**
 * The two kinds of notification.
 *
 * Android locks a channel's importance/sound once it is created, so changing
 * them requires a new channel id.
 */
private enum class Channel(
    val id: String,
    val title: String,
    val description: String,
    val importance: Int,
    val priority: Int,
    /**
     * Same id every time, so each notification replaces the previous one
     * instead of piling up.
     */
    val notificationId: Int,
) {
    // High = plays the sound and pops up at the top of the screen.
    GOLD_PRICE(
        id = "gold_price_alerts",
        title = "قیمت طلا",
        description = "اعلان دوره‌ای قیمت طلای ۱۸ عیار و حباب آن",
        importance = NotificationManagerCompat.IMPORTANCE_HIGH,
        priority = NotificationCompat.PRIORITY_HIGH,
        notificationId = 18,
    ),
    NEGATIVE_BUBBLE(
        id = "negative_bubble_alerts",
        title = "هشدار حباب منفی",
        description = "وقتی قیمت بازار طلای ۱۸ عیار از قیمت واقعی کمتر شود",
        importance = NotificationManagerCompat.IMPORTANCE_MAX,
        priority = NotificationCompat.PRIORITY_MAX,
        notificationId = 19,
    ),
}

/**
 * Removes the channel of an earlier version, so it doesn't linger in the
 * phone's notification settings.
 */
fun deleteOldNotificationChannels(context: Context) =
    NotificationManagerCompat.from(context).deleteNotificationChannel("gold_price_hourly")

fun showGold18Notification(context: Context, p: Prices) =
    show(context, Channel.GOLD_PRICE, gold18NotificationText(p))

fun showNegativeBubbleAlert(context: Context, p: Prices) =
    show(context, Channel.NEGATIVE_BUBBLE, negativeBubbleAlertText(p))

private fun show(context: Context, channel: Channel, text: NotificationText) {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    val manager = NotificationManagerCompat.from(context)
    manager.createNotificationChannel(
        NotificationChannelCompat.Builder(channel.id, channel.importance)
            .setName(channel.title)
            .setDescription(channel.description)
            .setVibrationEnabled(true)
            .build(),
    )
    val openApp = PendingIntent.getActivity(
        context,
        channel.notificationId,
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    manager.notify(
        channel.notificationId,
        NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(NOTIFICATION_GOLD)
            .setContentTitle(text.title)
            .setContentText(text.body)
            // Lets the whole body show when the notification is expanded.
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.body))
            .setPriority(channel.priority)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build(),
    )
}
