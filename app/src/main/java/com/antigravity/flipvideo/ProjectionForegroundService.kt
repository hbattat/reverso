package com.antigravity.flipvideo

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.WindowManager

class ProjectionForegroundService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaProjection: MediaProjection? = null
    private var activeCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var overlayController: OverlayController? = null
    private var lastNotifiedActiveState: Boolean? = null
    private var lastNotifiedFlipState: Boolean? = null
    private var lastNotifiedTargetVisible: Boolean? = null

    private val stateObserver: () -> Unit = {
        val active = OverlaySessionState.isSessionActive
        val flipped = OverlaySessionState.isFlipEnabled
        val targetVisible = OverlaySessionState.isTargetVisible
        val notifChanged = lastNotifiedActiveState != active || lastNotifiedFlipState != flipped
        val tileChanged = notifChanged || lastNotifiedTargetVisible != targetVisible
        if (active && notifChanged) {
            updateNotification()
        }
        if (tileChanged) {
            lastNotifiedActiveState = active
            lastNotifiedFlipState = flipped
            lastNotifiedTargetVisible = targetVisible
            FlipTileService.requestSync(applicationContext)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        OverlaySessionState.addListener(stateObserver)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SESSION -> {
                // Start foreground IMMEDIATELY with mediaProjection type before getting MediaProjection.
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    teardownAndStopSelf()
                    return START_NOT_STICKY
                }

                startProjectionSession(resultCode, resultData)
            }

            ACTION_TOGGLE_FLIP -> {
                if (OverlaySessionState.isSessionActive) {
                    OverlaySessionState.setFlipEnabled(!OverlaySessionState.isFlipEnabled)
                    updateNotification()
                }
            }

            ACTION_STOP_SESSION -> {
                teardownAndStopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.onDisplayConfigurationChanged()
    }

    override fun onDestroy() {
        OverlaySessionState.removeListener(stateObserver)
        stopActiveProjectionOnly()
        overlayController?.bindProjectionCallbacks(null, null)
        overlayController = null
        lastNotifiedActiveState = null
        lastNotifiedFlipState = null
        lastNotifiedTargetVisible = null
        OverlaySessionState.resetSession()
        FlipTileService.requestSync(applicationContext)
        super.onDestroy()
    }

    private fun startProjectionSession(resultCode: Int, resultData: Intent) {
        stopActiveProjectionOnly()

        val controller = OverlayController.getOrCreate(applicationContext).also {
            overlayController = it
            it.bindProjectionCallbacks(
                onSurfaceChanged = { surface ->
                    try {
                        virtualDisplay?.setSurface(surface)
                    } catch (_: Throwable) {
                        // VirtualDisplay may be tearing down
                    }
                },
                onStopSessionRequested = {
                    teardownAndStopSelf()
                }
            )
        }

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = projectionManager?.getMediaProjection(resultCode, resultData)
        if (projection == null) {
            Log.e(TAG, "getMediaProjection returned null")
            teardownAndStopSelf()
            return
        }
        mediaProjection = projection

        val densityDpi = resources.displayMetrics.densityDpi
        val bounds = getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds
        val initW = bounds?.width()?.coerceAtLeast(1) ?: resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val initH = bounds?.height()?.coerceAtLeast(1) ?: resources.displayMetrics.heightPixels.coerceAtLeast(1)
        Log.i(TAG, "Starting MediaProjection session initSize=${initW}x${initH} densityDpi=$densityDpi")

        val callback = object : MediaProjection.Callback() {
            override fun onCapturedContentResize(width: Int, height: Int) {
                if (width <= 0 || height <= 0) return
                Log.i(TAG, "onCapturedContentResize ${width}x${height}")
                try {
                    virtualDisplay?.resize(width, height, resources.displayMetrics.densityDpi)
                } catch (_: Throwable) {
                    // Ignore if already released
                }
                controller.setCapturedSize(width, height)
            }

            override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
                Log.i(TAG, "onCapturedContentVisibilityChanged isVisible=$isVisible")
                OverlaySessionState.setTargetVisible(isVisible)
            }

            override fun onStop() {
                Log.i(TAG, "MediaProjection.Callback.onStop")
                if (this@ProjectionForegroundService.mediaProjection === projection) {
                    teardownAndStopSelf()
                }
            }
        }
        activeCallback = callback

        // Update session state BEFORE registerCallback/createVirtualDisplay so immediate OS visibility callbacks win.
        OverlaySessionState.updateSession(
            active = true,
            flipEnabled = true,
            targetVisible = true,
            adjustingCrop = false
        )

        // Mandatory on API 34+: registerCallback MUST precede createVirtualDisplay.
        projection.registerCallback(callback, mainHandler)

        virtualDisplay = projection.createVirtualDisplay(
            VIRTUAL_DISPLAY_NAME,
            initW,
            initH,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            controller.currentSurface,
            null,
            mainHandler
        )

        updateNotification()
    }

    private fun stopActiveProjectionOnly() {
        val currentDisplay = virtualDisplay
        virtualDisplay = null
        if (currentDisplay != null) {
            try {
                currentDisplay.setSurface(null)
            } catch (_: Throwable) {
                // Ignore
            }
            try {
                currentDisplay.release()
            } catch (_: Throwable) {
                // Ignore
            }
        }

        val currentProjection = mediaProjection
        val currentCallback = activeCallback
        mediaProjection = null
        activeCallback = null
        if (currentProjection != null) {
            if (currentCallback != null) {
                try {
                    currentProjection.unregisterCallback(currentCallback)
                } catch (_: Throwable) {
                    // Ignore
                }
            }
            try {
                currentProjection.stop()
            } catch (_: Throwable) {
                // Ignore
            }
        }
    }

    private fun teardownAndStopSelf() {
        stopActiveProjectionOnly()
        overlayController?.bindProjectionCallbacks(null, null)
        lastNotifiedActiveState = null
        lastNotifiedFlipState = null
        lastNotifiedTargetVisible = null
        OverlaySessionState.resetSession()
        FlipTileService.requestSync(applicationContext)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        lastNotifiedActiveState = OverlaySessionState.isSessionActive
        lastNotifiedFlipState = OverlaySessionState.isFlipEnabled
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ProjectionForegroundService::class.java).setAction(ACTION_TOGGLE_FLIP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val switchIntent = PendingIntent.getActivity(
            this,
            12,
            Intent(this, ProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            13,
            Intent(this, ProjectionForegroundService::class.java).setAction(ACTION_STOP_SESSION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val flipTitle = getString(
            if (OverlaySessionState.isFlipEnabled) R.string.notif_title_active else R.string.notif_title_paused
        )
        val toggleLabel = getString(
            if (OverlaySessionState.isFlipEnabled) R.string.notif_action_pause else R.string.notif_action_resume
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_flip)
            .setContentTitle(flipTitle)
            .setContentText(getString(R.string.notif_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(Notification.Action.Builder(null, toggleLabel, toggleIntent).build())
            .addAction(
                Notification.Action.Builder(null, getString(R.string.notif_action_switch), switchIntent).build()
            )
            .addAction(
                Notification.Action.Builder(null, getString(R.string.notif_action_stop), stopIntent).build()
            )
            .build()
    }

    companion object {
        private const val TAG = "FlipVideo"
        private const val CHANNEL_ID = "flip_video_session"
        private const val NOTIFICATION_ID = 4041
        private const val VIRTUAL_DISPLAY_NAME = "FlipVideoCapture"

        const val ACTION_START_SESSION = "com.antigravity.flipvideo.ACTION_START_SESSION"
        const val ACTION_TOGGLE_FLIP = "com.antigravity.flipvideo.ACTION_TOGGLE_FLIP"
        const val ACTION_STOP_SESSION = "com.antigravity.flipvideo.ACTION_STOP_SESSION"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        fun startSession(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ProjectionForegroundService::class.java).apply {
                action = ACTION_START_SESSION
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            context.startForegroundService(intent)
        }

        fun toggleFlip(context: Context) {
            if (!OverlaySessionState.isSessionActive) return
            try {
                context.startService(
                    Intent(context, ProjectionForegroundService::class.java)
                        .setAction(ACTION_TOGGLE_FLIP)
                )
            } catch (_: Throwable) {
                OverlaySessionState.setFlipEnabled(!OverlaySessionState.isFlipEnabled)
            }
        }

        fun stopSession(context: Context) {
            try {
                context.startService(
                    Intent(context, ProjectionForegroundService::class.java)
                        .setAction(ACTION_STOP_SESSION)
                )
            } catch (_: Throwable) {
                OverlaySessionState.resetSession()
            }
        }
    }
}
