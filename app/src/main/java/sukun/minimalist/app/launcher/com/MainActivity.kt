package sukun.minimalist.app.launcher.com

import android.annotation.SuppressLint
import android.app.Activity
import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.RectF
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.findNavController
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.OnboardingAction
import sukun.minimalist.app.launcher.com.data.OnboardingManager
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.databinding.ActivityMainBinding
import sukun.minimalist.app.launcher.com.helper.AmbientThemeController
import sukun.minimalist.app.launcher.com.helper.FakeHomeActivity
import sukun.minimalist.app.launcher.com.helper.ThemeRepairAction
import sukun.minimalist.app.launcher.com.helper.ThemeRepairState
import sukun.minimalist.app.launcher.com.helper.applyLauncherBrightnessForTheme
import sukun.minimalist.app.launcher.com.helper.clearLauncherBrightnessOverride
import sukun.minimalist.app.launcher.com.helper.decideThemeRepair
import sukun.minimalist.app.launcher.com.helper.hasBeenDays
import sukun.minimalist.app.launcher.com.helper.hasWeatherLocationPermission
import sukun.minimalist.app.launcher.com.helper.hasBeenHours
import sukun.minimalist.app.launcher.com.helper.hasBeenMinutes
import sukun.minimalist.app.launcher.com.helper.isDarkThemeOn
import sukun.minimalist.app.launcher.com.helper.isDaySince
import sukun.minimalist.app.launcher.com.helper.isDefaultLauncher
import sukun.minimalist.app.launcher.com.helper.isEinkDisplay
import sukun.minimalist.app.launcher.com.helper.isNetworkAvailable
import sukun.minimalist.app.launcher.com.helper.isAccessServiceEnabled
import sukun.minimalist.app.launcher.com.helper.isSukunDefault
import sukun.minimalist.app.launcher.com.helper.showAccessibilityDisclosure
import sukun.minimalist.app.launcher.com.helper.LocaleHelper
import sukun.minimalist.app.launcher.com.helper.FirstRunSetup
import sukun.minimalist.app.launcher.com.helper.FirstRunHomeAppsSetup
import sukun.minimalist.app.launcher.com.data.FeatureNudge
import sukun.minimalist.app.launcher.com.helper.HourlyChimeScheduler
import sukun.minimalist.app.launcher.com.helper.missingNotificationPermission
import sukun.minimalist.app.launcher.com.helper.appUsagePermissionGranted
import sukun.minimalist.app.launcher.com.helper.promptForManualCityIfNeeded
import sukun.minimalist.app.launcher.com.helper.isTablet
import sukun.minimalist.app.launcher.com.helper.openUrl
import sukun.minimalist.app.launcher.com.helper.rateApp
import sukun.minimalist.app.launcher.com.helper.resetLauncherViaFakeActivity
import sukun.minimalist.app.launcher.com.helper.setPlainWallpaper
import sukun.minimalist.app.launcher.com.helper.shareApp
import sukun.minimalist.app.launcher.com.helper.createHomeRoleRequestIntent
import sukun.minimalist.app.launcher.com.helper.PremiumAccess
import sukun.minimalist.app.launcher.com.helper.PremiumBillingManager
import sukun.minimalist.app.launcher.com.helper.TrialReminder
import sukun.minimalist.app.launcher.com.helper.showToast
import sukun.minimalist.app.launcher.com.helper.turnOffSukunLauncher
import sukun.minimalist.app.launcher.com.helper.dpToPx
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.ui.AppTourController
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private val homeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { _ ->
        handleHomeRoleRequestResult()
    }

    private val firstRunPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        applyFirstRunHomeFeatures()
        completePrivacyAndSetup()
    }

    private var pendingLocationNudge: FeatureNudge.Kind? = null
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        val kind = pendingLocationNudge
        pendingLocationNudge = null
        if (!hasWeatherLocationPermission()) {
            promptForManualCityIfNeeded(prefs, viewModel, lifecycleScope)
            viewModel.refreshHome(false)
            return@registerForActivityResult
        }
        when (kind) {
            FeatureNudge.Kind.WEATHER -> {
                prefs.showWeatherOnHome = true
                viewModel.setWeatherWorker()
                viewModel.loadWeather(forceRefresh = true)
            }
            FeatureNudge.Kind.PRAYER -> {
                prefs.showPrayerOnHome = true
                viewModel.refreshPrayerData(forceLocationRefresh = true)
            }
            else -> Unit
        }
        viewModel.refreshHome(false)
    }

    private lateinit var prefs: Prefs
    private lateinit var navController: NavController
    private lateinit var viewModel: MainViewModel
    private lateinit var binding: ActivityMainBinding
    private var timerJob: Job? = null
    private var isResumed = false
    private var profileReceiver: BroadcastReceiver? = null
    private var ambientThemeController: AmbientThemeController? = null
    private var premiumBillingManager: PremiumBillingManager? = null
    private var syncDirtyListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val activeDialogs = mutableSetOf<AlertDialog>()
    private var driveRestoreDialogShowing = false
    private var driveRestorePromptedUpdatedAt = 0L
    private var driveRestoreChoiceMade = false
    private var firstRunSetupShowing = false
    private var firstRunIntroJob: Job? = null
    private var trialReminderDialogShowing = false
    private var featureNudgeDialogShowing = false
    private var foregroundSessionStartedAt = 0L
    private var appTourController: AppTourController? = null

    override fun attachBaseContext(context: Context) {
        val config = Configuration(context.resources.configuration)
        LocaleHelper.overlayConfiguration(context, config)
        applyOverrideConfiguration(config)
        super.attachBaseContext(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        AppCompatDelegate.setDefaultNightMode(prefs.resolveLaunchNightMode())
        theme.applyStyle(prefs.resolveFontOverlayRes(), true)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ensureFakeHomeDisabled()

        navController = this.findNavController(R.id.nav_host_fragment)
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]

        val tourOverlay = findViewById<View>(R.id.appTourOverlay)
        appTourController = AppTourController(
            overlay = tourOverlay,
            isDefaultLauncher = { isSukunDefault(this) },
            onRequestDefaultLauncher = { requestHomeRole() },
            onFinished = { viewModel.completeOnboarding() },
            onSlideChanged = { index -> viewModel.updateOnboardingStep(index) },
        )

        val onBackPressedCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (appTourController?.handleBack() == true) return
                if (navController.currentDestination?.id != R.id.mainFragment) {
                    if (!navController.popBackStack()) {
                    }
                } else {
                    binding.messageLayout.visibility = View.GONE
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, onBackPressedCallback)

        if (prefs.firstOpen) {
            viewModel.firstOpen(true)
            prefs.firstOpen = false
            prefs.firstOpenTime = System.currentTimeMillis()
            showToast(R.string.premium_trial_started)
            viewModel.setDefaultClockApp()
        }
        enforcePremiumExpiry()

        lifecycleScope.launch(Dispatchers.IO) {
            sukun.minimalist.app.launcher.com.helper.sync.AnalyticsRollupManager.ensureCurrent(applicationContext)
            sukun.minimalist.app.launcher.com.helper.sync.ScreenTimeSnapshotWorker.schedule(applicationContext)
            sukun.minimalist.app.launcher.com.helper.sync.AccountSyncWorker.schedule(applicationContext)
        }
        syncDirtyListener = prefs.registerSyncDirtyListener {
            if (prefs.isSignedIn) {
                sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                    .markLocalDirty(applicationContext)
            }
        }

        showFirstRunFlowIfNeeded()

        initClickListeners()
        initOnboardingPanel()
        initObservers(viewModel)
        restoreOnboardingTourUi()
        viewModel.getAppList()
        setupOrientation()
        initPremiumBilling()
        if (prefs.dailyWallpaper) {
            viewModel.setWallpaperWorker(runImmediately = false)
        }

        window.addFlags(FLAG_LAYOUT_NO_LIMITS)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            profileReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    viewModel.isPrivateSpaceToggling = false
                    viewModel.getPrivateSpaceAppList()
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(profileReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    registerReceiver(profileReceiver, filter)
                }
            } catch (_: SecurityException) {
                profileReceiver = null
            }
        }
        setupAmbientThemeController()
    }

    override fun onStart() {
        super.onStart()
        checkTheme()
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        startForegroundSession()
        ambientThemeController?.start()
        applyLauncherBrightnessForTheme()
        viewModel.isPrivateSpaceToggling = false
        viewModel.onReturnedToLauncher()
        if (viewModel.appList.value.isNullOrEmpty()) {
            viewModel.getAppList()
        }
        showFirstRunFlowIfNeeded()
        maybeShowPrayerMarkedPopup()
        maybePromptUsageAccess()
        enforcePremiumExpiry()
        if (!isRecreating) maybeShowTrialReminder()
        viewModel.isSukunDefault()
        appTourController?.refreshDefaultLauncherState()
        checkOnboardingLauncherStep()
        if (viewModel.isOnboardingActive()) {
            restoreOnboardingTourUi()
        }
        viewModel.syncWallpaperIfPending()
        viewModel.syncAzanIfNeeded()
        if (prefs.isSignedIn &&
            sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                .shouldOfferRestorePrompt(applicationContext) &&
            sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                .shouldCheckDrivePullOnResume()
        ) {
            lifecycleScope.launch(Dispatchers.IO) {
                val outcome = sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                    .evaluateDrivePull(applicationContext, this@MainActivity)
                if (outcome is sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager.DrivePullOutcome.NeedsConfirmation) {
                    withContext(Dispatchers.Main) {
                        promptDriveRestoreIfNeeded(outcome.remote)
                    }
                } else if (outcome is sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager.DrivePullOutcome.Applied) {
                    withContext(Dispatchers.Main) {
                        showToast(R.string.backup_drive_restored)
                        safeRecreate()
                    }
                }
            }
        }
        binding.root.post {
            if (!isResumed || isFinishing || isDestroyed) return@post
            maybeShowFeatureNudge()
        }
    }

    fun promptDriveRestoreIfNeeded(
        remote: sukun.minimalist.app.launcher.com.helper.sync.GoogleDriveBackupHelper.RemoteBackup,
        onKeepLocal: (() -> Unit)? = null,
        onRestored: (() -> Unit)? = null,
    ) {
        if (isFinishing || isDestroyed) return
        if (driveRestoreDialogShowing) return
        if (remote.updatedAt == driveRestorePromptedUpdatedAt) return
        if (remote.updatedAt <= prefs.syncDeclinedRemoteUpdatedAt) return
        sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
            .recordRestorePromptShown(applicationContext)
        driveRestorePromptedUpdatedAt = remote.updatedAt
        driveRestoreDialogShowing = true
        driveRestoreChoiceMade = false
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.backup_drive_restore_title)
            .setMessage(R.string.backup_drive_restore_message)
            .setNegativeButton(R.string.backup_drive_restore_keep) { _, _ ->
                driveRestoreChoiceMade = true
                driveRestoreDialogShowing = false
                if (onKeepLocal != null) {
                    onKeepLocal.invoke()
                } else {
                    lifecycleScope.launch(Dispatchers.IO) {
                        sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                            .keepLocalAndPushToDrive(applicationContext, remote.updatedAt, this@MainActivity)
                    }
                }
            }
            .setPositiveButton(R.string.backup_drive_restore_confirm) { _, _ ->
                driveRestoreChoiceMade = true
                driveRestoreDialogShowing = false
                lifecycleScope.launch(Dispatchers.IO) {
                    val ok = sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                        .applyRemoteBackup(applicationContext, remote)
                    withContext(Dispatchers.Main) {
                        if (ok) {
                            showToast(R.string.backup_drive_restored)
                            onRestored?.invoke()
                            safeRecreate()
                        }
                    }
                }
            }
            .create()
        dialog.setOnDismissListener {
            activeDialogs.remove(dialog)
            driveRestoreDialogShowing = false
            if (!driveRestoreChoiceMade) {
                sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                    .recordDeclinedRemoteRestore(applicationContext, remote.updatedAt)
            }
            driveRestoreChoiceMade = false
        }
        activeDialogs.add(dialog)
        dialog.show()
    }

    override fun onPause() {
        flushForegroundSession()
        ambientThemeController?.stop()
        clearLauncherBrightnessOverride()
        super.onPause()
    }

    override fun onStop() {
        isResumed = false
        timerJob?.cancel()
        timerJob = null
        if (viewModel.isAuthFlowActive) {
            android.util.Log.w(
                sukun.minimalist.app.launcher.com.helper.GoogleAuthHelper.TAG,
                "MainActivity.onStop during Google sign-in recreating=$isRecreating " +
                    "configChange=$isChangingConfigurations finishing=$isFinishing"
            )
        }
        if (!isRecreating && !isChangingConfigurations) {
            backToHomeScreen()
        }
        if (prefs.isSignedIn && !isFinishing && !isRecreating) {
            lifecycleScope.launch(Dispatchers.IO) {
                sukun.minimalist.app.launcher.com.helper.sync.AccountSyncManager
                    .pushToDriveIfLocalNewer(applicationContext, activity = this@MainActivity)
            }
        }
        super.onStop()
    }

    override fun onUserLeaveHint() {
        if (viewModel.isAuthFlowActive) {
            android.util.Log.w(
                sukun.minimalist.app.launcher.com.helper.GoogleAuthHelper.TAG,
                "MainActivity.onUserLeaveHint during Google sign-in"
            )
        }
        if (!isRecreating && !isChangingConfigurations) {
            backToHomeScreen()
        }
        super.onUserLeaveHint()
    }

    override fun onNewIntent(intent: Intent?) {
        val alreadyHome = navController.currentDestination?.id == R.id.mainFragment
        if (viewModel.isOnboardingActive()) {
            restoreOnboardingTourUi()
            viewModel.refreshHome.postValue(false)
            viewModel.isSukunDefault()
            checkOnboardingLauncherStep()
        } else {
            backToHomeScreen()
        }
        if (alreadyHome && isResumed && prefs.homeButtonShowRecents)
            viewModel.showRecentApps.call()
        super.onNewIntent(intent)
        maybeShowPrayerMarkedPopup()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppCompatDelegate.setDefaultNightMode(prefs.resolveLaunchNightMode())
    }

    private fun initClickListeners() {
        binding.ivClose.setOnClickListener {
            binding.messageLayout.visibility = View.GONE
        }
    }

    private fun initObservers(viewModel: MainViewModel) {
        viewModel.launcherResetFailed.observe(this) {
            openLauncherChooser(it)
        }
        viewModel.resetLauncherLiveData.observe(this) {
            if (isDefaultLauncher()) {
                turnOffSukunLauncher()
            } else {
                requestHomeRole()
            }
        }
        viewModel.checkForMessages.observe(this) {
            checkForMessages()
        }
        viewModel.showDialog.observe(this) {
            when (it) {
                Constants.Dialog.ABOUT -> {
                    showMessageDialog(R.string.app_name, R.string.welcome_to_sukun_settings, R.string.okay) {
                        binding.messageLayout.visibility = View.GONE
                    }
                }

                Constants.Dialog.WALLPAPER -> {
                    prefs.wallpaperMsgShown = true
                    prefs.userState = Constants.UserState.REVIEW
                    showMessageDialog(R.string.did_you_know, R.string.wallpaper_message, R.string.enable) {
                        prefs.dailyWallpaper = true
                        viewModel.setWallpaperWorker()
                        val message = if (isNetworkAvailable()) {
                            R.string.your_wallpaper_will_update_shortly
                        } else {
                            R.string.wallpaper_will_update_when_online
                        }
                        showToast(getString(message))
                    }
                }

                Constants.Dialog.REVIEW -> {
                    prefs.userState = Constants.UserState.RATE
                    showMessageDialog(R.string.hey, R.string.review_message, R.string.leave_a_review) {
                        prefs.rateClicked = true
                        showToast("😇❤️")
                        rateApp()
                    }
                }

                Constants.Dialog.RATE -> {
                    prefs.userState = Constants.UserState.SHARE
                    showMessageDialog(R.string.app_name, R.string.rate_us_message, R.string.rate_now) {
                        prefs.rateClicked = true
                        showToast("🤩❤️")
                        rateApp()
                    }
                }

                Constants.Dialog.SHARE -> {
                    prefs.shareShownTime = System.currentTimeMillis()
                    showMessageDialog(R.string.hey, R.string.share_message, R.string.share_now) {
                        showToast("😊❤️")
                        shareApp()
                    }
                }

                Constants.Dialog.HIDDEN -> {
                    showMessageDialog(R.string.hidden_apps, R.string.hidden_apps_message, R.string.okay) {
                    }
                }

                Constants.Dialog.KEYBOARD -> {
                    showMessageDialog(R.string.app_name, R.string.keyboard_message, R.string.okay) {
                    }
                }

                Constants.Dialog.DIGITAL_WELLBEING -> {
                    showUsageAccessPrompt()
                }

                Constants.Dialog.PRAYER_MARKED -> {
                    prefs.pendingPrayerMarkedPopup = false
                    showMessageDialog(R.string.hey, R.string.prayer_marked_prayed, R.string.okay) {}
                }

                Constants.Dialog.FEATURE_NUDGE_FOCUS ->
                    showFeatureNudge(FeatureNudge.Kind.FOCUS)
                Constants.Dialog.FEATURE_NUDGE_PRAYER ->
                    showFeatureNudge(FeatureNudge.Kind.PRAYER)
                Constants.Dialog.FEATURE_NUDGE_WEATHER ->
                    showFeatureNudge(FeatureNudge.Kind.WEATHER)
                Constants.Dialog.FEATURE_NUDGE_SCREEN_TIME ->
                    showFeatureNudge(FeatureNudge.Kind.SCREEN_TIME)
                Constants.Dialog.FEATURE_NUDGE_SIGN_IN ->
                    showFeatureNudge(FeatureNudge.Kind.SIGN_IN)

            }
        }
        viewModel.onboardingActive.observe(this) { active ->
            binding.onboardingLayout.visibility = View.GONE
            binding.onboardingSpotlight.clear()
            if (active == true) {
                if (!completeTourIfFinishedLauncherStep()) {
                    if (appTourController?.isShowing() != true) {
                        appTourController?.show(prefs.onboardingTourStep)
                    } else {
                        appTourController?.refreshDefaultLauncherState()
                    }
                }
            } else {
                appTourController?.dismiss()
            }
        }
        viewModel.onboardingStepIndex.observe(this) { /* Handled by full-screen AppTourController */ }
        viewModel.isSukunDefault.observe(this) { /* no-op */ }
    }

    private fun initOnboardingPanel() {
        binding.onboardingLayout.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            binding.onboardingSpotlight.refresh()
        }
        binding.btnOnboardingBack.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            if (viewModel.onboardingGoBack()) {
                handleOnboardingBackNavigation(viewModel.onboardingStepIndex.value ?: 0)
            }
        }
        binding.btnOnboardingSkip.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            viewModel.skipOnboarding()
        }
        binding.btnOnboardingPrimary.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            val step = viewModel.currentOnboardingStep()
            when (step.requiredAction) {
                OnboardingAction.TAP_START ->
                    viewModel.reportOnboardingAction(OnboardingAction.TAP_START)
                OnboardingAction.OPEN_SETTINGS ->
                    viewModel.reportOnboardingAction(OnboardingAction.OPEN_SETTINGS)
                OnboardingAction.SET_DEFAULT_LAUNCHER ->
                    requestDefaultLauncherForOnboarding()
                OnboardingAction.SEARCH_APPS,
                OnboardingAction.OPEN_APP_DRAWER ->
                    viewModel.reportOnboardingAction(step.requiredAction)
                OnboardingAction.TAP_PRAYER_SETTINGS,
                OnboardingAction.TAP_FOCUS_MODE,
                OnboardingAction.TAP_MINDFUL_MORNING,
                OnboardingAction.TAP_SCREEN_TIME,
                OnboardingAction.TAP_LANGUAGE,
                OnboardingAction.TAP_APPEARANCE,
                OnboardingAction.TAP_TEXT_SIZE,
                -> advanceOnboardingDiscoveryStep(step.requiredAction)
                else -> Unit
            }
        }
    }

    private fun requestDefaultLauncherForOnboarding() {
        try {
            if (isSukunDefault(this)) {
                viewModel.reportOnboardingAction(OnboardingAction.SET_DEFAULT_LAUNCHER)
                viewModel.refreshHome.postValue(false)
            } else {
                requestHomeRole()
            }
        } catch (e: Exception) {
            android.util.Log.w("Sukun", "Failed to request default launcher", e)
            showToast(R.string.unable_to_open_app)
        }
    }

    private fun requestHomeRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val intent = createHomeRoleRequestIntent()
            if (intent != null) {
                try {
                    homeRoleLauncher.launch(intent)
                    return
                } catch (e: Exception) {
                    android.util.Log.w("Sukun", "Failed to launch home role request", e)
                }
            }
        }
        try {
            resetLauncherViaFakeActivity()
        } catch (e: Exception) {
            android.util.Log.w("Sukun", "Failed to show launcher chooser", e)
            showToast(R.string.unable_to_open_app)
        }
    }

    private fun handleHomeRoleRequestResult() {
        lifecycleScope.launch {
            delay(500)
            viewModel.isSukunDefault()
            viewModel.refreshHome.postValue(false)
            binding.root.post {
                if (!completeTourIfFinishedLauncherStep()) {
                    appTourController?.refreshDefaultLauncherState()
                }
            }
        }
    }

    private fun ensureFakeHomeDisabled() {
        try {
            packageManager.setComponentEnabledSetting(
                ComponentName(this, FakeHomeActivity::class.java),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        } catch (_: Exception) {
        }
    }

    private fun updateOnboardingPanel(stepIndex: Int) {
        val step = OnboardingManager.stepAt(stepIndex)
        val total = OnboardingManager.steps.size
        val current = stepIndex + 1

        // Subtle slide-up + fade on copy rather than flashing the entire card
        val slideOffset = 10.dpToPx().toFloat()
        listOf(binding.onboardingTitle, binding.onboardingBody).forEach { view ->
            view.animate().cancel()
            view.alpha = 0f
            view.translationY = slideOffset
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(260L)
                .start()
        }

        // Per-step icon: untinted launcher icon on Welcome, primaryColor-tinted vector on feature steps
        val iconRes = step.iconRes ?: R.mipmap.ic_launcher
        binding.onboardingIcon.setImageResource(iconRes)
        binding.onboardingIcon.imageTintList = if (iconRes == R.mipmap.ic_launcher) {
            null
        } else {
            android.content.res.ColorStateList.valueOf(getColorFromAttr(R.attr.primaryColor))
        }

        // Smooth animated progress + counter
        val targetProgress = (current * 100) / total
        binding.onboardingProgress?.let { bar ->
            android.animation.ObjectAnimator.ofInt(bar, "progress", bar.progress, targetProgress).apply {
                duration = 320L
                start()
            }
        }
        binding.onboardingStepCounter?.text = "$current / $total"

        // Title and Body
        binding.onboardingTitle.setText(step.titleRes)
        val bodyText = getString(step.bodyRes)
        binding.onboardingBody.text = bodyText
        binding.onboardingBody.visibility = if (bodyText.isBlank()) View.GONE else View.VISIBLE
        val hintText = getString(step.actionHintRes)
        binding.onboardingActionHint.text = hintText

        // Morphing capsule pill indicators
        updateOnboardingDots(stepIndex, total)

        binding.btnOnboardingBack.isEnabled = stepIndex > 0
        binding.btnOnboardingBack.alpha = if (stepIndex > 0) 1f else 0.35f
        val isLauncherStep = step.requiredAction == OnboardingAction.SET_DEFAULT_LAUNCHER
        val isSettingsStep = isSettingsTargetStep(step.requiredAction)
        val isOpenSettingsStep = step.requiredAction == OnboardingAction.OPEN_SETTINGS
        val isDrawerStep = step.requiredAction == OnboardingAction.SEARCH_APPS || step.requiredAction == OnboardingAction.OPEN_APP_DRAWER
        val isAlreadyDefault = isLauncherStep && isSukunDefault(this)

        binding.btnOnboardingSkip.visibility = if (isAlreadyDefault) View.GONE else View.VISIBLE
        binding.btnOnboardingSkip.setText(
            if (isLauncherStep) R.string.onboarding_skip else R.string.onboarding_skip_tour,
        )

        binding.onboardingBody.visibility = View.VISIBLE
        val showPrimary = step.isWelcome || isLauncherStep || isSettingsStep || isDrawerStep || isOpenSettingsStep
        binding.btnOnboardingPrimary.visibility = if (showPrimary) View.VISIBLE else View.GONE
        binding.btnOnboardingPrimary.setText(
            when {
                step.isWelcome -> R.string.onboarding_start_tour
                isLauncherStep -> R.string.onboarding_launcher_set
                else -> R.string.onboarding_next
            },
        )

        if (isAlreadyDefault) {
            binding.onboardingBody.setText(R.string.onboarding_launcher_done)
            binding.onboardingActionHint.visibility = View.GONE
            binding.btnOnboardingPrimary.visibility = View.VISIBLE
            binding.btnOnboardingPrimary.setText(R.string.onboarding_finish)
        } else {
            binding.onboardingActionHint.visibility =
                if (hintText.isBlank() ||
                    (showPrimary && !isLauncherStep && !isSettingsStep && !isDrawerStep)
                ) View.GONE else View.VISIBLE
        }
    }

    private fun updateOnboardingDots(selectedIndex: Int, total: Int) {
        val container = binding.onboardingDots
        container.removeAllViews()
        val dotHeight = 6.dpToPx()
        val activeWidth = 22.dpToPx()
        val margin = 4.dpToPx()

        for (i in 0 until total) {
            val dot = View(this)
            val isSelected = i == selectedIndex
            val params = LinearLayout.LayoutParams(
                if (isSelected) activeWidth else dotHeight,
                dotHeight,
            )
            params.setMargins(margin, 0, margin, 0)
            dot.layoutParams = params
            dot.setBackgroundResource(
                if (isSelected) R.drawable.bg_onboarding_dot_selected
                else R.drawable.bg_onboarding_dot_unselected
            )
            container.addView(dot)
        }
    }

    fun showOnboardingSpotlight(target: View, boundsOnScreen: ((View) -> RectF)? = null) {
        if (!viewModel.isOnboardingActive()) return
        binding.onboardingSpotlight.track(target, boundsOnScreen)
    }

    fun clearOnboardingSpotlight() {
        binding.onboardingSpotlight.clear()
    }

    fun clearOnboardingSpotlightFrom(root: View) {
        binding.onboardingSpotlight.clearIfInside(root)
    }

    fun onboardingCardHeight(): Int {
        val card = binding.onboardingLayout
        if (card.visibility != View.VISIBLE || card.height <= 0) return 0
        return card.height
    }

    private fun isSettingsTargetStep(action: OnboardingAction) = when (action) {
        OnboardingAction.TAP_PRAYER_SETTINGS,
        OnboardingAction.TAP_FOCUS_MODE,
        OnboardingAction.TAP_MINDFUL_MORNING,
        OnboardingAction.TAP_SCREEN_TIME,
        OnboardingAction.TAP_LANGUAGE,
        OnboardingAction.TAP_APPEARANCE,
        OnboardingAction.TAP_TEXT_SIZE,
        -> true
        else -> false
    }

    private fun advanceOnboardingDiscoveryStep(action: OnboardingAction) {
        viewModel.reportOnboardingAction(action)
    }

    private fun completeTourIfFinishedLauncherStep(): Boolean {
        val tour = appTourController ?: return false
        if (!viewModel.isOnboardingActive()) return false
        if (prefs.onboardingTourStep >= tour.lastSlideIndex && isSukunDefault(this)) {
            tour.dismiss()
            viewModel.completeOnboarding()
            return true
        }
        return false
    }

    private fun restoreOnboardingTourUi() {
        if (!viewModel.isOnboardingActive()) return
        if (completeTourIfFinishedLauncherStep()) return
        try {
            binding.onboardingLayout.visibility = View.GONE
            binding.onboardingSpotlight.clear()
            if (appTourController?.isShowing() != true) {
                appTourController?.show(prefs.onboardingTourStep)
            } else {
                appTourController?.refreshDefaultLauncherState()
            }
        } catch (e: Exception) {
            android.util.Log.w("Sukun", "Failed to restore onboarding UI", e)
        }
    }

    private fun syncOnboardingNavigation(stepIndex: Int) {
        binding.root.post {
            try {
                when (OnboardingManager.stepAt(stepIndex).requiredAction) {
                    OnboardingAction.TAP_PRAYER_SETTINGS,
                    OnboardingAction.TAP_FOCUS_MODE,
                    OnboardingAction.TAP_MINDFUL_MORNING,
                    OnboardingAction.TAP_SCREEN_TIME,
                    OnboardingAction.TAP_LANGUAGE,
                    OnboardingAction.TAP_APPEARANCE,
                    OnboardingAction.TAP_TEXT_SIZE,
                    -> openSettingsForOnboarding()
                    OnboardingAction.SEARCH_APPS,
                    OnboardingAction.OPEN_APP_DRAWER -> openAppDrawerForOnboarding()
                    OnboardingAction.SET_DEFAULT_LAUNCHER,
                    OnboardingAction.OPEN_SETTINGS -> navController.popBackStack(R.id.mainFragment, false)
                    else -> Unit
                }
            } catch (e: Exception) {
                android.util.Log.w("Sukun", "Onboarding navigation sync failed", e)
            }
        }
    }

    private fun handleOnboardingBackNavigation(stepIndex: Int) {
        val action = OnboardingManager.stepAt(stepIndex).requiredAction
        when (action) {
            OnboardingAction.TAP_START,
            OnboardingAction.SET_DEFAULT_LAUNCHER,
            OnboardingAction.OPEN_SETTINGS -> navController.popBackStack(R.id.mainFragment, false)
            OnboardingAction.SEARCH_APPS,
            OnboardingAction.OPEN_APP_DRAWER -> openAppDrawerForOnboarding()
            OnboardingAction.TAP_PRAYER_SETTINGS,
            OnboardingAction.TAP_FOCUS_MODE,
            OnboardingAction.TAP_MINDFUL_MORNING,
            OnboardingAction.TAP_SCREEN_TIME,
            OnboardingAction.TAP_LANGUAGE,
            OnboardingAction.TAP_APPEARANCE,
            OnboardingAction.TAP_TEXT_SIZE -> openSettingsForOnboarding()
        }
    }

    private fun openAppDrawerForOnboarding() {
        if (navController.currentDestination?.id == R.id.appListFragment) return
        navController.popBackStack(R.id.mainFragment, false)
        if (navController.currentDestination?.id == R.id.mainFragment) {
            navController.navigate(R.id.action_mainFragment_to_appListFragment)
        }
    }

    private fun openSettingsForOnboarding() {
        val destinationId = navController.currentDestination?.id
        if (destinationId == R.id.settingsFragment || destinationId == R.id.languageFragment) return
        navController.popBackStack(R.id.mainFragment, false)
        if (navController.currentDestination?.id == R.id.mainFragment) {
            navController.navigate(R.id.action_mainFragment_to_settingsFragment)
        }
    }

    private fun checkOnboardingLauncherStep() {
        try {
            if (viewModel.isOnboardingActive()
                && viewModel.currentOnboardingStep().requiredAction == OnboardingAction.SET_DEFAULT_LAUNCHER
                && isSukunDefault(this)
            ) {
                navController.popBackStack(R.id.mainFragment, false)
                viewModel.refreshHome.postValue(false)
                viewModel.reportOnboardingAction(OnboardingAction.SET_DEFAULT_LAUNCHER)
            }
        } catch (e: Exception) {
            android.util.Log.w("Sukun", "Onboarding launcher step check failed", e)
        }
    }

    private fun showMessageDialog(title: Int, message: Int, action: Int, clickListener: () -> Unit) {
        binding.tvTitle.text = getString(title)
        binding.tvMessage.text = getString(message)
        binding.tvAction.text = getString(action)
        binding.tvAction.setOnClickListener {
            clickListener()
            binding.messageLayout.visibility = View.GONE
        }
        binding.messageLayout.visibility = View.VISIBLE
    }

    private fun maybeShowPrayerMarkedPopup() {
        if (!prefs.pendingPrayerMarkedPopup) return
        if (firstRunSetupShowing || viewModel.isOnboardingActive()) return
        if (binding.messageLayout.visibility == View.VISIBLE) return
        prefs.pendingPrayerMarkedPopup = false
        showMessageDialog(R.string.hey, R.string.prayer_marked_prayed, R.string.okay) {}
    }

    private fun checkForMessages() {
        if (prefs.firstOpenTime == 0L)
            prefs.firstOpenTime = System.currentTimeMillis()

        if (maybeShowTrialReminder()) return
        if (maybeShowFeatureNudge()) return

        val calendar = Calendar.getInstance()
        val dayOfYear = calendar.get(Calendar.DAY_OF_YEAR)
        if (dayOfYear == 1 && dayOfYear != prefs.shownOnDayOfYear) {
            prefs.shownOnDayOfYear = dayOfYear
            showMessageDialog(R.string.hey, R.string.new_year_wish, R.string.cheers) {}
            return
        } else if (dayOfYear == 32 && dayOfYear != prefs.shownOnDayOfYear) {
            prefs.shownOnDayOfYear = dayOfYear
            showMessageDialog(R.string.hey, R.string.new_year_wish_1, R.string.cheers) {}
            return
        }

        when (prefs.userState) {
            Constants.UserState.START -> {
                if (prefs.firstOpenTime.hasBeenMinutes(10))
                    prefs.userState = Constants.UserState.WALLPAPER
            }

            Constants.UserState.WALLPAPER -> {
                if (prefs.wallpaperMsgShown || prefs.dailyWallpaper)
                    prefs.userState = Constants.UserState.REVIEW
                else if (isSukunDefault(this))
                    viewModel.showDialog.postValue(Constants.Dialog.WALLPAPER)
            }

            Constants.UserState.REVIEW -> {
                if (prefs.rateClicked)
                    prefs.userState = Constants.UserState.SHARE
                else if (isSukunDefault(this) && prefs.firstOpenTime.hasBeenHours(1))
                    viewModel.showDialog.postValue(Constants.Dialog.REVIEW)
            }

            Constants.UserState.RATE -> {
                if (prefs.rateClicked)
                    prefs.userState = Constants.UserState.SHARE
                else if (isSukunDefault(this)
                    && prefs.firstOpenTime.isDaySince() >= 7
                    && calendar.get(Calendar.HOUR_OF_DAY) >= 16
                ) viewModel.showDialog.postValue(Constants.Dialog.RATE)
            }

            Constants.UserState.SHARE -> {
                if (isSukunDefault(this) && prefs.firstOpenTime.hasBeenDays(14)
                    && prefs.shareShownTime.isDaySince() >= 70
                    && calendar.get(Calendar.HOUR_OF_DAY) >= 16
                ) viewModel.showDialog.postValue(Constants.Dialog.SHARE)
            }
        }
    }

    @SuppressLint("SourceLockedOrientationActivity")
    private fun setupOrientation() {
        if (isTablet(this) || Build.VERSION.SDK_INT == Build.VERSION_CODES.O)
            return
        // In Android 8.0, windowIsTranslucent cannot be used with screenOrientation=portrait
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun backToHomeScreen() {
        if (viewModel.isPrivateSpaceToggling) return
        if (viewModel.isAuthFlowActive) {
            android.util.Log.i(
                sukun.minimalist.app.launcher.com.helper.GoogleAuthHelper.TAG,
                "backToHomeScreen skipped: Google sign-in is active dest=${navController.currentDestination?.label}"
            )
            return
        }
        binding.messageLayout.visibility = View.GONE
        if (viewModel.isOnboardingActive()) return
        val destinationId = navController.currentDestination?.id ?: return
        if (destinationId == R.id.mainFragment) return
        navController.popBackStack(R.id.mainFragment, false)
    }

    /** Called after the first-run sign-in screen is dismissed (sign-in or skip). */
    fun continueFirstRunFlowAfterSignIn() {
        showFirstRunFlowIfNeeded()
    }

    private fun showFirstRunFlowIfNeeded() {
        if (firstRunSetupShowing) return
        if (!prefs.firstRunIntroComplete && !prefs.privacyAndSetupComplete) {
            showFirstRunIntro()
            return
        }
        if (!prefs.signInPromptShown && !prefs.privacyAndSetupComplete) {
            startPrivacyAndSetup()
            return
        }
        if (!prefs.signInPromptShown) {
            showSignInIfNeeded()
            return
        }
        if (!viewModel.shouldOfferOnboarding()) return
        if (viewModel.isOnboardingActive()) return
        viewModel.startOnboarding()
    }

    private fun showFirstRunIntro() {
        firstRunSetupShowing = true
        binding.firstRunIntroLayout.visibility = View.VISIBLE
        binding.firstRunIntroLogo.visibility = View.VISIBLE
        binding.firstRunHoldTheme.visibility = View.GONE
        firstRunIntroJob?.cancel()
        firstRunIntroJob = lifecycleScope.launch {
            delay(4000)
            if (isFinishing || isDestroyed) return@launch
            binding.firstRunIntroLogo.visibility = View.GONE
            binding.firstRunHoldTheme.visibility = View.VISIBLE
        }
        binding.firstRunHoldContinue.setOnClickListener {
            finishFirstRunIntro()
        }
    }

    private fun finishFirstRunIntro() {
        firstRunIntroJob?.cancel()
        firstRunIntroJob = null
        prefs.firstRunIntroComplete = true
        binding.firstRunIntroLayout.visibility = View.GONE
        startPrivacyAndSetup()
    }

    private fun startPrivacyAndSetup() {
        firstRunSetupShowing = true
        FirstRunSetup.showPrivacyNotice(this) {
            FirstRunSetup.showWakeTimeQuestion(this, prefs) {
                FirstRunSetup.showRestTimeQuestion(this, prefs) {
                    FirstRunHomeAppsSetup.start(this, prefs, viewModel) {
                        promptFirstRunPermissions()
                    }
                }
            }
        }
    }

    private fun applyFirstRunHomeFeatures() {
        prefs.clockStyle = Constants.ClockStyle.DAY_RING
        prefs.appTheme = AppCompatDelegate.MODE_NIGHT_YES
        prefs.showStatusBar = false
        prefs.dailyWallpaper = true
        prefs.wallpaperMsgShown = true
        prefs.showHomeAppIcons = true
        prefs.showRemindersOnHome = true
        prefs.showTodoOnHome = true
        prefs.hourlyChimeEnabled = true
        prefs.hourlyChimeStyle = Constants.ChimeStyle.SOUND
        prefs.hourlyChimeStartHour = prefs.dayStartHour
        prefs.hourlyChimeEndHour = prefs.dayEndHour
        prefs.showWeatherOnHome = false
        prefs.showPrayerOnHome = false
        prefs.showScreenTimeOnHome = false
        prefs.showFocusOnHome = false
    }

    private fun deferLocationFeaturesIfDenied() {
        if (hasWeatherLocationPermission() || prefs.hasUsableStoredLocation()) return
        prefs.showWeatherOnHome = false
        prefs.showPrayerOnHome = false
        prefs.deferredLocationPromptPending = true
    }

    private fun maybeShowDeferredLocationPrompt() {
        if (!prefs.deferredLocationPromptPending) return
        if (isRecreating || isFinishing || isDestroyed) return
        if (!prefs.privacyAndSetupComplete || firstRunSetupShowing) return
        if (viewModel.isOnboardingActive()) return
        if (trialReminderDialogShowing || driveRestoreDialogShowing) return
        if (binding.messageLayout.visibility == View.VISIBLE) return
        if (navController.currentDestination?.id != R.id.mainFragment) return
        if (prefs.firstOpenTime == 0L ||
            !prefs.firstOpenTime.hasBeenDays(Constants.DEFERRED_LOCATION_PROMPT_DAYS)
        ) return
        prefs.deferredLocationPromptPending = false
        // The user may have set this up themselves in Settings since setup.
        if (hasWeatherLocationPermission() || prefs.showWeatherOnHome || prefs.showPrayerOnHome) return
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.deferred_location_title)
            .setMessage(R.string.deferred_location_message)
            .setPositiveButton(R.string.deferred_location_allow) { _, _ ->
                pendingLocationNudge = null
                requestLocationPermission()
            }
            .setNegativeButton(R.string.not_now, null)
            .create()
        dialog.setOnDismissListener { activeDialogs.remove(dialog) }
        activeDialogs.add(dialog)
        dialog.show()
    }

    private fun startForegroundSession() {
        if (foregroundSessionStartedAt == 0L) {
            foregroundSessionStartedAt = System.currentTimeMillis()
        }
    }

    private fun flushForegroundSession() {
        val started = foregroundSessionStartedAt
        if (started == 0L) return
        foregroundSessionStartedAt = 0L
        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
        if (elapsed == 0L) return
        prefs.foregroundActiveMillis += elapsed
    }

    private fun foregroundActiveMillisNow(): Long {
        val started = foregroundSessionStartedAt
        val running = if (started > 0L) {
            (System.currentTimeMillis() - started).coerceAtLeast(0L)
        } else {
            0L
        }
        return prefs.foregroundActiveMillis + running
    }

    private fun maybeShowFeatureNudge(): Boolean {
        if (featureNudgeDialogShowing) return false
        if (isRecreating || isFinishing || isDestroyed) return false
        if (!prefs.privacyAndSetupComplete || firstRunSetupShowing) return false
        if (viewModel.isOnboardingActive() || binding.onboardingLayout.visibility == View.VISIBLE) return false
        if (trialReminderDialogShowing || driveRestoreDialogShowing) return false
        if (binding.messageLayout.visibility == View.VISIBLE) return false
        val kind = FeatureNudge.dueKind(prefs, foregroundActiveMillisNow()) ?: return false
        featureNudgeDialogShowing = true
        viewModel.showDialog.postValue(
            when (kind) {
                FeatureNudge.Kind.FOCUS -> Constants.Dialog.FEATURE_NUDGE_FOCUS
                FeatureNudge.Kind.PRAYER -> Constants.Dialog.FEATURE_NUDGE_PRAYER
                FeatureNudge.Kind.WEATHER -> Constants.Dialog.FEATURE_NUDGE_WEATHER
                FeatureNudge.Kind.SCREEN_TIME -> Constants.Dialog.FEATURE_NUDGE_SCREEN_TIME
                FeatureNudge.Kind.SIGN_IN -> Constants.Dialog.FEATURE_NUDGE_SIGN_IN
            },
        )
        return true
    }

    private fun showFeatureNudge(kind: FeatureNudge.Kind) {
        if (isFinishing || isDestroyed) {
            featureNudgeDialogShowing = false
            return
        }
        FeatureNudge.markShown(prefs, kind)
        val dialog = AlertDialog.Builder(this)
            .setTitle(kind.titleRes)
            .setMessage(kind.messageRes)
            .setPositiveButton(kind.actionRes) { _, _ -> applyFeatureNudge(kind) }
            .setNegativeButton(kind.dismissRes, null)
            .create()
        dialog.setOnDismissListener {
            activeDialogs.remove(dialog)
            featureNudgeDialogShowing = false
        }
        activeDialogs.add(dialog)
        dialog.show()
    }

    private fun applyFeatureNudge(kind: FeatureNudge.Kind) {
        when (kind) {
            FeatureNudge.Kind.FOCUS -> {
                prefs.showFocusOnHome = true
                viewModel.refreshHome(false)
                if (!isAccessServiceEnabled(this)) {
                    showAccessibilityDisclosure()
                }
            }
            FeatureNudge.Kind.PRAYER -> {
                prefs.showPrayerOnHome = true
                if (hasWeatherLocationPermission() || prefs.hasUsableStoredLocation()) {
                    viewModel.refreshPrayerData(forceLocationRefresh = true)
                    viewModel.refreshHome(false)
                } else {
                    pendingLocationNudge = kind
                    requestLocationPermission()
                }
            }
            FeatureNudge.Kind.WEATHER -> {
                prefs.showWeatherOnHome = true
                if (hasWeatherLocationPermission() || prefs.hasUsableStoredLocation()) {
                    viewModel.setWeatherWorker()
                    viewModel.loadWeather(forceRefresh = true)
                    viewModel.refreshHome(false)
                } else {
                    pendingLocationNudge = kind
                    requestLocationPermission()
                }
            }
            FeatureNudge.Kind.SCREEN_TIME -> {
                prefs.showScreenTimeOnHome = true
                viewModel.refreshHome(false)
                maybePromptUsageAccess()
            }
            FeatureNudge.Kind.SIGN_IN -> openSignInScreen()
        }
    }

    private fun requestLocationPermission() {
        locationPermissionLauncher.launch(
            arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    private fun promptFirstRunPermissions() {
        applyFirstRunHomeFeatures()
        val needed = missingNotificationPermission()
        if (needed.isEmpty()) {
            completePrivacyAndSetup()
            return
        }
        firstRunPermissionsLauncher.launch(needed)
    }

    private fun showUsageAccessPrompt() {
        prefs.usageAccessPromptShown = true
        showMessageDialog(R.string.screen_time, R.string.app_usage_message, R.string.allow_usage_access) {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }

    private fun maybePromptUsageAccess(forceDuringSetup: Boolean = false) {
        if (!forceDuringSetup && firstRunSetupShowing) return
        if (!forceDuringSetup && !prefs.privacyAndSetupComplete) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (!prefs.showScreenTimeOnHome) return
        if (appUsagePermissionGranted()) return
        if (prefs.usageAccessPromptShown) return
        if (binding.messageLayout.visibility == View.VISIBLE) return
        showUsageAccessPrompt()
    }

    private fun completePrivacyAndSetup() {
        prefs.privacyAndSetupComplete = true
        prefs.signInPromptShown = true
        firstRunSetupShowing = false
        viewModel.refreshHome(false)
        if (prefs.dailyWallpaper) {
            viewModel.setWallpaperWorker(runImmediately = false)
        }
        HourlyChimeScheduler.scheduleNext(this, prefs)
        showFirstRunFlowIfNeeded()
    }

    private fun showSignInIfNeeded() {
        openSignInScreen()
    }

    fun openSignInScreen() {
        if (prefs.isSignedIn) return
        if (navController.currentDestination?.id == R.id.signInFragment) return
        try {
            if (navController.currentDestination?.id != R.id.mainFragment) {
                navController.popBackStack(R.id.mainFragment, false)
            }
            navController.navigate(R.id.action_mainFragment_to_signInFragment)
        } catch (e: Exception) {
            android.util.Log.w("Sukun", "Failed to open sign-in screen", e)
        }
    }

    private fun setPlainWallpaper() {
        setPlainWallpaper(this, android.R.color.black)
    }

    private fun openLauncherChooser(resetFailed: Boolean) {
        if (resetFailed) {
            val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            startActivity(intent)
        }
    }

    private var isRecreating = false

    private fun checkTheme() {
        if (isRecreating) return
        timerJob?.cancel()
        timerJob = lifecycleScope.launch {
            delay(500)
            if (!isResumed || isFinishing || isDestroyed || isRecreating) return@launch
            val nightMode = prefs.resolveLaunchNightMode()
            when (
                decideThemeRepair(
                    configurationIsDark = isDarkThemeOn(),
                    savedThemeIsDark = prefs.isEffectivelyDarkTheme(),
                    appliedNightModeMatchesSaved = AppCompatDelegate.getDefaultNightMode() == nightMode,
                    repairAlreadyUsed = ThemeRepairState.used,
                )
            ) {
                ThemeRepairAction.None -> Unit
                ThemeRepairAction.ApplyNightMode ->
                    AppCompatDelegate.setDefaultNightMode(nightMode)
                ThemeRepairAction.RecreateOnce -> {
                    ThemeRepairState.used = true
                    AppCompatDelegate.setDefaultNightMode(nightMode)
                    isRecreating = true
                    safeRecreate()
                }
            }
        }
    }

    private fun setupAmbientThemeController() {
        ambientThemeController?.stop()
        ambientThemeController = null
        if (!prefs.isAmbientLightTheme() || !PremiumAccess.hasPremiumAccess(prefs)) return

        ambientThemeController = AmbientThemeController(
            context = this,
            initialDark = prefs.ambientThemeDark,
        ) { dark ->
            val nightMode = AmbientThemeController.nightModeForDark(dark)
            if (prefs.ambientThemeDark == dark &&
                AppCompatDelegate.getDefaultNightMode() == nightMode
            ) {
                return@AmbientThemeController
            }
            prefs.ambientThemeDark = dark
            AppCompatDelegate.setDefaultNightMode(nightMode)
            applyLauncherBrightnessForTheme()
            val onHome = ::navController.isInitialized &&
                navController.currentDestination?.id == R.id.mainFragment
            val hasBlockingOverlay = activeDialogs.isNotEmpty() ||
                driveRestoreDialogShowing ||
                firstRunSetupShowing ||
                trialReminderDialogShowing ||
                featureNudgeDialogShowing ||
                viewModel.isOnboardingActive()
            if (isResumed && !isRecreating && onHome && !hasBlockingOverlay) {
                isRecreating = true
                safeRecreate()
            }
        }.also { it.start() }
    }

    fun showUpgradeDialog() {
        val dialog = sukun.minimalist.app.launcher.com.ui.SettingsDialogsHelper.showProValueDialog(
            context = this,
            prefs = prefs,
            onUpgrade = { premiumBillingManager?.launchPremiumPurchase() },
        )
        dialog.setOnDismissListener { activeDialogs.remove(dialog) }
        activeDialogs.add(dialog)
    }

    /** Dismiss sheets/dialogs and recreate on the next frame to avoid WindowManager DeadObjectException on MIUI. */
    fun safeRecreate() {
        if (isFinishing || isDestroyed) return
        isRecreating = true
        dismissOverlayDialogs()
        appTourController?.dismiss()
        appTourController = null
        window?.decorView?.post {
            if (!isFinishing && !isDestroyed) {
                recreate()
            }
        } ?: recreate()
    }

    /** Reload UI after backup import without killing the process abruptly. */
    fun restartAfterSettingsImport() {
        if (isFinishing || isDestroyed) return
        dismissOverlayDialogs()
        appTourController?.dismiss()
        appTourController = null
        viewModelStore.clear()
        safeRecreate()
    }

    private fun dismissOverlayDialogs() {
        driveRestoreDialogShowing = false
        trialReminderDialogShowing = false
        featureNudgeDialogShowing = false
        activeDialogs.toList().forEach { dialog ->
            try {
                if (dialog.isShowing) dialog.dismiss()
            } catch (_: Exception) {
            }
        }
        activeDialogs.clear()
        supportFragmentManager.fragments.forEach { fragment ->
            dismissDialogFragments(fragment)
        }
    }

    private fun dismissDialogFragments(fragment: Fragment) {
        if (fragment is DialogFragment) {
            fragment.dismissAllowingStateLoss()
        }
        fragment.childFragmentManager.fragments.forEach { dismissDialogFragments(it) }
    }

    private fun maybeShowTrialReminder(): Boolean {
        if (trialReminderDialogShowing) return true
        if (isRecreating || isFinishing || isDestroyed) return false
        if (driveRestoreDialogShowing || firstRunSetupShowing || viewModel.isOnboardingActive()) return false
        if (!prefs.privacyAndSetupComplete) return false
        if (navController.currentDestination?.id != R.id.mainFragment) return false
        val slot = TrialReminder.dueSlot(prefs) ?: return false
        showTrialReminderDialog(slot)
        return true
    }

    private fun showTrialReminderDialog(slot: TrialReminder.Slot) {
        if (isFinishing || isDestroyed) return
        trialReminderDialogShowing = true
        TrialReminder.markShown(prefs, slot)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.premium_trial_reminder_title)
            .setMessage(trialReminderMessage(slot))
            .setPositiveButton(R.string.upgrade_to_premium) { _, _ ->
                premiumBillingManager?.launchPremiumPurchase()
            }
            .setNegativeButton(R.string.maybe_later, null)
            .create()
        dialog.setOnDismissListener {
            activeDialogs.remove(dialog)
            trialReminderDialogShowing = false
        }
        activeDialogs.add(dialog)
        dialog.show()
    }

    private fun trialReminderMessage(slot: TrialReminder.Slot): String {
        val remainingMs = PremiumAccess.trialRemainingMs(prefs)
        val days = TrialReminder.calendarDaysUntilEnd(
            PremiumAccess.trialEndMillis(prefs),
            System.currentTimeMillis(),
        )
        return when (slot) {
            TrialReminder.Slot.LAST_MORNING -> getString(R.string.premium_trial_reminder_today)
            TrialReminder.Slot.LAST_EVENING,
            TrialReminder.Slot.LAST_END,
            -> {
                if (remainingMs < Constants.ONE_HOUR_IN_MILLIS) {
                    getString(R.string.premium_trial_reminder_soon)
                } else {
                    val hours = (remainingMs / Constants.ONE_HOUR_IN_MILLIS).toInt().coerceAtLeast(1)
                    getString(R.string.premium_trial_reminder_hours, hours)
                }
            }
            else -> getString(R.string.premium_trial_reminder_days, days.coerceAtLeast(1))
        }
    }

    private fun enforcePremiumExpiry() {
        if (PremiumAccess.hasPremiumAccess(prefs)) return
        val result = PremiumAccess.applyExpiredTrialDefaults(prefs)
        if (result.wallpaperDisabled) {
            viewModel.cancelWallpaperWorker()
        }
        if (result.prayerDisabled) {
            viewModel.cancelPrayerReminder(clearCachedPrayer = true)
        }
        if (!prefs.freeTierDefaultsApplied) {
            prefs.freeTierDefaultsApplied = true
            if (result.changed) showToast(R.string.premium_trial_ended)
        }
        if (!result.changed) return
        if (result.themeChanged) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            setupAmbientThemeController()
            if (isResumed && !isRecreating) {
                isRecreating = true
                safeRecreate()
            }
            return
        }
        if (isResumed) {
            viewModel.toggleDateTime()
            viewModel.refreshHome(false)
        }
    }

    private fun initPremiumBilling() {
        premiumBillingManager = PremiumBillingManager(this, prefs).also { manager ->
            manager.onPremiumStatusChanged = {
                setupAmbientThemeController()
                viewModel.premiumStatusChanged.call()
            }
            manager.start()
        }
    }

    override fun onDestroy() {
        timerJob?.cancel()
        timerJob = null
        firstRunIntroJob?.cancel()
        firstRunIntroJob = null
        dismissOverlayDialogs()
        appTourController?.dismiss()
        appTourController = null
        syncDirtyListener?.let { prefs.unregisterSyncDirtyListener(it) }
        syncDirtyListener = null
        premiumBillingManager?.endConnection()
        premiumBillingManager = null
        ambientThemeController?.stop()
        ambientThemeController = null
        profileReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            // Constants.REQUEST_CODE_ENABLE_ADMIN -> {
            //     if (resultCode == Activity.RESULT_OK) {
            //         prefs.lockModeOn = true
            //         prefs.doubleTapAction = sukun.minimalist.app.launcher.com.data.Constants.DoubleTapAction.LOCK
            //     }
            // }
            sukun.minimalist.app.launcher.com.helper.sync.GoogleDriveAuthHelper.REQUEST_CODE_DRIVE_AUTH -> {
                sukun.minimalist.app.launcher.com.helper.sync.GoogleDriveAuthHelper
                    .handleActivityResult(this, requestCode, resultCode, data)
            }
            sukun.minimalist.app.launcher.com.helper.GoogleAuthHelper.REQUEST_CODE_GOOGLE_AUTH -> {
                sukun.minimalist.app.launcher.com.helper.GoogleAuthHelper
                    .handleActivityResult(this, requestCode, resultCode, data)
            }
        }
    }
}
