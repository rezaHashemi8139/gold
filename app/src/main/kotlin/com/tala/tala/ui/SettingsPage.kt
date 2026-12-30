package com.tala.tala.ui

import android.content.Context
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tala.tala.NotificationInterval
import com.tala.tala.NotificationSettings
import com.tala.tala.TAG
import com.tala.tala.loadNotificationSettings
import com.tala.tala.nextFullHour
import com.tala.tala.nextRegularNotification
import com.tala.tala.resetNegativeBubbleAlert
import com.tala.tala.saveNegativeBubbleAlertEnabled
import com.tala.tala.saveNotificationInterval
import com.tala.tala.scheduleNextPriceCheck
import com.tala.tala.toPersianDigits
import java.util.Calendar
import kotlinx.coroutines.launch

/**
 * App settings: the regular gold price notification and the negative-bubble
 * alert. [reschedule] and [now] are injectable for tests.
 */
@Composable
fun SettingsPage(
    onMenu: () -> Unit,
    onBack: () -> Unit,
    reschedule: suspend (Context) -> Unit = ::scheduleNextPriceCheck,
    now: () -> Long = System::currentTimeMillis,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val type = MaterialTheme.typography
    var settings by remember { mutableStateOf<NotificationSettings?>(null) } // null while loading

    LaunchedEffect(Unit) { settings = loadNotificationSettings(context) }

    suspend fun tryReschedule() = try {
        reschedule(context)
    } catch (e: SecurityException) {
        Log.w(TAG, "Rescheduling notifications failed", e)
    }

    fun changeInterval(current: NotificationSettings, interval: NotificationInterval) {
        if (interval == current.interval) return
        val time = now()
        settings =
            NotificationSettings(interval, nextFullHour(time), current.negativeBubbleAlert)
        scope.launch {
            saveNotificationInterval(context, interval, time)
            tryReschedule()
        }
    }

    fun changeNegativeAlert(current: NotificationSettings, enabled: Boolean) {
        settings = NotificationSettings(current.interval, current.anchor, enabled)
        scope.launch {
            saveNegativeBubbleAlertEnabled(context, enabled)
            if (enabled) resetNegativeBubbleAlert(context)
            tryReschedule()
        }
    }

    Page("تنظیمات", onMenu, onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(),
        ) {
            AppText(
                "اعلان قیمت طلا",
                Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
                style = type.titleSmall,
            )
            AppText(
                "قیمت طلای ۱۸ عیار و حباب آن، حتی وقتی برنامه بسته است.",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = type.bodySmall,
            )
            settings?.let { current ->
                Column(Modifier.selectableGroup()) {
                    for (interval in NotificationInterval.entries) {
                        RadioRow(
                            interval.label,
                            selected = interval == current.interval,
                            onClick = { changeInterval(current, interval) },
                        )
                    }
                }
            }
            val nextText = settings?.let { nextNotificationText(it, now()) }
            AppText(
                listOfNotNull(
                    nextText,
                    "اعلان‌ها سرِ وقت و از سرِ ساعت بعدی ارسال می‌شوند؛ مثلاً با " +
                        "«هر ساعت» در ساعت ۵:۰۰، ۶:۰۰، ۷:۰۰ و … .",
                ).joinToString("\n"),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = type.bodySmall,
            )
            AppDivider()
            settings?.let { current ->
                SwitchRow(
                    title = "هشدار حباب منفی",
                    subtitle = "وقتی قیمت بازار طلای ۱۸ عیار از قیمت واقعی کمتر شود، یک بار " +
                        "خبر می‌دهد. هر ۱۵ دقیقه بررسی می‌شود.",
                    checked = current.negativeBubbleAlert,
                    onChange = { changeNegativeAlert(current, it) },
                )
            }
        }
    }
}

/** e.g. "اعلان بعدی: ساعت ۱۴:۰۰", or null if the notification is off. */
private fun nextNotificationText(settings: NotificationSettings, now: Long): String? {
    val next = nextRegularNotification(now, settings.interval, settings.anchor) ?: return null
    val c = Calendar.getInstance().apply { timeInMillis = next }
    val minute = c[Calendar.MINUTE].toString().padStart(2, '0')
    return toPersianDigits("اعلان بعدی: ساعت ${c[Calendar.HOUR_OF_DAY]}:$minute")
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(40.dp)) {
            val color = if (selected) colors.primary else colors.onSurfaceVariant
            drawCircle(color, radius = 8.dp.toPx(), style = Stroke(2.dp.toPx()))
            if (selected) drawCircle(color, radius = 4.5.dp.toPx())
        }
        Spacer(Modifier.width(16.dp))
        AppText(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            AppText(title, style = MaterialTheme.typography.bodyLarge)
            AppText(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.width(20.dp))
        Switch(checked, onCheckedChange = null, Modifier.padding(end = 4.dp))
    }
}
