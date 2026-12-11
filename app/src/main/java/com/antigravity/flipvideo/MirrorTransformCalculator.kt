package com.antigravity.flipvideo

import kotlin.math.roundToInt

data class ScaleFactors(
    val scaleX: Float,
    val scaleY: Float,
    val pivotX: Float,
    val pivotY: Float
)

data class CropBandPx(
    val topPx: Int,
    val bottomPx: Int
) {
    val heightPx: Int
        get() = (bottomPx - topPx).coerceAtLeast(1)
}

data class BandFractions(
    val topFraction: Float,
    val bottomFraction: Float
)

object MirrorTransformCalculator {

    fun computeHorizontalFlipScale(
        viewWidth: Int,
        viewHeight: Int,
        capturedWidth: Int,
        capturedHeight: Int
    ): ScaleFactors {
        val pivotX = viewWidth.coerceAtLeast(0) / 2f
        val pivotY = viewHeight.coerceAtLeast(0) / 2f
        if (viewWidth <= 0 || viewHeight <= 0 || capturedWidth <= 0 || capturedHeight <= 0) {
            return ScaleFactors(
                scaleX = -1f,
                scaleY = 1f,
                pivotX = pivotX,
                pivotY = pivotY
            )
        }

        val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
        val contentAspect = capturedWidth.toFloat() / capturedHeight.toFloat()

        val fitX: Float
        val fitY: Float
        if (contentAspect > viewAspect) {
            fitX = 1f
            fitY = viewAspect / contentAspect
        } else {
            fitX = contentAspect / viewAspect
            fitY = 1f
        }

        return ScaleFactors(
            scaleX = -fitX,
            scaleY = fitY,
            pivotX = pivotX,
            pivotY = pivotY
        )
    }

    fun computeCropBandPx(
        mode: CropMode,
        displayWidth: Int,
        displayHeight: Int,
        statusBarTopInsetPx: Int,
        customTopFraction: Float,
        customBottomFraction: Float,
        minBandHeightPx: Int = 120
    ): CropBandPx {
        if (displayHeight <= 0) {
            return CropBandPx(0, 1)
        }

        val effectiveMin = minBandHeightPx.coerceIn(1, displayHeight)

        return when (mode) {
            CropMode.FULL_SCREEN -> CropBandPx(0, displayHeight)

            CropMode.TOP_PLAYER_16_9 -> {
                if (displayWidth > displayHeight) {
                    CropBandPx(0, displayHeight)
                } else {
                    val maxTop = (displayHeight - effectiveMin).coerceAtLeast(0)
                    val top = statusBarTopInsetPx.coerceIn(0, maxTop)
                    val playerHeight = (displayWidth.coerceAtLeast(1) * 9f / 16f)
                        .roundToInt()
                        .coerceAtLeast(effectiveMin)
                    val minBottom = (top + effectiveMin).coerceAtMost(displayHeight)
                    val bottom = (top + playerHeight).coerceIn(minBottom, displayHeight)
                    CropBandPx(top, bottom)
                }
            }

            CropMode.CUSTOM_BAND -> {
                val safeA = if (customTopFraction.isNaN()) 0f else customTopFraction.coerceIn(0f, 1f)
                val safeB = if (customBottomFraction.isNaN()) 1f else customBottomFraction.coerceIn(0f, 1f)
                val f1 = minOf(safeA, safeB)
                val f2 = maxOf(safeA, safeB)

                val rawTop = (f1 * displayHeight).roundToInt()
                val rawBottom = (f2 * displayHeight).roundToInt()

                val maxTop = (displayHeight - effectiveMin).coerceAtLeast(0)
                val top = rawTop.coerceIn(0, maxTop)
                val minBottom = (top + effectiveMin).coerceAtMost(displayHeight)
                val bottom = rawBottom.coerceIn(minBottom, displayHeight)
                CropBandPx(top, bottom)
            }
        }
    }

    fun computeCenteredAspectBandFractions(
        displayWidth: Int,
        displayHeight: Int,
        aspectWidth: Int,
        aspectHeight: Int
    ): BandFractions {
        if (displayWidth <= 0 || displayHeight <= 0 || aspectWidth <= 0 || aspectHeight <= 0) {
            return BandFractions(0.18f, 0.78f)
        }
        val boxHeight = displayWidth.toFloat() * (aspectHeight.toFloat() / aspectWidth.toFloat())
        val heightFraction = (boxHeight / displayHeight.toFloat()).coerceIn(0.1f, 1f)
        val half = heightFraction / 2f
        return BandFractions(
            topFraction = (0.5f - half).coerceIn(0f, 1f),
            bottomFraction = (0.5f + half).coerceIn(0f, 1f)
        )
    }
}
