package sukun.minimalist.app.launcher.com.helper

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.data.PrayerState
import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PrayerLocationResult(
    val label: String,
    val latitude: String,
    val longitude: String,
)

suspend fun getCachedPrayerState(prefs: Prefs): PrayerState? = withContext(Dispatchers.IO) {
    if (prefs.prayerNextKey.isBlank() || prefs.prayerNextAt <= 0L || prefs.prayerDisplayTime.isBlank()) {
        return@withContext null
    }
    PrayerState(
        prayerKey = prefs.prayerNextKey,
        prayerTimeMillis = prefs.prayerNextAt,
        prayerTimeText = prefs.prayerDisplayTime,
        locationLabel = prefs.prayerLocationLabel,
        updatedAt = prefs.prayerLastUpdated
    )
}

suspend fun refreshPrayerState(
    context: Context,
    prefs: Prefs,
    forceLocationRefresh: Boolean = false,
): PrayerState? = withContext(Dispatchers.IO) {
    if (!prefs.showPrayerOnHome) {
        prefs.clearPrayerCache()
        return@withContext null
    }

    val location = resolvePrayerLocation(context, prefs, forceLocationRefresh) ?: return@withContext null
    val prayerState = calculatePrayerState(
        latitude = location.latitude.toDoubleOrNull() ?: return@withContext null,
        longitude = location.longitude.toDoubleOrNull() ?: return@withContext null,
        locationLabel = location.label,
        use24h = prefs.timeFormat24h,
        calcMethod = prefs.prayerCalcMethod,
        madhab = prefs.prayerMadhab,
    )

    prefs.prayerLatitude = location.latitude
    prefs.prayerLongitude = location.longitude
    prefs.prayerLocationLabel = location.label
    prefs.prayerNextKey = prayerState.prayerKey
    prefs.prayerNextAt = prayerState.prayerTimeMillis
    prefs.prayerDisplayTime = prayerState.prayerTimeText
    prefs.prayerLastUpdated = prayerState.updatedAt
    prayerState
}

fun refreshPrayerStateFromCache(prefs: Prefs): PrayerState? {
    if (!prefs.showPrayerOnHome) {
        prefs.clearPrayerCache()
        return null
    }
    val latitude = prefs.prayerLatitude.toDoubleOrNull() ?: return null
    val longitude = prefs.prayerLongitude.toDoubleOrNull() ?: return null
    val prayerState = calculatePrayerState(
        latitude = latitude,
        longitude = longitude,
        locationLabel = prefs.prayerLocationLabel,
        use24h = prefs.timeFormat24h,
        calcMethod = prefs.prayerCalcMethod,
        madhab = prefs.prayerMadhab,
    )
    prefs.prayerNextKey = prayerState.prayerKey
    prefs.prayerNextAt = prayerState.prayerTimeMillis
    prefs.prayerDisplayTime = prayerState.prayerTimeText
    prefs.prayerLastUpdated = prayerState.updatedAt
    return prayerState
}

fun PrayerState.isExpired(now: Long = System.currentTimeMillis()): Boolean {
    return prayerTimeMillis <= now
}

fun PrayerState.getPrayerName(context: Context): String {
    return context.getString(prayerNameRes(prayerKey))
}

fun getPrayerName(context: Context, prayerKey: String): String {
    return context.getString(prayerNameRes(prayerKey))
}

/**
 * Returns today's start time (epoch millis) for each of the 5 daily prayers using saved
 * coordinates via the local Adhan calculation, falling back to typical local hours if
 * location has not been configured yet.
 */
fun getTodayPrayerStartMillis(prefs: Prefs, now: Date = Date()): Map<String, Long> {
    val lat = prefs.prayerLatitude.toDoubleOrNull() ?: prefs.weatherLatitude.toDoubleOrNull()
    val lon = prefs.prayerLongitude.toDoubleOrNull() ?: prefs.weatherLongitude.toDoubleOrNull()
    if (lat != null && lon != null) {
        return try {
            val todayTimes = buildPrayerTimes(
                Coordinates(lat, lon),
                now,
                prefs.prayerCalcMethod,
                prefs.prayerMadhab,
            )
            mapOf(
                Constants.Prayer.FAJR to todayTimes.fajr.time,
                Constants.Prayer.DHUHR to todayTimes.dhuhr.time,
                Constants.Prayer.ASR to todayTimes.asr.time,
                Constants.Prayer.MAGHRIB to todayTimes.maghrib.time,
                Constants.Prayer.ISHA to todayTimes.isha.time,
            )
        } catch (_: Exception) {
            fallbackPrayerStartMillis(now)
        }
    }
    return fallbackPrayerStartMillis(now)
}

fun formatPrayerClockTime(millis: Long, use24h: Boolean): String {
    val pattern = if (use24h) "HH:mm" else "h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

private fun fallbackPrayerStartMillis(now: Date): Map<String, Long> {
    fun at(hour: Int, minute: Int): Long {
        val cal = java.util.Calendar.getInstance().apply {
            time = now
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
    return mapOf(
        Constants.Prayer.FAJR to at(5, 0),
        Constants.Prayer.DHUHR to at(12, 30),
        Constants.Prayer.ASR to at(15, 30),
        Constants.Prayer.MAGHRIB to at(18, 0),
        Constants.Prayer.ISHA to at(19, 30),
    )
}

fun PrayerState.toOverlayText(context: Context, now: Long = System.currentTimeMillis()): String {
    return context.getString(
        R.string.prayer_overlay_text,
        getPrayerName(context),
        prayerTimeText,
        formatPrayerRemainingTime(remainingMillis(now))
    )
}

/** Prayer to mark while the next azan has not started (overlay still counts down to [prayerKey]). */
fun PrayerState.prayerKeyToMark(now: Long = System.currentTimeMillis()): String {
    return if (prayerTimeMillis > now) previousPrayerKey(prayerKey) else prayerKey
}

fun previousPrayerKey(prayerKey: String): String = when (prayerKey) {
    Constants.Prayer.FAJR -> Constants.Prayer.ISHA
    Constants.Prayer.DHUHR -> Constants.Prayer.FAJR
    Constants.Prayer.ASR -> Constants.Prayer.DHUHR
    Constants.Prayer.MAGHRIB -> Constants.Prayer.ASR
    Constants.Prayer.ISHA -> Constants.Prayer.MAGHRIB
    else -> prayerKey
}

fun formatPrayerRemainingTime(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> String.format(Locale.getDefault(), "%dh %02dm left", hours, minutes)
        minutes > 0L -> String.format(Locale.getDefault(), "%dm left", minutes)
        else -> String.format(Locale.getDefault(), "%ds left", seconds)
    }
}

private suspend fun resolvePrayerLocation(
    context: Context,
    prefs: Prefs,
    forceLocationRefresh: Boolean,
): PrayerLocationResult? = withContext(Dispatchers.IO) {
    when (prefs.prayerSourceMode) {
        Constants.PrayerSource.GOOGLE -> null
        Constants.PrayerSource.DEVICE -> {
            resolveDevicePrayerLocation(context, prefs)
                ?: storedPrayerLocation(
                    label = prefs.prayerLocationLabel.ifBlank { context.getString(R.string.current_location) },
                    prefs = prefs,
                    ignoreCache = false
                )
        }

        else -> {
            storedPrayerLocation(
                label = prefs.prayerLocationLabel.ifBlank { prefs.prayerLocationQuery },
                prefs = prefs,
                ignoreCache = forceLocationRefresh
            ) ?: geocodePrayerLocation(context, prefs.prayerLocationQuery)?.also {
                prefs.prayerLocationLabel = it.label
                prefs.prayerLatitude = it.latitude
                prefs.prayerLongitude = it.longitude
            }
        }
    }
}

private fun storedPrayerLocation(
    label: String,
    prefs: Prefs,
    ignoreCache: Boolean,
): PrayerLocationResult? {
    if (ignoreCache || prefs.prayerLatitude.isBlank() || prefs.prayerLongitude.isBlank()) return null
    return PrayerLocationResult(
        label = label,
        latitude = prefs.prayerLatitude,
        longitude = prefs.prayerLongitude
    )
}

private suspend fun geocodePrayerLocation(
    context: Context,
    query: String,
): PrayerLocationResult? = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext null
    reverseLookupByCity(context, query) ?: geocodePrayerLocationFromApi(query)
}

private suspend fun reverseLookupByCity(
    context: Context,
    query: String,
): PrayerLocationResult? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    try {
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = geocoder.getFromLocationName(query, 1)?.firstOrNull() ?: return@withContext null
        PrayerLocationResult(
            label = listOfNotNull(
                address.locality,
                address.subAdminArea,
                address.adminArea,
                address.countryCode
            ).filter { it.isNotBlank() }.distinct().joinToString(", ").ifBlank { query },
            latitude = address.latitude.toString(),
            longitude = address.longitude.toString()
        )
    } catch (_: Exception) {
        null
    }
}

private suspend fun geocodePrayerLocationFromApi(query: String): PrayerLocationResult? =
    withContext(Dispatchers.IO) {
        val geocodeUrl = Uri.parse(Constants.URL_WEATHER_GEOCODING).buildUpon()
            .appendQueryParameter("name", query)
            .appendQueryParameter("count", "1")
            .appendQueryParameter("language", "en")
            .appendQueryParameter("format", "json")
            .toString()
        val json = getPrayerJsonObject(geocodeUrl) ?: return@withContext null
        val results: JSONArray = json.optJSONArray("results") ?: return@withContext null
        if (results.length() == 0) return@withContext null
        val firstResult = results.optJSONObject(0) ?: return@withContext null
        PrayerLocationResult(
            label = listOf(
                firstResult.optString("name"),
                firstResult.optString("admin1"),
                firstResult.optString("country_code")
            ).filter { it.isNotBlank() }.distinct().joinToString(", "),
            latitude = firstResult.optDouble("latitude").toString(),
            longitude = firstResult.optDouble("longitude").toString()
        )
    }

@SuppressLint("MissingPermission")
private suspend fun resolveDevicePrayerLocation(
    context: Context,
    prefs: Prefs,
): PrayerLocationResult? = withContext(Dispatchers.IO) {
    if (!context.hasWeatherLocationPermission()) return@withContext null
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return@withContext null

    val providers = buildList {
        add(LocationManager.PASSIVE_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
    }.filter {
        try {
            locationManager.isProviderEnabled(it)
        } catch (_: Exception) {
            false
        }
    }

    val bestLocation = providers.mapNotNull { provider ->
        try {
            locationManager.getLastKnownLocation(provider)
        } catch (_: Exception) {
            null
        }
    }.maxByOrNull(Location::getTime)

    if (bestLocation == null) {
        return@withContext storedPrayerLocation(
            label = prefs.prayerLocationLabel.ifBlank { context.getString(R.string.current_location) },
            prefs = prefs,
            ignoreCache = false
        )
    }

    val locationLabel = reverseGeocodePrayerLocation(
        context = context,
        latitude = bestLocation.latitude,
        longitude = bestLocation.longitude
    ) ?: context.getString(R.string.current_location)

    PrayerLocationResult(
        label = locationLabel,
        latitude = bestLocation.latitude.toString(),
        longitude = bestLocation.longitude.toString()
    )
}

private suspend fun reverseGeocodePrayerLocation(
    context: Context,
    latitude: Double,
    longitude: Double,
): String? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    try {
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            ?: return@withContext null
        listOfNotNull(
            address.locality,
            address.subAdminArea,
            address.adminArea,
            address.countryCode
        ).filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
            .ifBlank { null }
    } catch (_: Exception) {
        null
    }
}

private fun calculatePrayerState(
    latitude: Double,
    longitude: Double,
    locationLabel: String,
    use24h: Boolean,
    calcMethod: String = "mwl",
    madhab: String = "shafi",
): PrayerState {
    val coordinates = Coordinates(latitude, longitude)
    val now = Date()
    val nextPrayer = findNextPrayer(coordinates, now, calcMethod, madhab)
    val pattern = if (use24h) "HH:mm" else "h:mm a"
    val formatter = SimpleDateFormat(pattern, Locale.getDefault())
    return PrayerState(
        prayerKey = nextPrayer.first,
        prayerTimeMillis = nextPrayer.second.time,
        prayerTimeText = formatter.format(nextPrayer.second),
        locationLabel = locationLabel,
        updatedAt = System.currentTimeMillis()
    )
}

private fun findNextPrayer(
    coordinates: Coordinates,
    now: Date,
    calcMethod: String,
    madhab: String,
): Pair<String, Date> {
    val todayTimes = buildPrayerTimes(coordinates, now, calcMethod, madhab)
    val prayers = listOf(
        Constants.Prayer.FAJR to todayTimes.fajr,
        Constants.Prayer.DHUHR to todayTimes.dhuhr,
        Constants.Prayer.ASR to todayTimes.asr,
        Constants.Prayer.MAGHRIB to todayTimes.maghrib,
        Constants.Prayer.ISHA to todayTimes.isha
    )
    return prayers.firstOrNull { it.second.after(now) } ?: run {
        val tomorrow = Date(now.time + Constants.ONE_DAY_IN_MILLIS)
        val tomorrowPrayerTimes = buildPrayerTimes(coordinates, tomorrow, calcMethod, madhab)
        Constants.Prayer.FAJR to tomorrowPrayerTimes.fajr
    }
}

private fun buildPrayerTimes(
    coordinates: Coordinates,
    date: Date,
    calcMethod: String = "mwl",
    madhab: String = "shafi",
): PrayerTimes {
    val params = when (calcMethod) {
        "karachi" -> CalculationMethod.KARACHI.parameters
        "umm_al_qura" -> CalculationMethod.UMM_AL_QURA.parameters
        "isna" -> CalculationMethod.NORTH_AMERICA.parameters
        "egyptian" -> CalculationMethod.EGYPTIAN.parameters
        else -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
    }
    params.madhab = when (madhab) {
        "hanafi" -> Madhab.HANAFI
        else -> Madhab.SHAFI
    }
    return PrayerTimes(coordinates, DateComponents.from(date), params)
}

private fun prayerNameRes(prayerKey: String): Int {
    return when (prayerKey) {
        Constants.Prayer.FAJR -> R.string.prayer_fajr
        Constants.Prayer.DHUHR -> R.string.prayer_dhuhr
        Constants.Prayer.ASR -> R.string.prayer_asr
        Constants.Prayer.MAGHRIB -> R.string.prayer_maghrib
        Constants.Prayer.ISHA -> R.string.prayer_isha
        else -> R.string.prayer_next
    }
}

private suspend fun getPrayerJsonObject(urlString: String): JSONObject? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val url = URL(urlString)
        connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.instanceFollowRedirects = true
        connection.doInput = true
        connection.connect()
        if (connection.responseCode !in 200..299) return@withContext null
        connection.inputStream.bufferedReader().use { reader ->
            JSONObject(reader.readText())
        }
    } catch (_: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}
