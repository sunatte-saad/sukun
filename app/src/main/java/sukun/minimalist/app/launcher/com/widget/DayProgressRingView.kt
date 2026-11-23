package sukun.minimalist.app.launcher.com.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class DayProgressRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val ringBounds = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tipGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tipDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private var elapsedFraction: Float = 0f
    private var tipRadius: Float = 0f

    init {
        refreshThemeColors()
    }

    private fun refreshThemeColors() {
        val ringColor = context.getColorFromAttr(R.attr.primaryColor)
        trackPaint.color = ColorUtils.setAlphaComponent(ringColor, 46)
        progressPaint.color = ColorUtils.setAlphaComponent(ringColor, 235)
        tipGlowPaint.color = ColorUtils.setAlphaComponent(ringColor, 64)
        tipDotPaint.color = ringColor
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshThemeColors()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        refreshThemeColors()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val minDim = min(w, h)
        val strokeWidth = minDim * 0.022f
        trackPaint.strokeWidth = strokeWidth
        progressPaint.strokeWidth = strokeWidth
        tipRadius = strokeWidth * 0.95f

        val inset = strokeWidth / 2f + minDim * 0.08f
        ringBounds.set(inset, inset, w - inset, h - inset)
    }

    fun setElapsedFraction(value: Float) {
        val boundedValue = value.coerceIn(0f, 1f)
        if (elapsedFraction == boundedValue) return
        elapsedFraction = boundedValue
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (ringBounds.isEmpty) return

        val startAngle = 110f
        val totalSweep = 320f
        val activeSweep = totalSweep * elapsedFraction
        canvas.drawArc(ringBounds, startAngle, totalSweep, false, trackPaint)
        if (activeSweep > 0.5f) {
            canvas.drawArc(ringBounds, startAngle, activeSweep, false, progressPaint)
            val endAngleRad = Math.toRadians((startAngle + activeSweep).toDouble())
            val cx = ringBounds.centerX() + (ringBounds.width() / 2f) * cos(endAngleRad).toFloat()
            val cy = ringBounds.centerY() + (ringBounds.height() / 2f) * sin(endAngleRad).toFloat()
            canvas.drawCircle(cx, cy, tipRadius * 1.9f, tipGlowPaint)
            canvas.drawCircle(cx, cy, tipRadius, tipDotPaint)
        }
    }
}
