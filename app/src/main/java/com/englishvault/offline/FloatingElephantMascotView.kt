package com.englishvault.offline

import android.animation.ValueAnimator
import android.app.Activity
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
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import android.view.ViewConfiguration
import android.view.animation.AnimationUtils
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import java.util.Random
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Maskot gajah ngambang: digambar penuh dengan Canvas (shading 3D lembut),
 * bisa di-drag, menempel ke tepi kiri/kanan saat dilepas, dan memicu klik jika hanya di-tap.
 */
class FloatingElephantMascotView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        const val VIEW_TAG = "ev_elephant_mascot"
        const val SIZE_DP = 84
        private const val PREFS = "ev_elephant_mascot_prefs"
        private const val KEY_SIDE = "side"
        private const val KEY_Y = "y_frac"
        private const val UNIT = 100f
        private const val TWO_PI = 6.2831855f
    }

    private val density = resources.displayMetrics.density
    private val sizePx = (SIZE_DP * density).toInt()
    private val edgeMarginPx = 6f * density
    private val topLimitPx = 28f * density
    private val bottomLimitPx = 10f * density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val random = Random()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val trunkPath = Path()
    private val rect = RectF()
    private val measure = PathMeasure()
    private val pos = FloatArray(2)
    private val tan = FloatArray(2)

    private val inkColor = Color.parseColor("#1E293B")
    private val outlineSoft = Color.argb(150, 95, 119, 153)
    private val skinMid = Color.parseColor("#A9BDD6")
    private val footColor = Color.parseColor("#8FA7C6")
    private val earInner = Color.argb(185, 249, 168, 212)
    private val cheekColor = Color.argb(105, 249, 168, 212)
    private val browColor = Color.parseColor("#5B7394")
    private val bowColor = Color.parseColor("#F472B6")
    private val bowKnot = Color.parseColor("#DB2777")
    private val scarfDark = Color.parseColor("#047857")
    private val scarfTail = Color.parseColor("#10B981")
    private val sparkleColor = Color.argb(235, 251, 191, 36)
    private val wrinkleColor = Color.argb(120, 79, 102, 138)
    private val trunkDark = Color.parseColor("#8DA4C3")
    private val highlightColor = Color.argb(110, 255, 255, 255)
    private val tuskStroke = Color.parseColor("#E3CF9F")
    private val shadowColor = Color.argb(46, 15, 23, 42)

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
    private val tuskShader = LinearGradient(
        0f, 50f, 0f, 68f,
        Color.parseColor("#FFFDF5"), Color.parseColor("#EBD9B0"), Shader.TileMode.CLAMP
    )

    private var phase = 0f
    private var earPhase = 0f
    private var earAmp = 5f
    private var tilt = 0f
    private var tiltTarget = 0f
    private var openness = 1f
    private var blinkStart = 0L
    private var nextBlink = 0L
    private var lastTick = 0L
    private var excitedUntil = 0L
    private var dragging = false

    private var side = 1          // 0 = kiri, 1 = kanan
    private var yFrac = 0.55f     // posisi vertikal relatif (0..1)
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0f
    private var startY = 0f

    init {
        tag = VIEW_TAG
        isClickable = true
        contentDescription = "Maskot gajah EnglishVault. Ketuk untuk membuka menu pintasan, seret untuk memindahkan."
        side = prefs.getInt(KEY_SIDE, 1)
        yFrac = prefs.getFloat(KEY_Y, 0.55f).coerceIn(0f, 1f)
    }

    private val animator: ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { va ->
            phase = va.animatedValue as Float
            stepAnimation()
            invalidate()
        }
    }

    private val parentLayoutListener = View.OnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
        if ((r - l) != (oldR - oldL) || (b - t) != (oldB - oldT)) {
            applySnappedPosition(false)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(sizePx, sizePx)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val now = AnimationUtils.currentAnimationTimeMillis()
        lastTick = now
        nextBlink = now + 1400L
        (parent as? View)?.addOnLayoutChangeListener(parentLayoutListener)
        if (!animator.isStarted) animator.start()
        post { applySnappedPosition(false) }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        (parent as? View)?.removeOnLayoutChangeListener(parentLayoutListener)
        super.onDetachedFromWindow()
    }

    private fun stepAnimation() {
        val now = AnimationUtils.currentAnimationTimeMillis()
        val excited = dragging || now < excitedUntil
        val dt = (now - lastTick).coerceIn(0L, 64L) / 1000f
        lastTick = now
        earPhase += dt * (if (excited) 15f else 4.4f)
        earAmp += ((if (excited) 14f else 5f) - earAmp) * 0.12f
        tilt += (tiltTarget - tilt) * 0.2f
        if (!dragging) tiltTarget *= 0.85f

        if (blinkStart == 0L && now >= nextBlink) blinkStart = now
        if (blinkStart != 0L) {
            val p = (now - blinkStart) / 170f
            if (p >= 1f) {
                blinkStart = 0L
                nextBlink = now + 1800L + random.nextInt(3200)
                openness = 1f
            } else {
                openness = abs(2f * p - 1f)
            }
        }
    }

    // ------------------------------------------------------------------ gambar

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = AnimationUtils.currentAnimationTimeMillis()
        val happy = now < excitedUntil
        val wide = dragging
        val bob = sin(phase * TWO_PI) * (if (dragging || happy) 2.2f else 1.4f)
        val sway = sin(phase * TWO_PI + 1.2f)
        val earAngle = sin(earPhase) * earAmp
        val lookX = (tilt * 0.09f).coerceIn(-1.3f, 1.3f)

        val s = width / UNIT
        canvas.save()
        canvas.scale(s, s)

        // bayangan lantai (mengecil saat karakter naik)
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

        // telinga lebar (di belakang kepala)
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

        // pipi merona
        fill.color = cheekColor
        canvas.drawCircle(32f, 48f, 4.3f, fill)
        canvas.drawCircle(68f, 48f, 4.3f, fill)

        // syal hijau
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

        // gading
        fill.shader = tuskShader
        line.color = tuskStroke
        line.strokeWidth = 0.8f
        path.reset()
        path.moveTo(42f, 51f)
        path.quadTo(34.5f, 59f, 38.5f, 67f)
        path.quadTo(43.5f, 60.5f, 45.5f, 52f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, line)
        path.reset()
        path.moveTo(58f, 51f)
        path.quadTo(65.5f, 59f, 61.5f, 67f)
        path.quadTo(56.5f, 60.5f, 54.5f, 52f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, line)
        fill.shader = null

        // belalai melengkung (bergoyang)
        trunkPath.reset()
        trunkPath.moveTo(50f, 47f)
        trunkPath.cubicTo(48f, 60f, 48f, 76f, 58f + sway * 1.5f, 77f)
        trunkPath.cubicTo(65f + sway * 2f, 78f, 70f + sway * 3f, 70f, 67f + sway * 3f, 63f)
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
        val marks = floatArrayOf(0.30f, 0.45f, 0.60f, 0.75f)
        for (f in marks) {
            measure.getPosTan(len * f, pos, tan)
            val nx = -tan[1]
            val ny = tan[0]
            canvas.drawLine(
                pos[0] - nx * 3.6f, pos[1] - ny * 3.6f,
                pos[0] + nx * 3.6f, pos[1] + ny * 3.6f, line
            )
        }
        canvas.save()
        canvas.translate(-1.8f, -0.6f)
        line.color = highlightColor
        line.strokeWidth = 2.6f
        canvas.drawPath(trunkPath, line)
        canvas.restore()
        fill.color = Color.parseColor("#4A607F")
        canvas.drawCircle(67f + sway * 3f, 62.6f, 1.5f, fill)

        // jambul kecil di atas kepala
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

        // pita kecil di kepala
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
        drawEye(canvas, 40f, 38f, happy, wide, lookX)
        drawEye(canvas, 60f, 38f, happy, wide, lookX)
        val raise = if (wide) 2.2f else if (happy) 1.2f else 0f
        line.color = browColor
        line.strokeWidth = 1.5f
        path.reset()
        path.moveTo(35.2f, 29.6f - raise)
        path.quadTo(39.5f, 27f - raise, 44f, 29.2f - raise)
        path.moveTo(56f, 29.2f - raise)
        path.quadTo(60.5f, 27f - raise, 64.8f, 29.6f - raise)
        canvas.drawPath(path, line)

        // kilau bintang
        val twinkle = 0.55f + 0.45f * sin(phase * TWO_PI * 2f)
        fill.color = sparkleColor
        drawStar(canvas, 88f, 15f, 5.2f * twinkle)
        drawStar(canvas, 11f, 12f, 2.8f * (1.1f - twinkle * 0.6f))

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

    private fun drawEye(canvas: Canvas, cx: Float, cy: Float, happy: Boolean, wide: Boolean, lookX: Float) {
        line.color = inkColor
        if (happy) {
            line.strokeWidth = 2.3f
            path.reset()
            path.moveTo(cx - 4.6f, cy + 2.2f)
            path.quadTo(cx, cy - 6.4f, cx + 4.6f, cy + 2.2f)
            canvas.drawPath(path, line)
            return
        }
        if (openness < 0.3f) {
            line.strokeWidth = 1.8f
            canvas.drawLine(cx - 4.4f, cy + 0.5f, cx + 4.4f, cy + 0.5f, line)
            return
        }
        val rx = if (wide) 5.3f else 4.8f
        val ry = (if (wide) 7f else 6.1f) * openness
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        fill.shader = null
        fill.color = Color.WHITE
        canvas.drawOval(rect, fill)
        line.color = outlineSoft
        line.strokeWidth = 0.8f
        canvas.drawOval(rect, line)
        val pr = minOf(if (wide) 3.8f else 3.3f, ry * 0.92f)
        fill.color = inkColor
        canvas.drawCircle(cx + lookX, cy + 0.6f, pr, fill)
        if (openness > 0.6f) {
            fill.color = Color.WHITE
            canvas.drawCircle(cx + lookX - 1.2f, cy - 1.0f, 1.2f, fill)
            canvas.drawCircle(cx + lookX + 1.3f, cy + 1.7f, 0.65f, fill)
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

    // ------------------------------------------------------------ interaksi

    override fun performClick(): Boolean {
        excitedUntil = AnimationUtils.currentAnimationTimeMillis() + 1100L
        animate().cancel()
        animate().scaleX(1.12f).scaleY(0.9f).setDuration(110L).withEndAction {
            animate().scaleX(1f).scaleY(1f).setDuration(380L)
                .setInterpolator(OvershootInterpolator(3.2f)).start()
        }.start()
        return super.performClick()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        return when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animate().cancel()
                downRawX = e.rawX
                downRawY = e.rawY
                startX = x
                startY = y
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(true)
                animate().scaleX(0.93f).scaleY(0.93f).setDuration(90L).start()
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downRawX
                val dy = e.rawY - downRawY
                if (!dragging && hypot(dx, dy) > touchSlop) {
                    dragging = true
                    animate().cancel()
                    animate().scaleX(1.08f).scaleY(1.08f).setDuration(120L).start()
                }
                if (dragging) {
                    val p = parent as? View
                    if (p != null) {
                        val nx = (startX + dx).coerceIn(0f, max(0f, (p.width - width).toFloat()))
                        val ny = (startY + dy).coerceIn(0f, max(0f, (p.height - height).toFloat()))
                        tiltTarget = ((nx - x) * 1.4f + tiltTarget * 0.6f).coerceIn(-16f, 16f)
                        x = nx
                        y = ny
                    }
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (dragging) {
                    dragging = false
                    tiltTarget = 0f
                    snapToEdge()
                } else {
                    performClick()
                }
                true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (dragging) {
                    dragging = false
                    tiltTarget = 0f
                    snapToEdge()
                } else {
                    animate().scaleX(1f).scaleY(1f).setDuration(160L).start()
                }
                true
            }
            else -> super.onTouchEvent(e)
        }
    }

    private fun snapToEdge() {
        val p = parent as? View ?: return
        if (p.width <= 0 || p.height <= 0) return
        val centerX = x + width / 2f
        side = if (centerX < p.width / 2f) 0 else 1
        val minY = topLimitPx
        val maxY = p.height - height - bottomLimitPx
        yFrac = if (maxY > minY) ((y - minY) / (maxY - minY)).coerceIn(0f, 1f) else 0.5f
        prefs.edit().putInt(KEY_SIDE, side).putFloat(KEY_Y, yFrac).apply()
        applySnappedPosition(true)
    }

    private fun applySnappedPosition(withAnimation: Boolean) {
        val p = parent as? View ?: return
        val pw = p.width
        val ph = p.height
        if (pw <= 0 || ph <= 0 || width <= 0 || height <= 0) return
        val targetX = if (side == 0) edgeMarginPx else (pw - width - edgeMarginPx)
        val minY = topLimitPx
        val maxY = max(minY, ph - height - bottomLimitPx)
        val targetY = (minY + (maxY - minY) * yFrac).coerceIn(minY, maxY)
        if (withAnimation) {
            animate().cancel()
            animate().x(targetX).y(targetY).scaleX(1f).scaleY(1f)
                .setDuration(380L).setInterpolator(OvershootInterpolator(1.4f)).start()
        } else {
            x = targetX
            y = targetY
        }
    }

    private fun openElephantShortcutMenu() {
        var ctx: Context? = context
        while (ctx is android.content.ContextWrapper && ctx !is Activity) ctx = ctx.baseContext
        val act = ctx as? Activity ?: return
        if (act.isFinishing) return
        val items = arrayOf(
            "📞 Video Call Gajah",
            "📚 Belajar & Grammar",
            "🗣️ Slang & Bahasa Asli",
            "🎮 Game Bahasa Inggris",
            "🌐 Translate & Kamus",
            "✨ Smart Tutor AI"
        )
        android.app.AlertDialog.Builder(act)
            .setTitle("🐘 Pintasan Maskot Gajah")
            .setItems(items) { dlg, which ->
                dlg.dismiss()
                val chosen = items.getOrElse(which) { "" }
                if (chosen == "📞 Video Call Gajah") {
                    (act as? MainActivity)?.openMascotVideoCall()
                    return@setItems
                }
                if (act is MainActivity) {
                    val tabIndex = when (which) {
                        1 -> 0
                        2 -> 1
                        3 -> 2
                        4 -> 3
                        5 -> 4
                        else -> 0
                    }
                    try {
                        val field = MainActivity::class.java.getDeclaredField("activeTab")
                        field.isAccessible = true
                        field.setInt(act, tabIndex)
                        val renderMethod = MainActivity::class.java.getDeclaredMethod("renderScreen")
                        renderMethod.isAccessible = true
                        renderMethod.invoke(act)
                    } catch (_: Throwable) {
                        Toast.makeText(act, "Buka tab: $chosen", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }
}
