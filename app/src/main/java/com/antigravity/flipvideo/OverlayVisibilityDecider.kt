package com.antigravity.flipvideo

import kotlin.math.roundToInt

object OverlayVisibilityDecider {

    fun shouldPromptAppPickerOnTrigger(
        isSessionActive: Boolean,
        isTargetVisible: Boolean
    ): Boolean {
        return !isSessionActive || !isTargetVisible
    }

    fun mirrorCoversMiddleBezel(
        shouldShowMirror: Boolean,
        bandTopPx: Int,
        bandBottomPx: Int,
        displayHeight: Int
    ): Boolean {
        if (!shouldShowMirror || displayHeight <= 0) return false
        val minBottom = (displayHeight * 0.42f).roundToInt()
        val maxTop = (displayHeight * 0.65f).roundToInt()
        return bandBottomPx >= minBottom && bandTopPx <= maxTop
    }

    fun shouldShowActiveEdgeCapsule(
        isSessionActive: Boolean,
        isMainActivityInForeground: Boolean,
        isAdjustingCrop: Boolean,
        isTargetVisible: Boolean,
        hasSystemShortcut: Boolean,
        shouldShowMirror: Boolean,
        bandTopPx: Int,
        bandBottomPx: Int,
        displayHeight: Int
    ): Boolean {
        if (!isSessionActive || isMainActivityInForeground || isAdjustingCrop || !isTargetVisible) {
            return false
        }
        return !hasSystemShortcut ||
            mirrorCoversMiddleBezel(shouldShowMirror, bandTopPx, bandBottomPx, displayHeight)
    }

    fun shouldShowIdleEdgeTab(
        isSessionActive: Boolean,
        isAccessibilityConnected: Boolean,
        isMainActivityInForeground: Boolean,
        hasSystemShortcut: Boolean,
        showIdleEdgeTabPref: Boolean
    ): Boolean {
        return !isSessionActive &&
            isAccessibilityConnected &&
            !isMainActivityInForeground &&
            !hasSystemShortcut &&
            showIdleEdgeTabPref
    }
}
