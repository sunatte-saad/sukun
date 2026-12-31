package sukun.minimalist.app.launcher.com.helper

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import sukun.minimalist.app.launcher.com.BuildConfig
import sukun.minimalist.app.launcher.com.MainActivity
import sukun.minimalist.app.launcher.com.R
import sukun.minimalist.app.launcher.com.data.Prefs

class MyAccessibilityService : AccessibilityService() {
    private val prefs by lazy { Prefs(applicationContext) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingBlockRunnable: Runnable? = null
    private var notificationShadeActive = false
    private var lastBlockedPackage: String? = null
    private var lastReturnHomeAtMs = 0L
    private var actionReceiverRegistered = false
    private var focusAllowedPackages: Set<String>? = null
    private var focusAllowedPackagesKey: String? = null

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_LOCK_SCREEN -> lockScreen()
                ACTION_SHOW_RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
                ACTION_EXPAND_NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        registerActionReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val packageName = event.packageName?.toString().orEmpty()
        updateNotificationShadeState(packageName, event.eventType)
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (shouldBlockPackage(packageName, event)) {
                scheduleReturnToSukunHome(packageName)
                return
            } else if (packageName.isNotBlank() && packageName != SYSTEM_UI_PACKAGE) {
                // User is in Sukun or an allowed app — cancel any pending block from a transient transition
                cancelPendingBlock()
            }
        }

        handleGestureAction(event)
    }

    override fun onInterrupt() {
        cancelPendingBlock()
    }

    override fun onDestroy() {
        cancelPendingBlock()
        unregisterActionReceiver()
        super.onDestroy()
    }

    private fun cancelPendingBlock() {
        pendingBlockRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingBlockRunnable = null
    }

    private fun scheduleReturnToSukunHome(blockedPkg: String) {
        cancelPendingBlock()
        val runnable = Runnable {
            pendingBlockRunnable = null
            if (!prefs.isFocusModeActive()) return@Runnable
            notificationShadeActive = false
            lastBlockedPackage = blockedPkg
            returnToSukunHome()
        }
        pendingBlockRunnable = runnable
        // Short 180ms delay lets transient gesture animations / IME / Recents settle without flickering
        mainHandler.postDelayed(runnable, 180L)
    }

    private fun handleGestureAction(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED ||
            event.packageName?.toString() != packageName
        ) {
            return
        }
        val description = event.contentDescription?.toString()
            ?: event.source?.contentDescription?.toString()
            ?: return
        when (description) {
            getString(R.string.lock_layout_description) -> lockScreen()
            getString(R.string.recents_layout_description) -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        }
    }

    private fun returnToSukunHome() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastReturnHomeAtMs < 1200L) return
        lastReturnHomeAtMs = now
        if (isSukunDefault(applicationContext)) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            try {
                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
                startActivity(intent)
            } catch (_: Exception) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
    }

    private fun lockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }

    private fun shouldBlockPackage(packageName: String, event: AccessibilityEvent): Boolean {
        if (!prefs.isFocusModeActive() || packageName.isBlank()) return false
        // Only evaluate blocking on window-state changes so continuous content/animation events
        // (status bar updates, gesture bar / Recents transitions, keyboards) never trigger loops.
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return false
        }
        if (packageName == SYSTEM_UI_PACKAGE) {
            val className = event.className?.toString().orEmpty()
            // Match only actual notification shade / quick settings panels — never generic FrameLayout
            // (which matches volume slider, screenshot preview, power menu, and gesture bar ripples).
            val isNotificationShade = className.contains("NotificationShade", ignoreCase = true) ||
                className.contains("NotificationPanel", ignoreCase = true) ||
                className.contains("ShadeWindow", ignoreCase = true) ||
                className.contains("StatusBarWindow", ignoreCase = true) ||
                className.contains("QuickSettings", ignoreCase = true)
            return isNotificationShade && !prefs.canOpenNotificationsInFocusMode()
        }
        val allowed = focusModeAllowedPackages()
        if (packageName in allowed) {
            return false
        }
        return true
    }

    private fun updateNotificationShadeState(packageName: String, eventType: Int) {
        if (!prefs.isFocusModeActive()) {
            notificationShadeActive = false
            return
        }
        when {
            packageName == SYSTEM_UI_PACKAGE && eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                notificationShadeActive = true
            }

            packageName == BuildConfig.APPLICATION_ID || packageName == ANDROID_PACKAGE -> {
                notificationShadeActive = false
                lastBlockedPackage = null
            }
        }
    }

    private fun focusModeAllowedPackages(): Set<String> {
        val key = focusAllowedPackagesKey()
        val cached = focusAllowedPackages
        if (cached != null && focusAllowedPackagesKey == key) return cached
        val resolved = applicationContext.getFocusModeAllowedPackages(prefs)
        focusAllowedPackagesKey = key
        focusAllowedPackages = resolved
        return resolved
    }

    private fun focusAllowedPackagesKey(): String {
        val count = prefs.homeAppsNum
        val builder = StringBuilder()
        builder.append(count)
        for (location in 1..count) {
            builder.append('\n').append(prefs.getAppPackage(location))
        }
        builder.append('\n').append(prefs.clockAppPackage)
        builder.append('\n').append(prefs.calendarAppPackage)
        return builder.toString()
    }

    private fun registerActionReceiver() {
        if (actionReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_LOCK_SCREEN)
            addAction(ACTION_SHOW_RECENTS)
            addAction(ACTION_EXPAND_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(actionReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(actionReceiver, filter)
        }
        actionReceiverRegistered = true
    }

    private fun unregisterActionReceiver() {
        if (!actionReceiverRegistered) return
        try {
            unregisterReceiver(actionReceiver)
        } catch (_: Exception) {
        }
        actionReceiverRegistered = false
    }

    companion object {
        private const val ANDROID_PACKAGE = "android"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        const val ACTION_LOCK_SCREEN = "${BuildConfig.APPLICATION_ID}.ACTION_LOCK_SCREEN"
        const val ACTION_SHOW_RECENTS = "${BuildConfig.APPLICATION_ID}.ACTION_SHOW_RECENTS"
        const val ACTION_EXPAND_NOTIFICATIONS = "${BuildConfig.APPLICATION_ID}.ACTION_EXPAND_NOTIFICATIONS"

        fun lockScreen(context: Context) {
            context.sendBroadcast(
                Intent(ACTION_LOCK_SCREEN)
                    .setPackage(context.packageName)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            )
        }

        fun showRecents(context: Context) {
            context.sendBroadcast(
                Intent(ACTION_SHOW_RECENTS)
                    .setPackage(context.packageName)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            )
        }

        fun expandNotifications(context: Context) {
            context.sendBroadcast(
                Intent(ACTION_EXPAND_NOTIFICATIONS)
                    .setPackage(context.packageName)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            )
        }
    }
}
