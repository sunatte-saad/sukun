package sukun.minimalist.app.launcher.com.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import sukun.minimalist.app.launcher.com.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Detects unusual app usage drift (rapid repeated opens or long continuous sessions)
 * and gently suggests a short Focus Mode reset without nagging.
 */
class FocusDriftDetector(private val context: Context) {

    enum class Reason {
        RAPID_OPENS,
        LONG_SESSION,
        HEAVY_DAILY_TIME,
    }

    data class DriftNudge(
        val packageName: String,
        val appLabel: String,
        val reason: Reason,
        val recentHourOpens: Int,
        val opensToday: Int,
        val lastSessionMinutes: Int,
        val totalMinutesToday: Int,
    )

    private val sp: SharedPreferences =
        context.getSharedPreferences("sukun_focus_drift", Context.MODE_PRIVATE)

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private fun todayKey(): String = dateFormat.format(Date())

    fun recordLaunch(packageName: String, nowMs: Long = System.currentTimeMillis()) {
        if (packageName.isBlank() || isIgnoredUtility(packageName)) return
        ensureToday()
        val raw = sp.getString(keyFor(packageName), null)
        val obj = parseOrNew(raw)

        val opensToday = obj.optInt("opensToday", 0) + 1
        val recent = obj.optJSONArray("recentOpens") ?: JSONArray()
        val cutoff = nowMs - ONE_HOUR_MS
        val filtered = JSONArray()
        for (i in 0 until recent.length()) {
            val t = recent.optLong(i, 0L)
            if (t >= cutoff) filtered.put(t)
        }
        filtered.put(nowMs)

        obj.put("opensToday", opensToday)
        obj.put("recentOpens", filtered)
        obj.put("lastLaunchMs", nowMs)
        sp.edit().putString(keyFor(packageName), obj.toString()).apply()
    }

    /**
     * Called when the user returns to Sukun Home from [packageName].
     * Returns a [DriftNudge] only when unusual usage is detected AND anti-nag rules allow it.
     */
    fun recordReturnAndEvaluate(
        packageName: String,
        prefs: Prefs,
        nowMs: Long = System.currentTimeMillis(),
    ): DriftNudge? {
        if (packageName.isBlank() || isIgnoredUtility(packageName)) return null
        if (prefs.isFocusModeActive()) return null
        ensureToday()

        val raw = sp.getString(keyFor(packageName), null) ?: return null
        val obj = parseOrNew(raw)
        val lastLaunch = obj.optLong("lastLaunchMs", 0L)
        if (lastLaunch <= 0L) return null

        val sessionMs = (nowMs - lastLaunch).coerceIn(0L, MAX_SINGLE_SESSION_MS)
        val totalMsToday = obj.optLong("totalMsToday", 0L) + sessionMs
        val opensToday = obj.optInt("opensToday", 1)

        val recent = obj.optJSONArray("recentOpens") ?: JSONArray()
        val cutoff = nowMs - ONE_HOUR_MS
        var recentHourOpens = 0
        for (i in 0 until recent.length()) {
            if (recent.optLong(i, 0L) >= cutoff) recentHourOpens++
        }

        obj.put("lastLaunchMs", 0L)
        obj.put("totalMsToday", totalMsToday)
        sp.edit().putString(keyFor(packageName), obj.toString()).apply()

        // Anti-nag guard: max 2 nudges per day globally, and 3-hour cooldown per app
        val nudgesToday = sp.getInt("nudgesToday", 0)
        if (nudgesToday >= MAX_NUDGES_PER_DAY) return null
        val lastNudgedAt = obj.optLong("lastNudgedAt", 0L)
        if (nowMs - lastNudgedAt < APP_NUDGE_COOLDOWN_MS) return null

        val sessionMins = (sessionMs / 60_000L).toInt()
        val totalMins = (totalMsToday / 60_000L).toInt()

        val reason = when {
            sessionMins >= LONG_SESSION_THRESHOLD_MIN -> Reason.LONG_SESSION
            recentHourOpens >= RAPID_OPENS_HOUR_THRESHOLD || opensToday >= DAILY_OPENS_THRESHOLD -> Reason.RAPID_OPENS
            totalMins >= HEAVY_DAILY_THRESHOLD_MIN -> Reason.HEAVY_DAILY_TIME
            else -> null
        } ?: return null

        obj.put("lastNudgedAt", nowMs)
        sp.edit()
            .putString(keyFor(packageName), obj.toString())
            .putInt("nudgesToday", nudgesToday + 1)
            .apply()

        val label = resolveLabel(packageName, prefs)
        return DriftNudge(
            packageName = packageName,
            appLabel = label,
            reason = reason,
            recentHourOpens = recentHourOpens,
            opensToday = opensToday,
            lastSessionMinutes = sessionMins,
            totalMinutesToday = totalMins,
        )
    }

    private fun ensureToday() {
        val today = todayKey()
        if (sp.getString("dateKey", "") != today) {
            sp.edit().clear().putString("dateKey", today).apply()
        }
    }

    private fun keyFor(pkg: String) = "app_$pkg"

    private fun parseOrNew(raw: String?): JSONObject = try {
        if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
    } catch (_: Exception) {
        JSONObject()
    }

    private fun resolveLabel(pkg: String, prefs: Prefs): String {
        val renamed = prefs.getAppRenameLabel(pkg)
        if (renamed.isNotBlank()) return renamed
        return try {
            val ai = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg
        }
    }

    private fun isIgnoredUtility(pkg: String): Boolean {
        if (pkg == BuildConfig.APPLICATION_ID || pkg == "android") return true
        val p = pkg.lowercase(Locale.US)
        return p.contains("dialer") ||
            p.contains("telecom") ||
            p.contains("incallui") ||
            p.contains("deskclock") ||
            p.contains("clock") ||
            p.contains("calendar") ||
            p.contains("settings") ||
            p.contains("camera") ||
            p.contains("contacts") ||
            p.contains("calculator") ||
            p.contains("maps")
    }

    companion object {
        private const val ONE_HOUR_MS = 60L * 60_000L
        private const val MAX_SINGLE_SESSION_MS = 4L * 60L * 60_000L
        private const val APP_NUDGE_COOLDOWN_MS = 3L * 60L * 60_000L
        private const val MAX_NUDGES_PER_DAY = 2

        private const val RAPID_OPENS_HOUR_THRESHOLD = 6
        private const val DAILY_OPENS_THRESHOLD = 12
        private const val LONG_SESSION_THRESHOLD_MIN = 35
        private const val HEAVY_DAILY_THRESHOLD_MIN = 60
    }
}
