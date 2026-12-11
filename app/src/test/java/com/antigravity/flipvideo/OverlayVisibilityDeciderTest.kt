package com.antigravity.flipvideo

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverlayVisibilityDeciderTest {

    @Test
    fun shouldPromptAppPickerWhenIdleOrTargetNotVisible() {
        assertTrue(
            OverlayVisibilityDecider.shouldPromptAppPickerOnTrigger(
                isSessionActive = false,
                isTargetVisible = false
            )
        )
        assertTrue(
            OverlayVisibilityDecider.shouldPromptAppPickerOnTrigger(
                isSessionActive = true,
                isTargetVisible = false
            )
        )
        assertFalse(
            OverlayVisibilityDecider.shouldPromptAppPickerOnTrigger(
                isSessionActive = true,
                isTargetVisible = true
            )
        )
    }

    @Test
    fun activeEdgeCapsuleRespectsShortcutOcclusionAndOverlayState() {
        // Flipped Full Screen covers middle bezel -> show capsule even with system shortcut
        assertTrue(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = false,
                isTargetVisible = true,
                hasSystemShortcut = true,
                shouldShowMirror = true,
                bandTopPx = 0,
                bandBottomPx = 2424,
                displayHeight = 2424
            )
        )

        // Flipped Feed Band covering middle bezel (364..2044) -> show capsule
        assertTrue(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = false,
                isTargetVisible = true,
                hasSystemShortcut = true,
                shouldShowMirror = true,
                bandTopPx = 364,
                bandBottomPx = 2044,
                displayHeight = 2424
            )
        )

        // Flipped Top 16:9 (173..781 on 2424) leaves system shortcut uncovered -> hide capsule when shortcut exists
        assertFalse(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = false,
                isTargetVisible = true,
                hasSystemShortcut = true,
                shouldShowMirror = true,
                bandTopPx = 173,
                bandBottomPx = 781,
                displayHeight = 2424
            )
        )
        assertTrue(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = false,
                isTargetVisible = true,
                hasSystemShortcut = false,
                shouldShowMirror = true,
                bandTopPx = 173,
                bandBottomPx = 781,
                displayHeight = 2424
            )
        )

        // Paused session -> hide capsule if system shortcut is enabled, show if disabled
        assertFalse(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = false,
                isTargetVisible = true,
                hasSystemShortcut = true,
                shouldShowMirror = false,
                bandTopPx = 0,
                bandBottomPx = 2424,
                displayHeight = 2424
            )
        )
        assertTrue(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = false,
                isTargetVisible = true,
                hasSystemShortcut = false,
                shouldShowMirror = false,
                bandTopPx = 0,
                bandBottomPx = 2424,
                displayHeight = 2424
            )
        )

        // Adjusting crop or MainActivity in foreground -> always hidden
        assertFalse(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = true,
                isTargetVisible = true,
                hasSystemShortcut = false,
                shouldShowMirror = true,
                bandTopPx = 0,
                bandBottomPx = 2424,
                displayHeight = 2424
            )
        )
        assertFalse(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = true,
                isAdjustingCrop = false,
                isTargetVisible = true,
                hasSystemShortcut = false,
                shouldShowMirror = true,
                bandTopPx = 0,
                bandBottomPx = 2424,
                displayHeight = 2424
            )
        )
    }

    @Test
    fun idleEdgeTabOnlyShowsWhenExplicitlyEnabledWithoutSystemShortcut() {
        assertTrue(
            OverlayVisibilityDecider.shouldShowIdleEdgeTab(
                isSessionActive = false,
                isAccessibilityConnected = true,
                isMainActivityInForeground = false,
                hasSystemShortcut = false,
                showIdleEdgeTabPref = true
            )
        )
        assertFalse(
            OverlayVisibilityDecider.shouldShowIdleEdgeTab(
                isSessionActive = false,
                isAccessibilityConnected = true,
                isMainActivityInForeground = false,
                hasSystemShortcut = false,
                showIdleEdgeTabPref = false
            )
        )
        assertFalse(
            OverlayVisibilityDecider.shouldShowIdleEdgeTab(
                isSessionActive = false,
                isAccessibilityConnected = true,
                isMainActivityInForeground = false,
                hasSystemShortcut = true,
                showIdleEdgeTabPref = true
            )
        )
        assertFalse(
            OverlayVisibilityDecider.shouldShowIdleEdgeTab(
                isSessionActive = true,
                isAccessibilityConnected = true,
                isMainActivityInForeground = false,
                hasSystemShortcut = false,
                showIdleEdgeTabPref = true
            )
        )
        assertFalse(
            OverlayVisibilityDecider.shouldShowIdleEdgeTab(
                isSessionActive = false,
                isAccessibilityConnected = true,
                isMainActivityInForeground = true,
                hasSystemShortcut = false,
                showIdleEdgeTabPref = true
            )
        )
        assertFalse(
            OverlayVisibilityDecider.shouldShowIdleEdgeTab(
                isSessionActive = false,
                isAccessibilityConnected = false,
                isMainActivityInForeground = false,
                hasSystemShortcut = false,
                showIdleEdgeTabPref = true
            )
        )
    }

    @Test
    fun bezelOcclusionRespectsExactBoundariesAndMirrorState() {
        assertFalse(
            OverlayVisibilityDecider.mirrorCoversMiddleBezel(
                shouldShowMirror = false,
                bandTopPx = 0,
                bandBottomPx = 2400,
                displayHeight = 2400
            )
        )
        assertFalse(
            OverlayVisibilityDecider.mirrorCoversMiddleBezel(
                shouldShowMirror = true,
                bandTopPx = 0,
                bandBottomPx = 1000,
                displayHeight = 0
            )
        )
        // Top band stopping just above 42% (0.42 * 1000 = 420)
        assertFalse(
            OverlayVisibilityDecider.mirrorCoversMiddleBezel(
                shouldShowMirror = true,
                bandTopPx = 0,
                bandBottomPx = 419,
                displayHeight = 1000
            )
        )
        assertTrue(
            OverlayVisibilityDecider.mirrorCoversMiddleBezel(
                shouldShowMirror = true,
                bandTopPx = 0,
                bandBottomPx = 420,
                displayHeight = 1000
            )
        )
        // Bottom band starting just below 65% (0.65 * 1000 = 650)
        assertFalse(
            OverlayVisibilityDecider.mirrorCoversMiddleBezel(
                shouldShowMirror = true,
                bandTopPx = 651,
                bandBottomPx = 1000,
                displayHeight = 1000
            )
        )
        assertTrue(
            OverlayVisibilityDecider.mirrorCoversMiddleBezel(
                shouldShowMirror = true,
                bandTopPx = 650,
                bandBottomPx = 1000,
                displayHeight = 1000
            )
        )
        // Target invisible always hides active capsule
        assertFalse(
            OverlayVisibilityDecider.shouldShowActiveEdgeCapsule(
                isSessionActive = true,
                isMainActivityInForeground = false,
                isAdjustingCrop = false,
                isTargetVisible = false,
                hasSystemShortcut = false,
                shouldShowMirror = true,
                bandTopPx = 0,
                bandBottomPx = 2400,
                displayHeight = 2400
            )
        )
    }
}
