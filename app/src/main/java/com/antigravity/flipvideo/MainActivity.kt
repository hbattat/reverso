package com.antigravity.flipvideo

import android.Manifest
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private data class FramingCardViews(
        val container: LinearLayout,
        val diagram: FramingDiagramView,
        val title: TextView,
        val subtitle: TextView
    )

    private lateinit var cropPreferences: CropPreferences

    // Top-priority adaptive cards (never duplicated)
    private lateinit var fallbackUpgradeCard: LinearLayout
    private lateinit var liveSessionCard: LinearLayout
    private lateinit var sessionStatusBadge: TextView
    private lateinit var toggleFlipBtn: TextView

    private lateinit var startHeroCard: LinearLayout
    private lateinit var setupRequiredCard: LinearLayout

    // Visual framing preset cards
    private lateinit var fullCardViews: FramingCardViews
    private lateinit var top169CardViews: FramingCardViews
    private lateinit var bandCardViews: FramingCardViews
    private lateinit var resetBandBtn: TextView

    // Controls legend & footer settings
    private lateinit var settingsFooterContainer: LinearLayout
    private lateinit var quietStatusBadge: TextView
    private lateinit var quietHelperText: TextView
    private lateinit var idleEdgeTabRow: LinearLayout
    private lateinit var idleEdgeTabSwitch: SwitchCompat
    private var isUpdatingIdleSwitch = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private val stateListener: () -> Unit = {
        refreshUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cropPreferences = CropPreferences(this)
        OverlaySessionState.setCropMode(cropPreferences.cropMode)

        buildUi()
        requestNotificationsIfNeeded()
    }

    override fun onStart() {
        super.onStart()
        OverlaySessionState.addListener(stateListener)
    }

    override fun onResume() {
        super.onResume()
        OverlayController.getOrCreate(applicationContext)
        OverlaySessionState.setMainActivityForeground(true)
        OverlaySessionState.setAccessibilityConnected(FlipAccessibilityService.isEnabled(this))
        refreshUi()
    }

    override fun onPause() {
        super.onPause()
        OverlaySessionState.setMainActivityForeground(false)
    }

    override fun onStop() {
        super.onStop()
        OverlaySessionState.removeListener(stateListener)
    }

    private fun requestNotificationsIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(COLOR_BG)
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(32))
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                dp(20) + sys.left,
                dp(16) + sys.top,
                dp(20) + sys.right,
                dp(28) + sys.bottom
            )
            insets
        }

        // Top Brand Header Bar
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logoMark = BrandLogoMarkView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                marginEnd = dp(12)
            }
        }
        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandTitle = TextView(this).apply {
            text = getString(R.string.app_name)
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val offlinePill = TextView(this).apply {
            text = getString(R.string.offline_badge)
            setTextColor(COLOR_EMERALD_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = roundedBox(COLOR_EMERALD_BG, COLOR_EMERALD, 10)
        }
        titleLine.addView(brandTitle)
        titleLine.addView(
            offlinePill,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(8)
            }
        )
        titleStack.addView(titleLine)

        val guideBtn = TextView(this).apply {
            text = getString(R.string.guide_button)
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = roundedBox(COLOR_SUBCARD, COLOR_SUBCARD_STROKE, 20)
            setOnClickListener { showHowItWorksDialog() }
        }

        headerRow.addView(logoMark)
        headerRow.addView(titleStack)
        headerRow.addView(guideBtn)
        root.addView(headerRow)

        root.addView(
            TextView(this).apply {
                text = getString(R.string.brand_tagline)
                setTextColor(COLOR_TEXT_SECONDARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setPadding(0, dp(8), 0, dp(16))
            }
        )

        // Upgrade Banner — shown when basic fallback is granted but Accessibility Touch-Through is OFF
        fallbackUpgradeCard = createCard(strokeColor = COLOR_AMBER)
        fallbackUpgradeCard.addView(
            sectionTitle(getString(R.string.fallback_banner_title)).apply {
                setTextColor(COLOR_AMBER_TEXT)
            }
        )
        fallbackUpgradeCard.addView(
            bodyText(getString(R.string.fallback_banner_body), COLOR_TEXT_PRIMARY, 12.5f),
            verticalMargin(top = 0, bottom = 8)
        )
        fallbackUpgradeCard.addView(
            bodyText(getString(R.string.restricted_settings_tip), COLOR_TEXT_SECONDARY, 12f),
            verticalMargin(top = 0, bottom = 12)
        )
        fallbackUpgradeCard.addView(createAccessibilityActionRow())
        fallbackUpgradeCard.visibility = View.GONE
        root.addView(fallbackUpgradeCard, verticalMargin(top = 0, bottom = 14))

        // Card A — Live Unmirroring Session (top when active)
        liveSessionCard = createCard(strokeColor = COLOR_EMERALD)
        liveSessionCard.addView(sectionTitle(getString(R.string.session_card_title)))

        sessionStatusBadge = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        liveSessionCard.addView(sessionStatusBadge, verticalMargin(top = 4, bottom = 12))

        toggleFlipBtn = primaryButton(
            label = getString(R.string.session_btn_pause),
            fillColor = COLOR_BRAND,
            strokeColor = COLOR_BRAND_HIGHLIGHT
        ) {
            ProjectionForegroundService.toggleFlip(this)
        }
        liveSessionCard.addView(toggleFlipBtn, verticalMargin(top = 0, bottom = 8))

        val sessionActionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val switchAppBtn = secondaryButton(getString(R.string.session_btn_switch)) {
            ProjectionPermissionActivity.launch(this)
        }
        val stopSessionBtn = primaryButton(
            label = getString(R.string.session_btn_end),
            fillColor = COLOR_DANGER,
            strokeColor = COLOR_DANGER_BORDER
        ) {
            ProjectionForegroundService.stopSession(this)
        }
        sessionActionRow.addView(
            switchAppBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )
        sessionActionRow.addView(
            stopSessionBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        liveSessionCard.addView(sessionActionRow)
        liveSessionCard.visibility = View.GONE
        root.addView(liveSessionCard, verticalMargin(top = 0, bottom = 14))

        // Card B — Ready Hero Card (top when ready & idle)
        startHeroCard = createCard(strokeColor = COLOR_BRAND)
        startHeroCard.addView(sectionTitle(getString(R.string.hero_title)))
        startHeroCard.addView(
            InteractiveMirrorDemoView(this),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(116)).apply {
                topMargin = dp(8)
                bottomMargin = dp(14)
            }
        )
        startHeroCard.addView(
            primaryButton(
                label = getString(R.string.hero_cta_launch),
                fillColor = COLOR_BRAND,
                strokeColor = COLOR_BRAND_HIGHLIGHT
            ) {
                ProjectionPermissionActivity.launch(this)
            },
            verticalMargin(top = 0, bottom = 12)
        )

        val singleAppBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBox(COLOR_INFO_BG, COLOR_INFO_STROKE, 12)
        }
        singleAppBox.addView(
            TextView(this).apply {
                text = getString(R.string.hero_single_app_pill)
                setTextColor(COLOR_BRAND_LIGHT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        singleAppBox.addView(
            TextView(this).apply {
                text = getString(R.string.hero_single_app_note)
                setTextColor(COLOR_TEXT_SECONDARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(3), 0, 0)
            }
        )
        startHeroCard.addView(singleAppBox)
        startHeroCard.visibility = View.GONE
        root.addView(startHeroCard, verticalMargin(top = 0, bottom = 14))

        // Card C — First-Time Guided Setup (top ONLY when !hasOverlayHost)
        setupRequiredCard = createCard(strokeColor = COLOR_AMBER)
        setupRequiredCard.addView(
            InteractiveMirrorDemoView(this),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(116)).apply {
                bottomMargin = dp(14)
            }
        )
        setupRequiredCard.addView(sectionTitle(getString(R.string.setup_title)))
        setupRequiredCard.addView(bodyText(getString(R.string.setup_body)))

        val privacyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBox(COLOR_INFO_BG, COLOR_INFO_STROKE, 12)
        }
        privacyBox.addView(
            TextView(this).apply {
                text = getString(R.string.setup_privacy_heading)
                setTextColor(COLOR_BRAND_LIGHT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(4))
            }
        )
        privacyBox.addView(bodyText(getString(R.string.setup_privacy_zero_read), COLOR_TEXT_PRIMARY, 12f))
        privacyBox.addView(
            bodyText(getString(R.string.setup_privacy_offline), COLOR_TEXT_PRIMARY, 12f).apply {
                setPadding(0, dp(3), 0, 0)
            }
        )
        setupRequiredCard.addView(privacyBox, verticalMargin(top = 10, bottom = 10))

        setupRequiredCard.addView(
            TextView(this).apply {
                text = getString(R.string.setup_steps_breadcrumb)
                setTextColor(COLOR_AMBER_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = roundedBox(COLOR_AMBER_BG, COLOR_AMBER, 10)
            },
            verticalMargin(top = 0, bottom = 8)
        )
        setupRequiredCard.addView(
            bodyText(getString(R.string.setup_shortcut_tip), COLOR_TEXT_SECONDARY, 12f),
            verticalMargin(top = 0, bottom = 6)
        )
        setupRequiredCard.addView(
            bodyText(getString(R.string.restricted_settings_tip), COLOR_TEXT_SECONDARY, 12f),
            verticalMargin(top = 0, bottom = 12)
        )
        setupRequiredCard.addView(createAccessibilityActionRow(), verticalMargin(top = 0, bottom = 8))
        setupRequiredCard.addView(
            secondaryButton(getString(R.string.setup_cta_fallback)) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        )
        root.addView(setupRequiredCard, verticalMargin(top = 0, bottom = 14))

        // Visual Framing Presets Card
        val framingCard = createCard()
        framingCard.addView(sectionTitle(getString(R.string.framing_title)))
        framingCard.addView(
            bodyText(getString(R.string.framing_subtitle)),
            verticalMargin(top = 0, bottom = 12)
        )

        fullCardViews = createFramingPresetCard(
            mode = CropMode.FULL_SCREEN,
            titleText = getString(R.string.framing_full_title),
            subtitleText = getString(R.string.framing_full_sub)
        )
        top169CardViews = createFramingPresetCard(
            mode = CropMode.TOP_PLAYER_16_9,
            titleText = getString(R.string.framing_169_title),
            subtitleText = getString(R.string.framing_169_sub)
        )
        bandCardViews = createFramingPresetCard(
            mode = CropMode.CUSTOM_BAND,
            titleText = getString(R.string.framing_band_title),
            subtitleText = getString(R.string.framing_band_sub)
        )

        framingCard.addView(fullCardViews.container, verticalMargin(top = 0, bottom = 8))
        framingCard.addView(top169CardViews.container, verticalMargin(top = 0, bottom = 8))
        framingCard.addView(bandCardViews.container, verticalMargin(top = 0, bottom = 0))

        resetBandBtn = secondaryButton(getString(R.string.framing_reset_band)) {
            cropPreferences.setCustomBandFractions(
                CropPreferences.DEFAULT_TOP_FRACTION,
                CropPreferences.DEFAULT_BOTTOM_FRACTION
            )
            OverlayController.getOrCreate(applicationContext).onDisplayConfigurationChanged()
            Toast.makeText(this, R.string.framing_reset_toast, Toast.LENGTH_SHORT).show()
        }.apply {
            visibility = View.GONE
        }
        framingCard.addView(resetBandBtn, verticalMargin(top = 8, bottom = 0))
        root.addView(framingCard, verticalMargin(top = 0, bottom = 14))

        // On-Screen Controls & Quick Access Card
        val controlsCard = createCard()
        controlsCard.addView(sectionTitle(getString(R.string.controls_title)))
        controlsCard.addView(
            createLegendRow(
                getString(R.string.controls_tap_flip_key),
                getString(R.string.controls_tap_flip_desc)
            ),
            verticalMargin(top = 6, bottom = 8)
        )
        controlsCard.addView(
            createLegendRow(
                getString(R.string.controls_menu_key),
                getString(R.string.controls_menu_desc)
            ),
            verticalMargin(top = 0, bottom = 8)
        )
        controlsCard.addView(
            createLegendRow(
                getString(R.string.controls_qs_key),
                getString(R.string.controls_qs_desc)
            )
        )

        settingsFooterContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val divider = View(this).apply {
            setBackgroundColor(COLOR_CARD_STROKE)
        }
        settingsFooterContainer.addView(
            divider,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(14)
                bottomMargin = dp(12)
            }
        )

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        quietStatusBadge = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        val settingsBtn = TextView(this).apply {
            text = getString(R.string.btn_settings)
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = roundedBox(COLOR_SUBCARD, COLOR_SUBCARD_STROKE, 12)
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        statusRow.addView(
            quietStatusBadge,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )
        statusRow.addView(settingsBtn)
        settingsFooterContainer.addView(statusRow)

        quietHelperText = bodyText("", COLOR_TEXT_SECONDARY, 12.5f)
        settingsFooterContainer.addView(quietHelperText, verticalMargin(top = 8, bottom = 0))

        idleEdgeTabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBox(COLOR_SUBCARD, COLOR_SUBCARD_STROKE, 12)
            visibility = View.GONE
        }
        val idleTabLabel = TextView(this).apply {
            text = getString(R.string.status_idle_tab_label)
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
        }
        idleEdgeTabSwitch = SwitchCompat(this).apply {
            isChecked = cropPreferences.showIdleEdgeTab
            setOnCheckedChangeListener { _, isChecked ->
                if (isUpdatingIdleSwitch) return@setOnCheckedChangeListener
                cropPreferences.showIdleEdgeTab = isChecked
                OverlayController.getOrCreate(applicationContext).syncOverlays()
            }
        }
        idleEdgeTabRow.addView(
            idleTabLabel,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )
        idleEdgeTabRow.addView(idleEdgeTabSwitch)
        settingsFooterContainer.addView(idleEdgeTabRow, verticalMargin(top = 10, bottom = 0))

        controlsCard.addView(settingsFooterContainer)
        root.addView(controlsCard)

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun createFramingPresetCard(
        mode: CropMode,
        titleText: String,
        subtitleText: String
    ): FramingCardViews {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(68)
            setPadding(dp(12), dp(10), dp(14), dp(10))
            setOnClickListener { selectCropMode(mode) }
        }
        val diagram = FramingDiagramView(this).apply {
            this.mode = mode
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleView = TextView(this).apply {
            text = titleText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val subView = TextView(this).apply {
            text = subtitleText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, 0)
        }
        textCol.addView(titleView)
        textCol.addView(subView)

        row.addView(
            diagram,
            LinearLayout.LayoutParams(dp(36), dp(52)).apply {
                marginEnd = dp(12)
            }
        )
        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return FramingCardViews(row, diagram, titleView, subView)
    }

    private fun createLegendRow(keyText: String, descText: String): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val chip = TextView(this).apply {
            text = keyText
            gravity = Gravity.CENTER
            setTextColor(COLOR_BRAND_LIGHT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = roundedBox(COLOR_INFO_BG, COLOR_INFO_STROKE, 10)
        }
        val desc = TextView(this).apply {
            text = descText
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        }
        row.addView(
            chip,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(10)
            }
        )
        row.addView(desc, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun showHowItWorksDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val outer = FrameLayoutWrapperPadding(dp(18))
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBox(COLOR_CARD, COLOR_CARD_STROKE, 20)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        val modalHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        modalHeader.addView(
            BrandLogoMarkView(this),
            LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(10)
            }
        )
        modalHeader.addView(
            TextView(this).apply {
                text = getString(R.string.guide_modal_title)
                setTextColor(COLOR_TEXT_PRIMARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        card.addView(modalHeader)

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        addGuideSection(
            content,
            getString(R.string.guide_quickstart_heading),
            getString(R.string.guide_quickstart_body)
        )
        addGuideSection(
            content,
            getString(R.string.guide_apps_heading),
            getString(R.string.guide_apps_body)
        )
        addGuideSection(
            content,
            getString(R.string.guide_faq_heading),
            getString(R.string.guide_faq_body)
        )
        scroll.addView(content)
        card.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        card.addView(
            primaryButton(
                label = getString(R.string.guide_close),
                fillColor = COLOR_BRAND,
                strokeColor = COLOR_BRAND_HIGHLIGHT
            ) {
                dialog.dismiss()
            },
            verticalMargin(top = 14, bottom = 0)
        )

        outer.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        dialog.setContentView(outer)
        dialog.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )
        dialog.show()
    }

    private fun FrameLayoutWrapperPadding(padPx: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padPx, padPx, padPx, padPx)
        }
    }

    private fun addGuideSection(parent: LinearLayout, heading: String, body: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBox(COLOR_SUBCARD, COLOR_SUBCARD_STROKE, 12)
        }
        box.addView(
            TextView(this).apply {
                text = heading
                setTextColor(COLOR_BRAND_LIGHT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(4))
            }
        )
        box.addView(
            TextView(this).apply {
                text = body
                setTextColor(COLOR_TEXT_SECONDARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setLineSpacing(dp(2).toFloat(), 1f)
            }
        )
        parent.addView(box, verticalMargin(top = 0, bottom = 10))
    }

    private fun createAccessibilityActionRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val enableBtn = primaryButton(
            label = getString(R.string.setup_cta_enable),
            fillColor = COLOR_BRAND,
            strokeColor = COLOR_BRAND_HIGHLIGHT
        ) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        val appInfoBtn = secondaryButton(getString(R.string.btn_app_info)) {
            openAppInfoSettings()
        }
        row.addView(
            enableBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )
        row.addView(
            appInfoBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        return row
    }

    private fun openAppInfoSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun selectCropMode(mode: CropMode) {
        cropPreferences.cropMode = mode
        OverlaySessionState.setCropMode(mode)
        if (mode != CropMode.CUSTOM_BAND) {
            OverlaySessionState.setAdjustingCrop(false)
        }
        refreshUi()
    }

    private fun refreshUi() {
        val a11yEnabled = FlipAccessibilityService.isEnabled(this)
        val hasSystemShortcut = FlipAccessibilityService.hasSystemAccessibilityShortcut(this)
        val canDrawOverlays = Settings.canDrawOverlays(this)
        val hasOverlayHost = a11yEnabled || canDrawOverlays
        val sessionActive = OverlaySessionState.isSessionActive

        fallbackUpgradeCard.visibility =
            if (!a11yEnabled && canDrawOverlays) View.VISIBLE else View.GONE
        liveSessionCard.visibility = if (sessionActive) View.VISIBLE else View.GONE
        startHeroCard.visibility = if (!sessionActive && hasOverlayHost) View.VISIBLE else View.GONE
        setupRequiredCard.visibility = if (!hasOverlayHost) View.VISIBLE else View.GONE
        settingsFooterContainer.visibility = if (hasOverlayHost) View.VISIBLE else View.GONE

        if (sessionActive) {
            val isFlippedVisible =
                OverlaySessionState.isFlipEnabled && OverlaySessionState.isTargetVisible
            sessionStatusBadge.text = when {
                !OverlaySessionState.isTargetVisible -> getString(R.string.session_status_standby)
                OverlaySessionState.isFlipEnabled -> getString(R.string.session_status_active)
                else -> getString(R.string.session_status_paused)
            }
            sessionStatusBadge.setTextColor(
                if (isFlippedVisible) COLOR_EMERALD_TEXT else COLOR_AMBER_TEXT
            )
            sessionStatusBadge.background = roundedBox(
                fillColor = if (isFlippedVisible) COLOR_EMERALD_BG else COLOR_AMBER_BG,
                strokeColor = if (isFlippedVisible) COLOR_EMERALD else COLOR_AMBER,
                radiusDp = 10
            )
            toggleFlipBtn.text = if (OverlaySessionState.isFlipEnabled) {
                getString(R.string.session_btn_pause)
            } else {
                getString(R.string.session_btn_resume)
            }
        }

        val activeMode = OverlaySessionState.cropMode
        styleFramingCard(fullCardViews, activeMode == CropMode.FULL_SCREEN)
        styleFramingCard(top169CardViews, activeMode == CropMode.TOP_PLAYER_16_9)
        styleFramingCard(bandCardViews, activeMode == CropMode.CUSTOM_BAND)
        resetBandBtn.visibility = if (activeMode == CropMode.CUSTOM_BAND) View.VISIBLE else View.GONE

        if (hasOverlayHost) {
            if (a11yEnabled) {
                quietStatusBadge.text = getString(R.string.status_a11y_active)
                quietStatusBadge.setTextColor(COLOR_EMERALD_TEXT)
                quietStatusBadge.background = roundedBox(COLOR_EMERALD_BG, COLOR_EMERALD, 10)
                if (hasSystemShortcut) {
                    quietHelperText.text = getString(R.string.status_shortcut_tip)
                    idleEdgeTabRow.visibility = View.GONE
                } else {
                    quietHelperText.text = getString(R.string.status_no_shortcut_tip)
                    idleEdgeTabRow.visibility = View.VISIBLE
                    isUpdatingIdleSwitch = true
                    idleEdgeTabSwitch.isChecked = cropPreferences.showIdleEdgeTab
                    isUpdatingIdleSwitch = false
                }
            } else {
                quietStatusBadge.text = getString(R.string.status_fallback_active)
                quietStatusBadge.setTextColor(COLOR_AMBER_TEXT)
                quietStatusBadge.background = roundedBox(COLOR_AMBER_BG, COLOR_AMBER, 10)
                quietHelperText.text = getString(R.string.status_fallback_tip)
                idleEdgeTabRow.visibility = View.GONE
            }
        }
    }

    private fun styleFramingCard(views: FramingCardViews, selected: Boolean) {
        views.diagram.isSelectedState = selected
        views.title.setTextColor(if (selected) COLOR_TEXT_PRIMARY else COLOR_TEXT_SOFT)
        views.subtitle.setTextColor(if (selected) COLOR_BRAND_LIGHT else COLOR_TEXT_MUTED)
        views.container.background = roundedBox(
            fillColor = if (selected) COLOR_SELECTED_CARD else COLOR_SUBCARD,
            strokeColor = if (selected) COLOR_BRAND_HIGHLIGHT else COLOR_SUBCARD_STROKE,
            radiusDp = 14
        )
    }

    private fun createCard(strokeColor: Int = COLOR_CARD_STROKE): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = roundedBox(COLOR_CARD, strokeColor, 18)
        }
    }

    private fun sectionTitle(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(4))
        }
    }

    private fun bodyText(
        text: String,
        color: Int = COLOR_TEXT_SECONDARY,
        textSizeSp: Float = 13f
    ): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        }
    }

    private fun primaryButton(
        label: String,
        fillColor: Int,
        strokeColor: Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = roundedBox(fillColor, strokeColor, 14)
            setOnClickListener { onClick() }
        }
    }

    private fun secondaryButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            minimumHeight = dp(46)
            setTextColor(COLOR_TEXT_SOFT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = roundedBox(COLOR_SUBCARD, COLOR_SUBCARD_STROKE, 14)
            setOnClickListener { onClick() }
        }
    }

    private fun roundedBox(fillColor: Int, strokeColor: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            setStroke(dp(1), strokeColor)
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun verticalMargin(top: Int, bottom: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).roundToInt()
    }

    companion object {
        private val COLOR_BG = Color.parseColor("#070B14")
        private val COLOR_CARD = Color.parseColor("#0F1626")
        private val COLOR_CARD_STROKE = Color.parseColor("#1E2A45")
        private val COLOR_SUBCARD = Color.parseColor("#151F34")
        private val COLOR_SUBCARD_STROKE = Color.parseColor("#263554")
        private val COLOR_SELECTED_CARD = Color.parseColor("#0B2942")

        private val COLOR_BRAND = Color.parseColor("#0891B2")
        private val COLOR_BRAND_HIGHLIGHT = Color.parseColor("#22D3EE")
        private val COLOR_BRAND_LIGHT = Color.parseColor("#67E8F9")

        private val COLOR_INFO_BG = Color.parseColor("#0B1528")
        private val COLOR_INFO_STROKE = Color.parseColor("#1E3A5F")

        private val COLOR_EMERALD = Color.parseColor("#10B981")
        private val COLOR_EMERALD_BG = Color.parseColor("#064E3B")
        private val COLOR_EMERALD_TEXT = Color.parseColor("#6EE7B7")

        private val COLOR_AMBER = Color.parseColor("#F59E0B")
        private val COLOR_AMBER_BG = Color.parseColor("#451A03")
        private val COLOR_AMBER_TEXT = Color.parseColor("#FCD34D")

        private val COLOR_DANGER = Color.parseColor("#991B1B")
        private val COLOR_DANGER_BORDER = Color.parseColor("#EF4444")

        private val COLOR_TEXT_PRIMARY = Color.parseColor("#F8FAFC")
        private val COLOR_TEXT_SOFT = Color.parseColor("#E2E8F0")
        private val COLOR_TEXT_SECONDARY = Color.parseColor("#94A3B8")
        private val COLOR_TEXT_MUTED = Color.parseColor("#64748B")
    }
}
