package com.antigravity.flipvideo

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet

object OverlaySessionState {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    @Volatile
    var isSessionActive: Boolean = false
        private set

    @Volatile
    var isFlipEnabled: Boolean = true
        private set

    @Volatile
    var isTargetVisible: Boolean = false
        private set

    @Volatile
    var isMainActivityInForeground: Boolean = false
        private set

    @Volatile
    var cropMode: CropMode = CropMode.FULL_SCREEN
        private set

    @Volatile
    var isAdjustingCrop: Boolean = false
        private set

    @Volatile
    var isAccessibilityConnected: Boolean = false
        private set

    @Volatile
    var hudRevealNonce: Long = 0L
        private set

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun shouldShowMirrorOverlay(): Boolean {
        return isSessionActive &&
            isFlipEnabled &&
            isTargetVisible &&
            !isMainActivityInForeground
    }

    fun updateSession(
        active: Boolean = isSessionActive,
        flipEnabled: Boolean = isFlipEnabled,
        targetVisible: Boolean = isTargetVisible,
        adjustingCrop: Boolean = isAdjustingCrop
    ) {
        isSessionActive = active
        isFlipEnabled = flipEnabled
        isTargetVisible = targetVisible
        isAdjustingCrop = adjustingCrop
        if (active) {
            hudRevealNonce += 1L
        }
        notifyListeners()
    }

    fun requestHudReveal() {
        hudRevealNonce += 1L
        notifyListeners()
    }

    fun setMainActivityForeground(inForeground: Boolean) {
        if (isMainActivityInForeground != inForeground) {
            isMainActivityInForeground = inForeground
            notifyListeners()
        }
    }

    fun setCropMode(mode: CropMode) {
        if (cropMode != mode) {
            cropMode = mode
            notifyListeners()
        }
    }

    fun setAdjustingCrop(adjusting: Boolean) {
        if (isAdjustingCrop != adjusting) {
            isAdjustingCrop = adjusting
            notifyListeners()
        }
    }

    fun setTargetVisible(visible: Boolean) {
        if (isTargetVisible != visible) {
            isTargetVisible = visible
            notifyListeners()
        }
    }

    fun setFlipEnabled(enabled: Boolean) {
        if (isFlipEnabled != enabled) {
            isFlipEnabled = enabled
            notifyListeners()
        }
    }

    fun setAccessibilityConnected(connected: Boolean) {
        if (isAccessibilityConnected != connected) {
            isAccessibilityConnected = connected
            notifyListeners()
        }
    }

    fun resetSession() {
        isSessionActive = false
        isFlipEnabled = true
        isTargetVisible = false
        isAdjustingCrop = false
        notifyListeners()
    }

    fun notifyListeners() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it.invoke() }
        } else {
            mainHandler.post {
                listeners.forEach { it.invoke() }
            }
        }
    }
}
