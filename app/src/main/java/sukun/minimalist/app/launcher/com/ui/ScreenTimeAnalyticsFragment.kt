package sukun.minimalist.app.launcher.com.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sukun.minimalist.app.launcher.com.MainActivity
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.AppCooldownManager
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.databinding.FragmentScreenTimeAnalyticsBinding
import sukun.minimalist.app.launcher.com.helper.PremiumAccess
import sukun.minimalist.app.launcher.com.helper.appUsagePermissionGranted
import sukun.minimalist.app.launcher.com.helper.applySystemBarInsets
import sukun.minimalist.app.launcher.com.helper.formattedTimeSpent
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.helper.usageStats.ComponentForegroundStat
import sukun.minimalist.app.launcher.com.helper.usageStats.EventLogWrapper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ScreenTimeAnalyticsFragment : Fragment() {

    private var _binding: FragmentScreenTimeAnalyticsBinding? = null
    private val binding get() = _binding!!
    private var autoLaunchedUsageSettings = false
    private var loadJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentScreenTimeAnalyticsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.root.applySystemBarInsets()
        binding.btnGrantUsageAccess.setOnClickListener {
            openUsageAccessSettings()
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && requireContext().appUsagePermissionGranted()) {
            binding.noPermissionContainer.visibility = View.GONE
            binding.statsContainer.visibility = View.VISIBLE
            populate()
        } else {
            binding.noPermissionContainer.visibility = View.VISIBLE
            binding.statsContainer.visibility = View.GONE
            if (!autoLaunchedUsageSettings) {
                autoLaunchedUsageSettings = true
                openUsageAccessSettings()
            }
        }
    }

    private fun openUsageAccessSettings() {
        val ctx = context ?: return
        try {
            startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    data = Uri.fromParts("package", ctx.packageName, null)
                },
            )
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.LOLLIPOP)
    private fun populate() {
        val ctx = context ?: return
        val cached = cachedStats
        val cacheFresh = cached != null && (System.currentTimeMillis() - cachedAtMs) < CACHE_TTL_MS

        if (cached != null) {
            renderStats(ctx, cached)
            if (cacheFresh) return
        } else {
            binding.tvTodayTotal.text = getString(R.string.screen_time_loading)
            binding.tvTodayDelta.text = ""
            binding.tvWeekAvgValue.text = "—"
            binding.tvMonthTotalValue.text = "—"
            binding.tvMonthAvgSub.text = ""
            binding.weekBreakdownContainer.removeAllViews()
        }

        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            // Stage 1: Fast 7-day query (no slow guardian IPC) so Today + Week appear near-instantly
            val weekStage = withContext(Dispatchers.IO) { queryWeekStage(ctx) }
            val views = _binding ?: return@launch
            if (weekStage == null) {
                if (cached == null) {
                    views.tvTodayTotal.text = ctx.getString(R.string.screen_time_load_failed)
                    views.tvTodayDelta.text = ""
                    views.weekBreakdownContainer.removeAllViews()
                }
                return@launch
            }

            renderStats(ctx, weekStage.partialStats)

            // Stage 2: If month has > 7 days elapsed, fetch only the remaining earlier days of the month
            val finalStats = if (weekStage.daysElapsed > 7) {
                withContext(Dispatchers.IO) { completeMonthStage(ctx, weekStage) }
            } else {
                weekStage.partialStats
            }

            if (_binding == null) return@launch
            cachedStats = finalStats
            cachedAtMs = System.currentTimeMillis()
            renderStats(ctx, finalStats)
        }
    }

    private fun renderStats(ctx: Context, stats: ScreenStats) {
        val views = _binding ?: return
        views.tvTodayTotal.text = ctx.formattedTimeSpent(stats.todayMs)
        val avgFormatted = ctx.formattedTimeSpent(stats.weekAvgMs)
        views.tvTodayDelta.text = when {
            stats.weekAvgMs <= 0L -> "Avg: $avgFormatted"
            stats.todayMs < stats.weekAvgMs -> "Below 7-day avg ($avgFormatted)"
            stats.todayMs > stats.weekAvgMs -> "Above 7-day avg ($avgFormatted)"
            else -> "On par with 7-day avg ($avgFormatted)"
        }

        views.tvWeekAvgValue.text = avgFormatted
        views.tvWeekAvgSub.text = "Past 7 days"
        views.tvMonthTileLabel.text = stats.monthShort
        if (stats.monthReady) {
            views.tvMonthTotalValue.text = ctx.formattedTimeSpent(stats.monthTotalMs)
            views.tvMonthAvgSub.text = "Avg ${ctx.formattedTimeSpent(stats.monthAvgMs)}/day"
        } else {
            views.tvMonthTotalValue.text = "…"
            views.tvMonthAvgSub.text = ""
        }

        views.tvWeekHeader.text = stats.weekHeader
        populateWeekBreakdown(ctx, stats.weekDays)
        renderUsageInsight(ctx, stats.insight)
        renderTopApps(ctx, stats.topApps)
    }

    private fun renderTopApps(ctx: Context, apps: List<AppUsageStat>) {
        val views = _binding ?: return
        if (apps.isEmpty()) {
            views.topAppsCard.visibility = View.GONE
            return
        }
        views.topAppsCard.visibility = View.VISIBLE
        val container = views.topAppsContainer
        container.removeAllViews()

        val prefs = Prefs(ctx)
        val cooldownManager = AppCooldownManager(prefs)
        val primaryColor = ctx.getColorFromAttr(R.attr.primaryColor)
        val mutedColor = ctx.getColorFromAttr(R.attr.primaryColorTrans50)
        val d = resources.displayMetrics.density

        fun formatLimitChip(pkg: String): String {
            val cfg = cooldownManager.getConfig(pkg) ?: return "Set limit"
            val parts = mutableListOf<String>()
            if (cfg.maxDurationMinutes > 0) parts.add("${cfg.maxDurationMinutes}m")
            if (cfg.maxOpens > 0) parts.add("${cfg.maxOpens}×")
            return if (parts.isEmpty()) "Set limit" else parts.joinToString(" · ")
        }

        apps.forEachIndexed { idx, app ->
            val bgRes = when {
                apps.size == 1 -> R.drawable.bg_m3_group_single
                idx == 0 -> R.drawable.bg_m3_group_top
                idx == apps.lastIndex -> R.drawable.bg_m3_group_bottom
                else -> R.drawable.bg_m3_group_middle
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(bgRes)
                setPadding((14 * d).toInt(), (11 * d).toInt(), (14 * d).toInt(), (11 * d).toInt())
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { if (idx > 0) topMargin = (3 * d).toInt() }
            }

            val leftCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            leftCol.addView(TextView(ctx).apply {
                text = app.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                setTextColor(primaryColor)
                maxLines = 1
            })
            leftCol.addView(TextView(ctx).apply {
                text = ctx.formattedTimeSpent(app.ms)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(mutedColor)
                setPadding(0, (2 * d).toInt(), 0, 0)
            })

            val limitBadge = TextView(ctx).apply {
                text = formatLimitChip(app.packageName)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(primaryColor)
                setBackgroundResource(R.drawable.bg_chip_unselected)
                setPadding((10 * d).toInt(), (5 * d).toInt(), (10 * d).toInt(), (5 * d).toInt())
            }

            row.addView(leftCol)
            row.addView(limitBadge)
            row.setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (!PremiumAccess.hasPremiumAccess(prefs)) {
                    (activity as? MainActivity)?.showUpgradeDialog()
                    return@setOnClickListener
                }
                SettingsDialogsHelper.showEditLimitDialog(
                    context = ctx,
                    appLabel = app.label,
                    appPackage = app.packageName,
                    cm = cooldownManager,
                ) {
                    limitBadge.text = formatLimitChip(app.packageName)
                }
            }
            container.addView(row)
        }
    }

    private fun renderUsageInsight(ctx: Context, insight: UsageInsight?) {
        val views = _binding ?: return
        if (insight == null) {
            views.usageAdviceCard.visibility = View.GONE
            return
        }
        views.usageAdviceCard.visibility = View.VISIBLE
        views.tvUsagePatternBadge.text = insight.badge
        views.tvUsageAdviceTitle.text = insight.headline
        views.tvUsageAdviceBody.text = insight.advice

        val container = views.usageCategoriesContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(container.context)
        val total = insight.categories.sumOf { it.ms }.coerceAtLeast(1L)

        insight.categories.forEach { cat ->
            val row = inflater.inflate(R.layout.item_prayer_stat_row, container, false)
            val pct = ((cat.ms * 100f) / total).toInt().coerceIn(0, 100)
            row.findViewById<TextView>(R.id.tvPrayerRowName).text = cat.name
            row.findViewById<TextView>(R.id.tvPrayerRowCount).apply {
                text = ctx.formattedTimeSpent(cat.ms)
                alpha = 0.85f
            }
            row.findViewById<TextView>(R.id.tvPrayerRowPercent).apply {
                text = "$pct%"
                visibility = View.VISIBLE
            }
            row.findViewById<ProgressBar>(R.id.pbPrayerRow).progress = pct
            container.addView(row)
        }
    }

    private fun populateWeekBreakdown(ctx: Context, days: List<DayStat>) {
        val container = _binding?.weekBreakdownContainer ?: return
        val inflater = LayoutInflater.from(container.context)
        container.removeAllViews()
        val maxDayMs = days.maxOfOrNull { it.ms } ?: 0L

        days.forEach { day ->
            val row = inflater.inflate(R.layout.item_prayer_stat_row, container, false)
            val pct = if (maxDayMs > 0L) {
                ((day.ms * 100f) / maxDayMs).toInt().coerceIn(0, 100)
            } else {
                0
            }

            row.findViewById<TextView>(R.id.tvPrayerRowName).text = day.label
            row.findViewById<TextView>(R.id.tvPrayerRowCount).apply {
                text = ctx.formattedTimeSpent(day.ms)
                alpha = 0.85f
                (layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd = 0
            }
            row.findViewById<TextView>(R.id.tvPrayerRowPercent).visibility = View.GONE
            row.findViewById<ProgressBar>(R.id.pbPrayerRow).progress = pct

            container.addView(row)
        }
    }

    private data class DayStat(
        val label: String,
        val ms: Long,
    )

    private data class CategoryStat(
        val name: String,
        val ms: Long,
    )

    private data class AppUsageStat(
        val packageName: String,
        val label: String,
        val ms: Long,
    )

    private data class UsageInsight(
        val badge: String,
        val headline: String,
        val advice: String,
        val categories: List<CategoryStat>,
    )

    private data class ScreenStats(
        val todayMs: Long,
        val weekAvgMs: Long,
        val weekHeader: String,
        val weekDays: List<DayStat>,
        val monthShort: String,
        val monthTotalMs: Long,
        val monthAvgMs: Long,
        val monthReady: Boolean = true,
        val insight: UsageInsight? = null,
        val topApps: List<AppUsageStat> = emptyList(),
    )

    private data class WeekStageResult(
        val partialStats: ScreenStats,
        val weekStartMs: Long,
        val monthStartMs: Long,
        val daysElapsed: Int,
        val monthDaysIncludedInWeekMs: Long,
    )

    private fun midnightDaysAgo(daysAgo: Int): Long {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -daysAgo)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** Single-pass O(N) bucketing of foreground intervals into day buckets [0 = today, 1 = yesterday, ...]. */
    private fun bucketByDays(
        stats: List<ComponentForegroundStat>,
        dayStarts: LongArray,
        dayEnds: LongArray,
    ): LongArray {
        val totals = LongArray(dayStarts.size)
        for (stat in stats) {
            val s = stat.beginTime
            val e = stat.endTime
            if (e <= s) continue
            for (i in dayStarts.indices) {
                if (e <= dayStarts[i] || s >= dayEnds[i]) continue
                val overlapStart = maxOf(s, dayStarts[i])
                val overlapEnd = minOf(e, dayEnds[i])
                if (overlapEnd > overlapStart) {
                    totals[i] += (overlapEnd - overlapStart)
                }
            }
        }
        return totals
    }

    private fun queryWeekStage(ctx: Context): WeekStageResult? {
        val wrapper = EventLogWrapper(ctx)
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val daysElapsed = cal.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)

        val dayStarts = LongArray(7) { midnightDaysAgo(it) }
        val dayEnds = LongArray(7) { i -> if (i == 0) now else dayStarts[i - 1] }
        val weekStartMs = dayStarts[6]
        val monthStartMs = midnightDaysAgo(daysElapsed - 1)

        val foregroundStats = try {
            wrapper.getForegroundStatsByTimestamps(
                start = weekStartMs,
                end = now,
                validateUnmatchedCloses = false,
            )
        } catch (_: Exception) {
            return null
        }

        val totals = bucketByDays(foregroundStats, dayStarts, dayEnds)
        val todayMs = totals[0]

        val dayDateFormat = SimpleDateFormat("EEE d MMM", Locale.getDefault())
        val weekDays = (0..6).map { daysAgo ->
            val c = Calendar.getInstance().also { it.add(Calendar.DAY_OF_YEAR, -daysAgo) }
            val label = if (daysAgo == 0) {
                ctx.getString(R.string.screen_time_today_label)
            } else {
                dayDateFormat.format(c.time)
            }
            DayStat(label = label, ms = totals[daysAgo])
        }
        val totalWeekMs = totals.sum()
        val weekAvgMs = totalWeekMs / 7
        val weekHeader = ctx.getString(R.string.screen_time_last_7_days)
        val monthShort = SimpleDateFormat("MMMM", Locale.getDefault()).format(Date())

        val daysInWeekPartOfMonth = minOf(daysElapsed, 7)
        var monthPartInWeekMs = 0L
        for (i in 0 until daysInWeekPartOfMonth) monthPartInWeekMs += totals[i]

        val monthAlreadyComplete = daysElapsed <= 7
        val insight = analyzeUsagePattern(ctx, foregroundStats, dayStarts[0], now)
        val topApps = computeTopApps(ctx, foregroundStats, dayStarts[0], now)
        val partial = ScreenStats(
            todayMs = todayMs,
            weekAvgMs = weekAvgMs,
            weekHeader = weekHeader,
            weekDays = weekDays,
            monthShort = monthShort,
            monthTotalMs = if (monthAlreadyComplete) monthPartInWeekMs else 0L,
            monthAvgMs = if (monthAlreadyComplete && daysElapsed > 0) monthPartInWeekMs / daysElapsed else 0L,
            monthReady = monthAlreadyComplete,
            insight = insight,
            topApps = topApps,
        )
        return WeekStageResult(
            partialStats = partial,
            weekStartMs = weekStartMs,
            monthStartMs = monthStartMs,
            daysElapsed = daysElapsed,
            monthDaysIncludedInWeekMs = monthPartInWeekMs,
        )
    }

    private fun completeMonthStage(ctx: Context, stage: WeekStageResult): ScreenStats {
        val wrapper = EventLogWrapper(ctx)
        val earlierMs = try {
            val stats = wrapper.getForegroundStatsByTimestamps(
                start = stage.monthStartMs,
                end = stage.weekStartMs,
                validateUnmatchedCloses = false,
            )
            var sum = 0L
            for (s in stats) {
                val begin = maxOf(s.beginTime, stage.monthStartMs)
                val end = minOf(s.endTime, stage.weekStartMs)
                if (end > begin) sum += (end - begin)
            }
            sum
        } catch (_: Exception) {
            0L
        }

        val monthTotal = stage.monthDaysIncludedInWeekMs + earlierMs
        val monthAvg = if (stage.daysElapsed > 0) monthTotal / stage.daysElapsed else 0L
        return stage.partialStats.copy(
            monthTotalMs = monthTotal,
            monthAvgMs = monthAvg,
            monthReady = true,
        )
    }

    private fun analyzeUsagePattern(
        ctx: Context,
        stats: List<ComponentForegroundStat>,
        todayStartMs: Long,
        nowMs: Long,
    ): UsageInsight? {
        // Prefer Today's usage when >= 15m; otherwise analyze the 7-day window so new mornings still show insight
        val todayStats = stats.filter { it.endTime > todayStartMs }
        var todaySum = 0L
        for (s in todayStats) {
            val b = maxOf(s.beginTime, todayStartMs)
            val e = minOf(s.endTime, nowMs)
            if (e > b) todaySum += (e - b)
        }
        val usingToday = todaySum >= 15 * 60_000L
        val targetStats = if (usingToday) todayStats else stats
        val rangeFloor = if (usingToday) todayStartMs else 0L
        val timeframeWord = if (usingToday) "today" else "this week"

        val catTotals = LinkedHashMap<String, Long>()
        var lateNightMs = 0L
        var totalMs = 0L
        val cal = Calendar.getInstance()
        val pm = ctx.packageManager
        val pkgCategoryCache = HashMap<String, String>()

        fun classify(pkg: String): String = pkgCategoryCache.getOrPut(pkg) {
            val p = pkg.lowercase(Locale.US)
            when {
                p.contains("instagram") || p.contains("tiktok") || p.contains("musically") ||
                    p.contains("twitter") || p.contains("facebook") || p.contains("snapchat") ||
                    p.contains("reddit") || p.contains("threads") || p.contains("pinterest") ||
                    p.contains("linkedin") -> "Social"

                p.contains("youtube") || p.contains("netflix") || p.contains("twitch") ||
                    p.contains("disney") || p.contains("primevideo") || p.contains("hulu") ||
                    p.contains("vlc") || p.contains("spotify") -> "Video & Media"

                p.contains("whatsapp") || p.contains("telegram") || p.contains("messenger") ||
                    p.contains("discord") || p.contains("signal") || p.contains("slack") ||
                    p.contains("messaging") || p.contains("mms") || p.contains("viber") -> "Messaging"

                p.contains("chrome") || p.contains("firefox") || p.contains("browser") ||
                    p.contains("brave") || p.contains("edge") || p.contains("opera") -> "Browsing"

                p.contains("docs") || p.contains("sheets") || p.contains("notion") ||
                    p.contains("calendar") || p.contains("gmail") || p.contains("outlook") ||
                    p.contains("keep") || p.contains("obsidian") || p.contains("teams") ||
                    p.contains("zoom") || p.contains("meet") -> "Productivity"

                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        try {
                            when (pm.getApplicationInfo(pkg, 0).category) {
                                android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> "Social"
                                android.content.pm.ApplicationInfo.CATEGORY_VIDEO,
                                android.content.pm.ApplicationInfo.CATEGORY_AUDIO -> "Video & Media"
                                android.content.pm.ApplicationInfo.CATEGORY_GAME -> "Gaming"
                                android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
                                android.content.pm.ApplicationInfo.CATEGORY_NEWS -> "Browsing"
                                else -> "Other"
                            }
                        } catch (_: Exception) {
                            "Other"
                        }
                    } else {
                        "Other"
                    }
                }
            }
        }

        for (s in targetStats) {
            val b = maxOf(s.beginTime, rangeFloor)
            val e = minOf(s.endTime, nowMs)
            if (e <= b) continue
            val dur = e - b
            totalMs += dur
            val cat = classify(s.packageName)
            catTotals[cat] = (catTotals[cat] ?: 0L) + dur

            cal.timeInMillis = b
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            if (hour >= 23 || hour < 5) {
                lateNightMs += dur
            }
        }

        if (totalMs < 5 * 60_000L) return null

        val sorted = catTotals.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { CategoryStat(it.key, it.value) }

        val socialMs = catTotals["Social"] ?: 0L
        val videoMs = catTotals["Video & Media"] ?: 0L
        val msgMs = catTotals["Messaging"] ?: 0L
        val gameMs = catTotals["Gaming"] ?: 0L
        val prodMs = catTotals["Productivity"] ?: 0L

        val socialPct = (socialMs * 100L) / totalMs
        val videoPct = (videoMs * 100L) / totalMs
        val msgPct = (msgMs * 100L) / totalMs
        val gamePct = (gameMs * 100L) / totalMs
        val prodPct = (prodMs * 100L) / totalMs

        val (badge, headline, advice) = when {
            lateNightMs >= 30 * 60_000L && (lateNightMs * 100L / totalMs) >= 20 -> Triple(
                "Late-Night Use",
                "${ctx.formattedTimeSpent(lateNightMs)} spent after 11 PM",
                "Late-night scrolling disrupts sleep. Try setting an Hourly Chime cutoff at 10 PM and a 30m Focus block before bed.",
            )
            socialPct >= 32 -> Triple(
                "Social Heavy",
                "Social feeds took ${socialPct}% of your time $timeframeWord",
                "You spent ${ctx.formattedTimeSpent(socialMs)} on social apps. Enable Mindful Morning or set a daily App Limit on your top social app.",
            )
            videoPct >= 32 -> Triple(
                "Video Heavy",
                "Video & media took ${videoPct}% of your time $timeframeWord",
                "Autoplay sessions add up fast (${ctx.formattedTimeSpent(videoMs)}). Try a 30m Focus Mode session or an App Limit to keep watching intentional.",
            )
            gamePct >= 28 -> Triple(
                "Gaming Heavy",
                "Gaming took ${ctx.formattedTimeSpent(gameMs)} $timeframeWord",
                "Add a gentle App Limit with a 30m cool-off break so gaming stays fun without taking over your day.",
            )
            msgPct >= 40 -> Triple(
                "Messaging Heavy",
                "Messaging led your usage (${msgPct}%) $timeframeWord",
                "Constant back-and-forth fragments attention. Batch replies between Focus Mode sessions for calmer work.",
            )
            prodPct >= 35 -> Triple(
                "Focused & Productive",
                "Productive apps led your screen time $timeframeWord",
                "Great balance — most of your time went to intentional tools (${ctx.formattedTimeSpent(prodMs)}). Keep protecting your focus.",
            )
            else -> Triple(
                "Balanced Day",
                "Calm, balanced phone usage $timeframeWord",
                "No single distraction is dominating your time. Use double-tap Focus Mode anytime you want deep, uninterrupted quiet.",
            )
        }

        return UsageInsight(
            badge = badge,
            headline = headline,
            advice = advice,
            categories = sorted,
        )
    }

    private fun computeTopApps(
        ctx: Context,
        stats: List<ComponentForegroundStat>,
        todayStartMs: Long,
        nowMs: Long,
    ): List<AppUsageStat> {
        val todayStats = stats.filter { it.endTime > todayStartMs }
        val totals = HashMap<String, Long>()
        fun accumulate(list: List<ComponentForegroundStat>, floor: Long) {
            for (s in list) {
                val pkg = s.packageName
                if (pkg.isBlank() || pkg == ctx.packageName || pkg == "com.android.systemui") continue
                val b = maxOf(s.beginTime, floor)
                val e = minOf(s.endTime, nowMs)
                if (e > b) totals[pkg] = (totals[pkg] ?: 0L) + (e - b)
            }
        }
        accumulate(todayStats, todayStartMs)
        if (totals.values.sum() < 5 * 60_000L) {
            totals.clear()
            accumulate(stats, 0L)
        }
        val pm = ctx.packageManager
        val prefs = Prefs(ctx)
        return totals.entries
            .filter { it.value >= 60_000L }
            .sortedByDescending { it.value }
            .take(5)
            .map { (pkg, ms) ->
                val renamed = prefs.getAppRenameLabel(pkg)
                val label = renamed.ifBlank {
                    try {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (_: Exception) {
                        pkg.substringAfterLast('.')
                    }
                }
                AppUsageStat(pkg, label, ms)
            }
    }

    override fun onDestroyView() {
        loadJob?.cancel()
        loadJob = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val CACHE_TTL_MS = 2 * 60 * 1000L
        @Volatile
        private var cachedStats: ScreenStats? = null
        @Volatile
        private var cachedAtMs: Long = 0L
    }
}
