package com.antigravity.flipvideo

import android.graphics.PixelFormat
import android.service.quicksettings.Tile
import android.view.WindowManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessibilityAndTileLogicTest {

    private val fullComponent = "com.antigravity.flipvideo/com.antigravity.flipvideo.FlipAccessibilityService"
    private val shortComponent = "com.antigravity.flipvideo/.FlipAccessibilityService"

    @Test
    fun accessibilityComponentMatcherHandlesFormatsAndNonMatches() {
        assertFalse(
            FlipAccessibilityService.isComponentInColonSeparatedList(
                rawSetting = null,
                fullComponentName = fullComponent,
                shortComponentName = shortComponent
            )
        )
        assertFalse(
            FlipAccessibilityService.isComponentInColonSeparatedList(
                rawSetting = "   ",
                fullComponentName = fullComponent,
                shortComponentName = shortComponent
            )
        )
        assertTrue(
            FlipAccessibilityService.isComponentInColonSeparatedList(
                rawSetting = fullComponent,
                fullComponentName = fullComponent,
                shortComponentName = shortComponent
            )
        )
        assertTrue(
            FlipAccessibilityService.isComponentInColonSeparatedList(
                rawSetting = "com.example.other/.Service:$shortComponent:com.foo/.Bar",
                fullComponentName = fullComponent,
                shortComponentName = shortComponent
            )
        )
        assertTrue(
            FlipAccessibilityService.isComponentInColonSeparatedList(
                rawSetting = shortComponent.uppercase(),
                fullComponentName = fullComponent,
                shortComponentName = shortComponent
            )
        )
        assertFalse(
            FlipAccessibilityService.isComponentInColonSeparatedList(
                rawSetting = "${fullComponent}2:com.antigravity.flipvideo.other/.FlipAccessibilityService",
                fullComponentName = fullComponent,
                shortComponentName = shortComponent
            )
        )
    }

    @Test
    fun tilePresentationCoversAllEightSessionVisibilityAndFlipStates() {
        // Idle states (isSessionActive = false) -> always inactive + "Tap to start"
        for (targetVisible in listOf(false, true)) {
            for (flipEnabled in listOf(false, true)) {
                val res = FlipTileService.resolveTilePresentation(
                    isSessionActive = false,
                    isTargetVisible = targetVisible,
                    isFlipEnabled = flipEnabled
                )
                assertEquals(Tile.STATE_INACTIVE, res.tileState)
                assertEquals(R.string.qs_tile_sub_start, res.subtitleResId)
            }
        }

        // Active + switched away (!isTargetVisible) -> inactive + "Switch app"
        for (flipEnabled in listOf(false, true)) {
            val res = FlipTileService.resolveTilePresentation(
                isSessionActive = true,
                isTargetVisible = false,
                isFlipEnabled = flipEnabled
            )
            assertEquals(Tile.STATE_INACTIVE, res.tileState)
            assertEquals(R.string.qs_tile_sub_switch, res.subtitleResId)
        }

        // Active + target visible + paused -> inactive + "Original"
        val paused = FlipTileService.resolveTilePresentation(
            isSessionActive = true,
            isTargetVisible = true,
            isFlipEnabled = false
        )
        assertEquals(Tile.STATE_INACTIVE, paused.tileState)
        assertEquals(R.string.qs_tile_sub_original, paused.subtitleResId)

        // Active + target visible + flipped -> active + "Active"
        val active = FlipTileService.resolveTilePresentation(
            isSessionActive = true,
            isTargetVisible = true,
            isFlipEnabled = true
        )
        assertEquals(Tile.STATE_ACTIVE, active.tileState)
        assertEquals(R.string.qs_tile_sub_active, active.subtitleResId)
    }

    @Test
    fun mirrorWindowConfigUsesOpaqueFormatAndScopesNotTouchableToTrustedAccessibilityOverlay() {
        val trustedConfig = OverlayController.computeMirrorWindowConfig(
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        )
        assertEquals(PixelFormat.OPAQUE, trustedConfig.pixelFormat)
        assertFalse(PixelFormat.formatHasAlpha(trustedConfig.pixelFormat))
        assertEquals(1.0f, trustedConfig.alpha)
        assertTrue(trustedConfig.isTouchPassthrough)
        assertTrue((trustedConfig.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0)

        val fallbackConfig = OverlayController.computeMirrorWindowConfig(
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        )
        assertEquals(PixelFormat.OPAQUE, fallbackConfig.pixelFormat)
        assertFalse(PixelFormat.formatHasAlpha(fallbackConfig.pixelFormat))
        assertEquals(1.0f, fallbackConfig.alpha)
        assertFalse(fallbackConfig.isTouchPassthrough)
        assertEquals(0, fallbackConfig.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
    }
}
