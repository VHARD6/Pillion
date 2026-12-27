package com.custom.athercompanion

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Precision instrument-cluster BLE status ring inspired by Nothing OS,
 * Rivian, and VanMoof hardware gauges. Stops all animators when idle or detached.
 */
class RadarStatusView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mode { OFFLINE, SEARCHING, CONNECTED }

    private var mode: Mode = Mode.OFFLINE
    private var sweepDeg: Float = 0f
    private var pulsePhase: Float = 0f
    private var animator: ValueAnimator? = null
    private var hostActive: Boolean = true

    private val density = context.resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val arcRect = RectF()
    private val sweepShaderColors = intArrayOf(
        Color.argb(0, 0, 229, 163),
        Color.argb(110, 0, 229, 163),
        Color.argb(255, 0, 229, 163)
    )
    private val sweepShaderPositions = floatArrayOf(0f, 0.72f, 1f)
    private var lastShaderRadius = -1f
    private var sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun setMode(newMode: Mode) {
        if (mode == newMode) return
        mode = newMode
        updateAnimationState()
        invalidate()
    }

    fun setHostActive(active: Boolean) {
        hostActive = active
        updateAnimationState()
    }

    private fun updateAnimationState() {
        val shouldRun = hostActive && isAttachedToWindow && mode != Mode.OFFLINE
        if (shouldRun) {
            if (animator?.isRunning == true) return
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (mode == Mode.SEARCHING) 1800L else 2600L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    sweepDeg = f * 360f
                    pulsePhase = f
                    invalidate()
                }
                start()
            }
        } else {
            animator?.cancel()
            animator = null
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimationState()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val maxR = min(width, height) * 0.5f - 3f * density
        if (maxR <= 4f) return

        // Outer tachometer tick marks (24 subtle ticks)
        tickPaint.strokeWidth = 1.2f * density
        val tickOuter = maxR
        val tickInner = maxR - 4f * density
        for (i in 0 until 24) {
            val angle = (i * 15.0) * (PI / 180.0)
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val major = i % 6 == 0
            tickPaint.color = when (mode) {
                Mode.CONNECTED -> Color.argb(if (major) 190 else 85, 0, 229, 163)
                Mode.SEARCHING -> Color.argb(if (major) 150 else 55, 148, 163, 184)
                Mode.OFFLINE -> Color.argb(if (major) 90 else 35, 148, 163, 184)
            }
            val inner = if (major) tickInner - 1.5f * density else tickInner
            canvas.drawLine(
                cx + inner * cosA, cy + inner * sinA,
                cx + tickOuter * cosA, cy + tickOuter * sinA,
                tickPaint
            )
        }

        val ringR = maxR - 9f * density
        arcRect.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)

        // Base recessed track
        ringPaint.strokeWidth = 3f * density
        ringPaint.color = Color.argb(42, 255, 255, 255)
        canvas.drawCircle(cx, cy, ringR, ringPaint)

        when (mode) {
            Mode.OFFLINE -> {
                ringPaint.color = Color.argb(95, 148, 163, 184)
                canvas.drawArc(arcRect, -90f, 110f, false, ringPaint)
                fillPaint.color = Color.argb(120, 148, 163, 184)
                canvas.drawCircle(cx, cy, 4.5f * density, fillPaint)
            }
            Mode.SEARCHING -> {
                // Expanding ripple
                val rippleR = (6f * density) + pulsePhase * (ringR - 6f * density)
                val rippleAlpha = ((1f - pulsePhase) * 110f).toInt().coerceIn(0, 110)
                fillPaint.color = Color.argb(rippleAlpha, 0, 229, 163)
                canvas.drawCircle(cx, cy, rippleR, fillPaint)

                // Rotating sweep arc
                if (lastShaderRadius != ringR) {
                    lastShaderRadius = ringR
                    sweepPaint.shader = SweepGradient(cx, cy, sweepShaderColors, sweepShaderPositions)
                }
                sweepPaint.strokeWidth = 3.2f * density
                canvas.save()
                canvas.rotate(sweepDeg - 90f, cx, cy)
                canvas.drawCircle(cx, cy, ringR, sweepPaint)
                canvas.restore()

                // Core beacon
                fillPaint.color = Color.parseColor("#00E5A3")
                canvas.drawCircle(cx, cy, 4.5f * density, fillPaint)
            }
            Mode.CONNECTED -> {
                // Subtle breathing aura
                val breath = 0.5f + 0.5f * sin(pulsePhase * 2.0 * PI).toFloat()
                fillPaint.color = Color.argb((26 + breath * 36).toInt(), 0, 229, 163)
                canvas.drawCircle(cx, cy, (11f + breath * 5f) * density, fillPaint)

                // Crisp emerald active ring
                ringPaint.color = Color.parseColor("#00E5A3")
                ringPaint.strokeWidth = 3.2f * density
                canvas.drawCircle(cx, cy, ringR, ringPaint)

                // Core dot + inner ring
                fillPaint.color = Color.parseColor("#00E5A3")
                canvas.drawCircle(cx, cy, 5.2f * density, fillPaint)
                fillPaint.color = Color.parseColor("#E6FFF6")
                canvas.drawCircle(cx, cy, 2f * density, fillPaint)
            }
        }
    }
}

/**
 * Compact 4-bar animated audio equalizer inspired by Nothing OS / Spotify.
 * Animates only while music is actively playing and the Activity is resumed.
 */
class EqualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var playing: Boolean = false
    private var hostActive: Boolean = true
    private var phase: Float = 0f
    private var barColor: Int = Color.parseColor("#00E5A3")
    private var animator: ValueAnimator? = null
    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val phaseOffsets = floatArrayOf(0f, 1.7f, 3.1f, 0.8f)

    fun setBarColor(color: Int) {
        barColor = color
        invalidate()
    }

    fun setPlaying(isPlaying: Boolean) {
        if (playing == isPlaying) return
        playing = isPlaying
        updateAnim()
        invalidate()
    }

    fun setHostActive(active: Boolean) {
        hostActive = active
        updateAnim()
    }

    private fun updateAnim() {
        val run = playing && hostActive && isAttachedToWindow
        if (run) {
            if (animator?.isRunning == true) return
            animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            animator?.cancel()
            animator = null
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnim()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = 4
        val gap = 2.6f * density
        val barW = ((width - gap * (count - 1)) / count).coerceAtLeast(2f * density)
        val maxH = height.toFloat().coerceAtLeast(4f)
        val minH = 3.2f * density
        paint.color = barColor
        paint.alpha = if (playing) 255 else 110

        for (i in 0 until count) {
            val h = if (playing) {
                val wave = 0.5f + 0.5f * sin(phase + phaseOffsets[i])
                minH + wave * (maxH - minH) * (if (i == 1 || i == 2) 1f else 0.78f)
            } else {
                minH
            }
            val left = i * (barW + gap)
            val top = (maxH - h) * 0.5f
            rect.set(left, top, left + barW, top + h)
            val r = barW * 0.5f
            canvas.drawRoundRect(rect, r, r, paint)
        }
    }
}

/**
 * Beeline-inspired crisp geometric maneuver glyph drawn on Canvas for zero bitmap overhead.
 * Supports verified Rizta DeepView icon IDs (0..25).
 */
class NavArrowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var iconId: Int = 9
    private var tintColor: Int = Color.parseColor("#00E5A3")
    private val density = context.resources.displayMetrics.density
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    fun setIconId(id: Int) {
        if (iconId == id) return
        iconId = id
        invalidate()
    }

    fun setTintColor(color: Int) {
        tintColor = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 4f || h <= 4f) return

        val cx = w * 0.5f
        val cy = h * 0.5f
        val s = min(w, h) * 0.30f
        strokePaint.color = tintColor
        strokePaint.strokeWidth = 2.4f * density

        path.reset()
        when (iconId) {
            2 -> {
                // Destination reached checkmark
                path.moveTo(cx - s * 0.75f, cy + s * 0.05f)
                path.lineTo(cx - s * 0.15f, cy + s * 0.65f)
                path.lineTo(cx + s * 0.85f, cy - s * 0.55f)
                canvas.drawPath(path, strokePaint)
            }
            3 -> {
                // Reroute circular arrow
                val r = s * 0.72f
                canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 35f, 275f, false, strokePaint)
                path.moveTo(cx + r * 0.4f, cy - r * 1.05f)
                path.lineTo(cx + r * 0.9f, cy - r * 0.45f)
                path.lineTo(cx + r * 0.2f, cy - r * 0.35f)
                canvas.drawPath(path, strokePaint)
            }
            10 -> {
                // Turn Left
                drawBentArrow(canvas, cx, cy, s, dir = -1f, yTip = -s * 0.1f)
            }
            11 -> {
                // Turn Right
                drawBentArrow(canvas, cx, cy, s, dir = 1f, yTip = -s * 0.1f)
            }
            12, 13, 14 -> {
                // Roundabout ring + exit stem
                val r = s * 0.48f
                canvas.drawCircle(cx, cy + s * 0.18f, r, strokePaint)
                canvas.drawLine(cx, cy + s * 0.18f + r, cx, cy + s * 0.95f, strokePaint)
                val angleDeg = when (iconId) {
                    13 -> -135.0
                    14 -> -45.0
                    else -> -90.0
                }
                val rad = angleDeg * (PI / 180.0)
                val ex = cx + (r * 1.75f * cos(rad)).toFloat()
                val ey = cy + s * 0.18f + (r * 1.75f * sin(rad)).toFloat()
                canvas.drawLine(
                    cx + (r * cos(rad)).toFloat(),
                    cy + s * 0.18f + (r * sin(rad)).toFloat(),
                    ex, ey, strokePaint
                )
                drawArrowHead(canvas, ex, ey, s * 0.38f, angleDeg.toFloat())
            }
            15, 16 -> {
                // U-turn (left or right)
                val dir = if (iconId == 15) -1f else 1f
                val r = s * 0.45f
                val topY = cy - s * 0.35f
                path.moveTo(cx - dir * r, cy + s * 0.85f)
                path.lineTo(cx - dir * r, topY)
                path.arcTo(
                    cx - r, topY - r, cx + r, topY + r,
                    if (dir < 0) 180f else 0f,
                    if (dir < 0) 180f else -180f,
                    false
                )
                path.lineTo(cx + dir * r, cy + s * 0.55f)
                canvas.drawPath(path, strokePaint)
                drawArrowHead(canvas, cx + dir * r, cy + s * 0.65f, s * 0.38f, 90f)
            }
            17, 18, 21, 22, 23, 24 -> {
                // Slight / Fork / Ramp diagonal
                val dir = if (iconId == 17 || iconId == 21 || iconId == 23) -1f else 1f
                path.moveTo(cx - dir * s * 0.18f, cy + s * 0.9f)
                path.lineTo(cx - dir * s * 0.18f, cy + s * 0.15f)
                path.lineTo(cx + dir * s * 0.65f, cy - s * 0.72f)
                canvas.drawPath(path, strokePaint)
                val headAngle = if (dir < 0) -135f else -45f
                drawArrowHead(canvas, cx + dir * s * 0.65f, cy - s * 0.72f, s * 0.42f, headAngle)
            }
            19, 20 -> {
                // Sharp Left / Right
                val dir = if (iconId == 19) -1f else 1f
                path.moveTo(cx - dir * s * 0.15f, cy + s * 0.85f)
                path.lineTo(cx - dir * s * 0.15f, cy - s * 0.45f)
                path.lineTo(cx + dir * s * 0.72f, cy + s * 0.35f)
                canvas.drawPath(path, strokePaint)
                val headAngle = if (dir < 0) 135f else 45f
                drawArrowHead(canvas, cx + dir * s * 0.72f, cy + s * 0.35f, s * 0.40f, headAngle)
            }
            25 -> {
                // Merge
                path.moveTo(cx - s * 0.6f, cy + s * 0.8f)
                path.lineTo(cx, cy)
                path.moveTo(cx + s * 0.6f, cy + s * 0.8f)
                path.lineTo(cx, cy)
                path.lineTo(cx, cy - s * 0.85f)
                canvas.drawPath(path, strokePaint)
                drawArrowHead(canvas, cx, cy - s * 0.85f, s * 0.42f, -90f)
            }
            else -> {
                // Straight ahead (9 and default)
                path.moveTo(cx, cy + s * 0.88f)
                path.lineTo(cx, cy - s * 0.82f)
                canvas.drawPath(path, strokePaint)
                drawArrowHead(canvas, cx, cy - s * 0.82f, s * 0.48f, -90f)
            }
        }
    }

    private fun drawBentArrow(canvas: Canvas, cx: Float, cy: Float, s: Float, dir: Float, yTip: Float) {
        path.moveTo(cx - dir * s * 0.25f, cy + s * 0.9f)
        path.lineTo(cx - dir * s * 0.25f, yTip + s * 0.2f)
        path.quadTo(cx - dir * s * 0.25f, yTip, cx - dir * s * 0.05f, yTip)
        path.lineTo(cx + dir * s * 0.78f, yTip)
        canvas.drawPath(path, strokePaint)
        drawArrowHead(canvas, cx + dir * s * 0.78f, yTip, s * 0.42f, if (dir < 0) 180f else 0f)
    }

    private fun drawArrowHead(canvas: Canvas, tipX: Float, tipY: Float, len: Float, angleDeg: Float) {
        val a1 = (angleDeg + 142f) * (PI / 180.0)
        val a2 = (angleDeg - 142f) * (PI / 180.0)
        path.reset()
        path.moveTo(tipX + (len * cos(a1)).toFloat(), tipY + (len * sin(a1)).toFloat())
        path.lineTo(tipX, tipY)
        path.lineTo(tipX + (len * cos(a2)).toFloat(), tipY + (len * sin(a2)).toFloat())
        canvas.drawPath(path, strokePaint)
    }
}
