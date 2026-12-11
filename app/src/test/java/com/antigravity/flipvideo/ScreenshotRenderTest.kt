package com.antigravity.flipvideo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h808dp-xxhdpi")
class ScreenshotRenderTest {

    private lateinit var appContext: Context

    @Before
    @After
    fun resetState() {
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
    fun renderReadyHomeGuidedSetupAndInAppOverlayScreenshots() {
        val widthPx = 1080
        val heightPx = 2424

        // 1. Ready Home with Top 16:9 preset highlighted
        Settings.Secure.putString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "com.antigravity.flipvideo/.FlipAccessibilityService"
        )
        CropPreferences(appContext).cropMode = CropMode.TOP_PLAYER_16_9
        val readyController = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        val readyBmp = renderViewToBitmap(readyController.get().window.decorView, widthPx, heightPx)
        assertNonBlankBitmap(readyBmp, widthPx, heightPx)
        maybeWriteScreenshot("01-ready-home.png", readyBmp)
        readyController.pause().stop().destroy()

        // 2. Guided Setup & OS Privacy Promise (cold start)
        Settings.Secure.putString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ""
        )
        OverlaySessionState.resetSession()
        OverlaySessionState.setCropMode(CropMode.FULL_SCREEN)
        val setupController = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        val setupBmp = renderViewToBitmap(setupController.get().window.decorView, widthPx, heightPx)
        assertNonBlankBitmap(setupBmp, widthPx, heightPx)
        maybeWriteScreenshot("03-guided-setup-privacy.png", setupBmp)
        setupController.pause().stop().destroy()

        // 3. In-app Floating Overlay Showcase (Top 16:9 cropped mirror + edge capsule + popover menu)
        val overlayShowcase = buildInAppOverlayShowcaseView(appContext)
        val overlayBmp = renderViewToBitmap(overlayShowcase, widthPx, heightPx)
        assertNonBlankBitmap(overlayBmp, widthPx, heightPx)
        maybeWriteScreenshot("02-in-app-overlay.png", overlayBmp)
    }

    private fun renderViewToBitmap(view: View, widthPx: Int, heightPx: Int): Bitmap {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        return bitmap
    }

    private fun assertNonBlankBitmap(bitmap: Bitmap, expectedW: Int, expectedH: Int) {
        assertEquals(expectedW, bitmap.width)
        assertEquals(expectedH, bitmap.height)
        val samples = setOf(
            bitmap.getPixel(50, 50),
            bitmap.getPixel(expectedW / 2, expectedH / 4),
            bitmap.getPixel(expectedW / 2, expectedH / 2),
            bitmap.getPixel(expectedW - 60, expectedH / 2)
        )
        assertTrue(samples.size > 1, "Expected rendered bitmap to have visual detail")
    }

    private fun maybeWriteScreenshot(filename: String, bitmap: Bitmap) {
        if (System.getProperty("generateScreenshots") != "true") return
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val repoRoot = if (cwd.name == "app" && cwd.parentFile != null) cwd.parentFile else cwd
        val dir = File(repoRoot, "docs/screenshots").apply { mkdirs() }
        val file = File(dir, filename)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun dpF(context: Context, v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v,
        context.resources.displayMetrics
    )

    private fun dpPx(context: Context, v: Int): Int = dpF(context, v.toFloat()).roundToInt()

    private fun buildInAppOverlayShowcaseView(context: Context): FrameLayout {
        fun box(fill: String, stroke: String, strokeDp: Float, radiusDp: Float): GradientDrawable {
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.parseColor(fill))
                setStroke(dpF(context, strokeDp).roundToInt().coerceAtLeast(1), Color.parseColor(stroke))
                cornerRadius = dpF(context, radiusDp)
            }
        }

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#0A0A0D"))
        }

        // Underlying mock video app layout (YouTube-style feed below a 16:9 video player)
        val feed = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Status bar
        val statusBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#000000"))
            setPadding(dpPx(context, 18), dpPx(context, 8), dpPx(context, 18), dpPx(context, 8))
        }
        statusBar.addView(
            TextView(context).apply {
                text = "12:30"
                setTextColor(Color.parseColor("#E2E8F0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        statusBar.addView(
            TextView(context).apply {
                text = "5G • 92%"
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            }
        )
        feed.addView(
            statusBar,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpPx(context, 32))
        )

        // Top 16:9 Flipped Video Player Region (360dp x 203dp)
        val playerFrame = object : View(context) {
            private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111B2E")
                style = Paint.Style.FILL
            }
            private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#16233B")
                style = Paint.Style.FILL
            }
            private val signFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                style = Paint.Style.FILL
            }
            private val signStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                style = Paint.Style.STROKE
                strokeWidth = dpF(context, 1.2f)
            }
            private val boardText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F8FAFC")
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#22D3EE")
                style = Paint.Style.FILL
            }
            private val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                style = Paint.Style.FILL
            }
            private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#22D3EE")
                style = Paint.Style.STROKE
                strokeWidth = dpF(context, 2.5f)
            }
            private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E6064E3B")
                style = Paint.Style.FILL
            }
            private val badgeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981")
                style = Paint.Style.STROKE
                strokeWidth = dpF(context, 1f)
            }
            private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6EE7B7")
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, resources.displayMetrics)
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.LEFT
            }
            private val progressBg = Paint().apply {
                color = Color.parseColor("#334155")
            }
            private val progressFg = Paint().apply {
                color = Color.parseColor("#EF4444")
            }
            private val r = RectF()
            private val p = Path()

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val w = width.toFloat()
                val h = height.toFloat()
                canvas.drawRect(0f, 0f, w, h, bgPaint)

                // Floor band
                r.set(0f, h * 0.68f, w, h)
                canvas.drawRect(r, stripePaint)

                // Readable unmirrored sign inside flipped video
                r.set(w * 0.08f, h * 0.30f, w * 0.48f, h * 0.58f)
                canvas.drawRoundRect(r, dpF(context, 8f), dpF(context, 8f), signFill)
                canvas.drawRoundRect(r, dpF(context, 8f), dpF(context, 8f), signStroke)
                val textY = r.centerY() - (boardText.descent() + boardText.ascent()) / 2f
                canvas.drawText("READABLE TEXT", r.centerX(), textY, boardText)

                // Subject graphic
                val sx = w * 0.70f
                val sy = h * 0.44f
                canvas.drawCircle(sx, sy - dpF(context, 14f), dpF(context, 14f), accentPaint)
                r.set(sx - dpF(context, 22f), sy + dpF(context, 4f), sx + dpF(context, 22f), sy + dpF(context, 44f))
                canvas.drawRoundRect(r, dpF(context, 14f), dpF(context, 14f), accentPaint)
                p.reset()
                p.moveTo(sx + dpF(context, 28f), sy + dpF(context, 16f))
                p.lineTo(sx + dpF(context, 42f), sy + dpF(context, 24f))
                p.lineTo(sx + dpF(context, 28f), sy + dpF(context, 32f))
                p.close()
                canvas.drawPath(p, mutedPaint)

                // Top-left active badge
                val label = "✓ REVERSO • TOP 16:9 UNMIRRORED"
                val lw = badgeText.measureText(label) + dpF(context, 16f)
                r.set(dpF(context, 12f), dpF(context, 10f), dpF(context, 12f) + lw, dpF(context, 32f))
                canvas.drawRoundRect(r, dpF(context, 11f), dpF(context, 11f), badgePaint)
                canvas.drawRoundRect(r, dpF(context, 11f), dpF(context, 11f), badgeStroke)
                val by = r.centerY() - (badgeText.descent() + badgeText.ascent()) / 2f
                canvas.drawText(label, r.left + dpF(context, 8f), by, badgeText)

                // Video scrub bar
                canvas.drawRect(0f, h - dpF(context, 3f), w, h, progressBg)
                canvas.drawRect(0f, h - dpF(context, 3f), w * 0.42f, h, progressFg)

                // Cyan crop border around ONLY the video player
                val half = borderPaint.strokeWidth / 2f
                r.set(half, half, w - half, h - half)
                canvas.drawRect(r, borderPaint)
            }
        }
        feed.addView(
            playerFrame,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpPx(context, 203))
        )

        // Below-player title, chips, and comments — clearly unflipped
        val metaCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpPx(context, 16), dpPx(context, 14), dpPx(context, 16), dpPx(context, 14))
        }
        metaCol.addView(
            TextView(context).apply {
                text = "Beginner Chord Progression — Why Backwards Uploads Are Hard to Follow"
                setTextColor(Color.parseColor("#F1F5F9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        metaCol.addView(
            TextView(context).apply {
                text = "482K views • 2 days ago • Titles & comments stay unflipped"
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dpPx(context, 4), 0, dpPx(context, 12))
            }
        )

        val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Like 18K", "Share", "Save").forEachIndexed { idx, txt ->
            chipRow.addView(
                TextView(context).apply {
                    text = txt
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dpPx(context, 12), dpPx(context, 6), dpPx(context, 12), dpPx(context, 6))
                    background = box("#18181F", "#27272F", 1f, 16f)
                },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) marginStart = dpPx(context, 8)
                }
            )
        }
        metaCol.addView(chipRow)

        val commentsBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box("#13131A", "#23232D", 1f, 12f)
            setPadding(dpPx(context, 12), dpPx(context, 10), dpPx(context, 12), dpPx(context, 10))
        }
        commentsBox.addView(
            TextView(context).apply {
                text = "Comments 1.4K"
                setTextColor(Color.parseColor("#F8FAFC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        commentsBox.addView(
            TextView(context).apply {
                text = "@alex  Taps and scrolls pass straight through the flipped player — comments below never mirror."
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dpPx(context, 4), 0, 0)
            }
        )
        metaCol.addView(
            commentsBox,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpPx(context, 12)
            }
        )

        val nextCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box("#111319", "#1F2430", 1f, 12f)
            setPadding(dpPx(context, 12), dpPx(context, 12), dpPx(context, 12), dpPx(context, 12))
        }
        nextCard.addView(
            TextView(context).apply {
                text = "Up Next in Feed"
                setTextColor(Color.parseColor("#64748B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        nextCard.addView(
            TextView(context).apply {
                text = "Choreography Breakdown (Mirrored Upload)"
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dpPx(context, 4), 0, 0)
            }
        )
        metaCol.addView(
            nextCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpPx(context, 14)
            }
        )

        feed.addView(metaCol)
        root.addView(
            feed,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Thumb-Height Popover Menu (matches OverlayController styling)
        val menuCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = box("#FA0F1626", "#263554", 1f, 18f)
            setPadding(dpPx(context, 10), dpPx(context, 10), dpPx(context, 10), dpPx(context, 10))
            elevation = dpF(context, 10f)
        }
        val brandRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpPx(context, 2), 0, dpPx(context, 2), dpPx(context, 8))
        }
        brandRow.addView(
            BrandLogoMarkView(context),
            LinearLayout.LayoutParams(dpPx(context, 20), dpPx(context, 20)).apply {
                marginEnd = dpPx(context, 6)
            }
        )
        brandRow.addView(
            TextView(context).apply {
                text = context.getString(R.string.overlay_menu_header)
                setTextColor(Color.parseColor("#F8FAFC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        menuCard.addView(brandRow)

        menuCard.addView(
            TextView(context).apply {
                text = context.getString(R.string.overlay_unmirror_on)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dpPx(context, 12), dpPx(context, 9), dpPx(context, 12), dpPx(context, 9))
                background = box("#0891B2", "#22D3EE", 1f, 12f)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        menuCard.addView(
            TextView(context).apply {
                text = context.getString(R.string.overlay_framing_header)
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dpPx(context, 2), dpPx(context, 10), 0, dpPx(context, 4))
            }
        )

        fun modeRow(label: String, selected: Boolean): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dpPx(context, 10), dpPx(context, 7), dpPx(context, 10), dpPx(context, 7))
                background = box(
                    fill = if (selected) "#0891B2" else "#151F34",
                    stroke = if (selected) "#22D3EE" else "#263554",
                    strokeDp = 1f,
                    radiusDp = 12f
                )
            }
        }

        menuCard.addView(
            modeRow(context.getString(R.string.overlay_mode_full), false),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(context, 5) }
        )
        menuCard.addView(
            modeRow(context.getString(R.string.overlay_mode_169), true),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpPx(context, 5) }
        )

        val bandRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bandRow.addView(
            modeRow(context.getString(R.string.overlay_mode_band), false),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        bandRow.addView(
            TextView(context).apply {
                text = "✎"
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dpPx(context, 9), dpPx(context, 6), dpPx(context, 9), dpPx(context, 6))
                background = box("#151F34", "#263554", 1f, 12f)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dpPx(context, 6) }
        )
        menuCard.addView(bandRow)

        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpPx(context, 10), 0, 0)
        }
        actionRow.addView(
            TextView(context).apply {
                text = context.getString(R.string.overlay_switch_app)
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dpPx(context, 10), dpPx(context, 7), dpPx(context, 10), dpPx(context, 7))
                background = box("#151F34", "#263554", 1f, 12f)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        actionRow.addView(
            TextView(context).apply {
                text = context.getString(R.string.overlay_stop)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dpPx(context, 12), dpPx(context, 7), dpPx(context, 12), dpPx(context, 7))
                background = box("#991B1B", "#EF4444", 1f, 12f)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dpPx(context, 6) }
        )
        menuCard.addView(actionRow)

        root.addView(
            menuCard,
            FrameLayout.LayoutParams(dpPx(context, 204), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
                topMargin = dpPx(context, 496)
                marginEnd = dpPx(context, 60)
            }
        )

        // Docked 2-Zone Edge Capsule ([ ⇄ / ✕ ])
        val capsule = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = box("#EB0F1626", "#22D3EE", 2f, 22f)
            elevation = dpF(context, 8f)
        }
        capsule.addView(
            TextView(context).apply {
                text = "⇄"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
            },
            LinearLayout.LayoutParams(dpPx(context, 44), dpPx(context, 42))
        )
        capsule.addView(
            View(context).apply { setBackgroundColor(Color.parseColor("#334155")) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpPx(context, 1))
        )
        capsule.addView(
            TextView(context).apply {
                text = "✕"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            },
            LinearLayout.LayoutParams(dpPx(context, 44), dpPx(context, 30))
        )
        root.addView(
            capsule,
            FrameLayout.LayoutParams(dpPx(context, 44), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
                topMargin = dpPx(context, 520)
                marginEnd = dpPx(context, 8)
            }
        )

        return root
    }
}
