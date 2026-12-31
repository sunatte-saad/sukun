package sukun.minimalist.app.launcher.com.ui

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.ColorDrawable
import android.os.BatteryManager
import android.util.TypedValue
import android.os.Build
import android.os.SystemClock
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import sukun.minimalist.app.launcher.com.MainViewModel
import sukun.minimalist.app.launcher.com.data.OnboardingAction
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.AppModel
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.MindfulMorningManager
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.data.PrayerState
import sukun.minimalist.app.launcher.com.data.WeatherData
import sukun.minimalist.app.launcher.com.data.TodoItem
import sukun.minimalist.app.launcher.com.data.formatReminderTime
import sukun.minimalist.app.launcher.com.data.toReminderList
import sukun.minimalist.app.launcher.com.data.toTodoJson
import sukun.minimalist.app.launcher.com.data.toTodoList
import sukun.minimalist.app.launcher.com.databinding.FragmentHomeBinding
import sukun.minimalist.app.launcher.com.helper.appUsagePermissionGranted
import sukun.minimalist.app.launcher.com.helper.asGreyscale
import sukun.minimalist.app.launcher.com.helper.canOpenNotificationsInFocusMode
import sukun.minimalist.app.launcher.com.helper.dpToPx
import sukun.minimalist.app.launcher.com.helper.applySystemBarInsets
import sukun.minimalist.app.launcher.com.helper.safeNavigate
import sukun.minimalist.app.launcher.com.helper.applyLauncherStatusBarVisibility
import sukun.minimalist.app.launcher.com.helper.expandNotificationDrawer
import sukun.minimalist.app.launcher.com.helper.getFocusModeStatus
import sukun.minimalist.app.launcher.com.helper.getChangedAppTheme
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.helper.isDarkThemeOn
import sukun.minimalist.app.launcher.com.helper.getUserHandleFromString
import sukun.minimalist.app.launcher.com.MainActivity
import sukun.minimalist.app.launcher.com.helper.PremiumAccess
import sukun.minimalist.app.launcher.com.helper.isAccessServiceEnabled
import sukun.minimalist.app.launcher.com.helper.showAccessibilityDisclosure
import sukun.minimalist.app.launcher.com.helper.MyAccessibilityService
import sukun.minimalist.app.launcher.com.helper.isPackageInstalled
import sukun.minimalist.app.launcher.com.helper.applyDeviceLocationDeniedFallbacks
import sukun.minimalist.app.launcher.com.helper.promptForManualCityIfNeeded
import sukun.minimalist.app.launcher.com.helper.openAlarmApp
import sukun.minimalist.app.launcher.com.helper.openCalendar
import sukun.minimalist.app.launcher.com.helper.openCameraApp
import sukun.minimalist.app.launcher.com.helper.openDialerApp
import sukun.minimalist.app.launcher.com.helper.openSearch
import sukun.minimalist.app.launcher.com.helper.showToast
import sukun.minimalist.app.launcher.com.helper.prayerKeyToMark
import sukun.minimalist.app.launcher.com.helper.toOverlayText
import sukun.minimalist.app.launcher.com.listener.OnSwipeTouchListener
import sukun.minimalist.app.launcher.com.helper.openGooglePrayerTimes
import sukun.minimalist.app.launcher.com.helper.openGoogleWeather
import sukun.minimalist.app.launcher.com.listener.ViewSwipeTouchListener
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

class HomeFragment : Fragment(), View.OnClickListener, View.OnLongClickListener {

    private lateinit var prefs: Prefs
    private lateinit var viewModel: MainViewModel
    private var deviceManager: DevicePolicyManager? = null
    private var focusModeJob: Job? = null
    private var prayerJob: Job? = null
    private var dateTimeJob: Job? = null
    private var mindfulMorningUnmaskJob: Job? = null
    private var systemTimeReceiver: BroadcastReceiver? = null
    private var currentPrayerState: PrayerState? = null
    private val prayerRefreshBackoffStartMs = 5_000L
    private val prayerRefreshBackoffMaxMs = 60_000L
    private var defaultHomeAppsPaddingTop = 0
    private var defaultHomeAppsPaddingBottom = 0
    private var topCornerStackRunnable: Runnable? = null
    private var overlayLayoutRunnable: Runnable? = null
    private var pendingFocusModeDuration: Long? = null
    private var lastAppliedStatusBarVisible: Boolean? = null
    private var cachedDateLocale: Locale? = null
    private var cachedDefaultDateFormat: SimpleDateFormat? = null
    private var cachedRingDateFormat: SimpleDateFormat? = null
    private val reusableDate = Date()

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val safeBinding get() = _binding

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = Prefs(requireContext())
        viewModel = activity?.run {
            ViewModelProvider(this)[MainViewModel::class.java]
        } ?: throw Exception("Invalid Activity")

        deviceManager = context?.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        defaultHomeAppsPaddingTop = binding.homeAppsLayout.paddingTop
        defaultHomeAppsPaddingBottom = binding.homeAppsLayout.paddingBottom

        binding.mainLayout.layoutTransition = null
        binding.homeAppsLayout.applySystemBarInsets(applyTop = false, applyBottom = true, applySides = true)
        initObservers()
        setupHomeOnboardingSpotlight()
        setHomeAlignment(prefs.homeAlignment)
        initSwipeTouchListener()
        initClickListeners()
        applyReadableHomeTextColors()
        bringOverlayViewsToFront()
        updateRemindersBellCount()
        updateTodoIconCount()
    }

    override fun onResume() {
        super.onResume()
        applyReadableHomeTextColors()
        lastAppliedStatusBarVisible = null
        syncFocusModeState()
        completePendingFocusModeIfReady()
        updateRemindersBellCount()
        updateTodoIconCount()
        populateHomeScreen(false)
        registerSystemTimeReceiver()
        val awaitingCity = applyLocationDeniedFallbacksIfNeeded()
        if (!awaitingCity) {
            viewModel.loadWeather()
            viewModel.loadPrayerState()
        }
        populateWeather(viewModel.weatherData.value)
        populatePrayer(viewModel.prayerData.value)
        viewModel.isSukunDefault()
    }

    private fun applyLocationDeniedFallbacksIfNeeded(): Boolean {
        if (!prefs.privacyAndSetupComplete) return false
        val context = requireContext()
        if (context.promptForManualCityIfNeeded(prefs, viewModel, viewLifecycleOwner.lifecycleScope)) {
            return true
        }
        if (!context.applyDeviceLocationDeniedFallbacks(prefs)) return false
        viewModel.loadWeather(forceRefresh = true)
        viewModel.loadPrayerState(forceRefresh = true)
        return false
    }

    override fun onPause() {
        stopFocusModeTicker()
        stopPrayerTicker()
        stopDateTimeTicker()
        unregisterSystemTimeReceiver()
        mindfulMorningUnmaskJob?.cancel()
        super.onPause()
    }

    override fun onClick(view: View) {
        when (view.id) {
            R.id.lock -> {}
            R.id.recents -> {}
            R.id.clock -> openClockApp()
            R.id.date -> openCalendarApp()
            R.id.ringClock -> openClockApp()
            R.id.ringDate -> openCalendarApp()
            R.id.glassHourClock -> openClockApp()
            R.id.glassHourDate -> openCalendarApp()
            R.id.prayerText -> openGooglePrayerTimesFromHome()
            R.id.weatherText -> openGoogleWeather()
            R.id.remindersBellContainer -> openReminders()
            R.id.todoIconContainer -> openTodoList()
            R.id.focusModeIconRingContainer,
            R.id.focusModeIconGlassContainer,
            R.id.focusModeIconStandardContainer,
            -> startFocusModeFromHome()
            R.id.setDefaultLauncher -> viewModel.resetLauncherLiveData.call()
            R.id.tvScreenTime -> openScreenTimeDigitalWellbeing()

            else -> {
                try { // Launch app
                    val appLocation = view.tag.toString().toInt()
                    homeAppClicked(appLocation)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun openClockApp() {
        if (prefs.clockAppPackage.isBlank())
            openAlarmApp(requireContext())
        else
            launchApp(
                "Clock",
                prefs.clockAppPackage,
                prefs.clockAppClassName,
                prefs.clockAppUser
            )
    }

    private fun openCalendarApp() {
        if (prefs.calendarAppPackage.isBlank())
            openCalendar(requireContext())
        else
            launchApp(
                "Calendar",
                prefs.calendarAppPackage,
                prefs.calendarAppClassName,
                prefs.calendarAppUser
            )
    }

    override fun onLongClick(view: View): Boolean {
        if (syncFocusModeState()) {
            requireContext().showToast(R.string.focus_mode_blocked)
            return true
        }
        when (view.id) {
            R.id.homeApp1 -> onHomeAppLongPressed(view, 1)
            R.id.homeApp2 -> onHomeAppLongPressed(view, 2)
            R.id.homeApp3 -> onHomeAppLongPressed(view, 3)
            R.id.homeApp4 -> onHomeAppLongPressed(view, 4)
            R.id.homeApp5 -> onHomeAppLongPressed(view, 5)
            R.id.homeApp6 -> onHomeAppLongPressed(view, 6)
            R.id.homeApp7 -> onHomeAppLongPressed(view, 7)
            R.id.homeApp8 -> onHomeAppLongPressed(view, 8)
            R.id.clock -> {
                showAppList(Constants.FLAG_SET_CLOCK_APP)
                prefs.clockAppPackage = ""
                prefs.clockAppClassName = ""
                prefs.clockAppUser = ""
            }

            R.id.ringClock,
            R.id.glassHourClock,
            -> {
                showAppList(Constants.FLAG_SET_CLOCK_APP)
                prefs.clockAppPackage = ""
                prefs.clockAppClassName = ""
                prefs.clockAppUser = ""
            }

            R.id.date -> {
                showAppList(Constants.FLAG_SET_CALENDAR_APP)
                prefs.calendarAppPackage = ""
                prefs.calendarAppClassName = ""
                prefs.calendarAppUser = ""
            }

            R.id.ringDate,
            R.id.glassHourDate,
            -> {
                showAppList(Constants.FLAG_SET_CALENDAR_APP)
                prefs.calendarAppPackage = ""
                prefs.calendarAppClassName = ""
                prefs.calendarAppUser = ""
            }

            R.id.prayerText -> promptMarkPrayerDone()

            R.id.tvScreenTime -> {
                showAppList(Constants.FLAG_SET_SCREEN_TIME_APP)
                prefs.screenTimeAppPackage = ""
                prefs.screenTimeAppClassName = ""
                prefs.screenTimeAppUser = ""
            }
        }
        return true
    }

    private fun onHomeAppLongPressed(view: View, location: Int) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val appName = prefs.getAppName(location)
        val flag = Constants.FLAG_SET_HOME_APP_1 + location - 1
        if (appName.isBlank()) {
            showAppList(flag, rename = false, includeHiddenApps = true)
            return
        }
        val options = arrayOf("Change app", "Remove from Home")
        AlertDialog.Builder(requireContext())
            .setTitle(appName)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAppList(flag, rename = true, includeHiddenApps = true)
                    1 -> {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        prefs.removeHomeApp(location)
                        populateHomeScreen(false)
                        requireContext().showToast("Removed $appName from Home")
                    }
                }
            }
            .show()
    }

    private fun initObservers() {
        if (prefs.firstSettingsOpen && !prefs.onboardingComplete && !viewModel.isOnboardingActive()) {
            binding.firstRunTips.visibility = View.VISIBLE
            binding.setDefaultLauncher.visibility = View.GONE
        } else binding.firstRunTips.visibility = View.GONE

        viewModel.refreshHome.observe(viewLifecycleOwner) {
            populateHomeScreen(it)
        }
        viewModel.focusDriftNudge.observe(viewLifecycleOwner) { nudge ->
            if (nudge == null || !isAdded || prefs.isFocusModeActive()) return@observe
            view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            SettingsDialogsHelper.showFocusDriftNudgeDialog(
                context = requireContext(),
                nudge = nudge,
                cooldownManager = viewModel.cooldownManager,
                onStartFocus = { durationMs ->
                    if (!PremiumAccess.hasPremiumAccess(prefs)) {
                        (requireActivity() as? MainActivity)?.showUpgradeDialog()
                    } else {
                        activateFocusMode(durationMs)
                    }
                },
            )
        }
        viewModel.isSukunDefault.observe(viewLifecycleOwner, Observer {
            if (it == true) {
                // Reset so the button reappears if the app later loses default status
                prefs.hideSetDefaultLauncher = false
            } else {
                prefs.homeBottomAlignment = false
                setHomeAlignment()
            }
            if (binding.firstRunTips.isVisible) return@Observer
            binding.setDefaultLauncher.isVisible = it.not() && prefs.hideSetDefaultLauncher.not()
        })
        viewModel.homeAppAlignment.observe(viewLifecycleOwner) {
            setHomeAlignment(it)
        }
        viewModel.toggleDateTime.observe(viewLifecycleOwner) {
            populateDateTime()
            updateWeatherLayout()
        }
        viewModel.screenTimeValue.observe(viewLifecycleOwner) {
            val hasUsageAccess = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && requireContext().appUsagePermissionGranted()
            if (it != null && prefs.showScreenTimeOnHome && hasUsageAccess) {
                binding.tvScreenTime?.text = it
                binding.tvScreenTime?.visibility = View.VISIBLE
                positionTopCornerStack()
            } else {
                binding.tvScreenTime?.visibility = View.GONE
                positionTopCornerStack()
            }
        }
        viewModel.weatherData.observe(viewLifecycleOwner) {
            populateWeather(it)
        }
        viewModel.prayerData.observe(viewLifecycleOwner) {
            populatePrayer(it)
        }
        viewModel.showRecentApps.observe(viewLifecycleOwner) {
            MyAccessibilityService.showRecents(requireContext())
            binding.recents.performClick()
        }
        syncFocusModeState()
    }

    private fun initSwipeTouchListener() {
        val context = requireContext()
        val swipeListener = getSwipeGestureListener(context)
        binding.mainLayout.setOnTouchListener(swipeListener)
        // homeAppsLayout is match_parent and sits above the wallpaper; empty-area long-presses land here.
        binding.homeAppsLayout.setOnTouchListener(swipeListener)
        binding.clock.setOnTouchListener(getViewSwipeTouchListener(context, binding.clock))
        binding.date.setOnTouchListener(getViewSwipeTouchListener(context, binding.date))
        binding.ringClock.setOnTouchListener(getViewSwipeTouchListener(context, binding.ringClock))
        binding.ringDate.setOnTouchListener(getViewSwipeTouchListener(context, binding.ringDate))
        binding.glassHourClock.setOnTouchListener(getViewSwipeTouchListener(context, binding.glassHourClock))
        binding.glassHourDate.setOnTouchListener(getViewSwipeTouchListener(context, binding.glassHourDate))
        binding.weatherText?.let { weatherText ->
            weatherText.setOnTouchListener(getViewSwipeTouchListener(context, weatherText))
        }
        binding.prayerText?.let { prayerText ->
            prayerText.setOnTouchListener(getViewSwipeTouchListener(context, prayerText))
        }
        binding.remindersBellContainer.setOnTouchListener(
            getViewSwipeTouchListener(context, binding.remindersBellContainer)
        )
        binding.todoIconContainer.setOnTouchListener(getViewSwipeTouchListener(context, binding.todoIconContainer))
        binding.focusModeIconRingContainer.setOnTouchListener(
            getViewSwipeTouchListener(context, binding.focusModeIconRingContainer)
        )
        binding.focusModeIconGlassContainer.setOnTouchListener(
            getViewSwipeTouchListener(context, binding.focusModeIconGlassContainer)
        )
        binding.focusModeIconStandardContainer.setOnTouchListener(
            getViewSwipeTouchListener(context, binding.focusModeIconStandardContainer)
        )
        binding.homeApp1.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp1))
        binding.homeApp2.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp2))
        binding.homeApp3.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp3))
        binding.homeApp4.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp4))
        binding.homeApp5.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp5))
        binding.homeApp6.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp6))
        binding.homeApp7.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp7))
        binding.homeApp8.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp8))
    }

    private fun initClickListeners() {
        binding.homeAppAdd.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val nextSlot = firstEmptyHomeSlot() ?: return@setOnClickListener
            showAppList(
                Constants.FLAG_SET_HOME_APP_1 + nextSlot - 1,
                rename = false,
                includeHiddenApps = true,
            )
        }
        binding.lock.setOnClickListener(this)
        binding.recents.setOnClickListener(this)
        binding.clock.setOnClickListener(this)
        binding.date.setOnClickListener(this)
        binding.ringClock.setOnClickListener(this)
        binding.ringDate.setOnClickListener(this)
        binding.glassHourClock.setOnClickListener(this)
        binding.glassHourDate.setOnClickListener(this)
        binding.stackedClockNumerals?.setOnClickListener { openClockApp() }
        binding.stackedClockDateGroup?.setOnClickListener { openCalendarApp() }
        binding.analogClockView?.setOnClickListener { openClockApp() }
        binding.analogClockDateGroup?.setOnClickListener { openCalendarApp() }
        binding.dailyInspirationContainer?.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showDailyInspirationDialog()
        }
        initPrayerCheckerListeners()
        binding.clock.setOnLongClickListener(this)
        binding.date.setOnLongClickListener(this)
        binding.ringClock.setOnLongClickListener(this)
        binding.ringDate.setOnLongClickListener(this)
        binding.glassHourClock.setOnLongClickListener(this)
        binding.glassHourDate.setOnLongClickListener(this)
        binding.setDefaultLauncher.setOnClickListener { viewModel.resetLauncherLiveData.call() }
        binding.setDefaultLauncher.setOnLongClickListener {
            openHomeSettings()
            true
        }
        binding.weatherText?.setOnClickListener { openGoogleWeather() }
        binding.prayerText?.setOnClickListener(this)
        binding.prayerText?.setOnLongClickListener(this)
        binding.remindersBellContainer.setOnClickListener(this)
        binding.todoIconContainer.setOnClickListener(this)
        binding.focusModeIconRingContainer.setOnClickListener(this)
        binding.focusModeIconGlassContainer.setOnClickListener(this)
        binding.focusModeIconStandardContainer.setOnClickListener(this)
        binding.focusModeStatus.fontFeatureSettings = "tnum"
        binding.focusModeStatus.setOnClickListener { v ->
            if (!prefs.isFocusModeActive()) return@setOnClickListener
            promptEndFocusModeEarly(v)
        }
        binding.tvScreenTime?.setOnClickListener(this)
        binding.tvScreenTime?.setOnLongClickListener(this)
    }

    private fun applyReadableHomeTextColors() {
        val context = requireContext()
        val isLight = !context.isDarkThemeOn()
        val primaryTextColor = context.getColorFromAttr(R.attr.primaryColor)
        val hintTextColor = context.getColorFromAttr(R.attr.primaryColorTrans80)
        val shadowColor = context.getColorFromAttr(R.attr.primaryTextShadowColor)
        val shadowRadius = if (isLight) 3f else 7f
        readableTextViews().forEach { textView ->
            textView.setTextColor(primaryTextColor)
            textView.setHintTextColor(hintTextColor)
            if (shadowColor == Color.TRANSPARENT) {
                textView.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            } else {
                textView.setShadowLayer(shadowRadius, 0f, 2f, shadowColor)
            }
        }
        binding.remindersBell.imageTintList = ColorStateList.valueOf(primaryTextColor)
        binding.todoIcon.imageTintList = ColorStateList.valueOf(primaryTextColor)
        updateFocusModeIconAppearance()
        binding.readabilityScrim.alpha = if (isLight) 1f else 0.55f
        binding.dayProgressRingView.invalidate()
        binding.glassHourClock.invalidate()
    }

    private fun readableTextViews(): List<TextView> = listOfNotNull(
        binding.clock,
        binding.date,
        binding.ringClock,
        binding.ringDate,
        binding.glassHourDate,
        binding.weatherText,
        binding.prayerText,
        binding.focusModeStatus,
        binding.tvScreenTime,
        binding.homeApp1,
        binding.homeApp2,
        binding.homeApp3,
        binding.homeApp4,
        binding.homeApp5,
        binding.homeApp6,
        binding.homeApp7,
        binding.homeApp8,
        binding.firstRunTips,
        binding.setDefaultLauncher,
    )

    private fun setHomeAlignment(horizontalGravity: Int = prefs.homeAlignment) {
        val verticalGravity = if (prefs.homeBottomAlignment) Gravity.BOTTOM else Gravity.TOP
        binding.homeAppsLayout.gravity = frameHorizontalGravity(horizontalGravity) or verticalGravity
        applyDateTimeLayoutAlignment(horizontalGravity)
        val textGravity = textHorizontalGravity(horizontalGravity)
        binding.weatherText.gravity = textGravity
        binding.prayerText.gravity = textGravity
        binding.focusModeStatus.gravity = textGravity
        binding.homeApp1.gravity = textGravity
        binding.homeApp2.gravity = textGravity
        binding.homeApp3.gravity = textGravity
        binding.homeApp4.gravity = textGravity
        binding.homeApp5.gravity = textGravity
        binding.homeApp6.gravity = textGravity
        binding.homeApp7.gravity = textGravity
        binding.homeApp8.gravity = textGravity
        positionTopCornerStack()
        positionOverlayText(horizontalGravity)
        adjustHomeAppsLayoutForTextScale()
    }

    private fun applyDateTimeLayoutAlignment(horizontalGravity: Int) {
        val frameGravity = frameHorizontalGravity(horizontalGravity)
        binding.dateTimeLayout.gravity = frameGravity
        val params = binding.dateTimeLayout.layoutParams as? FrameLayout.LayoutParams ?: return
        val targetGravity = Gravity.TOP or frameGravity
        val targetTopMargin = dateTimeLayoutTopMargin()
        if (params.gravity != targetGravity || params.topMargin != targetTopMargin) {
            params.gravity = targetGravity
            params.topMargin = targetTopMargin
            binding.dateTimeLayout.layoutParams = params
        }
    }

    private fun dateTimeLayoutTopMargin(): Int = 56.dpToPx()

    private fun populateDateTime() {
        binding.dateTimeLayout.isVisible = prefs.dateTimeVisibility != Constants.DateTime.OFF
        val effectiveStyle = PremiumAccess.effectiveClockStyle(prefs)
        val showTime = prefs.dateTimeVisibility == Constants.DateTime.ON
        val showRingClock = showTime && effectiveStyle == Constants.ClockStyle.DAY_RING
        val showGlassHour = showTime && effectiveStyle == Constants.ClockStyle.GLASS_HOUR
        val showStackedClock = showTime && effectiveStyle == Constants.ClockStyle.STACKED
        val showAnalogClock = showTime && effectiveStyle == Constants.ClockStyle.ANALOG
        val showStandardClock = !showRingClock && !showGlassHour && !showStackedClock && !showAnalogClock

        binding.dateTimeStandardLayout.isVisible = binding.dateTimeLayout.isVisible && showStandardClock
        binding.ringClockLayout.isVisible = binding.dateTimeLayout.isVisible && showRingClock
        binding.glassHourClockLayout.isVisible = binding.dateTimeLayout.isVisible && showGlassHour
        binding.stackedClockLayout?.isVisible = binding.dateTimeLayout.isVisible && showStackedClock
        binding.analogClockLayout?.isVisible = binding.dateTimeLayout.isVisible && showAnalogClock
        binding.clock.isVisible = Constants.DateTime.isTimeVisible(prefs.dateTimeVisibility) && showStandardClock
        binding.date?.isVisible = Constants.DateTime.isDateVisible(prefs.dateTimeVisibility) && showStandardClock
        binding.ringClock.isVisible = showRingClock
        binding.ringDate.isVisible = showRingClock
        binding.glassHourClock.isVisible = showGlassHour
        binding.glassHourDate.isVisible = showGlassHour
        if (binding.clock.isVisible) applyClockTimeFormat(binding.clock)
        if (binding.ringClock.isVisible) applyClockTimeFormat(binding.ringClock)
        if (showAnalogClock) {
            binding.analogClockDigital?.let { applyClockTimeFormat(it) }
            binding.analogClockView?.updateNow()
        }
        if (showStackedClock) {
            binding.stackedClockHour?.let { hourClock ->
                hourClock.timeZone = java.util.TimeZone.getDefault().id
                val pattern = if (prefs.timeFormat24h) "HH" else "h"
                hourClock.format12Hour = pattern
                hourClock.format24Hour = pattern
            }
        }
        updateDateTimeDisplay()
        applyDateTimeLayoutAlignment(prefs.homeAlignment)
        updateFocusModeIconPlacement(showRingClock, showGlassHour)
        if (binding.dateTimeLayout.isVisible) startDateTimeTicker()
        else stopDateTimeTicker()
        positionOverlayText()
        scheduleTopCornerStackLayout()
        binding.dateTimeLayout.doOnLayout {
            if (safeBinding == null) return@doOnLayout
            positionOverlayText()
            scheduleTopCornerStackLayout()
            positionFocusModeStandardIcon()
        }
    }

    private fun ensureDateFormats(): Pair<SimpleDateFormat, SimpleDateFormat> {
        val locale = Locale.getDefault()
        val defaultFmt = cachedDefaultDateFormat
        val ringFmt = cachedRingDateFormat
        if (cachedDateLocale == locale && defaultFmt != null && ringFmt != null) {
            return defaultFmt to ringFmt
        }
        val newDefault = SimpleDateFormat("EEE, d MMM", locale)
        val newRing = SimpleDateFormat("EEEE, d MMMM", locale)
        cachedDateLocale = locale
        cachedDefaultDateFormat = newDefault
        cachedRingDateFormat = newRing
        return newDefault to newRing
    }

    private fun updateDateTimeDisplay() {
        if (!binding.dateTimeLayout.isVisible) return
        val (defaultDateFormat, ringDateFormat) = ensureDateFormats()
        reusableDate.time = System.currentTimeMillis()
        var defaultDateText = defaultDateFormat.format(reusableDate)
        var ringDateText = ringDateFormat.format(reusableDate)

        if (!prefs.showStatusBar) {
            currentBatteryLevel()?.let { battery ->
                defaultDateText = getString(R.string.day_battery, defaultDateText, battery)
                ringDateText = getString(R.string.day_battery, ringDateText, battery)
            }
        }

        binding.date?.text = defaultDateText.replace(".,", ",")
        binding.ringDate.text = ringDateText.replace(".,", ",")
        binding.glassHourDate.text = ringDateText.replace(".,", ",")
        val locale = Locale.getDefault()
        binding.stackedClockDay?.text = SimpleDateFormat("EEE", locale).format(reusableDate).uppercase(locale)
        binding.stackedClockDate?.text = SimpleDateFormat("d MMM", locale).format(reusableDate)
        binding.analogClockDay?.text = SimpleDateFormat("EEEE", locale).format(reusableDate).uppercase(locale)
        binding.analogClockDate?.text = SimpleDateFormat("d MMM", locale).format(reusableDate)
        populateDailyInspiration()
        updateDayProgressClock()
    }

    private fun initPrayerCheckerListeners() {
        binding.prayerCheckerStrip?.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            promptMarkPrayerDone()
        }
    }

    private fun populatePrayerCheckerStrip() {
        val strip = safeBinding?.prayerCheckerStrip ?: return
        if (!prefs.showPrayerOnHome || !prefs.showPrayerCheckerOnHome) {
            strip.isVisible = false
            return
        }
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val logged = prefs.getPrayerLogs()
            .filter { it.dateKey == todayKey }
            .map { it.prayerKey }
            .toSet()

        val nowMillis = System.currentTimeMillis()
        val prayerStarts = sukun.minimalist.app.launcher.com.helper.getTodayPrayerStartMillis(prefs, Date(nowMillis))

        val dots = listOf(
            "fajr" to binding.prayerDotFajr,
            "dhuhr" to binding.prayerDotDhuhr,
            "asr" to binding.prayerDotAsr,
            "maghrib" to binding.prayerDotMaghrib,
            "isha" to binding.prayerDotIsha,
        )
        dots.forEach { (key, dot) ->
            if (dot == null) return@forEach
            val done = key in logged
            val isDue = (prayerStarts[key] ?: Long.MAX_VALUE) <= nowMillis
            when {
                done -> {
                    dot.setBackgroundResource(R.drawable.bg_whisper_dot_filled)
                    dot.alpha = 0.92f
                }
                isDue -> {
                    dot.setBackgroundResource(R.drawable.bg_whisper_dot_ring)
                    dot.alpha = 0.85f
                }
                else -> {
                    dot.setBackgroundResource(R.drawable.bg_whisper_dot_filled)
                    dot.alpha = 0.24f
                }
            }
        }
        strip.isVisible = true
        strip.bringToFront()
    }

    private fun populateDailyInspiration() {
        val container = safeBinding?.dailyInspirationContainer ?: return
        val mode = prefs.dailyInspirationMode
        if (mode == sukun.minimalist.app.launcher.com.data.DailyInspirationProvider.MODE_OFF ||
            binding.setDefaultLauncher.isVisible
        ) {
            container.isVisible = false
            return
        }
        val ctx = context ?: return
        val entry = sukun.minimalist.app.launcher.com.data.DailyInspirationProvider.getTodayEntry(
            context = ctx,
            mode = mode,
            shuffleOffset = prefs.dailyInspirationShuffleOffset,
        )
        if (entry == null) {
            container.isVisible = false
            return
        }
        binding.tvDailyInspirationText?.text = "“${entry.text}”"
        binding.tvDailyInspirationRef?.text = entry.reference
        container.isVisible = true
    }

    private fun showDailyInspirationDialog() {
        val ctx = context ?: return
        val mode = prefs.dailyInspirationMode
        val entry = sukun.minimalist.app.launcher.com.data.DailyInspirationProvider.getTodayEntry(
            context = ctx,
            mode = mode,
            shuffleOffset = prefs.dailyInspirationShuffleOffset,
        ) ?: return
        val d = resources.displayMetrics.density
        val primaryColor = ctx.getColorFromAttr(R.attr.primaryColor)
        val inverseColor = ctx.getColorFromAttr(R.attr.primaryInverseColor)
        val mutedColor = ctx.getColorFromAttr(R.attr.primaryColorTrans50)

        val outer = FrameLayout(ctx).apply {
            val p = (20 * d).toInt()
            setPadding(p, p, p, p)
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.rounded_rect_dialog)
            elevation = 12 * d
            val p = (22 * d).toInt()
            setPadding(p, p, p, p)
        }
        outer.addView(card)

        // Header row: title + Saved count link
        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(ctx).apply {
            text = if (entry.isQuran) "Daily Qur'an Verse" else "Daily Reflection"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(primaryColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val savedListCount = prefs.getSavedInspirations().size
        val savedBtn = TextView(ctx).apply {
            text = if (savedListCount > 0) "Saved ($savedListCount)" else "Saved"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(primaryColor)
            setBackgroundResource(R.drawable.bg_chip_unselected)
            setPadding((10 * d).toInt(), (5 * d).toInt(), (10 * d).toInt(), (5 * d).toInt())
        }
        headerRow.addView(titleTv)
        headerRow.addView(savedBtn)
        card.addView(headerRow)

        val quoteTv = TextView(ctx).apply {
            text = "“${entry.text}”"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(primaryColor)
            setLineSpacing(4f * d, 1f)
            setPadding(0, (16 * d).toInt(), 0, (10 * d).toInt())
        }
        val refTv = TextView(ctx).apply {
            text = "— ${entry.reference}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(mutedColor)
            setPadding(0, 0, 0, (18 * d).toInt())
        }
        card.addView(quoteTv)
        card.addView(refTv)

        val actionsRow1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        var isSaved = prefs.isInspirationSaved(entry.text)
        val btnBookmark = TextView(ctx).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (6 * d).toInt()
            }
        }
        fun renderBookmarkBtn() {
            btnBookmark.text = if (isSaved) "♥ Saved" else "♡ Save"
            btnBookmark.setBackgroundResource(
                if (isSaved) R.drawable.bg_chip_selected else R.drawable.bg_dialog_secondary_button
            )
            btnBookmark.setTextColor(if (isSaved) inverseColor else primaryColor)
        }
        renderBookmarkBtn()

        val btnCopy = TextView(ctx).apply {
            text = "Copy"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(primaryColor)
            setBackgroundResource(R.drawable.bg_dialog_secondary_button)
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (6 * d).toInt()
            }
        }
        actionsRow1.addView(btnBookmark)
        actionsRow1.addView(btnCopy)
        card.addView(actionsRow1)

        val btnNext = TextView(ctx).apply {
            text = "Show another"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(inverseColor)
            setBackgroundResource(R.drawable.bg_dialog_primary_button)
            setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = (10 * d).toInt() }
        }
        card.addView(btnNext)

        val dialog = AlertDialog.Builder(ctx).setView(outer).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        btnBookmark.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            isSaved = prefs.toggleSavedInspiration(entry.text, entry.reference, entry.isQuran)
            renderBookmarkBtn()
            val count = prefs.getSavedInspirations().size
            savedBtn.text = if (count > 0) "Saved ($count)" else "Saved"
            ctx.showToast(if (isSaved) "Saved to favorites" else "Removed from favorites")
        }
        btnCopy.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Sukun", "“${entry.text}” — ${entry.reference}"))
            ctx.showToast("Copied")
        }
        btnNext.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            dialog.dismiss()
            prefs.dailyInspirationShuffleOffset = prefs.dailyInspirationShuffleOffset + 1
            populateDailyInspiration()
        }
        savedBtn.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            dialog.dismiss()
            showSavedInspirationsDialog()
        }
        dialog.show()
    }

    private fun showSavedInspirationsDialog() {
        val ctx = context ?: return
        val d = resources.displayMetrics.density
        val primaryColor = ctx.getColorFromAttr(R.attr.primaryColor)
        val inverseColor = ctx.getColorFromAttr(R.attr.primaryInverseColor)
        val mutedColor = ctx.getColorFromAttr(R.attr.primaryColorTrans50)

        val outer = FrameLayout(ctx).apply {
            val p = (20 * d).toInt()
            setPadding(p, p, p, p)
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.rounded_rect_dialog)
            elevation = 12 * d
            val p = (20 * d).toInt()
            setPadding(p, p, p, p)
        }
        outer.addView(card)

        val titleTv = TextView(ctx).apply {
            text = "Saved Verses & Quotes"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(primaryColor)
            setPadding(0, 0, 0, (12 * d).toInt())
        }
        card.addView(titleTv)

        val scroll = android.widget.ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (340 * d).toInt(),
            )
            isVerticalScrollBarEnabled = false
        }
        val listLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(listLayout)
        card.addView(scroll)

        fun renderSaved() {
            listLayout.removeAllViews()
            val items = prefs.getSavedInspirations()
            if (items.isEmpty()) {
                listLayout.addView(TextView(ctx).apply {
                    text = "No saved verses or quotes yet. Tap ♡ Save on any daily reflection to keep it here."
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(mutedColor)
                    gravity = Gravity.CENTER
                    setPadding((8 * d).toInt(), (48 * d).toInt(), (8 * d).toInt(), (48 * d).toInt())
                })
                return
            }
            items.forEachIndexed { idx, item ->
                val bgRes = when {
                    items.size == 1 -> R.drawable.bg_m3_group_single
                    idx == 0 -> R.drawable.bg_m3_group_top
                    idx == items.lastIndex -> R.drawable.bg_m3_group_bottom
                    else -> R.drawable.bg_m3_group_middle
                }
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(bgRes)
                    setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { if (idx > 0) topMargin = (3 * d).toInt() }
                }
                row.addView(TextView(ctx).apply {
                    text = "“${item.text}”"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(primaryColor)
                    setLineSpacing(3f * d, 1f)
                })
                val bottomLine = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (6 * d).toInt(), 0, 0)
                }
                bottomLine.addView(TextView(ctx).apply {
                    text = "— ${item.reference}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(mutedColor)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                val removeTv = TextView(ctx).apply {
                    text = "Remove"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(mutedColor)
                    setPadding((8 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                    setOnClickListener { v ->
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        prefs.toggleSavedInspiration(item.text, item.reference, item.isQuran)
                        renderSaved()
                    }
                }
                bottomLine.addView(removeTv)
                row.addView(bottomLine)
                row.setOnClickListener {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Sukun", "“${item.text}” — ${item.reference}"))
                    ctx.showToast("Copied")
                }
                listLayout.addView(row)
            }
        }
        renderSaved()

        val doneBtn = TextView(ctx).apply {
            text = "Done"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(inverseColor)
            setBackgroundResource(R.drawable.bg_dialog_primary_button)
            setPadding((16 * d).toInt(), (11 * d).toInt(), (16 * d).toInt(), (11 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = (14 * d).toInt() }
        }
        card.addView(doneBtn)

        val dialog = AlertDialog.Builder(ctx).setView(outer).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        doneBtn.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun updateDayProgressClock() {
        val calendar = Calendar.getInstance()
        val nowMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        val startMinutes = prefs.dayStartHour * 60
        val endMinutes = prefs.dayEndHour * 60
        val elapsedFraction = when {
            nowMinutes <= startMinutes -> 0f
            nowMinutes >= endMinutes -> 1f
            else -> (nowMinutes - startMinutes).toFloat() / (endMinutes - startMinutes).toFloat()
        }
        binding.dayProgressRingView.setElapsedFraction(elapsedFraction)
        if (binding.glassHourClockLayout.isVisible) {
            binding.glassHourClock.setTime(
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                prefs.timeFormat24h,
            )
            binding.glassHourClock.setElapsedFraction(elapsedFraction)
        }
        binding.stackedDayProgress?.progress = (elapsedFraction * 100f).toInt().coerceIn(0, 100)
        binding.analogClockView?.updateNow()
    }

    private fun populateWeather(weather: WeatherData?) {
        if (!prefs.showWeatherOnHome) {
            binding.weatherText?.visibility = View.GONE
            positionOverlayText()
            return
        }
        binding.weatherText?.text = when {
            prefs.weatherSourceMode == Constants.WeatherSource.GOOGLE ->
                getString(R.string.google_weather_card)
            weather != null -> weather.displayText
            else -> getString(R.string.weather_unavailable)
        }
        binding.weatherText?.visibility = View.VISIBLE
        bringOverlayViewsToFront()
        positionOverlayText()
    }

    private fun openGoogleWeather() {
        when (prefs.weatherSourceMode) {
            Constants.WeatherSource.GOOGLE -> requireContext().openGoogleWeather(
                locationLabel = prefs.weatherLocationLabel,
                locationQuery = prefs.weatherLocationQuery,
            )
            else -> viewModel.loadWeather(true)
        }
    }

    private fun populatePrayer(prayerState: PrayerState?) {
        currentPrayerState = prayerState
        if (!prefs.showPrayerOnHome) {
            binding.prayerText?.visibility = View.GONE
            stopPrayerTicker()
            positionOverlayText()
            return
        }
        if (prefs.prayerSourceMode == Constants.PrayerSource.GOOGLE) {
            currentPrayerState = null
            binding.prayerText?.text = getString(R.string.google_prayer_card)
            binding.prayerText?.visibility = View.VISIBLE
            stopPrayerTicker()
            bringOverlayViewsToFront()
            positionOverlayText()
            return
        }
        if (prayerState == null) {
            binding.prayerText?.visibility = View.GONE
            stopPrayerTicker()
            positionOverlayText()
            return
        }
        binding.prayerText?.text = prayerState.toOverlayText(requireContext())
        binding.prayerText?.visibility = View.VISIBLE
        bringOverlayViewsToFront()
        positionOverlayText()
        startPrayerTicker()
    }

    private fun openGooglePrayerTimesFromHome() {
        if (prefs.prayerSourceMode != Constants.PrayerSource.GOOGLE) return
        requireContext().openGooglePrayerTimes(
            locationLabel = prefs.prayerLocationLabel,
            locationQuery = prefs.prayerLocationQuery,
        )
    }

    private fun promptMarkPrayerDone() {
        val ctx = context ?: return
        val prayerKeys = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
        val todayKey = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val loggedToday = prefs.getPrayerLogs()
            .filter { it.dateKey == todayKey }
            .map { it.prayerKey }
            .toMutableSet()

        val nowMillis = System.currentTimeMillis()
        val prayerStarts = sukun.minimalist.app.launcher.com.helper.getTodayPrayerStartMillis(prefs, Date(nowMillis))
        val use24h = prefs.timeFormat24h

        val dialogView = LayoutInflater.from(ctx).inflate(R.layout.dialog_today_prayers, null)
        val dialog = AlertDialog.Builder(ctx).setView(dialogView).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val tvDate = dialogView.findViewById<TextView>(R.id.tvTodayPrayersDate)
        val tvCount = dialogView.findViewById<TextView>(R.id.tvTodayPrayersCount)
        val pbProgress = dialogView.findViewById<android.widget.ProgressBar>(R.id.pbTodayPrayers)
        val listContainer = dialogView.findViewById<LinearLayout>(R.id.todayPrayersListContainer)
        val tvNote = dialogView.findViewById<TextView>(R.id.tvTodayPrayersNote)
        val btnAnalytics = dialogView.findViewById<View>(R.id.btnTodayPrayersAnalytics)
        val btnDone = dialogView.findViewById<View>(R.id.btnTodayPrayersDone)

        tvDate.text = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date())
        val primaryColor = ctx.getColorFromAttr(R.attr.primaryColor)
        val inverseColor = ctx.getColorFromAttr(R.attr.primaryInverseColor)
        val mutedColor = ctx.getColorFromAttr(R.attr.primaryColorTrans50)
        val d = resources.displayMetrics.density

        fun renderList() {
            val doneCount = prayerKeys.count { it in loggedToday }
            tvCount.text = "$doneCount / 5"
            tvCount.setBackgroundResource(
                if (doneCount == 5) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected
            )
            tvCount.setTextColor(if (doneCount == 5) inverseColor else primaryColor)
            pbProgress.progress = doneCount
            tvNote.text = when (doneCount) {
                5 -> "All 5 prayers offered today"
                0 -> "Tap any prayer to mark it offered"
                else -> "${5 - doneCount} remaining today · tap to check in"
            }

            listContainer.removeAllViews()
            prayerKeys.forEachIndexed { idx, key ->
                val isDone = key in loggedToday
                val startMillis = prayerStarts[key] ?: 0L
                val isDue = startMillis <= nowMillis
                val timeLabel = if (startMillis > 0L) {
                    sukun.minimalist.app.launcher.com.helper.formatPrayerClockTime(startMillis, use24h)
                } else ""
                val bgRes = when (idx) {
                    0 -> R.drawable.bg_m3_group_top
                    prayerKeys.lastIndex -> R.drawable.bg_m3_group_bottom
                    else -> R.drawable.bg_m3_group_middle
                }

                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(bgRes)
                    setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
                    isClickable = true
                    isFocusable = true
                    alpha = if (isDone || isDue) 1f else 0.55f
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        if (idx > 0) topMargin = (3 * d).toInt()
                    }
                }

                val circleSize = (22 * d).toInt()
                val checkBadge = TextView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(circleSize, circleSize).apply {
                        marginEnd = (12 * d).toInt()
                    }
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    when {
                        isDone -> {
                            text = "✓"
                            setTextColor(inverseColor)
                            setBackgroundResource(R.drawable.bg_whisper_dot_filled)
                            alpha = 0.95f
                        }
                        isDue -> {
                            text = ""
                            setBackgroundResource(R.drawable.bg_whisper_dot_ring)
                            alpha = 0.85f
                        }
                        else -> {
                            text = ""
                            setBackgroundResource(R.drawable.bg_whisper_dot_ring)
                            alpha = 0.35f
                        }
                    }
                }

                val prayerDisplayName = sukun.minimalist.app.launcher.com.helper.getPrayerName(ctx, key)
                val nameTv = TextView(ctx).apply {
                    text = prayerDisplayName
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(primaryColor)
                    alpha = if (isDone || isDue) 0.95f else 0.72f
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val statusTv = TextView(ctx).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    when {
                        isDone -> {
                            text = if (timeLabel.isNotBlank()) "Offered · $timeLabel" else "Offered"
                            setTextColor(primaryColor)
                            alpha = 0.85f
                        }
                        isDue -> {
                            text = if (timeLabel.isNotBlank()) "Not marked · $timeLabel" else "Not marked"
                            setTextColor(mutedColor)
                            alpha = 0.9f
                        }
                        else -> {
                            text = if (timeLabel.isNotBlank()) timeLabel else "Upcoming"
                            setTextColor(mutedColor)
                            alpha = 0.75f
                        }
                    }
                }

                row.addView(checkBadge)
                row.addView(nameTv)
                row.addView(statusTv)

                row.setOnClickListener { v ->
                    if (!isDone && !isDue) {
                        val msg = if (timeLabel.isNotBlank()) {
                            "$prayerDisplayName time hasn't started yet ($timeLabel)"
                        } else {
                            "$prayerDisplayName time hasn't started yet"
                        }
                        ctx.showToast(msg)
                        return@setOnClickListener
                    }
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (isDone) {
                        loggedToday.remove(key)
                        prefs.unmarkPrayer(key)
                        sukun.minimalist.app.launcher.com.helper.sync.AnalyticsRollupManager
                            .onPrayerUnmarked(ctx, key)
                    } else {
                        loggedToday.add(key)
                        prefs.logPrayer(key)
                        sukun.minimalist.app.launcher.com.helper.sync.AnalyticsRollupManager
                            .onPrayerMarked(ctx, key)
                    }
                    renderList()
                    populatePrayerCheckerStrip()
                }
                listContainer.addView(row)
            }
        }

        renderList()

        btnAnalytics.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            dialog.dismiss()
            try {
                findNavController().navigate(R.id.action_mainFragment_to_prayerAnalyticsFragment)
            } catch (_: Exception) { }
        }
        btnDone.setOnClickListener {
            dialog.dismiss()
        }
        dialog.setOnDismissListener {
            viewModel.refreshHome(false)
        }
        dialog.show()
    }

    private fun updateTodoIconCount() {
        val show = prefs.showTodoOnHome
        binding.todoIconContainer.isVisible = show
        if (!show) return
        val pending = prefs.todoItemsJson.toTodoList().count { !it.completed }
        binding.todoIconCount.isVisible = pending > 0
        if (pending > 0) binding.todoIconCount.text = pending.toString()
        positionTopCornerStack()
    }

    private fun openTodoList() {
        if (!prefs.showTodoOnHome) return
        safeNavigate(R.id.action_mainFragment_to_todoFragment)
    }

    private fun updateWeatherLayout(horizontalGravity: Int = prefs.homeAlignment) {
        positionOverlayText(horizontalGravity)
    }

    private fun updatePrayerLayout(horizontalGravity: Int = prefs.homeAlignment) {
        positionOverlayText(horizontalGravity)
    }

    private fun syncFocusModeState(): Boolean {
        val isFocusModeActive = prefs.isFocusModeActive()
        val wasVisible = binding.focusModeStatus.isVisible
        if (wasVisible != isFocusModeActive) {
            binding.focusModeStatus.isVisible = isFocusModeActive
        }
        if (isFocusModeActive) {
            val nextText = prefs.getFocusModeStatus(requireContext())
            if (binding.focusModeStatus.text?.toString() != nextText) {
                binding.focusModeStatus.text = nextText
            }
            if (!wasVisible) {
                positionOverlayText()
            }
            startFocusModeTicker()
        } else {
            stopFocusModeTicker()
            if (wasVisible) {
                positionOverlayText()
            }
        }
        updateStatusBarVisibility(isFocusModeActive)
        updateFocusModeIconAppearance(isFocusModeActive)
        return isFocusModeActive
    }

    private fun updateFocusModeIconAppearance(active: Boolean = prefs.isFocusModeActive()) {
        val binding = safeBinding ?: return
        val context = requireContext()
        val color = context.getColorFromAttr(
            if (active) R.attr.primaryColor else R.attr.primaryColorTrans50
        )
        val alpha = if (active) 1f else 0.72f
        val tint = ColorStateList.valueOf(color)
        binding.focusModeIconRing.imageTintList = tint
        binding.focusModeIconGlass.imageTintList = tint
        binding.focusModeIconStandard.imageTintList = tint
        binding.focusModeIconRingContainer.alpha = alpha
        binding.focusModeIconGlassContainer.alpha = alpha
        binding.focusModeIconStandardContainer.alpha = alpha
    }

    private fun updateFocusModeLayout(horizontalGravity: Int = prefs.homeAlignment) {
        positionOverlayText(horizontalGravity)
    }

    private fun bringOverlayViewsToFront() {
        val binding = safeBinding ?: return
        binding.dateTimeLayout.bringToFront()
        binding.weatherText?.bringToFront()
        binding.prayerText?.bringToFront()
        binding.focusModeStatus?.bringToFront()
        binding.focusModeIconStandardContainer.bringToFront()
        binding.topCornerStack.bringToFront()
    }

    private fun positionOverlayText(horizontalGravity: Int = prefs.homeAlignment) {
        val layout = safeBinding?.mainLayout ?: return
        overlayLayoutRunnable?.let { layout.removeCallbacks(it) }
        val runnable = Runnable {
            overlayLayoutRunnable = null
            positionOverlayTextNow(horizontalGravity)
        }
        overlayLayoutRunnable = runnable
        layout.post(runnable)
    }

    private fun positionOverlayTextNow(horizontalGravity: Int = prefs.homeAlignment) {
        val binding = safeBinding ?: return
        try {
            applyTopCornerStackPositionsNow()
            val weatherTopMargin = overlayContentTopMargin(binding)
            val cornerReserve = overlayCornerReserveForAlignment(binding, horizontalGravity)

            updateOverlayLayout(binding.weatherText, horizontalGravity, weatherTopMargin, cornerReserve)

            val weather = binding.weatherText
            if (weather?.isVisible == true) {
                weather.doOnLayout {
                    if (safeBinding == null) return@doOnLayout
                    finishOverlayTextLayout(horizontalGravity)
                }
            } else {
                finishOverlayTextLayout(horizontalGravity)
            }
        } catch (_: Throwable) {
            // View was likely destroyed while this runnable executed; safely ignore
        }
    }

    private fun finishOverlayTextLayout(horizontalGravity: Int = prefs.homeAlignment) {
        val binding = safeBinding ?: return
        try {
            val overlayGap = 4.dpToPx()
            val appsTopGap = 10.dpToPx()
            val weatherTopMargin = overlayContentTopMargin(binding)
            val cornerReserve = overlayCornerReserveForAlignment(binding, horizontalGravity)
            val availableWidth = overlayAvailableWidth(horizontalGravity, cornerReserve)

            val weatherHeight = visibleOverlayHeight(binding.weatherText, availableWidth)
            val prayerTopMargin = if (binding.weatherText?.isVisible == true) {
                weatherTopMargin + weatherHeight + overlayGap
            } else {
                weatherTopMargin
            }
            updateOverlayLayout(binding.prayerText, horizontalGravity, prayerTopMargin, cornerReserve)

            val prayerHeight = visibleOverlayHeight(binding.prayerText, availableWidth)
            val checkerTopMargin = when {
                binding.prayerText.isVisible -> prayerTopMargin + prayerHeight + overlayGap
                binding.weatherText.isVisible -> weatherTopMargin + weatherHeight + overlayGap
                else -> weatherTopMargin
            }
            binding.prayerCheckerStrip?.let { strip ->
                if (strip.isVisible) {
                    val lp = (strip.layoutParams as? FrameLayout.LayoutParams)
                        ?: FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                        )
                    val hGravity = frameHorizontalGravity(horizontalGravity)
                    lp.gravity = Gravity.TOP or hGravity
                    lp.topMargin = checkerTopMargin
                    lp.marginStart = if (hGravity == Gravity.START) 24.dpToPx() else 0
                    lp.marginEnd = if (hGravity == Gravity.END) 24.dpToPx() else 0
                    strip.layoutParams = lp
                }
            }
            val checkerHeight = binding.prayerCheckerStrip?.takeIf { it.isVisible }
                ?.let { visibleOverlayHeight(it) } ?: 0

            val focusTopMargin = when {
                binding.prayerCheckerStrip?.isVisible == true -> checkerTopMargin + checkerHeight + overlayGap
                binding.prayerText.isVisible -> prayerTopMargin + prayerHeight + overlayGap
                binding.weatherText.isVisible -> weatherTopMargin + weatherHeight + overlayGap
                else -> weatherTopMargin
            }
            updateOverlayLayout(binding.focusModeStatus, horizontalGravity, focusTopMargin, cornerReserve)

            val focusHeight = visibleOverlayHeight(binding.focusModeStatus, availableWidth)
            val overlayBottom = when {
                binding.focusModeStatus.isVisible -> focusTopMargin + focusHeight
                binding.prayerCheckerStrip?.isVisible == true -> checkerTopMargin + checkerHeight
                binding.prayerText.isVisible -> prayerTopMargin + prayerHeight
                binding.weatherText.isVisible -> weatherTopMargin + weatherHeight
                else -> getDateTimeBottom() ?: 0
            }
            val topCornerBottom = binding.topCornerStack.takeIf { it.isVisible }
                ?.let { it.top + visibleOverlayHeight(it) } ?: 0
            val topOverlayBottom = if (overlaySharesIconColumn(horizontalGravity)) {
                max(overlayBottom, topCornerBottom)
            } else {
                overlayBottom
            }
            updateHomeAppsTopPadding(topOverlayBottom + appsTopGap)
            bringOverlayViewsToFront()
        } catch (_: Throwable) {
            // View was likely destroyed while this runnable executed; safely ignore
        }
    }

    private fun overlayCornerReserveWidth(binding: FragmentHomeBinding): Int {
        if (!binding.topCornerStack.isVisible) return 0
        val stackWidth = when {
            binding.topCornerStack.width > 0 -> binding.topCornerStack.width
            binding.topCornerStack.measuredWidth > 0 -> binding.topCornerStack.measuredWidth
            else -> 0
        }
        if (stackWidth > 0) return stackWidth + 16.dpToPx()
        return 72.dpToPx()
    }

    private fun overlaySharesIconColumn(horizontalGravity: Int): Boolean {
        return frameHorizontalGravity(horizontalGravity) ==
                frameHorizontalGravity(topCornerHorizontalGravity())
    }

    private fun overlayCornerReserveForAlignment(
        binding: FragmentHomeBinding,
        horizontalGravity: Int,
    ): Int {
        if (!binding.topCornerStack.isVisible) return 0
        if (overlaySharesIconColumn(horizontalGravity)) {
            return overlayCornerReserveWidth(binding)
        }
        return 0
    }

    private fun overlayAvailableWidth(horizontalGravity: Int, cornerReserveWidth: Int): Int {
        val horizontalMargin = 24.dpToPx()
        if (frameHorizontalGravity(horizontalGravity) == Gravity.CENTER_HORIZONTAL) {
            return resources.displayMetrics.widthPixels - horizontalMargin * 2
        }
        val iconsOnStart = frameHorizontalGravity(topCornerHorizontalGravity()) == Gravity.START
        val iconSideInset = horizontalMargin + cornerReserveWidth
        val marginStart = if (iconsOnStart) iconSideInset else horizontalMargin
        val marginEnd = if (iconsOnStart) horizontalMargin else iconSideInset
        return (resources.displayMetrics.widthPixels - marginStart - marginEnd)
            .coerceAtLeast(horizontalMargin * 2)
    }

    private fun overlayContentTopMargin(binding: FragmentHomeBinding): Int {
        val spacing = 12.dpToPx()
        return getDateTimeBottom()?.plus(spacing) ?: 56.dpToPx()
    }

    private fun iconsBelowRing(binding: FragmentHomeBinding): Boolean {
        if (!binding.ringClockLayout.isVisible && !binding.glassHourClockLayout.isVisible) return false
        return overlaySharesIconColumn(prefs.homeAlignment)
    }

    private fun visibleOverlayHeight(view: View?, maxMeasureWidth: Int? = null): Int {
        if (view == null || !view.isVisible) return 0
        if (view.height > 0) return view.height
        if (view.measuredHeight > 0 && view.width > 0) return view.measuredHeight
        val maxWidth = maxMeasureWidth ?: view.resources.displayMetrics.widthPixels
        val widthSpec = View.MeasureSpec.makeMeasureSpec(
            maxWidth,
            View.MeasureSpec.AT_MOST,
        )
        val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        view.measure(widthSpec, heightSpec)
        return view.measuredHeight
    }

    private fun getDateTimeBottom(): Int? {
        val binding = safeBinding ?: return null
        if (!binding.dateTimeLayout.isVisible) return null
        val layoutBottom = binding.dateTimeLayout.top + binding.dateTimeLayout.height
        val visibleClockBottom = when {
            binding.ringClockLayout.isVisible ->
                binding.dateTimeLayout.top + binding.ringClockLayout.top + binding.ringClockLayout.height
            binding.glassHourClockLayout.isVisible ->
                binding.dateTimeLayout.top + binding.glassHourClockLayout.top + binding.glassHourClockLayout.height
            binding.dateTimeStandardLayout.isVisible ->
                binding.dateTimeLayout.top + binding.dateTimeStandardLayout.top + binding.dateTimeStandardLayout.height
            else -> layoutBottom
        }
        return max(layoutBottom, visibleClockBottom)
    }

    private fun frameHorizontalGravity(alignment: Int): Int = when (alignment) {
        Gravity.CENTER, Gravity.CENTER_HORIZONTAL -> Gravity.CENTER_HORIZONTAL
        Gravity.END, Gravity.RIGHT -> Gravity.END
        else -> Gravity.START
    }

    private fun textHorizontalGravity(alignment: Int): Int = when (alignment) {
        Gravity.CENTER, Gravity.CENTER_HORIZONTAL -> Gravity.CENTER_HORIZONTAL
        Gravity.END, Gravity.RIGHT -> Gravity.END
        else -> Gravity.START
    }

    private fun updateOverlayLayout(
        view: TextView?,
        horizontalGravity: Int,
        topMargin: Int,
        cornerReserveWidth: Int = 0,
    ) {
        val overlayView = view ?: return
        val params = overlayView.layoutParams as? FrameLayout.LayoutParams ?: return
        val horizontalMargin = 24.dpToPx()
        val frameGravity = frameHorizontalGravity(horizontalGravity)
        val targetGravity = Gravity.TOP or frameGravity

        val targetWidth: Int
        val targetMarginStart: Int
        val targetMarginEnd: Int
        val targetMaxWidth: Int
        val targetTextAlignment: Int
        val targetViewGravity: Int

        if (frameGravity == Gravity.CENTER_HORIZONTAL) {
            targetWidth = FrameLayout.LayoutParams.MATCH_PARENT
            targetMarginStart = horizontalMargin
            targetMarginEnd = horizontalMargin
            targetMaxWidth = Int.MAX_VALUE
            targetTextAlignment = View.TEXT_ALIGNMENT_CENTER
            targetViewGravity = Gravity.CENTER_HORIZONTAL
        } else {
            val iconSideInset = horizontalMargin + cornerReserveWidth
            val iconsOnStart = frameHorizontalGravity(topCornerHorizontalGravity()) == Gravity.START
            targetWidth = FrameLayout.LayoutParams.WRAP_CONTENT
            targetMarginStart = if (iconsOnStart) iconSideInset else horizontalMargin
            targetMarginEnd = if (iconsOnStart) horizontalMargin else iconSideInset
            val availableWidth = resources.displayMetrics.widthPixels - targetMarginStart - targetMarginEnd
            targetMaxWidth = availableWidth.coerceAtLeast(horizontalMargin * 2)
            targetTextAlignment = when (frameGravity) {
                Gravity.END -> View.TEXT_ALIGNMENT_VIEW_END
                else -> View.TEXT_ALIGNMENT_VIEW_START
            }
            targetViewGravity = textHorizontalGravity(horizontalGravity)
        }

        if (overlayView.maxWidth != targetMaxWidth) {
            overlayView.maxWidth = targetMaxWidth
        }
        if (overlayView.textAlignment != targetTextAlignment) {
            overlayView.textAlignment = targetTextAlignment
        }
        if (overlayView.gravity != targetViewGravity) {
            overlayView.gravity = targetViewGravity
        }

        val layoutChanged = params.topMargin != topMargin ||
            params.gravity != targetGravity ||
            params.width != targetWidth ||
            params.marginStart != targetMarginStart ||
            params.marginEnd != targetMarginEnd
        if (layoutChanged) {
            params.topMargin = topMargin
            params.gravity = targetGravity
            params.width = targetWidth
            params.marginStart = targetMarginStart
            params.marginEnd = targetMarginEnd
            overlayView.layoutParams = params
        }
    }

    private fun updateHomeAppsTopPadding(homeAppsMinTop: Int) {
        val targetTop = max(defaultHomeAppsPaddingTop, homeAppsMinTop)
        val targetBottom = homeAppsBottomPadding()
        if (binding.homeAppsLayout.paddingTop != targetTop ||
            binding.homeAppsLayout.paddingBottom != targetBottom
        ) {
            binding.homeAppsLayout.setPadding(
                binding.homeAppsLayout.paddingLeft,
                targetTop,
                binding.homeAppsLayout.paddingRight,
                targetBottom,
            )
            adjustHomeAppsLayoutForTextScale()
        }
    }

    private fun homeAppTextViews(): List<TextView> = listOf(
        binding.homeApp1,
        binding.homeApp2,
        binding.homeApp3,
        binding.homeApp4,
        binding.homeApp5,
        binding.homeApp6,
        binding.homeApp7,
        binding.homeApp8,
    )

    private fun homeAppsBottomPadding(): Int = defaultHomeAppsPaddingBottom

    private fun adjustHomeAppsLayoutForTextScale() {
        if (_binding == null) return
        val scale = prefs.textSizeScale
        val defaultItemPadding = resources.getDimensionPixelSize(R.dimen.home_app_padding_vertical)
        val itemPadding = when {
            scale >= 1.2f -> (defaultItemPadding * 1.1f).toInt()
            scale >= 1.1f -> defaultItemPadding
            else -> defaultItemPadding
        }
        val horizontalGravity = prefs.homeAlignment
        val targetGravity = textHorizontalGravity(horizontalGravity)
        homeAppTextViews().forEach { textView ->
            if (textView.maxLines != 1) textView.maxLines = 1
            if (textView.ellipsize != TextUtils.TruncateAt.END) textView.ellipsize = TextUtils.TruncateAt.END
            if (textView.gravity != targetGravity) textView.gravity = targetGravity
            if (textView.paddingTop != itemPadding || textView.paddingBottom != itemPadding) {
                textView.setPadding(textView.paddingLeft, itemPadding, textView.paddingRight, itemPadding)
            }
            val lp = textView.layoutParams as? LinearLayout.LayoutParams ?: return@forEach
            if (lp.height != ViewGroup.LayoutParams.WRAP_CONTENT || lp.weight != 0f) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.weight = 0f
                textView.layoutParams = lp
            }
        }
        val targetBottom = homeAppsBottomPadding()
        if (binding.homeAppsLayout.paddingBottom != targetBottom) {
            binding.homeAppsLayout.setPadding(
                binding.homeAppsLayout.paddingLeft,
                binding.homeAppsLayout.paddingTop,
                binding.homeAppsLayout.paddingRight,
                targetBottom,
            )
        }
    }

    private fun startFocusModeTicker() {
        if (focusModeJob?.isActive == true) return
        focusModeJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                val focusView = safeBinding?.focusModeStatus ?: break
                val isFocusModeActive = prefs.isFocusModeActive()
                val wasVisible = focusView.isVisible
                if (!isFocusModeActive) {
                    val summary = if (wasVisible && prefs.focusModeStartedAt > 0L) {
                        prefs.finishFocusModeAndRecord(endedEarly = false)
                    } else {
                        if (prefs.focusModeEndsAt > 0L) prefs.clearFocusMode()
                        null
                    }
                    focusView.isVisible = false
                    updateFocusModeIconAppearance(false)
                    updateStatusBarVisibility(false)
                    if (wasVisible) positionOverlayText()
                    if (summary != null && isAdded) {
                        focusView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        SettingsDialogsHelper.showFocusCompletionDialog(
                            context = requireContext(),
                            sessionMinutes = summary.sessionMinutes,
                            todayMinutes = summary.todayMinutes,
                            streakDays = summary.streakDays,
                            endedEarly = false,
                        )
                    }
                    break
                }
                val prevLineCount = focusView.lineCount
                val nextText = prefs.getFocusModeStatus(requireContext())
                if (focusView.text?.toString() != nextText) {
                    focusView.text = nextText
                }
                if (!wasVisible) {
                    focusView.isVisible = true
                    bringOverlayViewsToFront()
                    positionOverlayText()
                } else if (prevLineCount > 0 && focusView.lineCount > 0 && focusView.lineCount != prevLineCount) {
                    positionOverlayText()
                }
                delay(1000)
            }
            focusModeJob = null
        }
    }

    private fun stopFocusModeTicker() {
        focusModeJob?.cancel()
        focusModeJob = null
    }

    private fun startDateTimeTicker() {
        if (dateTimeJob?.isActive == true) return
        dateTimeJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                if (!binding.dateTimeLayout.isVisible) break
                updateDateTimeDisplay()
                delay(if (prefs.showStatusBar) 60_000L else 15_000L)
            }
            dateTimeJob = null
        }
    }

    private fun applyClockTimeFormat(clock: TextClock) {
        clock.timeZone = java.util.TimeZone.getDefault().id
        val pattern = if (prefs.timeFormat24h) "HH:mm" else "h:mm"
        clock.format12Hour = pattern
        clock.format24Hour = pattern
    }

    private fun resetTextClockToSystem(clock: TextClock) {
        applyClockTimeFormat(clock)
    }

    private fun currentBatteryLevel(): Int? {
        val batteryIntent = requireContext().registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        if (batteryIntent != null) {
            val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                return ((level * 100f) / scale).toInt().coerceIn(0, 100)
            }
        }
        val capacity = (requireContext().getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return capacity.takeIf { it in 1..100 }
    }

    private fun registerSystemTimeReceiver() {
        unregisterSystemTimeReceiver()
        if (prefs.showStatusBar || !binding.dateTimeLayout.isVisible) return

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        systemTimeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                updateDateTimeDisplay()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(systemTimeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            requireContext().registerReceiver(systemTimeReceiver, filter)
        }
    }

    private fun unregisterSystemTimeReceiver() {
        systemTimeReceiver?.let { receiver ->
            try {
                requireContext().unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
        systemTimeReceiver = null
    }

    private fun stopDateTimeTicker() {
        dateTimeJob?.cancel()
        dateTimeJob = null
    }

    private fun startPrayerTicker() {
        if (prayerJob?.isActive == true) return
        prayerJob = viewLifecycleOwner.lifecycleScope.launch {
            var nextRefreshElapsed = 0L
            var retryDelayMs = prayerRefreshBackoffStartMs
            while (isActive) {
                if (prefs.prayerSourceMode == Constants.PrayerSource.GOOGLE) break
                val prayerState = currentPrayerState
                if (!prefs.showPrayerOnHome || prayerState == null) {
                    binding.prayerText?.isVisible = false
                    positionOverlayText()
                    break
                }
                if (prayerState.remainingMillis() <= 0L) {
                    val now = SystemClock.elapsedRealtime()
                    if (!viewModel.isPrayerRefreshRunning() && now >= nextRefreshElapsed) {
                        viewModel.refreshPrayerData(
                            forceLocationRefresh = prefs.prayerSourceMode == Constants.PrayerSource.DEVICE
                        )
                        nextRefreshElapsed = now + retryDelayMs
                        retryDelayMs = (retryDelayMs * 2).coerceAtMost(prayerRefreshBackoffMaxMs)
                    }
                    delay(1000)
                    continue
                }
                nextRefreshElapsed = 0L
                retryDelayMs = prayerRefreshBackoffStartMs
                val prayerView = safeBinding?.prayerText ?: break
                val wasVisible = prayerView.isVisible
                val prevLineCount = prayerView.lineCount
                val prevHeight = prayerView.height
                val nextText = prayerState.toOverlayText(requireContext())
                if (prayerView.text?.toString() != nextText) {
                    prayerView.text = nextText
                }
                if (!wasVisible) {
                    prayerView.isVisible = true
                    bringOverlayViewsToFront()
                    positionOverlayText()
                } else if (prayerView.lineCount != prevLineCount || prayerView.height != prevHeight) {
                    positionOverlayText()
                }
                delay(1000)
            }
            prayerJob = null
        }
    }

    private fun stopPrayerTicker() {
        prayerJob?.cancel()
        prayerJob = null
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun populateScreenTime() {
        if (!prefs.showScreenTimeOnHome || requireContext().appUsagePermissionGranted().not()) {
            binding.tvScreenTime?.visibility = View.GONE
            positionTopCornerStack()
            return
        }

        viewModel.screenTimeValue.value?.let { cached ->
            binding.tvScreenTime?.text = cached
            binding.tvScreenTime?.visibility = View.VISIBLE
        }
        viewModel.getTodaysScreenTime()
        positionTopCornerStack()
    }

    private fun topCornerHorizontalGravity(): Int {
        return when (frameHorizontalGravity(prefs.homeAlignment)) {
            Gravity.END -> Gravity.START
            else -> Gravity.END
        }
    }

    private fun topCornerHorizontalMargin(): Int = 24.dpToPx()

    private fun measuredOrDimen(view: View?, dimenRes: Int, scaleWithTextSize: Boolean = false): Int {
        if (view != null && view.height > 0) return view.height
        var size = resources.getDimensionPixelSize(dimenRes)
        if (scaleWithTextSize) size = (size * prefs.textSizeScale).toInt()
        return size
    }

    private fun estimatedDateTimeBottom(binding: FragmentHomeBinding): Int {
        val top = if (binding.dateTimeLayout.top > 0) binding.dateTimeLayout.top else 56.dpToPx()
        val contentHeight = when {
            binding.ringClockLayout.isVisible -> 220.dpToPx()
            binding.glassHourClockLayout.isVisible -> {
                val clockHeight = binding.glassHourClock.layoutParams?.height?.takeIf { it > 0 }
                    ?: 196.dpToPx()
                val dateHeight = measuredOrDimen(
                    binding.glassHourDate,
                    R.dimen.date_size,
                    scaleWithTextSize = true,
                )
                clockHeight + dateHeight
            }
            else -> {
                var height = 0
                if (binding.clock.isVisible) {
                    height += measuredOrDimen(binding.clock, R.dimen.time_size, scaleWithTextSize = true)
                }
                if (binding.date?.isVisible == true) {
                    height += measuredOrDimen(binding.date, R.dimen.date_size, scaleWithTextSize = true)
                }
                height
            }
        }
        return top + contentHeight
    }

    private fun topCornerStackTopMargin(binding: FragmentHomeBinding): Int {
        val spacing = 6.dpToPx()
        if (!binding.dateTimeLayout.isVisible) {
            return screenTimeFallbackTopMargin()
        }
        if (iconsBelowRing(binding)) {
            val ringBottom = getDateTimeBottom() ?: estimatedDateTimeBottom(binding)
            return ringBottom + spacing
        }
        if (binding.ringClockLayout.isVisible || binding.glassHourClockLayout.isVisible) {
            val clockBottom = getDateTimeBottom() ?: estimatedDateTimeBottom(binding)
            return clockBottom + spacing
        }
        val dateTimeTop = binding.dateTimeLayout.top.takeIf { it > 0 } ?: 56.dpToPx()
        return dateTimeTop + spacing
    }

    private fun screenTimeFallbackTopMargin(): Int {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return if (isLandscape) {
            if (prefs.dateTimeVisibility == Constants.DateTime.DATE_ONLY) 36.dpToPx() else 56.dpToPx()
        } else {
            if (prefs.dateTimeVisibility == Constants.DateTime.DATE_ONLY) 45.dpToPx() else 72.dpToPx()
        }
    }

    private fun updateTopCornerStackVisibility(binding: FragmentHomeBinding) {
        binding.topCornerStack.isVisible =
            binding.remindersBellContainer.isVisible ||
            binding.todoIconContainer.isVisible ||
            binding.tvScreenTime?.isVisible == true
    }

    private fun positionTopCornerStack() {
        scheduleTopCornerStackLayout()
    }

    private fun scheduleTopCornerStackLayout() {
        val binding = safeBinding ?: return
        val layout = binding.mainLayout

        applyTopCornerStackPositionsNow()

        topCornerStackRunnable?.let { layout.removeCallbacks(it) }
        val runnable = Runnable {
            topCornerStackRunnable = null
            applyTopCornerStackPositions()
        }
        topCornerStackRunnable = runnable
        layout.post(runnable)
    }

    private fun applyTopCornerStackPositions() {
        val binding = safeBinding ?: return
        if (binding.dateTimeLayout.isVisible && binding.dateTimeLayout.height == 0) {
            binding.dateTimeLayout.doOnLayout {
                safeBinding?.mainLayout?.post { applyTopCornerStackPositionsNow() }
            }
            return
        }
        applyTopCornerStackPositionsNow()
    }

    private fun applyTopCornerStackPositionsNow() {
        val binding = safeBinding ?: return
        val horizontalMargin = topCornerHorizontalMargin()
        val iconsGravity = topCornerHorizontalGravity()

        try {
            updateTopCornerStackVisibility(binding)
            binding.topCornerStack.gravity = iconsGravity
            binding.tvScreenTime?.gravity = iconsGravity

            val targetTopMargin = topCornerStackTopMargin(binding)
            val targetGravity = iconsGravity or Gravity.TOP
            val existingParams = binding.topCornerStack.layoutParams as? FrameLayout.LayoutParams
            if (existingParams != null) {
                if (existingParams.topMargin != targetTopMargin ||
                    existingParams.marginStart != horizontalMargin ||
                    existingParams.marginEnd != horizontalMargin ||
                    existingParams.gravity != targetGravity
                ) {
                    existingParams.topMargin = targetTopMargin
                    existingParams.marginStart = horizontalMargin
                    existingParams.marginEnd = horizontalMargin
                    existingParams.gravity = targetGravity
                    binding.topCornerStack.layoutParams = existingParams
                }
            } else {
                binding.topCornerStack.layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    topMargin = targetTopMargin
                    marginStart = horizontalMargin
                    marginEnd = horizontalMargin
                    gravity = targetGravity
                }
            }
            positionFocusModeStandardIcon()
        } catch (_: Throwable) {
        }
    }

    private fun updateFocusModeIconPlacement(showRingClock: Boolean, showGlassHour: Boolean) {
        val showFocus = prefs.showFocusOnHome
        binding.focusModeIconRingContainer.isVisible = showFocus && showRingClock
        binding.focusModeIconGlassContainer.isVisible = showFocus && showGlassHour
        binding.focusModeIconStandardContainer.isVisible = showFocus && !showRingClock && !showGlassHour
        if (showFocus && !showRingClock && !showGlassHour) positionFocusModeStandardIcon()
    }

    private fun positionFocusModeStandardIcon() {
        val binding = safeBinding ?: return
        val icon = binding.focusModeIconStandardContainer
        if (!icon.isVisible) return
        val parent = binding.mainLayout
        val lp = icon.layoutParams as? FrameLayout.LayoutParams ?: return

        if (icon.width <= 0 && icon.measuredWidth <= 0) {
            icon.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
        }
        val iconW = icon.width.takeIf { it > 0 } ?: icon.measuredWidth
        val iconH = icon.height.takeIf { it > 0 } ?: icon.measuredHeight
        if (iconW <= 0 || iconH <= 0) {
            icon.post { if (safeBinding != null) positionFocusModeStandardIcon() }
            return
        }

        val gap = 12.dpToPx()
        val edge = 8.dpToPx()
        val isRtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val alignment = frameHorizontalGravity(prefs.homeAlignment)
        val iconsOnStart = frameHorizontalGravity(topCornerHorizontalGravity()) == Gravity.START
        val iconsOnPhysicalLeft = if (isRtl) !iconsOnStart else iconsOnStart
        val focusOnPhysicalLeft = if (isRtl) alignment == Gravity.START else alignment != Gravity.START
        val anchor = when {
            binding.clock.isVisible -> binding.clock
            binding.date?.isVisible == true -> binding.date
            else -> null
        }

        val leftX: Int
        val topY: Int
        if (anchor == null || !binding.dateTimeLayout.isVisible) {
            val stack = binding.topCornerStack
            if (stack.isVisible) {
                val (sx, sy) = offsetInParent(parent, stack)
                leftX = if (iconsOnPhysicalLeft) {
                    sx + stack.width + gap
                } else {
                    (sx - gap - iconW).coerceAtLeast(edge)
                }
                topY = sy
            } else {
                leftX = if (isRtl) (parent.width - iconW - 24.dpToPx()).coerceAtLeast(edge) else 24.dpToPx()
                topY = 56.dpToPx()
            }
        } else {
            val (ax, ay) = offsetInParent(parent, anchor)
            var x = if (focusOnPhysicalLeft) ax - gap - iconW else ax + anchor.width + gap
            val stack = binding.topCornerStack
            if (stack.isVisible && stack.width > 0) {
                val (sx, _) = offsetInParent(parent, stack)
                x = if (iconsOnPhysicalLeft) {
                    x.coerceAtLeast(sx + stack.width + gap)
                } else {
                    x.coerceAtMost(sx - gap - iconW)
                }
            }
            leftX = x
            topY = ay + ((anchor.height - iconH) / 2).coerceAtLeast(0)
        }

        val maxLeft = (parent.width - iconW - edge).coerceAtLeast(edge)
        val clampedLeft = leftX.coerceIn(edge, maxLeft)
        val targetGravity = Gravity.TOP or Gravity.START
        val targetMarginStart = if (isRtl) parent.width - clampedLeft - iconW else clampedLeft
        val targetTopMargin = topY.coerceAtLeast(0)
        if (lp.gravity != targetGravity ||
            lp.leftMargin != 0 ||
            lp.rightMargin != 0 ||
            lp.marginEnd != 0 ||
            lp.marginStart != targetMarginStart ||
            lp.topMargin != targetTopMargin
        ) {
            lp.gravity = targetGravity
            lp.leftMargin = 0
            lp.rightMargin = 0
            lp.marginEnd = 0
            lp.marginStart = targetMarginStart
            lp.topMargin = targetTopMargin
            icon.layoutParams = lp
            icon.bringToFront()
        }
    }

    private fun offsetInParent(parent: View, child: View): Pair<Int, Int> {
        var x = 0
        var y = 0
        var current: View? = child
        while (current != null && current !== parent) {
            x += current.left
            y += current.top
            current = current.parent as? View
        }
        return x to y
    }

    private fun populateHomeScreen(appCountUpdated: Boolean) {
        scheduleMindfulMorningUnmask()
        if (appCountUpdated) hideHomeApps()
        populateDateTime()
        populateWeather(viewModel.weatherData.value)
        populatePrayer(viewModel.prayerData.value)
        updateTodoIconCount()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            populateScreenTime()

        val homeAppsNum = prefs.homeAppsNum
        binding.homeAppAdd.isVisible = firstEmptyHomeSlot() != null
        populateDailyInspiration()
        populatePrayerCheckerStrip()
        positionOverlayText()
        if (homeAppsNum == 0) {
            hideHomeApps()
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp1,
            prefs.appName1,
            prefs.appPackage1,
            prefs.appActivityClassName1,
            prefs.appUser1,
            prefs.isShortcut1,
            prefs.shortcutId1,
        ) {
            prefs.appName1 = ""
            prefs.appPackage1 = ""
        }
        if (homeAppsNum == 1) {
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp2,
            prefs.appName2,
            prefs.appPackage2,
            prefs.appActivityClassName2,
            prefs.appUser2,
            prefs.isShortcut2,
            prefs.shortcutId2,
        ) {
            prefs.appName2 = ""
            prefs.appPackage2 = ""
        }
        if (homeAppsNum == 2) {
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp3,
            prefs.appName3,
            prefs.appPackage3,
            prefs.appActivityClassName3,
            prefs.appUser3,
            prefs.isShortcut3,
            prefs.shortcutId3,
        ) {
            prefs.appName3 = ""
            prefs.appPackage3 = ""
        }
        if (homeAppsNum == 3) {
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp4,
            prefs.appName4,
            prefs.appPackage4,
            prefs.appActivityClassName4,
            prefs.appUser4,
            prefs.isShortcut4,
            prefs.shortcutId4,
        ) {
            prefs.appName4 = ""
            prefs.appPackage4 = ""
        }
        if (homeAppsNum == 4) {
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp5,
            prefs.appName5,
            prefs.appPackage5,
            prefs.appActivityClassName5,
            prefs.appUser5,
            prefs.isShortcut5,
            prefs.shortcutId5,
        ) {
            prefs.appName5 = ""
            prefs.appPackage5 = ""
        }
        if (homeAppsNum == 5) {
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp6,
            prefs.appName6,
            prefs.appPackage6,
            prefs.appActivityClassName6,
            prefs.appUser6,
            prefs.isShortcut6,
            prefs.shortcutId6,
        ) {
            prefs.appName6 = ""
            prefs.appPackage6 = ""
        }
        if (homeAppsNum == 6) {
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp7,
            prefs.appName7,
            prefs.appPackage7,
            prefs.appActivityClassName7,
            prefs.appUser7,
            prefs.isShortcut7,
            prefs.shortcutId7,
        ) {
            prefs.appName7 = ""
            prefs.appPackage7 = ""
        }
        if (homeAppsNum == 7) {
            adjustHomeAppsLayoutForTextScale()
            return
        }

        showHomeAppSlot(
            binding.homeApp8,
            prefs.appName8,
            prefs.appPackage8,
            prefs.appActivityClassName8,
            prefs.appUser8,
            prefs.isShortcut8,
            prefs.shortcutId8,
        ) {
            prefs.appName8 = ""
            prefs.appPackage8 = ""
        }
        adjustHomeAppsLayoutForTextScale()
    }

    /**
     * Shows a home-screen row only when that slot holds a real app.
     * An empty slot used to stay visible and fall back to the "Application" hint.
     */
    private fun showHomeAppSlot(
        textView: TextView,
        appName: String,
        packageName: String,
        activityClassName: String?,
        userString: String,
        isShortcut: Boolean,
        shortcutId: String?,
        clearSlot: () -> Unit,
    ) {
        textView.visibility = View.VISIBLE
        if (setHomeAppText(textView, appName, packageName, activityClassName, userString, isShortcut, shortcutId)) {
            return
        }
        if (appName.isNotEmpty() || packageName.isNotEmpty()) clearSlot()
        textView.visibility = View.GONE
        setHomeAppIcon(textView, null)
    }

    /** Next open slot the plus button can fill, within the text-size limit. */
    private fun firstEmptyHomeSlot(): Int? {
        val max = prefs.maxHomeAppsAllowed()
        for (slot in 1..max) {
            if (prefs.getAppPackage(slot).isBlank()) return slot
        }
        return null
    }

    private fun setHomeAppText(
        textView: TextView,
        appName: String,
        packageName: String,
        activityClassName: String?,
        userString: String,
        isShortcut: Boolean,
        shortcutId: String?,
    ): Boolean {
        // Get user handle for the app/shortcut
        val userHandle = getUserHandleFromString(requireContext(), userString)

        // If it's a shortcut, verify it still exists
        if (isShortcut) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
                textView.text = ""
                setHomeAppIcon(textView, null)
                return false
            }
            val launcherApps = requireContext().getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps

            // Query for the specific shortcut
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            }

            try {
                val shortcuts = launcherApps.getShortcuts(query, userHandle)
                // Check if our shortcut still exists
                if (shortcuts?.any { it.id == shortcutId } == true) {
                    textView.text = appName
                    updateHomeAppIcon(
                        textView = textView,
                        packageName = packageName,
                        activityClassName = null,
                        userHandle = userHandle,
                        isShortcut = true,
                        shortcutId = shortcutId
                    )
                    applyMindfulMorningMask(textView, packageName)
                    return true
                }
                textView.text = ""
                setHomeAppIcon(textView, null)
                return false
            } catch (e: Exception) {
                e.printStackTrace()
                textView.text = ""
                setHomeAppIcon(textView, null)
                return false
            }
        }

        // Regular app check
        if (isPackageInstalled(requireContext(), packageName, userString)) {
            textView.text = appName
            updateHomeAppIcon(
                textView = textView,
                packageName = packageName,
                activityClassName = activityClassName,
                userHandle = userHandle,
                isShortcut = false,
                shortcutId = null
            )
            applyMindfulMorningMask(textView, packageName)
            return true
        }
        textView.text = ""
        setHomeAppIcon(textView, null)
        return false
    }

    private fun updateHomeAppIcon(
        textView: TextView,
        packageName: String,
        activityClassName: String?,
        userHandle: android.os.UserHandle,
        isShortcut: Boolean,
        shortcutId: String?,
    ) {
        if (!prefs.showHomeAppIcons) {
            setHomeAppIcon(textView, null)
            return
        }
        val launcherApps = requireContext().getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val drawable = try {
            if (isShortcut && !shortcutId.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                val query = LauncherApps.ShortcutQuery().apply {
                    setPackage(packageName)
                    setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                }
                launcherApps.getShortcuts(query, userHandle)
                    ?.firstOrNull { it.id == shortcutId }
                    ?.let { launcherApps.getShortcutIconDrawable(it, resources.displayMetrics.densityDpi) }
            } else {
                launcherApps.getActivityList(packageName, userHandle)
                    .firstOrNull { it.componentName.className == activityClassName }
                    ?.getBadgedIcon(resources.displayMetrics.densityDpi)
                    ?: launcherApps.getActivityList(packageName, userHandle)
                        .firstOrNull()
                        ?.getBadgedIcon(resources.displayMetrics.densityDpi)
            }
        } catch (_: Exception) {
            null
        }
        val finalDrawable = if (prefs.monochromeIcons) drawable?.asGreyscale() else drawable
        setHomeAppIcon(textView, finalDrawable)
    }

    private fun applyMindfulMorningMask(textView: TextView, packageName: String) {
        if (!viewModel.mindfulMorningManager.isBlocked(packageName)) return
        textView.text = MindfulMorningManager.MASKED_LABEL
        val icon = textView.compoundDrawablesRelative.firstOrNull { it != null } ?: return
        setHomeAppIcon(textView, icon.asGreyscale())
    }

    private fun scheduleMindfulMorningUnmask() {
        mindfulMorningUnmaskJob?.cancel()
        if (!prefs.mindfulMorningEnabled) return
        val remaining = viewModel.mindfulMorningManager.getBlockedUntilTime() - System.currentTimeMillis()
        if (remaining <= 0L) return
        mindfulMorningUnmaskJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(remaining + 400L)
            if (isAdded) populateHomeScreen(false)
        }
    }

    private fun setHomeAppIcon(textView: TextView, drawable: Drawable?) {
        if (drawable == null) {
            textView.setCompoundDrawablesRelative(null, null, null, null)
            textView.compoundDrawablePadding = 0
            return
        }
        val iconSize = if (prefs.textSizeScale >= 1.22f) 20.dpToPx() else 24.dpToPx()
        drawable.setBounds(0, 0, iconSize, iconSize)
        textView.setCompoundDrawablesRelative(drawable, null, null, null)
        textView.compoundDrawablePadding = if (prefs.textSizeScale >= 1.22f) 8.dpToPx() else 12.dpToPx()
    }

    private fun hideHomeApps() {
        binding.homeApp1.visibility = View.GONE
        binding.homeApp2.visibility = View.GONE
        binding.homeApp3.visibility = View.GONE
        binding.homeApp4.visibility = View.GONE
        binding.homeApp5.visibility = View.GONE
        binding.homeApp6.visibility = View.GONE
        binding.homeApp7.visibility = View.GONE
        binding.homeApp8.visibility = View.GONE
        setHomeAppIcon(binding.homeApp1, null)
        setHomeAppIcon(binding.homeApp2, null)
        setHomeAppIcon(binding.homeApp3, null)
        setHomeAppIcon(binding.homeApp4, null)
        setHomeAppIcon(binding.homeApp5, null)
        setHomeAppIcon(binding.homeApp6, null)
        setHomeAppIcon(binding.homeApp7, null)
        setHomeAppIcon(binding.homeApp8, null)
    }

    private fun launchAppOrShortcut(
        appName: String,
        packageName: String,
        activityClassName: String?,
        shortcutId: String?,
        isShortcut: Boolean,
        userString: String,
        fallback: (() -> Unit)? = null,
    ) {
        if (appName.isEmpty()) {
            showLongPressToast()
            return
        }
        if (isShortcut && !shortcutId.isNullOrEmpty()) {
            if (showMindfulMorningHardBlockIfNeeded(packageName)) return
            launchShortcut(
                packageName = packageName,
                shortcutId = shortcutId,
                shortcutLabel = appName,
                userString = userString
            )
        } else if (packageName.isNotEmpty()) {
            launchApp(
                appName = appName,
                packageName = packageName,
                activityClassName = activityClassName,
                userString = userString
            )
        } else {
            fallback?.invoke()
        }
    }

    private fun launchShortcut(shortcutId: String, packageName: String, shortcutLabel: String, userString: String) {
        viewModel.selectedApp(
            AppModel.PinnedShortcut(
                shortcutId = shortcutId,
                appLabel = shortcutLabel,
                user = getUserHandleFromString(requireContext(), userString),
                key = null,
                appPackage = packageName,
                isNew = false,
            ),
            Constants.FLAG_LAUNCH_APP
        )
    }

    private fun launchApp(appName: String, packageName: String, activityClassName: String?, userString: String) {
        val appModel = AppModel.App(
            appLabel = appName,
            key = null,
            appPackage = packageName,
            activityClassName = activityClassName,
            isNew = false,
            user = getUserHandleFromString(requireContext(), userString)
        )
        if (showMindfulMorningHardBlockIfNeeded(packageName)) return
        if (viewModel.cooldownManager.isInCooldown(packageName)) {
            showHomeCooldownWarning(packageName, appName) {
                viewModel.selectedApp(appModel, Constants.FLAG_LAUNCH_APP)
            }
            return
        }
        viewModel.selectedApp(appModel, Constants.FLAG_LAUNCH_APP)
    }

    private fun showMindfulMorningHardBlockIfNeeded(packageName: String): Boolean {
        if (!viewModel.mindfulMorningManager.isLaunchBlocked(packageName)) return false
        val untilMillis = viewModel.mindfulMorningManager.getBlockedUntilTime()
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = untilMillis }
        val timeLabel = formatReminderTime(
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE),
            prefs.timeFormat24h,
        )
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.mindful_morning)
            .setMessage(getString(R.string.mindful_morning_hard_blocked, timeLabel))
            .setPositiveButton(R.string.mindful_morning_stay_focused, null)
            .show()
        return true
    }

    private fun showHomeCooldownWarning(packageName: String, appName: String, onProceed: () -> Unit) {
        val cm = viewModel.cooldownManager
        val openCount = cm.getOpenCount(packageName)
        val durationMs = cm.getTotalDurationMs(packageName)
        val cooloffEndsAt = cm.getCooloffEndsAt(packageName)
        val remaining = ((cooloffEndsAt - System.currentTimeMillis()) / 60_000).coerceAtLeast(1)
        val durationText = run {
            val mins = durationMs / 60_000
            val h = mins / 60; val m = mins % 60
            if (h > 0) "${h}h ${m}m" else "${m}m"
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_cooldown_warning, null)
        dialogView.findViewById<TextView>(R.id.cooldownWarningTitle).text =
            getString(R.string.cooldown_warning_title, appName)
        dialogView.findViewById<TextView>(R.id.cooldownWarningStats).text =
            getString(R.string.cooldown_warning_stats, appName, openCount, durationText)
        dialogView.findViewById<TextView>(R.id.cooldownWarningRemaining).text =
            getString(R.string.cooldown_warning_remaining, remaining)
        dialogView.findViewById<TextView>(R.id.cooldownWarningAck).text =
            getString(R.string.cooldown_warning_ack, appName)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialogView.findViewById<TextView>(R.id.cooldownOpenAnyway).setOnClickListener {
            dialog.dismiss(); onProceed()
        }
        dialogView.findViewById<TextView>(R.id.cooldownStayFocused).setOnClickListener {
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun homeAppClicked(location: Int) {
        launchAppOrShortcut(
            appName = prefs.getAppName(location),
            packageName = prefs.getAppPackage(location),
            activityClassName = prefs.getAppActivityClassName(location),
            shortcutId = prefs.getShortcutId(location),
            isShortcut = prefs.getIsShortcut(location),
            userString = prefs.getAppUser(location)
        )
    }

    private fun openSwipeRightApp() {
        if (syncFocusModeState()) return
        if (!prefs.swipeRightEnabled) return
        launchAppOrShortcut(
            appName = prefs.appNameSwipeRight,
            packageName = prefs.appPackageSwipeRight,
            activityClassName = prefs.appActivityClassNameSwipeRight,
            shortcutId = prefs.shortcutIdSwipeRight,
            isShortcut = prefs.isShortcutSwipeRight,
            userString = prefs.appUserSwipeRight,
            fallback = { openDialerApp(requireContext()) }
        )
    }

    private fun openSwipeLeftApp() {
        if (syncFocusModeState()) return
        if (!prefs.swipeLeftEnabled) return
        launchAppOrShortcut(
            appName = prefs.appNameSwipeLeft,
            packageName = prefs.appPackageSwipeLeft,
            activityClassName = prefs.appActivityClassNameSwipeLeft,
            shortcutId = prefs.shortcutIdSwipeLeft,
            isShortcut = prefs.isShortcutSwipeLeft,
            userString = prefs.appUserSwipeLeft,
            fallback = { openCameraApp(requireContext()) }
        )
    }

    private fun showAppList(flag: Int, rename: Boolean = false, includeHiddenApps: Boolean = false) {
        if (syncFocusModeState()) {
            requireContext().showToast(R.string.focus_mode_blocked)
            return
        }

        if (flag == Constants.FLAG_LAUNCH_APP) {
            viewModel.reportOnboardingAction(OnboardingAction.OPEN_APP_DRAWER)
        }

        viewModel.getAppList(includeHiddenApps)
        val navController = try {
            findNavController()
        } catch (e: Exception) {
            null
        } ?: return

        try {
            if (navController.currentDestination?.id == R.id.mainFragment) {
                navController.navigate(
                    R.id.action_mainFragment_to_appListFragment,
                    bundleOf(
                        Constants.Key.FLAG to flag,
                        Constants.Key.RENAME to rename
                    )
                )
            } else {
                navController.navigate(
                    R.id.appListFragment,
                    bundleOf(
                        Constants.Key.FLAG to flag,
                        Constants.Key.RENAME to rename
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun swipeDownAction() {
        when (prefs.swipeDownAction) {
            Constants.SwipeDownAction.SEARCH -> openSearch(requireContext())
            else -> expandNotificationDrawer(requireContext())
        }
    }

    private fun handleSwipeDownDuringFocusMode(): Boolean {
        val isFocusModeActive = syncFocusModeState()
        if (!isFocusModeActive) return false
        if (prefs.canOpenNotificationsInFocusMode()) {
            swipeDownAction()
        }
        return true
    }

    private fun lockPhone() {
        if (!isAdded) return
        val act = activity ?: return
        act.runOnUiThread {
            if (!isAdded) return@runOnUiThread
            val dm = deviceManager
            if (dm == null) {
                context?.showToast(getString(R.string.launcher_failed_to_lock_device), Toast.LENGTH_LONG)
                return@runOnUiThread
            }
            try {
                dm.lockNow()
            } catch (e: SecurityException) {
                context?.showToast(getString(R.string.please_turn_on_double_tap_to_unlock), Toast.LENGTH_LONG)
                safeNavigate(R.id.action_mainFragment_to_settingsFragment)
            } catch (e: Exception) {
                context?.showToast(getString(R.string.launcher_failed_to_lock_device), Toast.LENGTH_LONG)
                prefs.lockModeOn = false
            }
        }
    }

    private fun updateStatusBarVisibility(isFocusModeActive: Boolean = prefs.isFocusModeActive()) {
        val activity = activity ?: return
        val hideForFocus = isFocusModeActive && prefs.focusModeHideStatusBar
        val show = !hideForFocus && prefs.showStatusBar
        if (lastAppliedStatusBarVisible != show) {
            lastAppliedStatusBarVisible = show
            applyLauncherStatusBarVisibility(activity, show)
        }
        if (show) {
            unregisterSystemTimeReceiver()
        } else {
            registerSystemTimeReceiver()
            updateDateTimeDisplay()
        }
    }

    private fun changeAppTheme() {
        if (prefs.dailyWallpaper.not()) return
        val changedAppTheme = getChangedAppTheme(requireContext(), prefs.appTheme)
        prefs.appTheme = changedAppTheme
        viewModel.setWallpaperWorker(forceRefresh = true)
        AppCompatDelegate.setDefaultNightMode(prefs.resolveLaunchNightMode())
    }

    private fun openScreenTimeDigitalWellbeing() {
        if (prefs.screenTimeAppPackage.isNotBlank()) {
            launchApp(
                "Screen Time",
                prefs.screenTimeAppPackage,
                prefs.screenTimeAppClassName,
                prefs.screenTimeAppUser
            )
            return
        }
        try {
            findNavController().navigate(R.id.action_mainFragment_to_screenTimeAnalyticsFragment)
        } catch (_: Exception) {
            val intent = Intent()
            try {
                intent.setClassName(
                    Constants.DIGITAL_WELLBEING_PACKAGE_NAME,
                    Constants.DIGITAL_WELLBEING_ACTIVITY
                )
                startActivity(intent)
            } catch (_: Exception) {
                try {
                    intent.setClassName(
                        Constants.DIGITAL_WELLBEING_SAMSUNG_PACKAGE_NAME,
                        Constants.DIGITAL_WELLBEING_SAMSUNG_ACTIVITY
                    )
                    startActivity(intent)
                } catch (_: Exception) { }
            }
        }
    }

    private fun showLongPressToast() = requireContext().showToast(getString(R.string.long_press_to_select_app))

    private fun startFocusModeFromDoubleTap() {
        view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (!PremiumAccess.hasPremiumAccess(prefs)) {
            (requireActivity() as? MainActivity)?.showUpgradeDialog()
            return
        }
        if (prefs.isFocusModeActive()) {
            requireContext().showToast(
                "Focus active · ${prefs.getFocusModeStatus(requireContext())} — tap Focus pill to end"
            )
            return
        }
        if (!prefs.focusIntroShown) {
            showFocusIntro()
            return
        }
        showFocusModeDurationPrompt()
    }

    private fun startFocusModeFromHome() {
        if (!prefs.showFocusOnHome) return
        if (!PremiumAccess.hasPremiumAccess(prefs)) {
            (requireActivity() as? MainActivity)?.showUpgradeDialog()
            return
        }
        if (prefs.isFocusModeActive()) {
            promptEndFocusModeEarly(view)
            return
        }
        if (!prefs.focusIntroShown) {
            showFocusIntro()
            return
        }
        showFocusModeDurationPrompt()
    }

    private fun promptEndFocusModeEarly(anchorView: View?) {
        val ctx = context ?: return
        anchorView?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        val maxExits = Prefs.MAX_FOCUS_EARLY_EXITS_PER_DAY
        val remaining = prefs.getRemainingFocusEarlyExitsToday()
        if (remaining <= 0) {
            AlertDialog.Builder(ctx)
                .setTitle(R.string.focus_mode)
                .setMessage(
                    "You've used all $maxExits early exits for today.\n\nStay with your session — ${prefs.getFocusModeStatus(ctx)} remaining."
                )
                .setPositiveButton("Keep focusing", null)
                .show()
            return
        }
        val exitWord = if (remaining == 1) "exit" else "exits"
        AlertDialog.Builder(ctx)
            .setTitle(R.string.focus_mode)
            .setMessage(
                "End Focus Mode early?\n\nYou have $remaining of $maxExits early $exitWord left today."
            )
            .setPositiveButton("End Focus") { _, _ ->
                anchorView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                val summary = prefs.finishFocusModeAndRecord(endedEarly = true)
                syncFocusModeState()
                viewModel.refreshHome(false)
                if (summary != null) {
                    SettingsDialogsHelper.showFocusCompletionDialog(
                        context = ctx,
                        sessionMinutes = summary.sessionMinutes,
                        todayMinutes = summary.todayMinutes,
                        streakDays = summary.streakDays,
                        endedEarly = true,
                    )
                } else {
                    ctx.showToast(R.string.focus_mode_ended)
                }
            }
            .setNegativeButton("Keep focusing", null)
            .show()
    }

    private fun showFocusIntro() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_focus_intro, null)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialogView.findViewById<TextView>(R.id.focusIntroContinue).setOnClickListener {
            prefs.focusIntroShown = true
            dialog.dismiss()
            showFocusModeDurationPrompt()
        }
        dialog.show()
    }

    private fun showFocusModeDurationPrompt() {
        val ctx = context ?: return
        val dialogView = layoutInflater.inflate(R.layout.dialog_focus_mode_duration, null)
        val dialog = AlertDialog.Builder(ctx)
            .setView(dialogView)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val tvStatsBadge = dialogView.findViewById<TextView>(R.id.tvFocusSheetStatsBadge)
        val minsToday = prefs.getFocusMinutesToday()
        val streak = prefs.getFocusStreakDays()
        if (minsToday > 0 || streak > 0) {
            val parts = mutableListOf<String>()
            if (minsToday > 0) parts.add("Today ${minsToday}m")
            if (streak > 0) parts.add("${streak}d streak")
            tvStatsBadge.text = parts.joinToString(" · ")
            tvStatsBadge.isVisible = true
        }

        val tvSelected = dialogView.findViewById<TextView>(R.id.tvFocusSelectedDuration)
        val tvUntil = dialogView.findViewById<TextView>(R.id.tvFocusUntilTime)
        val tvScope = dialogView.findViewById<TextView>(R.id.tvFocusScopeSummary)
        val customRow = dialogView.findViewById<View>(R.id.focusCustomStepperRow)
        val tvCustomVal = dialogView.findViewById<TextView>(R.id.tvFocusCustomValue)
        val btnStart = dialogView.findViewById<TextView>(R.id.focusDurationStart)

        val homeCount = (1..prefs.homeAppsNum).count { prefs.getAppPackage(it).isNotBlank() }
        tvScope.text = if (homeCount > 0) {
            "Allows your $homeCount Home apps, Clock, Calendar & Calls. Tap the Focus pill anytime to end early."
        } else {
            "Allows Clock, Calendar & Calls. Tap the Focus pill anytime to end early."
        }

        val presetMinutes = listOf(15, 30, 60, 120)
        val chips = listOf(
            15 to dialogView.findViewById<TextView>(R.id.focusDuration15m),
            30 to dialogView.findViewById<TextView>(R.id.focusDuration30m),
            60 to dialogView.findViewById<TextView>(R.id.focusDuration1h),
            120 to dialogView.findViewById<TextView>(R.id.focusDuration2h),
        )
        val chipCustom = dialogView.findViewById<TextView>(R.id.focusDurationCustom)
        val primaryColor = ctx.getColorFromAttr(R.attr.primaryColor)
        val inverseColor = ctx.getColorFromAttr(R.attr.primaryInverseColor)

        val lastMins = (prefs.focusModeLastDuration / Constants.ONE_MINUTE_IN_MILLIS)
            .toInt()
            .coerceIn(5, 240)
        var selectedMins = if (lastMins in presetMinutes) lastMins else 30
        var customMode = lastMins !in presetMinutes && lastMins > 0
        var customMins = if (customMode) lastMins else 45

        val timeFmt = android.text.format.DateFormat.getTimeFormat(ctx)

        fun formatDurationLabel(mins: Int): String = when {
            mins >= 60 && mins % 60 == 0 -> {
                val h = mins / 60
                if (h == 1) "1 hour" else "$h hours"
            }
            mins > 60 -> "${mins / 60}h ${mins % 60}m"
            else -> "$mins min"
        }

        fun render() {
            val activeMins = if (customMode) customMins else selectedMins
            tvSelected.text = formatDurationLabel(activeMins)
            val endTime = Date(System.currentTimeMillis() + activeMins * Constants.ONE_MINUTE_IN_MILLIS)
            tvUntil.text = "Until ${timeFmt.format(endTime)}"
            tvCustomVal.text = "${customMins} min"
            customRow.isVisible = customMode
            btnStart.text = "Start Focus (${if (activeMins >= 60 && activeMins % 60 == 0) "${activeMins / 60}h" else "${activeMins}m"})"

            chips.forEach { (mins, tv) ->
                val active = !customMode && selectedMins == mins
                tv.setBackgroundResource(if (active) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
                tv.setTextColor(if (active) inverseColor else primaryColor)
            }
            chipCustom.setBackgroundResource(if (customMode) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
            chipCustom.setTextColor(if (customMode) inverseColor else primaryColor)
        }

        render()

        chips.forEach { (mins, tv) ->
            tv.setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                customMode = false
                selectedMins = mins
                render()
            }
        }
        chipCustom.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            customMode = true
            render()
        }
        dialogView.findViewById<View>(R.id.btnFocusCustomMinus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            customMins = (customMins - 5).coerceAtLeast(5)
            render()
        }
        dialogView.findViewById<View>(R.id.btnFocusCustomPlus).setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            customMins = (customMins + 5).coerceAtMost(240)
            render()
        }
        dialogView.findViewById<View>(R.id.focusDurationCancel).setOnClickListener {
            dialog.dismiss()
        }
        btnStart.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val mins = if (customMode) customMins else selectedMins
            dialog.dismiss()
            activateFocusMode(mins * Constants.ONE_MINUTE_IN_MILLIS)
        }

        dialog.show()
    }

    private fun showCustomFocusModePrompt() {
        val lastDurationMinutes = (prefs.focusModeLastDuration / Constants.ONE_MINUTE_IN_MILLIS)
            .coerceIn(Constants.MIN_CUSTOM_FOCUS_MINUTES, Constants.MAX_CUSTOM_FOCUS_MINUTES)
        val dialogView = layoutInflater.inflate(R.layout.dialog_focus_mode_custom, null)
        val input = dialogView.findViewById<TextView>(R.id.focusCustomMinutesInput)
        input.text = lastDurationMinutes.toString()
        if (input is android.widget.EditText) {
            input.inputType = InputType.TYPE_CLASS_NUMBER
            input.setSelection(input.text?.length ?: 0)
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnShowListener {
            dialogView.findViewById<TextView>(R.id.focusCustomCancel).setOnClickListener {
                dialog.dismiss()
            }
            dialogView.findViewById<TextView>(R.id.focusCustomStart).setOnClickListener {
                val customMinutes = input.text?.toString()?.trim()?.toLongOrNull()
                if (customMinutes == null || customMinutes !in Constants.MIN_CUSTOM_FOCUS_MINUTES..Constants.MAX_CUSTOM_FOCUS_MINUTES) {
                    requireContext().showToast(
                        getString(
                            R.string.focus_custom_duration_error,
                            Constants.MIN_CUSTOM_FOCUS_MINUTES.toInt(),
                            Constants.MAX_CUSTOM_FOCUS_MINUTES.toInt()
                        )
                    )
                    return@setOnClickListener
                }
                dialog.dismiss()
                activateFocusMode(customMinutes * Constants.ONE_MINUTE_IN_MILLIS)
            }
        }
        dialog.show()
    }

    private fun activateFocusMode(durationInMillis: Long) {
        if (!PremiumAccess.hasPremiumAccess(prefs)) {
            (requireActivity() as? MainActivity)?.showUpgradeDialog()
            return
        }
        if (!isAccessServiceEnabled(requireContext())) {
            pendingFocusModeDuration = durationInMillis
            requireContext().showAccessibilityDisclosure()
            return
        }
        pendingFocusModeDuration = null
        view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        prefs.startFocusMode(durationInMillis)
        syncFocusModeState()
        viewModel.refreshHome(false)
    }

    private fun completePendingFocusModeIfReady() {
        val duration = pendingFocusModeDuration ?: return
        if (!isAccessServiceEnabled(requireContext())) return
        pendingFocusModeDuration = null
        view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        prefs.startFocusMode(duration)
        syncFocusModeState()
        viewModel.refreshHome(false)
    }

    private fun updateRemindersBellCount() {
        val showReminders = prefs.showRemindersOnHome
        binding.remindersBellContainer.isVisible = showReminders
        if (!showReminders) {
            positionTopCornerStack()
            return
        }
        val count = prefs.remindersJson.toReminderList().count { it.enabled }
        binding.remindersBellCount.isVisible = count > 0
        if (count > 0) {
            binding.remindersBellCount.text = count.toString()
        }
        positionTopCornerStack()
    }

    private fun openReminders() {
        if (!isAdded) return
        if (syncFocusModeState()) {
            requireContext().showToast(R.string.focus_mode_blocked)
            return
        }
        try {
            findNavController().navigate(R.id.action_mainFragment_to_remindersFragment)
        } catch (_: Exception) {
        }
    }

    private fun openHomeSettings() {
        if (!isAdded) return
        if (syncFocusModeState()) {
            requireContext().showToast(R.string.focus_mode_blocked)
            return
        }
        val navController = try {
            findNavController()
        } catch (e: Exception) {
            null
        } ?: return

        if (navController.currentDestination?.id == R.id.settingsFragment) return

        val options = navOptions {
            launchSingleTop = true
        }
        try {
            when (navController.currentDestination?.id) {
                R.id.mainFragment ->
                    navController.navigate(R.id.action_mainFragment_to_settingsFragment, null, options)

                R.id.appListFragment ->
                    navController.navigate(R.id.action_appListFragment_to_settingsFragment2, null, options)

                else ->
                    navController.navigate(R.id.settingsFragment, null, options)
            }
            viewModel.reportOnboardingAction(OnboardingAction.OPEN_SETTINGS)
            viewModel.firstOpen(false)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun textOnClick(view: View) = onClick(view)

    private fun textOnLongClick(view: View) = onLongClick(view)

    private fun getSwipeGestureListener(context: Context): View.OnTouchListener {
        return object : OnSwipeTouchListener(context) {
            override fun onSwipeLeft() {
                super.onSwipeLeft()
                if (syncFocusModeState()) return
                openSwipeLeftApp()
            }

            override fun onSwipeRight() {
                super.onSwipeRight()
                if (syncFocusModeState()) return
                openSwipeRightApp()
            }

            override fun onSwipeUp() {
                super.onSwipeUp()
                if (syncFocusModeState()) {
                    requireContext().showToast(R.string.focus_mode_blocked)
                    return
                }
                showAppList(Constants.FLAG_LAUNCH_APP)
            }

            override fun onSwipeDown() {
                super.onSwipeDown()
                if (handleSwipeDownDuringFocusMode()) return
                swipeDownAction()
            }

            override fun onLongClick() {
                super.onLongClick()
                openHomeSettings()
            }

            override fun onDoubleClick() {
                super.onDoubleClick()
                if (prefs.doubleTapAction == Constants.DoubleTapAction.FOCUS) {
                    startFocusModeFromDoubleTap()
                }
            }

            override fun onClick() {
                super.onClick()
                viewModel.checkForMessages.call()
                syncFocusModeState()
            }
        }
    }

    private fun getViewSwipeTouchListener(context: Context, view: View): View.OnTouchListener {
        return object : ViewSwipeTouchListener(context, view) {
            override fun onSwipeLeft() {
                super.onSwipeLeft()
                if (syncFocusModeState()) return
                openSwipeLeftApp()
            }

            override fun onSwipeRight() {
                super.onSwipeRight()
                if (syncFocusModeState()) return
                openSwipeRightApp()
            }

            override fun onSwipeUp() {
                super.onSwipeUp()
                if (syncFocusModeState()) {
                    requireContext().showToast(R.string.focus_mode_blocked)
                    return
                }
                showAppList(Constants.FLAG_LAUNCH_APP)
            }

            override fun onSwipeDown() {
                super.onSwipeDown()
                if (handleSwipeDownDuringFocusMode()) return
                swipeDownAction()
            }

            override fun onLongClick(view: View) {
                super.onLongClick(view)
                textOnLongClick(view)
            }

            override fun onClick(view: View) {
                super.onClick(view)
                textOnClick(view)
            }
        }
    }

    private fun setupHomeOnboardingSpotlight() {
        viewModel.onboardingActive.observe(viewLifecycleOwner) { updateHomeOnboardingSpotlight() }
        viewModel.onboardingStepIndex.observe(viewLifecycleOwner) { updateHomeOnboardingSpotlight() }
    }

    private fun updateHomeOnboardingSpotlight() {
        val host = activity as? MainActivity ?: return
        val root = _binding?.root ?: return
        val show = viewModel.isOnboardingActive() &&
            viewModel.currentOnboardingStep().requiredAction == OnboardingAction.OPEN_SETTINGS
        if (!show) {
            host.clearOnboardingSpotlightFrom(root)
            return
        }
        binding.mainLayout.post {
            if (_binding == null || !viewModel.isOnboardingActive()) return@post
            if (viewModel.currentOnboardingStep().requiredAction != OnboardingAction.OPEN_SETTINGS) return@post
            (activity as? MainActivity)?.showOnboardingSpotlight(binding.mainLayout, ::homeGestureBounds)
        }
    }

    private fun homeGestureBounds(view: View): RectF {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        val inset = 16.dpToPx().toFloat()
        val card = (activity as? MainActivity)?.onboardingCardHeight()?.takeIf { it > 0 }
            ?: (resources.displayMetrics.heightPixels * 0.42f).toInt()
        val top = loc[1] + inset
        val bottom = (resources.displayMetrics.heightPixels - card - 12.dpToPx()).toFloat()
        return RectF(
            loc[0] + inset,
            top,
            loc[0] + view.width - inset,
            bottom.coerceAtLeast(top + 1f),
        )
    }

    override fun onDestroyView() {
        safeBinding?.root?.let { (activity as? MainActivity)?.clearOnboardingSpotlightFrom(it) }
        topCornerStackRunnable?.let { safeBinding?.mainLayout?.removeCallbacks(it) }
        overlayLayoutRunnable?.let { safeBinding?.mainLayout?.removeCallbacks(it) }
        topCornerStackRunnable = null
        overlayLayoutRunnable = null
        stopFocusModeTicker()
        stopPrayerTicker()
        stopDateTimeTicker()
        mindfulMorningUnmaskJob?.cancel()
        mindfulMorningUnmaskJob = null
        unregisterSystemTimeReceiver()
        lastAppliedStatusBarVisible = null
        super.onDestroyView()
        _binding = null
    }
}
