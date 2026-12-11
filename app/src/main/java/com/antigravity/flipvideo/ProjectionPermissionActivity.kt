package com.antigravity.flipvideo

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast

class ProjectionPermissionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val hasOverlayHost =
            FlipAccessibilityService.isEnabled(this) || Settings.canDrawOverlays(this)
        if (!hasOverlayHost) {
            Toast.makeText(
                this,
                R.string.toast_enable_overlay_first,
                Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
            finish()
            return
        }

        // Collapse crop adjuster if open so system screen-share picker receives touches cleanly.
        OverlaySessionState.setAdjustingCrop(false)

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        if (projectionManager == null) {
            Toast.makeText(this, R.string.toast_projection_unavailable, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val config = MediaProjectionConfig.createConfigForUserChoice()
        val captureIntent = projectionManager.createScreenCaptureIntent(config)
        Log.i(TAG, "Launching system MediaProjection single-app picker")
        @Suppress("DEPRECATION")
        startActivityForResult(captureIntent, REQUEST_CODE_MEDIA_PROJECTION)
    }

    @Deprecated("Required for android.app.Activity screen capture flow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_MEDIA_PROJECTION) {
            Log.i(TAG, "MediaProjection picker resultCode=$resultCode hasData=${data != null}")
            if (resultCode == RESULT_OK && data != null) {
                ProjectionForegroundService.startSession(this, resultCode, data)
            }
        }
        finish()
    }

    companion object {
        private const val TAG = "FlipVideo"
        private const val REQUEST_CODE_MEDIA_PROJECTION = 1001

        fun launch(fallbackContext: Context) {
            val launchContext = FlipAccessibilityService.instance ?: fallbackContext
            val intent = Intent(launchContext, ProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            Log.i(TAG, "Starting ProjectionPermissionActivity from ${launchContext.javaClass.simpleName}")
            launchContext.startActivity(intent)
        }
    }
}
