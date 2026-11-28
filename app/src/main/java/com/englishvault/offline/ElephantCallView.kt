package com.englishvault.offline

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Gajah besar untuk Video Call: telinga bergerak, belalai + mulut lip-sync saat bicara,
 * ekspresi mendengarkan / senang / kaget / bingung / berpikir. Murni Canvas.
 */
class ElephantCallView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val path = Path()
    private val trunkPath = Path()
    private val rect = RectF()
    private val measure = PathMeasure()
    private val pos = FloatArray(2)
    private val tan = FloatArray(2)
    private val random = Random()

    private val ink = Color.parseColor("#1E293B")
    private val outlineSoft = Color.argb(150, 95, 119, 153)
    private val skinMid = Color.parseColor("#A9BDD6")
    private val footColor = Color.parseColor("#8FA7C6")
    private val earInner = Color.argb(185, 249, 168, 212)
    private val cheekColor = Color.argb(105, 249, 168, 212)
    private val browColor = Color.parseColor("#475569")
    private val bowColor = Color.parseColor("#F472B6")
    private val bowKnot = Color.parseColor("#DB2777")
    private val scarfDark = Color.parseColor("#047857")
    private val scarfTail = Color.parseColor("#10B981")
    private val sparkleColor = Color.argb(235, 251, 191, 36)
    private val wrinkleColor = Color.argb(120, 79, 102, 138)
    private val trunkDark = Color.parseColor("#8DA4C3")
    private val highlightColor = Color.argb(110, 255, 255, 255)
    private val shadowColor = Color.argb(60, 0, 0, 0)
    private val mouthDark = Color.parseColor("#5B2A3A")
    private val tongue = Color.parseColor("#F9A8D4")
    private val mouthLine = Color.parseColor("#475569")

    private val headShader = RadialGradient(
        40f, 28f, 44f,
        intArrayOf(Color.parseColor("#E1EBF7"), skinMid, Color.parseColor("#7C94B5")),
        floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
    )
    private val earShader = RadialGradient(
        -6f, -9f, 34f,
        intArrayOf(Color.parseColor("#CBDAEC"), Color.parseColor("#9DB3CF"), Color.parseColor("#6F89AC")),
        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
    )
    private val bodyShader = RadialGradient(
        44f, 68f, 32f,
        intArrayOf(Color.parseColor("#D3E0F0"), skinMid, Color.parseColor("#7690B2")),
        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
    )
    private val scarfShader = LinearGradient(
        0f, 62f, 0f, 72f,
        Color.parseColor("#34D399"), Color.parseColor("#059669"), Shader.TileMode.CLAMP
    )

    private var mood = CallMood.IDLE
    private var speaking = false
    private var t = 0f
    private var lastNs = 0L
    private var speakEnv = 0f
    private var mouth = 0f
    private var earL = 0f
    private var earR = 0f
    private var earAmp = 4f
    private var earSpd = 4.4f
    private var earPhase = 0f
    private var tilt = 0f
    private var browL = 0f
    private var browR = 0f
    private var kick = 0f
    private var blinkT = -1f
    private var nextBlink = 1.2f
    private var eyeOpen = 1f

    init {
        contentDescription = "Gajah maskot sedang video call"
    }

    private val animator: ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = System.nanoTime()
            val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNs = now
            step(dt)
            invalidate()
        }
    }

    fun setMood(m: CallMood) {
        if (m == mood) return
        mood = m
        if (m == CallMood.SHOCKED) kick = 1f
        invalidate()
    }

    fun setSpeaking(s: Boolean) {
        speaking = s
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastNs = 0L
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private fun step(dt: Float) {
        t += dt
        val k = (dt * 9f).coerceAtMost(1f)
        speakEnv += ((if (speaking) 1f else 0f) - speakEnv) * k
        val wobble = sin(t * 4.1f + 1f)
        val mouthTarget = if (speaking) 0.3f + 0.7f * abs(sin(t * 13f)) * (0.6f + 0.4f * wobble * wobble) else 0f
        mouth += (mouthTarget - mouth) * (dt * 22f).coerceAtMost(1f)

        var tl = 0f
        var tr = 0f
        var amp = 4f
        var spd = 4.4f
        var tTilt = 0f
        var bl = 0f
        var br = 0f
        when (mood) {
            CallMood.IDLE -> { }
            CallMood.LISTENING -> { tl = 7f; tr = 7f; amp = 2.2f; spd = 3f; tTilt = 4f; bl = 1.2f; br = 1.2f }
            CallMood.HAPPY -> { amp = 9f; spd = 9f; bl = 1.5f; br = 1.5f }
            CallMood.SHOCKED -> { tl = 15f; tr = 15f; amp = 14f; spd = 26f; bl = 5f; br = 5f }
            CallMood.CONFUSED -> { tl = 10f; tr = -4f; amp = 2.5f; spd = 3f; tTilt = 9f; bl = -1.2f; br = 3.5f }
            CallMood.THINKING -> { amp = 2.5f; spd = 3f; tTilt = -5f; br = 2f }
        }
        if (speaking) amp += 2f
        earL += (tl - earL) * k
        earR += (tr - earR) * k
        earAmp += (amp - earAmp) * k
        earSpd += (spd - earSpd) * k
        earPhase += dt * earSpd
        tilt += (tTilt - tilt) * k
        browL += (bl - browL) * k
        browR += (br - browR) * k
        kick = (kick - dt * 1.8f).coerceAtLeast(0f)

        if (blinkT < 0f && t >= nextBlink) blinkT = 0f
        if (blinkT >= 0f) {
            blinkT += dt
            val p = blinkT / 0.17f
            if (p >= 1f) {
                blinkT = -1f
                nextBlink = t + 1.8f + random.nextFloat() * 3.2f
                eyeOpen = 1f
            } else {
                eyeOpen = abs(2f * p - 1f)
            }
        }
    }

    // ------------------------------------------------------------------ gambar

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w < 8f || h < 8f) return
        val s = min(w, h) / 100f
        canvas.save()
        canvas.translate((w - 100f * s) / 2f, (h - 100f * s) / 2f)
        canvas.scale(s, s)

        drawHalo(canvas)
        if (mood == CallMood.LISTENING) drawRings(canvas)

        val bob = sin(t * 2f) * (if (speaking) 1.8f else 1.2f) + (if (speaking) abs(sin(t * 13f)) * 0.8f else 0f)
        val sway = sin(t * 2f + 1.2f)

        fill.shader = null
        fill.color = shadowColor
        val inset = -bob * 0.9f
        rect.set(26f + inset, 94.5f, 74f - inset, 99.5f)
        canvas.drawOval(rect, fill)

        canvas.save()
        canvas.translate(0f, bob - kick * 5f)
        val sc = 1f + 0.05f * kick
        canvas.scale(sc, sc, 50f, 62f)
        canvas.rotate(tilt, 50f, 62f)

        // kaki + badan
        fill.shader = null
        fill.color = footColor
        canvas.drawCircle(39f, 90.5f, 6.8f, fill)
        canvas.drawCircle(61f, 90.5f, 6.8f, fill)
        rect.set(28f, 58f, 72f, 91f)
        fill.shader = bodyShader
        canvas.drawOval(rect, fill)
        fill.shader = null

        // telinga
        drawEar(canvas, true, earL + sin(earPhase) * earAmp)
        drawEar(canvas, false, earR + sin(earPhase + 0.6f) * earAmp)

        // kepala
        rect.set(23f, 16f, 77f, 68f)
        fill.shader = headShader
        canvas.drawOval(rect, fill)
        fill.shader = null
        line.color = outlineSoft
        line.strokeWidth = 1f
        canvas.drawOval(rect, line)

        // pipi
        fill.color = cheekColor
        canvas.drawCircle(32f, 48f, 4.3f, fill)
        canvas.drawCircle(68f, 48f, 4.3f, fill)

        // syal
        rect.set(31f, 62.5f, 69f, 71.5f)
        fill.shader = scarfShader
        canvas.drawRoundRect(rect, 4.5f, 4.5f, fill)
        fill.shader = null
        line.color = scarfDark
        line.strokeWidth = 0.8f
        canvas.drawRoundRect(rect, 4.5f, 4.5f, line)
        path.reset()
        path.moveTo(45f, 69f)
        path.lineTo(36f, 70f)
        path.lineTo(33.5f - sway * 1.2f, 85f)
        path.lineTo(42f - sway * 1.2f, 83f)
        path.close()
        fill.color = scarfTail
        canvas.drawPath(path, fill)
        canvas.drawPath(path, line)

        // mulut (lip-sync)
        drawMouth(canvas, 44f, 57.5f)

        // belalai (ikut bergoyang saat bicara)
        val wob = speakEnv * sin(t * 9f) * 1.8f
        val ex = 72f + sway * 1.5f + wob * 2f
        trunkPath.reset()
        trunkPath.moveTo(52f, 46f)
        trunkPath.cubicTo(52f, 57f, 60f + wob, 62f, 64f + wob * 1.5f, 70f)
        trunkPath.cubicTo(66f + wob * 1.5f, 74f, ex, 74f, ex, 68f)
        line.color = trunkDark
        line.strokeWidth = 11f
        canvas.drawPath(trunkPath, line)
        line.color = skinMid
        line.strokeWidth = 8.6f
        canvas.drawPath(trunkPath, line)
        measure.setPath(trunkPath, false)
        val len = measure.length
        line.color = wrinkleColor
        line.strokeWidth = 1f
        for (f in floatArrayOf(0.30f, 0.45f, 0.60f, 0.75f)) {
            measure.getPosTan(len * f, pos, tan)
            val nx = -tan[1]
            val ny = tan[0]
            canvas.drawLine(pos[0] - nx * 3.6f, pos[1] - ny * 3.6f, pos[0] + nx * 3.6f, pos[1] + ny * 3.6f, line)
        }
        canvas.save()
        canvas.translate(-1.8f, -0.6f)
        line.color = highlightColor
        line.strokeWidth = 2.6f
        canvas.drawPath(trunkPath, line)
        canvas.restore()
        fill.color = Color.parseColor("#4A607F")
        canvas.drawCircle(ex, 67.2f, 1.5f, fill)

        // jambul
        line.color = outlineSoft
        line.strokeWidth = 1.6f
        path.reset()
        path.moveTo(50f, 17.5f)
        path.quadTo(47f, 11f, 43f + sway, 10.5f)
        path.moveTo(50f, 17.5f)
        path.quadTo(50f, 10f, 50f + sway * 1.2f, 7.5f)
        path.moveTo(50f, 17.5f)
        path.quadTo(53f, 11f, 57f + sway, 10.5f)
        canvas.drawPath(path, line)

        // pita
        canvas.save()
        canvas.translate(32f, 21f)
        canvas.rotate(-24f)
        fill.color = bowColor
        path.reset()
        path.moveTo(0f, 0f)
        path.lineTo(-7.5f, -4.8f)
        path.quadTo(-9f, 0f, -7.5f, 4.8f)
        path.close()
        canvas.drawPath(path, fill)
        path.reset()
        path.moveTo(0f, 0f)
        path.lineTo(7.5f, -4.8f)
        path.quadTo(9f, 0f, 7.5f, 4.8f)
        path.close()
        canvas.drawPath(path, fill)
        fill.color = bowKnot
        canvas.drawCircle(0f, 0f, 2.6f, fill)
        canvas.restore()

        // mata
        val bf = if (mood == CallMood.SHOCKED) 1f else eyeOpen
        when (mood) {
            CallMood.HAPPY -> {
                drawHappyEye(canvas, 40f)
                drawHappyEye(canvas, 60f)
            }
            CallMood.SHOCKED -> {
                drawEye(canvas, 40f, 38f, 6.2f, 8.0f, 1.9f, 0f, 0f, bf)
                drawEye(canvas, 60f, 38f, 6.2f, 8.0f, 1.9f, 0f, 0f, bf)
            }
            CallMood.CONFUSED -> {
                val lx = sin(t * 1.4f) * 1.6f
                drawEye(canvas, 40f, 38f, 5.2f, 6.8f, 3.0f, lx, -0.3f, bf)
                drawEye(canvas, 60f, 38f, 4.2f, 4.8f, 2.6f, lx, -0.3f, bf)
            }
            CallMood.LISTENING -> {
                drawEye(canvas, 40f, 38f, 5.4f, 7.0f, 3.8f, 1.0f, -0.4f, bf)
                drawEye(canvas, 60f, 38f, 5.4f, 7.0f, 3.8f, 1.0f, -0.4f, bf)
            }
            CallMood.THINKING -> {
                drawEye(canvas, 40f, 38f, 4.8f, 6.1f, 3.3f, 1.6f, -2.0f, bf)
                drawEye(canvas, 60f, 38f, 4.8f, 6.1f, 3.3f, 1.6f, -2.0f, bf)
            }
            CallMood.IDLE -> {
                val lx = sin(t * 0.7f) * 0.6f
                drawEye(canvas, 40f, 38f, 4.8f, 6.1f, 3.3f, lx, 0f, bf)
                drawEye(canvas, 60f, 38f, 4.8f, 6.1f, 3.3f, lx, 0f, bf)
            }
        }

        // alis
        line.color = browColor
        line.strokeWidth = 1.7f
        path.reset()
        path.moveTo(35.2f, 29.6f - browL)
        path.quadTo(39.5f, 27f - browL, 44f, 29.2f - browL)
        path.moveTo(56f, 29.2f - browR)
        path.quadTo(60.5f, 27f - browR, 64.8f, 29.6f - browR)
        canvas.drawPath(path, line)

        canvas.restore()
        drawFx(canvas)
        canvas.restore()
    }

    private fun haloColor(): Int = when (mood) {
        CallMood.HAPPY -> Color.rgb(251, 191, 36)
        CallMood.SHOCKED -> Color.rgb(248, 113, 113)
        CallMood.CONFUSED -> Color.rgb(167, 139, 250)
        CallMood.LISTENING -> Color.rgb(52, 211, 153)
        CallMood.THINKING -> Color.rgb(96, 165, 250)
        CallMood.IDLE -> Color.rgb(56, 189, 248)
    }

    private fun drawHalo(canvas: Canvas) {
        val c = haloColor()
        val pulse = 1f + 0.03f * sin(t * 2.2f)
        fill.shader = null
        for (i in 0..3) {
            fill.color = Color.argb(34 - i * 7, Color.red(c), Color.green(c), Color.blue(c))
            canvas.drawCircle(50f, 54f, (60f - i * 9f) * pulse, fill)
        }
    }

    private fun drawRings(canvas: Canvas) {
        line.strokeWidth = 1.4f
        for (i in 0..1) {
            val p = (t * 0.9f + i * 0.5f) % 1f
            line.color = Color.argb(((1f - p) * 120f).toInt(), 52, 211, 153)
            canvas.drawCircle(50f, 46f, 36f + p * 20f, line)
        }
    }

    private fun drawEar(canvas: Canvas, leftSide: Boolean, angle: Float) {
        canvas.save()
        if (leftSide) {
            canvas.rotate(angle, 38f, 38f)
            canvas.translate(23f, 40f)
        } else {
            canvas.rotate(-angle, 62f, 38f)
            canvas.translate(77f, 40f)
        }
        rect.set(-19f, -22f, 19f, 22f)
        fill.shader = earShader
        canvas.drawOval(rect, fill)
        fill.shader = null
        line.color = outlineSoft
        line.strokeWidth = 1f
        canvas.drawOval(rect, line)
        rect.set(-12.5f, -15.5f, 12.5f, 15.5f)
        fill.color = earInner
        canvas.drawOval(rect, fill)
        canvas.restore()
    }

    private fun drawMouth(canvas: Canvas, cx: Float, cy: Float) {
        val o = if (mood == CallMood.SHOCKED) max(mouth, 0.85f) else mouth
        if (o < 0.08f) {
            line.color = mouthLine
            line.strokeWidth = 1.6f
            path.reset()
            when (mood) {
                CallMood.HAPPY, CallMood.LISTENING -> {
                    path.moveTo(cx - 4.5f, cy - 0.5f)
                    path.quadTo(cx, cy + 4.2f, cx + 4.5f, cy - 0.5f)
                }
                CallMood.CONFUSED -> {
                    path.moveTo(cx - 4f, cy + 1f)
                    path.quadTo(cx - 1f, cy - 1.5f, cx + 1f, cy + 1f)
                    path.quadTo(cx + 3f, cy + 3f, cx + 4.5f, cy)
                }
                else -> {
                    path.moveTo(cx - 3.6f, cy)
                    path.quadTo(cx, cy + 2.6f, cx + 3.6f, cy)
                }
            }
            canvas.drawPath(path, line)
            return
        }
        val rx = 3.2f + o * 1.6f
        val ry = 1.0f + o * 4.4f
        rect.set(cx - rx, cy - ry * 0.35f, cx + rx, cy + ry)
        fill.shader = null
        fill.color = mouthDark
        canvas.drawOval(rect, fill)
        rect.set(cx - rx * 0.6f, cy + ry * 0.35f, cx + rx * 0.6f, cy + ry * 0.95f)
        fill.color = tongue
        canvas.drawOval(rect, fill)
    }

    private fun drawHappyEye(canvas: Canvas, cx: Float) {
        line.color = ink
        line.strokeWidth = 2.3f
        path.reset()
        path.moveTo(cx - 4.6f, 40.2f)
        path.quadTo(cx, 31.6f, cx + 4.6f, 40.2f)
        canvas.drawPath(path, line)
    }

    private fun drawEye(
        canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float,
        pr: Float, lx: Float, ly: Float, bf: Float
    ) {
        if (bf < 0.3f) {
            line.color = ink
            line.strokeWidth = 1.8f
            canvas.drawLine(cx - 4.4f, cy + 0.5f, cx + 4.4f, cy + 0.5f, line)
            return
        }
        val ryE = ry * bf
        rect.set(cx - rx, cy - ryE, cx + rx, cy + ryE)
        fill.shader = null
        fill.color = Color.WHITE
        canvas.drawOval(rect, fill)
        line.color = outlineSoft
        line.strokeWidth = 0.8f
        canvas.drawOval(rect, line)
        val p = min(pr, ryE * 0.92f)
        fill.color = ink
        canvas.drawCircle(cx + lx, cy + 0.6f + ly, p, fill)
        if (bf > 0.6f && p > 2.5f) {
            fill.color = Color.WHITE
            canvas.drawCircle(cx + lx - 1.2f, cy - 1.0f + ly, 1.2f, fill)
            canvas.drawCircle(cx + lx + 1.3f, cy + 1.7f + ly, 0.65f, fill)
        }
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        if (r <= 0.2f) return
        path.reset()
        path.moveTo(cx, cy - r)
        path.quadTo(cx, cy, cx + r, cy)
        path.quadTo(cx, cy, cx, cy + r)
        path.quadTo(cx, cy, cx - r, cy)
        path.quadTo(cx, cy, cx, cy - r)
        path.close()
        canvas.drawPath(path, fill)
    }

    private fun drawFx(canvas: Canvas) {
        fill.shader = null
        when (mood) {
            CallMood.HAPPY -> {
                fill.color = sparkleColor
                for (i in 0..3) {
                    val a = t * 1.2f + i * 1.5708f
                    drawStar(canvas, 50f + cos(a) * 42f, 38f + sin(a) * 30f, 3.4f + 2f * sin(t * 5f + i))
                }
            }
            CallMood.SHOCKED -> {
                textPaint.color = Color.rgb(248, 113, 113)
                textPaint.textSize = 26f
                canvas.drawText("!", 86f + sin(t * 40f) * 1.2f, 24f, textPaint)
                fill.color = Color.argb(220, 125, 211, 252)
                path.reset()
                path.moveTo(76f, 20f)
                path.quadTo(80.5f, 28f, 76f, 30.5f)
                path.quadTo(71.5f, 28f, 76f, 20f)
                path.close()
                canvas.drawPath(path, fill)
            }
            CallMood.CONFUSED -> {
                textPaint.color = Color.rgb(196, 181, 253)
                textPaint.textSize = 26f
                canvas.drawText("?", 84f, 22f + sin(t * 3f) * 2f, textPaint)
            }
            CallMood.THINKING -> {
                for (i in 0..2) {
                    val a = (sin(t * 5f - i * 0.9f) + 1f) / 2f
                    fill.color = Color.argb((80 + a * 175).toInt(), 255, 255, 255)
                    canvas.drawCircle(66f + i * 7f, 12f - i * 1.5f, 2.2f, fill)
                }
            }
            else -> { }
        }
    }
}
