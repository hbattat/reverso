package com.antigravity.flipvideo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

class OverlayController private constructor(
    private val appContext: Context,
    private val cropPreferences: CropPreferences
) {

    private var onSurfaceChanged: ((Surface?) -> Unit)? = null
    private var onStopSessionRequested: (() -> Unit)? = null
    private val onSwitchAppRequested: () -> Unit = {
        ProjectionPermissionActivity.launch(appContext)
    }

    private data class OverlayHost(
        val context: Context,
        val windowManager: WindowManager,
        val windowType: Int
    )

    private data class DisplayMetricsSnapshot(
        val width: Int,
        val height: Int,
        val statusBarTopInsetPx: Int
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideMenuRunnable = Runnable {
        isMenuOpen = false
        syncOverlays()
    }

    var currentSurface: Surface? = null
        private set

    private var capturedWidth: Int = 0
    private var capturedHeight: Int = 0
    private var pendingSurfaceTexture: SurfaceTexture? = null

    private var activeWindowType: Int? = null
    private var lastHandledHudNonce: Long = -1L
    private var isMenuOpen: Boolean = false
    private var lastMirrorCropMode: CropMode? = null

    private var mirrorContainer: FrameLayout? = null
    private var mirrorTextureView: TextureView? = null
    private var mirrorBoundaryFlashView: CropBoundaryFlashView? = null
    private var mirrorParams: WindowManager.LayoutParams? = null
    private var mirrorWindowManager: WindowManager? = null

    private var adjusterContainer: FrameLayout? = null
    private var adjusterView: CropBandAdjusterView? = null
    private var adjusterWindowManager: WindowManager? = null

    private var menuContainer: LinearLayout? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var menuWindowManager: WindowManager? = null
    private var menuFlipBtn: TextView? = null
    private var menuChipFull: TextView? = null
    private var menuChip169: TextView? = null
    private var menuChipBand: TextView? = null
    private var menuEditBandBtn: TextView? = null

    private var edgeCapsuleContainer: LinearLayout? = null
    private var edgeCapsuleFlipZone: TextView? = null
    private var edgeCapsuleDivider: View? = null
    private var edgeCapsuleMenuZone: TextView? = null
    private var edgeCapsuleParams: WindowManager.LayoutParams? = null
    private var edgeCapsuleWindowManager: WindowManager? = null
    private var edgeCapsuleLongPressRunnable: Runnable? = null

    private val stateListener: () -> Unit = {
        syncOverlays()
    }

    init {
        OverlaySessionState.setCropMode(cropPreferences.cropMode)
        OverlaySessionState.setAccessibilityConnected(FlipAccessibilityService.instance != null)
        lastHandledHudNonce = OverlaySessionState.hudRevealNonce
        OverlaySessionState.addListener(stateListener)
    }

    fun bindProjectionCallbacks(
        onSurfaceChanged: ((Surface?) -> Unit)?,
        onStopSessionRequested: (() -> Unit)?
    ) {
        this.onSurfaceChanged = onSurfaceChanged
        this.onStopSessionRequested = onStopSessionRequested
        if (onSurfaceChanged != null && currentSurface != null) {
            onSurfaceChanged.invoke(currentSurface)
        }
    }

    fun setCapturedSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        Log.i(TAG, "Captured size changed: ${width}x${height}")
        capturedWidth = width
        capturedHeight = height
        pendingSurfaceTexture?.setDefaultBufferSize(width, height)
        applyTransform()
    }

    fun onDisplayConfigurationChanged() {
        updateMirrorLayout()
        clampEdgeCapsuleInsideScreen()
        updateMenuLayoutPosition()
        adjusterView?.invalidate()
    }

    fun syncOverlays() {
        if (!OverlaySessionState.isSessionActive) {
            capturedWidth = 0
            capturedHeight = 0
        }
        val hasSystemShortcut = FlipAccessibilityService.hasSystemAccessibilityShortcut(appContext)
        val canShowIdleTab = OverlayVisibilityDecider.shouldShowIdleEdgeTab(
            isSessionActive = OverlaySessionState.isSessionActive,
            isAccessibilityConnected = OverlaySessionState.isAccessibilityConnected,
            isMainActivityInForeground = OverlaySessionState.isMainActivityInForeground,
            hasSystemShortcut = hasSystemShortcut,
            showIdleEdgeTabPref = cropPreferences.showIdleEdgeTab
        )

        if (!OverlaySessionState.isSessionActive && !canShowIdleTab) {
            destroyAllOverlays()
            return
        }

        val host = resolveHost()
        if (host == null) {
            destroyAllOverlays()
            return
        }

        // If Accessibility connected or disconnected mid-session, migrate windows cleanly.
        if (activeWindowType != null && activeWindowType != host.windowType) {
            detachMirrorWindow()
            detachAdjusterWindow()
            detachMenuWindow()
            detachEdgeCapsuleWindow()
        }
        activeWindowType = host.windowType

        val canShowControls =
            OverlaySessionState.isSessionActive &&
                !OverlaySessionState.isMainActivityInForeground &&
                !OverlaySessionState.isAdjustingCrop &&
                OverlaySessionState.isTargetVisible

        if (canShowControls && OverlaySessionState.hudRevealNonce != lastHandledHudNonce) {
            lastHandledHudNonce = OverlaySessionState.hudRevealNonce
            isMenuOpen = true
            resetMenuAutoHideTimer(MENU_INITIAL_AUTO_HIDE_MS)
        }

        if (!canShowControls && isMenuOpen) {
            cancelMenuAutoHideTimer()
            isMenuOpen = false
        }

        var zOrderControlsDirty = false

        val shouldShowMirror = OverlaySessionState.shouldShowMirrorOverlay()
        if (shouldShowMirror) {
            if (mirrorContainer == null) {
                attachMirrorWindow(host)
                zOrderControlsDirty = true
            } else {
                updateMirrorLayout()
            }
        } else {
            detachMirrorWindow()
        }

        val shouldShowAdjuster =
            OverlaySessionState.isSessionActive &&
                OverlaySessionState.isAdjustingCrop &&
                OverlaySessionState.cropMode == CropMode.CUSTOM_BAND &&
                !OverlaySessionState.isMainActivityInForeground &&
                OverlaySessionState.isTargetVisible
        if (shouldShowAdjuster) {
            if (adjusterContainer == null) {
                attachAdjusterWindow(host)
            } else {
                adjusterView?.invalidate()
            }
        } else {
            detachAdjusterWindow()
        }

        val snapshot = getDisplayMetrics(host.windowManager)
        val currentBand = computeCurrentBand(snapshot)
        val activeCapsule = OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
            isSessionActive = OverlaySessionState.isSessionActive,
            isMainActivityInForeground = OverlaySessionState.isMainActivityInForeground,
            isAdjustingCrop = OverlaySessionState.isAdjustingCrop,
            isTargetVisible = OverlaySessionState.isTargetVisible,
            hasSystemShortcut = hasSystemShortcut,
            shouldShowMirror = shouldShowMirror,
            bandTopPx = currentBand.topPx,
            bandBottomPx = currentBand.bottomPx,
            displayHeight = snapshot.height
        )

        val shouldShowCapsule = activeCapsule || (canShowControls && isMenuOpen) || canShowIdleTab
        if (shouldShowCapsule) {
            if (edgeCapsuleContainer == null) {
                attachEdgeCapsuleWindow(host)
            } else {
                if (zOrderControlsDirty) {
                    reattachEdgeCapsuleOnTop(host)
                }
                updateEdgeCapsuleUi()
            }
        } else {
            detachEdgeCapsuleWindow()
        }

        val shouldShowMenu = canShowControls && isMenuOpen
        if (shouldShowMenu) {
            if (menuContainer == null) {
                attachMenuWindow(host)
            } else {
                if (zOrderControlsDirty) {
                    reattachMenuOnTop(host)
                }
                updateMenuLayoutPosition()
                updateMenuUi()
            }
        } else {
            detachMenuWindow()
        }
    }

    fun destroyAllOverlays() {
        cancelMenuAutoHideTimer()
        isMenuOpen = false
        detachAdjusterWindow()
        detachMenuWindow()
        detachEdgeCapsuleWindow()
        detachMirrorWindow()
        activeWindowType = null
    }

    fun release() {
        OverlaySessionState.removeListener(stateListener)
        destroyAllOverlays()
    }

    private fun openMenuTemporarily() {
        isMenuOpen = true
        resetMenuAutoHideTimer(MENU_AUTO_HIDE_MS)
        syncOverlays()
    }

    private fun closeMenu() {
        cancelMenuAutoHideTimer()
        isMenuOpen = false
        syncOverlays()
    }

    private fun resetMenuAutoHideTimer(delayMs: Long = MENU_AUTO_HIDE_MS) {
        mainHandler.removeCallbacks(hideMenuRunnable)
        mainHandler.postDelayed(hideMenuRunnable, delayMs)
    }

    private fun cancelMenuAutoHideTimer() {
        mainHandler.removeCallbacks(hideMenuRunnable)
    }

    private fun resolveHost(): OverlayHost? {
        val a11yService = FlipAccessibilityService.instance
        if (a11yService != null) {
            val wm = a11yService.getSystemService(WindowManager::class.java)
            if (wm != null) {
                return OverlayHost(
                    context = a11yService,
                    windowManager = wm,
                    windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                )
            }
        }

        if (Settings.canDrawOverlays(appContext)) {
            val wm = appContext.getSystemService(WindowManager::class.java)
            if (wm != null) {
                return OverlayHost(
                    context = appContext,
                    windowManager = wm,
                    windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                )
            }
        }

        return null
    }

    private fun getDisplayMetrics(wm: WindowManager): DisplayMetricsSnapshot {
        val metrics = wm.maximumWindowMetrics
        val bounds = metrics.bounds
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
        )
        return DisplayMetricsSnapshot(
            width = bounds.width().coerceAtLeast(1),
            height = bounds.height().coerceAtLeast(1),
            statusBarTopInsetPx = insets.top.coerceAtLeast(0)
        )
    }

    private fun computeCurrentBand(snapshot: DisplayMetricsSnapshot): CropBandPx {
        return MirrorTransformCalculator.computeCropBandPx(
            mode = OverlaySessionState.cropMode,
            displayWidth = snapshot.width,
            displayHeight = snapshot.height,
            statusBarTopInsetPx = snapshot.statusBarTopInsetPx,
            customTopFraction = cropPreferences.customTopFraction,
            customBottomFraction = cropPreferences.customBottomFraction,
            minBandHeightPx = dpToPx(80).coerceAtLeast(120)
        )
    }

    private fun attachMirrorWindow(host: OverlayHost) {
        val snapshot = getDisplayMetrics(host.windowManager)
        val band = computeCurrentBand(snapshot)
        val windowConfig = computeMirrorWindowConfig(host.windowType)

        val container = FrameLayout(host.context).apply {
            setBackgroundColor(Color.BLACK)
            alpha = 1.0f
            clipChildren = true
            clipToPadding = true
            if (!windowConfig.isTouchPassthrough) {
                setOnClickListener {
                    if (isMenuOpen) closeMenu() else openMenuTemporarily()
                }
            }
        }

        val textureView = TextureView(host.context).apply {
            layoutParams = FrameLayout.LayoutParams(snapshot.width, snapshot.height)
            translationY = -band.topPx.toFloat()
            isOpaque = false
            alpha = 1.0f
        }
        container.addView(textureView)

        val flashView = CropBoundaryFlashView(host.context).apply {
            alpha = 0f
        }
        container.addView(
            flashView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        container.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            textureView.translationX = -loc[0].toFloat()
            textureView.translationY = -loc[1].toFloat()
        }

        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(
                surfaceTexture: SurfaceTexture,
                width: Int,
                height: Int
            ) {
                pendingSurfaceTexture = surfaceTexture
                val cw = if (capturedWidth > 0) capturedWidth else snapshot.width
                val ch = if (capturedHeight > 0) capturedHeight else snapshot.height
                surfaceTexture.setDefaultBufferSize(cw, ch)

                currentSurface?.release()
                val surface = Surface(surfaceTexture)
                currentSurface = surface
                Log.i(TAG, "Mirror SurfaceTexture available buffer=${cw}x${ch}")
                applyTransform()
                onSurfaceChanged?.invoke(surface)
            }

            override fun onSurfaceTextureSizeChanged(
                surfaceTexture: SurfaceTexture,
                width: Int,
                height: Int
            ) {
                pendingSurfaceTexture = surfaceTexture
                applyTransform()
            }

            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                onSurfaceChanged?.invoke(null)
                currentSurface?.release()
                currentSurface = null
                pendingSurfaceTexture = null
                return true
            }

            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
        }

        val params = WindowManager.LayoutParams(
            snapshot.width,
            band.heightPx,
            0,
            band.topPx,
            host.windowType,
            windowConfig.flags,
            windowConfig.pixelFormat
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = windowConfig.alpha
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }

        mirrorContainer = container
        mirrorTextureView = textureView
        mirrorBoundaryFlashView = flashView
        mirrorParams = params
        mirrorWindowManager = host.windowManager

        try {
            Log.i(
                TAG,
                "Attaching mirror overlay windowType=${host.windowType} format=${params.format} touchPassthrough=${windowConfig.isTouchPassthrough} band=${band.topPx}..${band.bottomPx} size=${snapshot.width}x${snapshot.height}"
            )
            host.windowManager.addView(container, params)
            applyTransform()
            lastMirrorCropMode = OverlaySessionState.cropMode
            flashCropBoundariesIfCropped()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach mirror overlay", t)
            detachMirrorWindow()
        }
    }

    private fun updateMirrorLayout() {
        val container = mirrorContainer ?: return
        val textureView = mirrorTextureView ?: return
        val params = mirrorParams ?: return
        val wm = mirrorWindowManager ?: return

        val snapshot = getDisplayMetrics(wm)
        val band = computeCurrentBand(snapshot)

        params.width = snapshot.width
        params.height = band.heightPx
        params.x = 0
        params.y = band.topPx
        params.format = PixelFormat.OPAQUE
        params.alpha = 1.0f

        val texParams = textureView.layoutParams
        if (texParams.width != snapshot.width || texParams.height != snapshot.height) {
            texParams.width = snapshot.width
            texParams.height = snapshot.height
            textureView.layoutParams = texParams
        }
        textureView.translationY = -band.topPx.toFloat()

        try {
            wm.updateViewLayout(container, params)
        } catch (_: IllegalArgumentException) {
            // View not attached
        }
        applyTransform()
        mirrorBoundaryFlashView?.invalidate()

        val activeMode = OverlaySessionState.cropMode
        if (lastMirrorCropMode != activeMode) {
            lastMirrorCropMode = activeMode
            flashCropBoundariesIfCropped()
        }
    }

    private fun flashCropBoundariesIfCropped() {
        val flashView = mirrorBoundaryFlashView ?: return
        flashView.animate().cancel()
        if (OverlaySessionState.cropMode != CropMode.FULL_SCREEN && !OverlaySessionState.isAdjustingCrop) {
            flashView.invalidate()
            flashView.alpha = 0.95f
            flashView.animate()
                .alpha(0f)
                .setStartDelay(350L)
                .setDuration(500L)
                .start()
        } else {
            flashView.alpha = 0f
        }
    }

    private fun detachMirrorWindow() {
        if (mirrorContainer != null || currentSurface != null) {
            Log.i(TAG, "Detaching mirror overlay")
        }
        mirrorBoundaryFlashView?.animate()?.cancel()
        lastMirrorCropMode = null

        // Detach VirtualDisplay surface BEFORE releasing Surface.
        if (currentSurface != null) {
            onSurfaceChanged?.invoke(null)
            currentSurface?.release()
            currentSurface = null
        }
        pendingSurfaceTexture = null

        val container = mirrorContainer
        val wm = mirrorWindowManager
        if (container != null && wm != null) {
            try {
                wm.removeViewImmediate(container)
            } catch (_: Throwable) {
                // Ignore if already removed
            }
        }
        mirrorContainer = null
        mirrorTextureView = null
        mirrorBoundaryFlashView = null
        mirrorParams = null
        mirrorWindowManager = null
    }

    private fun applyTransform() {
        val textureView = mirrorTextureView ?: return
        val wm = mirrorWindowManager ?: return
        val snapshot = getDisplayMetrics(wm)
        val cw = if (capturedWidth > 0) capturedWidth else snapshot.width
        val ch = if (capturedHeight > 0) capturedHeight else snapshot.height

        val sf = MirrorTransformCalculator.computeHorizontalFlipScale(
            viewWidth = snapshot.width,
            viewHeight = snapshot.height,
            capturedWidth = cw,
            capturedHeight = ch
        )
        val matrix = Matrix().apply {
            setScale(sf.scaleX, sf.scaleY, sf.pivotX, sf.pivotY)
        }
        textureView.setTransform(matrix)
    }

    private fun attachAdjusterWindow(host: OverlayHost) {
        val snapshot = getDisplayMetrics(host.windowManager)
        val container = FrameLayout(host.context)

        val adjuster = CropBandAdjusterView(
            context = host.context,
            getDisplayMetrics = { getDisplayMetrics(host.windowManager) },
            cropPreferences = cropPreferences,
            onBandChanged = { updateMirrorLayout() }
        )
        container.addView(
            adjuster,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val instructionPill = TextView(host.context).apply {
            text = host.context.getString(R.string.adjuster_instruction)
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(14), dpToPx(8), dpToPx(14), dpToPx(8))
            background = roundedRectDrawable(
                fillColor = Color.parseColor("#E60F1626"),
                strokeColor = Color.parseColor("#263554"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(16).toFloat()
            )
        }
        container.addView(
            instructionPill,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = snapshot.statusBarTopInsetPx + dpToPx(14)
            }
        )

        val bottomBar = LinearLayout(host.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedRectDrawable(
                fillColor = Color.parseColor("#EB0F1626"),
                strokeColor = Color.parseColor("#263554"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(24).toFloat()
            )
            setPadding(dpToPx(8), dpToPx(6), dpToPx(8), dpToPx(6))
            elevation = dpToPx(8).toFloat()
        }

        val chipGap = dpToPx(5)
        val applyPreset = { aspectW: Int, aspectH: Int ->
            val current = getDisplayMetrics(host.windowManager)
            val fractions = MirrorTransformCalculator.computeCenteredAspectBandFractions(
                displayWidth = current.width,
                displayHeight = current.height,
                aspectWidth = aspectW,
                aspectHeight = aspectH
            )
            cropPreferences.setCustomBandFractions(fractions.topFraction, fractions.bottomFraction)
            adjuster.invalidate()
            updateMirrorLayout()
        }
        val preset16x9 = createSmallChip(host.context, host.context.getString(R.string.adjuster_preset_169)) {
            applyPreset(16, 9)
        }
        val preset4x5 = createSmallChip(host.context, host.context.getString(R.string.adjuster_preset_45)) {
            applyPreset(4, 5)
        }
        val preset1x1 = createSmallChip(host.context, host.context.getString(R.string.adjuster_preset_11)) {
            applyPreset(1, 1)
        }
        val resetBtn = createSmallChip(host.context, host.context.getString(R.string.adjuster_reset)) {
            cropPreferences.setCustomBandFractions(
                CropPreferences.DEFAULT_TOP_FRACTION,
                CropPreferences.DEFAULT_BOTTOM_FRACTION
            )
            adjuster.invalidate()
            updateMirrorLayout()
        }
        val doneBtn = TextView(host.context).apply {
            text = host.context.getString(R.string.adjuster_done)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6))
            background = roundedRectDrawable(
                fillColor = Color.parseColor("#0891B2"),
                strokeColor = Color.parseColor("#22D3EE"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(16).toFloat()
            )
            setOnClickListener {
                OverlaySessionState.setAdjustingCrop(false)
                OverlaySessionState.requestHudReveal()
            }
        }

        bottomBar.addView(preset16x9, marginRightParams(chipGap))
        bottomBar.addView(preset4x5, marginRightParams(chipGap))
        bottomBar.addView(preset1x1, marginRightParams(chipGap))
        bottomBar.addView(resetBtn, marginRightParams(chipGap))
        bottomBar.addView(doneBtn)

        val barParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            bottomMargin = dpToPx(44)
        }
        container.addView(bottomBar, barParams)

        val params = WindowManager.LayoutParams(
            snapshot.width,
            snapshot.height,
            0,
            0,
            host.windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }

        adjusterContainer = container
        adjusterView = adjuster
        adjusterWindowManager = host.windowManager

        try {
            host.windowManager.addView(container, params)
        } catch (_: Throwable) {
            detachAdjusterWindow()
        }
    }

    private fun detachAdjusterWindow() {
        val container = adjusterContainer
        val wm = adjusterWindowManager
        if (container != null && wm != null) {
            try {
                wm.removeViewImmediate(container)
            } catch (_: Throwable) {
                // Ignore
            }
        }
        adjusterContainer = null
        adjusterView = null
        adjusterWindowManager = null
    }

    private fun computeMenuPosition(snapshot: DisplayMetricsSnapshot): Triple<Int, Int, Int> {
        val capsuleY = edgeCapsuleParams?.y ?: if (cropPreferences.edgeTabY != CropPreferences.UNSET_COORD) {
            cropPreferences.edgeTabY
        } else {
            (snapshot.height * 0.46f).roundToInt()
        }
        val dockRight = cropPreferences.edgeTabSideRight
        val gravity = Gravity.TOP or (if (dockRight) Gravity.END else Gravity.START)
        val xOffset = dpToPx(60)
        val minY = snapshot.statusBarTopInsetPx + dpToPx(8)
        val maxY = (snapshot.height - dpToPx(296)).coerceAtLeast(minY)
        val yOffset = (capsuleY - dpToPx(24)).coerceIn(minY, maxY)
        return Triple(gravity, xOffset, yOffset)
    }

    private fun attachMenuWindow(host: OverlayHost) {
        val snapshot = getDisplayMetrics(host.windowManager)
        val (menuGravity, xOffset, yOffset) = computeMenuPosition(snapshot)

        val card = LinearLayout(host.context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedRectDrawable(
                fillColor = Color.parseColor("#F50F1626"),
                strokeColor = Color.parseColor("#263554"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(18).toFloat()
            )
            setPadding(dpToPx(10), dpToPx(10), dpToPx(10), dpToPx(10))
            elevation = dpToPx(10).toFloat()
        }

        val brandRow = LinearLayout(host.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(2), 0, dpToPx(2), dpToPx(8))
        }
        brandRow.addView(
            BrandLogoMarkView(host.context),
            LinearLayout.LayoutParams(dpToPx(20), dpToPx(20)).apply {
                marginEnd = dpToPx(6)
            }
        )
        brandRow.addView(
            TextView(host.context).apply {
                text = host.context.getString(R.string.overlay_menu_header)
                setTextColor(Color.parseColor("#F8FAFC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        card.addView(brandRow)

        val flipBtn = TextView(host.context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(12), dpToPx(9), dpToPx(12), dpToPx(9))
            setOnClickListener {
                OverlaySessionState.setFlipEnabled(!OverlaySessionState.isFlipEnabled)
                resetMenuAutoHideTimer()
            }
        }
        card.addView(
            flipBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val framingHeader = TextView(host.context).apply {
            text = host.context.getString(R.string.overlay_framing_header)
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(2), dpToPx(10), 0, dpToPx(4))
        }
        card.addView(framingHeader)

        val chipFull = createMenuModeRow(host.context, host.context.getString(R.string.overlay_mode_full)) {
            selectCropModeFromMenu(CropMode.FULL_SCREEN)
        }
        val chip169 = createMenuModeRow(host.context, host.context.getString(R.string.overlay_mode_169)) {
            selectCropModeFromMenu(CropMode.TOP_PLAYER_16_9)
        }

        val rowGap = dpToPx(5)
        card.addView(chipFull, fullWidthMarginBottom(rowGap))
        card.addView(chip169, fullWidthMarginBottom(rowGap))

        val bandRow = LinearLayout(host.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val chipBand = createMenuModeRow(host.context, host.context.getString(R.string.overlay_mode_band)) {
            if (OverlaySessionState.cropMode == CropMode.CUSTOM_BAND) {
                openAdjusterFromMenu()
            } else {
                selectCropModeFromMenu(CropMode.CUSTOM_BAND)
            }
        }
        val editBandBtn = createSmallChip(host.context, "✎") {
            openAdjusterFromMenu()
        }
        bandRow.addView(
            chipBand,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        bandRow.addView(
            editBandBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dpToPx(6)
            }
        )
        card.addView(bandRow)

        val actionRow = LinearLayout(host.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpToPx(10), 0, 0)
        }
        val switchBtn = TextView(host.context).apply {
            text = host.context.getString(R.string.overlay_switch_app)
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(10), dpToPx(7), dpToPx(10), dpToPx(7))
            background = roundedRectDrawable(
                fillColor = Color.parseColor("#151F34"),
                strokeColor = Color.parseColor("#263554"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(12).toFloat()
            )
            setOnClickListener {
                cancelMenuAutoHideTimer()
                isMenuOpen = false
                onSwitchAppRequested()
            }
        }
        val stopBtn = TextView(host.context).apply {
            text = host.context.getString(R.string.overlay_stop)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(12), dpToPx(7), dpToPx(12), dpToPx(7))
            background = roundedRectDrawable(
                fillColor = Color.parseColor("#991B1B"),
                strokeColor = Color.parseColor("#EF4444"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(12).toFloat()
            )
            setOnClickListener {
                cancelMenuAutoHideTimer()
                isMenuOpen = false
                onStopSessionRequested?.invoke()
            }
        }
        actionRow.addView(
            switchBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        actionRow.addView(
            stopBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dpToPx(6)
            }
        )
        card.addView(actionRow)

        val params = WindowManager.LayoutParams(
            dpToPx(204),
            WindowManager.LayoutParams.WRAP_CONTENT,
            xOffset,
            yOffset,
            host.windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = menuGravity
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        menuContainer = card
        menuParams = params
        menuWindowManager = host.windowManager
        menuFlipBtn = flipBtn
        menuChipFull = chipFull
        menuChip169 = chip169
        menuChipBand = chipBand
        menuEditBandBtn = editBandBtn

        try {
            Log.i(TAG, "Attaching thumb-height popover menu at y=$yOffset")
            card.alpha = 0f
            host.windowManager.addView(card, params)
            updateMenuUi()
            card.animate().alpha(1f).setDuration(160L).start()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach popover menu", t)
            detachMenuWindow()
        }
    }

    private fun openAdjusterFromMenu() {
        cancelMenuAutoHideTimer()
        isMenuOpen = false
        cropPreferences.cropMode = CropMode.CUSTOM_BAND
        OverlaySessionState.setCropMode(CropMode.CUSTOM_BAND)
        OverlaySessionState.setFlipEnabled(true)
        OverlaySessionState.setAdjustingCrop(true)
    }

    private fun updateMenuLayoutPosition() {
        val card = menuContainer ?: return
        val params = menuParams ?: return
        val wm = menuWindowManager ?: return
        val snapshot = getDisplayMetrics(wm)
        val (menuGravity, xOffset, yOffset) = computeMenuPosition(snapshot)
        params.gravity = menuGravity
        params.x = xOffset
        params.y = yOffset
        try {
            wm.updateViewLayout(card, params)
        } catch (_: IllegalArgumentException) {
            // Ignore
        }
    }

    private fun reattachMenuOnTop(host: OverlayHost) {
        val card = menuContainer ?: return
        val params = menuParams ?: return
        val oldWm = menuWindowManager
        if (oldWm != null) {
            try {
                oldWm.removeViewImmediate(card)
            } catch (_: Throwable) {
                // Ignore
            }
        }
        menuWindowManager = host.windowManager
        try {
            host.windowManager.addView(card, params)
        } catch (_: Throwable) {
            detachMenuWindow()
        }
    }

    private fun detachMenuWindow() {
        val card = menuContainer
        val wm = menuWindowManager
        if (card != null && wm != null) {
            Log.i(TAG, "Detaching popover menu")
            card.animate().cancel()
            try {
                wm.removeViewImmediate(card)
            } catch (_: Throwable) {
                // Ignore
            }
        }
        menuContainer = null
        menuParams = null
        menuWindowManager = null
        menuFlipBtn = null
        menuChipFull = null
        menuChip169 = null
        menuChipBand = null
        menuEditBandBtn = null
    }

    private fun selectCropModeFromMenu(mode: CropMode) {
        cropPreferences.cropMode = mode
        OverlaySessionState.setCropMode(mode)
        OverlaySessionState.setFlipEnabled(true)
        if (mode != CropMode.CUSTOM_BAND) {
            OverlaySessionState.setAdjustingCrop(false)
        }
        resetMenuAutoHideTimer()
        updateMenuUi()
    }

    private fun updateMenuUi() {
        val flipBtn = menuFlipBtn ?: return
        val flipped = OverlaySessionState.isFlipEnabled
        flipBtn.text = appContext.getString(
            if (flipped) R.string.overlay_unmirror_on else R.string.overlay_original_view
        )
        flipBtn.setTextColor(Color.WHITE)
        flipBtn.background = roundedRectDrawable(
            fillColor = if (flipped) Color.parseColor("#0891B2") else Color.parseColor("#334155"),
            strokeColor = if (flipped) Color.parseColor("#22D3EE") else Color.parseColor("#475569"),
            strokeWidthPx = dpToPx(1),
            radiusPx = dpToPx(12).toFloat()
        )

        val activeMode = OverlaySessionState.cropMode
        styleChip(menuChipFull, activeMode == CropMode.FULL_SCREEN)
        styleChip(menuChip169, activeMode == CropMode.TOP_PLAYER_16_9)
        styleChip(menuChipBand, activeMode == CropMode.CUSTOM_BAND)

        menuEditBandBtn?.let { editBtn ->
            styleChip(editBtn, OverlaySessionState.isAdjustingCrop)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachEdgeCapsuleWindow(host: OverlayHost) {
        val snapshot = getDisplayMetrics(host.windowManager)
        val capsuleW = dpToPx(44)
        val bezelInset = dpToPx(8)

        val capsuleRoot = LinearLayout(host.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            elevation = dpToPx(8).toFloat()
        }

        val flipZone = TextView(host.context).apply {
            text = "⇄"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(capsuleW, dpToPx(42))
        }

        val divider = View(host.context).apply {
            setBackgroundColor(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dpToPx(1)
            )
        }

        val menuZone = TextView(host.context).apply {
            text = "⋯"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(capsuleW, dpToPx(30))
        }

        capsuleRoot.addView(flipZone)
        capsuleRoot.addView(divider)
        capsuleRoot.addView(menuZone)

        val estimatedH = dpToPx(74)
        val initialX = if (cropPreferences.edgeTabSideRight) {
            (snapshot.width - capsuleW - bezelInset).coerceAtLeast(0)
        } else {
            bezelInset.coerceAtMost((snapshot.width - capsuleW).coerceAtLeast(0))
        }
        val initialY = if (cropPreferences.edgeTabY != CropPreferences.UNSET_COORD) {
            cropPreferences.edgeTabY.coerceIn(0, (snapshot.height - estimatedH).coerceAtLeast(0))
        } else {
            (snapshot.height * 0.46f)
                .roundToInt()
                .coerceIn(0, (snapshot.height - estimatedH).coerceAtLeast(0))
        }

        val params = WindowManager.LayoutParams(
            capsuleW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            initialX,
            initialY,
            host.windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val touchSlop = ViewConfiguration.get(host.context).scaledTouchSlop
        var startRawX = 0f
        var startRawY = 0f
        var startWinX = 0
        var startWinY = 0
        var isDragging = false
        var longPressTriggered = false

        val cancelLongPress = {
            edgeCapsuleLongPressRunnable?.let { mainHandler.removeCallbacks(it) }
            edgeCapsuleLongPressRunnable = null
        }

        val attachZoneTouch: (View, Boolean) -> Unit = { zoneView, isFlipZone ->
            zoneView.setOnTouchListener { _, event ->
                val currentParams = edgeCapsuleParams ?: return@setOnTouchListener false
                val wm = edgeCapsuleWindowManager ?: return@setOnTouchListener false
                val rootH = capsuleRoot.height.coerceAtLeast(dpToPx(44))

                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startRawX = event.rawX
                        startRawY = event.rawY
                        startWinX = currentParams.x
                        startWinY = currentParams.y
                        isDragging = false
                        longPressTriggered = false
                        cancelLongPress()

                        if (isFlipZone && OverlaySessionState.isSessionActive) {
                            val runnable = Runnable {
                                if (!isDragging && edgeCapsuleContainer === capsuleRoot) {
                                    longPressTriggered = true
                                    capsuleRoot.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    if (isMenuOpen) closeMenu() else openMenuTemporarily()
                                }
                            }
                            edgeCapsuleLongPressRunnable = runnable
                            mainHandler.postDelayed(runnable, EDGE_CAPSULE_LONG_PRESS_MS)
                        }
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - startRawX
                        val dy = event.rawY - startRawY
                        if (!longPressTriggered && !isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                            isDragging = true
                            cancelLongPress()
                            if (isMenuOpen) {
                                cancelMenuAutoHideTimer()
                                isMenuOpen = false
                                detachMenuWindow()
                            }
                            capsuleRoot.alpha = 0.95f
                        }
                        if (isDragging) {
                            val cur = getDisplayMetrics(wm)
                            currentParams.x = (startWinX + dx.roundToInt())
                                .coerceIn(0, (cur.width - capsuleW).coerceAtLeast(0))
                            currentParams.y = (startWinY + dy.roundToInt())
                                .coerceIn(0, (cur.height - rootH).coerceAtLeast(0))
                            try {
                                wm.updateViewLayout(capsuleRoot, currentParams)
                            } catch (_: IllegalArgumentException) {
                                // Ignore
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_UP -> {
                        cancelLongPress()
                        if (isDragging) {
                            val cur = getDisplayMetrics(wm)
                            val dockRight = (currentParams.x + capsuleW / 2) >= cur.width / 2
                            currentParams.x = if (dockRight) {
                                (cur.width - capsuleW - bezelInset).coerceAtLeast(0)
                            } else {
                                bezelInset.coerceAtMost((cur.width - capsuleW).coerceAtLeast(0))
                            }
                            cropPreferences.setEdgeTabPosition(dockRight, currentParams.y)
                            updateEdgeCapsuleUi()
                            try {
                                wm.updateViewLayout(capsuleRoot, currentParams)
                            } catch (_: IllegalArgumentException) {
                                // Ignore
                            }
                        } else if (!longPressTriggered) {
                            if (isFlipZone) {
                                if (!OverlaySessionState.isSessionActive) {
                                    ProjectionPermissionActivity.launch(appContext)
                                } else {
                                    capsuleRoot.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    OverlaySessionState.setFlipEnabled(!OverlaySessionState.isFlipEnabled)
                                }
                            } else {
                                if (isMenuOpen) closeMenu() else openMenuTemporarily()
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        cancelLongPress()
                        updateEdgeCapsuleUi()
                        true
                    }

                    else -> false
                }
            }
        }

        attachZoneTouch(flipZone, true)
        attachZoneTouch(menuZone, false)

        edgeCapsuleContainer = capsuleRoot
        edgeCapsuleFlipZone = flipZone
        edgeCapsuleDivider = divider
        edgeCapsuleMenuZone = menuZone
        edgeCapsuleParams = params
        edgeCapsuleWindowManager = host.windowManager
        updateEdgeCapsuleUi()

        try {
            Log.i(
                TAG,
                "Attaching edge capsule sideRight=${cropPreferences.edgeTabSideRight} y=$initialY"
            )
            host.windowManager.addView(capsuleRoot, params)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach edge capsule", t)
            detachEdgeCapsuleWindow()
        }
    }

    private fun updateEdgeCapsuleUi() {
        val capsuleRoot = edgeCapsuleContainer ?: return
        val flipZone = edgeCapsuleFlipZone ?: return
        val divider = edgeCapsuleDivider ?: return
        val menuZone = edgeCapsuleMenuZone ?: return

        val active = OverlaySessionState.isSessionActive
        val flipped = OverlaySessionState.isFlipEnabled
        val inactiveStroke = (1.5f * appContext.resources.displayMetrics.density)
            .roundToInt()
            .coerceAtLeast(1)

        divider.visibility = if (active) View.VISIBLE else View.GONE
        menuZone.visibility = if (active) View.VISIBLE else View.GONE
        menuZone.text = if (isMenuOpen) "✕" else "⋯"

        if (active && flipped) {
            capsuleRoot.alpha = 0.92f
            flipZone.setTextColor(Color.WHITE)
            capsuleRoot.background = roundedRectDrawable(
                fillColor = Color.parseColor("#EB0F1626"),
                strokeColor = Color.parseColor("#22D3EE"),
                strokeWidthPx = dpToPx(2),
                radiusPx = dpToPx(22).toFloat()
            )
        } else if (active) {
            capsuleRoot.alpha = 0.80f
            flipZone.setTextColor(Color.parseColor("#CBD5E1"))
            capsuleRoot.background = roundedRectDrawable(
                fillColor = Color.parseColor("#D9151F34"),
                strokeColor = Color.parseColor("#64748B"),
                strokeWidthPx = inactiveStroke,
                radiusPx = dpToPx(22).toFloat()
            )
        } else {
            capsuleRoot.alpha = 0.55f
            flipZone.setTextColor(Color.WHITE)
            capsuleRoot.background = roundedRectDrawable(
                fillColor = Color.parseColor("#D90F1626"),
                strokeColor = Color.parseColor("#263554"),
                strokeWidthPx = inactiveStroke,
                radiusPx = dpToPx(22).toFloat()
            )
        }
    }

    private fun reattachEdgeCapsuleOnTop(host: OverlayHost) {
        val capsule = edgeCapsuleContainer ?: return
        val params = edgeCapsuleParams ?: return
        val oldWm = edgeCapsuleWindowManager
        if (oldWm != null) {
            try {
                oldWm.removeViewImmediate(capsule)
            } catch (_: Throwable) {
                // Ignore
            }
        }
        edgeCapsuleWindowManager = host.windowManager
        try {
            host.windowManager.addView(capsule, params)
        } catch (_: Throwable) {
            detachEdgeCapsuleWindow()
        }
    }

    private fun detachEdgeCapsuleWindow() {
        edgeCapsuleLongPressRunnable?.let { mainHandler.removeCallbacks(it) }
        edgeCapsuleLongPressRunnable = null
        val capsule = edgeCapsuleContainer
        val wm = edgeCapsuleWindowManager
        if (capsule != null && wm != null) {
            Log.i(TAG, "Detaching edge capsule")
            try {
                wm.removeViewImmediate(capsule)
            } catch (_: Throwable) {
                // Ignore
            }
        }
        edgeCapsuleContainer = null
        edgeCapsuleFlipZone = null
        edgeCapsuleDivider = null
        edgeCapsuleMenuZone = null
        edgeCapsuleParams = null
        edgeCapsuleWindowManager = null
    }

    private fun clampEdgeCapsuleInsideScreen() {
        val capsule = edgeCapsuleContainer ?: return
        val params = edgeCapsuleParams ?: return
        val wm = edgeCapsuleWindowManager ?: return
        val snapshot = getDisplayMetrics(wm)
        val capsuleW = dpToPx(44)
        val capsuleH = capsule.height.coerceAtLeast(dpToPx(74))
        val bezelInset = dpToPx(8)
        params.x = if (cropPreferences.edgeTabSideRight) {
            (snapshot.width - capsuleW - bezelInset).coerceAtLeast(0)
        } else {
            bezelInset.coerceAtMost((snapshot.width - capsuleW).coerceAtLeast(0))
        }
        params.y = params.y.coerceIn(0, (snapshot.height - capsuleH).coerceAtLeast(0))
        try {
            wm.updateViewLayout(capsule, params)
        } catch (_: IllegalArgumentException) {
            // Ignore
        }
    }

    private fun styleChip(chip: TextView?, selected: Boolean) {
        chip ?: return
        chip.setTextColor(if (selected) Color.WHITE else Color.parseColor("#CBD5E1"))
        chip.background = roundedRectDrawable(
            fillColor = if (selected) Color.parseColor("#0891B2") else Color.parseColor("#151F34"),
            strokeColor = if (selected) Color.parseColor("#22D3EE") else Color.parseColor("#263554"),
            strokeWidthPx = dpToPx(1),
            radiusPx = dpToPx(12).toFloat()
        )
    }

    private fun createMenuModeRow(
        context: Context,
        label: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(10), dpToPx(7), dpToPx(10), dpToPx(7))
            background = roundedRectDrawable(
                fillColor = Color.parseColor("#151F34"),
                strokeColor = Color.parseColor("#263554"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(12).toFloat()
            )
            setOnClickListener { onClick() }
        }
    }

    private fun createSmallChip(
        context: Context,
        label: String,
        fillColor: Int = Color.parseColor("#151F34"),
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(9), dpToPx(6), dpToPx(9), dpToPx(6))
            background = roundedRectDrawable(
                fillColor = fillColor,
                strokeColor = Color.parseColor("#263554"),
                strokeWidthPx = dpToPx(1),
                radiusPx = dpToPx(12).toFloat()
            )
            setOnClickListener { onClick() }
        }
    }

    private fun fullWidthMarginBottom(marginPx: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = marginPx
        }
    }

    private fun marginRightParams(marginPx: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = marginPx
        }
    }

    private fun roundedRectDrawable(
        fillColor: Int,
        strokeColor: Int,
        strokeWidthPx: Int,
        radiusPx: Float
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            setStroke(strokeWidthPx, strokeColor)
            cornerRadius = radiusPx
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            appContext.resources.displayMetrics
        ).roundToInt()
    }

    private class CropBoundaryFlashView(context: Context) : View(context) {

        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
            style = Paint.Style.STROKE
            strokeWidth = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                2.5f,
                context.resources.displayMetrics
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val inset = linePaint.strokeWidth / 2f
            canvas.drawLine(0f, inset, w, inset, linePaint)
            canvas.drawLine(0f, (h - inset).coerceAtLeast(inset), w, (h - inset).coerceAtLeast(inset), linePaint)
        }
    }

    private class CropBandAdjusterView(
        context: Context,
        private val getDisplayMetrics: () -> DisplayMetricsSnapshot,
        private val cropPreferences: CropPreferences,
        private val onBandChanged: () -> Unit
    ) : View(context) {

        private enum class DragTarget {
            NONE, TOP, BOTTOM, MOVE_BOTH
        }

        private val maskPaint = Paint().apply {
            color = Color.parseColor("#88000000")
            style = Paint.Style.FILL
        }

        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
            style = Paint.Style.STROKE
            strokeWidth = dp(2f)
        }

        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
            style = Paint.Style.FILL
        }

        private val handleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#070B14")
            textSize = dp(11f)
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        private val topHandleLabel = context.getString(R.string.adjuster_top_handle)
        private val bottomHandleLabel = context.getString(R.string.adjuster_bottom_handle)

        private val handleRect = RectF()
        private var dragTarget = DragTarget.NONE
        private var lastTouchY = 0f
        private var currentTopPx = 0
        private var currentBottomPx = 0

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val snapshot = getDisplayMetrics()
            val band = MirrorTransformCalculator.computeCropBandPx(
                mode = CropMode.CUSTOM_BAND,
                displayWidth = snapshot.width,
                displayHeight = snapshot.height,
                statusBarTopInsetPx = snapshot.statusBarTopInsetPx,
                customTopFraction = cropPreferences.customTopFraction,
                customBottomFraction = cropPreferences.customBottomFraction,
                minBandHeightPx = dp(80f).roundToInt().coerceAtLeast(120)
            )
            currentTopPx = band.topPx
            currentBottomPx = band.bottomPx

            val w = width.toFloat()
            val h = height.toFloat()

            canvas.drawRect(0f, 0f, w, band.topPx.toFloat(), maskPaint)
            canvas.drawRect(0f, band.bottomPx.toFloat(), w, h, maskPaint)

            canvas.drawLine(0f, band.topPx.toFloat(), w, band.topPx.toFloat(), linePaint)
            canvas.drawLine(0f, band.bottomPx.toFloat(), w, band.bottomPx.toFloat(), linePaint)

            drawHandle(canvas, w / 2f, band.topPx.toFloat(), topHandleLabel)
            drawHandle(canvas, w / 2f, band.bottomPx.toFloat(), bottomHandleLabel)
        }

        private fun drawHandle(canvas: Canvas, centerX: Float, centerY: Float, label: String) {
            val halfW = dp(48f)
            val halfH = dp(13f)
            val clampedY = centerY.coerceIn(halfH + dp(4f), (height - halfH - dp(4f)).coerceAtLeast(halfH))
            handleRect.set(centerX - halfW, clampedY - halfH, centerX + halfW, clampedY + halfH)
            canvas.drawRoundRect(handleRect, dp(13f), dp(13f), handlePaint)
            val textY = clampedY - (handleTextPaint.descent() + handleTextPaint.ascent()) / 2f
            canvas.drawText(label, centerX, textY, handleTextPaint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val snapshot = getDisplayMetrics()
            val displayH = snapshot.height.coerceAtLeast(1)
            val minBandPx = dp(80f).roundToInt().coerceIn(120, displayH)
            val grabRadius = dp(44f)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val y = event.y
                    val distTop = abs(y - currentTopPx)
                    val distBottom = abs(y - currentBottomPx)
                    dragTarget = when {
                        distTop <= grabRadius && distTop <= distBottom -> DragTarget.TOP
                        distBottom <= grabRadius -> DragTarget.BOTTOM
                        y > currentTopPx && y < currentBottomPx -> DragTarget.MOVE_BOTH
                        distTop < distBottom -> DragTarget.TOP
                        else -> DragTarget.BOTTOM
                    }
                    lastTouchY = y
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dy = (event.y - lastTouchY).roundToInt()
                    lastTouchY = event.y
                    if (dy == 0) return true

                    var newTop = currentTopPx
                    var newBottom = currentBottomPx
                    when (dragTarget) {
                        DragTarget.TOP -> {
                            newTop = (currentTopPx + dy).coerceIn(0, (currentBottomPx - minBandPx).coerceAtLeast(0))
                        }

                        DragTarget.BOTTOM -> {
                            newBottom = (currentBottomPx + dy).coerceIn(
                                (currentTopPx + minBandPx).coerceAtMost(displayH),
                                displayH
                            )
                        }

                        DragTarget.MOVE_BOTH -> {
                            val heightPx = (currentBottomPx - currentTopPx).coerceAtLeast(minBandPx)
                            newTop = (currentTopPx + dy).coerceIn(0, (displayH - heightPx).coerceAtLeast(0))
                            newBottom = newTop + heightPx
                        }

                        DragTarget.NONE -> return false
                    }

                    cropPreferences.setCustomBandFractions(
                        topFraction = newTop.toFloat() / displayH.toFloat(),
                        bottomFraction = newBottom.toFloat() / displayH.toFloat()
                    )
                    invalidate()
                    onBandChanged()
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragTarget = DragTarget.NONE
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun dp(value: Float): Float {
            return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                resources.displayMetrics
            )
        }
    }

    internal data class MirrorWindowConfig(
        val flags: Int,
        val pixelFormat: Int,
        val alpha: Float,
        val isTouchPassthrough: Boolean
    )

    companion object {
        private const val TAG = "FlipVideo"
        private const val MENU_INITIAL_AUTO_HIDE_MS = 3500L
        private const val MENU_AUTO_HIDE_MS = 4500L
        private const val EDGE_CAPSULE_LONG_PRESS_MS = 380L

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: OverlayController? = null

        internal fun computeMirrorWindowConfig(windowType: Int): MirrorWindowConfig {
            val isTrustedAccessibilityOverlay =
                windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            val flags = if (isTrustedAccessibilityOverlay) {
                baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                baseFlags
            }
            return MirrorWindowConfig(
                flags = flags,
                pixelFormat = PixelFormat.OPAQUE,
                alpha = 1.0f,
                isTouchPassthrough = isTrustedAccessibilityOverlay
            )
        }

        fun getOrCreate(context: Context): OverlayController {
            return instance ?: synchronized(this) {
                instance ?: OverlayController(
                    appContext = context.applicationContext,
                    cropPreferences = CropPreferences(context.applicationContext)
                ).also { instance = it }
            }
        }
    }
}
