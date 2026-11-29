package com.englishvault.offline

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.englishvault.offline.ElephantMood.CONFUSED
import com.englishvault.offline.ElephantMood.HAPPY
import com.englishvault.offline.ElephantMood.NEUTRAL
import com.englishvault.offline.ElephantMood.SAD
import com.englishvault.offline.ElephantMood.SHOCKED
import com.englishvault.offline.ElephantMood.THINKING
import java.util.Random
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Gajah layar penuh untuk Video Call. Diadaptasi dari desain FloatingElephantMascotView
 * (telinga, syal, pita, jambul, belalai) dengan mulut lip-sync dan ekspresi dinamis.
 * Kontrol: [mood] (emosi), [speaking] (lip-sync saat TTS), [listening] (telinga/mata menyimak).
 */
class ElephantVideoCallView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var mood: ElephantMood = NEUTRAL
    var speaking: Boolean = false
    var listening: Boolean = false

    private companion object {
        const val UNIT = 100f
    }

    private val rnd = Random()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 17f
    }
    private val path = Path()
    private val trunkPath = Path()
    private val rect = RectF()

    private val inkColor = Color.parseColor("#1E293B")
    private val outlineSoft = Color.argb(150, 95, 119, 153)
    private val skinMid = Color.parseColor("#A9BDD6")
    private val footColor = Color.parseColor("#8FA7C6")
    private val earInner = Color.argb(185, 249, 168, 212)
    private val cheekColor = Color.argb(105, 249, 168, 212)
    private val cheekHot = Color.argb(150, 251, 113, 133)
    private val browColor = Color.parseColor("#5B7394")
    private val bowColor = Color.parseColor("#F472B6")
    private val bowKnot = Color.parseColor("#DB2777")
    private val scarfDark = Color.parseColor("#047857")
    private val scarfTail = Color.parseColor("#10B981")
    private val sparkleColor = Color.argb(235, 251, 191, 36)
    private val wrinkleColor = Color.argb(120, 79, 102, 138)
    private val trunkDark = Color.parseColor("#8DA4C3")
    private val highlightColor = Color.argb(110, 255, 255, 255)
    private val shadowColor = Color.argb(60, 0, 0, 0)
    private val mouthDark = Color.parseColor("#7F1D1D")
    private val tongueColor = Color.parseColor("#FB7185")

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

    private var t = 0f
    private var lastNs = 0L
    private var earPhase = 0f
    private var earAmp = 5f
    private var tilt = 0f
    private var mouth = 0f
    private var openness = 1f
    private var blinkStart = -1f
    private var nextBlink = 1.5f

    private val animator: ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            step()
            invalidate()
        }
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

    private fun step() {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1.0e9f).coerceIn(0f, 0.064f)
        lastNs = now
        t += dt

        val targetAmp = when {
            mood == SHOCKED -> 16f
            mood == HAPPY -> 11f
            speaking -> 8f
            listening -> 3f
            else -> 5f
        }
        earAmp += (targetAmp - earAmp) * 0.12f
        earPhase += dt * (if (mood == SHOCKED) 16f else if (mood == HAPPY) 10f else if (speaking) 6f else 4.2f)

        val targetTilt = when (mood) {
            CONFUSED -> 8f
            THINKING -> -6f
            SAD -> 3f
            else -> if (listening) -4f else 0f
        }
        tilt += (targetTilt - tilt) * 0.1f

        val targetMouth = if (speaking) 0.2f + 0.8f * abs(sin(t * 10.5f) * sin(t * 4.1f + 1f)) else 0f
        mouth += (targetMouth - mouth) * 0.35f

        if (blinkStart < 0f && t >= nextBlink) blinkStart = t
        if (blinkStart >= 0f) {
            val p = (t - blinkStart) / 0.17f
            if (p >= 1f) {
                blinkStart = -1f
                nextBlink = t + 1.8f + rnd.nextFloat() * 3.2f
                openness = 1f
            } else {
                openness = abs(2f * p - 1f)
            }
        }
    }

    // ------------------------------------------------------------------ gambar

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = min(width, height).toFloat()
        if (side <= 0f) return
        val s = side / UNIT
        val bob = sin(t * 2f) * (if (mood == HAPPY || speaking) 1.8f else 1.2f)
        val sway = sin(t * 2.2f + 1.2f)
        val shake = if (mood == SHOCKED) sin(t * 40f) * 0.9f else 0f
        val earBase = if (listening) -8f else 0f
        val earAngle = sin(earPhase) * earAmp + earBase

        canvas.save()
        canvas.translate((width - side) / 2f, (height - side) / 2f)
        canvas.scale(s, s)
        canvas.translate(shake, 0f)

        // bayangan lantai
        fill.shader = null
        fill.color = shadowColor
        val inset = -bob * 0.9f
        rect.set(26f + inset, 94.5f, 74f - inset, 99.5f)
        canvas.drawOval(rect, fill)

        canvas.translate(0f, bob)
        canvas.rotate(tilt, 50f, 62f)

        // kaki + badan
        fill.color = footColor
        canvas.drawCircle(39f, 90.5f, 6.8f, fill)
        canvas.drawCircle(61f, 90.5f, 6.8f, fill)
        rect.set(28f, 58f, 72f, 91f)
        fill.shader = bodyShader
        canvas.drawOval(rect, fill)
        fill.shader = null

        // telinga
        drawEar(canvas, true, earAngle)
        drawEar(canvas, false, earAngle)

        // kepala
        rect.set(23f, 16f, 77f, 68f)
        fill.shader = headShader
        canvas.drawOval(rect, fill)
        fill.shader = null
        line.color = outlineSoft
        line.strokeWidth = 1f
        canvas.drawOval(rect, line)

        // pipi
        fill.color = if (mood == HAPPY || mood == SHOCKED) cheekHot else cheekColor
        canvas.drawCircle(31f, 48f, 4.6f, fill)
        canvas.drawCircle(69f, 48f, 4.6f, fill)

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

        // belalai: keluar dari tengah wajah lalu melengkung ke kanan
        val lift = if (mood == HAPPY) 6f else 0f
        trunkPath.reset()
        trunkPath.moveTo(54f, 46f)
        trunkPath.cubicTo(53f, 58f, 62f + sway, 68f - lift, 72f + sway * 2f, 62f - lift)
        trunkPath.cubicTo(76f + sway * 2f, 59f - lift, 76f + sway * 3f, 52f - lift * 1.4f, 71f + sway * 3f, 51f - lift * 1.6f)
        line.color = trunkDark
        line.strokeWidth = 10f
        canvas.drawPath(trunkPath, line)
        line.color = skinMid
        line.strokeWidth = 7.6f
        canvas.drawPath(trunkPath, line)
        line.color = highlightColor
        line.strokeWidth = 2.2f
        canvas.save()
        canvas.translate(-1.6f, -0.6f)
        canvas.drawPath(trunkPath, line)
        canvas.restore()

        // mulut (lip-sync)
        drawMouth(canvas)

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

        // mata + alis
        drawEye(canvas, 40f, 38f, true)
        drawEye(canvas, 60f, 38f, false)
        drawBrows(canvas)

        // penanda emosi
        drawIndicators(canvas)

        canvas.restore()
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

    private fun drawMouth(c: Canvas) {
        val cx = 43.5f
        val cy = 58.5f
        if (mouth > 0.08f || mood == SHOCKED) {
            val rx = if (mood == SHOCKED) 3.6f else 4.2f + mouth * 1.2f
            val ry = if (mood == SHOCKED) 4.6f else 1.2f + mouth * 3.2f
            rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
            fill.shader = null
            fill.color = mouthDark
            c.drawOval(rect, fill)
            if (ry > 2.4f) {
                fill.color = tongueColor
                rect.set(cx - rx * 0.55f, cy + ry * 0.2f, cx + rx * 0.55f, cy + ry * 0.95f)
                c.drawOval(rect, fill)
            }
        } else {
            line.color = inkColor
            line.strokeWidth = 1.5f
            path.reset()
            when (mood) {
                HAPPY -> {
                    path.moveTo(cx - 5f, cy - 1f)
                    path.quadTo(cx, cy + 4.2f, cx + 5f, cy - 1f)
                }
                SAD -> {
                    path.moveTo(cx - 4.5f, cy + 2f)
                    path.quadTo(cx, cy - 1.6f, cx + 4.5f, cy + 2f)
                }
                CONFUSED -> {
                    path.moveTo(cx - 4.5f, cy + 0.6f)
                    path.quadTo(cx - 1f, cy - 1.5f, cx + 1.5f, cy + 0.8f)
                    path.quadTo(cx + 3f, cy + 2f, cx + 4.6f, cy - 0.2f)
                }
                else -> {
                    path.moveTo(cx - 4.4f, cy)
                    path.quadTo(cx, cy + 3f, cx + 4.4f, cy)
                }
            }
            c.drawPath(path, line)
        }
    }

    private fun drawEye(c: Canvas, cx: Float, cy: Float, left: Boolean) {
        line.color = inkColor
        if (mood == HAPPY) {
            line.strokeWidth = 2.3f
            path.reset()
            path.moveTo(cx - 4.6f, cy + 2.2f)
            path.quadTo(cx, cy - 6.4f, cx + 4.6f, cy + 2.2f)
            c.drawPath(path, line)
            return
        }
        val open = if (mood == SHOCKED) 1f else openness
        if (open < 0.3f) {
            line.strokeWidth = 1.8f
            c.drawLine(cx - 4.4f, cy + 0.5f, cx + 4.4f, cy + 0.5f, line)
            return
        }
        var rx = 4.8f
        var ry = 6.1f
        if (mood == SHOCKED) {
            rx = 5.8f
            ry = 8f
        } else if (listening) {
            rx = 5.1f
            ry = 6.7f
        } else if (mood == CONFUSED) {
            if (left) {
                rx = 4.2f
                ry = 5.2f
            } else {
                rx = 5.2f
                ry = 6.8f
            }
        } else if (mood == SAD) {
            ry = 5.4f
        }
        ry *= open
        val lookX = when (mood) {
            CONFUSED -> -1.2f
            THINKING -> 1.6f
            else -> 0f
        }
        val lookY = when (mood) {
            THINKING -> -2.4f
            SAD -> 1.2f
            else -> 0.6f
        }
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        fill.shader = null
        fill.color = Color.WHITE
        c.drawOval(rect, fill)
        line.color = outlineSoft
        line.strokeWidth = 0.8f
        c.drawOval(rect, line)
        val pr = if (mood == SHOCKED) 1.9f else min(3.3f, ry * 0.92f)
        fill.color = inkColor
        c.drawCircle(cx + lookX, cy + lookY, pr, fill)
        if (open > 0.6f && pr > 2f) {
            fill.color = Color.WHITE
            c.drawCircle(cx + lookX - 1.2f, cy + lookY - 1.5f, 1.2f, fill)
            c.drawCircle(cx + lookX + 1.3f, cy + lookY + 1.1f, 0.65f, fill)
        }
    }

    private fun drawBrows(c: Canvas) {
        line.color = browColor
        line.strokeWidth = 1.5f
        var lr = 0f
        var rr = 0f
        when (mood) {
            SHOCKED -> {
                lr = 3.4f
                rr = 3.4f
            }
            HAPPY -> {
                lr = 1.2f
                rr = 1.2f
            }
            CONFUSED -> {
                lr = 0f
                rr = 3.8f
            }
            THINKING -> {
                lr = 0.5f
                rr = 2.6f
            }
            else -> if (listening) {
                lr = 1.5f
                rr = 1.5f
            }
        }
        path.reset()
        if (mood == SAD) {
            path.moveTo(35.2f, 31f)
            path.quadTo(39.5f, 29f, 44f, 26.4f)
            path.moveTo(56f, 26.4f)
            path.quadTo(60.5f, 29f, 64.8f, 31f)
        } else {
            path.moveTo(35.2f, 29.6f - lr)
            path.quadTo(39.5f, 27f - lr, 44f, 29.2f - lr)
            path.moveTo(56f, 29.2f - rr)
            path.quadTo(60.5f, 27f - rr, 64.8f, 29.6f - rr)
        }
        c.drawPath(path, line)
    }

    private fun drawStar(c: Canvas, cx: Float, cy: Float, r: Float) {
        if (r <= 0.2f) return
        path.reset()
        path.moveTo(cx, cy - r)
        path.quadTo(cx, cy, cx + r, cy)
        path.quadTo(cx, cy, cx, cy + r)
        path.quadTo(cx, cy, cx - r, cy)
        path.quadTo(cx, cy, cx, cy - r)
        path.close()
        c.drawPath(path, fill)
    }

    private fun drawIndicators(c: Canvas) {
        when (mood) {
            CONFUSED -> {
                textPaint.color = Color.parseColor("#F59E0B")
                c.drawText("?", 84f, 24f + sin(t * 5f) * 1.5f, textPaint)
            }
            SHOCKED -> {
                textPaint.color = Color.parseColor("#EF4444")
                c.drawText("!", 86f, 24f + sin(t * 30f) * 1.2f, textPaint)
                line.color = Color.parseColor("#FCA5A5")
                line.strokeWidth = 1.4f
                c.drawLine(84f, 30f, 92f, 26f, line)
                c.drawLine(86f, 38f, 95f, 38f, line)
                c.drawLine(16f, 26f, 8f, 22f, line)
                c.drawLine(14f, 36f, 5f, 36f, line)
            }
            THINKING -> {
                fill.shader = null
                fill.color = Color.argb(220, 255, 255, 255)
                for (i in 0..2) {
                    val r = 1.6f + i * 0.9f + 0.5f * sin(t * 4f + i)
                    c.drawCircle(76f + i * 7f, 16f - i * 5f, r, fill)
                }
            }
            SAD -> {
                fill.shader = null
                fill.color = Color.argb(200, 125, 211, 252)
                val ty = 44f + (t * 14f) % 12f
                c.drawCircle(34f, ty, 1.7f, fill)
            }
            HAPPY -> {
                fill.shader = null
                fill.color = sparkleColor
                val twinkle = 0.55f + 0.45f * sin(t * 12f)
                drawStar(c, 88f, 15f, 5.2f * twinkle)
                drawStar(c, 11f, 12f, 2.8f * (1.1f - twinkle * 0.6f))
            }
            else -> {
                fill.shader = null
                fill.color = sparkleColor
                drawStar(c, 88f, 15f, 3.2f * (0.6f + 0.4f * sin(t * 6f)))
            }
        }
    }
}
