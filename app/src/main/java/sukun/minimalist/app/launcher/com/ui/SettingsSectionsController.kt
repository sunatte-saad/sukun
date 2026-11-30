package sukun.minimalist.app.launcher.com.ui

import android.content.res.ColorStateList
import android.os.Build
import android.text.Layout
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.widget.SettingsSectionsLayout

/**
 * Android 16 Material 3 Expressive Settings controller:
 * - Main Hub: Two segmented preference card clusters (22dp outer / 6dp inner corners)
 *   with bespoke circular icons, live status text, and clear 2-line manifests.
 * - Sub-Screen (Spoke): Floating Android top bar ("← Category") + true multi-group
 *   M3 Expressive preference cards separated by crisp section eyebrows (no giant boxes
 *   around dividers or headers) and smooth cubic-out transitions.
 */
class SettingsSectionsController(
    private val container: SettingsSectionsLayout,
    private val prefs: Prefs,
    private val metaProvider: ((String) -> HubMeta)? = null,
) {

    data class HubMeta(
        val iconRes: Int,
        val contents: String,
        val statusBadge: String = "",
    )

    private val cards = LinkedHashMap<String, ViewGroup>()
    private val titleTextSizesPx = mutableMapOf<TextView, Float>()
    private val titleOriginals = mutableMapOf<TextView, CharSequence>()
    private val subtitleViews = mutableMapOf<String, TextView>()
    private val badgeViews = mutableMapOf<String, TextView>()
    private val iconViews = mutableMapOf<String, ImageView>()
    private val backArrowViews = mutableMapOf<String, TextView>()
    private val titleViews = mutableMapOf<String, TextView>()

    var editMode = false
        private set

    private var expandedKey: String? = null

    var onEditModeChanged: ((Boolean) -> Unit)? = null
    var onSpokeChanged: ((String?) -> Unit)? = null

    fun attach() {
        (container.findViewById<View>(R.id.sectionSukun) as? ViewGroup)?.let { card ->
            ensureBody(card)
            prepareCard(card, SUKUN_KEY)
            cards[SUKUN_KEY] = card
        }
        SECTION_IDS.forEach { (key, id) ->
            (container.findViewById<View>(id) as? ViewGroup)?.let { card ->
                ensureBody(card)
                prepareCard(card, key)
                cards[key] = card
            }
        }
        container.setPinned(R.id.sectionSukun)
        container.setFullWidth(R.id.sectionSukun, true)
        container.setGroupStarts(R.id.sectionHomeScreen, R.id.sectionGestures)
        container.onOrderChanged = { ids -> persistOrder(ids) }
        applyOrder()
        applyWidths()
        applyPresentation(animate = false)
        container.post { applyPresentation(animate = false) }
    }

    fun refreshSummaries() {
        val provider = metaProvider ?: return
        val isHub = expandedKey == null && !editMode
        SECTION_IDS.keys.forEach { key ->
            val meta = provider(key)
            subtitleViews[key]?.let { tv ->
                tv.text = meta.contents
                tv.isVisible = isHub && meta.contents.isNotBlank()
            }
            badgeViews[key]?.let { tv ->
                tv.text = meta.statusBadge
                tv.isVisible = isHub && meta.statusBadge.isNotBlank()
            }
            iconViews[key]?.let { iv ->
                iv.setImageResource(meta.iconRes)
                iv.isVisible = isHub
            }
        }
        // Re-apply spoke card corners if visibility of dynamic rows changed
        expandedKey?.let { key ->
            cards[key]?.findViewById<ViewGroup>(R.id.settingsSectionBody)?.let { body ->
                styleSpokeChildrenAsM3Groups(body)
            }
        }
    }

    fun setEditMode(enabled: Boolean) {
        if (editMode == enabled) return
        editMode = enabled
        if (enabled) expandedKey = null
        container.editMode = enabled
        applyEditChrome()
        applyPresentation(animate = false)
        onEditModeChanged?.invoke(enabled)
    }

    /** Returns from a focused Spoke back to the Hub; returns false if already on the Hub. */
    fun collapseAll(): Boolean {
        if (expandedKey == null) return false
        expandedKey = null
        applyPresentation(animate = true)
        (container.parent as? ScrollView)?.scrollTo(0, 0)
        return true
    }

    /** Jumps directly into a specific Spoke and smoothly scrolls to [targetViewId]. */
    fun openSectionAndScrollTo(key: String, targetViewId: Int? = null) {
        if (key !in SECTION_IDS) return
        if (editMode) setEditMode(false)
        expandedKey = key
        applyPresentation(animate = true)
        val card = cards[key] ?: return
        val scrollView = container.parent as? ScrollView ?: return
        scrollView.post {
            val target = targetViewId?.let { card.findViewById<View>(it) }
            if (target != null && target.isVisible) {
                val rect = android.graphics.Rect()
                target.getDrawingRect(rect)
                scrollView.offsetDescendantRectToMyCoords(target, rect)
                val targetY = (rect.top - (28 * card.resources.displayMetrics.density).toInt()).coerceAtLeast(0)
                scrollView.smoothScrollTo(0, targetY)
                target.alpha = 0.45f
                target.animate().alpha(1f).setDuration(360L).start()
            } else {
                scrollView.scrollTo(0, 0)
            }
        }
    }

    /** Opens the Spoke that contains [target], used by onboarding. */
    fun expandContaining(target: View) {
        var current: View? = target
        while (current != null) {
            val key = cards.entries.firstOrNull { it.value === current }?.key
            if (key != null) {
                if (key != SUKUN_KEY && expandedKey != key) {
                    expandedKey = key
                    applyPresentation(animate = true)
                }
                val card = cards[key] ?: return
                (container.parent as? ScrollView)?.post {
                    (container.parent as? ScrollView)?.smoothScrollTo(0, card.top)
                }
                return
            }
            current = current.parent as? View
        }
    }

    private fun applyWidths() {
        SECTION_IDS.values.forEach { id -> container.setFullWidth(id, true) }
    }

    private fun applyOrder() {
        val stored = prefs.settingsSectionOrder.filter { it in SECTION_IDS }
        val keys = if (stored.isNotEmpty() && stored != LEGACY_DEFAULT_ORDER) {
            stored + DEFAULT_ORDER.filterNot { it in stored }
        } else {
            DEFAULT_ORDER
        }
        container.setOrder(listOf(R.id.sectionSukun) + keys.mapNotNull { SECTION_IDS[it] })
    }

    private fun applyPresentation(animate: Boolean) {
        val activeSpoke = if (editMode) null else expandedKey
        prefs.settingsExpandedSection = activeSpoke.orEmpty()
        cards.forEach { (key, card) ->
            val isSukun = key == SUKUN_KEY
            val isHub = activeSpoke == null
            val isThisSpoke = activeSpoke == key

            card.isVisible = isHub || isThisSpoke
            val collapsed = !isSukun && !isThisSpoke
            val body = card.findViewById<ViewGroup>(R.id.settingsSectionBody)
            body?.isVisible = !collapsed
            container.setCollapsed(card.id, collapsed)
            applyCompactMetrics(key, card, collapsed, isThisSpoke)
            applyChromeIndicators(key, card, collapsed, isThisSpoke)

            if (isThisSpoke && body != null) {
                styleSpokeChildrenAsM3Groups(body)
                if (animate) {
                    val d = card.resources.displayMetrics.density
                    card.animate().cancel()
                    card.alpha = 0f
                    card.translationX = 18f * d
                    card.animate()
                        .alpha(1f)
                        .translationX(0f)
                        .setDuration(200L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
            }

            val header = card.getChildAt(0)
            if (isSukun) {
                card.setOnClickListener(null)
                card.isClickable = false
                header?.setOnClickListener(null)
                header?.isClickable = false
                card.findViewById<View>(R.id.sukunHiddenApps)?.isClickable = true
            } else if (editMode) {
                card.setOnClickListener(null)
                card.isClickable = false
                header?.setOnClickListener(null)
                header?.isClickable = false
            } else if (isHub) {
                val openSpoke = View.OnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    expandedKey = key
                    applyPresentation(animate = true)
                    (container.parent as? ScrollView)?.scrollTo(0, 0)
                }
                card.setOnClickListener(openSpoke)
                card.isClickable = true
                header?.setOnClickListener(openSpoke)
                header?.isClickable = true
            } else {
                card.setOnClickListener(null)
                card.isClickable = false
                header?.setOnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    collapseAll()
                }
                header?.isClickable = true
            }
            card.setOnLongClickListener(null)
        }
        refreshSummaries()
        onSpokeChanged?.invoke(activeSpoke)
        container.requestLayout()
    }

    /**
     * Groups visible preference rows inside a Spoke into Android 16 Material 3 Expressive
     * segmented card clusters, treating section eyebrow headers and plain View dividers
     * as transparent group separators instead of cards.
     */
    private fun styleSpokeChildrenAsM3Groups(body: ViewGroup) {
        val d = body.resources.displayMetrics.density
        val padH = (18 * d).toInt()
        val padV = (16 * d).toInt()
        val gapPx = (4 * d).toInt()

        val groups = mutableListOf<MutableList<View>>()
        var currentGroup = mutableListOf<View>()
        var sawAnyGroup = false

        fun flushGroup() {
            if (currentGroup.isNotEmpty()) {
                groups.add(currentGroup)
                currentGroup = mutableListOf()
                sawAnyGroup = true
            }
        }

        for (i in 0 until body.childCount) {
            val child = body.getChildAt(i)
            if (child.visibility == View.GONE) continue

            val isEyebrow = child is TextView && (child.tag == "settings_eyebrow" || (child.id == View.NO_ID && !child.isClickable))
            val isDivider = child !is ViewGroup && child !is TextView

            when {
                isEyebrow -> {
                    flushGroup()
                    val tv = child as TextView
                    tv.background = null
                    tv.minimumHeight = 0
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    tv.letterSpacing = 0.08f
                    tv.isAllCaps = true
                    tv.alpha = 0.62f
                    tv.setPadding((8 * d).toInt(), if (sawAnyGroup) (18 * d).toInt() else (6 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                    (tv.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
                }
                isDivider -> {
                    flushGroup()
                    child.background = null
                    child.minimumHeight = 0
                    child.setPadding(0, 0, 0, 0)
                    (child.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                        lp.height = (10 * d).toInt()
                        lp.setMargins(0, 0, 0, 0)
                        child.layoutParams = lp
                    }
                }
                else -> currentGroup.add(child)
            }
        }
        flushGroup()

        val scaledDensity = body.resources.displayMetrics.scaledDensity.coerceAtLeast(1f)
        groups.forEach { group ->
            group.forEachIndexed { idx, child ->
                val bgRes = when {
                    group.size == 1 -> R.drawable.bg_m3_group_single
                    idx == 0 -> R.drawable.bg_m3_group_top
                    idx == group.lastIndex -> R.drawable.bg_m3_group_bottom
                    else -> R.drawable.bg_m3_group_middle
                }
                child.setBackgroundResource(bgRes)
                child.setPadding(padH, padV, padH, padV)
                child.minimumHeight = (62 * d).toInt()
                normalizeSpokeTypography(child, scaledDensity)
                (child.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                    lp.topMargin = if (idx == 0) 0 else gapPx
                    lp.bottomMargin = 0
                    lp.marginStart = 0
                    lp.marginEnd = 0
                    child.layoutParams = lp
                }
            }
        }
    }

    /**
     * Keeps inner Spoke row labels & values consistent (14.5sp) across xhdpi/xxhdpi/xxxhdpi
     * where @dimen/text_small scales up to 18sp, while preserving smaller subtitles & chips.
     */
    private fun normalizeSpokeTypography(view: View, scaledDensity: Float) {
        if (view is TextView) {
            val sp = view.textSize / scaledDensity
            if (sp >= 16.5f) {
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                normalizeSpokeTypography(view.getChildAt(i), scaledDensity)
            }
        }
    }

    private fun prepareCard(card: ViewGroup, key: String) {
        val lp = card.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            lp.setMargins(0, 0, 0, 0)
            card.layoutParams = lp
        }
        card.clipToOutline = false
        card.clipChildren = true
        card.clipToPadding = true
        if (key != SUKUN_KEY) {
            ensureHeaderChrome(card, key)
        }
    }

    private fun ensureHeaderChrome(card: ViewGroup, key: String) {
        if (card.findViewById<View>(R.id.settingsBackChevron) != null) return
        val originalTitle = card.getChildAt(0) as? TextView ?: return
        val ctx = card.context
        val density = card.resources.displayMetrics.density

        val savedTransition = card.layoutTransition
        card.layoutTransition = null
        val headerLp = originalTitle.layoutParams
        detachImmediately(originalTitle)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = headerLp
            clipChildren = false
            clipToPadding = false
        }

        val backSize = (44 * density).toInt()
        val backArrow = TextView(ctx).apply {
            text = "←"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            setTextColor(ctx.getColorFromAttr(R.attr.primaryColor))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_android_settings_icon_circle)
            layoutParams = LinearLayout.LayoutParams(backSize, backSize).apply {
                marginEnd = (14 * density).toInt()
            }
            isVisible = false
        }
        backArrowViews[key] = backArrow

        val iconSize = (42 * density).toInt()
        val iconPad = (10 * density).toInt()
        val iconBadge = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                marginEnd = (16 * density).toInt()
            }
            setBackgroundResource(R.drawable.bg_android_settings_icon_circle)
            setPadding(iconPad, iconPad, iconPad, iconPad)
            scaleType = ImageView.ScaleType.FIT_CENTER
            imageTintList = ColorStateList.valueOf(ctx.getColorFromAttr(R.attr.primaryColor))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        iconViews[key] = iconBadge

        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleLine = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        titleViews[key] = originalTitle
        originalTitle.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f,
        )
        titleLine.addView(originalTitle)

        val badge = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(ctx.getColorFromAttr(R.attr.primaryColorTrans50))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = (10 * density).toInt()
            }
            isVisible = false
        }
        badgeViews[key] = badge
        titleLine.addView(badge)

        textCol.addView(titleLine)

        val subtitle = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(ctx.getColorFromAttr(R.attr.primaryColorTrans80))
            alpha = 0.7f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(2f * density, 1f)
            setPaddingRelative(0, (4 * density).toInt(), 0, 0)
            isVisible = false
        }
        subtitleViews[key] = subtitle
        textCol.addView(subtitle)

        val chevron = TextView(ctx).apply {
            id = R.id.settingsBackChevron
            text = "›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(ctx.getColorFromAttr(R.attr.primaryColorTrans50))
            alpha = 0.55f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = (10 * density).toInt()
            }
            isVisible = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val handle = ImageView(ctx).apply {
            id = R.id.settingsDragHandle
            setImageResource(R.drawable.ic_drag_handle)
            contentDescription = ctx.getString(R.string.settings_reorder_handle)
            val pad = (10 * density).toInt()
            setPadding(pad, pad, pad, pad)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            isVisible = false
            alpha = 0.7f
        }

        row.addView(backArrow)
        row.addView(iconBadge)
        row.addView(textCol)
        row.addView(chevron)
        row.addView(handle)

        card.addView(row, 0)
        card.layoutTransition = savedTransition
    }

    private fun applyChromeIndicators(key: String, card: ViewGroup, collapsed: Boolean, isSpoke: Boolean) {
        if (key == SUKUN_KEY) return
        card.findViewById<View>(R.id.settingsBackChevron)?.isVisible = collapsed && !editMode
        card.findViewById<View>(R.id.settingsDragHandle)?.isVisible = editMode
        backArrowViews[key]?.isVisible = isSpoke && !editMode

        val body = card.findViewById<View>(R.id.settingsSectionBody)
        if (collapsed && !editMode) {
            card.clipToOutline = false
            val hubBg = when (key) {
                "home", "gestures" -> R.drawable.bg_m3_group_top
                "appearance", "account" -> R.drawable.bg_m3_group_bottom
                else -> R.drawable.bg_m3_group_middle
            }
            card.setBackgroundResource(hubBg)
            body?.background = null
            body?.setPadding(0, 0, 0, 0)
        } else if (isSpoke && !editMode) {
            card.clipToOutline = false
            card.background = null
            body?.background = null
            body?.setPadding(0, 0, 0, 0)
        } else {
            card.setBackgroundResource(R.drawable.bg_m3_group_single)
            card.clipToOutline = false
            body?.background = null
            body?.setPadding(0, 0, 0, 0)
        }
    }

    private fun applyCompactMetrics(key: String, card: ViewGroup, collapsed: Boolean, isSpoke: Boolean) {
        val header = card.getChildAt(0)
        val density = card.resources.displayMetrics.density
        card.minimumHeight = if (collapsed && !editMode) (HUB_CARD_MIN_HEIGHT_DP * density).toInt() else 0

        if (key != SUKUN_KEY) {
            if (collapsed) {
                val h = (18f * density).toInt()
                val v = (16f * density).toInt()
                card.setPadding(h, v, h, v)
            } else {
                val h = (4f * density).toInt()
                val top = (4f * density).toInt()
                val bottom = (16f * density).toInt()
                card.setPadding(h, top, h, bottom)
            }
        }

        (card as? LinearLayout)?.gravity = if (collapsed) Gravity.CENTER_VERTICAL else Gravity.TOP
        val headerLp = header?.layoutParams as? ViewGroup.MarginLayoutParams
        if (headerLp != null) {
            headerLp.width = ViewGroup.LayoutParams.MATCH_PARENT
            headerLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            if (collapsed) {
                headerLp.setMargins(0, 0, 0, 0)
            } else {
                headerLp.setMargins((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (14 * density).toInt())
            }
            header.layoutParams = headerLp
        }
        val titleView = titleViews[key] ?: headerTitle(card) ?: return
        configureTitle(titleView, key, isSpoke)
    }

    private fun headerTitle(card: ViewGroup): TextView? {
        val header = card.getChildAt(0) ?: return null
        if (header is TextView) return header
        if (header is ViewGroup) {
            header.findViewById<TextView>(R.id.sukunHiddenApps)?.let { return it }
            for (index in 0 until header.childCount) {
                val child = header.getChildAt(index)
                if (child is LinearLayout && child.childCount > 0) {
                    val first = child.getChildAt(0)
                    if (first is LinearLayout && first.childCount > 0) {
                        (first.getChildAt(0) as? TextView)?.let { return it }
                    }
                    (first as? TextView)?.let { return it }
                }
                if (child is TextView && child.id != R.id.settingsBackChevron) return child
            }
        }
        return null
    }

    private fun configureTitle(title: TextView, key: String, isSpoke: Boolean) {
        titleTextSizesPx.getOrPut(title) { title.textSize }
        val original = titleOriginals.getOrPut(title) { title.text }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            title.breakStrategy = Layout.BREAK_STRATEGY_HIGH_QUALITY
            title.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        }
        title.includeFontPadding = false
        TextViewCompat.setAutoSizeTextTypeWithDefaults(title, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE)
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
        title.text = original
        if (key != SUKUN_KEY) {
            val sp = if (isSpoke) 20f else 17.5f
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            title.setPadding(0, 0, 0, 0)
            (title.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
        }
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        title.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        title.textAlignment = View.TEXT_ALIGNMENT_GRAVITY
    }

    private fun applyEditChrome() {
        cards.forEach { (key, card) ->
            card.foreground = null
            card.scaleX = 1f
            card.scaleY = 1f
            card.rotation = 0f
            card.findViewById<View>(R.id.settingsDragHandle)?.isVisible = editMode && key != SUKUN_KEY
            card.findViewById<View>(R.id.settingsBackChevron)?.isVisible = false
        }
    }

    private fun ensureBody(card: ViewGroup): ViewGroup {
        val existing = card.findViewById<ViewGroup>(R.id.settingsSectionBody)
        if (existing != null) return existing
        val body = LinearLayout(card.context).apply {
            id = R.id.settingsSectionBody
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            clipChildren = false
            clipToPadding = false
        }
        val savedTransition = card.layoutTransition
        card.layoutTransition = null
        val toMove = (1 until card.childCount).map { card.getChildAt(it) }
        toMove.forEach { child ->
            val lp = child.layoutParams
            detachImmediately(child)
            if (child.parent == null) {
                body.addView(child, lp)
            }
        }
        if (body.parent == null) {
            card.addView(body)
        }
        card.layoutTransition = savedTransition
        return body
    }

    private fun detachImmediately(child: View) {
        val parent = child.parent as? ViewGroup ?: return
        val savedTransition = parent.layoutTransition
        parent.layoutTransition = null
        parent.endViewTransition(child)
        parent.removeView(child)
        parent.layoutTransition = savedTransition
    }

    private fun persistOrder(ids: List<Int>) {
        val byId = SECTION_IDS.entries.associate { (key, id) -> id to key }
        prefs.settingsSectionOrder = ids.mapNotNull { byId[it] }
    }

    private companion object {
        const val HUB_CARD_MIN_HEIGHT_DP = 82f
        const val SUKUN_KEY = "sukun"

        val SECTION_IDS = linkedMapOf(
            "home" to R.id.sectionHomeScreen,
            "focus" to R.id.sectionFocus,
            "appearance" to R.id.sectionAppearance,
            "gestures" to R.id.sectionGestures,
            "account" to R.id.sectionAccount,
        )

        val DEFAULT_ORDER = listOf("home", "focus", "appearance", "gestures", "account")
        val LEGACY_DEFAULT_ORDER = listOf("account", "home", "focus", "appearance", "gestures")
    }
}
