package com.antigravity.flipvideo

import kotlin.test.Test
import kotlin.test.assertEquals

class MirrorTransformCalculatorTest {

    @Test
    fun matchingAspectRatioProducesExactMirrorScale() {
        val result = MirrorTransformCalculator.computeHorizontalFlipScale(
            viewWidth = 1080,
            viewHeight = 2400,
            capturedWidth = 1080,
            capturedHeight = 2400
        )
        assertEquals(-1f, result.scaleX, 0.0001f)
        assertEquals(1f, result.scaleY, 0.0001f)
        assertEquals(540f, result.pivotX, 0.0001f)
        assertEquals(1200f, result.pivotY, 0.0001f)
    }

    @Test
    fun widerCaptureInsidePortraitViewFitsWidthAndLetterboxesHeight() {
        val result = MirrorTransformCalculator.computeHorizontalFlipScale(
            viewWidth = 1080,
            viewHeight = 2400,
            capturedWidth = 1080,
            capturedHeight = 1200
        )
        assertEquals(-1f, result.scaleX, 0.0001f)
        assertEquals(0.5f, result.scaleY, 0.0001f)
        assertEquals(540f, result.pivotX, 0.0001f)
        assertEquals(1200f, result.pivotY, 0.0001f)
    }

    @Test
    fun narrowerCaptureInsideViewFitsHeightAndPillarboxesWidth() {
        val result = MirrorTransformCalculator.computeHorizontalFlipScale(
            viewWidth = 1080,
            viewHeight = 2400,
            capturedWidth = 540,
            capturedHeight = 2400
        )
        assertEquals(-0.5f, result.scaleX, 0.0001f)
        assertEquals(1f, result.scaleY, 0.0001f)
        assertEquals(540f, result.pivotX, 0.0001f)
        assertEquals(1200f, result.pivotY, 0.0001f)
    }

    @Test
    fun invalidDimensionsReturnSafeDefaultMirrorScale() {
        val result = MirrorTransformCalculator.computeHorizontalFlipScale(
            viewWidth = 1080,
            viewHeight = 2400,
            capturedWidth = 0,
            capturedHeight = 0
        )
        assertEquals(-1f, result.scaleX, 0.0001f)
        assertEquals(1f, result.scaleY, 0.0001f)
        assertEquals(540f, result.pivotX, 0.0001f)
        assertEquals(1200f, result.pivotY, 0.0001f)
    }

    @Test
    fun fullScreenCropCoversEntireDisplayHeight() {
        val band = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.FULL_SCREEN,
            displayWidth = 1080,
            displayHeight = 2400,
            statusBarTopInsetPx = 110,
            customTopFraction = 0.2f,
            customBottomFraction = 0.8f
        )
        assertEquals(0, band.topPx)
        assertEquals(2400, band.bottomPx)
        assertEquals(2400, band.heightPx)
    }

    @Test
    fun top169PortraitPositionsPlayerBelowStatusBar() {
        val band = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.TOP_PLAYER_16_9,
            displayWidth = 1080,
            displayHeight = 2400,
            statusBarTopInsetPx = 110,
            customTopFraction = 0.2f,
            customBottomFraction = 0.8f
        )
        // 1080 * 9 / 16 = 607.5 -> 608
        assertEquals(110, band.topPx)
        assertEquals(718, band.bottomPx)
        assertEquals(608, band.heightPx)
    }

    @Test
    fun top169LandscapeExpandsToFullScreen() {
        val band = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.TOP_PLAYER_16_9,
            displayWidth = 2400,
            displayHeight = 1080,
            statusBarTopInsetPx = 60,
            customTopFraction = 0.2f,
            customBottomFraction = 0.8f
        )
        assertEquals(0, band.topPx)
        assertEquals(1080, band.bottomPx)
    }

    @Test
    fun customBandClampsOrdersAndEnforcesMinHeight() {
        val clampedAndOrdered = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.CUSTOM_BAND,
            displayWidth = 1080,
            displayHeight = 2000,
            statusBarTopInsetPx = 0,
            customTopFraction = 1.4f,
            customBottomFraction = -0.2f,
            minBandHeightPx = 120
        )
        assertEquals(0, clampedAndOrdered.topPx)
        assertEquals(2000, clampedAndOrdered.bottomPx)

        val minEnforced = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.CUSTOM_BAND,
            displayWidth = 1080,
            displayHeight = 2000,
            statusBarTopInsetPx = 0,
            customTopFraction = 0.50f,
            customBottomFraction = 0.51f,
            minBandHeightPx = 120
        )
        assertEquals(1000, minEnforced.topPx)
        assertEquals(1120, minEnforced.bottomPx)
        assertEquals(120, minEnforced.heightPx)
    }

    @Test
    fun centeredAspectBandFractionsComputeSquareAndFourByFivePresets() {
        val square = MirrorTransformCalculator.computeCenteredAspectBandFractions(
            displayWidth = 1080,
            displayHeight = 2400,
            aspectWidth = 1,
            aspectHeight = 1
        )
        assertEquals(0.275f, square.topFraction, 0.0001f)
        assertEquals(0.725f, square.bottomFraction, 0.0001f)

        val fourByFive = MirrorTransformCalculator.computeCenteredAspectBandFractions(
            displayWidth = 1080,
            displayHeight = 2400,
            aspectWidth = 4,
            aspectHeight = 5
        )
        assertEquals(0.21875f, fourByFive.topFraction, 0.0001f)
        assertEquals(0.78125f, fourByFive.bottomFraction, 0.0001f)

        val sixteenByNine = MirrorTransformCalculator.computeCenteredAspectBandFractions(
            displayWidth = 1080,
            displayHeight = 2400,
            aspectWidth = 16,
            aspectHeight = 9
        )
        assertEquals(0.3734375f, sixteenByNine.topFraction, 0.0001f)
        assertEquals(0.6265625f, sixteenByNine.bottomFraction, 0.0001f)

        val landscapeClamp = MirrorTransformCalculator.computeCenteredAspectBandFractions(
            displayWidth = 2400,
            displayHeight = 1080,
            aspectWidth = 1,
            aspectHeight = 1
        )
        assertEquals(0f, landscapeClamp.topFraction, 0.0001f)
        assertEquals(1f, landscapeClamp.bottomFraction, 0.0001f)
    }

    @Test
    fun nanAndZeroBoundsUseSafeFallbacks() {
        val zeroDisplay = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.CUSTOM_BAND,
            displayWidth = 1080,
            displayHeight = 0,
            statusBarTopInsetPx = 80,
            customTopFraction = 0.2f,
            customBottomFraction = 0.8f
        )
        assertEquals(0, zeroDisplay.topPx)
        assertEquals(1, zeroDisplay.bottomPx)

        val nanFractions = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.CUSTOM_BAND,
            displayWidth = 1080,
            displayHeight = 2000,
            statusBarTopInsetPx = 0,
            customTopFraction = Float.NaN,
            customBottomFraction = Float.NaN
        )
        assertEquals(0, nanFractions.topPx)
        assertEquals(2000, nanFractions.bottomPx)

        val largeMinHeight = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.CUSTOM_BAND,
            displayWidth = 1080,
            displayHeight = 100,
            statusBarTopInsetPx = 0,
            customTopFraction = 0.4f,
            customBottomFraction = 0.6f,
            minBandHeightPx = 500
        )
        assertEquals(0, largeMinHeight.topPx)
        assertEquals(100, largeMinHeight.bottomPx)

        val hugeInset = MirrorTransformCalculator.computeCropBandPx(
            mode = CropMode.TOP_PLAYER_16_9,
            displayWidth = 1080,
            displayHeight = 2400,
            statusBarTopInsetPx = 5000,
            customTopFraction = 0f,
            customBottomFraction = 1f,
            minBandHeightPx = 120
        )
        assertEquals(2280, hugeInset.topPx)
        assertEquals(2400, hugeInset.bottomPx)

        val invalidAspect = MirrorTransformCalculator.computeCenteredAspectBandFractions(
            displayWidth = -1,
            displayHeight = 2400,
            aspectWidth = 16,
            aspectHeight = 9
        )
        assertEquals(0.18f, invalidAspect.topFraction, 0.0001f)
        assertEquals(0.78f, invalidAspect.bottomFraction, 0.0001f)
    }
}
