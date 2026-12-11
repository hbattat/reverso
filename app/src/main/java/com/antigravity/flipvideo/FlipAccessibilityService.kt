package com.antigravity.flipvideo

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class FlipAccessibilityService : AccessibilityService() {

    private var accessibilityButtonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "FlipAccessibilityService connected")

        val controller = OverlayController.getOrCreate(applicationContext)
        OverlaySessionState.setAccessibilityConnected(true)
        controller.syncOverlays()

        registerAccessibilityButton()
        FlipTileService.requestSync(applicationContext)
    }

    private fun registerAccessibilityButton() {
        val controller = accessibilityButtonController
        val existing = accessibilityButtonCallback
        if (existing != null) {
            try {
                controller.unregisterAccessibilityButtonCallback(existing)
            } catch (_: Throwable) {
                // Ignore
            }
        }

        val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                val active = OverlaySessionState.isSessionActive
                val targetVisible = OverlaySessionState.isTargetVisible
                Log.i(
                    TAG,
                    "Accessibility button clicked (isSessionActive=$active, isTargetVisible=$targetVisible)"
                )
                if (OverlayVisibilityDecider.shouldPromptAppPickerOnTrigger(active, targetVisible)) {
                    ProjectionPermissionActivity.launch(this@FlipAccessibilityService)
                } else {
                    OverlaySessionState.setFlipEnabled(!OverlaySessionState.isFlipEnabled)
                }
            }
        }
        accessibilityButtonCallback = callback
        try {
            controller.registerAccessibilityButtonCallback(callback)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to register AccessibilityButtonCallback", t)
        }
    }

    private fun unregisterAccessibilityButton() {
        val callback = accessibilityButtonCallback ?: return
        accessibilityButtonCallback = null
        try {
            accessibilityButtonController.unregisterAccessibilityButtonCallback(callback)
        } catch (_: Throwable) {
            // Ignore
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Unused: FlipVideo only uses AccessibilityService for trusted TYPE_ACCESSIBILITY_OVERLAY windows.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onUnbind(intent: Intent?): Boolean {
        unregisterAccessibilityButton()
        if (instance === this) {
            instance = null
            OverlaySessionState.setAccessibilityConnected(false)
        }
        FlipTileService.requestSync(applicationContext)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        unregisterAccessibilityButton()
        if (instance === this) {
            instance = null
            OverlaySessionState.setAccessibilityConnected(false)
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FlipVideo"
        private const val ACCESSIBILITY_BUTTON_TARGETS = "accessibility_button_targets"

        @Volatile
        var instance: FlipAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            return isComponentListedInSetting(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }

        fun hasSystemAccessibilityShortcut(context: Context): Boolean {
            return isComponentListedInSetting(context, ACCESSIBILITY_BUTTON_TARGETS)
        }

        private fun isComponentListedInSetting(context: Context, settingKey: String): Boolean {
            val raw = Settings.Secure.getString(context.contentResolver, settingKey)
            val component = ComponentName(context, FlipAccessibilityService::class.java)
            return isComponentInColonSeparatedList(
                rawSetting = raw,
                fullComponentName = component.flattenToString(),
                shortComponentName = component.flattenToShortString()
            )
        }

        internal fun isComponentInColonSeparatedList(
            rawSetting: String?,
            fullComponentName: String,
            shortComponentName: String
        ): Boolean {
            if (rawSetting.isNullOrBlank()) return false
            return rawSetting.split(':').any { entry ->
                entry.equals(fullComponentName, ignoreCase = true) ||
                    entry.equals(shortComponentName, ignoreCase = true)
            }
        }
    }
}
