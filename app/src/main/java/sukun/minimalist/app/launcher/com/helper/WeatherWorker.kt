package sukun.minimalist.app.launcher.com.helper

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import kotlinx.coroutines.coroutineScope

class WeatherWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    private val prefs = Prefs(applicationContext)

    override suspend fun doWork(): Result = coroutineScope {
        if (!prefs.showWeatherOnHome) return@coroutineScope Result.success()
        if (prefs.weatherSourceMode == Constants.WeatherSource.GOOGLE) return@coroutineScope Result.success()
        if (prefs.weatherSourceMode == Constants.WeatherSource.DEVICE &&
            !applicationContext.hasWeatherLocationPermission()
        ) {
            return@coroutineScope Result.success()
        }

        val weather = refreshWeather(applicationContext, prefs)
        when {
            weather != null -> Result.success()
            runAttemptCount >= MAX_RETRY_ATTEMPTS -> Result.failure()
            else -> Result.retry()
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
