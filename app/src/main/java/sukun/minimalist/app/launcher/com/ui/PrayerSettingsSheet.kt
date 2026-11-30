package sukun.minimalist.app.launcher.com.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import sukun.minimalist.app.launcher.com.MainViewModel
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.Constants
import sukun.minimalist.app.launcher.com.data.Prefs
import sukun.minimalist.app.launcher.com.databinding.BottomSheetPrayerSettingsBinding
import sukun.minimalist.app.launcher.com.MainActivity
import sukun.minimalist.app.launcher.com.helper.PremiumAccess
import sukun.minimalist.app.launcher.com.helper.PrayerReminderScheduler
import sukun.minimalist.app.launcher.com.helper.downloadAzan
import sukun.minimalist.app.launcher.com.helper.getColorFromAttr
import sukun.minimalist.app.launcher.com.helper.hasWeatherLocationPermission
import sukun.minimalist.app.launcher.com.helper.isAzanCached
import sukun.minimalist.app.launcher.com.helper.isBundledAzanSound
import sukun.minimalist.app.launcher.com.helper.isNetworkAvailable
import sukun.minimalist.app.launcher.com.helper.scheduleAzanDownloadWhenOnline
import sukun.minimalist.app.launcher.com.helper.showToast
import kotlinx.coroutines.launch

class PrayerSettingsSheet : DialogFragment() {

    interface Listener {
        fun onPrayerSettingsChanged()
        fun onPrayerLocationNeeded()
        fun onPrayerAnalyticsRequested() {}
    }

    private var _binding: BottomSheetPrayerSettingsBinding? = null
    private val binding get() = _binding!!
    private lateinit var prefs: Prefs
    private lateinit var viewModel: MainViewModel
    private var listener: Listener? = null

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op */ }

    private val customAzanPickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            try {
                requireContext().contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {}
            prefs.azanSound = Constants.AzanSound.CUSTOM
            prefs.azanCustomUri = uri.toString()
            prefs.azanEnabled = true
            requestNotificationPermissionIfNeeded()
            updateAzanChips()
            updateCustomAzanRow()
            refreshPrayer(promptForAlarmPermission = true)
            requireContext().showToast(R.string.prayer_azan_saved)
            listener?.onPrayerSettingsChanged()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, 0)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = BottomSheetPrayerSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = Prefs(requireContext())
        viewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
        setupClickListeners()
        updateUI()
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.let { window ->
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            window.setGravity(Gravity.BOTTOM)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.setDimAmount(0.45f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.setBackgroundBlurRadius(40)
                val params = window.attributes
                params.blurBehindRadius = 40
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                window.attributes = params
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (requireActivity().isFinishing) {
            dismissAllowingStateLoss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    private fun setupClickListeners() {
        binding.prayerLocationRow.setOnClickListener {
            hideSelectors()
            dismiss()
            listener?.onPrayerLocationNeeded()
        }
        binding.prayerCalcMethodRow.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            hideSelectors()
            showCalcMethodPicker()
        }
        binding.prayerMadhabRow.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            hideSelectors()
            showMadhabPicker()
        }
        binding.prayerQiblaRow.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            hideSelectors()
            QiblaCompassDialog.show(requireContext(), prefs)
        }
        binding.azanRow.setOnClickListener {
            val show = !binding.azanSelectLayout.isVisible
            hideSelectors()
            binding.azanSelectLayout.isVisible = show
        }
        binding.chipAzanOff.setOnClickListener { selectAzan(Constants.AzanSound.OFF) }
        binding.chipAzanMakkah.setOnClickListener { selectAzan(Constants.AzanSound.MAKKAH) }
        binding.chipAzanMarylebone.setOnClickListener { selectAzan(Constants.AzanSound.MARYLEBONE) }
        binding.chipAzanCustom.setOnClickListener { selectAzan(Constants.AzanSound.CUSTOM) }
        binding.customAzanRow.setOnClickListener {
            if (prefs.showPrayerOnHome && requirePremiumAccess()) {
                customAzanPickerLauncher.launch(arrayOf("audio/*"))
            }
        }
        binding.prayerDotsOnOff.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            prefs.showPrayerCheckerOnHome = binding.prayerDotsOnOff.isChecked
            listener?.onPrayerSettingsChanged()
        }
        binding.prayerAnalyticsRow.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            dismiss()
            listener?.onPrayerAnalyticsRequested()
        }
    }

    private fun hideSelectors() {
        binding.azanSelectLayout.isVisible = false
    }

    private fun updateUI() {
        hideSelectors()
        updateLocationLabel()
        updateCalcLabels()
        updateAzanChips()
        updateCustomAzanRow()
        binding.prayerDotsOnOff.isChecked = prefs.showPrayerCheckerOnHome
        ensureAzanDownloaded()
        applyPremiumVisuals()
    }

    private fun updateCalcLabels() {
        binding.prayerCalcMethodValue.text = when (prefs.prayerCalcMethod) {
            "karachi" -> "Karachi"
            "umm_al_qura" -> "Umm al-Qura"
            "isna" -> "ISNA"
            "egyptian" -> "Egyptian"
            else -> "MWL"
        }
        binding.prayerMadhabValue.text = when (prefs.prayerMadhab) {
            "hanafi" -> "Hanafi"
            else -> "Standard"
        }
    }

    private fun showCalcMethodPicker() {
        val methods = listOf(
            "mwl" to "Muslim World League (MWL)",
            "karachi" to "University of Islamic Sciences, Karachi",
            "umm_al_qura" to "Umm al-Qura, Makkah",
            "isna" to "ISNA (North America)",
            "egyptian" to "Egyptian General Authority",
        )
        val labels = methods.map { it.second }.toTypedArray()
        val selected = methods.indexOfFirst { it.first == prefs.prayerCalcMethod }.coerceAtLeast(0)
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Calculation method")
            .setSingleChoiceItems(labels, selected) { dlg, which ->
                val chosen = methods[which].first
                if (prefs.prayerCalcMethod != chosen) {
                    prefs.prayerCalcMethod = chosen
                    updateCalcLabels()
                    refreshPrayer(forceLocationRefresh = false)
                    listener?.onPrayerSettingsChanged()
                }
                dlg.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showMadhabPicker() {
        val options = listOf(
            "shafi" to "Standard (Shafi, Maliki, Hanbali)",
            "hanafi" to "Hanafi (later Asr)",
        )
        val labels = options.map { it.second }.toTypedArray()
        val selected = options.indexOfFirst { it.first == prefs.prayerMadhab }.coerceAtLeast(0)
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Asr madhab")
            .setSingleChoiceItems(labels, selected) { dlg, which ->
                val chosen = options[which].first
                if (prefs.prayerMadhab != chosen) {
                    prefs.prayerMadhab = chosen
                    updateCalcLabels()
                    refreshPrayer(forceLocationRefresh = false)
                    listener?.onPrayerSettingsChanged()
                }
                dlg.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun updateLocationLabel() {
        binding.prayerLocationValue.text = when {
            prefs.prayerSourceMode == Constants.PrayerSource.GOOGLE ->
                getString(R.string.google_prayer_times)
            prefs.prayerSourceMode == Constants.PrayerSource.DEVICE ->
                prefs.prayerLocationLabel.ifBlank {
                    prefs.weatherLocationLabel.ifBlank { getString(R.string.device_location) }
                }
            prefs.prayerLocationLabel.isNotBlank() -> prefs.prayerLocationLabel
            prefs.weatherLocationLabel.isNotBlank() -> prefs.weatherLocationLabel
            else -> getString(R.string.not_set)
        }
    }

    private fun applyPremiumVisuals() {
        val alpha = PremiumAccess.lockedAlpha(prefs)
        binding.chipAzanCustom.alpha = alpha
        binding.customAzanRow.alpha = alpha
    }

    private fun requirePremiumAccess(): Boolean {
        if (PremiumAccess.hasPremiumAccess(prefs)) return true
        if (PremiumAccess.trialExpired(prefs)) {
            requireContext().showToast(R.string.premium_trial_ended)
        } else {
            requireContext().showToast(R.string.premium_feature_requires_upgrade)
        }
        (requireActivity() as? MainActivity)?.showUpgradeDialog()
        return false
    }

    private fun updateAzanChips() {
        val sound = prefs.azanSound
        binding.azanValue.text = getString(
            when (sound) {
                Constants.AzanSound.MAKKAH -> R.string.azan_sound_makkah
                Constants.AzanSound.MARYLEBONE -> R.string.azan_sound_marylebone
                Constants.AzanSound.CUSTOM -> R.string.custom
                else -> R.string.off
            }
        )
        setOptionState(binding.chipAzanOff, sound == Constants.AzanSound.OFF)
        setOptionState(binding.chipAzanMakkah, sound == Constants.AzanSound.MAKKAH)
        setOptionState(binding.chipAzanMarylebone, sound == Constants.AzanSound.MARYLEBONE)
        setOptionState(binding.chipAzanCustom, sound == Constants.AzanSound.CUSTOM)
        applyPremiumVisuals()
    }

    private fun updateCustomAzanRow() {
        binding.customAzanRow.isVisible = prefs.azanSound == Constants.AzanSound.CUSTOM
        binding.customAzanFile.text = if (prefs.azanCustomUri.isBlank())
            getString(R.string.not_set)
        else
            getString(R.string.change)
    }

    private fun setOptionState(option: TextView, selected: Boolean) {
        option.alpha = if (selected) 1f else 0.4f
        option.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColor))
    }

    private fun selectAzan(sound: String) {
        if (sound == Constants.AzanSound.CUSTOM) {
            if (requirePremiumAccess()) customAzanPickerLauncher.launch(arrayOf("audio/*"))
            return
        }
        if (prefs.azanSound == sound) {
            hideSelectors()
            return
        }
        prefs.azanSound = sound
        prefs.azanEnabled = sound != Constants.AzanSound.OFF
        hideSelectors()
        updateAzanChips()
        updateCustomAzanRow()
        if (prefs.azanEnabled) {
            requestNotificationPermissionIfNeeded()
            ensureExactAlarmPermissionIfNeeded()
            requestAzanDownload(sound)
        }
        refreshPrayer(promptForAlarmPermission = true)
        listener?.onPrayerSettingsChanged()
    }

    private fun ensureAzanDownloaded() {
        val sound = prefs.azanSound
        if (!prefs.azanEnabled || !isBundledAzanSound(sound) || isAzanCached(requireContext(), sound)) return
        requestAzanDownload(sound, showOnlineToast = false)
    }

    private fun requestAzanDownload(sound: String, showOnlineToast: Boolean = true) {
        if (!isBundledAzanSound(sound)) return
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val downloaded = downloadAzan(appContext, sound)
            if (!isAdded) return@launch
            when {
                downloaded && showOnlineToast ->
                    requireContext().showToast(R.string.azan_audio_downloaded)
                downloaded -> Unit
                appContext.isNetworkAvailable() ->
                    requireContext().showToast(R.string.azan_download_failed, Toast.LENGTH_LONG)
                else -> {
                    scheduleAzanDownloadWhenOnline(appContext, sound)
                    requireContext().showToast(R.string.azan_will_download_when_online, Toast.LENGTH_LONG)
                }
            }
        }
    }

    private fun refreshPrayer(
        forceLocationRefresh: Boolean = false,
        promptForAlarmPermission: Boolean = false,
    ) {
        if (!prefs.showPrayerOnHome) {
            viewModel.cancelPrayerReminder(clearCachedPrayer = true)
            return
        }
        if (prefs.prayerSourceMode == Constants.PrayerSource.GOOGLE) {
            viewModel.cancelPrayerReminder(clearCachedPrayer = true)
            return
        }
        if (prefs.prayerSourceMode == Constants.PrayerSource.MANUAL && prefs.prayerLocationQuery.isBlank()) {
            viewModel.cancelPrayerReminder(clearCachedPrayer = true)
            return
        }
        val canRefresh = when (prefs.prayerSourceMode) {
            Constants.PrayerSource.DEVICE -> requireContext().hasWeatherLocationPermission()
            Constants.PrayerSource.GOOGLE -> false
            else -> prefs.prayerLocationQuery.isNotBlank()
        }
        if (canRefresh) {
            if (promptForAlarmPermission) ensureExactAlarmPermissionIfNeeded()
            viewModel.refreshPrayerData(forceLocationRefresh = forceLocationRefresh)
        } else {
            viewModel.cancelPrayerReminder(clearCachedPrayer = true)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    requireContext(), Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun ensureExactAlarmPermissionIfNeeded() {
        if (PrayerReminderScheduler.canScheduleExactPrayerReminders(requireContext())) return
        requireContext().showToast(R.string.prayer_exact_alarm_permission_needed, Toast.LENGTH_LONG)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${requireContext().packageName}")
                )
            )
        }
    }

    companion object {
        const val TAG = "PrayerSettingsSheet"
        fun newInstance() = PrayerSettingsSheet()
    }
}
