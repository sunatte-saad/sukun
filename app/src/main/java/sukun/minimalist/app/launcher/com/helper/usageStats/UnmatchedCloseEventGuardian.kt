package sukun.minimalist.app.launcher.com.helper.usageStats

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.util.Log

/**
 * “…a diminutive Guardian who traveled backward through time…”
 *
 * Guards [EventLogWrapper] against Faulty unmatched close events (per
 * [the documentation](https://codeberg.org/fynngodau/usageDirect/wiki/Event-log-wrapper-scenarios))
 * by seeking backwards through time and scanning for the open event.
 */
class UnmatchedCloseEventGuardian(private val usageStatsManager: UsageStatsManager) {

    private var cachedQueryStart: Long? = null
    private var cachedOpenPackages: Set<String> = emptySet()

    companion object {
        private const val SCAN_INTERVAL = 1000L * 60 * 60 * 24 // 24 hours
    }

    /**
     * @param event      Event to validate
     * @param queryStart Timestamp at which original query started
     * @return True if the event is valid, false otherwise
     */
    fun test(event: UsageEvents.Event, queryStart: Long): Boolean {
        val openPackages = getOpenPackagesAt(queryStart)
        val open = event.packageName in openPackages

        val result = if (open) "True" else "Faulty"
        Log.d("Guardian", "Scanned for package ${event.packageName} and determined event to be $result")

        // Event is valid if it was previously opened (within SCAN_INTERVAL)
        return open
    }

    private fun getOpenPackagesAt(queryStart: Long): Set<String> {
        if (cachedQueryStart == queryStart) return cachedOpenPackages

        val events = usageStatsManager.queryEvents(queryStart - SCAN_INTERVAL, queryStart)
        val openPackages = mutableSetOf<String>()
        if (events != null) {
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                when (e.eventType) {
                    UsageEvents.Event.DEVICE_STARTUP -> {
                        // Consider all apps closed after startup according to docs
                        openPackages.clear()
                    }
                    UsageEvents.Event.ACTIVITY_RESUMED, 4 -> {
                        e.packageName?.let { openPackages.add(it) }
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED, 3 -> {
                        if (e.timeStamp < queryStart) {
                            e.packageName?.let { openPackages.remove(it) }
                        }
                    }
                }
            }
        }

        cachedQueryStart = queryStart
        cachedOpenPackages = openPackages
        return openPackages
    }
}
