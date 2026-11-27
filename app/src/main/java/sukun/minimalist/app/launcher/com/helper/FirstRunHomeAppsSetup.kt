package sukun.minimalist.app.launcher.com.helper

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sukun.minimalist.app.launcher.com.MainViewModel
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.AppModel
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.databinding.AdapterSetupHomeAppBinding
import sukun.minimalist.app.launcher.com.databinding.DialogSetupHomeAppsBinding
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object FirstRunHomeAppsSetup {

    private val USAGE_LOOKBACK_MS = TimeUnit.DAYS.toMillis(14)

    /** Everyday essentials boosted to the top when Usage Access isn't granted yet on first run. */
    private val ESSENTIAL_PACKAGES_PRIORITY = listOf(
        "com.google.android.dialer",
        "com.android.dialer",
        "com.samsung.android.dialer",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.chrome",
        "com.brave.browser",
        "org.mozilla.firefox",
        "com.sec.android.app.sbrowser",
        "com.google.android.gm",
        "com.microsoft.office.outlook",
        "com.google.android.apps.maps",
        "com.motorola.camera3",
        "com.motorola.camera2",
        "com.google.android.GoogleCamera",
        "com.sec.android.app.camera",
        "com.android.camera",
        "com.android.camera2",
        "com.google.android.apps.photos",
        "com.google.android.calendar",
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.google.android.youtube",
        "com.spotify.music",
        "org.telegram.messenger",
        "com.instagram.android",
        "com.google.android.keep",
        "com.google.android.contacts",
        "com.android.settings",
    )

    fun start(
        activity: AppCompatActivity,
        prefs: Prefs,
        viewModel: MainViewModel,
        onFinished: () -> Unit,
    ) {
        activity.lifecycleScope.launch {
            val apps = getAppsList(
                context = activity,
                prefs = prefs,
                includeRegularApps = true,
                includeHiddenApps = false,
            ).filterIsInstance<AppModel.App>()
            val ranked = withContext(Dispatchers.IO) { rankApps(activity, apps) }
            if (activity.isFinishing || activity.isDestroyed || ranked.isEmpty()) {
                if (!activity.isFinishing && !activity.isDestroyed && !prefs.hasAnyHomeApp()) {
                    prefs.homeAppsNum = 0
                    viewModel.refreshHome(true)
                }
                onFinished()
                return@launch
            }
            showPicker(activity, prefs, viewModel, ranked, onFinished)
        }
    }

    /**
     * Most-used apps first when usage access is granted; otherwise surfaces default dialer,
     * messaging, email, browser, and common everyday essentials first so first-run selection
     * is immediately useful instead of a raw A-Z dump.
     */
    private fun rankApps(context: Context, apps: List<AppModel.App>): List<AppModel.App> {
        if (context.appUsagePermissionGranted()) {
            val usage = try {
                val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val now = System.currentTimeMillis()
                manager.queryAndAggregateUsageStats(now - USAGE_LOOKBACK_MS, now)
                    .mapValues { it.value.totalTimeInForeground }
            } catch (_: Exception) {
                null
            }
            if (usage != null && usage.values.any { it > 0L }) {
                return apps.sortedWith(
                    compareByDescending<AppModel.App> { usage[it.appPackage] ?: 0L }
                        .thenBy { it.appLabel.lowercase() },
                )
            }
        }

        val defaultHandlers = resolveDefaultHandlerPackages(context)
        val priorityIndex = ESSENTIAL_PACKAGES_PRIORITY.withIndex().associate { it.value to it.index }
        return apps.sortedWith(
            compareBy<AppModel.App> { app ->
                when {
                    app.appPackage in defaultHandlers -> 0
                    app.appPackage in priorityIndex -> 1
                    else -> 2
                }
            }.thenBy { app ->
                priorityIndex[app.appPackage] ?: Int.MAX_VALUE
            }.thenBy { it.appLabel.lowercase() },
        )
    }

    private fun resolveDefaultHandlerPackages(context: Context): Set<String> {
        val found = mutableSetOf<String>()
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
        )
        intents.forEach { intent ->
            try {
                context.packageManager
                    .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    ?.activityInfo
                    ?.packageName
                    ?.takeIf { it != "android" && it != context.packageName }
                    ?.let { found += it }
            } catch (_: Exception) {
            }
        }
        return found
    }

    private fun showPicker(
        activity: AppCompatActivity,
        prefs: Prefs,
        viewModel: MainViewModel,
        apps: List<AppModel.App>,
        onFinished: () -> Unit,
    ) {
        val maxApps = prefs.maxHomeAppsAllowed()
        val dialogView = activity.layoutInflater.inflate(R.layout.dialog_setup_home_apps, null)
        val binding = DialogSetupHomeAppsBinding.bind(dialogView)
        val dialog = AlertDialog.Builder(activity)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        // Size the list comfortably to ~46% of screen height so it's spacious on tall phones
        // while leaving room for header, chips, buttons, and keyboard.
        val screenHeight = activity.resources.displayMetrics.heightPixels
        val density = activity.resources.displayMetrics.density
        val targetListHeight = (screenHeight * 0.46f).toInt()
            .coerceIn((260 * density).toInt(), (480 * density).toInt())
        binding.setupHomeAppsListContainer.layoutParams =
            binding.setupHomeAppsListContainer.layoutParams.apply {
                height = targetListHeight
            }

        binding.setupHomeAppsMessage.text =
            activity.getString(R.string.setup_home_apps_message, maxApps)

        val selected = mutableListOf<AppModel.App>()
        val iconCache = ConcurrentHashMap<String, Drawable>()
        lateinit var adapter: SetupHomeAppAdapter

        fun updateSelectionUi() {
            val enabled = selected.isNotEmpty()
            binding.setupHomeAppsCountBadge.text = "${selected.size} / $maxApps"
            binding.setupHomeAppsContinue.text =
                activity.getString(R.string.setup_home_apps_continue, selected.size, maxApps)
            binding.setupHomeAppsContinue.isEnabled = enabled
            binding.setupHomeAppsContinue.alpha = if (enabled) 1f else 0.4f

            // Refresh removable chips strip
            binding.setupHomeAppsChipsScroll.isVisible = selected.isNotEmpty()
            binding.setupHomeAppsChips.removeAllViews()
            val primaryColor = resolveAttrColor(activity, R.attr.primaryColor)
            val marginEndPx = (6 * density).toInt()
            val padHPx = (11 * density).toInt()
            val padVPx = (6 * density).toInt()
            selected.forEachIndexed { idx, app ->
                val chip = TextView(activity).apply {
                    text = "${idx + 1}. ${app.appLabel}  ×"
                    setTextColor(primaryColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    maxWidth = (150 * density).toInt()
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_setup_home_app_chip)
                    setPadding(padHPx, padVPx, padHPx, padVPx)
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        marginEnd = marginEndPx
                    }
                    setOnClickListener { view ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        if (selected.remove(app)) {
                            adapter.notifySelectionChanged()
                            updateSelectionUi()
                        }
                    }
                }
                binding.setupHomeAppsChips.addView(chip)
            }
            if (selected.isNotEmpty()) {
                binding.setupHomeAppsChipsScroll.post {
                    binding.setupHomeAppsChipsScroll.fullScroll(View.FOCUS_RIGHT)
                }
            }
        }

        adapter = SetupHomeAppAdapter(
            scope = activity.lifecycleScope,
            selected = selected,
            iconCache = iconCache,
            onToggle = { app ->
                if (selected.remove(app)) return@SetupHomeAppAdapter true
                if (selected.size >= maxApps) {
                    activity.showToast(
                        activity.getString(R.string.setup_home_apps_limit, maxApps),
                        Toast.LENGTH_SHORT,
                    )
                    return@SetupHomeAppAdapter false
                }
                selected.add(app)
                true
            },
        )
        adapter.onSelectionChanged = { updateSelectionUi() }
        adapter.submit(apps)

        binding.setupHomeAppsList.layoutManager = LinearLayoutManager(activity)
        binding.setupHomeAppsList.adapter = adapter
        (binding.setupHomeAppsList.itemAnimator as? DefaultItemAnimator)?.supportsChangeAnimations = false

        binding.setupHomeAppsSearch.doAfterTextChanged { text ->
            val query = text?.toString()?.trim().orEmpty()
            binding.setupHomeAppsSearchClear.isVisible = query.isNotEmpty()
            val filtered = if (query.isEmpty()) {
                apps
            } else {
                apps.filter { it.appLabel.contains(query, ignoreCase = true) }
            }
            adapter.submit(filtered)
            binding.setupHomeAppsEmpty.isVisible = filtered.isEmpty()
        }

        binding.setupHomeAppsSearchClear.setOnClickListener {
            binding.setupHomeAppsSearch.setText("")
        }

        fun saveSelection() {
            binding.setupHomeAppsSearch.hideKeyboard()
            dialog.dismiss()
            if (selected.isEmpty()) {
                if (!prefs.hasAnyHomeApp()) prefs.homeAppsNum = 0
            } else {
                prefs.homeAppsNum = selected.size
                selected.forEachIndexed { index, app ->
                    viewModel.selectedApp(app, homeAppFlag(index + 1))
                }
            }
            viewModel.refreshHome(true)
            onFinished()
        }

        binding.setupHomeAppsContinue.setOnClickListener {
            if (selected.isNotEmpty()) saveSelection()
        }
        binding.setupHomeAppsSkip.setOnClickListener { saveSelection() }

        updateSelectionUi()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
        dialog.window?.let { win ->
            val widthPx = (activity.resources.displayMetrics.widthPixels * 0.94f).toInt()
            win.setLayout(widthPx, WindowManager.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun resolveAttrColor(context: Context, attrRes: Int): Int {
        val tv = TypedValue()
        context.theme.resolveAttribute(attrRes, tv, true)
        return if (tv.resourceId != 0) ContextCompat.getColor(context, tv.resourceId) else tv.data
    }

    private fun homeAppFlag(slot: Int): Int = when (slot) {
        1 -> Constants.FLAG_SET_HOME_APP_1
        2 -> Constants.FLAG_SET_HOME_APP_2
        3 -> Constants.FLAG_SET_HOME_APP_3
        4 -> Constants.FLAG_SET_HOME_APP_4
        5 -> Constants.FLAG_SET_HOME_APP_5
        6 -> Constants.FLAG_SET_HOME_APP_6
        7 -> Constants.FLAG_SET_HOME_APP_7
        else -> Constants.FLAG_SET_HOME_APP_8
    }

    /** [onToggle] returns false when the tap was rejected (limit reached). */
    private class SetupHomeAppAdapter(
        private val scope: CoroutineScope,
        private val selected: List<AppModel.App>,
        private val iconCache: ConcurrentHashMap<String, Drawable>,
        private val onToggle: (AppModel.App) -> Boolean,
    ) : RecyclerView.Adapter<SetupHomeAppAdapter.Holder>() {

        companion object {
            private const val PAYLOAD_SELECTION = "selection"
        }

        var onSelectionChanged: (() -> Unit)? = null
        private var apps: List<AppModel.App> = emptyList()

        @android.annotation.SuppressLint("NotifyDataSetChanged")
        fun submit(list: List<AppModel.App>) {
            apps = list
            notifyDataSetChanged()
        }

        fun notifySelectionChanged() {
            if (apps.isNotEmpty()) {
                notifyItemRangeChanged(0, apps.size, PAYLOAD_SELECTION)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val binding = AdapterSetupHomeAppBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            )
            return Holder(binding, scope, iconCache)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = apps[position]
            holder.bindFull(app, selected.indexOf(app)) {
                if (onToggle(app)) {
                    // Partial payload update preserves full-row ripple and avoids rebinding icons.
                    notifyItemRangeChanged(0, apps.size, PAYLOAD_SELECTION)
                    onSelectionChanged?.invoke()
                }
            }
        }

        override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
            if (payloads.contains(PAYLOAD_SELECTION)) {
                val app = apps[position]
                holder.bindSelection(selected.indexOf(app))
            } else {
                super.onBindViewHolder(holder, position, payloads)
            }
        }

        override fun getItemCount(): Int = apps.size

        class Holder(
            private val binding: AdapterSetupHomeAppBinding,
            private val scope: CoroutineScope,
            private val iconCache: ConcurrentHashMap<String, Drawable>,
        ) : RecyclerView.ViewHolder(binding.root) {

            private var boundKey: String? = null
            private val primaryColor = resolveAttrColor(binding.root.context, R.attr.primaryColor)
            private val primaryInverseColor =
                resolveAttrColor(binding.root.context, R.attr.primaryInverseColor)

            fun bindFull(app: AppModel.App, selectedIndex: Int, onClick: () -> Unit) {
                val key = "${app.appPackage}/${app.activityClassName}/${app.user}"
                boundKey = key
                binding.setupHomeAppName.text = app.appLabel

                val cached = iconCache[key]
                if (cached != null) {
                    binding.setupHomeAppIcon.setImageDrawable(cached)
                } else {
                    binding.setupHomeAppIcon.setImageDrawable(null)
                    val ctx = binding.root.context.applicationContext
                    val dpi = binding.root.resources.displayMetrics.densityDpi
                    scope.launch {
                        val loaded = withContext(Dispatchers.IO) { loadIcon(ctx, app, dpi) }
                        if (loaded != null) {
                            iconCache[key] = loaded
                            if (boundKey == key) {
                                binding.setupHomeAppIcon.setImageDrawable(loaded)
                            }
                        }
                    }
                }

                bindSelection(selectedIndex)
                binding.root.setOnClickListener { view ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                }
            }

            fun bindSelection(selectedIndex: Int) {
                val isSelected = selectedIndex >= 0
                binding.root.setBackgroundResource(
                    if (isSelected) R.drawable.bg_setup_home_app_row_selected
                    else R.drawable.bg_setup_home_app_row,
                )
                binding.setupHomeAppOrder.text = if (isSelected) (selectedIndex + 1).toString() else ""
                binding.setupHomeAppOrder.setBackgroundResource(
                    if (isSelected) R.drawable.bg_setup_home_app_order_selected
                    else R.drawable.bg_setup_home_app_order,
                )
                binding.setupHomeAppOrder.setTextColor(
                    if (isSelected) primaryInverseColor else primaryColor,
                )
            }

            private fun loadIcon(context: Context, app: AppModel.App, dpi: Int): Drawable? = try {
                val launcherApps =
                    context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
                launcherApps.getActivityList(app.appPackage, app.user)
                    .firstOrNull { it.componentName.className == app.activityClassName }
                    ?.getBadgedIcon(dpi)
                    ?: launcherApps.getActivityList(app.appPackage, app.user)
                        .firstOrNull()
                        ?.getBadgedIcon(dpi)
            } catch (_: Exception) {
                null
            }
        }
    }
}
