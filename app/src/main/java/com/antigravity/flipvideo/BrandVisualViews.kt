package com.antigravity.flipvideo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.abs

class BrandLogoMarkView(context: Context) : View(context) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F1D35")
        style = Paint.Style.FILL
    }
    private val auroraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#083344")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E3A5F")
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val leftWedgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeJoin = Paint.Join.ROUND
    }
    private val prismPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22D3EE")
        style = Paint.Style.FILL
    }
    private val rightWedgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        style = Paint.Style.FILL
    }
    private val rightAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.FILL
    }

    private val clipPath = Path()
    private val shapePath = Path()
    private val tempRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val radius = dp(12f)
        tempRect.set(0f, 0f, w, h)
        clipPath.reset()
        clipPath.addRoundRect(tempRect, radius, radius, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(tempRect, bgPaint)

        shapePath.reset()
        shapePath.moveTo(w * 0.5f, 0f)
        shapePath.lineTo(w, h * 0.32f)
        shapePath.lineTo(w, h)
        shapePath.lineTo(w * 0.5f, h)
        shapePath.close()
        canvas.drawPath(shapePath, auroraPaint)

        val cx = w * 0.5f
        val cy = h * 0.5f

        // Left reversed outline wedge
        shapePath.reset()
        shapePath.moveTo(cx - w * 0.08f, cy - h * 0.21f)
        shapePath.lineTo(cx - w * 0.30f, cy)
        shapePath.lineTo(cx - w * 0.08f, cy + h * 0.21f)
        shapePath.close()
        canvas.drawPath(shapePath, leftWedgePaint)

        // Center cyan prism axis
        val barHalf = dp(1.1f)
        tempRect.set(cx - barHalf, h * 0.20f, cx + barHalf, h * 0.80f)
        canvas.drawRoundRect(tempRect, barHalf, barHalf, prismPaint)

        // Right solid forward Play wedge
        shapePath.reset()
        shapePath.moveTo(cx + w * 0.08f, cy - h * 0.22f)
        shapePath.lineTo(cx + w * 0.32f, cy)
        shapePath.lineTo(cx + w * 0.08f, cy + h * 0.22f)
        shapePath.close()
        canvas.drawPath(shapePath, rightWedgePaint)

        // Subtle cyan leading-edge highlight
        shapePath.reset()
        shapePath.moveTo(cx + w * 0.08f, cy - h * 0.22f)
        shapePath.lineTo(cx + w * 0.13f, cy - h * 0.175f)
        shapePath.lineTo(cx + w * 0.13f, cy + h * 0.175f)
        shapePath.lineTo(cx + w * 0.08f, cy + h * 0.22f)
        shapePath.close()
        canvas.drawPath(shapePath, rightAccentPaint)

        canvas.restore()

        val halfStroke = borderPaint.strokeWidth / 2f
        tempRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke)
        canvas.drawRoundRect(tempRect, radius, radius, borderPaint)
    }

    private fun dp(value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        )
    }
}

class InteractiveMirrorDemoView(context: Context) : View(context) {

    private var isUnmirrored: Boolean = true
    private var currentScaleX: Float = 1f
    private var flipAnimator: ValueAnimator? = null

    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B1221")
        style = Paint.Style.FILL
    }
    private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E2A45")
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#131E36")
        style = Paint.Style.FILL
    }
    private val stageStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#263554")
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10.5f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }
    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = sp(11f)
        textAlign = Paint.Align.RIGHT
    }
    private val livePillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DC2626")
        style = Paint.Style.FILL
    }
    private val liveTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(11f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val playCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22D3EE")
        style = Paint.Style.FILL
    }
    private val playIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#070B14")
        style = Paint.Style.FILL
    }
    private val subjectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.FILL
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        style = Paint.Style.FILL
    }
    private val prismFlashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22D3EE")
        style = Paint.Style.FILL
    }

    private val playPath = Path()
    private val tempRect = RectF()
    private val stageRect = RectF()
    private val liveRect = RectF()
    private val badgeRect = RectF()

    private val fixedBadgeText = context.getString(R.string.demo_fixed_badge)
    private val backwardsBadgeText = context.getString(R.string.demo_backwards_badge)
    private val liveCaption = context.getString(R.string.demo_live_caption)
    private val tapCompareHint = context.getString(R.string.demo_tap_compare)

    init {
        isClickable = true
        isFocusable = true
        contentDescription = tapCompareHint
        setOnClickListener {
            togglePreview()
        }
    }

    fun togglePreview() {
        isUnmirrored = !isUnmirrored
        val target = if (isUnmirrored) 1f else -1f
        flipAnimator?.cancel()
        flipAnimator = ValueAnimator.ofFloat(currentScaleX, target).apply {
            duration = 320L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                currentScaleX = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        flipAnimator?.cancel()
        flipAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val radius = dp(14f)
        tempRect.set(0f, 0f, w, h)
        canvas.drawRoundRect(tempRect, radius, radius, cardPaint)

        val padX = dp(12f)
        val padY = dp(10f)

        // Top badge row
        val badgeText = if (isUnmirrored) fixedBadgeText else backwardsBadgeText
        badgeBgPaint.color = if (isUnmirrored) Color.parseColor("#064E3B") else Color.parseColor("#451A03")
        badgeStrokePaint.color = if (isUnmirrored) Color.parseColor("#10B981") else Color.parseColor("#F59E0B")
        badgeTextPaint.color = if (isUnmirrored) Color.parseColor("#6EE7B7") else Color.parseColor("#FCD34D")

        val textWidth = badgeTextPaint.measureText(badgeText)
        val badgeW = textWidth + dp(16f)
        val badgeH = dp(20f)
        badgeRect.set(padX, padY, padX + badgeW, padY + badgeH)
        canvas.drawRoundRect(badgeRect, dp(10f), dp(10f), badgeBgPaint)
        canvas.drawRoundRect(badgeRect, dp(10f), dp(10f), badgeStrokePaint)
        val badgeBaseline = badgeRect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(badgeText, badgeRect.left + dp(8f), badgeBaseline, badgeTextPaint)

        val hintBaseline = badgeRect.centerY() - (hintTextPaint.descent() + hintTextPaint.ascent()) / 2f
        canvas.drawText(tapCompareHint, w - padX, hintBaseline, hintTextPaint)

        // Video preview stage
        val stageTop = badgeRect.bottom + dp(8f)
        val stageBottom = h - padY
        stageRect.set(padX, stageTop, w - padX, stageBottom)
        canvas.drawRoundRect(stageRect, dp(10f), dp(10f), stagePaint)
        canvas.drawRoundRect(stageRect, dp(10f), dp(10f), stageStrokePaint)

        val stageCx = stageRect.centerX()
        val stageCy = stageRect.centerY()

        canvas.save()
        canvas.scale(currentScaleX, 1f, stageCx, stageCy)

        // Left side: LIVE pill + asymmetrical caption lines so flip direction is unmistakable
        val liveW = dp(48f)
        val liveH = dp(20f)
        liveRect.set(
            stageRect.left + dp(12f),
            stageRect.top + dp(10f),
            stageRect.left + dp(12f) + liveW,
            stageRect.top + dp(10f) + liveH
        )
        canvas.drawRoundRect(liveRect, dp(6f), dp(6f), livePillPaint)
        val liveBaseline = liveRect.centerY() - (liveTextPaint.descent() + liveTextPaint.ascent()) / 2f
        canvas.drawText(liveCaption, liveRect.centerX(), liveBaseline, liveTextPaint)

        // Caption progress bars below LIVE pill
        tempRect.set(
            stageRect.left + dp(12f),
            liveRect.bottom + dp(8f),
            stageRect.left + dp(86f),
            liveRect.bottom + dp(13f)
        )
        canvas.drawRoundRect(tempRect, dp(2.5f), dp(2.5f), barPaint)
        tempRect.set(
            stageRect.left + dp(12f),
            liveRect.bottom + dp(17f),
            stageRect.left + dp(62f),
            liveRect.bottom + dp(22f)
        )
        canvas.drawRoundRect(tempRect, dp(2.5f), dp(2.5f), barPaint)

        // Center: Play circle with directional triangle
        val playRadius = dp(15f)
        canvas.drawCircle(stageCx, stageCy, playRadius, playCirclePaint)
        playPath.reset()
        playPath.moveTo(stageCx - dp(4f), stageCy - dp(6.5f))
        playPath.lineTo(stageCx + dp(7.5f), stageCy)
        playPath.lineTo(stageCx - dp(4f), stageCy + dp(6.5f))
        playPath.close()
        canvas.drawPath(playPath, playIconPaint)

        // Right side: asymmetrical speaker/wave graphic pointing right
        val iconX = stageRect.right - dp(32f)
        canvas.drawCircle(iconX, stageCy - dp(7f), dp(5.5f), subjectPaint)
        tempRect.set(iconX - dp(10f), stageCy + dp(1f), iconX + dp(10f), stageCy + dp(14f))
        canvas.drawRoundRect(tempRect, dp(6f), dp(6f), subjectPaint)
        // Forward-pointing indicator arrow next to subject
        playPath.reset()
        playPath.moveTo(iconX + dp(13f), stageCy - dp(5f))
        playPath.lineTo(iconX + dp(20f), stageCy)
        playPath.lineTo(iconX + dp(13f), stageCy + dp(5f))
        playPath.close()
        canvas.drawPath(playPath, subjectPaint)

        canvas.restore()

        // Vertical cyan prism flash line while flipping
        val midProximity = 1f - abs(currentScaleX)
        if (midProximity > 0.04f) {
            prismFlashPaint.alpha = (midProximity * 220f).toInt().coerceIn(0, 255)
            val barHalf = dp(1.5f)
            tempRect.set(
                stageCx - barHalf,
                stageRect.top + dp(3f),
                stageCx + barHalf,
                stageRect.bottom - dp(3f)
            )
            canvas.drawRoundRect(tempRect, barHalf, barHalf, prismFlashPaint)
        }

        val halfStroke = cardStrokePaint.strokeWidth / 2f
        tempRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke)
        canvas.drawRoundRect(tempRect, radius, radius, cardStrokePaint)
    }

    private fun dp(value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        )
    }

    private fun sp(value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            value,
            resources.displayMetrics
        )
    }
}

class FramingDiagramView(context: Context) : View(context) {

    var mode: CropMode = CropMode.FULL_SCREEN
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var isSelectedState: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val phoneFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B1120")
        style = Paint.Style.FILL
    }
    private val phoneStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#475569")
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val highlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val highlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val skeletonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        style = Paint.Style.FILL
    }

    private val tempRect = RectF()
    private val regionRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val strokeHalf = phoneStrokePaint.strokeWidth / 2f
        tempRect.set(strokeHalf, strokeHalf, w - strokeHalf, h - strokeHalf)
        val radius = dp(6f)
        phoneStrokePaint.color = if (isSelectedState) Color.parseColor("#22D3EE") else Color.parseColor("#475569")
        canvas.drawRoundRect(tempRect, radius, radius, phoneFillPaint)
        canvas.drawRoundRect(tempRect, radius, radius, phoneStrokePaint)

        // Small speaker dot
        tempRect.set(w * 0.38f, dp(3f), w * 0.62f, dp(4.5f))
        canvas.drawRoundRect(tempRect, dp(1f), dp(1f), skeletonPaint)

        highlightFillPaint.color = if (isSelectedState) {
            Color.parseColor("#4722D3EE")
        } else {
            Color.parseColor("#2938BDF8")
        }
        highlightStrokePaint.color = if (isSelectedState) {
            Color.parseColor("#22D3EE")
        } else {
            Color.parseColor("#64748B")
        }
        glyphPaint.color = if (isSelectedState) {
            Color.parseColor("#ECFEFF")
        } else {
            Color.parseColor("#94A3B8")
        }

        val innerPad = dp(3.5f)
        val innerLeft = innerPad
        val innerRight = w - innerPad

        when (mode) {
            CropMode.FULL_SCREEN -> {
                regionRect.set(innerLeft, dp(6.5f), innerRight, h - innerPad)
                drawRegion(canvas, regionRect)
            }

            CropMode.TOP_PLAYER_16_9 -> {
                regionRect.set(innerLeft, dp(6.5f), innerRight, h * 0.48f)
                drawRegion(canvas, regionRect)
                drawSkeletonBar(canvas, innerLeft + dp(1f), h * 0.56f, innerRight - dp(3f))
                drawSkeletonBar(canvas, innerLeft + dp(1f), h * 0.68f, innerRight - dp(7f))
                drawSkeletonBar(canvas, innerLeft + dp(1f), h * 0.80f, innerRight - dp(5f))
            }

            CropMode.CUSTOM_BAND -> {
                drawSkeletonBar(canvas, innerLeft + dp(1f), dp(8f), innerRight - dp(6f))
                regionRect.set(innerLeft, h * 0.27f, innerRight, h * 0.67f)
                drawRegion(canvas, regionRect)
                drawSkeletonBar(canvas, innerLeft + dp(1f), h * 0.75f, innerRight - dp(4f))
                drawSkeletonBar(canvas, innerLeft + dp(1f), h * 0.86f, innerRight - dp(8f))
            }
        }
    }

    private fun drawRegion(canvas: Canvas, rect: RectF) {
        canvas.drawRoundRect(rect, dp(3.5f), dp(3.5f), highlightFillPaint)
        canvas.drawRoundRect(rect, dp(3.5f), dp(3.5f), highlightStrokePaint)
        val baseline = rect.centerY() - (glyphPaint.descent() + glyphPaint.ascent()) / 2f
        canvas.drawText("⇄", rect.centerX(), baseline, glyphPaint)
    }

    private fun drawSkeletonBar(canvas: Canvas, left: Float, top: Float, right: Float) {
        if (right <= left) return
        tempRect.set(left, top, right, top + dp(2.5f))
        canvas.drawRoundRect(tempRect, dp(1.2f), dp(1.2f), skeletonPaint)
    }

    private fun dp(value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        )
    }

    private fun sp(value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            value,
            resources.displayMetrics
        )
    }
}
