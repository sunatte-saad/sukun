package sukun.minimalist.app.launcher.com.helper

import android.content.pm.LauncherApps
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class PinItemActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Set window to be transparent
        window.setBackgroundDrawable(null)

        val launcherApps = getSystemService(LauncherApps::class.java)
        val pinItemRequest = launcherApps?.getPinItemRequest(intent)

        if (pinItemRequest != null) {
            handleRequestType(pinItemRequest)
        } else {
            showToast("Invalid pin request")
            finish()
        }
    }

    private fun handleRequestType(pinItemRequest: LauncherApps.PinItemRequest) {
        when (pinItemRequest.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT ->
                handleShortcutRequest(pinItemRequest)

            LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> {
                showToast("Widgets are not supported")
                finish()
            }

            else -> {
                showToast("Unknown action not supported")
                finish()
            }
        }
    }

    private fun handleShortcutRequest(pinItemRequest: LauncherApps.PinItemRequest) {
        val shortcutInfo = pinItemRequest.shortcutInfo
        if (shortcutInfo == null) {
            showToast("Invalid shortcut info")
            finish()
            return
        }
        val label = shortcutInfo.shortLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: shortcutInfo.longLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: shortcutInfo.`package`

        AlertDialog.Builder(this)
            .setTitle("Pin shortcut")
            .setMessage("Add \"$label\" shortcut?")
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val success = try {
                    pinItemRequest.accept()
                } catch (_: Exception) {
                    false
                }
                val message = when (success) {
                    true -> "Shortcut pinned successfully"
                    false -> "Failed to pin shortcut"
                }
                showToast(message)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener {
                if (!isFinishing) finish()
            }
            .show()
    }
}