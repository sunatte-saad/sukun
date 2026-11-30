package sukun.minimalist.app.launcher.com.data

object Constants {

    object Key {
        const val FLAG = "flag"
        const val RENAME = "rename"
    }

    object Dialog {
        const val ABOUT = "ABOUT"
        const val WALLPAPER = "WALLPAPER"
        const val REVIEW = "REVIEW"
        const val RATE = "RATE"
        const val SHARE = "SHARE"
        const val HIDDEN = "HIDDEN"
        const val KEYBOARD = "KEYBOARD"
        const val DIGITAL_WELLBEING = "DIGITAL_WELLBEING"
        const val PRAYER_MARKED = "PRAYER_MARKED"
        const val FEATURE_NUDGE_FOCUS = "FEATURE_NUDGE_FOCUS"
        const val FEATURE_NUDGE_PRAYER = "FEATURE_NUDGE_PRAYER"
        const val FEATURE_NUDGE_WEATHER = "FEATURE_NUDGE_WEATHER"
        const val FEATURE_NUDGE_SCREEN_TIME = "FEATURE_NUDGE_SCREEN_TIME"
        const val FEATURE_NUDGE_SIGN_IN = "FEATURE_NUDGE_SIGN_IN"
    }

    object UserState {
        const val START = "START"
        const val WALLPAPER = "WALLPAPER"
        const val REVIEW = "REVIEW"
        const val RATE = "RATE"
        const val SHARE = "SHARE"
    }

    object DateTime {
        const val OFF = 0
        const val ON = 1
        const val DATE_ONLY = 2

        fun isTimeVisible(dateTimeVisibility: Int): Boolean {
            return dateTimeVisibility == ON
        }

        fun isDateVisible(dateTimeVisibility: Int): Boolean {
            return dateTimeVisibility == ON || dateTimeVisibility == DATE_ONLY
        }
    }

    object ClockStyle {
        const val STANDARD = "standard"
        const val DAY_RING = "day_ring"
        const val GLASS_HOUR = "glass_hour"
        const val STACKED = "stacked"
        const val ANALOG = "analog"
    }

    object SwipeDownAction {
        const val SEARCH = 1
        const val NOTIFICATIONS = 2
    }

    object WeatherSource {
        const val MANUAL = "manual"
        const val DEVICE = "device"
        const val GOOGLE = "google"
    }

    object PrayerSource {
        const val MANUAL = "manual"
        const val DEVICE = "device"
        const val GOOGLE = "google"
    }

    object WeatherUnit {
        const val CELSIUS = "celsius"
        const val FAHRENHEIT = "fahrenheit"
    }

    object Prayer {
        const val FAJR = "fajr"
        const val DHUHR = "dhuhr"
        const val ASR = "asr"
        const val MAGHRIB = "maghrib"
        const val ISHA = "isha"
        val ALL = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
        const val DISPLAY_STALE_MINUTES = 30
        const val REMINDER_WINDOW_MILLIS = 600000L
        const val NOTIFICATION_CHANNEL_ID = "prayer_reminders"
        const val NOTIFICATION_ID = 3011
        const val MARK_NOTIFICATION_ID = 3012
        const val MARK_REQUEST_CODE = 6402
        const val REMINDER_REQUEST_CODE = 6401
    }

    object PrayerCalc {
        const val METHOD = "muslim_world_league"
        const val MADHAB = "shafi"
    }

    object AzanSound {
        const val OFF = "off"
        const val MAKKAH = "makkah"
        const val MARYLEBONE = "marylebone"
        const val CUSTOM = "custom"
    }

    object FocusModeDuration {
        const val FIFTEEN_MIN = 900000L
        const val THIRTY_MIN = 1800000L
        const val ONE_HOUR = 3600000L
        const val TWO_HOURS = 7200000L
    }

    object DoubleTapAction {
        const val OFF = "off"
        const val LOCK = "lock"
        const val FOCUS = "focus"
    }

    object CharacterIndicator {
        const val SHOW = 102
        const val HIDE = 101
    }

    val CLOCK_APP_PACKAGES = arrayOf(
        "com.google.android.deskclock", //Google Clock
        "com.sec.android.app.clockpackage", //Samsung Clock
        "com.oneplus.deskclock", //OnePlus Clock
        "com.miui.clock", //Xiaomi Clock
    )

    const val WALL_TYPE_LIGHT = "light"
    const val WALL_TYPE_DARK = "dark"

    /** Premium: switch light/dark from ambient light sensor (stored in prefs, not AppCompat mode). */
    const val THEME_MODE_AMBIENT_LIGHT = 3

    /** One-time in-app product ID — must match Google Play Console exactly. */
    const val PREMIUM_PRODUCT_ID = "sukun_premium"

    const val FLAG_LAUNCH_APP = 100
    const val FLAG_HIDDEN_APPS = 101

    const val FLAG_SET_HOME_APP_1 = 1
    const val FLAG_SET_HOME_APP_2 = 2
    const val FLAG_SET_HOME_APP_3 = 3
    const val FLAG_SET_HOME_APP_4 = 4
    const val FLAG_SET_HOME_APP_5 = 5
    const val FLAG_SET_HOME_APP_6 = 6
    const val FLAG_SET_HOME_APP_7 = 7
    const val FLAG_SET_HOME_APP_8 = 8

    const val FLAG_SET_SWIPE_LEFT_APP = 11
    const val FLAG_SET_SWIPE_RIGHT_APP = 12
    const val FLAG_SET_CLOCK_APP = 13
    const val FLAG_SET_CALENDAR_APP = 14
    const val FLAG_SET_SCREEN_TIME_APP = 15

    const val REQUEST_CODE_ENABLE_ADMIN = 666
    const val REQUEST_CODE_LAUNCHER_SELECTOR = 678

    const val HINT_RATE_US = 15

    const val LONG_PRESS_DELAY_MS = 500L
    const val ONE_DAY_IN_MILLIS = 86400000L
    const val PREMIUM_TRIAL_DAYS = 30
    const val PREMIUM_TRIAL_DURATION_MS = PREMIUM_TRIAL_DAYS * ONE_DAY_IN_MILLIS
    const val ONE_HOUR_IN_MILLIS = 3600000L
    const val ONE_MINUTE_IN_MILLIS = 60000L
    const val MIN_CUSTOM_FOCUS_MINUTES = 1L
    const val MAX_CUSTOM_FOCUS_MINUTES = 1440L
    const val DEFAULT_DAY_START_HOUR = 6
    const val DEFAULT_DAY_END_HOUR = 22

    /** In-app trial-ending reminder schedule. Replaces the old single 15-day nudge. */
    object TrialReminder {
        const val DAYS_15 = 15
        const val DAYS_7 = 7
        const val DAYS_3 = 3
        const val DAYS_2 = 2
        /** Morning last-day slot (~8:00). Day-start (6) is too early for a reminder. */
        const val MORNING_HOUR = 8
        const val EVENING_HOUR = 18
        const val DAY_END_HOUR = DEFAULT_DAY_END_HOUR
        const val LAST_END_REMAINING_MS = 3 * ONE_HOUR_IN_MILLIS
    }

    const val MIN_ANIM_REFRESH_RATE = 30f

    const val URL_DOUBLE_TAP = ""
    const val URL_SUKUN_PLAY_STORE = ""
    const val URL_WALLPAPER_BASE =
        "https://raw.githubusercontent.com/Samia14/WallPapers-And-Media/main/wallpapers/"
    const val URL_AZAN_BASE =
        "https://raw.githubusercontent.com/Samia14/WallPapers-And-Media/main/azan/"
    const val WALLPAPER_NUMBER_MIN = 1
    const val WALLPAPER_NUMBER_MAX = 30
    const val WALLPAPER_DEFAULT_NUMBER = 1
    const val URL_DUCK_SEARCH = "https://duck.co/?q="
    const val URL_GOOGLE_WEATHER = "https://www.google.com/search?q=weather"
    const val URL_WEATHER_GEOCODING = "https://geocoding-api.open-meteo.com/v1/search"
    const val URL_WEATHER_FORECAST = "https://api.open-meteo.com/v1/forecast"
    const val URL_IP_GEOLOCATION = "https://ipwho.is/"
    const val URL_IP_GEOLOCATION_FALLBACK = "https://ipapi.co/json/"
    const val IP_GEOLOCATION_TIMEOUT_MS = 4_000

    const val DIGITAL_WELLBEING_PACKAGE_NAME = "com.google.android.apps.wellbeing"
    const val DIGITAL_WELLBEING_ACTIVITY = "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity"
    const val DIGITAL_WELLBEING_SAMSUNG_PACKAGE_NAME = "com.samsung.android.forest"
    const val DIGITAL_WELLBEING_SAMSUNG_ACTIVITY = "com.samsung.android.forest.launcher.LauncherActivity"
    const val WALLPAPER_WORKER_NAME = "WALLPAPER_WORKER_NAME"
    const val WALLPAPER_REFRESH_NOW_WORKER_NAME = "WALLPAPER_REFRESH_NOW_WORKER_NAME"
    const val WALLPAPER_SYNC_WORKER_NAME = "WALLPAPER_SYNC_WORKER_NAME"
    const val AZAN_DOWNLOAD_WORKER_NAME = "AZAN_DOWNLOAD_WORKER_NAME"
    const val WEATHER_WORKER_NAME = "WEATHER_WORKER_NAME"
    const val WEATHER_REFRESH_HOURS = 4L
    const val WEATHER_STALE_MINUTES = 30
    
    // Web OAuth client (client_type 3) from app/google-services.json — project sukun-a8573
    const val GOOGLE_WEB_CLIENT_ID = "838044909721-3sapbfnisc2qr5c4oc9rvt43fms1nc3i.apps.googleusercontent.com"
    object HourlyChime {
        const val DEFAULT_START_HOUR = 8
        const val DEFAULT_END_HOUR = 22
        const val ACTION = "sukun.minimalist.app.launcher.com.HOURLY_CHIME"
        const val REQUEST_CODE = 7501
        const val NOTIFICATION_CHANNEL_ID = "hourly_chime_silent"
        const val NOTIFICATION_ID = 7502
    }

    object ChimeSound {
        const val BUNDLED = "bundled"
        const val DEFAULT = "default"
        const val CUSTOM = "custom"
    }

    object ChimeStyle {
        const val AUTO = "auto"
        const val SOUND = "sound"
        const val VIBRATE = "vibrate"
        const val SILENT_NOTIFICATION = "silent"
        const val FLASH = "flash"
    }

    object Reminder {
        const val NOTIFICATION_CHANNEL_ID = "custom_reminders"
        const val ACTION = "sukun.minimalist.app.launcher.com.REMINDER_FIRE"
        const val ACTION_DONE = "sukun.minimalist.app.launcher.com.REMINDER_DONE"
        const val EXTRA_ID = "extra_reminder_id"
        const val EXTRA_TITLE = "extra_reminder_title"
        const val EXTRA_MESSAGE = "extra_reminder_message"
        const val BASE_REQUEST_CODE = 9000
        const val BASE_NOTIFICATION_ID = 9000
        const val BASE_DONE_REQUEST_CODE = 10000
    }

    const val PRAYER_REMINDER_ACTION = "sukun.minimalist.app.launcher.com.PRAYER_REMINDER"
    const val PRAYER_MARK_ACTION = "sukun.minimalist.app.launcher.com.PRAYER_MARK"
    const val PRAYER_BOOT_ACTION = "sukun.minimalist.app.launcher.com.PRAYER_BOOT"
    const val PRAYER_STOP_ACTION = "sukun.minimalist.app.launcher.com.PRAYER_STOP"
    const val EXTRA_PRAYER_KEY = "extra_prayer_key"
    const val EXTRA_PRAYER_TIME_MILLIS = "extra_prayer_time_millis"
    const val EXTRA_PRAYER_LABEL = "extra_prayer_label"

    const val DEFERRED_LOCATION_PROMPT_DAYS = 5
    /** Foreground time in Sukun before each reminder, in order. */
    const val FEATURE_NUDGE_FOCUS_MILLIS = 15 * ONE_MINUTE_IN_MILLIS
    const val FEATURE_NUDGE_PRAYER_MILLIS = 45 * ONE_MINUTE_IN_MILLIS
    const val FEATURE_NUDGE_WEATHER_MILLIS = 2 * ONE_HOUR_IN_MILLIS
    const val FEATURE_NUDGE_SCREEN_TIME_MILLIS = 4 * ONE_HOUR_IN_MILLIS
    const val FEATURE_NUDGE_SIGN_IN_MILLIS = 6 * ONE_HOUR_IN_MILLIS
    const val FEATURE_NUDGE_GAP_DAYS = 1

    const val MAX_HOME_APPS_SMALL = 7
    const val MAX_HOME_APPS_MEDIUM = 6
    const val MAX_HOME_APPS_LARGE = 5
    const val TEXT_SIZE_SMALL_MAX_SCALE = 1.06f
    const val TEXT_SIZE_MEDIUM_MAX_SCALE = 1.20f
}
