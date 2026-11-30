package sukun.minimalist.app.launcher.com.helper

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import java.util.Calendar

object HourlyChimeScheduler {

    fun scheduleNext(context: Context, prefs: Prefs = Prefs(context)) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context)

        alarmManager.cancel(pendingIntent)
        if (!prefs.hourlyChimeEnabled) return

        val triggerAtMillis = nextChimeMillis(prefs)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
                return
            } catch (_: SecurityException) {
                // Fall back to inexact alarm below
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    fun canScheduleExactChime(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context))
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, HourlyChimeReceiver::class.java).apply {
            action = Constants.HourlyChime.ACTION
        }
        return PendingIntent.getBroadcast(
            context,
            Constants.HourlyChime.REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun nextChimeMillis(prefs: Prefs): Long {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        while (cal.timeInMillis <= now) {
            cal.add(Calendar.HOUR_OF_DAY, 1)
        }

        val startHour = prefs.hourlyChimeStartHour.coerceIn(0, 23)
        val endHour = prefs.hourlyChimeEndHour.coerceIn(0, 23)
        val nextHour = cal.get(Calendar.HOUR_OF_DAY)

        if (startHour <= endHour) {
            if (nextHour < startHour) {
                cal.set(Calendar.HOUR_OF_DAY, startHour)
            } else if (nextHour > endHour) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, startHour)
            }
        } else if (nextHour in (endHour + 1)..<startHour) {
            cal.set(Calendar.HOUR_OF_DAY, startHour)
        }

        return cal.timeInMillis
    }
}
