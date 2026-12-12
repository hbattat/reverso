package com.antigravity.flipvideo

import android.app.Dialog
import android.content.Context
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSettings
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityRobolectricTest {

    private lateinit var appContext: Context

    @Before
    @After
    fun cleanEnvironment() {
        ShadowSettings.setCanDrawOverlays(false)
        appContext = ApplicationProvider.getApplicationContext()
        Settings.Secure.putString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ""
        )
        Settings.Secure.putString(
            appContext.contentResolver,
            "accessibility_button_targets",
            ""
        )
        shadowOf(appContext as android.app.Application).denyPermissions(
            android.Manifest.permission.POST_NOTIFICATIONS
        )
        appContext.getSharedPreferences("flip_video_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        OverlaySessionState.resetSession()
        OverlaySessionState.setMainActivityForeground(false)
        OverlaySessionState.setAccessibilityConnected(false)
        OverlaySessionState.setCropMode(CropMode.FULL_SCREEN)
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun coldStartWithoutPermissionsShowsGuidedSetupAndHidesHeroAndLiveCards() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()

        val root = activity.window.decorView
        assertTrue(findViewWithText(root, R.string.setup_title)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.setup_privacy_heading)?.isShown == true)
        assertFalse(findViewWithText(root, R.string.hero_title)?.isShown == true)
        assertFalse(findViewWithText(root, R.string.session_card_title)?.isShown == true)
    }

    @Test
    fun accessibilityEnabledShowsReadyHeroCardAndIdleEdgeSwitchOnlyWithoutShortcut() {
        val fullService = "com.antigravity.flipvideo/com.antigravity.flipvideo.FlipAccessibilityService"
        Settings.Secure.putString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            fullService
        )

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()

        val root = activity.window.decorView
        assertTrue(findViewWithText(root, R.string.hero_title)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.status_a11y_active)?.isShown == true)
        assertFalse(findViewWithText(root, R.string.setup_title)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.status_idle_tab_label)?.isShown == true)

        // Enabling Android's system accessibility shortcut hides the idle edge-tab toggle to avoid duplicate bubbles.
        Settings.Secure.putString(
            appContext.contentResolver,
            "accessibility_button_targets",
            fullService
        )
        controller.pause().resume()
        ShadowLooper.idleMainLooper()

        assertFalse(findViewWithText(root, R.string.status_idle_tab_label)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.status_shortcut_tip)?.isShown == true)
    }

    @Test
    fun activeSessionShowsLiveControlsAndReactsToPauseAndStandbyStates() {
        Settings.Secure.putString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "com.antigravity.flipvideo/.FlipAccessibilityService"
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()

        OverlaySessionState.updateSession(
            active = true,
            flipEnabled = true,
            targetVisible = true,
            adjustingCrop = false
        )
        ShadowLooper.idleMainLooper()

        val root = activity.window.decorView
        assertTrue(findViewWithText(root, R.string.session_card_title)?.isShown == true)
        assertFalse(findViewWithText(root, R.string.hero_title)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.session_status_active)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.session_btn_pause)?.isShown == true)

        OverlaySessionState.setFlipEnabled(false)
        ShadowLooper.idleMainLooper()
        assertTrue(findViewWithText(root, R.string.session_status_paused)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.session_btn_resume)?.isShown == true)

        OverlaySessionState.setTargetVisible(false)
        ShadowLooper.idleMainLooper()
        assertTrue(findViewWithText(root, R.string.session_status_standby)?.isShown == true)
    }

    @Test
    fun framingPresetSelectionAndResetBandUpdateStateAndPreferences() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()

        val root = activity.window.decorView
        assertFalse(findViewWithText(root, R.string.framing_reset_band)?.isShown == true)

        val top169Title = findViewWithText(root, R.string.framing_169_title)
        assertNotNull(top169Title)
        clickableAncestor(top169Title).performClick()
        ShadowLooper.idleMainLooper()
        assertEquals(CropMode.TOP_PLAYER_16_9, OverlaySessionState.cropMode)
        assertEquals(CropMode.TOP_PLAYER_16_9, CropPreferences(appContext).cropMode)
        assertFalse(findViewWithText(root, R.string.framing_reset_band)?.isShown == true)

        val prefs = CropPreferences(appContext)
        prefs.setCustomBandFractions(0.10f, 0.90f)

        val bandTitle = findViewWithText(root, R.string.framing_band_title)
        assertNotNull(bandTitle)
        clickableAncestor(bandTitle).performClick()
        ShadowLooper.idleMainLooper()
        assertEquals(CropMode.CUSTOM_BAND, OverlaySessionState.cropMode)

        val resetBtn = findViewWithText(root, R.string.framing_reset_band)
        assertNotNull(resetBtn)
        assertTrue(resetBtn.isShown)
        resetBtn.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals(CropPreferences.DEFAULT_TOP_FRACTION, prefs.customTopFraction, 0.0001f)
        assertEquals(CropPreferences.DEFAULT_BOTTOM_FRACTION, prefs.customBottomFraction, 0.0001f)
    }

    @Test
    fun guideButtonOpensAndDismissesHowItWorksModal() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()

        val guideBtn = findViewWithText(activity.window.decorView, R.string.guide_button)
        assertNotNull(guideBtn)
        guideBtn.performClick()
        ShadowLooper.idleMainLooper()

        val dialog: Dialog? = ShadowDialog.getLatestDialog()
        assertNotNull(dialog)
        assertTrue(dialog.isShowing)

        val dialogDecor = dialog.window?.decorView
        assertNotNull(dialogDecor)
        assertTrue(findViewWithText(dialogDecor, R.string.guide_modal_title)?.isShown == true)

        val closeBtn = findViewWithText(dialogDecor, R.string.guide_close)
        assertNotNull(closeBtn)
        closeBtn.performClick()
        ShadowLooper.idleMainLooper()
        assertFalse(dialog.isShowing)
    }

    @Test
    fun basicOverlayFallbackWithoutAccessibilityShowsTopUpgradeBanner() {
        ShadowSettings.setCanDrawOverlays(true)

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        ShadowLooper.idleMainLooper()

        val root = activity.window.decorView
        assertTrue(findViewWithText(root, R.string.fallback_banner_title)?.isShown == true)
        assertTrue(findViewWithText(root, R.string.hero_title)?.isShown == true)
        assertFalse(findViewWithText(root, R.string.setup_title)?.isShown == true)

        Settings.Secure.putString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "com.antigravity.flipvideo/.FlipAccessibilityService"
        )
        controller.pause().resume()
        ShadowLooper.idleMainLooper()

        assertFalse(findViewWithText(root, R.string.fallback_banner_title)?.isShown == true)
    }

    private fun findViewWithText(root: View, stringResId: Int): View? {
        val expected = appContext.getString(stringResId)
        return findFirst(root) { v -> v is TextView && v.text?.toString() == expected }
    }

    private fun findFirst(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val match = findFirst(view.getChildAt(i), predicate)
                if (match != null) return match
            }
        }
        return null
    }

    private fun clickableAncestor(view: View): View {
        var current: View? = view
        while (current != null) {
            if (current.isClickable && current.hasOnClickListeners()) return current
            current = current.parent as? View
        }
        return view
    }
}
