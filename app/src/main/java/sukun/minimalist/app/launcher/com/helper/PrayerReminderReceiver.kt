package sukun.minimalist.app.launcher.com.helper

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import sukun.minimalist.app.launcher.com.MainActivity
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

class PrayerReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        if (intent.action == Constants.PRAYER_STOP_ACTION) {
            AzanPlaybackService.stop(appContext)
            return
        }

        val prefs = Prefs(appContext)
        val prayerKey = intent.getStringExtra(Constants.EXTRA_PRAYER_KEY).orEmpty()
        val prayerTimeMillis = intent.getLongExtra(Constants.EXTRA_PRAYER_TIME_MILLIS, 0L)
        val withinWindow = prayerKey.isNotBlank() &&
            prayerTimeMillis > 0L &&
            abs(System.currentTimeMillis() - prayerTimeMillis) <= Constants.Prayer.REMINDER_WINDOW_MILLIS

        if (prefs.showPrayerOnHome && withinWindow) {
            if (prefs.azanEnabled) {
                try {
                    AzanPlaybackService.start(appContext, prayerKey)
                } catch (_: Exception) {
                    // Fallback to high-priority prayer notification below if FGS start is blocked
                }
            }
            try {
                showPrayerMarkNotification(appContext, prayerKey)
            } catch (_: Exception) {
            }
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refreshPrayerStateFromCache(prefs)
                if (prefs.showPrayerOnHome) {
                    PrayerReminderScheduler.scheduleNextReminder(appContext, prefs)
                } else {
                    PrayerReminderScheduler.cancelReminder(appContext)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showPrayerMarkNotification(context: Context, prayerKey: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        AzanPlaybackService.ensurePrayerNotificationChannel(context)

        val markIntent = Intent(context, PrayerMarkReceiver::class.java).apply {
            action = Constants.PRAYER_MARK_ACTION
            putExtra(Constants.EXTRA_PRAYER_KEY, prayerKey)
        }
        val markPending = PendingIntent.getBroadcast(
            context,
            Constants.Prayer.MARK_REQUEST_CODE,
            markIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val launchPending = PendingIntent.getActivity(
            context,
            Constants.Prayer.NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prayerName = getPrayerName(context, prayerKey)
        val notification = NotificationCompat.Builder(context, Constants.Prayer.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(prayerName)
            .setContentText(context.getString(R.string.prayer_time_now))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(launchPending)
            .setAutoCancel(false)
            .addAction(0, context.getString(R.string.prayer_mark_done), markPending)
            .build()

        nm.notify(Constants.Prayer.MARK_NOTIFICATION_ID, notification)
    }
}
