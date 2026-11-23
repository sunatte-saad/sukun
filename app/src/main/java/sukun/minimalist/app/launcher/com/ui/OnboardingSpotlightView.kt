package sukun.minimalist.app.launcher.com.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import sukun.minimalist.app.launcher.com.R

/**
 * Dims the screen and leaves a softly breathing, morphing rounded opening around the tour target.
 */
class OnboardingSpotlightView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val creamColor = ContextCompat.getColor(context, R.color.cream)

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        alpha = 156
    }
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = creamColor
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        color = ColorUtils.setAlphaComponent(creamColor, 90)
    }

    private val hole = RectF()
    private val startHole = RectF()
    private val targetHole = RectF()
    private val nextHole = RectF()
    private val haloRect = RectF()
    private val defaultBoundsRect = RectF()
    private val originLocation = IntArray(2)
    private val targetLocation = IntArray(2)
    private var hasHole = false
    private val cornerRadius = 18f * density
    private val holePadding = 8f * density

    private var pulseFraction = 0f
    private var morphAnimator: ValueAnimator? = null
    private val pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1600L
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            pulseFraction = it.animatedValue as Float
            if (hasHole && visibility == VISIBLE) invalidate()
        }
    }

    private var target: View? = null
    private var boundsOnScreen: ((View) -> RectF)? = null
    private var preDrawAttached = false

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        updateHole()
        true
    }

    init {
        setWillNotDraw(false)
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun track(view: View, bounds: ((View) -> RectF)? = null) {
        if (target !== view) {
            detachTarget()
            target = view
        }
        boundsOnScreen = bounds
        updateHole()
        setSpotlightShown(true)
        ensurePreDraw()
        if (!pulseAnimator.isStarted) pulseAnimator.start()
    }

    fun refresh() {
        if (target != null) updateHole()
    }

    fun clear() {
        detachTarget()
        removePreDraw()
        morphAnimator?.cancel()
        pulseAnimator.cancel()
        if (hasHole) {
            hasHole = false
            invalidate()
        }
        setSpotlightShown(false)
    }

    fun clearIfInside(root: View) {
        val tracked = target ?: return
        if (tracked === root || tracked.isDescendantOf(root)) clear()
    }

    private fun detachTarget() {
        target = null
        boundsOnScreen = null
    }

    private fun ensurePreDraw() {
        if (preDrawAttached) return
        val observer = viewTreeObserver
        if (!observer.isAlive) return
        observer.addOnPreDrawListener(preDrawListener)
        preDrawAttached = true
    }

    private fun removePreDraw() {
        if (!preDrawAttached) return
        val observer = viewTreeObserver
        if (observer.isAlive) observer.removeOnPreDrawListener(preDrawListener)
        preDrawAttached = false
    }

    private fun updateHole() {
        val view = target
        val hasNext = if (view == null || !view.isAttachedToWindow || view.width == 0 || view.height == 0) {
            false
        } else {
            val screen = boundsOnScreen?.invoke(view) ?: defaultBounds(view)
            if (screen.width() < 1f || screen.height() < 1f) {
                false
            } else {
                getLocationOnScreen(originLocation)
                nextHole.set(
                    screen.left - originLocation[0],
                    screen.top - originLocation[1],
                    screen.right - originLocation[0],
                    screen.bottom - originLocation[1],
                )
                true
            }
        }
        if (!hasNext) {
            if (hasHole) {
                hasHole = false
                invalidate()
            }
            return
        }
        if (hasHole && targetHole == nextHole) return
        val shouldMorph = hasHole && (
            kotlin.math.abs(targetHole.top - nextHole.top) > 12f ||
                kotlin.math.abs(targetHole.left - nextHole.left) > 12f
            )
        targetHole.set(nextHole)
        if (!shouldMorph) {
            morphAnimator?.cancel()
            hole.set(nextHole)
            hasHole = true
            invalidate()
        } else {
            startHole.set(hole)
            morphAnimator?.cancel()
            morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 280L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    val f = anim.animatedValue as Float
                    hole.set(
                        startHole.left + (targetHole.left - startHole.left) * f,
                        startHole.top + (targetHole.top - startHole.top) * f,
                        startHole.right + (targetHole.right - startHole.right) * f,
                        startHole.bottom + (targetHole.bottom - startHole.bottom) * f,
                    )
                    invalidate()
                }
                start()
            }
        }
    }

    private fun defaultBounds(view: View): RectF {
        view.getLocationOnScreen(targetLocation)
        defaultBoundsRect.set(
            targetLocation[0] - holePadding,
            targetLocation[1] - holePadding,
            targetLocation[0] + view.width + holePadding,
            targetLocation[1] + view.height + holePadding,
        )
        return defaultBoundsRect
    }

    private fun setSpotlightShown(shown: Boolean) {
        val next = if (shown) VISIBLE else INVISIBLE
        if (visibility == next) return
        val parentGroup = parent as? ViewGroup
        val transition = parentGroup?.layoutTransition
        parentGroup?.layoutTransition = null
        visibility = next
        parentGroup?.layoutTransition = transition
    }

    override fun onDraw(canvas: Canvas) {
        val checkpoint = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        if (hasHole) {
            canvas.drawRoundRect(hole, cornerRadius, cornerRadius, clearPaint)
        }
        canvas.restoreToCount(checkpoint)
        if (hasHole) {
            val haloSpread = (3f + 5f * pulseFraction) * density
            haloRect.set(
                hole.left - haloSpread,
                hole.top - haloSpread,
                hole.right + haloSpread,
                hole.bottom + haloSpread,
            )
            haloPaint.alpha = (95 - (65 * pulseFraction)).toInt().coerceIn(20, 110)
            canvas.drawRoundRect(haloRect, cornerRadius + haloSpread * 0.5f, cornerRadius + haloSpread * 0.5f, haloPaint)
            canvas.drawRoundRect(hole, cornerRadius, cornerRadius, ringPaint)
        }
    }

    override fun onDetachedFromWindow() {
        removePreDraw()
        morphAnimator?.cancel()
        pulseAnimator.cancel()
        super.onDetachedFromWindow()
    }
}

private fun View.isDescendantOf(root: View): Boolean {
    var parentView = parent
    while (parentView is View) {
        if (parentView === root) return true
        parentView = parentView.parent
    }
    return false
}
