package sukun.minimalist.app.launcher.com.ui

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Filter
import android.widget.Filterable
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.AppModel
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.MindfulMorningManager
import sukun.minimalist.app.launcher.com.databinding.AdapterAppDrawerBinding
import sukun.minimalist.app.launcher.com.databinding.AdapterAppSectionHeaderBinding
import sukun.minimalist.app.launcher.com.databinding.AdapterPrivateSpaceHeaderBinding
import sukun.minimalist.app.launcher.com.helper.PremiumAccess
import sukun.minimalist.app.launcher.com.helper.asGreyscale
import sukun.minimalist.app.launcher.com.helper.dpToPx
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.helper.hideKeyboard
import sukun.minimalist.app.launcher.com.helper.isSystemApp
import sukun.minimalist.app.launcher.com.helper.showKeyboard
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import java.text.Normalizer

class AppDrawerAdapter(
    private var flag: Int,
    private val appLabelGravity: Int,
    private val showAppIcons: Boolean,
    private val onListChanged: (List<AppModel>) -> Unit = {},
    private val appClickListener: (AppModel) -> Unit,
    private val appInfoListener: (AppModel) -> Unit,
    private val appDeleteListener: (AppModel) -> Unit,
    private val appHideListener: (AppModel, Int) -> Unit,
    private val appRenameListener: (AppModel, String) -> Unit,
    private val privateSpaceToggleListener: () -> Unit = {},
    private val privateSpaceSettingsListener: () -> Unit = {},
    private val appCooldownLimitListener: (AppModel) -> Unit = {},
) : ListAdapter<AppModel, RecyclerView.ViewHolder>(DIFF_CALLBACK), Filterable {

    var premiumLocked: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
        }

    var monochromeIcons: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
        }

    companion object {
        const val VIEW_TYPE_APP = 0
        const val VIEW_TYPE_PRIVATE_HEADER = 1
        const val VIEW_TYPE_SECTION_HEADER = 2

        private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val PUNCTUATION_REGEX = Regex("[-_+,. ]")
        private val iconCache = LruCache<String, Drawable>(200)

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<AppModel>() {
            override fun areItemsTheSame(oldItem: AppModel, newItem: AppModel): Boolean = when {
                oldItem is AppModel.App && newItem is AppModel.App ->
                    oldItem.appPackage == newItem.appPackage &&
                        oldItem.user == newItem.user &&
                        oldItem.listId == newItem.listId

                oldItem is AppModel.PinnedShortcut && newItem is AppModel.PinnedShortcut ->
                    oldItem.shortcutId == newItem.shortcutId && oldItem.user == newItem.user

                oldItem is AppModel.PrivateSpaceHeader && newItem is AppModel.PrivateSpaceHeader -> true
                oldItem is AppModel.SectionHeader && newItem is AppModel.SectionHeader ->
                    oldItem.sectionKey == newItem.sectionKey

                else -> false
            }

            override fun areContentsTheSame(oldItem: AppModel, newItem: AppModel): Boolean =
                oldItem == newItem
        }
    }

    private val appFilter = createAppFilter()
    private val myUserHandle = android.os.Process.myUserHandle()
    private val sectionPositions = linkedMapOf<String, Int>()
    private var cachedAllAppsHeaderPosition: Int = -1
    private var iconScope: CoroutineScope? = null
    val sectionCount: Int
        get() = sectionPositions.size
    var cooledOffPackages: Set<String> = emptySet()
        private set
    var maskedPackages: Set<String> = emptySet()
        private set
    var limitedBadges: Map<String, String> = emptyMap()
        private set

    private fun ensureIconScope(): CoroutineScope {
        val existing = iconScope
        if (existing != null) return existing
        return CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { iconScope = it }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        iconScope?.cancel()
        iconScope = null
        super.onDetachedFromRecyclerView(recyclerView)
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is ViewHolder) {
            holder.cancelIconLoad()
        }
        super.onViewRecycled(holder)
    }

    var appsList: MutableList<AppModel> = mutableListOf()
    var appFilteredList: MutableList<AppModel> = mutableListOf()

    /**
     * Bumped on every search change and whenever [appsList] is replaced.
     * A filter started for an older query must not publish after a clear or a new letter.
     */
    private var queryGeneration = 0
    private var activeQuery: String = ""

    /** One object so a background filter cannot mix a new letter with the previous list. */
    @Volatile private var filterRequest = QuerySnapshot(0, "", emptyList())

    override fun getItemViewType(position: Int): Int {
        return when (currentList.getOrNull(position)) {
            is AppModel.PrivateSpaceHeader -> VIEW_TYPE_PRIVATE_HEADER
            is AppModel.SectionHeader -> VIEW_TYPE_SECTION_HEADER
            else -> VIEW_TYPE_APP
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_PRIVATE_HEADER -> PrivateSpaceHeaderViewHolder(
                AdapterPrivateSpaceHeaderBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )
            VIEW_TYPE_SECTION_HEADER -> SectionHeaderViewHolder(
                AdapterAppSectionHeaderBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            else -> ViewHolder(
                AdapterAppDrawerBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (position == RecyclerView.NO_POSITION) return
        val appModel = currentList.getOrNull(position) ?: return
        when {
            holder is PrivateSpaceHeaderViewHolder && appModel is AppModel.PrivateSpaceHeader -> {
                holder.bind(
                    appLabelGravity,
                    premiumLocked,
                    privateSpaceToggleListener,
                    privateSpaceSettingsListener,
                )
            }
            holder is SectionHeaderViewHolder && appModel is AppModel.SectionHeader ->
                holder.bind(appModel, appLabelGravity)

            holder is ViewHolder &&
                (appModel is AppModel.App || appModel is AppModel.PinnedShortcut) -> holder.bind(
                flag,
                appLabelGravity,
                showAppIcons,
                monochromeIcons,
                myUserHandle,
                appModel,
                appModel.appPackage in cooledOffPackages,
                appModel.appPackage in maskedPackages,
                limitedBadges[appModel.appPackage],
                appClickListener,
                appDeleteListener,
                appInfoListener,
                appHideListener,
                appRenameListener,
                appCooldownLimitListener,
                premiumLocked,
                ensureIconScope(),
            )
        }
    }

    override fun getFilter(): Filter = this.appFilter

    private data class QuerySnapshot(
        val generation: Int,
        val query: String,
        val apps: List<AppModel>,
    )

    private data class FilterPayload(
        val generation: Int,
        val query: String,
        val items: List<AppModel>,
    )

    private fun createAppFilter(): Filter {
        return object : Filter() {
            override fun performFiltering(charSearch: CharSequence?): FilterResults {
                val request = filterRequest
                val filterResults = FilterResults()
                filterResults.values = FilterPayload(
                    request.generation,
                    request.query,
                    displayedApps(request.apps, request.query),
                )
                return filterResults
            }

            override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
                val payload = results?.values as? FilterPayload ?: return
                if (payload.generation != queryGeneration || payload.query != activeQuery) return
                submitDisplayedList(payload.items, payload.generation)
            }
        }
    }

    private fun appLabelMatches(appLabel: String, charSearch: CharSequence): Boolean {
        return appLabel.contains(charSearch.trim(), true) ||
            Normalizer.normalize(appLabel, Normalizer.Form.NFD)
                .replace(DIACRITICS_REGEX, "")
                .replace(PUNCTUATION_REGEX, "")
                .contains(charSearch, true)
    }

    fun setAppList(appsList: MutableList<AppModel>, query: CharSequence? = null) {
        val generation = ++queryGeneration
        val text = query?.toString() ?: activeQuery
        activeQuery = text
        val updatedApps = dedupeDrawerRows(appsList).toMutableList()
        this.appsList = updatedApps
        publishQuerySnapshot(generation, text, updatedApps.toList())
        submitDisplayedList(displayedApps(updatedApps, text), generation)
    }

    /**
     * Shows [query] only if it is still the text in the box when the result is ready.
     * A clear publishes the full list immediately. A following letter discards that clear
     * and any older letter, then shows only the new letter.
     */
    fun applyQuery(query: CharSequence?) {
        val text = query?.toString().orEmpty()
        val generation = ++queryGeneration
        activeQuery = text
        val snapshot = appsList.toList()
        publishQuerySnapshot(generation, text, snapshot)
        if (text.isBlank()) {
            submitDisplayedList(displayedApps(snapshot, text), generation)
            return
        }
        appFilter.filter(text)
    }

    private fun publishQuerySnapshot(generation: Int, query: String, snapshot: List<AppModel>) {
        filterRequest = QuerySnapshot(generation, query, snapshot)
    }

    private fun dedupeDrawerRows(items: List<AppModel>): List<AppModel> {
        val seenApps = HashSet<String>()
        val seenShortcuts = HashSet<String>()
        val out = ArrayList<AppModel>(items.size)
        for (item in items) {
            when (item) {
                is AppModel.App -> {
                    if (item.appPackage.isBlank()) continue
                    val key = item.appPackage + "\u0000" + item.user.toString()
                    if (seenApps.add(key)) out.add(item)
                }
                is AppModel.PinnedShortcut -> {
                    val key = item.shortcutId + "\u0000" + item.user.toString()
                    if (seenShortcuts.add(key)) out.add(item)
                }
                else -> out.add(item)
            }
        }
        return out
    }

    private fun displayedApps(source: List<AppModel>, query: CharSequence?): List<AppModel> {
        if (query.isNullOrBlank()) return source.toList()
        val trimmed = query.trim()
        return source.filter { app ->
            app !is AppModel.PrivateSpaceHeader &&
                app !is AppModel.SectionHeader &&
                app.appPackage.isNotBlank() &&
                appLabelMatches(app.appLabel, trimmed)
        }.distinctBy { app ->
            when (app) {
                is AppModel.App -> app.appPackage to app.user
                is AppModel.PinnedShortcut -> app.shortcutId to app.user
                else -> app
            }
        }.sortedBy { app ->
            if (app.appLabel.startsWith(trimmed, ignoreCase = true)) 0 else 1
        }
    }

    private fun submitDisplayedList(items: List<AppModel>, generation: Int) {
        if (generation != queryGeneration) return
        val shown = items.toList()
        appFilteredList = shown.toMutableList()
        rebuildSectionPositions(appFilteredList)
        submitList(shown) {
            if (generation != queryGeneration) return@submitList
            onListChanged(shown)
        }
    }

    fun updateCooledOff(packages: Set<String>) {
        if (cooledOffPackages == packages) return
        cooledOffPackages = packages
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
    }

    fun updateMasked(packages: Set<String>) {
        if (maskedPackages == packages) return
        maskedPackages = packages
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
    }

    fun updateLimitedBadges(badges: Map<String, String>) {
        if (limitedBadges == badges) return
        limitedBadges = badges
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
    }

    fun getSections(): List<String> = sectionPositions.keys.toList()

    fun getPositionForSection(section: String): Int? = sectionPositions[section]

    fun allAppsHeaderPosition(): Int = cachedAllAppsHeaderPosition

    fun sectionLetter(item: AppModel): String? = getSectionLabel(item)

    private fun rebuildSectionPositions(items: List<AppModel>) {
        sectionPositions.clear()
        val privateStart = items.indexOfFirst { it is AppModel.PrivateSpaceHeader }
        val firstLetter = items.indexOfFirst {
            it is AppModel.SectionHeader && it.sectionKey.startsWith("letter_")
        }
        cachedAllAppsHeaderPosition = if (firstLetter >= 0) {
            firstLetter
        } else {
            items.indexOfFirst {
                it is AppModel.SectionHeader && it.sectionKey == "all_apps_gap"
            }
        }
        if (firstLetter > 0) sectionPositions["★"] = 0
        items.forEachIndexed { index, item ->
            if (privateStart >= 0 && index >= privateStart) return@forEachIndexed
            if (firstLetter >= 0 && index < firstLetter) return@forEachIndexed
            if (item is AppModel.SectionHeader && item.sectionKey.startsWith("letter_")) {
                if (sectionPositions.containsKey(item.appLabel).not()) {
                    sectionPositions[item.appLabel] = index + 1
                }
                return@forEachIndexed
            }
            val section = getSectionLabel(item) ?: return@forEachIndexed
            if (sectionPositions.containsKey(section).not()) {
                sectionPositions[section] = index
            }
        }
    }

    private fun getSectionLabel(item: AppModel): String? {
        if (item is AppModel.PrivateSpaceHeader || item is AppModel.SectionHeader || item.appLabel.isBlank()) return null
        val normalized = Normalizer.normalize(item.appLabel.trim(), Normalizer.Form.NFD)
            .replace(DIACRITICS_REGEX, "")
        val leadingChar = normalized.firstOrNull { char -> char.isLetterOrDigit() } ?: return "#"
        return if (leadingChar.isLetter()) leadingChar.uppercaseChar().toString() else "#"
    }

    class SectionHeaderViewHolder(private val binding: AdapterAppSectionHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(header: AppModel.SectionHeader, appLabelGravity: Int) = with(binding) {
            val isLetter = header.sectionKey.startsWith("letter_")
            val isGap = header.sectionKey == "all_apps_gap"
            sectionTitle.text = if (isGap) "" else header.appLabel
            sectionTitle.gravity = if (isLetter) android.view.Gravity.START else appLabelGravity
            val resources = sectionTitle.resources
            val top = when {
                isGap -> resources.getDimensionPixelSize(R.dimen.drawer_all_apps_padding_top)
                isLetter -> 16.dpToPx()
                else -> resources.getDimensionPixelSize(R.dimen.drawer_section_padding_top)
            }
            val bottom = if (isLetter) 2.dpToPx() else resources.getDimensionPixelSize(R.dimen.drawer_section_padding_top) / 2
            sectionTitle.setPaddingRelative(
                sectionTitle.paddingStart,
                top,
                sectionTitle.paddingEnd,
                bottom,
            )
        }
    }

    class PrivateSpaceHeaderViewHolder(private val binding: AdapterPrivateSpaceHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(
            appLabelGravity: Int,
            premiumLocked: Boolean,
            toggleListener: () -> Unit,
            settingsListener: () -> Unit,
        ) = with(binding) {
            privateSpaceTitle.gravity = appLabelGravity
            privateSpaceTitle.alpha = if (premiumLocked) PremiumAccess.LOCKED_ALPHA else 1f
            privateSpaceTitle.setOnClickListener { toggleListener() }
            privateSpaceTitle.setOnLongClickListener {
                settingsListener()
                true
            }
        }
    }

    class ViewHolder(private val binding: AdapterAppDrawerBinding) :
        RecyclerView.ViewHolder(binding.root) {
        private var renameWatcher: TextWatcher? = null
        private var cachedDefaultAppName: String = ""
        private var iconJob: Job? = null
        private var boundIconKey: String? = null

        fun cancelIconLoad() {
            iconJob?.cancel()
            iconJob = null
            boundIconKey = null
        }

        fun bind(
            flag: Int,
            appLabelGravity: Int,
            showAppIcons: Boolean,
            monochromeIcons: Boolean,
            myUserHandle: UserHandle,
            appModel: AppModel,
            isCoolingOff: Boolean,
            isMasked: Boolean,
            limitBadge: String?,
            clickListener: (AppModel) -> Unit,
            appDeleteListener: (AppModel) -> Unit,
            appInfoListener: (AppModel) -> Unit,
            appHideListener: (AppModel, Int) -> Unit,
            appRenameListener: (AppModel, String) -> Unit,
            cooldownLimitListener: (AppModel) -> Unit,
            premiumLocked: Boolean,
            iconScope: CoroutineScope,
        ) = with(binding) {
            cachedDefaultAppName = ""
            val lockedAlpha = if (premiumLocked) PremiumAccess.LOCKED_ALPHA else 1f
            appHide.alpha = lockedAlpha
            appRename.alpha = lockedAlpha
            appCooldownLimit.alpha = lockedAlpha
            appHideLayout.visibility = View.GONE
            renameLayout.visibility = View.GONE
            appRow.visibility = View.VISIBLE
            appTitle.visibility = View.VISIBLE

            // Show indicators in title based on app type and state
            val baseLabel = if (isMasked && appModel.appPackage.isNotBlank()) {
                MindfulMorningManager.MASKED_LABEL
            } else {
                buildString {
                    append(appModel.appLabel)
                    if (appModel.isNew) append(" ✦")
                }
            }
            if (!isMasked && isCoolingOff && appModel.appPackage.isNotBlank()) {
                val indicator = "  ⏸"
                val full = baseLabel + indicator
                val span = SpannableString(full)
                val start = full.length - indicator.length
                span.setSpan(RelativeSizeSpan(0.85f), start, full.length, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE)
                span.setSpan(
                    ForegroundColorSpan(appTitle.context.getColorFromAttr(R.attr.primaryColorTrans80)),
                    start, full.length, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                appTitle.text = span
            } else {
                appTitle.text = baseLabel
            }
            appTitle.gravity = appLabelGravity
            if (!isMasked && !limitBadge.isNullOrBlank()) {
                tvAppLimitBadge.text = limitBadge
                tvAppLimitBadge.isVisible = true
            } else {
                tvAppLimitBadge.isVisible = false
            }
            setAppIcon(showAppIcons, monochromeIcons, appModel, isMasked, iconScope)
            otherProfileIndicator.isVisible = appModel.user != myUserHandle

            appTitle.setOnClickListener { clickListener(appModel) }
            appCooldownLimit.setOnClickListener {
                appHideLayout.visibility = View.GONE
                appRow.visibility = View.VISIBLE
                appTitle.visibility = View.VISIBLE
                cooldownLimitListener(appModel)
            }

            appTitle.setOnLongClickListener {
                if (appModel.appPackage.isNotEmpty()) {
                    appDelete.alpha = when (
                        appModel is AppModel.PinnedShortcut || !root.context.isSystemApp(appModel.appPackage, appModel.user)
                    ) {
                        true -> 1.0f
                        false -> 0.5f
                    }
                    appHide.text = if (flag == Constants.FLAG_HIDDEN_APPS)
                        root.context.getString(R.string.adapter_show)
                    else
                        root.context.getString(R.string.adapter_hide)
                    appRow.visibility = View.INVISIBLE
                    appTitle.visibility = View.INVISIBLE
                    appHide.alpha = when (appModel is AppModel.PinnedShortcut) {
                        true -> 0.5f
                        false -> lockedAlpha
                    }
                    appHideLayout.visibility = View.VISIBLE
                    // Only allow renaming non hidden apps
                    appRename.isVisible = flag != Constants.FLAG_HIDDEN_APPS
                }
                true
            }

            // Configure rename behavior
            appRename.setOnClickListener {
                if (appModel.appPackage.isNotEmpty()) {
                    cachedDefaultAppName = getAppName(etAppRename.context, appModel.appPackage, appModel.user)
                    etAppRename.hint = cachedDefaultAppName
                    etAppRename.setText(appModel.appLabel)
                    etAppRename.setSelectAllOnFocus(true)
                    renameLayout.visibility = View.VISIBLE
                    appHideLayout.visibility = View.GONE
                    etAppRename.showKeyboard()
                    etAppRename.imeOptions = EditorInfo.IME_ACTION_DONE
                }
            }
            etAppRename.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) {
                    renameLayout.visibility = View.GONE
                }
                appRow.visibility = if (hasFocus) View.INVISIBLE else View.VISIBLE
                appTitle.visibility = if (hasFocus) View.INVISIBLE else View.VISIBLE
            }
            renameWatcher?.let { etAppRename.removeTextChangedListener(it) }
            val watcher = object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    etAppRename.hint = cachedDefaultAppName
                }

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {
                }

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    etAppRename.hint = ""
                }
            }
            renameWatcher = watcher
            etAppRename.addTextChangedListener(watcher)
            etAppRename.setOnEditorActionListener { _, actionCode, _ ->
                if (actionCode == EditorInfo.IME_ACTION_DONE) {
                    etAppRename.hideKeyboard()
                    val renameLabel = etAppRename.text.toString().trim()
                    if (renameLabel.isNotBlank() && appModel.appPackage.isNotBlank()) {
                        appRenameListener(appModel, renameLabel)
                    }
                    renameLayout.visibility = View.GONE
                    appRow.visibility = View.VISIBLE
                    appTitle.visibility = View.VISIBLE
                    return@setOnEditorActionListener true
                }
                false
            }
            tvSaveRename.setOnClickListener {
                etAppRename.hideKeyboard()
                val renameLabel = etAppRename.text.toString().trim()
                if (renameLabel.isNotBlank() && appModel.appPackage.isNotBlank()) {
                    appRenameListener(appModel, renameLabel)
                } else {
                    val defaultName = cachedDefaultAppName.ifBlank {
                        getAppName(etAppRename.context, appModel.appPackage, appModel.user)
                    }
                    appRenameListener(appModel, defaultName)
                }
                renameLayout.visibility = View.GONE
                appRow.visibility = View.VISIBLE
                appTitle.visibility = View.VISIBLE
            }
            appInfo.setOnClickListener { appInfoListener(appModel) }
            appDelete.setOnClickListener { appDeleteListener(appModel) }
            appMenuClose.setOnClickListener {
                appHideLayout.visibility = View.GONE
                appRow.visibility = View.VISIBLE
                appTitle.visibility = View.VISIBLE
            }
            appRenameClose.setOnClickListener {
                renameLayout.visibility = View.GONE
                appRow.visibility = View.VISIBLE
                appTitle.visibility = View.VISIBLE
            }
            appHide.setOnClickListener {
                val row = bindingAdapterPosition
                if (row != RecyclerView.NO_POSITION) appHideListener(appModel, row)
            }
        }

        private fun setAppIcon(
            showAppIcons: Boolean,
            monochromeIcons: Boolean,
            appModel: AppModel,
            isMasked: Boolean,
            iconScope: CoroutineScope,
        ) {
            val iconView = binding.appIcon
            iconJob?.cancel()
            iconJob = null
            binding.appTitle.setCompoundDrawablesRelative(null, null, null, null)
            binding.appTitle.compoundDrawablePadding = 0
            if (!showAppIcons || appModel.appPackage.isBlank()) {
                boundIconKey = null
                iconView.setImageDrawable(null)
                iconView.isVisible = false
                return
            }
            val densityDpi = iconView.resources.displayMetrics.densityDpi
            val baseKey = when (appModel) {
                is AppModel.PinnedShortcut ->
                    "shortcut:${appModel.appPackage}|${appModel.shortcutId}|${appModel.user}|$densityDpi"
                is AppModel.App ->
                    "app:${appModel.appPackage}|${appModel.activityClassName.orEmpty()}|${appModel.user}|$densityDpi"
                else -> ""
            }
            if (baseKey.isEmpty()) {
                boundIconKey = null
                iconView.setImageDrawable(null)
                iconView.isVisible = false
                return
            }
            val cacheKey = "$baseKey|mono=$monochromeIcons"
            boundIconKey = cacheKey
            val cached = iconCache.get(cacheKey)
            if (cached != null) {
                applyIconDrawable(iconView, cached, isMasked && !monochromeIcons)
                return
            }
            val appContext = iconView.context.applicationContext
            iconView.setImageDrawable(null)
            iconView.isVisible = true
            iconJob = iconScope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    loadAppIcon(appContext, appModel, densityDpi)?.let { icon ->
                        if (monochromeIcons) icon.asGreyscale() else icon
                    }
                }
                if (loaded != null) {
                    iconCache.put(cacheKey, loaded)
                }
                if (boundIconKey != cacheKey) return@launch
                if (loaded == null) {
                    iconView.setImageDrawable(null)
                    iconView.isVisible = false
                } else {
                    applyIconDrawable(iconView, loaded, isMasked && !monochromeIcons)
                }
            }
        }

        private fun applyIconDrawable(
            iconView: android.widget.ImageView,
            drawable: Drawable,
            isMasked: Boolean,
        ) {
            val displayDrawable = if (isMasked) {
                (drawable.constantState?.newDrawable(iconView.resources)?.mutate() ?: drawable).asGreyscale()
            } else {
                drawable
            }
            iconView.setImageDrawable(displayDrawable)
            iconView.isVisible = true
        }

        private fun loadAppIcon(
            context: Context,
            appModel: AppModel,
            densityDpi: Int,
        ): Drawable? {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
                ?: return null
            return try {
                when (appModel) {
                    is AppModel.PinnedShortcut -> {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N_MR1) {
                            val query = LauncherApps.ShortcutQuery().apply {
                                setPackage(appModel.appPackage)
                                setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                            }
                            launcherApps.getShortcuts(query, appModel.user)
                                ?.firstOrNull { it.id == appModel.shortcutId }
                                ?.let { launcherApps.getShortcutIconDrawable(it, densityDpi) }
                        } else {
                            null
                        }
                    }

                    is AppModel.App -> {
                        val activities = launcherApps.getActivityList(appModel.appPackage, appModel.user)
                        activities.firstOrNull { it.componentName.className == appModel.activityClassName }
                            ?.getBadgedIcon(densityDpi)
                            ?: activities.firstOrNull()?.getBadgedIcon(densityDpi)
                    }

                    else -> null
                }
            } catch (_: Exception) {
                null
            }
        }

        private fun getAppName(context: Context, appPackage: String, user: UserHandle): String {
            if (appPackage.isBlank()) return ""
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
                ?: return ""
            return try {
                val activityList = launcherApps.getActivityList(appPackage, user)
                if (activityList.isNotEmpty()) {
                    activityList.first().label.toString()
                } else {
                    val packageManager = context.packageManager
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(appPackage, 0)
                    ).toString()
                }
            } catch (_: Exception) {
                "" // As a fallback, display an empty string.
            }
        }
    }
}
