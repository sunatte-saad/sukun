package sukun.minimalist.app.launcher.com.helper

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.appcompat.app.AppCompatDelegate

/**
 * Switches between light and dark theme based on sustained ambient light (lux).
 * Uses realistic thresholds with wide hysteresis, EMA smoothing, a sustained hold
 * window, and a post-switch cooldown so shadows, hand movements, or dim indoor
 * rooms never cause jarring theme flips.
 */
class AmbientThemeController(
    context: Context,
    initialDark: Boolean,
    private val onDarkModeChanged: (dark: Boolean) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastAppliedDark: Boolean = initialDark
    private var registered = false
    private var smoothedLux: Float = Float.NaN
    private var pendingWantDark: Boolean? = null
    private var lastSwitchAtMs: Long = 0L

    private val commitSwitchRunnable = Runnable {
        val targetDark = pendingWantDark ?: return@Runnable
        pendingWantDark = null
        if (targetDark == lastAppliedDark) return@Runnable
        lastAppliedDark = targetDark
        lastSwitchAtMs = SystemClock.elapsedRealtime()
        onDarkModeChanged(targetDark)
    }

    fun start() {
        if (lightSensor == null || registered) return
        smoothedLux = Float.NaN
        cancelPendingSwitch()
        sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
        registered = true
    }

    fun stop() {
        cancelPendingSwitch()
        if (!registered) return
        sensorManager.unregisterListener(this)
        registered = false
    }

    fun hasLightSensor(): Boolean = lightSensor != null

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_LIGHT) return
        val rawLux = event.values.firstOrNull() ?: return
        if (rawLux.isNaN() || rawLux < 0f) return

        smoothedLux = if (smoothedLux.isNaN()) {
            rawLux
        } else {
            smoothedLux + EMA_ALPHA * (rawLux - smoothedLux)
        }

        val wantDark = when {
            lastAppliedDark -> smoothedLux < LUX_LIGHT_THRESHOLD
            else -> smoothedLux < LUX_DARK_THRESHOLD
        }

        if (wantDark == lastAppliedDark) {
            cancelPendingSwitch()
            return
        }

        if (pendingWantDark == wantDark) return

        val now = SystemClock.elapsedRealtime()
        val cooldownRemaining = (SWITCH_COOLDOWN_MS - (now - lastSwitchAtMs)).coerceAtLeast(0L)
        val delayMs = maxOf(SUSTAINED_HOLD_MS, cooldownRemaining)

        cancelPendingSwitch()
        pendingWantDark = wantDark
        mainHandler.postDelayed(commitSwitchRunnable, delayMs)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun cancelPendingSwitch() {
        pendingWantDark = null
        mainHandler.removeCallbacks(commitSwitchRunnable)
    }

    companion object {
        /** Below this lux → switch to dark mode (dim indoor / evening). */
        const val LUX_DARK_THRESHOLD = 40f

        /** When already dark, switch to light only above this lux (bright room / daylight). */
        const val LUX_LIGHT_THRESHOLD = 250f

        /** Exponential moving average weight for incoming sensor readings. */
        private const val EMA_ALPHA = 0.25f

        /** Lighting must stay past the threshold continuously for this duration before switching. */
        private const val SUSTAINED_HOLD_MS = 3_500L

        /** Minimum time between consecutive theme switches to prevent oscillation. */
        private const val SWITCH_COOLDOWN_MS = 15_000L

        fun hasLightSensor(context: Context): Boolean {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            return manager.getDefaultSensor(Sensor.TYPE_LIGHT) != null
        }

        fun nightModeForDark(dark: Boolean): Int =
            if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
    }
}
