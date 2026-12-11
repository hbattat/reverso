package com.antigravity.flipvideo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
class CropModeAndPreferencesTest {

    private lateinit var context: Context
    private lateinit var prefs: CropPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("flip_video_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        prefs = CropPreferences(context)
    }

    @Test
    fun cropModeFromNameResolvesKnownValuesAndDefaultsGracefully() {
        assertEquals(CropMode.FULL_SCREEN, CropMode.fromName("FULL_SCREEN"))
        assertEquals(CropMode.TOP_PLAYER_16_9, CropMode.fromName("TOP_PLAYER_16_9"))
        assertEquals(CropMode.CUSTOM_BAND, CropMode.fromName("CUSTOM_BAND"))
        assertEquals(CropMode.FULL_SCREEN, CropMode.fromName(null))
        assertEquals(CropMode.FULL_SCREEN, CropMode.fromName(""))
        assertEquals(CropMode.FULL_SCREEN, CropMode.fromName("UNKNOWN"))
    }

    @Test
    fun preferencesExposeSensibleDefaultsAndPersistUpdates() {
        assertEquals(CropMode.FULL_SCREEN, prefs.cropMode)
        assertEquals(CropPreferences.DEFAULT_TOP_FRACTION, prefs.customTopFraction, 0.0001f)
        assertEquals(CropPreferences.DEFAULT_BOTTOM_FRACTION, prefs.customBottomFraction, 0.0001f)
        assertTrue(prefs.edgeTabSideRight)
        assertEquals(CropPreferences.UNSET_COORD, prefs.edgeTabY)
        assertFalse(prefs.showIdleEdgeTab)

        prefs.cropMode = CropMode.TOP_PLAYER_16_9
        prefs.showIdleEdgeTab = true
        prefs.setEdgeTabPosition(sideRight = false, y = 640)

        val reloaded = CropPreferences(context)
        assertEquals(CropMode.TOP_PLAYER_16_9, reloaded.cropMode)
        assertTrue(reloaded.showIdleEdgeTab)
        assertFalse(reloaded.edgeTabSideRight)
        assertEquals(640, reloaded.edgeTabY)
    }

    @Test
    fun customBandFractionsClampAndOrderReversedBounds() {
        prefs.customTopFraction = -0.5f
        prefs.customBottomFraction = 2.0f
        assertEquals(0f, prefs.customTopFraction, 0.0001f)
        assertEquals(1f, prefs.customBottomFraction, 0.0001f)

        prefs.setCustomBandFractions(topFraction = 0.85f, bottomFraction = 0.25f)
        assertEquals(0.25f, prefs.customTopFraction, 0.0001f)
        assertEquals(0.85f, prefs.customBottomFraction, 0.0001f)

        prefs.setCustomBandFractions(topFraction = 1.5f, bottomFraction = -0.3f)
        assertEquals(0f, prefs.customTopFraction, 0.0001f)
        assertEquals(1f, prefs.customBottomFraction, 0.0001f)
    }
}
