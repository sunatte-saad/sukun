package sukun.minimalist.app.launcher.com.data

import android.content.Context
import android.content.SharedPreferences
import android.view.Gravity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import sukun.minimalist.app.launcher.com.helper.AmbientThemeController
import sukun.minimalist.app.launcher.com.helper.PremiumAccess
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

class Prefs(context: Context) {
    private val PREFS_FILENAME = "sukun.minimalist.app.launcher.com"

    private val FIRST_OPEN = "FIRST_OPEN"
    private val FIRST_OPEN_TIME = "FIRST_OPEN_TIME"
    private val FIRST_SETTINGS_OPEN = "FIRST_SETTINGS_OPEN"
    private val FIRST_HIDE = "FIRST_HIDE"
    private val USER_STATE = "USER_STATE"
    private val LOCK_MODE = "LOCK_MODE"
    private val HOME_APPS_NUM = "HOME_APPS_NUM"
    private val AUTO_SHOW_KEYBOARD = "AUTO_SHOW_KEYBOARD"
    private val KEYBOARD_MESSAGE = "KEYBOARD_MESSAGE"
    private val DAILY_WALLPAPER = "DAILY_WALLPAPER"
    private val DAILY_WALLPAPER_URL = "DAILY_WALLPAPER_URL"
    private val LAST_WALLPAPER_UPDATE_TIME = "LAST_WALLPAPER_UPDATE_TIME"
    private val WALLPAPER_PENDING_SYNC = "WALLPAPER_PENDING_SYNC"
    private val HOME_ALIGNMENT = "HOME_ALIGNMENT"
    private val HOME_BOTTOM_ALIGNMENT = "HOME_BOTTOM_ALIGNMENT"
    private val SHOW_HOME_APP_ICONS = "SHOW_HOME_APP_ICONS"
    private val MONOCHROME_ICONS = "MONOCHROME_ICONS"
    private val APP_LABEL_ALIGNMENT = "APP_LABEL_ALIGNMENT"
    private val STATUS_BAR = "STATUS_BAR"
    private val DATE_TIME_VISIBILITY = "DATE_TIME_VISIBILITY"
    private val CLOCK_STYLE = "CLOCK_STYLE"
    private val DAY_START_HOUR = "DAY_START_HOUR"
    private val DAY_END_HOUR = "DAY_END_HOUR"
    private val SWIPE_LEFT_ENABLED = "SWIPE_LEFT_ENABLED"
    private val SWIPE_RIGHT_ENABLED = "SWIPE_RIGHT_ENABLED"
    private val HIDDEN_APPS = "HIDDEN_APPS"
    private val HIDDEN_APPS_UPDATED = "HIDDEN_APPS_UPDATED"
    private val SHOW_HINT_COUNTER = "SHOW_HINT_COUNTER"
    private val APP_THEME = "APP_THEME"
    private val AMBIENT_THEME_DARK = "AMBIENT_THEME_DARK"
    private val APP_LANGUAGE = "APP_LANGUAGE"
    private val PRO_USER = "PRO_USER"
    private val PRO_PURCHASE_TOKEN = "PRO_PURCHASE_TOKEN"
    private val ABOUT_CLICKED = "ABOUT_CLICKED"
    private val RATE_CLICKED = "RATE_CLICKED"
    private val WALLPAPER_MSG_SHOWN = "WALLPAPER_MSG_SHOWN"
    private val SHARE_SHOWN_TIME = "SHARE_SHOWN_TIME"
    private val SWIPE_DOWN_ACTION = "SWIPE_DOWN_ACTION"
    private val TEXT_SIZE_SCALE = "TEXT_SIZE_SCALE"
    private val HIDE_SET_DEFAULT_LAUNCHER = "HIDE_SET_DEFAULT_LAUNCHER"
    private val APP_DRAWER_FAST_SCROLLER = "APP_DRAWER_FAST_SCROLLER"
    private val SCREEN_TIME_LAST_UPDATED = "SCREEN_TIME_LAST_UPDATED"
    private val SHOW_SCREEN_TIME_ON_HOME = "SHOW_SCREEN_TIME_ON_HOME"
    private val USAGE_ACCESS_PROMPT_SHOWN = "USAGE_ACCESS_PROMPT_SHOWN"
    private val DEFERRED_LOCATION_PROMPT_PENDING = "DEFERRED_LOCATION_PROMPT_PENDING"
    private val LAUNCHER_RESTART_TIMESTAMP = "LAUNCHER_RECREATE_TIMESTAMP"
    private val SHOWN_ON_DAY_OF_YEAR = "SHOWN_ON_DAY_OF_YEAR"
    private val HOME_BUTTON_SHOW_RECENTS = "HOME_BUTTON_SHOW_RECENTS"
    private val FOCUS_MODE_ENDS_AT = "FOCUS_MODE_ENDS_AT"
    private val FOCUS_MODE_LAST_DURATION = "FOCUS_MODE_LAST_DURATION"
    private val FOCUS_MODE_LOCK_NOTIFICATIONS = "FOCUS_MODE_LOCK_NOTIFICATIONS"
    private val FOCUS_MODE_HIDE_STATUS_BAR = "FOCUS_MODE_HIDE_STATUS_BAR"
    private val SHOW_FOCUS_ON_HOME = "SHOW_FOCUS_ON_HOME"
    private val FOCUS_INTRO_SHOWN = "FOCUS_INTRO_SHOWN"
    private val DOUBLE_TAP_ACTION = "DOUBLE_TAP_ACTION"
    private val SHOW_WEATHER_ON_HOME = "SHOW_WEATHER_ON_HOME"
    private val WEATHER_UNITS = "WEATHER_UNITS"
    private val WEATHER_SOURCE_MODE = "WEATHER_SOURCE_MODE"
    private val WEATHER_LOCATION_QUERY = "WEATHER_LOCATION_QUERY"
    private val WEATHER_LOCATION_LABEL = "WEATHER_LOCATION_LABEL"
    private val WEATHER_LATITUDE = "WEATHER_LATITUDE"
    private val WEATHER_LONGITUDE = "WEATHER_LONGITUDE"
    private val WEATHER_TEMPERATURE_TEXT = "WEATHER_TEMPERATURE_TEXT"
    private val WEATHER_CONDITION_TEXT = "WEATHER_CONDITION_TEXT"
    private val WEATHER_PRECIPITATION_TEXT = "WEATHER_PRECIPITATION_TEXT"
    private val WEATHER_LAST_UPDATED = "WEATHER_LAST_UPDATED"
    private val SHOW_PRAYER_ON_HOME = "SHOW_PRAYER_ON_HOME"
    private val SHOW_DAILY_NOTES_ON_HOME = "SHOW_DAILY_NOTES_ON_HOME"
    private val SHOW_REMINDERS_ON_HOME = "SHOW_REMINDERS_ON_HOME"
    private val DAILY_NOTES_LIST = "DAILY_NOTES_LIST"
    private val SHOW_TODO_ON_HOME = "SHOW_TODO_ON_HOME"
    private val TODO_ITEMS_JSON = "TODO_ITEMS_JSON"
    private val PRAYER_SOURCE_MODE = "PRAYER_SOURCE_MODE"
    private val PRAYER_LOCATION_QUERY = "PRAYER_LOCATION_QUERY"
    private val PRAYER_LOCATION_LABEL = "PRAYER_LOCATION_LABEL"
    private val PRAYER_LATITUDE = "PRAYER_LATITUDE"
    private val PRAYER_LONGITUDE = "PRAYER_LONGITUDE"
    private val PRAYER_NEXT_KEY = "PRAYER_NEXT_KEY"
    private val PRAYER_NEXT_AT = "PRAYER_NEXT_AT"
    private val PRAYER_DISPLAY_TIME = "PRAYER_DISPLAY_TIME"
    private val PRAYER_LAST_UPDATED = "PRAYER_LAST_UPDATED"
    private val AZAN_ENABLED = "AZAN_ENABLED"
    private val AZAN_SOUND = "AZAN_SOUND"
    private val AZAN_CUSTOM_URI = "AZAN_CUSTOM_URI"
    private val HOURLY_CHIME_ENABLED = "HOURLY_CHIME_ENABLED"
    private val HOURLY_CHIME_START_HOUR = "HOURLY_CHIME_START_HOUR"
    private val HOURLY_CHIME_END_HOUR = "HOURLY_CHIME_END_HOUR"
    private val HOURLY_CHIME_STYLE = "HOURLY_CHIME_STYLE"
    private val HOURLY_CHIME_SOUND = "HOURLY_CHIME_SOUND"
    private val HOURLY_CHIME_CUSTOM_URI = "HOURLY_CHIME_CUSTOM_URI"
    private val SETTINGS_SECTION_ORDER = "SETTINGS_SECTION_ORDER"
    private val SETTINGS_SECTION_WIDE = "SETTINGS_SECTION_WIDE"
    private val SETTINGS_SECTION_EXPANDED = "SETTINGS_SECTION_EXPANDED"
    private val RECENT_APPS = "RECENT_APPS"
    private val REMINDERS_JSON = "REMINDERS_JSON"
    private val PRAYER_LOGS = "PRAYER_LOGS"
    private val COOLDOWN_CONFIGS = "COOLDOWN_CONFIGS"
    private val COOLDOWN_DAILY_USAGE_PREFIX = "COOLDOWN_USAGE_"
    private val COOLDOWN_LAST_PKG = "COOLDOWN_LAST_PKG"
    private val MINDFUL_MORNING_ENABLED = "MINDFUL_MORNING_ENABLED"
    private val MINDFUL_MORNING_DURATION = "MINDFUL_MORNING_DURATION"
    private val MINDFUL_MORNING_WAKE_HOUR = "MINDFUL_MORNING_WAKE_HOUR"
    private val MINDFUL_MORNING_WAKE_MINUTE = "MINDFUL_MORNING_WAKE_MINUTE"
    private val MINDFUL_MORNING_HARD = "MINDFUL_MORNING_HARD"
    private val REMINDER_TIME_24H = "REMINDER_TIME_24H"
    private val PRAYER_ROLLUP_JSON = "PRAYER_ROLLUP_JSON"
    private val SCREEN_TIME_ROLLUP_JSON = "SCREEN_TIME_ROLLUP_JSON"
    private val PRAYER_ROLLUP_MIGRATED = "PRAYER_ROLLUP_MIGRATED"
    private val ACCOUNT_TRIAL_START = "ACCOUNT_TRIAL_START"
    private val SYNC_PAYLOAD_UPDATED_AT = "SYNC_PAYLOAD_UPDATED_AT"
    private val SYNC_LAST_UPLOAD_AT = "SYNC_LAST_UPLOAD_AT"
    private val SYNC_DECLINED_REMOTE_UPDATED_AT = "SYNC_DECLINED_REMOTE_UPDATED_AT"
    private val SYNC_RESTORE_PROMPT_LAST_AT = "SYNC_RESTORE_PROMPT_LAST_AT"

    private val APP_NAME_1 = "APP_NAME_1"
    private val APP_NAME_2 = "APP_NAME_2"
    private val APP_NAME_3 = "APP_NAME_3"
    private val APP_NAME_4 = "APP_NAME_4"
    private val APP_NAME_5 = "APP_NAME_5"
    private val APP_NAME_6 = "APP_NAME_6"
    private val APP_NAME_7 = "APP_NAME_7"
    private val APP_NAME_8 = "APP_NAME_8"
    private val APP_PACKAGE_1 = "APP_PACKAGE_1"
    private val APP_PACKAGE_2 = "APP_PACKAGE_2"
    private val APP_PACKAGE_3 = "APP_PACKAGE_3"
    private val APP_PACKAGE_4 = "APP_PACKAGE_4"
    private val APP_PACKAGE_5 = "APP_PACKAGE_5"
    private val APP_PACKAGE_6 = "APP_PACKAGE_6"
    private val APP_PACKAGE_7 = "APP_PACKAGE_7"
    private val APP_PACKAGE_8 = "APP_PACKAGE_8"
    private val APP_ACTIVITY_CLASS_NAME_1 = "APP_ACTIVITY_CLASS_NAME_1"
    private val APP_ACTIVITY_CLASS_NAME_2 = "APP_ACTIVITY_CLASS_NAME_2"
    private val APP_ACTIVITY_CLASS_NAME_3 = "APP_ACTIVITY_CLASS_NAME_3"
    private val APP_ACTIVITY_CLASS_NAME_4 = "APP_ACTIVITY_CLASS_NAME_4"
    private val APP_ACTIVITY_CLASS_NAME_5 = "APP_ACTIVITY_CLASS_NAME_5"
    private val APP_ACTIVITY_CLASS_NAME_6 = "APP_ACTIVITY_CLASS_NAME_6"
    private val APP_ACTIVITY_CLASS_NAME_7 = "APP_ACTIVITY_CLASS_NAME_7"
    private val APP_ACTIVITY_CLASS_NAME_8 = "APP_ACTIVITY_CLASS_NAME_8"
    private val APP_USER_1 = "APP_USER_1"
    private val APP_USER_2 = "APP_USER_2"
    private val APP_USER_3 = "APP_USER_3"
    private val APP_USER_4 = "APP_USER_4"
    private val APP_USER_5 = "APP_USER_5"
    private val APP_USER_6 = "APP_USER_6"
    private val APP_USER_7 = "APP_USER_7"
    private val APP_USER_8 = "APP_USER_8"

    private val APP_NAME_SWIPE_LEFT = "APP_NAME_SWIPE_LEFT"
    private val APP_NAME_SWIPE_RIGHT = "APP_NAME_SWIPE_RIGHT"
    private val APP_PACKAGE_SWIPE_LEFT = "APP_PACKAGE_SWIPE_LEFT"
    private val APP_PACKAGE_SWIPE_RIGHT = "APP_PACKAGE_SWIPE_RIGHT"
    private val APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT = "APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT"
    private val APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT = "APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT"
    private val APP_USER_SWIPE_LEFT = "APP_USER_SWIPE_LEFT"
    private val APP_USER_SWIPE_RIGHT = "APP_USER_SWIPE_RIGHT"
    private val CLOCK_APP_PACKAGE = "CLOCK_APP_PACKAGE"
    private val CLOCK_APP_USER = "CLOCK_APP_USER"
    private val CLOCK_APP_CLASS_NAME = "CLOCK_APP_CLASS_NAME"
    private val CALENDAR_APP_PACKAGE = "CALENDAR_APP_PACKAGE"
    private val CALENDAR_APP_USER = "CALENDAR_APP_USER"
    private val CALENDAR_APP_CLASS_NAME = "CALENDAR_APP_CLASS_NAME"
    private val SCREEN_TIME_APP_PACKAGE = "SCREEN_TIME_APP_PACKAGE"
    private val SCREEN_TIME_APP_USER = "SCREEN_TIME_APP_USER"
    private val SCREEN_TIME_APP_CLASS_NAME = "SCREEN_TIME_APP_CLASS_NAME"

    private val IS_SHORTCUT_1 = "IS_SHORTCUT_1"
    private val SHORTCUT_ID_1 = "SHORTCUT_ID_1"
    private val IS_SHORTCUT_2 = "IS_SHORTCUT_2"
    private val SHORTCUT_ID_2 = "SHORTCUT_ID_2"
    private val IS_SHORTCUT_3 = "IS_SHORTCUT_3"
    private val SHORTCUT_ID_3 = "SHORTCUT_ID_3"
    private val IS_SHORTCUT_4 = "IS_SHORTCUT_4"
    private val SHORTCUT_ID_4 = "SHORTCUT_ID_4"
    private val IS_SHORTCUT_5 = "IS_SHORTCUT_5"
    private val SHORTCUT_ID_5 = "SHORTCUT_ID_5"
    private val IS_SHORTCUT_6 = "IS_SHORTCUT_6"
    private val SHORTCUT_ID_6 = "SHORTCUT_ID_6"
    private val IS_SHORTCUT_7 = "IS_SHORTCUT_7"
    private val SHORTCUT_ID_7 = "SHORTCUT_ID_7"
    private val IS_SHORTCUT_8 = "IS_SHORTCUT_8"
    private val SHORTCUT_ID_8 = "SHORTCUT_ID_8"

    private val SHORTCUT_ID_SWIPE_LEFT = "SHORTCUT_ID_SWIPE_LEFT"
    private val IS_SHORTCUT_SWIPE_LEFT = "IS_SHORTCUT_SWIPE_LEFT"
    private val SHORTCUT_ID_SWIPE_RIGHT = "SHORTCUT_ID_SWIPE_RIGHT"
    private val IS_SHORTCUT_SWIPE_RIGHT = "IS_SHORTCUT_SWIPE_RIGHT"

    private val SIGN_IN_PROMPT_SHOWN = "SIGN_IN_PROMPT_SHOWN"
    private val PREMIUM_NUDGE_SHOWN = "PREMIUM_NUDGE_SHOWN"
    private val FEATURE_NUDGE_SHOWN_IDS = "FEATURE_NUDGE_SHOWN_IDS"
    private val FEATURE_NUDGE_LAST_SHOWN = "FEATURE_NUDGE_LAST_SHOWN"
    private val FOREGROUND_ACTIVE_MILLIS = "FOREGROUND_ACTIVE_MILLIS"
    private val TRIAL_REMINDER_15D = "TRIAL_REMINDER_15D"
    private val TRIAL_REMINDER_7D = "TRIAL_REMINDER_7D"
    private val TRIAL_REMINDER_3D = "TRIAL_REMINDER_3D"
    private val TRIAL_REMINDER_2D = "TRIAL_REMINDER_2D"
    private val TRIAL_REMINDER_LAST_MORNING = "TRIAL_REMINDER_LAST_MORNING"
    private val TRIAL_REMINDER_LAST_EVENING = "TRIAL_REMINDER_LAST_EVENING"
    private val TRIAL_REMINDER_LAST_END = "TRIAL_REMINDER_LAST_END"
    private val FREE_TIER_DEFAULTS_APPLIED = "FREE_TIER_DEFAULTS_APPLIED"
    private val PRIVACY_AND_SETUP_COMPLETE = "PRIVACY_AND_SETUP_COMPLETE"
    private val FIRST_RUN_INTRO_COMPLETE = "FIRST_RUN_INTRO_COMPLETE"
    private val PENDING_PRAYER_MARKED_POPUP = "PENDING_PRAYER_MARKED_POPUP"
    private val ONBOARDING_COMPLETE = "ONBOARDING_COMPLETE"
    private val ONBOARDING_TOUR_ACTIVE = "ONBOARDING_TOUR_ACTIVE"
    private val ONBOARDING_TOUR_STEP = "ONBOARDING_TOUR_STEP"
    private val ACCOUNT_ID = "ACCOUNT_ID"
    private val ACCOUNT_NAME = "ACCOUNT_NAME"
    private val ACCOUNT_EMAIL = "ACCOUNT_EMAIL"
    private val ACCOUNT_PHOTO_URL = "ACCOUNT_PHOTO_URL"

    /** applicationContext is still null while Application.attachBaseContext runs. */
    private val appContext: Context = context.applicationContext ?: context

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_FILENAME, 0)

    /**
     * JSON backups cannot preserve whether a small integral value was an Int or Long.
     * Accept and self-heal legacy/restored numeric values instead of letting getLong throw.
     */
    private fun getLongCompat(key: String, defaultValue: Long): Long {
        try {
            return prefs.getLong(key, defaultValue)
        } catch (_: ClassCastException) {
            val stored = prefs.all[key] ?: return defaultValue
            val value = when (stored) {
                is Number -> stored.toLong()
                is String -> stored.toLongOrNull() ?: return defaultValue
                else -> return defaultValue
            }
            prefs.edit { putLong(key, value) }
            return value
        }
    }

    var firstOpen: Boolean
        get() = prefs.getBoolean(FIRST_OPEN, true)
        set(value) = prefs.edit { putBoolean(FIRST_OPEN, value) }

    var firstOpenTime: Long
        get() = getLongCompat(FIRST_OPEN_TIME, 0L)
        set(value) = prefs.edit { putLong(FIRST_OPEN_TIME, value) }

    var firstSettingsOpen: Boolean
        get() = prefs.getBoolean(FIRST_SETTINGS_OPEN, true)
        set(value) = prefs.edit { putBoolean(FIRST_SETTINGS_OPEN, value) }

    // Whether the onboarding "Sign in with Google" prompt has been shown/dismissed
    var signInPromptShown: Boolean
        get() = prefs.getBoolean(SIGN_IN_PROMPT_SHOWN, false)
        set(value) = prefs.edit { putBoolean(SIGN_IN_PROMPT_SHOWN, value) }

    var premiumNudgeShown: Boolean
        get() = prefs.getBoolean(PREMIUM_NUDGE_SHOWN, false)
        set(value) = prefs.edit { putBoolean(PREMIUM_NUDGE_SHOWN, value) }

    var featureNudgeShownIds: Set<String>
        get() = prefs.getStringSet(FEATURE_NUDGE_SHOWN_IDS, emptySet()) ?: emptySet()
        set(value) = prefs.edit { putStringSet(FEATURE_NUDGE_SHOWN_IDS, value.toSet()) }

    var featureNudgeLastShown: Long
        get() = getLongCompat(FEATURE_NUDGE_LAST_SHOWN, 0L)
        set(value) = prefs.edit { putLong(FEATURE_NUDGE_LAST_SHOWN, value) }

    /** Time Sukun has been in the foreground, in milliseconds. */
    var foregroundActiveMillis: Long
        get() = getLongCompat(FOREGROUND_ACTIVE_MILLIS, 0L)
        set(value) = prefs.edit { putLong(FOREGROUND_ACTIVE_MILLIS, value) }

    var trialReminder15dShown: Boolean
        get() = prefs.getBoolean(TRIAL_REMINDER_15D, false)
        set(value) = prefs.edit { putBoolean(TRIAL_REMINDER_15D, value) }

    var trialReminder7dShown: Boolean
        get() = prefs.getBoolean(TRIAL_REMINDER_7D, false)
        set(value) = prefs.edit { putBoolean(TRIAL_REMINDER_7D, value) }

    var trialReminder3dShown: Boolean
        get() = prefs.getBoolean(TRIAL_REMINDER_3D, false)
        set(value) = prefs.edit { putBoolean(TRIAL_REMINDER_3D, value) }

    var trialReminder2dShown: Boolean
        get() = prefs.getBoolean(TRIAL_REMINDER_2D, false)
        set(value) = prefs.edit { putBoolean(TRIAL_REMINDER_2D, value) }

    var trialReminderLastMorningShown: Boolean
        get() = prefs.getBoolean(TRIAL_REMINDER_LAST_MORNING, false)
        set(value) = prefs.edit { putBoolean(TRIAL_REMINDER_LAST_MORNING, value) }

    var trialReminderLastEveningShown: Boolean
        get() = prefs.getBoolean(TRIAL_REMINDER_LAST_EVENING, false)
        set(value) = prefs.edit { putBoolean(TRIAL_REMINDER_LAST_EVENING, value) }

    var trialReminderLastEndShown: Boolean
        get() = prefs.getBoolean(TRIAL_REMINDER_LAST_END, false)
        set(value) = prefs.edit { putBoolean(TRIAL_REMINDER_LAST_END, value) }

    var freeTierDefaultsApplied: Boolean
        get() = prefs.getBoolean(FREE_TIER_DEFAULTS_APPLIED, false)
        set(value) = prefs.edit { putBoolean(FREE_TIER_DEFAULTS_APPLIED, value) }

    var privacyAndSetupComplete: Boolean
        get() = prefs.getBoolean(PRIVACY_AND_SETUP_COMPLETE, false) || signInPromptShown
        set(value) = prefs.edit { putBoolean(PRIVACY_AND_SETUP_COMPLETE, value) }

    var firstRunIntroComplete: Boolean
        get() = prefs.getBoolean(FIRST_RUN_INTRO_COMPLETE, false)
        set(value) = prefs.edit { putBoolean(FIRST_RUN_INTRO_COMPLETE, value) }

    var pendingPrayerMarkedPopup: Boolean
        get() = prefs.getBoolean(PENDING_PRAYER_MARKED_POPUP, false)
        set(value) = prefs.edit { putBoolean(PENDING_PRAYER_MARKED_POPUP, value) }

    var onboardingComplete: Boolean
        get() = prefs.getBoolean(ONBOARDING_COMPLETE, false)
        set(value) = prefs.edit { putBoolean(ONBOARDING_COMPLETE, value) }

    var onboardingTourActive: Boolean
        get() = prefs.getBoolean(ONBOARDING_TOUR_ACTIVE, false)
        set(value) = prefs.edit { putBoolean(ONBOARDING_TOUR_ACTIVE, value) }

    var onboardingTourStep: Int
        get() = prefs.getInt(ONBOARDING_TOUR_STEP, 0)
        set(value) = prefs.edit { putInt(ONBOARDING_TOUR_STEP, value) }

    // Signed-in Google account details (local only — no backend)
    var accountId: String
        get() = prefs.getString(ACCOUNT_ID, "").orEmpty()
        set(value) = prefs.edit { putString(ACCOUNT_ID, value) }

    var accountName: String
        get() = prefs.getString(ACCOUNT_NAME, "").orEmpty()
        set(value) = prefs.edit { putString(ACCOUNT_NAME, value) }

    var accountEmail: String
        get() = prefs.getString(ACCOUNT_EMAIL, "").orEmpty()
        set(value) = prefs.edit { putString(ACCOUNT_EMAIL, value) }

    var accountPhotoUrl: String
        get() = prefs.getString(ACCOUNT_PHOTO_URL, "").orEmpty()
        set(value) = prefs.edit { putString(ACCOUNT_PHOTO_URL, value) }

    val isSignedIn: Boolean
        get() = accountEmail.isNotBlank()

    fun saveAccount(id: String, name: String, email: String, photoUrl: String) {
        prefs.edit {
            putString(ACCOUNT_ID, id)
            putString(ACCOUNT_NAME, name)
            putString(ACCOUNT_EMAIL, email)
            putString(ACCOUNT_PHOTO_URL, photoUrl)
        }
    }

    fun clearAccount() {
        prefs.edit {
            remove(ACCOUNT_ID)
            remove(ACCOUNT_NAME)
            remove(ACCOUNT_EMAIL)
            remove(ACCOUNT_PHOTO_URL)
        }
    }

    var firstHide: Boolean
        get() = prefs.getBoolean(FIRST_HIDE, true)
        set(value) = prefs.edit { putBoolean(FIRST_HIDE, value) }

    var userState: String
        get() = prefs.getString(USER_STATE, Constants.UserState.START).toString()
        set(value) = prefs.edit { putString(USER_STATE, value) }

    var lockModeOn: Boolean
        get() = prefs.getBoolean(LOCK_MODE, false)
        set(value) = prefs.edit { putBoolean(LOCK_MODE, value) }

    var autoShowKeyboard: Boolean
        get() = prefs.getBoolean(AUTO_SHOW_KEYBOARD, true)
        set(value) = prefs.edit { putBoolean(AUTO_SHOW_KEYBOARD, value) }

    var keyboardMessageShown: Boolean
        get() = prefs.getBoolean(KEYBOARD_MESSAGE, false)
        set(value) = prefs.edit { putBoolean(KEYBOARD_MESSAGE, value) }

    var dailyWallpaper: Boolean
        get() = prefs.getBoolean(DAILY_WALLPAPER, true)
        set(value) = prefs.edit { putBoolean(DAILY_WALLPAPER, value) }

    var dailyWallpaperUrl: String
        get() = prefs.getString(DAILY_WALLPAPER_URL, "").toString()
        set(value) = prefs.edit { putString(DAILY_WALLPAPER_URL, value) }

    var lastWallpaperUpdateTime: Long
        get() = getLongCompat(LAST_WALLPAPER_UPDATE_TIME, 0L)
        set(value) = prefs.edit { putLong(LAST_WALLPAPER_UPDATE_TIME, value) }

    var lastWallpaperUpdateDate: String
        get() = prefs.getString("LAST_WALLPAPER_UPDATE_DATE", "") ?: ""
        set(value) = prefs.edit { putString("LAST_WALLPAPER_UPDATE_DATE", value) }

    fun isDailyWallpaperStaleToday(): Boolean {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        if (lastWallpaperUpdateDate.isNotBlank()) {
            return lastWallpaperUpdateDate != today
        }
        return lastWallpaperUpdateTime <= 0L ||
            (System.currentTimeMillis() - lastWallpaperUpdateTime) >= 20 * 60 * 60 * 1000L
    }

    var wallpaperPendingSync: Boolean
        get() = prefs.getBoolean(WALLPAPER_PENDING_SYNC, false)
        set(value) = prefs.edit { putBoolean(WALLPAPER_PENDING_SYNC, value) }

    var homeAppsNum: Int
        get() {
            val max = maxHomeAppsAllowed()
            val stored = if (prefs.contains(HOME_APPS_NUM)) {
                prefs.getInt(HOME_APPS_NUM, 0)
            } else {
                // Older installs showed four empty slots without saving a count.
                // Keep that count only when the person actually chose apps for those slots.
                highestFilledHomeAppSlot()
            }
            return stored.coerceIn(0, max)
        }
        set(value) = prefs.edit { putInt(HOME_APPS_NUM, value.coerceIn(0, maxHomeAppsAllowed())) }

    fun hasAnyHomeApp(): Boolean = highestFilledHomeAppSlot() > 0

    /** Highest slot that holds a chosen app. 0 when every slot is empty. */
    fun highestFilledHomeAppSlot(): Int {
        for (slot in 8 downTo 1) {
            if (getAppPackage(slot).isNotBlank() || getIsShortcut(slot)) return slot
        }
        return 0
    }

    fun isLargeOrXLargeTextSize(): Boolean =
        textSizeScale > Constants.TEXT_SIZE_MEDIUM_MAX_SCALE

    fun maxHomeAppsAllowed(): Int = when {
        textSizeScale <= Constants.TEXT_SIZE_SMALL_MAX_SCALE -> Constants.MAX_HOME_APPS_SMALL
        textSizeScale <= Constants.TEXT_SIZE_MEDIUM_MAX_SCALE -> Constants.MAX_HOME_APPS_MEDIUM
        else -> Constants.MAX_HOME_APPS_LARGE
    }

    var homeAlignment: Int
        get() = prefs.getInt(HOME_ALIGNMENT, Gravity.START)
        set(value) = prefs.edit { putInt(HOME_ALIGNMENT, value) }

    var homeBottomAlignment: Boolean
        get() = prefs.getBoolean(HOME_BOTTOM_ALIGNMENT, false)
        set(value) = prefs.edit { putBoolean(HOME_BOTTOM_ALIGNMENT, value) }

    var showHomeAppIcons: Boolean
        get() = prefs.getBoolean(SHOW_HOME_APP_ICONS, true)
        set(value) = prefs.edit { putBoolean(SHOW_HOME_APP_ICONS, value) }

    var monochromeIcons: Boolean
        get() = prefs.getBoolean(MONOCHROME_ICONS, false)
        set(value) = prefs.edit { putBoolean(MONOCHROME_ICONS, value) }

    var appLabelAlignment: Int
        get() = prefs.getInt(APP_LABEL_ALIGNMENT, Gravity.START)
        set(value) = prefs.edit { putInt(APP_LABEL_ALIGNMENT, value) }

    var showStatusBar: Boolean
        get() = prefs.getBoolean(STATUS_BAR, false)
        set(value) = prefs.edit { putBoolean(STATUS_BAR, value) }

    var dateTimeVisibility: Int
        get() = prefs.getInt(DATE_TIME_VISIBILITY, Constants.DateTime.ON)
        set(value) = prefs.edit { putInt(DATE_TIME_VISIBILITY, value) }

    var clockStyle: String
        get() = prefs.getString(CLOCK_STYLE, Constants.ClockStyle.DAY_RING).toString()
        set(value) = prefs.edit { putString(CLOCK_STYLE, value) }

    var dayStartHour: Int
        get() = prefs.getInt(DAY_START_HOUR, Constants.DEFAULT_DAY_START_HOUR)
        set(value) = prefs.edit { putInt(DAY_START_HOUR, value) }

    var dayEndHour: Int
        get() = prefs.getInt(DAY_END_HOUR, Constants.DEFAULT_DAY_END_HOUR)
        set(value) = prefs.edit { putInt(DAY_END_HOUR, value) }

    var swipeLeftEnabled: Boolean
        get() = prefs.getBoolean(SWIPE_LEFT_ENABLED, true)
        set(value) = prefs.edit { putBoolean(SWIPE_LEFT_ENABLED, value) }

    var swipeRightEnabled: Boolean
        get() = prefs.getBoolean(SWIPE_RIGHT_ENABLED, true)
        set(value) = prefs.edit { putBoolean(SWIPE_RIGHT_ENABLED, value) }

    var appTheme: Int
        get() = prefs.getInt(APP_THEME, AppCompatDelegate.MODE_NIGHT_YES)
        set(value) = prefs.edit { putInt(APP_THEME, value) }

    /** Maps legacy \"System\" theme to light or dark based on current device night mode. */
    fun migrateLegacyAppTheme(isDeviceDark: Boolean) {
        if (appTheme != AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) return
        appTheme = if (isDeviceDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
    }

    /** Resolved dark state when [appTheme] is [Constants.THEME_MODE_AMBIENT_LIGHT]. */
    var ambientThemeDark: Boolean
        get() = prefs.getBoolean(AMBIENT_THEME_DARK, true)
        set(value) = prefs.edit { putBoolean(AMBIENT_THEME_DARK, value) }

    fun isAmbientLightTheme(): Boolean = appTheme == Constants.THEME_MODE_AMBIENT_LIGHT

    fun resolveLaunchNightMode(): Int {
        return when (appTheme) {
            Constants.THEME_MODE_AMBIENT_LIGHT -> {
                if (!PremiumAccess.hasPremiumAccess(this))
                    AppCompatDelegate.MODE_NIGHT_YES
                else AmbientThemeController.nightModeForDark(ambientThemeDark)
            }
            else -> appTheme
        }
    }

    fun isEffectivelyDarkTheme(): Boolean {
        return when (appTheme) {
            AppCompatDelegate.MODE_NIGHT_YES -> true
            AppCompatDelegate.MODE_NIGHT_NO -> false
            Constants.THEME_MODE_AMBIENT_LIGHT -> ambientThemeDark
            else -> false
        }
    }

    var appLanguage: String
        get() = prefs.getString(APP_LANGUAGE, "").toString()
        set(value) = prefs.edit { putString(APP_LANGUAGE, value) }

    var textSizeScale: Float
        get() = prefs.getFloat(TEXT_SIZE_SCALE, 1.15f).coerceIn(0.5f, 2.0f)
        set(value) = prefs.edit { putFloat(TEXT_SIZE_SCALE, value.coerceIn(0.5f, 2.0f)) }

    var hideSetDefaultLauncher: Boolean
        get() = prefs.getBoolean(HIDE_SET_DEFAULT_LAUNCHER, false)
        set(value) = prefs.edit { putBoolean(HIDE_SET_DEFAULT_LAUNCHER, value) }

    var appDrawerFastScroller: Boolean
        get() = prefs.getBoolean(APP_DRAWER_FAST_SCROLLER, true)
        set(value) = prefs.edit { putBoolean(APP_DRAWER_FAST_SCROLLER, value) }

    var screenTimeLastUpdated: Long
        get() = getLongCompat(SCREEN_TIME_LAST_UPDATED, 0L)
        set(value) = prefs.edit { putLong(SCREEN_TIME_LAST_UPDATED, value) }

    var showScreenTimeOnHome: Boolean
        get() = prefs.getBoolean(SHOW_SCREEN_TIME_ON_HOME, false)
        set(value) = prefs.edit { putBoolean(SHOW_SCREEN_TIME_ON_HOME, value) }

    fun hasShowScreenTimeOnHomePref(): Boolean = prefs.contains(SHOW_SCREEN_TIME_ON_HOME)

    var usageAccessPromptShown: Boolean
        get() = prefs.getBoolean(USAGE_ACCESS_PROMPT_SHOWN, false)
        set(value) = prefs.edit { putBoolean(USAGE_ACCESS_PROMPT_SHOWN, value) }

    /** Location was denied during setup; ask once more after [Constants.DEFERRED_LOCATION_PROMPT_DAYS]. */
    var deferredLocationPromptPending: Boolean
        get() = prefs.getBoolean(DEFERRED_LOCATION_PROMPT_PENDING, false)
        set(value) = prefs.edit { putBoolean(DEFERRED_LOCATION_PROMPT_PENDING, value) }

    var launcherRestartTimestamp: Long
        get() = getLongCompat(LAUNCHER_RESTART_TIMESTAMP, 0L)
        set(value) = prefs.edit { putLong(LAUNCHER_RESTART_TIMESTAMP, value) }

    var shownOnDayOfYear: Int
        get() = prefs.getInt(SHOWN_ON_DAY_OF_YEAR, 0)
        set(value) = prefs.edit { putInt(SHOWN_ON_DAY_OF_YEAR, value) }

    var homeButtonShowRecents: Boolean
        get() = prefs.getBoolean(HOME_BUTTON_SHOW_RECENTS, true)
        set(value) = prefs.edit { putBoolean(HOME_BUTTON_SHOW_RECENTS, value) }

    var focusModeEndsAt: Long
        get() = getLongCompat(FOCUS_MODE_ENDS_AT, 0L)
        set(value) = prefs.edit { putLong(FOCUS_MODE_ENDS_AT, value) }

    var focusModeLastDuration: Long
        get() = getLongCompat(FOCUS_MODE_LAST_DURATION, Constants.FocusModeDuration.FIFTEEN_MIN)
        set(value) = prefs.edit { putLong(FOCUS_MODE_LAST_DURATION, value) }

    var focusModeLockNotifications: Boolean
        get() = prefs.getBoolean(FOCUS_MODE_LOCK_NOTIFICATIONS, false)
        set(value) = prefs.edit { putBoolean(FOCUS_MODE_LOCK_NOTIFICATIONS, value) }

    /** When true (default), focus mode hides the status bar like before. When false, status bar follows the global setting. */
    var focusModeHideStatusBar: Boolean
        get() = prefs.getBoolean(FOCUS_MODE_HIDE_STATUS_BAR, true)
        set(value) = prefs.edit { putBoolean(FOCUS_MODE_HIDE_STATUS_BAR, value) }

    var showFocusOnHome: Boolean
        get() = prefs.getBoolean(SHOW_FOCUS_ON_HOME, false)
        set(value) = prefs.edit { putBoolean(SHOW_FOCUS_ON_HOME, value) }

    var focusIntroShown: Boolean
        get() = prefs.getBoolean(FOCUS_INTRO_SHOWN, false)
        set(value) = prefs.edit { putBoolean(FOCUS_INTRO_SHOWN, value) }

    var doubleTapAction: String
        get() = prefs.getString(DOUBLE_TAP_ACTION, Constants.DoubleTapAction.LOCK).toString()
        set(value) = prefs.edit { putString(DOUBLE_TAP_ACTION, value) }

    var showWeatherOnHome: Boolean
        get() = prefs.getBoolean(SHOW_WEATHER_ON_HOME, false)
        set(value) = prefs.edit { putBoolean(SHOW_WEATHER_ON_HOME, value) }

    var weatherUnits: String
        get() = prefs.getString(WEATHER_UNITS, Constants.WeatherUnit.CELSIUS).toString()
        set(value) = prefs.edit { putString(WEATHER_UNITS, value) }

    var weatherSourceMode: String
        get() = prefs.getString(WEATHER_SOURCE_MODE, Constants.WeatherSource.DEVICE).toString()
        set(value) = prefs.edit { putString(WEATHER_SOURCE_MODE, value) }

    var weatherLocationQuery: String
        get() = prefs.getString(WEATHER_LOCATION_QUERY, "").toString()
        set(value) = prefs.edit { putString(WEATHER_LOCATION_QUERY, value) }

    var weatherLocationLabel: String
        get() = prefs.getString(WEATHER_LOCATION_LABEL, "").toString()
        set(value) = prefs.edit { putString(WEATHER_LOCATION_LABEL, value) }

    var weatherLatitude: String
        get() = prefs.getString(WEATHER_LATITUDE, "").toString()
        set(value) = prefs.edit { putString(WEATHER_LATITUDE, value) }

    var weatherLongitude: String
        get() = prefs.getString(WEATHER_LONGITUDE, "").toString()
        set(value) = prefs.edit { putString(WEATHER_LONGITUDE, value) }

    var weatherTemperatureText: String
        get() = prefs.getString(WEATHER_TEMPERATURE_TEXT, "").toString()
        set(value) = prefs.edit { putString(WEATHER_TEMPERATURE_TEXT, value) }

    var weatherConditionText: String
        get() = prefs.getString(WEATHER_CONDITION_TEXT, "").toString()
        set(value) = prefs.edit { putString(WEATHER_CONDITION_TEXT, value) }

    var weatherPrecipitationText: String
        get() = prefs.getString(WEATHER_PRECIPITATION_TEXT, "").toString()
        set(value) = prefs.edit { putString(WEATHER_PRECIPITATION_TEXT, value) }

    var weatherLastUpdated: Long
        get() = getLongCompat(WEATHER_LAST_UPDATED, 0L)
        set(value) = prefs.edit { putLong(WEATHER_LAST_UPDATED, value) }

    var showPrayerOnHome: Boolean
        get() = prefs.getBoolean(SHOW_PRAYER_ON_HOME, false)
        set(value) = prefs.edit { putBoolean(SHOW_PRAYER_ON_HOME, value) }

    var isProUser: Boolean
        get() = prefs.getBoolean(PRO_USER, false)
        set(value) = prefs.edit { putBoolean(PRO_USER, value) }

    var proPurchaseToken: String
        get() = prefs.getString(PRO_PURCHASE_TOKEN, "").toString()
        set(value) = prefs.edit { putString(PRO_PURCHASE_TOKEN, value) }

    fun unlockPremium(token: String? = null) {
        isProUser = true
        proPurchaseToken = token.orEmpty()
    }

    fun revokePremium() {
        isProUser = false
        proPurchaseToken = ""
    }

    var showDailyNotesOnHome: Boolean
        get() = prefs.getBoolean(SHOW_DAILY_NOTES_ON_HOME, false)
        set(value) = prefs.edit { putBoolean(SHOW_DAILY_NOTES_ON_HOME, value) }

    var showRemindersOnHome: Boolean
        get() = prefs.getBoolean(SHOW_REMINDERS_ON_HOME, true)
        set(value) = prefs.edit { putBoolean(SHOW_REMINDERS_ON_HOME, value) }

    var dailyNotesList: String
        get() = prefs.getString(DAILY_NOTES_LIST, "").toString()
        set(value) = prefs.edit { putString(DAILY_NOTES_LIST, value) }

    var showTodoOnHome: Boolean
        get() = prefs.getBoolean(SHOW_TODO_ON_HOME, true)
        set(value) = prefs.edit { putBoolean(SHOW_TODO_ON_HOME, value) }

    var todoItemsJson: String
        get() = prefs.getString(TODO_ITEMS_JSON, "").toString()
        set(value) = prefs.edit { putString(TODO_ITEMS_JSON, value) }

    var prayerSourceMode: String
        get() = prefs.getString(PRAYER_SOURCE_MODE, Constants.PrayerSource.DEVICE).toString()
        set(value) = prefs.edit { putString(PRAYER_SOURCE_MODE, value) }

    var prayerLocationQuery: String
        get() = prefs.getString(PRAYER_LOCATION_QUERY, "").toString()
        set(value) = prefs.edit { putString(PRAYER_LOCATION_QUERY, value) }

    var prayerLocationLabel: String
        get() = prefs.getString(PRAYER_LOCATION_LABEL, "").toString()
        set(value) = prefs.edit { putString(PRAYER_LOCATION_LABEL, value) }

    var prayerLatitude: String
        get() = prefs.getString(PRAYER_LATITUDE, "").toString()
        set(value) = prefs.edit { putString(PRAYER_LATITUDE, value) }

    var prayerLongitude: String
        get() = prefs.getString(PRAYER_LONGITUDE, "").toString()
        set(value) = prefs.edit { putString(PRAYER_LONGITUDE, value) }

    var prayerNextKey: String
        get() = prefs.getString(PRAYER_NEXT_KEY, "").toString()
        set(value) = prefs.edit { putString(PRAYER_NEXT_KEY, value) }

    var prayerNextAt: Long
        get() = getLongCompat(PRAYER_NEXT_AT, 0L)
        set(value) = prefs.edit { putLong(PRAYER_NEXT_AT, value) }

    var prayerDisplayTime: String
        get() = prefs.getString(PRAYER_DISPLAY_TIME, "").toString()
        set(value) = prefs.edit { putString(PRAYER_DISPLAY_TIME, value) }

    var prayerLastUpdated: Long
        get() = getLongCompat(PRAYER_LAST_UPDATED, 0L)
        set(value) = prefs.edit { putLong(PRAYER_LAST_UPDATED, value) }

    var azanEnabled: Boolean
        get() = prefs.getBoolean(AZAN_ENABLED, false)
        set(value) = prefs.edit { putBoolean(AZAN_ENABLED, value) }

    var azanSound: String
        get() = prefs.getString(AZAN_SOUND, Constants.AzanSound.OFF).toString()
        set(value) = prefs.edit { putString(AZAN_SOUND, value) }

    var azanCustomUri: String
        get() = prefs.getString(AZAN_CUSTOM_URI, "").toString()
        set(value) = prefs.edit { putString(AZAN_CUSTOM_URI, value) }

    var hourlyChimeEnabled: Boolean
        get() = prefs.getBoolean(HOURLY_CHIME_ENABLED, true)
        set(value) = prefs.edit { putBoolean(HOURLY_CHIME_ENABLED, value) }

    var hourlyChimeStartHour: Int
        get() = prefs.getInt(HOURLY_CHIME_START_HOUR, Constants.HourlyChime.DEFAULT_START_HOUR)
        set(value) = prefs.edit { putInt(HOURLY_CHIME_START_HOUR, value) }

    var hourlyChimeEndHour: Int
        get() = prefs.getInt(HOURLY_CHIME_END_HOUR, Constants.HourlyChime.DEFAULT_END_HOUR)
        set(value) = prefs.edit { putInt(HOURLY_CHIME_END_HOUR, value) }

    var hourlyChimeStyle: String
        get() = prefs.getString(HOURLY_CHIME_STYLE, Constants.ChimeStyle.AUTO).toString()
        set(value) = prefs.edit { putString(HOURLY_CHIME_STYLE, value) }

    var hourlyChimeSound: String
        get() = prefs.getString(HOURLY_CHIME_SOUND, Constants.ChimeSound.BUNDLED).toString()
        set(value) = prefs.edit { putString(HOURLY_CHIME_SOUND, value) }

    var hourlyChimeCustomUri: String
        get() = prefs.getString(HOURLY_CHIME_CUSTOM_URI, "").toString()
        set(value) = prefs.edit { putString(HOURLY_CHIME_CUSTOM_URI, value) }

    var remindersJson: String
        get() = prefs.getString(REMINDERS_JSON, "").toString()
        set(value) = prefs.edit { putString(REMINDERS_JSON, value) }

    var hiddenApps: MutableSet<String>
        get() = prefs.getStringSet(HIDDEN_APPS, emptySet())?.toMutableSet() ?: mutableSetOf()
        set(value) = prefs.edit { putStringSet(HIDDEN_APPS, value.toSet()) }

    var recentApps: List<String>
        get() = prefs.getString(RECENT_APPS, "")
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        set(value) = prefs.edit { putString(RECENT_APPS, value.joinToString(",")) }

    /** Settings card keys in the order the user arranged them. */
    var settingsSectionOrder: List<String>
        get() = prefs.getString(SETTINGS_SECTION_ORDER, "")
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        set(value) = prefs.edit { putString(SETTINGS_SECTION_ORDER, value.joinToString(",")) }

    /** Settings card keys the user pinned to a full-width row. */
    var settingsSectionWide: Set<String>
        get() = prefs.getString(SETTINGS_SECTION_WIDE, null)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
        set(value) = prefs.edit { putString(SETTINGS_SECTION_WIDE, value.joinToString(",")) }

    /** Key of the settings card currently expanded, or blank when all are collapsed. */
    var settingsExpandedSection: String
        get() = prefs.getString(SETTINGS_SECTION_EXPANDED, "").orEmpty()
        set(value) = prefs.edit { putString(SETTINGS_SECTION_EXPANDED, value) }

    var hiddenAppsUpdated: Boolean
        get() = prefs.getBoolean(HIDDEN_APPS_UPDATED, false)
        set(value) = prefs.edit { putBoolean(HIDDEN_APPS_UPDATED, value) }

    var toShowHintCounter: Int
        get() = prefs.getInt(SHOW_HINT_COUNTER, 1)
        set(value) = prefs.edit { putInt(SHOW_HINT_COUNTER, value) }

    var aboutClicked: Boolean
        get() = prefs.getBoolean(ABOUT_CLICKED, false)
        set(value) = prefs.edit { putBoolean(ABOUT_CLICKED, value) }

    var rateClicked: Boolean
        get() = prefs.getBoolean(RATE_CLICKED, false)
        set(value) = prefs.edit { putBoolean(RATE_CLICKED, value) }

    var wallpaperMsgShown: Boolean
        get() = prefs.getBoolean(WALLPAPER_MSG_SHOWN, false)
        set(value) = prefs.edit { putBoolean(WALLPAPER_MSG_SHOWN, value) }

    var shareShownTime: Long
        get() = getLongCompat(SHARE_SHOWN_TIME, 0L)
        set(value) = prefs.edit { putLong(SHARE_SHOWN_TIME, value) }

    var swipeDownAction: Int
        get() = prefs.getInt(SWIPE_DOWN_ACTION, Constants.SwipeDownAction.NOTIFICATIONS)
        set(value) = prefs.edit { putInt(SWIPE_DOWN_ACTION, value) }

    var appName1: String
        get() = prefs.getString(APP_NAME_1, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_1, value) }

    var appName2: String
        get() = prefs.getString(APP_NAME_2, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_2, value) }

    var appName3: String
        get() = prefs.getString(APP_NAME_3, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_3, value) }

    var appName4: String
        get() = prefs.getString(APP_NAME_4, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_4, value) }

    var appName5: String
        get() = prefs.getString(APP_NAME_5, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_5, value) }

    var appName6: String
        get() = prefs.getString(APP_NAME_6, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_6, value) }

    var appName7: String
        get() = prefs.getString(APP_NAME_7, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_7, value) }

    var appName8: String
        get() = prefs.getString(APP_NAME_8, "").toString()
        set(value) = prefs.edit { putString(APP_NAME_8, value) }

    var appPackage1: String
        get() = prefs.getString(APP_PACKAGE_1, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_1, value) }

    var appPackage2: String
        get() = prefs.getString(APP_PACKAGE_2, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_2, value) }

    var appPackage3: String
        get() = prefs.getString(APP_PACKAGE_3, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_3, value) }

    var appPackage4: String
        get() = prefs.getString(APP_PACKAGE_4, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_4, value) }

    var appPackage5: String
        get() = prefs.getString(APP_PACKAGE_5, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_5, value) }

    var appPackage6: String
        get() = prefs.getString(APP_PACKAGE_6, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_6, value) }

    var appPackage7: String
        get() = prefs.getString(APP_PACKAGE_7, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_7, value) }

    var appPackage8: String
        get() = prefs.getString(APP_PACKAGE_8, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_8, value) }

    var appActivityClassName1: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_1, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_1, value) }

    var appActivityClassName2: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_2, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_2, value) }

    var appActivityClassName3: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_3, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_3, value) }

    var appActivityClassName4: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_4, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_4, value) }

    var appActivityClassName5: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_5, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_5, value) }

    var appActivityClassName6: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_6, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_6, value) }

    var appActivityClassName7: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_7, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_7, value) }

    var appActivityClassName8: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_8, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_8, value) }

    var appUser1: String
        get() = prefs.getString(APP_USER_1, "").toString()
        set(value) = prefs.edit { putString(APP_USER_1, value) }

    var appUser2: String
        get() = prefs.getString(APP_USER_2, "").toString()
        set(value) = prefs.edit { putString(APP_USER_2, value) }

    var appUser3: String
        get() = prefs.getString(APP_USER_3, "").toString()
        set(value) = prefs.edit { putString(APP_USER_3, value) }

    var appUser4: String
        get() = prefs.getString(APP_USER_4, "").toString()
        set(value) = prefs.edit { putString(APP_USER_4, value) }

    var appUser5: String
        get() = prefs.getString(APP_USER_5, "").toString()
        set(value) = prefs.edit { putString(APP_USER_5, value) }

    var appUser6: String
        get() = prefs.getString(APP_USER_6, "").toString()
        set(value) = prefs.edit { putString(APP_USER_6, value) }

    var appUser7: String
        get() = prefs.getString(APP_USER_7, "").toString()
        set(value) = prefs.edit { putString(APP_USER_7, value) }

    var appUser8: String
        get() = prefs.getString(APP_USER_8, "").toString()
        set(value) = prefs.edit { putString(APP_USER_8, value) }

    var appNameSwipeLeft: String
        get() = prefs.getString(APP_NAME_SWIPE_LEFT, "Camera").toString()
        set(value) = prefs.edit { putString(APP_NAME_SWIPE_LEFT, value) }

    var appNameSwipeRight: String
        get() = prefs.getString(APP_NAME_SWIPE_RIGHT, "Phone").toString()
        set(value) = prefs.edit { putString(APP_NAME_SWIPE_RIGHT, value) }

    var appPackageSwipeLeft: String
        get() = prefs.getString(APP_PACKAGE_SWIPE_LEFT, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_SWIPE_LEFT, value) }

    var appActivityClassNameSwipeLeft: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT, value) }

    var appPackageSwipeRight: String
        get() = prefs.getString(APP_PACKAGE_SWIPE_RIGHT, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_SWIPE_RIGHT, value) }

    var appActivityClassNameSwipeRight: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT, null)
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT, value) }

    var appUserSwipeLeft: String
        get() = prefs.getString(APP_USER_SWIPE_LEFT, "").toString()
        set(value) = prefs.edit { putString(APP_USER_SWIPE_LEFT, value) }

    var appUserSwipeRight: String
        get() = prefs.getString(APP_USER_SWIPE_RIGHT, "").toString()
        set(value) = prefs.edit { putString(APP_USER_SWIPE_RIGHT, value) }

    var clockAppPackage: String
        get() = prefs.getString(CLOCK_APP_PACKAGE, "").toString()
        set(value) = prefs.edit { putString(CLOCK_APP_PACKAGE, value) }

    var clockAppUser: String
        get() = prefs.getString(CLOCK_APP_USER, "").toString()
        set(value) = prefs.edit { putString(CLOCK_APP_USER, value) }

    var clockAppClassName: String?
        get() = prefs.getString(CLOCK_APP_CLASS_NAME, null)
        set(value) = prefs.edit { putString(CLOCK_APP_CLASS_NAME, value) }

    var calendarAppPackage: String
        get() = prefs.getString(CALENDAR_APP_PACKAGE, "").toString()
        set(value) = prefs.edit { putString(CALENDAR_APP_PACKAGE, value) }

    var calendarAppUser: String
        get() = prefs.getString(CALENDAR_APP_USER, "").toString()
        set(value) = prefs.edit { putString(CALENDAR_APP_USER, value) }

    var calendarAppClassName: String?
        get() = prefs.getString(CALENDAR_APP_CLASS_NAME, null)
        set(value) = prefs.edit { putString(CALENDAR_APP_CLASS_NAME, value) }

    var screenTimeAppPackage: String
        get() = prefs.getString(SCREEN_TIME_APP_PACKAGE, "").toString()
        set(value) = prefs.edit { putString(SCREEN_TIME_APP_PACKAGE, value) }

    var screenTimeAppUser: String
        get() = prefs.getString(SCREEN_TIME_APP_USER, "").toString()
        set(value) = prefs.edit { putString(SCREEN_TIME_APP_USER, value) }

    var screenTimeAppClassName: String?
        get() = prefs.getString(SCREEN_TIME_APP_CLASS_NAME, null)
        set(value) = prefs.edit { putString(SCREEN_TIME_APP_CLASS_NAME, value) }

    var isShortcut1: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_1, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_1, value) }

    var shortcutId1: String
        get() = prefs.getString(SHORTCUT_ID_1, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_1, value) }

    var isShortcut2: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_2, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_2, value) }

    var shortcutId2: String
        get() = prefs.getString(SHORTCUT_ID_2, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_2, value) }

    var isShortcut3: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_3, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_3, value) }

    var shortcutId3: String
        get() = prefs.getString(SHORTCUT_ID_3, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_3, value) }

    var isShortcut4: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_4, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_4, value) }

    var shortcutId4: String
        get() = prefs.getString(SHORTCUT_ID_4, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_4, value) }

    var isShortcut5: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_5, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_5, value) }

    var shortcutId5: String
        get() = prefs.getString(SHORTCUT_ID_5, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_5, value) }

    var isShortcut6: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_6, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_6, value) }

    var shortcutId6: String
        get() = prefs.getString(SHORTCUT_ID_6, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_6, value) }

    var isShortcut7: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_7, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_7, value) }

    var shortcutId7: String
        get() = prefs.getString(SHORTCUT_ID_7, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_7, value) }

    var isShortcut8: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_8, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_8, value) }

    var shortcutId8: String
        get() = prefs.getString(SHORTCUT_ID_8, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_8, value) }

    var shortcutIdSwipeLeft: String
        get() = prefs.getString(SHORTCUT_ID_SWIPE_LEFT, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_SWIPE_LEFT, value) }

    var isShortcutSwipeLeft: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_SWIPE_LEFT, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_SWIPE_LEFT, value) }

    var shortcutIdSwipeRight: String
        get() = prefs.getString(SHORTCUT_ID_SWIPE_RIGHT, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_SWIPE_RIGHT, value) }

    var isShortcutSwipeRight: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_SWIPE_RIGHT, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_SWIPE_RIGHT, value) }

    fun getAppName(location: Int): String {
        return when (location) {
            1 -> prefs.getString(APP_NAME_1, "").toString()
            2 -> prefs.getString(APP_NAME_2, "").toString()
            3 -> prefs.getString(APP_NAME_3, "").toString()
            4 -> prefs.getString(APP_NAME_4, "").toString()
            5 -> prefs.getString(APP_NAME_5, "").toString()
            6 -> prefs.getString(APP_NAME_6, "").toString()
            7 -> prefs.getString(APP_NAME_7, "").toString()
            8 -> prefs.getString(APP_NAME_8, "").toString()
            else -> ""
        }
    }

    fun getAppPackage(location: Int): String {
        return when (location) {
            1 -> prefs.getString(APP_PACKAGE_1, "").toString()
            2 -> prefs.getString(APP_PACKAGE_2, "").toString()
            3 -> prefs.getString(APP_PACKAGE_3, "").toString()
            4 -> prefs.getString(APP_PACKAGE_4, "").toString()
            5 -> prefs.getString(APP_PACKAGE_5, "").toString()
            6 -> prefs.getString(APP_PACKAGE_6, "").toString()
            7 -> prefs.getString(APP_PACKAGE_7, "").toString()
            8 -> prefs.getString(APP_PACKAGE_8, "").toString()
            else -> ""
        }
    }

    fun getAppActivityClassName(location: Int): String {
        return when (location) {
            1 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_1, "").toString()
            2 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_2, "").toString()
            3 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_3, "").toString()
            4 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_4, "").toString()
            5 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_5, "").toString()
            6 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_6, "").toString()
            7 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_7, "").toString()
            8 -> prefs.getString(APP_ACTIVITY_CLASS_NAME_8, "").toString()
            else -> ""
        }
    }

    fun getAppUser(location: Int): String {
        return when (location) {
            1 -> prefs.getString(APP_USER_1, "").toString()
            2 -> prefs.getString(APP_USER_2, "").toString()
            3 -> prefs.getString(APP_USER_3, "").toString()
            4 -> prefs.getString(APP_USER_4, "").toString()
            5 -> prefs.getString(APP_USER_5, "").toString()
            6 -> prefs.getString(APP_USER_6, "").toString()
            7 -> prefs.getString(APP_USER_7, "").toString()
            8 -> prefs.getString(APP_USER_8, "").toString()
            else -> ""
        }
    }

    fun getShortcutId(location: Int): String {
        return when (location) {
            1 -> shortcutId1
            2 -> shortcutId2
            3 -> shortcutId3
            4 -> shortcutId4
            5 -> shortcutId5
            6 -> shortcutId6
            7 -> shortcutId7
            8 -> shortcutId8
            else -> ""
        }
    }

    fun getIsShortcut(location: Int): Boolean {
        return when (location) {
            1 -> isShortcut1
            2 -> isShortcut2
            3 -> isShortcut3
            4 -> isShortcut4
            5 -> isShortcut5
            6 -> isShortcut6
            7 -> isShortcut7
            8 -> isShortcut8
            else -> false
        }
    }

    fun setAppActivityClassName(location: Int, activityClassName: String) {
        when (location) {
            1 -> appActivityClassName1 = activityClassName
            2 -> appActivityClassName2 = activityClassName
            3 -> appActivityClassName3 = activityClassName
            4 -> appActivityClassName4 = activityClassName
            5 -> appActivityClassName5 = activityClassName
            6 -> appActivityClassName6 = activityClassName
            7 -> appActivityClassName7 = activityClassName
            8 -> appActivityClassName8 = activityClassName
        }
    }

    /** Removes the app at [location] (1..8) and shifts subsequent home apps up to keep the list clean. */
    fun removeHomeApp(location: Int) {
        if (location !in 1..8) return
        val names = (1..8).map { getAppName(it) }.toMutableList()
        val pkgs = (1..8).map { getAppPackage(it) }.toMutableList()
        val classes = (1..8).map { getAppActivityClassName(it) }.toMutableList()
        val users = (1..8).map { getAppUser(it) }.toMutableList()
        val shortcuts = (1..8).map { getShortcutId(it) }.toMutableList()
        val isShortcuts = (1..8).map { getIsShortcut(it) }.toMutableList()

        val idx = location - 1
        names.removeAt(idx); names.add("")
        pkgs.removeAt(idx); pkgs.add("")
        classes.removeAt(idx); classes.add("")
        users.removeAt(idx); users.add("")
        shortcuts.removeAt(idx); shortcuts.add("")
        isShortcuts.removeAt(idx); isShortcuts.add(false)

        prefs.edit {
            putString(APP_NAME_1, names[0]); putString(APP_PACKAGE_1, pkgs[0]); putString(APP_ACTIVITY_CLASS_NAME_1, classes[0]); putString(APP_USER_1, users[0]); putString(SHORTCUT_ID_1, shortcuts[0]); putBoolean(IS_SHORTCUT_1, isShortcuts[0])
            putString(APP_NAME_2, names[1]); putString(APP_PACKAGE_2, pkgs[1]); putString(APP_ACTIVITY_CLASS_NAME_2, classes[1]); putString(APP_USER_2, users[1]); putString(SHORTCUT_ID_2, shortcuts[1]); putBoolean(IS_SHORTCUT_2, isShortcuts[1])
            putString(APP_NAME_3, names[2]); putString(APP_PACKAGE_3, pkgs[2]); putString(APP_ACTIVITY_CLASS_NAME_3, classes[2]); putString(APP_USER_3, users[2]); putString(SHORTCUT_ID_3, shortcuts[2]); putBoolean(IS_SHORTCUT_3, isShortcuts[2])
            putString(APP_NAME_4, names[3]); putString(APP_PACKAGE_4, pkgs[3]); putString(APP_ACTIVITY_CLASS_NAME_4, classes[3]); putString(APP_USER_4, users[3]); putString(SHORTCUT_ID_4, shortcuts[3]); putBoolean(IS_SHORTCUT_4, isShortcuts[3])
            putString(APP_NAME_5, names[4]); putString(APP_PACKAGE_5, pkgs[4]); putString(APP_ACTIVITY_CLASS_NAME_5, classes[4]); putString(APP_USER_5, users[4]); putString(SHORTCUT_ID_5, shortcuts[4]); putBoolean(IS_SHORTCUT_5, isShortcuts[4])
            putString(APP_NAME_6, names[5]); putString(APP_PACKAGE_6, pkgs[5]); putString(APP_ACTIVITY_CLASS_NAME_6, classes[5]); putString(APP_USER_6, users[5]); putString(SHORTCUT_ID_6, shortcuts[5]); putBoolean(IS_SHORTCUT_6, isShortcuts[5])
            putString(APP_NAME_7, names[6]); putString(APP_PACKAGE_7, pkgs[6]); putString(APP_ACTIVITY_CLASS_NAME_7, classes[6]); putString(APP_USER_7, users[6]); putString(SHORTCUT_ID_7, shortcuts[6]); putBoolean(IS_SHORTCUT_7, isShortcuts[6])
            putString(APP_NAME_8, names[7]); putString(APP_PACKAGE_8, pkgs[7]); putString(APP_ACTIVITY_CLASS_NAME_8, classes[7]); putString(APP_USER_8, users[7]); putString(SHORTCUT_ID_8, shortcuts[7]); putBoolean(IS_SHORTCUT_8, isShortcuts[7])
        }
    }

    fun updateAppActivityClassName(packageName: String, activityClassName: String) {
        for (i in 1..8) {
            if (getAppPackage(i) == packageName) setAppActivityClassName(i, activityClassName)
        }
        if (clockAppPackage == packageName) clockAppClassName = activityClassName
        if (calendarAppPackage == packageName) calendarAppClassName = activityClassName
        if (screenTimeAppPackage == packageName) screenTimeAppClassName = activityClassName
        if (appPackageSwipeLeft == packageName) appActivityClassNameSwipeLeft = activityClassName
        if (appPackageSwipeRight == packageName) appActivityClassNameSwipeRight = activityClassName
    }

    fun getAppRenameLabel(appPackage: String): String = prefs.getString(appPackage, "").toString()

    fun setAppRenameLabel(appPackage: String, renameLabel: String) = prefs.edit { putString(appPackage, renameLabel) }

    fun pushRecentApp(packageName: String, maxSize: Int = 6) {
        if (packageName.isBlank()) return
        val updated = recentApps.toMutableList().apply {
            remove(packageName)
            add(0, packageName)
            while (size > maxSize) removeAt(lastIndex)
        }
        recentApps = updated
    }

    fun clearWeatherCache() {
        weatherTemperatureText = ""
        weatherConditionText = ""
        weatherPrecipitationText = ""
        weatherLastUpdated = 0L
    }

    fun clearWeatherLocation() {
        weatherLocationQuery = ""
        weatherLocationLabel = ""
        weatherLatitude = ""
        weatherLongitude = ""
        clearWeatherCache()
    }

    fun hasUsableStoredCoordinates(): Boolean {
        val hasWeather = weatherLatitude.isNotBlank() && weatherLongitude.isNotBlank()
        val hasPrayer = prayerLatitude.isNotBlank() && prayerLongitude.isNotBlank()
        return hasWeather || hasPrayer
    }

    fun hasUsableStoredLocation(): Boolean {
        if (hasUsableStoredCoordinates()) return true
        return weatherLocationQuery.isNotBlank() || prayerLocationQuery.isNotBlank()
    }

    fun applySharedManualLocation(
        query: String,
        label: String = query,
        latitude: String = "",
        longitude: String = "",
    ) {
        val resolvedQuery = query.trim()
        val resolvedLabel = label.trim().ifBlank { resolvedQuery }
        weatherSourceMode = Constants.WeatherSource.MANUAL
        weatherLocationQuery = resolvedQuery
        weatherLocationLabel = resolvedLabel
        weatherLatitude = latitude
        weatherLongitude = longitude
        clearWeatherCache()
        prayerSourceMode = Constants.PrayerSource.MANUAL
        prayerLocationQuery = resolvedQuery
        prayerLocationLabel = resolvedLabel
        prayerLatitude = latitude
        prayerLongitude = longitude
        clearPrayerCache()
    }

    fun promoteStoredLocationToManual(): Boolean {
        val lat = weatherLatitude.ifBlank { prayerLatitude }
        val lng = weatherLongitude.ifBlank { prayerLongitude }
        val query = weatherLocationQuery.ifBlank { prayerLocationQuery }
            .ifBlank { weatherLocationLabel }
            .ifBlank { prayerLocationLabel }
            .ifBlank {
                if (lat.isNotBlank() && lng.isNotBlank()) "$lat,$lng" else ""
            }
        val label = weatherLocationLabel.ifBlank { prayerLocationLabel }.ifBlank { query }
        if (query.isBlank() && (lat.isBlank() || lng.isBlank())) return false

        var changed = false
        if (weatherSourceMode == Constants.WeatherSource.DEVICE) {
            weatherSourceMode = Constants.WeatherSource.MANUAL
            changed = true
        }
        if (prayerSourceMode == Constants.PrayerSource.DEVICE) {
            prayerSourceMode = Constants.PrayerSource.MANUAL
            changed = true
        }
        if (weatherSourceMode == Constants.WeatherSource.GOOGLE &&
            prayerSourceMode == Constants.PrayerSource.GOOGLE
        ) {
            weatherSourceMode = Constants.WeatherSource.MANUAL
            prayerSourceMode = Constants.PrayerSource.MANUAL
            changed = true
        }
        if (query.isNotBlank()) {
            if (weatherLocationQuery.isBlank()) {
                weatherLocationQuery = query
                changed = true
            }
            if (prayerLocationQuery.isBlank()) {
                prayerLocationQuery = query
                changed = true
            }
        }
        if (label.isNotBlank()) {
            if (weatherLocationLabel.isBlank()) {
                weatherLocationLabel = label
                changed = true
            }
            if (prayerLocationLabel.isBlank()) {
                prayerLocationLabel = label
                changed = true
            }
        }
        if (lat.isNotBlank() && lng.isNotBlank()) {
            if (weatherLatitude.isBlank()) {
                weatherLatitude = lat
                changed = true
            }
            if (weatherLongitude.isBlank()) {
                weatherLongitude = lng
                changed = true
            }
            if (prayerLatitude.isBlank()) {
                prayerLatitude = lat
                changed = true
            }
            if (prayerLongitude.isBlank()) {
                prayerLongitude = lng
                changed = true
            }
        }
        return changed
    }

    fun clearPrayerCache() {
        prayerNextKey = ""
        prayerNextAt = 0L
        prayerDisplayTime = ""
        prayerLastUpdated = 0L
    }

    private var prayerLogsJson: String
        get() = prefs.getString(PRAYER_LOGS, "[]") ?: "[]"
        set(value) = prefs.edit { putString(PRAYER_LOGS, value) }

    fun logPrayer(prayerKey: String) {
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val logs = getPrayerLogs().toMutableList()
        logs.removeAll { it.prayerKey == prayerKey && it.dateKey == dateKey }
        logs.add(PrayerLog(prayerKey, dateKey, System.currentTimeMillis()))
        val cutoff = System.currentTimeMillis() - 2L * 365 * 24 * 60 * 60 * 1000
        val trimmed = logs.filter { it.timestamp > cutoff }
        val arr = JSONArray()
        trimmed.forEach { log ->
            arr.put(JSONObject().apply {
                put("p", log.prayerKey)
                put("d", log.dateKey)
                put("t", log.timestamp)
            })
        }
        prayerLogsJson = arr.toString()
    }

    fun unmarkPrayer(prayerKey: String) {
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val logs = getPrayerLogs().toMutableList()
        logs.removeAll { it.prayerKey == prayerKey && it.dateKey == dateKey }
        val cutoff = System.currentTimeMillis() - 2L * 365 * 24 * 60 * 60 * 1000
        val trimmed = logs.filter { it.timestamp > cutoff }
        val arr = JSONArray()
        trimmed.forEach { log ->
            arr.put(JSONObject().apply {
                put("p", log.prayerKey)
                put("d", log.dateKey)
                put("t", log.timestamp)
            })
        }
        prayerLogsJson = arr.toString()
    }

    fun getPrayerLogs(): List<PrayerLog> {
        return try {
            val arr = JSONArray(prayerLogsJson)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                PrayerLog(
                    prayerKey = obj.getString("p"),
                    dateKey = obj.getString("d"),
                    timestamp = obj.getLong("t"),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearPrayerLocation() {
        prayerLocationQuery = ""
        prayerLocationLabel = ""
        prayerLatitude = ""
        prayerLongitude = ""
        clearPrayerCache()
    }

    data class FocusCompletionSummary(
        val sessionMinutes: Int,
        val todayMinutes: Int,
        val streakDays: Int,
    )

    var focusModeStartedAt: Long
        get() = getLongCompat("FOCUS_MODE_STARTED_AT", 0L)
        set(value) = prefs.edit { putLong("FOCUS_MODE_STARTED_AT", value) }

    var dailyInspirationMode: String
        get() = prefs.getString("DAILY_INSPIRATION_MODE", DailyInspirationProvider.MODE_OFF)
            ?: DailyInspirationProvider.MODE_OFF
        set(value) = prefs.edit { putString("DAILY_INSPIRATION_MODE", value) }

    var showPrayerCheckerOnHome: Boolean
        get() = prefs.getBoolean("SHOW_PRAYER_CHECKER_ON_HOME", false)
        set(value) = prefs.edit { putBoolean("SHOW_PRAYER_CHECKER_ON_HOME", value) }

    var prayerCalcMethod: String
        get() = prefs.getString("PRAYER_CALC_METHOD", "mwl") ?: "mwl"
        set(value) = prefs.edit { putString("PRAYER_CALC_METHOD", value) }

    var prayerMadhab: String
        get() = prefs.getString("PRAYER_MADHAB", "shafi") ?: "shafi"
        set(value) = prefs.edit { putString("PRAYER_MADHAB", value) }

    data class SavedInspiration(
        val text: String,
        val reference: String,
        val isQuran: Boolean,
    )

    var savedInspirationsJson: String
        get() = prefs.getString("SAVED_INSPIRATIONS_JSON", "[]") ?: "[]"
        set(value) = prefs.edit { putString("SAVED_INSPIRATIONS_JSON", value) }

    fun getSavedInspirations(): List<SavedInspiration> {
        return try {
            val arr = JSONArray(savedInspirationsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val t = o.optString("text").trim()
                    if (t.isNotEmpty()) {
                        add(
                            SavedInspiration(
                                text = t,
                                reference = o.optString("ref").trim(),
                                isQuran = o.optBoolean("q", false),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isInspirationSaved(text: String): Boolean =
        getSavedInspirations().any { it.text == text.trim() }

    fun toggleSavedInspiration(text: String, reference: String, isQuran: Boolean): Boolean {
        val trimmed = text.trim()
        val list = getSavedInspirations().toMutableList()
        val existingIdx = list.indexOfFirst { it.text == trimmed }
        val nowSaved = if (existingIdx >= 0) {
            list.removeAt(existingIdx)
            false
        } else {
            list.add(0, SavedInspiration(trimmed, reference.trim(), isQuran))
            true
        }
        val arr = JSONArray()
        list.take(200).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("text", item.text)
                    put("ref", item.reference)
                    put("q", item.isQuran)
                }
            )
        }
        savedInspirationsJson = arr.toString()
        return nowSaved
    }

    var appFont: String
        get() = prefs.getString("APP_FONT", "inter") ?: "inter"
        set(value) = prefs.edit { putString("APP_FONT", value) }

    fun resolveFontOverlayRes(): Int = when (appFont) {
        "outfit" -> sukun.minimalist.app.launcher.com.R.style.FontOverlay_Outfit
        "jakarta" -> sukun.minimalist.app.launcher.com.R.style.FontOverlay_Jakarta
        "lora" -> sukun.minimalist.app.launcher.com.R.style.FontOverlay_Lora
        "system" -> sukun.minimalist.app.launcher.com.R.style.FontOverlay_System
        else -> sukun.minimalist.app.launcher.com.R.style.FontOverlay_Inter
    }

    /**
     * Optical scale factor normalizing perceived text size across fonts relative to Inter (1.0f).
     * Compensates for intrinsic x-height / cap-height differences so switching fonts keeps visual
     * text size consistent without mutating [textSizeScale].
     */
    fun resolveFontOpticalScale(): Float = opticalScaleForFont(appFont)

    fun effectiveFontScale(): Float = effectiveFontScale(textSizeScale, appFont)

    var dailyInspirationShuffleOffset: Int
        get() {
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            return if (prefs.getString("DAILY_INSPIRATION_SHUFFLE_DATE", "") == today) {
                prefs.getInt("DAILY_INSPIRATION_SHUFFLE_OFFSET", 0)
            } else 0
        }
        set(value) {
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            prefs.edit {
                putString("DAILY_INSPIRATION_SHUFFLE_DATE", today)
                putInt("DAILY_INSPIRATION_SHUFFLE_OFFSET", value)
            }
        }

    fun getFocusMinutesToday(): Int {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return if (prefs.getString("FOCUS_STATS_DATE", "") == today) {
            prefs.getInt("FOCUS_MINUTES_TODAY", 0)
        } else 0
    }

    fun getFocusStreakDays(): Int {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val cal = java.util.Calendar.getInstance()
        val today = fmt.format(cal.time)
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        val yesterday = fmt.format(cal.time)
        val last = prefs.getString("FOCUS_LAST_STREAK_DATE", "")
        return if (last == today || last == yesterday) prefs.getInt("FOCUS_STREAK_DAYS", 0) else 0
    }

    fun recordFocusSessionCompleted(elapsedMinutes: Int): FocusCompletionSummary {
        val mins = elapsedMinutes.coerceAtLeast(1)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val cal = java.util.Calendar.getInstance()
        val today = fmt.format(cal.time)
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        val yesterday = fmt.format(cal.time)

        val todayTotal = getFocusMinutesToday() + mins
        val lastStreakDate = prefs.getString("FOCUS_LAST_STREAK_DATE", "")
        val newStreak = when (lastStreakDate) {
            today -> prefs.getInt("FOCUS_STREAK_DAYS", 1).coerceAtLeast(1)
            yesterday -> prefs.getInt("FOCUS_STREAK_DAYS", 0) + 1
            else -> 1
        }
        prefs.edit {
            putString("FOCUS_STATS_DATE", today)
            putInt("FOCUS_MINUTES_TODAY", todayTotal)
            putString("FOCUS_LAST_STREAK_DATE", today)
            putInt("FOCUS_STREAK_DAYS", newStreak)
        }
        return FocusCompletionSummary(mins, todayTotal, newStreak)
    }

    fun getFocusEarlyExitsToday(): Int {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return if (prefs.getString("FOCUS_EARLY_EXIT_DATE", "") == today) {
            prefs.getInt("FOCUS_EARLY_EXIT_COUNT", 0)
        } else 0
    }

    fun getRemainingFocusEarlyExitsToday(): Int =
        (MAX_FOCUS_EARLY_EXITS_PER_DAY - getFocusEarlyExitsToday()).coerceAtLeast(0)

    fun canExitFocusEarlyToday(): Boolean = getRemainingFocusEarlyExitsToday() > 0

    fun recordFocusEarlyExit() {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val nextCount = getFocusEarlyExitsToday() + 1
        prefs.edit {
            putString("FOCUS_EARLY_EXIT_DATE", today)
            putInt("FOCUS_EARLY_EXIT_COUNT", nextCount)
        }
    }

    fun finishFocusModeAndRecord(endedEarly: Boolean): FocusCompletionSummary? {
        if (endedEarly) {
            recordFocusEarlyExit()
        }
        val started = focusModeStartedAt
        val endsAt = focusModeEndsAt
        val elapsedMins = if (started > 0L) {
            if (endedEarly) {
                ((System.currentTimeMillis() - started) / 60_000L).toInt()
            } else {
                val planned = if (endsAt > started) endsAt - started else focusModeLastDuration
                (planned / 60_000L).toInt().coerceAtLeast(1)
            }
        } else if (!endedEarly && focusModeLastDuration > 0L) {
            (focusModeLastDuration / 60_000L).toInt().coerceAtLeast(1)
        } else {
            0
        }
        clearFocusMode()
        return if (elapsedMins >= 1) recordFocusSessionCompleted(elapsedMins) else null
    }

    fun startFocusMode(durationInMillis: Long) {
        val now = System.currentTimeMillis()
        focusModeStartedAt = now
        focusModeEndsAt = now + durationInMillis
        focusModeLastDuration = durationInMillis
    }

    fun clearFocusMode() {
        focusModeEndsAt = 0L
        focusModeStartedAt = 0L
    }

    fun isFocusModeActive(): Boolean {
        if (focusModeEndsAt == 0L) return false
        if (focusModeEndsAt <= System.currentTimeMillis()) {
            clearFocusMode()
            return false
        }
        return true
    }

    fun getFocusModeRemainingMillis(): Long {
        return if (isFocusModeActive()) focusModeEndsAt - System.currentTimeMillis() else 0L
    }

    // --- Cooldown ---

    var cooldownLastLaunchedPkg: String
        get() = prefs.getString(COOLDOWN_LAST_PKG, "") ?: ""
        set(value) = prefs.edit { putString(COOLDOWN_LAST_PKG, value) }

    private fun loadCooldownConfigsMap(): Map<String, AppCooldownConfig> {
        val json = prefs.getString(COOLDOWN_CONFIGS, "{}") ?: "{}"
        if (cachedCooldownConfigsRaw == json) {
            cachedCooldownConfigsMap?.let { return it }
        }
        val parsed = try {
            val obj = JSONObject(json)
            val result = LinkedHashMap<String, AppCooldownConfig>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val packageName = keys.next()
                val pkg = obj.optJSONObject(packageName) ?: continue
                result[packageName] = AppCooldownConfig(
                    packageName = packageName,
                    maxOpens = pkg.optInt("opens", 0),
                    maxDurationMinutes = pkg.optInt("duration", 0),
                    cooloffMinutes = pkg.optInt("cooloff", 30)
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
        cachedCooldownConfigsRaw = json
        cachedCooldownConfigsMap = parsed
        return parsed
    }

    fun getCooldownConfig(packageName: String): AppCooldownConfig? =
        loadCooldownConfigsMap()[packageName]

    fun setCooldownConfig(config: AppCooldownConfig) {
        val json = prefs.getString(COOLDOWN_CONFIGS, "{}") ?: "{}"
        val obj = try { JSONObject(json) } catch (_: Exception) { JSONObject() }
        obj.put(config.packageName, JSONObject().apply {
            put("opens", config.maxOpens)
            put("duration", config.maxDurationMinutes)
            put("cooloff", config.cooloffMinutes)
        })
        cachedCooldownConfigsRaw = null
        cachedCooldownConfigsMap = null
        prefs.edit { putString(COOLDOWN_CONFIGS, obj.toString()) }
    }

    fun removeCooldownConfig(packageName: String) {
        val json = prefs.getString(COOLDOWN_CONFIGS, "{}") ?: "{}"
        val obj = try { JSONObject(json) } catch (_: Exception) { JSONObject() }
        obj.remove(packageName)
        cachedCooldownConfigsRaw = null
        cachedCooldownConfigsMap = null
        prefs.edit { putString(COOLDOWN_CONFIGS, obj.toString()) }
    }

    fun getAllCooldownPackages(): Set<String> =
        loadCooldownConfigsMap().keys.toSet()

    fun getCooldownDailyUsage(packageName: String): AppCooldownManager.DailyUsage? {
        val key = COOLDOWN_DAILY_USAGE_PREFIX + packageName
        val json = prefs.getString(key, "") ?: ""
        if (json.isBlank()) return null
        return try {
            val obj = org.json.JSONObject(json)
            AppCooldownManager.DailyUsage(
                date = obj.getString("date"),
                packageName = packageName,
                openCount = obj.optInt("opens", 0),
                totalDurationMs = obj.optLong("duration", 0L),
                cooloffEndsAt = obj.optLong("cooloffEndsAt", 0L),
                lastLaunchTimeMs = obj.optLong("lastLaunch", 0L)
            )
        } catch (_: Exception) { null }
    }

    fun saveCooldownDailyUsage(packageName: String, usage: AppCooldownManager.DailyUsage) {
        val key = COOLDOWN_DAILY_USAGE_PREFIX + packageName
        val obj = org.json.JSONObject().apply {
            put("date", usage.date)
            put("opens", usage.openCount)
            put("duration", usage.totalDurationMs)
            put("cooloffEndsAt", usage.cooloffEndsAt)
            put("lastLaunch", usage.lastLaunchTimeMs)
        }
        prefs.edit { putString(key, obj.toString()) }
    }

    fun clearCooldownDailyUsage(packageName: String) {
        prefs.edit { remove(COOLDOWN_DAILY_USAGE_PREFIX + packageName) }
    }

    // --- Mindful Morning ---

    var mindfulMorningEnabled: Boolean
        get() = prefs.getBoolean(MINDFUL_MORNING_ENABLED, false)
        set(value) = prefs.edit { putBoolean(MINDFUL_MORNING_ENABLED, value) }

    var mindfulMorningDurationHours: Int
        get() = prefs.getInt(MINDFUL_MORNING_DURATION, 2)
        set(value) = prefs.edit { putInt(MINDFUL_MORNING_DURATION, value) }

    var mindfulMorningWakeHour: Int
        get() = prefs.getInt(MINDFUL_MORNING_WAKE_HOUR, 6)
        set(value) = prefs.edit { putInt(MINDFUL_MORNING_WAKE_HOUR, value) }

    var mindfulMorningWakeMinute: Int
        get() = prefs.getInt(MINDFUL_MORNING_WAKE_MINUTE, 0)
        set(value) = prefs.edit { putInt(MINDFUL_MORNING_WAKE_MINUTE, value) }

    var mindfulMorningHard: Boolean
        get() = prefs.getBoolean(MINDFUL_MORNING_HARD, false)
        set(value) = prefs.edit { putBoolean(MINDFUL_MORNING_HARD, value) }

    /**
     * App-wide 12h/24h preference (home clock, reminders, chime, prayer, etc.).
     * Defaults to the device clock setting. Key kept as [REMINDER_TIME_24H] for existing installs.
     */
    var timeFormat24h: Boolean
        get() = prefs.getBoolean(
            REMINDER_TIME_24H,
            android.text.format.DateFormat.is24HourFormat(appContext),
        )
        set(value) = prefs.edit { putBoolean(REMINDER_TIME_24H, value) }

    @Deprecated("Use timeFormat24h", ReplaceWith("timeFormat24h"))
    var reminderTime24h: Boolean
        get() = timeFormat24h
        set(value) {
            timeFormat24h = value
        }

    var prayerRollupJson: String
        get() = prefs.getString(PRAYER_ROLLUP_JSON, "").orEmpty()
        set(value) = prefs.edit { putString(PRAYER_ROLLUP_JSON, value) }

    var screenTimeRollupJson: String
        get() = prefs.getString(SCREEN_TIME_ROLLUP_JSON, "").orEmpty()
        set(value) = prefs.edit { putString(SCREEN_TIME_ROLLUP_JSON, value) }

    var prayerRollupMigrated: Boolean
        get() = prefs.getBoolean(PRAYER_ROLLUP_MIGRATED, false)
        set(value) = prefs.edit { putBoolean(PRAYER_ROLLUP_MIGRATED, value) }

    /** Account-linked trial start (ms). Used when signed in to prevent trial reset on reinstall. */
    var accountTrialStart: Long
        get() = getLongCompat(ACCOUNT_TRIAL_START, 0L)
        set(value) = prefs.edit { putLong(ACCOUNT_TRIAL_START, value) }

    var syncPayloadUpdatedAt: Long
        get() = getLongCompat(SYNC_PAYLOAD_UPDATED_AT, 0L)
        set(value) = prefs.edit { putLong(SYNC_PAYLOAD_UPDATED_AT, value) }

    var syncLastUploadAt: Long
        get() = getLongCompat(SYNC_LAST_UPLOAD_AT, 0L)
        set(value) = prefs.edit { putLong(SYNC_LAST_UPLOAD_AT, value) }

    /** Remote backup timestamp the user declined to restore (Keep / dismiss). */
    var syncDeclinedRemoteUpdatedAt: Long
        get() = getLongCompat(SYNC_DECLINED_REMOTE_UPDATED_AT, 0L)
        set(value) = prefs.edit { putLong(SYNC_DECLINED_REMOTE_UPDATED_AT, value) }

    /** Last time the Drive restore confirmation dialog was shown (monthly throttle). */
    var syncRestorePromptLastAt: Long
        get() = getLongCompat(SYNC_RESTORE_PROMPT_LAST_AT, 0L)
        set(value) = prefs.edit { putLong(SYNC_RESTORE_PROMPT_LAST_AT, value) }

    /** Skip sync-dirty callbacks while applying a cloud snapshot locally. */
    fun runWithoutSyncDirty(block: () -> Unit) {
        syncDirtySuppressDepth.incrementAndGet()
        try {
            block()
        } finally {
            syncDirtySuppressDepth.decrementAndGet()
        }
    }

    fun registerSyncDirtyListener(onDirty: () -> Unit): SharedPreferences.OnSharedPreferenceChangeListener {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (syncDirtySuppressDepth.get() > 0 || key in SYNC_DIRTY_EXCLUDED_KEYS) {
                return@OnSharedPreferenceChangeListener
            }
            onDirty()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    fun unregisterSyncDirtyListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val MAX_FOCUS_EARLY_EXITS_PER_DAY = 3
        private val syncDirtySuppressDepth = AtomicInteger(0)

        @Volatile
        private var cachedCooldownConfigsRaw: String? = null

        @Volatile
        private var cachedCooldownConfigsMap: Map<String, AppCooldownConfig>? = null

        private val SYNC_DIRTY_EXCLUDED_KEYS = setOf(
            "SYNC_PAYLOAD_UPDATED_AT",
            "SYNC_LAST_UPLOAD_AT",
            "SYNC_DECLINED_REMOTE_UPDATED_AT",
            "SYNC_RESTORE_PROMPT_LAST_AT",
            "PRO_USER",
            "PRO_PURCHASE_TOKEN",
            "SCREEN_TIME_LAST_UPDATED",
            "WEATHER_TEMPERATURE_TEXT",
            "WEATHER_CONDITION_TEXT",
            "WEATHER_PRECIPITATION_TEXT",
            "WEATHER_LAST_UPDATED",
            "PRAYER_NEXT_KEY",
            "PRAYER_NEXT_AT",
            "PRAYER_DISPLAY_TIME",
            "PRAYER_LAST_UPDATED",
            "RECENT_APPS",
            "LAUNCHER_RECREATE_TIMESTAMP",
            "WALLPAPER_PENDING_SYNC",
            "LAST_WALLPAPER_UPDATE_TIME",
            "PREMIUM_NUDGE_SHOWN",
            "FEATURE_NUDGE_SHOWN_IDS",
            "FEATURE_NUDGE_LAST_SHOWN",
            "FOREGROUND_ACTIVE_MILLIS",
            "TRIAL_REMINDER_15D",
            "TRIAL_REMINDER_7D",
            "TRIAL_REMINDER_3D",
            "TRIAL_REMINDER_2D",
            "TRIAL_REMINDER_LAST_MORNING",
            "TRIAL_REMINDER_LAST_EVENING",
            "TRIAL_REMINDER_LAST_END",
            "FREE_TIER_DEFAULTS_APPLIED",
        )

        /**
         * Optical size multipliers relative to Inter (cap=0.728, xH=0.546):
         * - Outfit (cap=0.694, xH=0.475): 1.10f balances x-height (-4.2%) and cap-height (+4.8%).
         * - Lora (cap=0.700, xH=0.500): 1.06f balances x-height (-2.9%) and cap-height (+1.9%).
         * - System / Roboto (cap=0.711, xH=0.528): 1.03f matches both within ~0.5%.
         * - Plus Jakarta Sans (cap=0.745, xH=0.536): 1.00f already matches Inter optically.
         */
        fun opticalScaleForFont(fontKey: String): Float = when (fontKey) {
            "outfit" -> 1.10f
            "lora" -> 1.06f
            "system" -> 1.03f
            "jakarta" -> 1.00f
            else -> 1.00f
        }

        fun effectiveFontScale(userTextSizeScale: Float, fontKey: String): Float =
            (userTextSizeScale * opticalScaleForFont(fontKey)).coerceIn(0.5f, 2.2f)
    }
}
