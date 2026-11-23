package sukun.minimalist.app.launcher.com.helper

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs

object PrayerReminderScheduler {

    fun scheduleNextReminder(context: Context, prefs: Prefs = Prefs(context)) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, prefs)
        if (!prefs.showPrayerOnHome || prefs.prayerNextAt <= System.currentTimeMillis()) {
            alarmManager.cancel(pendingIntent)
            return
        }
        alarmManager.cancel(pendingIntent)
        val triggerAt = prefs.prayerNextAt
        if (canScheduleExactPrayerReminders(context)) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pendingIntent
                    )
                }
                return
            } catch (_: SecurityException) {
                // Fall back to inexact alarm below
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        } else {
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        }
    }

    fun cancelReminder(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context))
    }

    fun canScheduleExactPrayerReminders(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    private fun buildPendingIntent(
        context: Context,
        prefs: Prefs? = null,
    ): PendingIntent {
        val intent = Intent(context, PrayerReminderReceiver::class.java).apply {
            action = Constants.PRAYER_REMINDER_ACTION
            if (prefs != null) {
                putExtra(Constants.EXTRA_PRAYER_KEY, prefs.prayerNextKey)
                putExtra(Constants.EXTRA_PRAYER_TIME_MILLIS, prefs.prayerNextAt)
                putExtra(Constants.EXTRA_PRAYER_LABEL, prefs.prayerLocationLabel)
            }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(
            context,
            Constants.Prayer.REMINDER_REQUEST_CODE,
            intent,
            flags
        )
    }
}
