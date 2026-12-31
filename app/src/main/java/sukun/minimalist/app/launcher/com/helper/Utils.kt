package sukun.minimalist.app.launcher.com.helper

import android.annotation.SuppressLint
import android.app.Activity
import android.app.SearchManager
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.location.Geocoder
import android.graphics.Point
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import android.view.animation.LinearInterpolator
import android.widget.Toast
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import sukun.minimalist.app.launcher.com.BuildConfig
import sukun.minimalist.app.launcher.com.MainActivity
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.AppModel
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.data.WeatherData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.sqrt

internal data class WeatherLocationResult(
    val label: String,
    val latitude: String,
    val longitude: String,
)

private const val NETWORK_TIMEOUT_MS = 10_000
private const val LOCATION_MAX_AGE_MS = 15 * 60 * 1000L
private const val LOCATION_FETCH_TIMEOUT_MS = 12_000L

fun Context.isNetworkAvailable(): Boolean {
    val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private var activeToastRef: java.lang.ref.WeakReference<Toast>? = null
private val toastMainHandler = android.os.Handler(Looper.getMainLooper())

fun Context.showToast(message: String?, duration: Int = Toast.LENGTH_SHORT) {
    if (message.isNullOrBlank()) return
    val appCtx = applicationContext ?: this
    val showRunnable = Runnable {
        activeToastRef?.get()?.cancel()
        val toast = Toast.makeText(appCtx, message, duration)
        activeToastRef = java.lang.ref.WeakReference(toast)
        toast.show()
    }
    if (Looper.myLooper() == Looper.getMainLooper()) {
        showRunnable.run()
    } else {
        toastMainHandler.post(showRunnable)
    }
}

fun Context.showToast(stringResource: Int, duration: Int = Toast.LENGTH_SHORT) {
    showToast(getString(stringResource), duration)
}

suspend fun getAppsList(
    context: Context,
    prefs: Prefs,
    includeRegularApps: Boolean = true,
    includeHiddenApps: Boolean = false,
): MutableList<AppModel> {
    return withContext(Dispatchers.IO) {
        val appList: MutableList<AppModel> = mutableListOf()

        try {
            if (!prefs.hiddenAppsUpdated) upgradeHiddenApps(prefs)
            val hiddenApps = prefs.hiddenApps

            val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
            val launcherApps =
                context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val collator = Collator.getInstance()

            for (profile in userManager.userProfiles) {
                if (isPrivateSpaceProfile(context, profile)) continue
                val activitiesByPackage = LinkedHashMap<String, MutableList<LauncherActivityInfo>>()
                for (activity in launcherApps.getActivityList(null, profile)) {
                    val packageName = activity.applicationInfo.packageName
                    if (packageName == BuildConfig.APPLICATION_ID) continue
                    activitiesByPackage.getOrPut(packageName) { mutableListOf() }.add(activity)
                }
                for ((packageName, activities) in activitiesByPackage) {
                    val app = selectLauncherActivity(context, packageName, activities)
                    val appLabelShown = prefs.getAppRenameLabel(packageName, profile)
                        .ifBlank { app.label.toString() }
                    val appModel = AppModel.App(
                        appLabel = appLabelShown,
                        key = collator.getCollationKey(app.label.toString()),
                        appPackage = packageName,
                        activityClassName = app.componentName.className,
                        isNew = (System.currentTimeMillis() - app.firstInstallTime) < Constants.ONE_HOUR_IN_MILLIS,
                        user = profile
                    )

                    // is this a hidden app?
                    if (hiddenApps.contains(packageName + "|" + profile.toString())) {
                        if (includeHiddenApps) {
                            appList.add(appModel)
                        }
                    } else if (includeRegularApps) {
                        appList.add(appModel)
                    }
                }
            }

            // Add shortcuts if we're getting regular apps
            if (includeRegularApps && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val pinned = try {
                    getPinnedShortcuts(context, prefs, collator)
                } catch (e: Exception) {
                    emptyList()
                }
                appList.addAll(pinned)
            }

            appList.sortWith(compareBy(collator) { it.appLabel })
        } catch (e: Exception) {
            e.printStackTrace()
        }
        appList
    }
}

/**
 * One launcher row per package. Keeps the activity [PackageManager.getLaunchIntentForPackage]
 * resolves (ACTION_MAIN + CATEGORY_LAUNCHER). Extra alias activities are dropped.
 */
private fun selectLauncherActivity(
    context: Context,
    packageName: String,
    activities: List<LauncherActivityInfo>,
): LauncherActivityInfo {
    if (activities.size == 1) return activities.first()
    val preferredClass = try {
        context.packageManager.getLaunchIntentForPackage(packageName)?.component?.className
    } catch (_: Exception) {
        null
    }
    if (!preferredClass.isNullOrBlank()) {
        activities.firstOrNull { it.componentName.className == preferredClass }?.let { return it }
    }
    return activities.first()
}

@RequiresApi(Build.VERSION_CODES.O)
private suspend fun getPinnedShortcuts(
    context: Context,
    prefs: Prefs,
    collator: Collator,
): List<AppModel.PinnedShortcut> =
    withContext(Dispatchers.IO) {
        val pinnedShortcuts = mutableListOf<AppModel.PinnedShortcut>()
        val shortcuts = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        if (shortcuts?.hasShortcutHostPermission() == true) {
            val query = LauncherApps.ShortcutQuery().apply {
                setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            }
            shortcuts.profiles.forEach { profile ->
                if (isPrivateSpaceProfile(context, profile)) return@forEach
                try {
                    shortcuts.getShortcuts(query, profile)?.forEach { shortcut ->
                        if (shortcut.isPinned && pinnedShortcuts.none { it.shortcutId == shortcut.id }) {
                            val label = prefs.getAppRenameLabel(shortcut.id)
                                .takeIf { it.isNotBlank() }
                                ?: shortcut.shortLabel?.toString()
                                ?: shortcut.longLabel?.toString().orEmpty()
                            pinnedShortcuts.add(
                                AppModel.PinnedShortcut(
                                    appLabel = label,
                                    key = collator.getCollationKey(label),
                                    appPackage = shortcut.`package`,
                                    shortcutId = shortcut.id,
                                    isNew = false,
                                    user = profile
                                )
                            )
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        pinnedShortcuts
    }

// This is to ensure backward compatibility with older app versions
// which did not support multiple user profiles
private fun upgradeHiddenApps(prefs: Prefs) {
    val hiddenAppsSet = prefs.hiddenApps
    val newHiddenAppsSet = mutableSetOf<String>()
    for (hiddenPackage in hiddenAppsSet) {
        if (hiddenPackage.contains("|")) newHiddenAppsSet.add(hiddenPackage)
        else newHiddenAppsSet.add(hiddenPackage + "|" + android.os.Process.myUserHandle().toString())
    }
    prefs.hiddenApps = newHiddenAppsSet
    prefs.hiddenAppsUpdated = true
}

fun isPackageInstalled(context: Context, packageName: String, userString: String): Boolean {
    val launcher = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val activityInfo = launcher.getActivityList(packageName, getUserHandleFromString(context, userString))
    if (activityInfo.isNotEmpty()) return true
    return false
}

fun isPrivateSpaceProfile(context: Context, userHandle: UserHandle): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
    return try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        launcherApps.getLauncherUserInfo(userHandle)?.userType == "android.os.usertype.profile.PRIVATE"
    } catch (e: Exception) {
        false
    }
}

fun isPrivateSpaceLocked(context: Context, userHandle: UserHandle): Boolean {
    return try {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        userManager.isQuietModeEnabled(userHandle)
    } catch (e: Exception) {
        true
    }
}

fun getPrivateSpaceUserHandle(context: Context): UserHandle? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    for (profile in userManager.userProfiles) {
        if (isPrivateSpaceProfile(context, profile)) return profile
    }
    return null
}

suspend fun getPrivateSpaceApps(
    context: Context,
    prefs: Prefs,
): MutableList<AppModel> {
    return withContext(Dispatchers.IO) {
        val appList: MutableList<AppModel> = mutableListOf()
        try {
            val privateSpaceHandle = getPrivateSpaceUserHandle(context) ?: return@withContext appList
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val collator = Collator.getInstance()

            val activitiesByPackage = LinkedHashMap<String, MutableList<LauncherActivityInfo>>()
            for (activity in launcherApps.getActivityList(null, privateSpaceHandle)) {
                val packageName = activity.applicationInfo.packageName
                if (packageName == BuildConfig.APPLICATION_ID) continue
                activitiesByPackage.getOrPut(packageName) { mutableListOf() }.add(activity)
            }
            for ((packageName, activities) in activitiesByPackage) {
                val app = selectLauncherActivity(context, packageName, activities)
                val appLabelShown = prefs.getAppRenameLabel(packageName, privateSpaceHandle)
                    .ifBlank { app.label.toString() }
                appList.add(
                    AppModel.App(
                        appLabel = appLabelShown,
                        key = collator.getCollationKey(app.label.toString()),
                        appPackage = packageName,
                        activityClassName = app.componentName.className,
                        isNew = false,
                        user = privateSpaceHandle
                    )
                )
            }
            appList.sortWith(compareBy(collator) { it.appLabel })
        } catch (e: Exception) {
            e.printStackTrace()
        }
        appList
    }
}

fun getUserHandleFromString(context: Context, userHandleString: String): UserHandle {
    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    for (userHandle in userManager.userProfiles) {
        if (userHandle.toString() == userHandleString) {
            return userHandle
        }
    }
    return android.os.Process.myUserHandle()
}

fun isSukunDefault(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
        return try {
            roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        } catch (e: Exception) {
            Log.w("Sukun", "Failed to check home role", e)
            false
        }
    }
    val component = context.getDefaultLauncherComponentName()
    return component?.packageName == BuildConfig.APPLICATION_ID
        && component.className == MainActivity::class.java.name
}

fun getDefaultLauncherPackage(context: Context): String {
    val intent = Intent()
    intent.action = Intent.ACTION_MAIN
    intent.addCategory(Intent.CATEGORY_HOME)
    val result = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    return if (result?.activityInfo != null) {
        result.activityInfo.packageName
    } else "android"
}

/** Boosts window brightness in light theme so home/settings text stays readable. */
private const val LIGHT_THEME_SCREEN_BRIGHTNESS = 0.95f

fun Activity.applyLauncherBrightnessForTheme() {
    clearLauncherBrightnessOverride()
}

fun Activity.clearLauncherBrightnessOverride() {
    val layoutParams = window.attributes
    if (layoutParams.screenBrightness != BRIGHTNESS_OVERRIDE_NONE) {
        layoutParams.screenBrightness = BRIGHTNESS_OVERRIDE_NONE
        window.attributes = layoutParams
    }
}

fun Drawable.asGreyscale(): Drawable {
    val copy = constantState?.newDrawable()?.mutate() ?: mutate()
    copy.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    return copy
}

fun setPlainWallpaperByTheme(context: Context, appTheme: Int) {
    when (appTheme) {
        AppCompatDelegate.MODE_NIGHT_YES -> setPlainWallpaper(context, android.R.color.black)
        AppCompatDelegate.MODE_NIGHT_NO -> setPlainWallpaper(context, android.R.color.white)
        sukun.minimalist.app.launcher.com.data.Constants.THEME_MODE_AMBIENT_LIGHT -> {
            val dark = Prefs(context).ambientThemeDark
            val color = if (dark) android.R.color.black else android.R.color.white
            setPlainWallpaper(context, color)
        }
        else -> {
            val color = if (context.isDarkThemeOn()) android.R.color.black else android.R.color.white
            setPlainWallpaper(context, color)
        }
    }
}

fun setPlainWallpaper(context: Context, color: Int) {
    val appContext = context.applicationContext
    val resolvedColor = context.getColor(color)
    val applyWallpaper = {
        var bitmap: Bitmap? = null
        try {
            bitmap = createBitmap(64, 64)
            bitmap.eraseColor(resolvedColor)
            val manager = WallpaperManager.getInstance(appContext)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                manager.setBitmap(
                    bitmap,
                    null,
                    false,
                    WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
                )
            } else {
                manager.setBitmap(bitmap)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            bitmap?.recycle()
        }
    }
    if (Looper.myLooper() == Looper.getMainLooper()) {
        CoroutineScope(Dispatchers.IO).launch { applyWallpaper() }
    } else {
        applyWallpaper()
    }
}

fun getChangedAppTheme(context: Context, currentAppTheme: Int): Int {
    return when (currentAppTheme) {
        AppCompatDelegate.MODE_NIGHT_YES -> AppCompatDelegate.MODE_NIGHT_NO
        AppCompatDelegate.MODE_NIGHT_NO -> AppCompatDelegate.MODE_NIGHT_YES
        sukun.minimalist.app.launcher.com.data.Constants.THEME_MODE_AMBIENT_LIGHT -> {
            val prefs = Prefs(context)
            prefs.ambientThemeDark = !prefs.ambientThemeDark
            sukun.minimalist.app.launcher.com.data.Constants.THEME_MODE_AMBIENT_LIGHT
        }
        else -> {
            if (context.isDarkThemeOn())
                AppCompatDelegate.MODE_NIGHT_NO
            else AppCompatDelegate.MODE_NIGHT_YES
        }
    }
}

fun openAppInfo(context: Context, userHandle: UserHandle, packageName: String) {
    val launcher = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val intent: Intent? = context.packageManager.getLaunchIntentForPackage(packageName)

    intent?.let {
        launcher.startAppDetailsActivity(intent.component, userHandle, null, null)
    } ?: context.showToast(context.getString(R.string.unable_to_open_app))
}

suspend fun getBitmapFromURL(src: String?, reqWidth: Int = 1440, reqHeight: Int = 3200): Bitmap? {
    if (src.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(src)
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.doInput = true
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) SukunLauncher/2.0")
            connection.setRequestProperty("Accept", "image/*,*/*;q=0.8")
            connection.connect()
            if (connection.responseCode !in 200..299) return@withContext null

            val bytes = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                val maxBytes = 18 * 1024 * 1024
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) return@withContext null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while ((bounds.outWidth / (sampleSize * 2)) >= reqWidth &&
                (bounds.outHeight / (sampleSize * 2)) >= reqHeight
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        } finally {
            connection?.disconnect()
        }
    }
}

suspend fun getRandomLocalWallpaperAsset(context: Context, currentWallpaperKey: String?): Pair<String, String>? {
    return withContext(Dispatchers.IO) {
        val imageFiles = context.assets.list("")
            .orEmpty()
            .map { fileName -> fileName to fileName.lowercase(Locale.ENGLISH) }
            .filter { (_, normalizedName) ->
                normalizedName.endsWith(".jpg") ||
                        normalizedName.endsWith(".jpeg") ||
                        normalizedName.endsWith(".png") ||
                        normalizedName.endsWith(".webp")
            }
        if (imageFiles.isEmpty()) return@withContext null

        val selectableFiles = imageFiles
            .filter { (_, normalizedName) -> LOCAL_WALLPAPER_PREFIX + normalizedName != currentWallpaperKey }
            .ifEmpty { imageFiles }
        val selected = selectableFiles.random()
        selected.first to LOCAL_WALLPAPER_PREFIX + selected.second
    }
}

suspend fun setWallpaperFromAsset(appContext: Context, assetName: String, darkWallpaper: Boolean): Boolean {
    val originalImageBitmap = withContext(Dispatchers.IO) {
        try {
            appContext.assets.open(assetName).use { inputStream ->
                BitmapFactory.decodeStream(inputStream)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    } ?: return false
    return setWallpaperBitmap(appContext, originalImageBitmap, darkWallpaper)
}

suspend fun getWallpaperBitmap(originalImage: Bitmap, width: Int, height: Int): Bitmap {
    return withContext(Dispatchers.IO) {

        val background = createBitmap(width, height)

        val originalWidth: Float = originalImage.width.toFloat()
        val originalHeight: Float = originalImage.height.toFloat()

        val canvas = Canvas(background)
        val heightScale: Float = height / originalHeight
        val widthScale: Float = width / originalWidth
        val scale = maxOf(heightScale, widthScale)

        val (xTranslation, yTranslation) = if (heightScale > widthScale)
            Pair((width - originalWidth * heightScale) / 2.0f, 0f)
        else
            Pair(0f, (height - originalHeight * widthScale) / 2.0f)

        val transformation = Matrix()
        transformation.postTranslate(xTranslation, yTranslation)
        transformation.preScale(scale, scale)

        val paint = Paint()
        paint.isFilterBitmap = true
        canvas.drawBitmap(originalImage, transformation, paint)

        background
    }
}

suspend fun setWallpaper(appContext: Context, url: String, darkWallpaper: Boolean): Boolean {
    val (rawW, rawH) = getScreenDimensions(appContext)
    val (targetW, targetH) = if (!isTablet(appContext) && rawW > rawH) Pair(rawH, rawW) else Pair(rawW, rawH)
    val originalImageBitmap = getBitmapFromURL(url, targetW.coerceAtLeast(1080), targetH.coerceAtLeast(1920))
        ?: return false
    return setWallpaperBitmap(appContext, originalImageBitmap, darkWallpaper)
}

private suspend fun setWallpaperBitmap(appContext: Context, originalImageBitmap: Bitmap, darkWallpaper: Boolean): Boolean {
    return withContext(Dispatchers.IO) {
        var scaledBitmap: Bitmap? = null
        var readableBitmap: Bitmap? = null
        try {
            val wallpaperManager = WallpaperManager.getInstance(appContext)
            val (rawW, rawH) = getScreenDimensions(appContext)
            val (width, height) = if (!isTablet(appContext) && rawW > rawH) {
                Pair(rawH, rawW)
            } else {
                Pair(rawW, rawH)
            }
            if (width <= 0 || height <= 0) return@withContext false
            scaledBitmap = getWallpaperBitmap(originalImageBitmap, width, height)
            if (!originalImageBitmap.isRecycled) originalImageBitmap.recycle()
            readableBitmap = enhanceWallpaperReadability(scaledBitmap, darkWallpaper)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                wallpaperManager.setBitmap(
                    readableBitmap,
                    null,
                    false,
                    WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
                )
            } else {
                wallpaperManager.setBitmap(readableBitmap)
            }
            true
        } catch (t: Throwable) {
            t.printStackTrace()
            false
        } finally {
            try {
                if (!originalImageBitmap.isRecycled) originalImageBitmap.recycle()
                if (scaledBitmap != null && !scaledBitmap.isRecycled) scaledBitmap.recycle()
                if (readableBitmap != null && readableBitmap != scaledBitmap && !readableBitmap.isRecycled) {
                    readableBitmap.recycle()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

private const val LOCAL_WALLPAPER_PREFIX = "local:"

private fun enhanceWallpaperReadability(bitmap: Bitmap, darkWallpaper: Boolean): Bitmap {
    val mutableBitmap = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(mutableBitmap)

    // Apply a global scrim so app text stays legible on noisy backgrounds.
    val globalOverlay = if (darkWallpaper) {
        Color.argb(72, 0, 0, 0)
    } else {
        Color.argb(84, 255, 255, 255)
    }
    canvas.drawColor(globalOverlay)

    // Strengthen contrast in the top area where time/date are displayed.
    val topHeight = (mutableBitmap.height * 0.45f).toInt().coerceAtLeast(1)
    val gradient = LinearGradient(
        0f,
        0f,
        0f,
        topHeight.toFloat(),
        if (darkWallpaper) Color.argb(110, 0, 0, 0) else Color.argb(124, 255, 255, 255),
        Color.TRANSPARENT,
        Shader.TileMode.CLAMP
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gradient }
    canvas.drawRect(0f, 0f, mutableBitmap.width.toFloat(), topHeight.toFloat(), paint)

    return mutableBitmap
}

fun getScreenDimensions(context: Context): Pair<Int, Int> {
    val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = windowManager.maximumWindowMetrics.bounds
        return Pair(bounds.width(), bounds.height())
    }
    val point = Point()
    @Suppress("DEPRECATION")
    windowManager.defaultDisplay.getRealSize(point)
    return Pair(point.x, point.y)
}

fun buildWallpaperUrl(number: Int): String =
    "${Constants.URL_WALLPAPER_BASE}${number}.jpg"

fun getDefaultWallpaperUrl(): String =
    buildWallpaperUrl(Constants.WALLPAPER_DEFAULT_NUMBER)

fun getWallpaperNumberFromUrl(url: String): Int? {
    val match = Regex("(\\d+)\\.jpg").find(url) ?: return null
    return match.groupValues[1].toIntOrNull()
}

fun getRandomWallpaperUrl(currentWallpaperUrl: String?): String {
    val currentNumber = currentWallpaperUrl?.let(::getWallpaperNumberFromUrl)
    val available = (Constants.WALLPAPER_NUMBER_MIN..Constants.WALLPAPER_NUMBER_MAX)
        .filter { it != currentNumber }
    val number = if (available.isNotEmpty()) {
        available.random()
    } else {
        (Constants.WALLPAPER_NUMBER_MIN..Constants.WALLPAPER_NUMBER_MAX).random()
    }
    return buildWallpaperUrl(number)
}

/**
 * Fetches prioritized high-resolution, calm minimalist portrait wallpaper URLs from free
 * keyless APIs:
 * 1. Wallhaven public API (portrait minimalist nature/architecture, single clean tag query)
 * 2. Bing UHD Photo of the Day archive (last 8 days, preferring 1080x1920 & UHD)
 * 3. Built-in curated static wallpaper pool fallback
 */
suspend fun fetchHighQualityWallpaperCandidates(
    darkTheme: Boolean,
    currentWallpaperUrl: String?,
): List<String> = withContext(Dispatchers.IO) {
    val out = LinkedHashSet<String>()

    // 1. Wallhaven public API (no API key required, SFW purity=100, portrait ratios)
    try {
        val queries = if (darkTheme) {
            listOf("dark+minimalist", "night+mountains", "minimalist+dark", "dark+nature", "minimal+night")
        } else {
            listOf("minimalist+nature", "calm+landscape", "minimal+architecture", "pastel+minimal", "serene+mountains")
        }
        val query = queries.random()
        val page = (1..3).random()
        val url = "https://wallhaven.cc/api/v1/search?q=$query&categories=100&purity=100&ratios=portrait&sorting=toplist&topRange=1y&page=$page"
        val json = getJsonObject(url, timeoutMs = 12_000)
        val data = json?.optJSONArray("data")
        if (data != null && data.length() > 0) {
            val wallhavenPool = mutableListOf<String>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val fileSize = item.optLong("file_size", 0L)
                // Prefer crisp images under 8 MB so mobile downloads are fast and reliable
                if (fileSize > 8 * 1024 * 1024L) continue
                val path = item.optString("path").orEmpty()
                if (path.startsWith("https://") && path != currentWallpaperUrl) {
                    wallhavenPool.add(path)
                }
            }
            wallhavenPool.shuffled().take(3).forEach { out.add(it) }
        }
    } catch (_: Exception) {
    }

    // 2. Bing Photo of the Day (free UHD photography, last 8 days)
    try {
        val bingJson = getJsonObject(
            "https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=en-US",
            timeoutMs = 12_000,
        )
        val images = bingJson?.optJSONArray("images")
        if (images != null && images.length() > 0) {
            val bingPool = mutableListOf<String>()
            for (i in 0 until images.length()) {
                val urlBase = images.optJSONObject(i)?.optString("urlbase").orEmpty()
                if (urlBase.isNotBlank()) {
                    val uhd = "https://www.bing.com${urlBase}_UHD.jpg"
                    if (uhd != currentWallpaperUrl) bingPool.add(uhd)
                }
            }
            bingPool.shuffled().take(2).forEach { out.add(it) }
        }
    } catch (_: Exception) {
    }

    // 3. Curated static fallback pool
    val static1 = getRandomWallpaperUrl(currentWallpaperUrl)
    if (static1 != currentWallpaperUrl) out.add(static1)
    val static2 = getRandomWallpaperUrl(static1)
    if (static2 != currentWallpaperUrl) out.add(static2)
    out.add(getDefaultWallpaperUrl())

    out.toList()
}

suspend fun fetchHighQualityWallpaperUrl(darkTheme: Boolean, currentWallpaperUrl: String?): String =
    fetchHighQualityWallpaperCandidates(darkTheme, currentWallpaperUrl).firstOrNull()
        ?: getRandomWallpaperUrl(currentWallpaperUrl)

suspend fun getLocationSuggestions(query: String, maxResults: Int = 5): List<String> {
    return withContext(Dispatchers.IO) {
        val normalizedQuery = query.trim()
        if (normalizedQuery.length < 2) return@withContext emptyList()

        val geocodeUrl = Uri.parse(Constants.URL_WEATHER_GEOCODING).buildUpon()
            .appendQueryParameter("name", normalizedQuery)
            .appendQueryParameter("count", maxResults.coerceIn(1, 10).toString())
            .appendQueryParameter("language", Locale.getDefault().language.ifBlank { "en" })
            .appendQueryParameter("format", "json")
            .toString()

        val json = getJsonObject(geocodeUrl) ?: return@withContext emptyList()
        val results: JSONArray = json.optJSONArray("results") ?: return@withContext emptyList()

        buildList {
            for (index in 0 until results.length().coerceAtMost(maxResults.coerceAtLeast(1))) {
                val result = results.optJSONObject(index) ?: continue
                val label = listOf(
                    result.optString("name"),
                    result.optString("admin1"),
                    result.optString("country_code")
                ).filter { it.isNotBlank() }.distinct().joinToString(", ")
                if (label.isNotBlank() && label !in this) add(label)
            }
        }
    }
}

suspend fun getCurrentDeviceLocationLabel(context: Context): String? {
    return withContext(Dispatchers.IO) {
        val location = awaitDeviceLocation(context) ?: return@withContext null
        reverseGeocodeWeatherLocation(context, location.latitude, location.longitude)
    }
}

fun getBackupWallpaper(wallType: String): String = getDefaultWallpaperUrl()

/**
 * Device GPS needs permission. Without it, reuse a stored city as MANUAL for weather
 * and prayer. Do not switch to Google — that cancels in-app prayer times and azan.
 */
fun Context.applyDeviceLocationDeniedFallbacks(prefs: Prefs): Boolean {
    if (hasWeatherLocationPermission()) return false
    if (!prefs.hasUsableStoredLocation()) return false
    return prefs.promoteStoredLocationToManual()
}

fun Context.hasWeatherLocationPermission(): Boolean {
    val hasFineLocation = ContextCompat.checkSelfPermission(
        this,
        android.Manifest.permission.ACCESS_FINE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val hasCoarseLocation = ContextCompat.checkSelfPermission(
        this,
        android.Manifest.permission.ACCESS_COARSE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    return hasFineLocation || hasCoarseLocation
}

fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(
        this,
        android.Manifest.permission.CAMERA
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED

/** Notifications only — used at first run. Location is asked later if weather or prayer is turned on. */
fun Context.missingNotificationPermission(): Array<String> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return emptyArray()
    return if (ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    ) emptyArray() else arrayOf(android.Manifest.permission.POST_NOTIFICATIONS)
}

/** Location and notifications — used when weather, prayer, or other setup needs them. Camera is only asked for flashlight chime. */
fun Context.missingSukunSetupPermissions(): Array<String> {
    val requested = mutableListOf(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        requested += android.Manifest.permission.POST_NOTIFICATIONS
    }
    return requested.filter { permission ->
        ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED
    }.toTypedArray()
}

fun Context.isLocationServicesEnabled(): Boolean {
    val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        lm.isLocationEnabled
    } else {
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }
}

fun Context.openLocationSourceSettings() {
    try {
        startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    } catch (_: Exception) {
        showToast(R.string.unable_to_open_app)
    }
}

fun Context.openAppPermissionSettings() {
    openAppInfo(this, android.os.Process.myUserHandle(), packageName)
}

fun Context.showLocationServicesDisabledDialog() {
    androidx.appcompat.app.AlertDialog.Builder(this)
        .setMessage(R.string.location_services_disabled)
        .setPositiveButton(R.string.permission) { _, _ -> openLocationSourceSettings() }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

fun Context.showLocationPermissionPrompt(
    onContinue: () -> Unit,
    onDecline: () -> Unit = {},
) {
    androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle(R.string.location_permission_title)
        .setMessage(R.string.location_permission_message)
        .setPositiveButton(R.string.continue_action) { _, _ -> onContinue() }
        .setNegativeButton(R.string.not_now) { _, _ -> onDecline() }
        .setCancelable(false)
        .show()
}

fun Context.showLocationPermissionRationaleDialog(
    messageRes: Int = R.string.location_permission_message,
    onOpenSettings: () -> Unit = { openAppPermissionSettings() },
) {
    androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle(R.string.location_permission_title)
        .setMessage(messageRes)
        .setPositiveButton(R.string.permission) { _, _ -> onOpenSettings() }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

fun Context.getFocusModeAllowedPackages(prefs: Prefs): Set<String> {
    val allowedPackages = mutableSetOf(
        BuildConfig.APPLICATION_ID,
        "android",
        "com.android.incallui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.google.android.dialer",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        // Samsung & Chinese OEM dialer, installer & security components
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.packageinstaller",
        "com.miui.securitycenter",
        "com.miui.packageinstaller",
        "com.oplus.safecenter",
        "com.coloros.safecenter",
        "com.vivo.permissionmanager",
        "com.huawei.systemmanager",
    )

    for (location in 1..prefs.homeAppsNum) {
        prefs.getAppPackage(location)
            .takeIf { it.isNotBlank() }
            ?.let { allowedPackages.add(it) }
    }

    prefs.clockAppPackage
        .takeIf { it.isNotBlank() }
        ?.let { allowedPackages.add(it) }
        ?: resolvePackageForIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            ?.let { allowedPackages.add(it) }

    prefs.calendarAppPackage
        .takeIf { it.isNotBlank() }
        ?.let { allowedPackages.add(it) }
        ?: resolvePackageForIntent(
            Intent(
                Intent.ACTION_VIEW,
                CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
            )
        )?.let { allowedPackages.add(it) }
        ?: resolvePackageForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
            ?.let { allowedPackages.add(it) }

    // Allow active/enabled keyboards (IMEs) so typing in Tasks, Reminders, or allowed apps never triggers Focus Mode blocking.
    try {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.enabledInputMethodList?.forEach { info ->
            info.packageName?.takeIf { it.isNotBlank() }?.let { allowedPackages.add(it) }
        }
    } catch (_: Exception) {
    }
    try {
        val telecom = getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
        telecom?.defaultDialerPackage?.takeIf { it.isNotBlank() }?.let { allowedPackages.add(it) }
    } catch (_: Exception) {
    }

    return allowedPackages
}

fun Prefs.canOpenNotificationsInFocusMode(): Boolean {
    return swipeDownAction == Constants.SwipeDownAction.NOTIFICATIONS && !focusModeLockNotifications
}

fun Prefs.getFocusModeStatus(context: Context): String {
    if (!isFocusModeActive()) return context.getString(R.string.off)
    return context.getString(
        R.string.focus_time_remaining,
        formatFocusModeRemainingTime(getFocusModeRemainingMillis())
    )
}

private fun formatFocusModeRemainingTime(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0)
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    else
        String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}

private fun Context.resolvePackageForIntent(intent: Intent): String? {
    return try {
        packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
    } catch (_: Exception) {
        null
    }
}

suspend fun getCachedWeatherData(prefs: Prefs): WeatherData? = withContext(Dispatchers.IO) {
    if (prefs.weatherTemperatureText.isBlank()) return@withContext null
    WeatherData(
        temperatureText = prefs.weatherTemperatureText,
        locationLabel = prefs.weatherLocationLabel,
        updatedAt = prefs.weatherLastUpdated,
        conditionText = prefs.weatherConditionText,
        precipitationText = prefs.weatherPrecipitationText,
    )
}

suspend fun refreshWeather(context: Context, prefs: Prefs): WeatherData? = withContext(Dispatchers.IO) {
    if (prefs.weatherSourceMode == Constants.WeatherSource.GOOGLE) return@withContext null
    val location = resolveWeatherLocation(context, prefs) ?: return@withContext null
    val weatherUrl = Uri.parse(Constants.URL_WEATHER_FORECAST).buildUpon()
        .appendQueryParameter("latitude", location.latitude)
        .appendQueryParameter("longitude", location.longitude)
        .appendQueryParameter("current", "temperature_2m,precipitation,weather_code")
        .appendQueryParameter("temperature_unit", "celsius")
        .appendQueryParameter("forecast_days", "1")
        .toString()

    val json = getJsonObject(weatherUrl) ?: return@withContext null
    val current = json.optJSONObject("current") ?: return@withContext null
    val temperature = current.optDouble("temperature_2m", Double.NaN)
    if (temperature.isNaN()) return@withContext null
    val weatherCode = current.optInt("weather_code", -1)
    val precipitation = current.optDouble("precipitation", Double.NaN)

    val weather = WeatherData(
        temperatureText = formatWeatherTemperature(temperature, prefs.weatherUnits),
        locationLabel = location.label,
        updatedAt = System.currentTimeMillis(),
        conditionText = formatWeatherCondition(weatherCode),
        precipitationText = formatPrecipitationChance(precipitation),
    )

    prefs.weatherLatitude = location.latitude
    prefs.weatherLongitude = location.longitude
    prefs.weatherLocationLabel = location.label
    prefs.weatherTemperatureText = weather.temperatureText
    prefs.weatherConditionText = weather.conditionText
    prefs.weatherPrecipitationText = weather.precipitationText
    prefs.weatherLastUpdated = weather.updatedAt
    weather
}

private fun formatWeatherCondition(weatherCode: Int): String {
    return when (weatherCode) {
        0 -> "Clear"
        1, 2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        95, 96, 99 -> "Storm"
        else -> ""
    }
}

private fun formatPrecipitationChance(precipitation: Double): String {
    if (precipitation.isNaN() || precipitation <= 0.0) return ""
    return "${precipitation.toInt().coerceAtLeast(1)}mm"
}

private suspend fun resolveWeatherLocation(context: Context, prefs: Prefs): WeatherLocationResult? =
    withContext(Dispatchers.IO) {
        when (prefs.weatherSourceMode) {
            Constants.WeatherSource.GOOGLE -> null

            Constants.WeatherSource.DEVICE -> {
                resolveDeviceWeatherLocation(context, prefs)
                    ?: storedWeatherLocation(
                        label = prefs.weatherLocationLabel.ifBlank {
                            context.getString(R.string.current_location)
                        },
                        prefs = prefs
                    )
            }

            else -> {
                storedWeatherLocation(
                    label = prefs.weatherLocationLabel.ifBlank { prefs.weatherLocationQuery },
                    prefs = prefs
                ) ?: geocodeWeatherLocation(prefs.weatherLocationQuery)?.also {
                    prefs.weatherLocationLabel = it.label
                    prefs.weatherLatitude = it.latitude
                    prefs.weatherLongitude = it.longitude
                }
            }
        }
    }

private fun storedWeatherLocation(label: String, prefs: Prefs): WeatherLocationResult? {
    if (prefs.weatherLatitude.isBlank() || prefs.weatherLongitude.isBlank()) return null
    return WeatherLocationResult(
        label = label,
        latitude = prefs.weatherLatitude,
        longitude = prefs.weatherLongitude
    )
}

internal suspend fun geocodeWeatherLocation(query: String): WeatherLocationResult? = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext null
    val geocodeUrl = Uri.parse(Constants.URL_WEATHER_GEOCODING).buildUpon()
        .appendQueryParameter("name", query)
        .appendQueryParameter("count", "1")
        .appendQueryParameter("language", "en")
        .appendQueryParameter("format", "json")
        .toString()

    val json = getJsonObject(geocodeUrl) ?: return@withContext null
    val results: JSONArray = json.optJSONArray("results") ?: return@withContext null
    if (results.length() == 0) return@withContext null

    val firstResult = results.optJSONObject(0) ?: return@withContext null
    WeatherLocationResult(
        label = buildWeatherLocationLabel(
            city = firstResult.optString("name"),
            country = firstResult.optString("country").ifBlank { firstResult.optString("country_code") },
        ),
        latitude = firstResult.optDouble("latitude").toString(),
        longitude = firstResult.optDouble("longitude").toString()
    )
}

private fun buildWeatherLocationLabel(city: String?, country: String?): String {
    return listOfNotNull(
        city?.trim()?.takeIf { it.isNotBlank() },
        country?.trim()?.takeIf { it.isNotBlank() },
    ).distinct().joinToString(", ")
}

@SuppressLint("MissingPermission")
private suspend fun resolveDeviceWeatherLocation(context: Context, prefs: Prefs): WeatherLocationResult? {
    if (!context.hasWeatherLocationPermission() || !context.isLocationServicesEnabled()) return null

    val bestLocation = awaitDeviceLocation(context)
        ?: return storedWeatherLocation(
            label = prefs.weatherLocationLabel.ifBlank { context.getString(R.string.current_location) },
            prefs = prefs,
        )

    val locationLabel = reverseGeocodeWeatherLocation(
        context,
        bestLocation.latitude,
        bestLocation.longitude,
    ) ?: prefs.weatherLocationLabel.ifBlank { context.getString(R.string.current_location) }

    return WeatherLocationResult(
        label = locationLabel,
        latitude = bestLocation.latitude.toString(),
        longitude = bestLocation.longitude.toString(),
    )
}

@SuppressLint("MissingPermission")
private suspend fun awaitDeviceLocation(context: Context): Location? = withContext(Dispatchers.IO) {
    if (!context.hasWeatherLocationPermission() || !context.isLocationServicesEnabled()) return@withContext null
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return@withContext null

    getBestLastKnownLocation(locationManager)
        ?.takeIf { isRecentLocation(it) }
        ?.let { return@withContext it }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        awaitCurrentLocationApi30(context, locationManager)?.let { return@withContext it }
    }

    awaitLocationUpdates(locationManager) ?: getBestLastKnownLocation(locationManager)
}

private fun isRecentLocation(location: Location): Boolean {
    return System.currentTimeMillis() - location.time <= LOCATION_MAX_AGE_MS
}

@SuppressLint("MissingPermission")
private fun getBestLastKnownLocation(locationManager: LocationManager): Location? {
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
    )
    return providers.filter { provider ->
        try {
            locationManager.isProviderEnabled(provider)
        } catch (_: Exception) {
            false
        }
    }.mapNotNull { provider ->
        try {
            locationManager.getLastKnownLocation(provider)
        } catch (_: Exception) {
            null
        }
    }.maxByOrNull { it.time }
}

@RequiresApi(Build.VERSION_CODES.R)
@SuppressLint("MissingPermission")
private suspend fun awaitCurrentLocationApi30(
    context: Context,
    locationManager: LocationManager,
): Location? {
    val bestLocation = AtomicReference<Location?>(null)
    val result = withTimeoutOrNull(LOCATION_FETCH_TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            val providers = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                add(LocationManager.GPS_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
            }.filter { provider ->
                try {
                    locationManager.isProviderEnabled(provider)
                } catch (_: Exception) {
                    false
                }
            }
            if (providers.isEmpty()) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }

            val pending = AtomicInteger(providers.size)
            fun finishProvider(location: Location?) {
                if (location != null) {
                    bestLocation.updateAndGet { current ->
                        if (current == null || location.time > current.time) location else current
                    }
                }
                if (pending.decrementAndGet() == 0 && continuation.isActive) {
                    continuation.resume(bestLocation.get())
                }
            }

            providers.forEach { provider ->
                try {
                    locationManager.getCurrentLocation(
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context),
                    ) { location -> finishProvider(location) }
                } catch (_: Exception) {
                    finishProvider(null)
                }
            }
        }
    }
    return result ?: bestLocation.get()
}

@SuppressLint("MissingPermission")
private suspend fun awaitLocationUpdates(locationManager: LocationManager): Location? =
    withTimeoutOrNull(LOCATION_FETCH_TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            val provider = when {
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                    LocationManager.NETWORK_PROVIDER
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                    LocationManager.GPS_PROVIDER
                else -> {
                    continuation.resume(null)
                    return@suspendCancellableCoroutine
                }
            }
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    locationManager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(location)
                }
            }
            continuation.invokeOnCancellation { locationManager.removeUpdates(listener) }
            try {
                locationManager.requestLocationUpdates(
                    provider,
                    0L,
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
            } catch (_: Exception) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

private suspend fun reverseGeocodeWeatherLocation(
    context: Context,
    latitude: Double,
    longitude: Double,
): String? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    try {
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = geocoder.getFromLocation(latitude, longitude, 1)
            ?.firstOrNull()
            ?: return@withContext null
        buildWeatherLocationLabel(
            city = address.locality?.takeIf { it.isNotBlank() }
                ?: address.subLocality?.takeIf { it.isNotBlank() }
                ?: address.featureName,
            country = address.countryName?.takeIf { it.isNotBlank() } ?: address.countryCode,
        ).ifBlank { null }
    } catch (_: Exception) {
        null
    }
}

internal suspend fun getJsonObject(
    urlString: String,
    timeoutMs: Int = NETWORK_TIMEOUT_MS,
): JSONObject? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val url = URL(urlString)
        connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.instanceFollowRedirects = true
        connection.doInput = true
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) SukunLauncher/2.0")
        connection.setRequestProperty("Accept", "application/json")
        connection.connect()

        if (connection.responseCode !in 200..299) return@withContext null

        val body = connection.inputStream.bufferedReader().use { it.readText() }
        JSONObject(body)
    } catch (e: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}

private fun formatWeatherTemperature(temperature: Double, units: String): String {
    val temp = when (units) {
        Constants.WeatherUnit.FAHRENHEIT -> temperature * 9 / 5 + 32
        else -> temperature
    }
    val unitSuffix = when (units) {
        Constants.WeatherUnit.FAHRENHEIT -> "F"
        else -> "C"
    }
    return String.format(Locale.getDefault(), "%.0f\u00B0%s", temp, unitSuffix)
}

fun openSearch(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_WEB_SEARCH)
        intent.putExtra(SearchManager.QUERY, "")
        context.startActivity(intent)
    } catch (_: Exception) {
        context.showToast(R.string.unable_to_open_app)
    }
}

fun applyLauncherStatusBarVisibility(activity: Activity, show: Boolean) {
    val decorView = activity.window.decorView
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        decorView.windowInsetsController?.let { controller ->
            if (show) {
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_DEFAULT
                controller.show(WindowInsets.Type.statusBars())
            } else {
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsets.Type.statusBars())
            }
        }
    } else {
        @Suppress("DEPRECATION")
        decorView.systemUiVisibility = if (show) {
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        } else {
            View.SYSTEM_UI_FLAG_IMMERSIVE or View.SYSTEM_UI_FLAG_FULLSCREEN
        }
    }
}

@SuppressLint("WrongConstant", "PrivateApi")
fun expandNotificationDrawer(context: Context) {
    val activity = context as? Activity
    if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.window.decorView.windowInsetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            show(WindowInsets.Type.statusBars())
        }
    }
    // Source: https://stackoverflow.com/a/51132142
    try {
        val statusBarService = context.getSystemService("statusbar")
        val statusBarManager = Class.forName("android.app.StatusBarManager")
        val method = statusBarManager.getMethod("expandNotificationsPanel")
        method.invoke(statusBarService)
    } catch (e: Exception) {
        if (isAccessServiceEnabled(context)) {
            MyAccessibilityService.expandNotifications(context)
        } else {
            e.printStackTrace()
        }
    }
}

fun openDialerApp(context: Context) {
    try {
        val sendIntent = Intent(Intent.ACTION_DIAL)
        context.startActivity(sendIntent)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

fun openCameraApp(context: Context) {
    try {
        val sendIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        context.startActivity(sendIntent)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

fun openAlarmApp(context: Context) {
    try {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        context.startActivity(intent)
    } catch (e: Exception) {
        Log.d("TAG", e.toString())
    }
}

fun openCalendar(context: Context) {
    try {
        val calendarUri = CalendarContract.CONTENT_URI
            .buildUpon()
            .appendPath("time")
            .build()
        context.startActivity(Intent(Intent.ACTION_VIEW, calendarUri))
    } catch (e: Exception) {
        try {
            val intent = Intent(Intent.ACTION_MAIN)
            intent.addCategory(Intent.CATEGORY_APP_CALENDAR)
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

fun isAccessServiceEnabled(context: Context): Boolean {
    val expected = ComponentName(context, MyAccessibilityService::class.java)
    val accessibilityManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE)
        as? android.view.accessibility.AccessibilityManager
    val enabledServices = accessibilityManager?.getEnabledAccessibilityServiceList(
        AccessibilityServiceInfo.FEEDBACK_ALL_MASK
    ).orEmpty()
    if (enabledServices.any { info ->
            ComponentName(info.resolveInfo.serviceInfo.packageName, info.resolveInfo.serviceInfo.name) == expected
        }
    ) {
        return true
    }
    val enabledServicesString = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    return enabledServicesString.split(':').any { setting ->
        ComponentName.unflattenFromString(setting.trim()) == expected
    }
}

fun isTablet(context: Context): Boolean {
    return context.resources.configuration.smallestScreenWidthDp >= 600
}

fun Context.isDarkThemeOn(): Boolean {
    return resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == UI_MODE_NIGHT_YES
}

fun Context.copyToClipboard(text: String) {
    val clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clipData = ClipData.newPlainText(getString(R.string.app_name), text)
    clipboardManager.setPrimaryClip(clipData)
    showToast("")
}

fun Context.openUrl(url: String) {
    if (url.isEmpty()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    try {
        if (packageManager.resolveActivity(intent, 0) != null) {
            startActivity(intent)
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

fun Context.openGoogleWeather(locationLabel: String = "", locationQuery: String = "") {
    val location = locationLabel.ifBlank { locationQuery }.trim()
    val query = if (location.isBlank()) "weather" else "weather $location"
    openGoogleSearch(query, getString(R.string.google_weather), R.string.weather_open_failed)
}

fun Context.openGooglePrayerTimes(locationLabel: String = "", locationQuery: String = "") {
    val location = locationLabel.ifBlank { locationQuery }.trim()
    val query = if (location.isBlank()) "prayer times" else "prayer times $location"
    openGoogleSearch(query, getString(R.string.google_prayer_times), R.string.prayer_open_failed)
}

private fun Context.openGoogleSearch(query: String, chooserTitle: String, failedRes: Int) {
    val uri = Uri.parse("https://www.google.com/search")
        .buildUpon()
        .appendQueryParameter("q", query)
        .build()
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
    }
    try {
        startActivity(intent)
    } catch (_: Exception) {
        try {
            startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (_: Exception) {
            showToast(failedRes)
        }
    }
}

fun Context.isSystemApp(packageName: String, user: UserHandle? = null): Boolean {
    if (packageName.isBlank()) return true
    return try {
        val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val targetUser = user ?: android.os.Process.myUserHandle()
        val activityList = launcherApps.getActivityList(packageName, targetUser)
        if (activityList.isNotEmpty()) {
            val applicationInfo = activityList.first().applicationInfo
            ((applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0)
                    || (applicationInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0))
        } else {
            val applicationInfo = packageManager.getApplicationInfo(packageName, 0)
            ((applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0)
                    || (applicationInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0))
        }
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

fun Context.uninstall(packageName: String) {
    try {
        val intent = Intent(Intent.ACTION_DELETE)
        intent.data = Uri.parse("package:$packageName")
        startActivity(intent)
    } catch (_: Exception) {
        showToast(R.string.unable_to_open_app)
    }
}

@ColorInt
fun Context.getColorFromAttr(
    @AttrRes attrColor: Int,
    typedValue: TypedValue = TypedValue(),
    resolveRefs: Boolean = true,
): Int {
    theme.resolveAttribute(attrColor, typedValue, resolveRefs)
    return typedValue.data
}

fun View.animateAlpha(alpha: Float = 1.0f) {
    this.animate().apply {
        interpolator = LinearInterpolator()
        duration = 200
        alpha(alpha)
        start()
    }
}

fun Context.shareApp() {
    val message = buildString {
        append(getString(R.string.are_you_using_your_phone_or_is_your_phone_using_you))
        if (Constants.URL_SUKUN_PLAY_STORE.isNotBlank()) {
            append("\n")
            append(Constants.URL_SUKUN_PLAY_STORE)
        }
    }
    val sendIntent: Intent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, message)
        type = "text/plain"
    }

    val shareIntent = Intent.createChooser(sendIntent, null)
    startActivity(shareIntent)
}

fun Context.rateApp() {
    if (Constants.URL_SUKUN_PLAY_STORE.isBlank()) {
        showToast(R.string.not_set)
        return
    }
    try {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Constants.URL_SUKUN_PLAY_STORE.toUri()
        )
        var flags = Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        flags = flags or Intent.FLAG_ACTIVITY_NEW_DOCUMENT
        intent.addFlags(flags)
        startActivity(intent)
    } catch (_: Exception) {
        showToast(R.string.unable_to_open_app)
    }
}

@RequiresApi(Build.VERSION_CODES.N_MR1)
fun Context.deletePinnedShortcut(packageName: String, shortcutIdToDelete: String, user: UserHandle) {
    val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps

    // 1. Query for existing pinned shortcuts for the package
    val query = LauncherApps.ShortcutQuery().apply {
        setPackage(packageName)
        // Query only for pinned shortcuts
        setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
    }

    try {
        val pinnedShortcuts = launcherApps.getShortcuts(query, user)

        if (pinnedShortcuts != null) {
            // 2. Filter out the shortcut to be deleted
            val updatedPinnedIds = pinnedShortcuts
                .filter { it.id != shortcutIdToDelete }
                .map { it.id }

            // 3. Re-pin the remaining shortcuts
            // This replaces the existing set of pinned shortcuts for this package
            launcherApps.pinShortcuts(packageName, updatedPinnedIds, user)
        }
    } catch (e: SecurityException) {
        // Handle cases where the app doesn't have permission
        // (e.g., not the default launcher or active voice interaction service)
        Log.e("ShortcutHelper", "Permission denied to modify pinned shortcuts for $packageName", e)
    } catch (e: IllegalStateException) {
        // Handle cases where the user profile is locked or not running
        Log.e("ShortcutHelper", "User profile unavailable for modifying pinned shortcuts for $packageName", e)
    } catch (e: Exception) {
        // Handle other potential exceptions (like RemoteException wrapped)
        Log.e("ShortcutHelper", "Failed to modify pinned shortcuts for $packageName", e)
    }
}
