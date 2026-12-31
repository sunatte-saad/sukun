package sukun.minimalist.app.launcher.com.ui

import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.databinding.FragmentPrayerAnalyticsBinding
import sukun.minimalist.app.launcher.com.helper.dpToPx
import sukun.minimalist.app.launcher.com.helper.applySystemBarInsets
import sukun.minimalist.app.launcher.com.helper.formatPrayerClockTime
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.helper.getTodayPrayerStartMillis
import sukun.minimalist.app.launcher.com.helper.showToast
import sukun.minimalist.app.launcher.com.helper.sync.AnalyticsRollupManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class PrayerAnalyticsFragment : Fragment() {

    private var _binding: FragmentPrayerAnalyticsBinding? = null
    private val binding get() = _binding!!

    private val prayers = Constants.Prayer.ALL

    private enum class ExpandedDetail { NONE, MONTH, YEAR }
    private var expandedDetail: ExpandedDetail = ExpandedDetail.NONE
    private var lastMonthShort: String = ""
    private var lastYearPrefix: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentPrayerAnalyticsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.root.applySystemBarInsets()
        binding.cardMonthTile.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            expandedDetail = if (expandedDetail == ExpandedDetail.MONTH) ExpandedDetail.NONE else ExpandedDetail.MONTH
            applyExpandedDetailState()
        }
        binding.cardYearTile.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            expandedDetail = if (expandedDetail == ExpandedDetail.YEAR) ExpandedDetail.NONE else ExpandedDetail.YEAR
            applyExpandedDetailState()
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding == null) return
        AnalyticsRollupManager.ensureCurrent(requireContext())
        populate()
    }

    private fun populate() {
        val ctx = context ?: return
        val prefs = Prefs(ctx)
        val cal = Calendar.getInstance()
        val monthFull = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date())
        val monthShort = SimpleDateFormat("MMMM", Locale.getDefault()).format(Date())
        val yearPrefix = String.format(Locale.US, "%04d", cal.get(Calendar.YEAR))

        val daysElapsedInMonth = cal.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
        val daysElapsedInYear = cal.get(Calendar.DAY_OF_YEAR).coerceAtLeast(1)

        val todayKeys = AnalyticsRollupManager.todayPrayerKeys(prefs)
        val monthCounts = AnalyticsRollupManager.monthPrayerDayCounts(prefs)
        val yearCounts = AnalyticsRollupManager.yearPrayerDayCounts(prefs)

        // Today hero card
        val todayCount = prayers.count { it in todayKeys }
        binding.tvTodaySummary.text = "$todayCount / ${prayers.size}"
        binding.pbTodayProgress.progress = todayCount
        populateTodayPills(todayKeys)

        // Summary metric tiles
        lastMonthShort = monthShort
        lastYearPrefix = yearPrefix
        val monthTotalPrayed = prayers.sumOf { monthCounts[it] ?: 0 }
        val monthTotalPossible = daysElapsedInMonth * prayers.size
        val monthPct = ((monthTotalPrayed * 100f) / monthTotalPossible).toInt().coerceIn(0, 100)
        binding.tvMonthTilePercent.text = "$monthPct%"
        binding.tvMonthTileSub.text = "$monthTotalPrayed / $monthTotalPossible"

        val yearTotalPrayed = prayers.sumOf { yearCounts[it] ?: 0 }
        val yearTotalPossible = daysElapsedInYear * prayers.size
        val yearPct = ((yearTotalPrayed * 100f) / yearTotalPossible).toInt().coerceIn(0, 100)
        binding.tvYearTilePercent.text = "$yearPct%"
        binding.tvYearTileSub.text = "$yearTotalPrayed / $yearTotalPossible"

        // Breakdowns (shown only when the user taps Month or Year)
        binding.tvMonthHeader.text = monthFull
        populateBreakdown(binding.monthBreakdownContainer, monthCounts, daysElapsedInMonth)

        binding.tvYearHeader.text = yearPrefix
        populateBreakdown(binding.yearBreakdownContainer, yearCounts, daysElapsedInYear)

        applyExpandedDetailState()
    }

    private fun applyExpandedDetailState() {
        val monthOpen = expandedDetail == ExpandedDetail.MONTH
        val yearOpen = expandedDetail == ExpandedDetail.YEAR
        binding.cardMonthBreakdown.isVisible = monthOpen
        binding.cardYearBreakdown.isVisible = yearOpen
        binding.tvMonthTileLabel.text = if (monthOpen) "$lastMonthShort ▴" else "$lastMonthShort ▾"
        binding.tvYearTileLabel.text = if (yearOpen) "$lastYearPrefix ▴" else "$lastYearPrefix ▾"
        binding.cardMonthTile.alpha = if (yearOpen) 0.72f else 1f
        binding.cardYearTile.alpha = if (monthOpen) 0.72f else 1f
    }

    private fun populateTodayPills(prayedKeys: Set<String>) {
        val ctx = context ?: return
        val container = binding.todayPrayersRow
        container.removeAllViews()

        val primaryColor = ctx.getColorFromAttr(R.attr.primaryColor)
        val inverseColor = ctx.getColorFromAttr(R.attr.primaryInverseColor)
        val mutedColor = ctx.getColorFromAttr(R.attr.primaryColorTrans80)
        val marginH = 3.dpToPx()
        val prefs = Prefs(ctx)
        val nowMillis = System.currentTimeMillis()
        val prayerStarts = getTodayPrayerStartMillis(prefs, Date(nowMillis))
        val use24h = prefs.timeFormat24h

        prayers.forEach { key ->
            val prayed = key in prayedKeys
            val startMillis = prayerStarts[key] ?: 0L
            val isDue = startMillis <= nowMillis
            val pill = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundResource(
                    if (prayed) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected
                )
                alpha = if (prayed || isDue) 1f else 0.42f
                setPadding(4.dpToPx(), 10.dpToPx(), 4.dpToPx(), 10.dpToPx())
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f,
                ).apply {
                    marginStart = marginH
                    marginEnd = marginH
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { view ->
                    if (!prayed && !isDue) {
                        val timeText = if (startMillis > 0L) " (${formatPrayerClockTime(startMillis, use24h)})" else ""
                        ctx.showToast("${getPrayerDisplayName(key)} time hasn't started yet$timeText")
                        return@setOnClickListener
                    }
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (prayed) {
                        AnalyticsRollupManager.onPrayerUnmarked(ctx, key)
                    } else {
                        AnalyticsRollupManager.onPrayerMarked(ctx, key)
                    }
                    populate()
                }
            }

            val markView = TextView(ctx).apply {
                text = if (prayed) "✓" else "·"
                textSize = 15f
                setTextColor(if (prayed) inverseColor else mutedColor)
                gravity = Gravity.CENTER
            }
            val labelView = TextView(ctx).apply {
                text = getPrayerShortName(key)
                textSize = 11f
                maxLines = 1
                setTextColor(if (prayed) inverseColor else primaryColor)
                gravity = Gravity.CENTER
                setPadding(0, 2.dpToPx(), 0, 0)
            }
            pill.addView(markView)
            pill.addView(labelView)
            container.addView(pill)
        }
    }

    private fun populateBreakdown(
        container: LinearLayout,
        counts: Map<String, Int>,
        totalDays: Int,
    ) {
        val inflater = LayoutInflater.from(container.context)
        container.removeAllViews()
        val safeTotal = totalDays.coerceAtLeast(1)

        prayers.forEach { key ->
            val row = inflater.inflate(R.layout.item_prayer_stat_row, container, false)
            val prayed = (counts[key] ?: 0).coerceAtLeast(0)
            val pct = ((prayed * 100f) / safeTotal).toInt().coerceIn(0, 100)

            row.findViewById<TextView>(R.id.tvPrayerRowName).text = getPrayerDisplayName(key)
            row.findViewById<TextView>(R.id.tvPrayerRowCount).text = "$prayed / $safeTotal"
            row.findViewById<TextView>(R.id.tvPrayerRowPercent).text = "$pct%"
            row.findViewById<ProgressBar>(R.id.pbPrayerRow).progress = pct

            container.addView(row)
        }
    }

    private fun getPrayerDisplayName(key: String): String {
        return getString(
            when (key) {
                Constants.Prayer.FAJR -> R.string.prayer_fajr
                Constants.Prayer.DHUHR -> R.string.prayer_dhuhr
                Constants.Prayer.ASR -> R.string.prayer_asr
                Constants.Prayer.MAGHRIB -> R.string.prayer_maghrib
                Constants.Prayer.ISHA -> R.string.prayer_isha
                else -> R.string.prayer_time_now
            },
        )
    }

    private fun getPrayerShortName(key: String): String {
        val full = getPrayerDisplayName(key)
        return if (full.length > 5) full.take(4) else full
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
