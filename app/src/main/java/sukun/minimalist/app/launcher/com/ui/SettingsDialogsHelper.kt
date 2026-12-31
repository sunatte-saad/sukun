package sukun.minimalist.app.launcher.com.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.AppCooldownConfig
import sukun.minimalist.app.launcher.com.data.AppCooldownManager
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.helper.PremiumAccess
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.helper.showToast

/**
 * Shared modular dialogs for App Limits Manager, Focus Mode completion celebration,
 * and the transparent Sukun Pro value sheet.
 */
object SettingsDialogsHelper {

    fun showAppLimitsManager(
        context: Context,
        prefs: Prefs,
        cooldownManager: AppCooldownManager,
        onChanged: () -> Unit = {},
    ) {
        val inflater = LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.dialog_app_limits_list, null)
        val listContainer = view.findViewById<LinearLayout>(R.id.appLimitsListContainer)
        val emptyState = view.findViewById<View>(R.id.appLimitsEmptyState)
        val headerBadge = view.findViewById<TextView>(R.id.tvAppLimitsHeaderBadge)
        val d = context.resources.displayMetrics.density

        val dialog = AlertDialog.Builder(context).setView(view).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        fun resolveAppLabel(pkg: String): String {
            val renamed = prefs.getAppRenameLabel(pkg)
            if (renamed.isNotBlank()) return renamed
            return try {
                val ai = context.packageManager.getApplicationInfo(pkg, 0)
                context.packageManager.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                pkg
            }
        }

        fun formatMins(mins: Int): String = when {
            mins <= 0 -> "Off"
            mins >= 60 && mins % 60 == 0 -> "${mins / 60}h"
            mins > 60 -> "${mins / 60}h ${mins % 60}m"
            else -> "${mins}m"
        }

        fun renderList() {
            listContainer.removeAllViews()
            val pkgs = cooldownManager.getConfiguredPackages()
                .mapNotNull { pkg -> cooldownManager.getConfig(pkg)?.let { pkg to it } }
                .sortedBy { (pkg, _) -> resolveAppLabel(pkg).lowercase() }

            headerBadge.text = if (pkgs.isEmpty()) "None" else "${pkgs.size} active"
            emptyState.isVisible = pkgs.isEmpty()
            listContainer.isVisible = pkgs.isNotEmpty()

            val primaryColor = context.getColorFromAttr(R.attr.primaryColor)
            val secondaryColor = context.getColorFromAttr(R.attr.primaryColorTrans80)
            val mutedColor = context.getColorFromAttr(R.attr.primaryColorTrans50)

            pkgs.forEach { (pkg, cfg) ->
                val label = resolveAppLabel(pkg)
                val inCooldown = cooldownManager.isInCooldown(pkg)
                val cooldownLeftMin = if (inCooldown) {
                    ((cooldownManager.getCooloffEndsAt(pkg) - System.currentTimeMillis()) / 60_000L)
                        .coerceAtLeast(1L)
                } else 0L

                val opensToday = cooldownManager.getOpenCount(pkg)
                val minsToday = (cooldownManager.getTotalDurationMs(pkg) / 60_000L).toInt()

                val ruleParts = mutableListOf<String>()
                if (cfg.maxOpens > 0) ruleParts.add("${cfg.maxOpens} opens")
                if (cfg.maxDurationMinutes > 0) ruleParts.add("${formatMins(cfg.maxDurationMinutes)}/day")
                ruleParts.add("${formatMins(cfg.cooloffMinutes)} break")

                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_dialog_option_row)
                    setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { bottomMargin = (8 * d).toInt() }
                }

                // Top row: App name + cooldown status pill
                val topRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val titleTv = TextView(context).apply {
                    text = label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(primaryColor)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val statusPill = TextView(context).apply {
                    text = if (inCooldown) "Cooling off · ${cooldownLeftMin}m" else "Active"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(if (inCooldown) primaryColor else secondaryColor)
                    setBackgroundResource(R.drawable.bg_chip_unselected)
                    setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                }
                topRow.addView(titleTv)
                topRow.addView(statusPill)
                card.addView(topRow)

                // Rule + today usage
                val metaTv = TextView(context).apply {
                    text = "${ruleParts.joinToString(" · ")}\nToday: $opensToday opens · ${minsToday}m"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(mutedColor)
                    setLineSpacing(2f * d, 1f)
                    setPadding(0, (4 * d).toInt(), 0, (10 * d).toInt())
                }
                card.addView(metaTv)

                // Action row: Edit + Remove
                val actionsRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                val editBtn = TextView(context).apply {
                    text = "Edit limit"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTextColor(primaryColor)
                    setBackgroundResource(R.drawable.bg_dialog_secondary_button)
                    gravity = Gravity.CENTER
                    setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (6 * d).toInt()
                    }
                    setOnClickListener { v ->
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        showEditLimitDialog(context, label, pkg, cooldownManager) {
                            renderList()
                            onChanged()
                        }
                    }
                }
                val removeBtn = TextView(context).apply {
                    text = "Remove"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTextColor(secondaryColor)
                    setBackgroundResource(R.drawable.bg_dialog_option_row)
                    gravity = Gravity.CENTER
                    setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = (6 * d).toInt()
                    }
                    setOnClickListener { v ->
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        cooldownManager.removeConfig(pkg)
                        context.showToast("Removed limit for $label")
                        renderList()
                        onChanged()
                    }
                }
                actionsRow.addView(editBtn)
                actionsRow.addView(removeBtn)
                card.addView(actionsRow)

                listContainer.addView(card)
            }
        }

        renderList()
        view.findViewById<View>(R.id.btnAppLimitsClose).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun showEditLimitDialog(
        context: Context,
        appLabel: String,
        appPackage: String,
        cm: AppCooldownManager,
        onSaved: () -> Unit = {},
    ) {
        val existing = cm.getConfig(appPackage)
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_cooldown_config, null)
        val opensSteps = listOf(0, 1, 2, 3, 5, 8, 10, 15, 20, 30)
        val durationSteps = listOf(0, 5, 10, 15, 20, 30, 45, 60, 90, 120, 180)
        val cooloffSteps = listOf(5, 10, 15, 30, 45, 60, 90, 120)

        var maxOpens = existing?.maxOpens ?: 5
        var maxDurationMins = existing?.maxDurationMinutes ?: 30
        var cooloffMins = (existing?.cooloffMinutes ?: 30).coerceAtLeast(5)

        dialogView.findViewById<TextView>(R.id.cooldownConfigTitle).text =
            context.getString(R.string.cooldown_config_title, appLabel)
        dialogView.findViewById<TextView>(R.id.cooldownStatusPill).text =
            if (existing != null) "Active" else "New"

        val tvOpens = dialogView.findViewById<TextView>(R.id.tvOpensValue)
        val tvDuration = dialogView.findViewById<TextView>(R.id.tvDurationValue)
        val tvCooloff = dialogView.findViewById<TextView>(R.id.tvCooloffValue)
        val tvSummary = dialogView.findViewById<TextView>(R.id.tvCooldownRuleSummary)
        val removeBtn = dialogView.findViewById<TextView>(R.id.cooldownConfigRemove)
        removeBtn.isVisible = existing != null

        val presets = listOf(
            Triple(Triple(10, 45, 15), dialogView.findViewById<TextView>(R.id.presetLimitLight), "Light"),
            Triple(Triple(5, 30, 30), dialogView.findViewById<TextView>(R.id.presetLimitBalanced), "Balanced"),
            Triple(Triple(3, 15, 60), dialogView.findViewById<TextView>(R.id.presetLimitStrict), "Strict"),
        )
        val primaryColor = context.getColorFromAttr(R.attr.primaryColor)
        val inverseColor = context.getColorFromAttr(R.attr.primaryInverseColor)

        fun formatMins(mins: Int): String = when {
            mins <= 0 -> "Off"
            mins >= 60 && mins % 60 == 0 -> "${mins / 60}h"
            mins > 60 -> "${mins / 60}h ${mins % 60}m"
            else -> "${mins}m"
        }

        fun stepValue(current: Int, steps: List<Int>, delta: Int): Int =
            if (delta > 0) steps.firstOrNull { it > current } ?: steps.last()
            else steps.lastOrNull { it < current } ?: steps.first()

        fun render() {
            tvOpens.text = if (maxOpens <= 0) "Off" else "$maxOpens"
            tvDuration.text = formatMins(maxDurationMins)
            tvCooloff.text = formatMins(cooloffMins)
            val parts = mutableListOf<String>()
            if (maxOpens > 0) parts.add("$maxOpens ${if (maxOpens == 1) "open" else "opens"}")
            if (maxDurationMins > 0) parts.add(formatMins(maxDurationMins))
            tvSummary.text = if (parts.isEmpty()) {
                context.getString(R.string.cooldown_no_limits_set)
            } else {
                "After ${parts.joinToString(" or ")} today → ${formatMins(cooloffMins)} cool-off"
            }
            presets.forEach { (vals, chip, _) ->
                val active = maxOpens == vals.first && maxDurationMins == vals.second && cooloffMins == vals.third
                chip.setBackgroundResource(if (active) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
                chip.setTextColor(if (active) inverseColor else primaryColor)
            }
        }
        render()

        dialogView.findViewById<View>(R.id.btnOpensMinus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            maxOpens = stepValue(maxOpens, opensSteps, -1); render()
        }
        dialogView.findViewById<View>(R.id.btnOpensPlus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            maxOpens = stepValue(maxOpens, opensSteps, +1); render()
        }
        dialogView.findViewById<View>(R.id.btnDurationMinus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            maxDurationMins = stepValue(maxDurationMins, durationSteps, -1); render()
        }
        dialogView.findViewById<View>(R.id.btnDurationPlus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            maxDurationMins = stepValue(maxDurationMins, durationSteps, +1); render()
        }
        dialogView.findViewById<View>(R.id.btnCooloffMinus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            cooloffMins = stepValue(cooloffMins, cooloffSteps, -1); render()
        }
        dialogView.findViewById<View>(R.id.btnCooloffPlus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            cooloffMins = stepValue(cooloffMins, cooloffSteps, +1); render()
        }
        presets.forEach { (vals, chip, _) ->
            chip.setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                maxOpens = vals.first; maxDurationMins = vals.second; cooloffMins = vals.third
                render()
            }
        }

        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        dialogView.findViewById<View>(R.id.cooldownConfigSave).setOnClickListener { v ->
            if (maxOpens == 0 && maxDurationMins == 0) {
                context.showToast(context.getString(R.string.cooldown_no_limits_set))
                return@setOnClickListener
            }
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            cm.setConfig(AppCooldownConfig(appPackage, maxOpens, maxDurationMins, cooloffMins.coerceAtLeast(1)))
            onSaved()
            dialog.dismiss()
        }
        removeBtn.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            cm.removeConfig(appPackage)
            onSaved()
            dialog.dismiss()
        }
        dialogView.findViewById<View>(R.id.cooldownConfigCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun showFocusCompletionDialog(
        context: Context,
        sessionMinutes: Int,
        todayMinutes: Int,
        streakDays: Int,
        endedEarly: Boolean = false,
    ): AlertDialog {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_focus_complete, null)
        val eyebrow = view.findViewById<TextView>(R.id.tvFocusCompleteEyebrow)
        val headline = view.findViewById<TextView>(R.id.tvFocusCompleteHeadline)
        val message = view.findViewById<TextView>(R.id.tvFocusCompleteMessage)
        val todayTv = view.findViewById<TextView>(R.id.tvFocusTodayTotal)
        val streakTv = view.findViewById<TextView>(R.id.tvFocusStreakTotal)

        fun fmt(mins: Int): String = when {
            mins >= 60 && mins % 60 == 0 -> "${mins / 60}h"
            mins > 60 -> "${mins / 60}h ${mins % 60}m"
            else -> "${mins}m"
        }

        eyebrow.text = if (endedEarly) "FOCUS SESSION SAVED" else "FOCUS COMPLETE"
        headline.text = "${fmt(sessionMinutes)} of deep focus"
        message.text = when {
            sessionMinutes >= 60 -> "Remarkable discipline. An hour of uninterrupted presence is rare—well earned."
            sessionMinutes >= 25 -> "Well done. You protected your attention and finished strong."
            streakDays >= 3 -> "Strong momentum — $streakDays days in a row of choosing calm over noise."
            else -> "Every quiet minute counts. Great job staying present."
        }
        todayTv.text = fmt(todayMinutes)
        streakTv.text = if (streakDays == 1) "1 day" else "$streakDays days"

        val dialog = AlertDialog.Builder(context).setView(view).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        view.findViewById<View>(R.id.btnFocusCompleteContinue).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dialog.dismiss()
        }
        dialog.show()
        return dialog
    }

    fun showProValueDialog(
        context: Context,
        prefs: Prefs,
        onUpgrade: () -> Unit,
    ): AlertDialog {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_pro_value, null)
        val pill = view.findViewById<TextView>(R.id.tvProStatusPill)
        val subtitle = view.findViewById<TextView>(R.id.tvProSubtitle)
        val featuresList = view.findViewById<LinearLayout>(R.id.proFeaturesList)
        val cta = view.findViewById<TextView>(R.id.btnProUpgradeCta)
        val dismiss = view.findViewById<TextView>(R.id.btnProDismiss)

        val isFreeForNow = PremiumAccess.ALL_PREMIUM_FREE_FOR_NOW
        val isPro = prefs.isProUser
        val trialActive = PremiumAccess.isTrialActive(prefs)
        val trialDays = PremiumAccess.trialDaysRemaining(prefs)

        pill.text = when {
            isFreeForNow -> "Free · All Unlocked"
            isPro -> "Pro Active"
            trialActive -> "${trialDays}d trial left"
            else -> "Free plan"
        }
        if (isFreeForNow) {
            subtitle.text = "All Pro features are free and unlocked for you right now — no payment needed."
            cta.text = "Done"
            dismiss.isVisible = false
        } else if (isPro) {
            subtitle.text = "Thank you for supporting Sukun. All Pro features are unlocked on your account."
            cta.text = "Done"
            dismiss.isVisible = false
        } else if (PremiumAccess.trialExpired(prefs)) {
            subtitle.text = "Your free trial has ended. Upgrade once to unlock every calm productivity tool — no ads, no tracking."
        }

        val features = listOf(
            "Focus Mode" to "Block distracting apps & notifications during deep work",
            "Mindful Morning (Full block)" to "Blocks social apps completely during your morning window",
            "Ambient Theme" to "Auto-adapts between Dark & Light by room light",
            "Prayer Times & Azan" to "Live countdown, Azan alerts & prayer streak analytics",
            "Daily Wallpaper" to "Fresh calm minimalist wallpapers every day",
            "Hourly Chime & Screen Time" to "Gentle hourly awareness & full Screen Time analytics",
        )

        val d = context.resources.displayMetrics.density
        val primaryColor = context.getColorFromAttr(R.attr.primaryColor)
        val mutedColor = context.getColorFromAttr(R.attr.primaryColorTrans80)

        features.forEach { (title, desc) ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_dialog_option_row)
                setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = (6 * d).toInt() }
            }
            val check = TextView(context).apply {
                text = "✓"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(primaryColor)
                setPadding(0, 0, (10 * d).toInt(), 0)
            }
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleTv = TextView(context).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(primaryColor)
            }
            val descTv = TextView(context).apply {
                text = desc
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(mutedColor)
                alpha = 0.78f
            }
            col.addView(titleTv)
            col.addView(descTv)
            row.addView(check)
            row.addView(col)
            featuresList.addView(row)
        }

        val dialog = AlertDialog.Builder(context).setView(view).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        cta.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dialog.dismiss()
            if (!isPro && !isFreeForNow) onUpgrade()
        }
        dismiss.setOnClickListener { dialog.dismiss() }
        dialog.show()
        return dialog
    }

    fun showFocusDriftNudgeDialog(
        context: Context,
        nudge: sukun.minimalist.app.launcher.com.data.FocusDriftDetector.DriftNudge,
        cooldownManager: AppCooldownManager,
        onStartFocus: (Long) -> Unit,
    ): AlertDialog {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_focus_nudge, null)
        val headline = view.findViewById<TextView>(R.id.tvNudgeHeadline)
        val body = view.findViewById<TextView>(R.id.tvNudgeBody)
        val opensStat = view.findViewById<TextView>(R.id.tvNudgeOpensStat)
        val timeStat = view.findViewById<TextView>(R.id.tvNudgeTimeStat)
        val btnFocus = view.findViewById<TextView>(R.id.btnNudgeStartFocus)
        val btnLimit = view.findViewById<TextView>(R.id.btnNudgeSetLimit)
        val btnDismiss = view.findViewById<TextView>(R.id.btnNudgeDismiss)

        fun fmt(mins: Int): String = when {
            mins >= 60 && mins % 60 == 0 -> "${mins / 60}h"
            mins > 60 -> "${mins / 60}h ${mins % 60}m"
            else -> "${mins}m"
        }

        headline.text = when (nudge.reason) {
            sukun.minimalist.app.launcher.com.data.FocusDriftDetector.Reason.LONG_SESSION ->
                "${fmt(nudge.lastSessionMinutes)} straight in ${nudge.appLabel}"
            sukun.minimalist.app.launcher.com.data.FocusDriftDetector.Reason.RAPID_OPENS ->
                if (nudge.recentHourOpens >= 6) "Opened ${nudge.appLabel} ${nudge.recentHourOpens} times this hour"
                else "Opened ${nudge.appLabel} ${nudge.opensToday} times today"
            sukun.minimalist.app.launcher.com.data.FocusDriftDetector.Reason.HEAVY_DAILY_TIME ->
                "${fmt(nudge.totalMinutesToday)} in ${nudge.appLabel} today"
        }

        body.text = when (nudge.reason) {
            sukun.minimalist.app.launcher.com.data.FocusDriftDetector.Reason.LONG_SESSION ->
                "Time flies in long sessions. A short Focus reset can help you step back and reclaim your afternoon."
            else ->
                "Notice the pull? A quick 15-minute Focus reset helps break the loop and brings back your calm."
        }

        opensStat.text = nudge.opensToday.toString()
        timeStat.text = fmt(nudge.totalMinutesToday.coerceAtLeast(1))
        btnLimit.text = "Set a daily limit for ${nudge.appLabel}"

        val dialog = AlertDialog.Builder(context).setView(view).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        btnFocus.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dialog.dismiss()
            onStartFocus(sukun.minimalist.app.launcher.com.data.Constants.FocusModeDuration.FIFTEEN_MIN)
        }
        btnLimit.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            dialog.dismiss()
            showEditLimitDialog(context, nudge.appLabel, nudge.packageName, cooldownManager) {}
        }
        btnDismiss.setOnClickListener { dialog.dismiss() }
        dialog.show()
        return dialog
    }
}
