package sukun.minimalist.app.launcher.com.helper

import androidx.appcompat.app.AppCompatDelegate
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs

object PremiumAccess {

    const val LOCKED_ALPHA = 0.35f
    const val ALL_PREMIUM_FREE_FOR_NOW = true

    fun hasPremiumAccess(prefs: Prefs): Boolean =
        ALL_PREMIUM_FREE_FOR_NOW || prefs.isProUser || isTrialActive(prefs)

    fun isTrialActive(prefs: Prefs): Boolean {
        if (ALL_PREMIUM_FREE_FOR_NOW) return false
        if (prefs.isProUser) return false
        val start = prefs.firstOpenTime
        if (start == 0L) return true
        return (System.currentTimeMillis() - start) in 0 until Constants.PREMIUM_TRIAL_DURATION_MS
    }

    fun trialExpired(prefs: Prefs): Boolean =
        !ALL_PREMIUM_FREE_FOR_NOW && !prefs.isProUser && !isTrialActive(prefs)

    fun trialDaysRemaining(prefs: Prefs): Int {
        if (prefs.isProUser || !isTrialActive(prefs)) return 0
        val start = prefs.firstOpenTime
        if (start == 0L) return Constants.PREMIUM_TRIAL_DAYS
        val remainingMs = Constants.PREMIUM_TRIAL_DURATION_MS - (System.currentTimeMillis() - start)
        return ((remainingMs + Constants.ONE_DAY_IN_MILLIS - 1) / Constants.ONE_DAY_IN_MILLIS)
            .toInt()
            .coerceAtLeast(0)
    }

    fun trialEndMillis(prefs: Prefs): Long {
        val start = prefs.firstOpenTime
        if (start == 0L) return 0L
        return start + Constants.PREMIUM_TRIAL_DURATION_MS
    }

    fun trialRemainingMs(prefs: Prefs, now: Long = System.currentTimeMillis()): Long {
        if (prefs.isProUser) return 0L
        val end = trialEndMillis(prefs)
        if (end == 0L) return Constants.PREMIUM_TRIAL_DURATION_MS
        return (end - now).coerceAtLeast(0L)
    }

    fun lockedAlpha(prefs: Prefs): Float = if (hasPremiumAccess(prefs)) 1f else LOCKED_ALPHA

    fun effectiveClockStyle(prefs: Prefs): String {
        val style = prefs.clockStyle
        val premiumStyle = style == Constants.ClockStyle.DAY_RING ||
            style == Constants.ClockStyle.GLASS_HOUR
        return if (premiumStyle && !hasPremiumAccess(prefs)) {
            Constants.ClockStyle.STANDARD
        } else {
            style
        }
    }

    data class ExpiredTrialCleanup(
        val changed: Boolean,
        val wallpaperDisabled: Boolean,
        val prayerDisabled: Boolean,
        val themeChanged: Boolean,
    )

    /** Persist free-tier defaults once the 30-day trial ends (clock, wallpaper, prayer, etc.). */
    fun applyExpiredTrialDefaults(prefs: Prefs): ExpiredTrialCleanup {
        if (hasPremiumAccess(prefs)) {
            return ExpiredTrialCleanup(
                changed = false,
                wallpaperDisabled = false,
                prayerDisabled = false,
                themeChanged = false,
            )
        }
        var wallpaperDisabled = false
        var prayerDisabled = false
        var themeChanged = false
        var changed = false

        if (prefs.clockStyle != Constants.ClockStyle.STANDARD) {
            prefs.clockStyle = Constants.ClockStyle.STANDARD
            changed = true
        }
        if (prefs.dailyWallpaper) {
            prefs.dailyWallpaper = false
            wallpaperDisabled = true
            changed = true
        }
        if (prefs.appTheme == Constants.THEME_MODE_AMBIENT_LIGHT) {
            prefs.appTheme = AppCompatDelegate.MODE_NIGHT_YES
            themeChanged = true
            changed = true
        }
        if (prefs.mindfulMorningHard) {
            prefs.mindfulMorningHard = false
            changed = true
        }
        if (prefs.isFocusModeActive()) {
            prefs.clearFocusMode()
            changed = true
        }
        if (prefs.showPrayerOnHome) {
            prefs.showPrayerOnHome = false
            prayerDisabled = true
            changed = true
        }
        if (prefs.azanEnabled || prefs.azanSound != Constants.AzanSound.OFF) {
            prefs.azanEnabled = false
            prefs.azanSound = Constants.AzanSound.OFF
            changed = true
        }
        if (prefs.hourlyChimeSound == Constants.ChimeSound.CUSTOM) {
            prefs.hourlyChimeSound = Constants.ChimeSound.BUNDLED
            changed = true
        }
        return ExpiredTrialCleanup(changed, wallpaperDisabled, prayerDisabled, themeChanged)
    }
}
