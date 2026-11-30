package sukun.minimalist.app.launcher.com.helper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val prefs = Prefs(appContext)
                if (prefs.showPrayerOnHome) {
                    refreshPrayerState(
                        appContext,
                        prefs,
                        forceLocationRefresh = prefs.prayerSourceMode == Constants.PrayerSource.DEVICE
                    )
                    PrayerReminderScheduler.scheduleNextReminder(appContext, prefs)
                } else {
                    PrayerReminderScheduler.cancelReminder(appContext)
                }

                HourlyChimeScheduler.scheduleNext(appContext, prefs)
                if (prefs.showRemindersOnHome) {
                    ReminderScheduler.scheduleAll(appContext)
                } else {
                    ReminderScheduler.cancelAll(appContext)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            } finally {
                pendingResult.finish()
            }
        }
    }
}
