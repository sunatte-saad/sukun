package sukun.minimalist.app.launcher.com.ui

import android.animation.ValueAnimator
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.helper.dpToPx
import sukun.minimalist.app.launcher.com.widget.DayProgressRingView
import kotlin.math.abs

/**
 * Full-screen, swipeable, calm editorial App Tour with top story progress bars,
 * live animated DayProgressRingView hero, feature showcases, and 1-tap default launcher finish.
 */
class AppTourController(
    private val overlay: View,
    private val isDefaultLauncher: () -> Boolean,
    private val onRequestDefaultLauncher: () -> Unit,
    private val onFinished: () -> Unit,
    private val onSlideChanged: (Int) -> Unit = {},
) {

    private data class Slide(
        val eyebrow: String,
        val title: String,
        val body: String,
        val heroId: Int,
    )

    private val slides = listOf(
        Slide(
            eyebrow = "01 · WELCOME",
            title = "Meet Sukun",
            body = "A quiet, wallpaper-led home screen crafted for presence, focus, and daily peace.",
            heroId = R.id.tourHeroSlide0,
        ),
        Slide(
            eyebrow = "02 · EFFORTLESS FLOW",
            title = "Everything in one gesture",
            body = "Swipe up for all apps, long-press Home for Settings, double-tap for Focus Mode, or long-press any Home app to change or remove it.",
            heroId = R.id.tourHeroSlide1,
        ),
        Slide(
            eyebrow = "03 · PROTECT YOUR ATTENTION",
            title = "Focus Mode & Mindful Morning",
            body = "Lock away distracting apps during deep work, protect your mornings with Gentle Nudge or Full Block, and build a daily focus streak.",
            heroId = R.id.tourHeroSlide2,
        ),
        Slide(
            eyebrow = "04 · DAILY RHYTHM",
            title = "Prayer, Quotes & Chime",
            body = "Live prayer countdown & streak analytics, 1,200+ daily Qur'an verses, Duas & wisdom quotes on Home, Weather, Tasks, and Hourly Chime.",
            heroId = R.id.tourHeroSlide3,
        ),
        Slide(
            eyebrow = "05 · SMART HABITS",
            title = "Insights, Limits & Check-ins",
            body = "Screen Time detects your usage patterns with tailored advice. Set daily App Limits, and let Gentle Check-ins catch mindless scrolling.",
            heroId = R.id.tourHeroSlide4,
        ),
        Slide(
            eyebrow = "06 · MAKE IT YOURS",
            title = "Clocks, Fonts & HD Wallpapers",
            body = "Pick from 4 clock styles (Standard, Stacked, Zen Analog, Day Ring), 5 curated fonts, Ambient auto-theme, Calm Monochrome icons & daily HD wallpapers.",
            heroId = R.id.tourHeroSlide5,
        ),
        Slide(
            eyebrow = "07 · READY FOR CALM",
            title = "Make Sukun your home",
            body = "Set Sukun as your default home app so every unlock begins without noise.",
            heroId = R.id.tourHeroSlide6,
        ),
    )

    val lastSlideIndex: Int get() = slides.lastIndex

    private var currentIndex = 0
    private var awaitingDefaultLauncher = false
    private var ringAnimator: ValueAnimator? = null
    private val storyBarsContainer: LinearLayout = overlay.findViewById(R.id.tourStoryBars)
    private val tourRoot: View = overlay.findViewById(R.id.appTourRoot)
    private val stage: View = overlay.findViewById(R.id.tourStage)
    private val copyContainer: View = overlay.findViewById(R.id.tourCopyContainer)
    private val tvEyebrow: TextView = overlay.findViewById(R.id.tvTourEyebrow)
    private val tvTitle: TextView = overlay.findViewById(R.id.tvTourTitle)
    private val tvBody: TextView = overlay.findViewById(R.id.tvTourBody)
    private val btnBack: TextView = overlay.findViewById(R.id.btnTourBack)
    private val btnNext: TextView = overlay.findViewById(R.id.btnTourNext)
    private val btnSkip: TextView = overlay.findViewById(R.id.btnTourSkip)
    private val heroRing: DayProgressRingView = overlay.findViewById(R.id.tourHeroRing)
    private val heroViews: List<View> = slides.map { overlay.findViewById(it.heroId) }

    init {
        applyInsets()
        initGestures()
        btnSkip.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            dismiss()
            onFinished()
        }
        btnBack.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (currentIndex > 0) showSlide(currentIndex - 1, forward = false)
        }
        btnNext.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            if (currentIndex < slides.lastIndex) {
                showSlide(currentIndex + 1, forward = true)
            } else if (isDefaultLauncher()) {
                awaitingDefaultLauncher = false
                dismiss()
                onFinished()
            } else {
                awaitingDefaultLauncher = true
                onRequestDefaultLauncher()
            }
        }
    }

    private fun applyInsets() {
        val baseTop = 20.dpToPx(overlay)
        val baseBottom = 24.dpToPx(overlay)
        val baseH = 24.dpToPx(overlay)
        ViewCompat.setOnApplyWindowInsetsListener(tourRoot) { view, insets ->
            val sys = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                baseH + sys.left,
                baseTop + sys.top,
                baseH + sys.right,
                baseBottom + sys.bottom,
            )
            insets
        }
    }

    private fun initGestures() {
        val detector = GestureDetector(
            overlay.context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float,
                ): Boolean {
                    val start = e1 ?: return false
                    val dx = e2.x - start.x
                    val dy = e2.y - start.y
                    if (abs(dx) > abs(dy) && abs(dx) > 80f) {
                        if (dx < 0 && currentIndex < slides.lastIndex) {
                            overlay.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            showSlide(currentIndex + 1, forward = true)
                            return true
                        } else if (dx > 0 && currentIndex > 0) {
                            overlay.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            showSlide(currentIndex - 1, forward = false)
                            return true
                        }
                    }
                    return false
                }
            },
        )
        overlay.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            true
        }
    }

    fun show(startIndex: Int = 0) {
        val clamped = startIndex.coerceIn(0, slides.lastIndex)
        currentIndex = clamped
        awaitingDefaultLauncher = false
        overlay.alpha = 0f
        overlay.visibility = View.VISIBLE
        overlay.animate().alpha(1f).setDuration(240L).start()
        ViewCompat.requestApplyInsets(tourRoot)
        showSlide(clamped, forward = true, animate = false)
    }

    fun refreshDefaultLauncherState() {
        if (!overlay.isVisible) return
        if (currentIndex == slides.lastIndex) {
            if (isDefaultLauncher()) {
                if (awaitingDefaultLauncher) {
                    awaitingDefaultLauncher = false
                    dismiss()
                    onFinished()
                    return
                }
                tvTitle.text = "You're all set"
                tvBody.text = "Sukun is already your default home app. Enjoy a calmer phone."
            }
            updateActionButtons()
        }
    }

    fun dismiss() {
        ringAnimator?.cancel()
        overlay.animate().cancel()
        overlay.visibility = View.GONE
    }

    fun isShowing(): Boolean = overlay.isVisible

    fun handleBack(): Boolean {
        if (!overlay.isVisible) return false
        if (currentIndex > 0) {
            showSlide(currentIndex - 1, forward = false)
        } else {
            dismiss()
            onFinished()
        }
        return true
    }

    private fun showSlide(index: Int, forward: Boolean, animate: Boolean = true) {
        currentIndex = index.coerceIn(0, slides.lastIndex)
        onSlideChanged(currentIndex)
        val slide = slides[currentIndex]

        heroViews.forEachIndexed { i, view ->
            view.isVisible = i == currentIndex
        }

        tvEyebrow.text = slide.eyebrow
        tvTitle.text = slide.title
        tvBody.text = slide.body

        if (currentIndex == slides.lastIndex && isDefaultLauncher()) {
            tvTitle.text = "You're all set"
            tvBody.text = "Sukun is already your default home app. Enjoy a calmer phone."
        }

        renderStoryBars()
        updateActionButtons()

        if (animate) {
            val shift = (if (forward) 24 else -24).dpToPx(overlay).toFloat()
            listOf(stage, copyContainer).forEach { v ->
                v.animate().cancel()
                v.alpha = 0f
                v.translationX = shift
                v.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(260L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }

        if (currentIndex == 0) {
            animateHeroRing()
        } else {
            ringAnimator?.cancel()
        }
    }

    private fun animateHeroRing() {
        ringAnimator?.cancel()
        heroRing.setElapsedFraction(0f)
        ringAnimator = ValueAnimator.ofFloat(0.05f, 0.72f).apply {
            duration = 1100L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                heroRing.setElapsedFraction(anim.animatedValue as Float)
            }
            start()
        }
    }

    private fun renderStoryBars() {
        storyBarsContainer.removeAllViews()
        val gap = 3.dpToPx(overlay)
        for (i in slides.indices) {
            val bar = View(overlay.context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f,
                ).apply {
                    marginStart = if (i == 0) 0 else gap
                    marginEnd = if (i == slides.lastIndex) 0 else gap
                }
                setBackgroundResource(
                    if (i <= currentIndex) R.drawable.bg_onboarding_dot_selected
                    else R.drawable.bg_onboarding_dot_unselected
                )
                alpha = if (i <= currentIndex) 1f else 0.45f
            }
            storyBarsContainer.addView(bar)
        }
    }

    private fun updateActionButtons() {
        val isFirst = currentIndex == 0
        val isLast = currentIndex == slides.lastIndex
        val alreadyDefault = isDefaultLauncher()

        btnBack.isVisible = !isFirst
        btnSkip.isVisible = !(isLast && alreadyDefault)
        btnNext.text = when {
            isFirst -> "Begin tour"
            isLast && alreadyDefault -> "Start using Sukun"
            isLast -> "Set Sukun as default"
            else -> "Continue"
        }
    }

    private fun Int.dpToPx(view: View): Int =
        (this * view.resources.displayMetrics.density).toInt()
}
