package sukun.minimalist.app.launcher.com.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.ColorDrawable
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Qibla
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Minimalist Qibla compass dialog backed by the device's rotation/magnetometer sensor
 * and the user's saved prayer/weather coordinates.
 */
object QiblaCompassDialog {

    fun show(context: Context, prefs: Prefs) {
        val lat = prefs.prayerLatitude.toDoubleOrNull() ?: prefs.weatherLatitude.toDoubleOrNull()
        val lon = prefs.prayerLongitude.toDoubleOrNull() ?: prefs.weatherLongitude.toDoubleOrNull()
        val d = context.resources.displayMetrics.density
        val primaryColor = context.getColorFromAttr(R.attr.primaryColor)
        val inverseColor = context.getColorFromAttr(R.attr.primaryInverseColor)
        val mutedColor = context.getColorFromAttr(R.attr.primaryColorTrans50)

        val outer = FrameLayout(context).apply {
            val p = (20 * d).toInt()
            setPadding(p, p, p, p)
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.rounded_rect_dialog)
            elevation = 12 * d
            val p = (22 * d).toInt()
            setPadding(p, p, p, p)
        }
        outer.addView(card)

        val titleTv = TextView(context).apply {
            text = "Qibla Compass"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(primaryColor)
            gravity = Gravity.CENTER
        }
        val locLabel = prefs.prayerLocationLabel.ifBlank { prefs.weatherLocationLabel }.ifBlank { "Location not set" }
        val subtitleTv = TextView(context).apply {
            text = locLabel
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(mutedColor)
            gravity = Gravity.CENTER
            setPadding(0, (3 * d).toInt(), 0, (14 * d).toInt())
        }
        card.addView(titleTv)
        card.addView(subtitleTv)

        if (lat == null || lon == null) {
            val missingTv = TextView(context).apply {
                text = "Set your location in Prayer Options first so Sukun can calculate your exact Qibla direction."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(primaryColor)
                alpha = 0.8f
                gravity = Gravity.CENTER
                setPadding((8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt(), (18 * d).toInt())
            }
            card.addView(missingTv)
            val closeBtn = TextView(context).apply {
                text = context.getString(R.string.close)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(inverseColor)
                setBackgroundResource(R.drawable.bg_dialog_primary_button)
                gravity = Gravity.CENTER
                setPadding((24 * d).toInt(), (12 * d).toInt(), (24 * d).toInt(), (12 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }
            card.addView(closeBtn)
            val dlg = AlertDialog.Builder(context).setView(outer).create()
            dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            closeBtn.setOnClickListener { dlg.dismiss() }
            dlg.show()
            return
        }

        val declinationDeg = GeomagneticField(
            lat.toFloat(),
            lon.toFloat(),
            0f,
            System.currentTimeMillis(),
        ).declination
        val qiblaBearing = Qibla(Coordinates(lat, lon)).direction.toFloat()
        val dialSize = (210 * d).toInt()
        val dialView = QiblaDialView(context, primaryColor, mutedColor).apply {
            layoutParams = LinearLayout.LayoutParams(dialSize, dialSize).apply {
                topMargin = (4 * d).toInt()
                bottomMargin = (14 * d).toInt()
            }
            updateAngles(azimuthDeg = 0f, qiblaBearingDeg = qiblaBearing)
        }
        card.addView(dialView)

        val statusTv = TextView(context).apply {
            text = "Qibla · ${qiblaBearing.roundToInt()}° from North"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(primaryColor)
            gravity = Gravity.CENTER
        }
        val hintTv = TextView(context).apply {
            text = "Hold phone flat and rotate toward the arrow"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(mutedColor)
            gravity = Gravity.CENTER
            setPadding(0, (4 * d).toInt(), 0, (16 * d).toInt())
        }
        card.addView(statusTv)
        card.addView(hintTv)

        val closeBtn = TextView(context).apply {
            text = "Done"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(inverseColor)
            setBackgroundResource(R.drawable.bg_dialog_primary_button)
            gravity = Gravity.CENTER
            setPadding((24 * d).toInt(), (12 * d).toInt(), (24 * d).toInt(), (12 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        card.addView(closeBtn)

        val dialog = AlertDialog.Builder(context).setView(outer).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        closeBtn.setOnClickListener { dialog.dismiss() }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        var smoothedAzimuth = 0f
        var hasAzimuth = false
        var wasAligned = false
        var lowAccuracy = false
        val gravityVals = FloatArray(3)
        val geomagVals = FloatArray(3)
        var hasGravity = false
        var hasGeomag = false
        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        fun applyAzimuth(rawMagneticDeg: Float) {
            val rawDeg = rawMagneticDeg + declinationDeg
            val normalized = ((rawDeg % 360f) + 360f) % 360f
            smoothedAzimuth = if (!hasAzimuth) {
                hasAzimuth = true
                normalized
            } else {
                var diff = normalized - smoothedAzimuth
                while (diff > 180f) diff -= 360f
                while (diff < -180f) diff += 360f
                ((smoothedAzimuth + diff * 0.18f) + 360f) % 360f
            }

            dialView.updateAngles(smoothedAzimuth, qiblaBearing)
            var delta = qiblaBearing - smoothedAzimuth
            while (delta > 180f) delta -= 360f
            while (delta < -180f) delta += 360f
            val absDelta = abs(delta)
            val aligned = absDelta <= 6f
            if (aligned && !wasAligned) {
                dialView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            wasAligned = aligned

            statusTv.text = when {
                aligned -> "Facing Qibla ✓"
                delta > 0f -> "Turn right · ${absDelta.roundToInt()}°"
                else -> "Turn left · ${absDelta.roundToInt()}°"
            }
            hintTv.text = if (lowAccuracy) {
                "Move phone in a figure-8 to calibrate · Qibla ${qiblaBearing.roundToInt()}°"
            } else {
                "Qibla bearing ${qiblaBearing.roundToInt()}° · Heading ${smoothedAzimuth.roundToInt()}°"
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orientation)
                        applyAzimuth(Math.toDegrees(orientation[0].toDouble()).toFloat())
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravityVals, 0, 3)
                        hasGravity = true
                        if (hasGeomag && SensorManager.getRotationMatrix(rotMatrix, null, gravityVals, geomagVals)) {
                            SensorManager.getOrientation(rotMatrix, orientation)
                            applyAzimuth(Math.toDegrees(orientation[0].toDouble()).toFloat())
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagVals, 0, 3)
                        hasGeomag = true
                        if (hasGravity && SensorManager.getRotationMatrix(rotMatrix, null, gravityVals, geomagVals)) {
                            SensorManager.getOrientation(rotMatrix, orientation)
                            applyAzimuth(Math.toDegrees(orientation[0].toDouble()).toFloat())
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                    accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
            }
        }

        val registered = when {
            sensorManager == null -> false
            rotationSensor != null -> sensorManager.registerListener(
                listener, rotationSensor, SensorManager.SENSOR_DELAY_UI
            )
            accelSensor != null && magnetSensor != null -> {
                sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
                sensorManager.registerListener(listener, magnetSensor, SensorManager.SENSOR_DELAY_UI)
                true
            }
            else -> false
        }
        if (!registered) {
            hintTv.text = "Compass sensor unavailable · Qibla is ${qiblaBearing.roundToInt()}° clockwise from North"
        }

        dialog.setOnDismissListener {
            sensorManager?.unregisterListener(listener)
        }
        dialog.show()
    }

    private class QiblaDialView(
        context: Context,
        private val primaryColor: Int,
        private val mutedColor: Int,
    ) : View(context) {

        private var azimuthDeg = 0f
        private var qiblaBearingDeg = 0f

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = mutedColor
            strokeWidth = 2f * resources.displayMetrics.density
        }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = mutedColor
            strokeWidth = 1.5f * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
        }
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = primaryColor
        }
        private val northPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textAlign = Paint.Align.CENTER
            textSize = 12f * resources.displayMetrics.scaledDensity
        }
        private val arrowPath = Path()

        fun updateAngles(azimuthDeg: Float, qiblaBearingDeg: Float) {
            this.azimuthDeg = azimuthDeg
            this.qiblaBearingDeg = qiblaBearingDeg
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(cx, cy) - 14f * resources.displayMetrics.density
            if (radius <= 0f) return

            var delta = qiblaBearingDeg - azimuthDeg
            while (delta > 180f) delta -= 360f
            while (delta < -180f) delta += 360f
            val aligned = abs(delta) <= 6f

            // Outer calm ring (brighter when aligned)
            ringPaint.color = if (aligned) primaryColor else mutedColor
            ringPaint.alpha = if (aligned) 235 else 110
            canvas.drawCircle(cx, cy, radius, ringPaint)

            // Rotating North dial ticks
            canvas.save()
            canvas.rotate(-azimuthDeg, cx, cy)
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians((deg - 90).toDouble())
                val len = if (deg % 90 == 0) 10f * resources.displayMetrics.density else 5f * resources.displayMetrics.density
                val x1 = cx + (radius - len) * cos(rad).toFloat()
                val y1 = cy + (radius - len) * sin(rad).toFloat()
                val x2 = cx + radius * cos(rad).toFloat()
                val y2 = cy + radius * sin(rad).toFloat()
                tickPaint.alpha = if (deg == 0) 210 else 95
                canvas.drawLine(x1, y1, x2, y2, tickPaint)
            }
            northPaint.alpha = 185
            canvas.drawText("N", cx, cy - radius + 24f * resources.displayMetrics.density, northPaint)
            canvas.restore()

            // Qibla pointer needle
            canvas.save()
            canvas.rotate(delta, cx, cy)
            val tipY = cy - radius * 0.68f
            val tailY = cy + radius * 0.24f
            val halfW = 9f * resources.displayMetrics.density
            arrowPath.reset()
            arrowPath.moveTo(cx, tipY)
            arrowPath.lineTo(cx + halfW, cy + 6f * resources.displayMetrics.density)
            arrowPath.lineTo(cx, tailY)
            arrowPath.lineTo(cx - halfW, cy + 6f * resources.displayMetrics.density)
            arrowPath.close()
            arrowPaint.alpha = if (aligned) 255 else 210
            canvas.drawPath(arrowPath, arrowPaint)
            canvas.restore()

            // Center dot
            arrowPaint.alpha = 255
            canvas.drawCircle(cx, cy, 4f * resources.displayMetrics.density, arrowPaint)
        }
    }
}
