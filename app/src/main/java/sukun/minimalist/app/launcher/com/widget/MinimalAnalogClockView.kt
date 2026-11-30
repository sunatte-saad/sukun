package sukun.minimalist.app.launcher.com.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Calm Braun / Muji inspired minimalist analog dial with 12 clean indices,
 * geometric hour & minute hands, and a refined center pivot.
 */
class MinimalAnalogClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var hour12: Int = 10
    private var minute: Int = 10

    private val primaryColor = context.getColorFromAttr(R.attr.primaryColor)

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = primaryColor
        alpha = 48
    }

    private val dialFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = primaryColor
        alpha = 14
    }

    private val majorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = primaryColor
        alpha = 190
    }

    private val minorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = primaryColor
        alpha = 72
    }

    private val hourHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = primaryColor
        alpha = 245
    }

    private val minuteHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = primaryColor
        alpha = 175
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = primaryColor
        alpha = 245
    }

    init {
        updateNow()
    }

    fun updateNow() {
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR)
        val m = cal.get(Calendar.MINUTE)
        if (h != hour12 || m != minute) {
            hour12 = h
            minute = m
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - (4f * resources.displayMetrics.density)
        if (radius <= 0f) return

        val d = resources.displayMetrics.density
        ringPaint.strokeWidth = 1.25f * d
        majorTickPaint.strokeWidth = 1.8f * d
        minorTickPaint.strokeWidth = 1.1f * d
        hourHandPaint.strokeWidth = 3.2f * d
        minuteHandPaint.strokeWidth = 2.0f * d

        // Soft dial face + outer hairline ring
        canvas.drawCircle(cx, cy, radius, dialFillPaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)

        // 12 minimal hour indices
        for (i in 0 until 12) {
            val angleRad = Math.toRadians((i * 30.0) - 90.0)
            val isMajor = i % 3 == 0
            val outer = radius - (7f * d)
            val inner = outer - (if (isMajor) 9f * d else 4.5f * d)
            val x1 = cx + (inner * cos(angleRad)).toFloat()
            val y1 = cy + (inner * sin(angleRad)).toFloat()
            val x2 = cx + (outer * cos(angleRad)).toFloat()
            val y2 = cy + (outer * sin(angleRad)).toFloat()
            canvas.drawLine(x1, y1, x2, y2, if (isMajor) majorTickPaint else minorTickPaint)
        }

        // Hour hand (smoothly advances with minutes)
        val hourAngle = Math.toRadians(((hour12 % 12) + minute / 60.0) * 30.0 - 90.0)
        val hourLen = radius * 0.48f
        canvas.drawLine(
            cx,
            cy,
            cx + (hourLen * cos(hourAngle)).toFloat(),
            cy + (hourLen * sin(hourAngle)).toFloat(),
            hourHandPaint,
        )

        // Minute hand
        val minAngle = Math.toRadians(minute * 6.0 - 90.0)
        val minLen = radius * 0.70f
        canvas.drawLine(
            cx,
            cy,
            cx + (minLen * cos(minAngle)).toFloat(),
            cy + (minLen * sin(minAngle)).toFloat(),
            minuteHandPaint,
        )

        // Center pivot
        canvas.drawCircle(cx, cy, 3.2f * d, centerDotPaint)
    }
}
