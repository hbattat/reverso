package com.antigravity.flipvideo

import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OverlaySessionStateTest {

    @Before
    @After
    fun resetSingletonState() {
        OverlaySessionState.resetSession()
        OverlaySessionState.setMainActivityForeground(false)
        OverlaySessionState.setCropMode(CropMode.FULL_SCREEN)
        OverlaySessionState.setAccessibilityConnected(false)
    }

    @Test
    fun shouldShowMirrorOverlayRequiresActiveFlipTargetAndBackgroundApp() {
        assertFalse(OverlaySessionState.shouldShowMirrorOverlay())

        OverlaySessionState.updateSession(
            active = true,
            flipEnabled = true,
            targetVisible = true,
            adjustingCrop = false
        )
        assertTrue(OverlaySessionState.shouldShowMirrorOverlay())

        OverlaySessionState.setMainActivityForeground(true)
        assertFalse(OverlaySessionState.shouldShowMirrorOverlay())

        OverlaySessionState.setMainActivityForeground(false)
        assertTrue(OverlaySessionState.shouldShowMirrorOverlay())

        OverlaySessionState.setFlipEnabled(false)
        assertFalse(OverlaySessionState.shouldShowMirrorOverlay())

        OverlaySessionState.setFlipEnabled(true)
        OverlaySessionState.setTargetVisible(false)
        assertFalse(OverlaySessionState.shouldShowMirrorOverlay())
    }

    @Test
    fun hudRevealNonceIncrementsOnlyOnActiveUpdateOrExplicitRequest() {
        val startNonce = OverlaySessionState.hudRevealNonce

        OverlaySessionState.updateSession(
            active = false,
            flipEnabled = true,
            targetVisible = false,
            adjustingCrop = false
        )
        assertEquals(startNonce, OverlaySessionState.hudRevealNonce)

        OverlaySessionState.updateSession(
            active = true,
            flipEnabled = true,
            targetVisible = true,
            adjustingCrop = false
        )
        assertEquals(startNonce + 1L, OverlaySessionState.hudRevealNonce)

        OverlaySessionState.requestHudReveal()
        assertEquals(startNonce + 2L, OverlaySessionState.hudRevealNonce)
    }

    @Test
    fun listenersNotifyOnChangesDeduplicateNoOpsAndStopAfterRemoval() {
        var notifications = 0
        val listener = { notifications += 1 }
        OverlaySessionState.addListener(listener)

        try {
            OverlaySessionState.setCropMode(CropMode.TOP_PLAYER_16_9)
            assertEquals(1, notifications)

            // Same value should not re-notify
            OverlaySessionState.setCropMode(CropMode.TOP_PLAYER_16_9)
            assertEquals(1, notifications)

            OverlaySessionState.setAdjustingCrop(true)
            assertEquals(2, notifications)
            OverlaySessionState.setAdjustingCrop(true)
            assertEquals(2, notifications)

            OverlaySessionState.resetSession()
            assertEquals(3, notifications)
            assertFalse(OverlaySessionState.isSessionActive)
            assertTrue(OverlaySessionState.isFlipEnabled)
            assertFalse(OverlaySessionState.isTargetVisible)
            assertFalse(OverlaySessionState.isAdjustingCrop)
        } finally {
            OverlaySessionState.removeListener(listener)
        }

        OverlaySessionState.setFlipEnabled(false)
        assertEquals(3, notifications)
    }
}
