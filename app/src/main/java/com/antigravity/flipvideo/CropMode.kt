package com.antigravity.flipvideo

import android.content.Context
import android.content.SharedPreferences

enum class CropMode(val label: String) {
    FULL_SCREEN("Full Screen"),
    TOP_PLAYER_16_9("Top 16:9"),
    CUSTOM_BAND("Feed Band");

    companion object {
        fun fromName(name: String?): CropMode {
            return entries.firstOrNull { it.name == name } ?: FULL_SCREEN
        }
    }
}

class CropPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var cropMode: CropMode
        get() = CropMode.fromName(prefs.getString(KEY_CROP_MODE, CropMode.FULL_SCREEN.name))
        set(value) {
            prefs.edit().putString(KEY_CROP_MODE, value.name).apply()
        }

    var customTopFraction: Float
        get() = prefs.getFloat(KEY_CUSTOM_TOP, DEFAULT_TOP_FRACTION).coerceIn(0f, 1f)
        set(value) {
            prefs.edit().putFloat(KEY_CUSTOM_TOP, value.coerceIn(0f, 1f)).apply()
        }

    var customBottomFraction: Float
        get() = prefs.getFloat(KEY_CUSTOM_BOTTOM, DEFAULT_BOTTOM_FRACTION).coerceIn(0f, 1f)
        set(value) {
            prefs.edit().putFloat(KEY_CUSTOM_BOTTOM, value.coerceIn(0f, 1f)).apply()
        }

    var edgeTabSideRight: Boolean
        get() = prefs.getBoolean(KEY_EDGE_TAB_RIGHT, true)
        set(value) {
            prefs.edit().putBoolean(KEY_EDGE_TAB_RIGHT, value).apply()
        }

    var edgeTabY: Int
        get() = prefs.getInt(KEY_EDGE_TAB_Y, UNSET_COORD)
        set(value) {
            prefs.edit().putInt(KEY_EDGE_TAB_Y, value).apply()
        }

    var showIdleEdgeTab: Boolean
        get() = prefs.getBoolean(KEY_SHOW_IDLE_EDGE_TAB, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_IDLE_EDGE_TAB, value).apply()
        }

    fun setCustomBandFractions(topFraction: Float, bottomFraction: Float) {
        val clampedA = topFraction.coerceIn(0f, 1f)
        val clampedB = bottomFraction.coerceIn(0f, 1f)
        val top = minOf(clampedA, clampedB)
        val bottom = maxOf(clampedA, clampedB)
        prefs.edit()
            .putFloat(KEY_CUSTOM_TOP, top)
            .putFloat(KEY_CUSTOM_BOTTOM, bottom)
            .apply()
    }

    fun setEdgeTabPosition(sideRight: Boolean, y: Int) {
        prefs.edit()
            .putBoolean(KEY_EDGE_TAB_RIGHT, sideRight)
            .putInt(KEY_EDGE_TAB_Y, y)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "flip_video_prefs"
        private const val KEY_CROP_MODE = "crop_mode"
        private const val KEY_CUSTOM_TOP = "custom_top_fraction"
        private const val KEY_CUSTOM_BOTTOM = "custom_bottom_fraction"
        private const val KEY_EDGE_TAB_RIGHT = "edge_tab_right"
        private const val KEY_EDGE_TAB_Y = "edge_tab_y"
        private const val KEY_SHOW_IDLE_EDGE_TAB = "show_idle_edge_tab"
        const val DEFAULT_TOP_FRACTION = 0.18f
        const val DEFAULT_BOTTOM_FRACTION = 0.78f
        const val UNSET_COORD = -1
    }
}
