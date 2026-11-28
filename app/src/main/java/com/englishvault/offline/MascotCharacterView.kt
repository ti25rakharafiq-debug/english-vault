package com.englishvault.offline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class MascotPersona(
    val id: Int,
    val name: String,
    val role: String,
    val coatColor: String,
    val hairColor: String,
    val skinColor: String,
    val ttsPitch: Float,
    val ttsRate: Float
)

class MascotCharacterView(
    context: Context,
    private val persona: MascotPersona
) : View(context) {

    enum class Mood { IDLE, HAPPY, SAD }

    var mood: Mood = Mood.IDLE
        set(value) {
            field = value
            moodStartMs = SystemClock.uptimeMillis()
            invalidate()
        }

    private enum class HandShape { RELAXED, OPEN, FIST, THUMB_UP, PEACE }

    private var moodStartMs = 0L
    private val bornMs = SystemClock.uptimeMillis()
    private var lastFrameMs = 0L
    private var talkStartMs = 0L
    private var talkEndMs = 0L
    private var blinkStartMs = 0L
    private var nextBlinkMs = bornMs + 900L + Random.nextInt(1600)

    // Urutan: siku kiri x,y | tangan kiri x,y | siku kanan x,y | tangan kanan x,y
    private val pose = floatArrayOf(56f, 167f, 58f, 188f, 144f, 167f, 142f, 188f)
    private val poseTarget = pose.copyOf()
    private var leftHand = HandShape.RELAXED
    private var rightHand = HandShape.RELAXED

    // Ekspresi dihaluskan supaya perpindahan mood tidak patah-patah.
    private var curve = 0.38f
    private var openAmt = 0f
    private var browK = 0f
    private var happyK = 0f
    private var sadK = 0f

    private val skin = Color.parseColor(persona.skinColor)
    private val coat = Color.parseColor(persona.coatColor)
    private val hair = Color.parseColor(persona.hairColor)
    private val skinShade = darken(skin, 0.84f)
    private val skinLine = darken(skin, 0.62f)
    private val coatShade = darken(coat, 0.74f)
    private val coatLine = darken(coat, 0.52f)
    private val coatLight = lighten(coat, 0.28f)
    private val hairLine = darken(hair, 0.56f)
    private val ink = Color.parseColor("#1E1B2E")
    private val pants = Color.parseColor("#334155")
    private val tieRed = Color.parseColor("#B91C1C")
    private val gold = Color.parseColor("#FBBF24")
    private val pinkTongue = Color.parseColor("#F472B6")
    private val irisColor = Color.parseColor("#4B3426")

    private val rect = RectF()
    private val work = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    // Gradasi dibuat sekali dalam koordinat desain, jadi tidak ada alokasi di onDraw.
    private val skinGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            90f, 66f, 66f,
            intArrayOf(lighten(skin, 0.22f), skin, darken(skin, 0.88f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val coatGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            60f, 0f, 140f, 0f,
            intArrayOf(darken(coat, 0.78f), lighten(coat, 0.12f), coat, darken(coat, 0.70f)),
            floatArrayOf(0f, 0.34f, 0.64f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val hairGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            60f, 30f, 140f, 130f,
            intArrayOf(lighten(hair, 0.30f), hair, darken(hair, 0.70f)),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val blushL = blushPaint(72f, 103f)
    private val blushR = blushPaint(128f, 103f)

    private val torsoPath = Path().apply {
        moveTo(86f, 129f)
        cubicTo(70f, 131f, 60f, 142f, 60f, 158f)
        lineTo(63f, 196f)
        quadTo(64f, 206f, 76f, 206f)
        lineTo(124f, 206f)
        quadTo(136f, 206f, 137f, 196f)
        lineTo(140f, 158f)
        cubicTo(140f, 142f, 130f, 131f, 114f, 129f)
        close()
    }

    companion object {
        val PERSONAS = listOf(
            MascotPersona(0, "Pak Budi", "Guru Klasik", "#D97706", "#E2E8F0", "#EDBB92", 0.85f, 0.90f),
            MascotPersona(1, "Bang Raka", "Bro Santai", "#7C3AED", "#0284C7", "#D9A074", 0.95f, 1.02f),
            MascotPersona(2, "Bu Sari", "Mentor Ramah", "#EAB308", "#94A3B8", "#F1C29C", 1.15f, 0.94f),
            MascotPersona(3, "Luna", "Gen-Z Slang", "#6D28D9", "#A855F7", "#F7CBAA", 1.28f, 1.05f)
        )
        private const val DESIGN_W = 200f
        private const val DESIGN_H = 246f
        private const val TOP_PAD = 6f
        private const val HAPPY_MS = 1900L
        private const val SAD_MS = 2100L
        private val CONFETTI = intArrayOf(
            0xFFF43F5E.toInt(), 0xFFF59E0B.toInt(), 0xFF22C55E.toInt(),
            0xFF38BDF8.toInt(), 0xFFA855F7.toInt()
        )

        private fun darken(c: Int, f: Float): Int = Color.argb(
            Color.alpha(c),
            (Color.red(c) * f).toInt().coerceIn(0, 255),
            (Color.green(c) * f).toInt().coerceIn(0, 255),
            (Color.blue(c) * f).toInt().coerceIn(0, 255)
        )

        private fun lighten(c: Int, f: Float): Int = Color.argb(
            Color.alpha(c),
            (Color.red(c) + (255 - Color.red(c)) * f).toInt().coerceIn(0, 255),
            (Color.green(c) + (255 - Color.green(c)) * f).toInt().coerceIn(0, 255),
            (Color.blue(c) + (255 - Color.blue(c)) * f).toInt().coerceIn(0, 255)
        )
    }

    init {
        contentDescription = "${persona.name}, ${persona.role}"
    }

    private fun blushPaint(cx: Float, cy: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cy, 13f,
            intArrayOf(Color.argb(210, 251, 113, 133), Color.argb(0, 251, 113, 133)),
            null, Shader.TileMode.CLAMP
        )
    }

    /** Opsional: gerakkan mulut selama durasi tertentu, misalnya saat TTS berbicara. */
    fun talk(durationMs: Long = 1600L) {
        talkStartMs = SystemClock.uptimeMillis()
        talkEndMs = talkStartMs + max(0L, durationMs)
        invalidate()
    }

    override fun performClick(): Boolean {
        talk()
        return super.performClick()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrameMs = 0L
        talk(1400L)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        setMeasuredDimension(
            resolveSize((104 * d).toInt(), widthMeasureSpec),
            resolveSize((136 * d).toInt(), heightMeasureSpec)
        )
    }

    // ---------- Helper gambar ----------

    private fun f(color: Int): Paint {
        fill.shader = null
        fill.color = color
        return fill
    }

    private fun stroke(width: Float, color: Int): Paint {
        line.strokeWidth = width
        line.color = color
        return line
    }

    private fun oval(c: Canvas, l: Float, t: Float, r: Float, b: Float, p: Paint) {
        rect.set(l, t, r, b)
        c.drawOval(rect, p)
    }

    // ---------- Frame ----------

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val now = SystemClock.uptimeMillis()
        if (mood == Mood.HAPPY && now - moodStartMs >= HAPPY_MS) mood = Mood.IDLE
        if (mood == Mood.SAD && now - moodStartMs >= SAD_MS) mood = Mood.IDLE

        val twoPi = (2.0 * PI).toFloat()
        val t = (now - bornMs) / 1000f
        val elapsed = max(0L, now - moodStartMs)
        val sec = elapsed / 1000f
        val dt = if (lastFrameMs == 0L) 16L else min(64L, max(0L, now - lastFrameMs))
        lastFrameMs = now

        val breath = sin(t * twoPi / 3.4f)
        val talking = mood == Mood.IDLE && now < talkEndMs
        val talkSec = (now - talkStartMs) / 1000f
        val mouthRaw = if (talking) {
            abs(sin(talkSec * 13f)) * (0.5f + 0.5f * abs(sin(talkSec * 4.3f)))
        } else 0f

        // Lompat: ancang-ancang, melayang, mendarat (squash & stretch)
        var lift = 0f
        var sx = 1f
        var sy = 1f
        if (mood == Mood.HAPPY && elapsed < 1300L) {
            val p = (elapsed % 650L) / 650f
            if (p < 0.16f || p > 0.84f) {
                val k = sin((if (p < 0.16f) p else p - 0.84f) / 0.16f * PI.toFloat())
                sy = 1f - 0.07f * k
                sx = 1f + 0.055f * k
            } else {
                val k = sin((p - 0.16f) / 0.68f * PI.toFloat())
                lift = 14f * k
                sy = 1f + 0.03f * k
                sx = 1f - 0.02f * k
            }
        }

        var headDx = 0f
        var faceDx = 0f
        var headDy = -1.3f * breath
        var tilt = sin(t * 0.9f) * 1.5f
        when (mood) {
            Mood.SAD -> {
                val decay = if (sec < 1.6f) 1f else max(0f, 1f - (sec - 1.6f) / 0.5f)
                val shake = sin(sec * twoPi * 2.1f) * decay
                headDx = shake * 3.2f
                faceDx = shake * 3.6f
                tilt = shake * 2.8f
                headDy += 4f * min(1f, sec / 0.3f)
            }
            Mood.HAPPY -> tilt = sin(sec * 9f) * 4.5f
            Mood.IDLE -> if (talking) headDy += sin(talkSec * 7f) * 1.1f
        }
        val hairSwing = -tilt * 0.6f + sin(t * 1.4f) * 1.2f

        // Ekspresi dihaluskan
        val e2 = 1f - exp(-dt / 90f)
        val e3 = 1f - exp(-dt / 45f)
        val tCurve = when (mood) { Mood.HAPPY -> 1f; Mood.SAD -> -0.85f; Mood.IDLE -> 0.38f }
        val tOpen = when {
            mood == Mood.HAPPY -> 0.7f + 0.15f * sin(sec * 14f)
            talking -> mouthRaw * 0.85f
            else -> 0f
        }
        val tBrow = when (mood) { Mood.HAPPY -> 1f; Mood.SAD -> -1f; Mood.IDLE -> 0f }
        curve += (tCurve - curve) * e2
        openAmt += (tOpen - openAmt) * e3
        browK += (tBrow - browK) * e2
        happyK += ((if (mood == Mood.HAPPY) 1f else 0f) - happyK) * e2
        sadK += ((if (mood == Mood.SAD) 1f else 0f) - sadK) * e2

        updatePose(t, sec, talking, talkSec)
        val ease = 1f - exp(-dt / 65f)
        for (i in pose.indices) pose[i] += (poseTarget[i] - pose[i]) * ease

        val lookX = sin(t * 0.7f) * 1.4f + sin(t * 0.31f) * 0.5f
        val lookY = sin(t * 0.5f) * 0.6f + 2.2f * sadK

        val unit = min(w / DESIGN_W, h / DESIGN_H)
        canvas.save()
        canvas.translate((w - DESIGN_W * unit) / 2f, (h - DESIGN_H * unit) / 2f)
        canvas.scale(unit, unit)
        canvas.translate(0f, TOP_PAD)

        val shadowHalf = 46f - lift * 1.1f
        oval(canvas, 100f - shadowHalf, 224f, 100f + shadowHalf, 235f, f(0x33000000))

        canvas.save()
        canvas.translate(0f, -lift)
        canvas.scale(sx, sy, 100f, 230f)
        canvas.rotate(sin(t * 1.1f) * 0.5f, 100f, 226f)

        canvas.save()
        applyHeadTransform(canvas, headDx, headDy, tilt)
        canvas.rotate(hairSwing, 100f, 56f)
        renderBackHair(canvas)
        canvas.restore()

        renderLegs(canvas)
        canvas.save()
        canvas.scale(1f, 1f + 0.012f * breath, 100f, 206f)
        renderTorso(canvas)
        canvas.restore()

        canvas.save()
        applyHeadTransform(canvas, headDx, headDy, tilt)
        renderHead(canvas, faceDx, eyeOpenness(now), lookX, lookY, elapsed)
        canvas.restore()

        val shoulderY = 148f - 0.9f * breath + if (mood == Mood.SAD) 3f else 0f
        renderArm(canvas, 68f, shoulderY, pose[0], pose[1], pose[2], pose[3], leftHand)
        renderArm(canvas, 132f, shoulderY, pose[4], pose[5], pose[6], pose[7], rightHand)
        if (mood == Mood.HAPPY && persona.id == 2) renderClapBurst(canvas, sec)
        canvas.restore()

        if (mood == Mood.HAPPY) renderCelebration(canvas, elapsed)
        canvas.restore()

        postInvalidateOnAnimation()
    }

    private fun applyHeadTransform(canvas: Canvas, dx: Float, dy: Float, tilt: Float) {
        canvas.translate(dx, dy)
        canvas.rotate(tilt, 100f, 124f)
    }

    private fun eyeOpenness(now: Long): Float {
        if (now >= nextBlinkMs) {
            blinkStartMs = now
            nextBlinkMs = now + if (Random.nextInt(100) < 16) 300L else 2400L + Random.nextInt(2400)
        }
        val e = now - blinkStartMs
        return when {
            e < 70L -> 1f - e / 70f
            e < 95L -> 0f
            e < 175L -> (e - 95L) / 80f
            else -> 1f
        }
    }

    private fun setPose(
        lex: Float, ley: Float, lhx: Float, lhy: Float,
        rex: Float, rey: Float, rhx: Float, rhy: Float
    ) {
        poseTarget[0] = lex
        poseTarget[1] = ley
        poseTarget[2] = lhx
        poseTarget[3] = lhy
        poseTarget[4] = rex
        poseTarget[5] = rey
        poseTarget[6] = rhx
        poseTarget[7] = rhy
    }

    private fun updatePose(t: Float, sec: Float, talking: Boolean, talkSec: Float) {
        leftHand = HandShape.RELAXED
        rightHand = HandShape.RELAXED
        val sway = sin(t * 1.8f) * 1.4f
        when (mood) {
            Mood.IDLE -> if (talking) {
                val g = sin(talkSec * 5f) * 4f
                setPose(56f, 167f, 58f - sway, 188f, 152f, 168f, 158f, 156f + g)
                rightHand = HandShape.OPEN
            } else {
                setPose(56f, 167f, 58f - sway, 188f, 144f, 167f, 142f + sway, 188f)
            }
            Mood.SAD -> setPose(62f, 171f, 90f, 191f, 138f, 171f, 110f, 191f)
            Mood.HAPPY -> {
                val wave = sin(sec * 15f) * 6f
                when (persona.id) {
                    0 -> {
                        setPose(46f, 140f, 36f + wave, 106f, 154f, 140f, 164f + wave, 106f)
                        leftHand = HandShape.OPEN
                        rightHand = HandShape.OPEN
                    }
                    1 -> {
                        val pump = abs(sin(sec * 9f)) * 13f
                        setPose(48f, 171f, 45f, 145f, 158f, 138f, 159f, 108f - pump)
                        leftHand = HandShape.THUMB_UP
                        rightHand = HandShape.FIST
                    }
                    2 -> {
                        val gap = abs(sin(sec * 13f)) * 11f
                        setPose(56f, 172f, 93f - gap, 160f, 144f, 172f, 107f + gap, 160f)
                    }
                    else -> {
                        setPose(46f, 140f, 36f + wave, 108f, 158f, 161f, 154f, 123f + wave * 0.4f)
                        leftHand = HandShape.OPEN
                        rightHand = HandShape.PEACE
                    }
                }
            }
        }
    }

    // ---------- Badan ----------

    private fun renderBackHair(c: Canvas) {
        when (persona.id) {
            2 -> {
                oval(c, 82f, 14f, 118f, 50f, hairGrad)
                c.drawOval(rect, stroke(1.4f, hairLine))
            }
            3 -> {
                oval(c, 50f, 34f, 150f, 134f, hairGrad)
                oval(c, 42f, 96f, 76f, 168f, hairGrad)
                oval(c, 124f, 96f, 158f, 168f, hairGrad)
            }
        }
    }

    private fun renderLegs(c: Canvas) {
        c.drawLine(88f, 200f, 88f, 221f, stroke(14f, pants))
        c.drawLine(112f, 200f, 112f, 221f, stroke(14f, pants))
        oval(c, 76f, 217f, 99f, 230f, f(ink))
        oval(c, 101f, 217f, 124f, 230f, f(ink))
        oval(c, 81f, 219f, 91f, 223f, f(0x44FFFFFF))
        oval(c, 106f, 219f, 116f, 223f, f(0x44FFFFFF))
    }

    private fun renderTorso(c: Canvas) {
        c.drawPath(torsoPath, coatGrad)
        c.drawPath(torsoPath, stroke(1.6f, coatLine))
        renderOutfit(c)
    }

    private fun renderOutfit(c: Canvas) {
        when (persona.id) {
            0 -> {
                work.reset()
                work.moveTo(86f, 129f)
                work.lineTo(100f, 162f)
                work.lineTo(114f, 129f)
                work.close()
                c.drawPath(work, f(Color.WHITE))
                work.reset()
                work.moveTo(97f, 141f)
                work.lineTo(103f, 141f)
                work.lineTo(105f, 168f)
                work.lineTo(100f, 174f)
                work.lineTo(95f, 168f)
                work.close()
                c.drawPath(work, f(tieRed))
                c.drawLine(86f, 129f, 96f, 168f, stroke(2f, coatLine))
                c.drawLine(114f, 129f, 104f, 168f, stroke(2f, coatLine))
                c.drawCircle(100f, 186f, 2.4f, f(coatLine))
                c.drawCircle(100f, 196f, 2.4f, f(coatLine))
            }
            1 -> {
                rect.set(78f, 116f, 122f, 150f)
                c.drawArc(rect, 0f, 180f, false, stroke(7f, coatShade))
                c.drawLine(94f, 141f, 93f, 164f, stroke(2.2f, Color.WHITE))
                c.drawLine(106f, 141f, 107f, 164f, stroke(2.2f, Color.WHITE))
                rect.set(80f, 178f, 120f, 198f)
                c.drawRoundRect(rect, 8f, 8f, f(coatShade))
                c.drawRoundRect(rect, 8f, 8f, stroke(1.4f, coatLine))
            }
            2 -> {
                work.reset()
                work.moveTo(88f, 129f)
                work.lineTo(100f, 154f)
                work.lineTo(112f, 129f)
                work.close()
                c.drawPath(work, f(Color.WHITE))
                c.drawLine(100f, 154f, 100f, 204f, stroke(1.8f, coatLine))
                c.drawLine(88f, 129f, 98f, 160f, stroke(2f, coatShade))
                c.drawLine(112f, 129f, 102f, 160f, stroke(2f, coatShade))
                c.drawCircle(112f, 156f, 4.2f, f(tieRed))
                c.drawCircle(106f, 178f, 2.2f, f(coatLine))
                c.drawCircle(106f, 192f, 2.2f, f(coatLine))
            }
            else -> {
                work.reset()
                work.moveTo(89f, 129f)
                work.lineTo(100f, 150f)
                work.lineTo(111f, 129f)
                work.close()
                c.drawPath(work, f(Color.WHITE))
                c.drawLine(100f, 150f, 100f, 204f, stroke(2f, coatLine))
                c.drawCircle(84f, 178f, 6.5f, f(coatLight))
                c.drawCircle(84f, 178f, 6.5f, stroke(1.2f, coatLine))
                sparkle(c, 84f, 178f, 3.6f, 0xFFFFFFFF.toInt())
            }
        }
    }

    // ---------- Kepala ----------

    private fun renderHead(c: Canvas, faceDx: Float, eyeOpen: Float, lookX: Float, lookY: Float, elapsed: Long) {
        c.drawRect(91f, 118f, 109f, 134f, f(skinShade))
        oval(c, 52f, 80f, 65f, 103f, f(skinShade))
        oval(c, 135f, 80f, 148f, 103f, f(skinShade))
        oval(c, 55f, 40f, 145f, 128f, skinGrad)
        c.drawOval(rect, stroke(1.6f, skinLine))

        c.save()
        c.translate(faceDx, 0f)

        val blushAlpha = ((0.35f + 0.5f * happyK + 0.15f * sadK) * 255f).toInt().coerceIn(0, 255)
        blushL.alpha = blushAlpha
        blushR.alpha = blushAlpha
        c.drawCircle(72f, 103f, 13f, blushL)
        c.drawCircle(128f, 103f, 13f, blushR)

        renderEye(c, 82f, 90f, eyeOpen, lookX, lookY)
        renderEye(c, 118f, 90f, eyeOpen, lookX, lookY)
        renderBrows(c)
        if (persona.id != 0) {
            work.reset()
            work.moveTo(98f, 99f)
            work.quadTo(100f, 102f, 102f, 99f)
            c.drawPath(work, stroke(1.7f, skinLine))
        }
        renderMouth(c)
        if (persona.id == 0) renderMustache(c)
        if (persona.id == 0 || persona.id == 2) renderGlasses(c)
        if (sadK > 0.5f) renderTear(c, elapsed)
        c.restore()

        renderFrontHair(c)
    }

    private fun renderEye(c: Canvas, cx: Float, cy: Float, open: Float, lx: Float, ly: Float) {
        if (happyK > 0.55f) {
            work.reset()
            work.moveTo(cx - 7.5f, cy + 3f)
            work.quadTo(cx, cy - 9f, cx + 7.5f, cy + 3f)
            c.drawPath(work, stroke(3.2f, ink))
            return
        }
        val ry = 10f * max(0.1f, open) * (1f - 0.12f * sadK)
        oval(c, cx - 8.5f, cy - ry, cx + 8.5f, cy + ry, f(Color.WHITE))
        c.drawOval(rect, stroke(1.2f, skinLine))
        val ix = cx + lx
        val iy = cy + ly
        val iryR = max(0.6f, min(6.4f, ry - 0.5f))
        oval(c, ix - 6f, iy - iryR, ix + 6f, iy + iryR, f(irisColor))
        oval(c, ix - 3.3f, iy - iryR * 0.55f, ix + 3.3f, iy + iryR * 0.55f, f(ink))
        if (open > 0.5f) {
            c.drawCircle(ix - 2.2f, iy - 2.6f, 1.9f, f(Color.WHITE))
            c.drawCircle(ix + 2.3f, iy + 2.3f, 0.9f, f(0xBBFFFFFF.toInt()))
        }
        rect.set(cx - 8.5f, cy - ry, cx + 8.5f, cy + ry)
        c.drawArc(rect, 195f, 150f, false, stroke(2.4f, ink))
    }

    private fun renderBrows(c: Canvas) {
        val lift = max(0f, browK) * 4f
        val worry = max(0f, -browK) * 6f
        val outer = 77f + worry * 0.5f - lift
        val inner = 75f - worry - lift
        val p = stroke(3.2f, darken(hair, 0.5f))
        c.drawLine(73f, outer, 90f, inner, p)
        c.drawLine(127f, outer, 110f, inner, p)
    }

    private fun renderMouth(c: Canvas) {
        val halfW = 8.5f + 3.5f * max(0f, curve)
        val cy = 111f - curve * 3f
        val ctrl = cy + curve * 9f
        val lowerCtrl = ctrl + openAmt * 15f
        work.reset()
        work.moveTo(100f - halfW, cy)
        work.quadTo(100f, ctrl, 100f + halfW, cy)
        work.quadTo(100f, lowerCtrl, 100f - halfW, cy)
        work.close()
        if (openAmt > 0.04f) {
            val a = (min(1f, openAmt * 4f) * 255f).toInt()
            c.drawPath(work, f(Color.argb(a, 120, 20, 40)))
            if (openAmt > 0.3f) {
                val lowerMid = cy + (lowerCtrl - cy) * 0.5f
                oval(c, 95.8f, lowerMid - 3.6f, 104.2f, lowerMid - 0.4f, f(pinkTongue))
            }
        }
        c.drawPath(work, stroke(2.3f, ink))
    }

    private fun renderMustache(c: Canvas) {
        work.reset()
        work.moveTo(100f, 103f)
        work.cubicTo(95f, 99f, 86f, 100f, 84f, 106f)
        work.cubicTo(90f, 108f, 97f, 107f, 100f, 105f)
        work.cubicTo(103f, 107f, 110f, 108f, 116f, 106f)
        work.cubicTo(114f, 100f, 105f, 99f, 100f, 103f)
        work.close()
        c.drawPath(work, hairGrad)
        c.drawPath(work, stroke(1.2f, hairLine))
    }

    private fun renderGlasses(c: Canvas) {
        c.drawCircle(82f, 90f, 13f, f(0x1AFFFFFF))
        c.drawCircle(118f, 90f, 13f, f(0x1AFFFFFF))
        val p = stroke(2.2f, ink)
        c.drawCircle(82f, 90f, 13f, p)
        c.drawCircle(118f, 90f, 13f, p)
        c.drawLine(94.5f, 89f, 105.5f, 89f, p)
        c.drawLine(69f, 88f, 57f, 86f, p)
        c.drawLine(131f, 88f, 143f, 86f, p)
    }

    private fun renderTear(c: Canvas, elapsed: Long) {
        val p = (elapsed % 1100L) / 1100f
        val x = 80f
        val y = 101f + p * 22f
        val alpha = (255f * (1f - p) * sadK).toInt().coerceIn(0, 255)
        oval(c, x - 2.4f, y - 3.6f, x + 2.4f, y + 3.6f, f(Color.argb(alpha, 125, 211, 252)))
    }

    private fun renderFrontHair(c: Canvas) {
        when (persona.id) {
            0 -> {
                work.reset()
                work.moveTo(55f, 84f)
                work.cubicTo(50f, 52f, 74f, 36f, 100f, 36f)
                work.cubicTo(126f, 36f, 150f, 52f, 145f, 84f)
                work.cubicTo(142f, 72f, 134f, 64f, 124f, 60f)
                work.cubicTo(112f, 56f, 88f, 56f, 76f, 60f)
                work.cubicTo(66f, 64f, 58f, 72f, 55f, 84f)
                work.close()
                c.drawPath(work, hairGrad)
                c.drawPath(work, stroke(1.4f, hairLine))
            }
            1 -> {
                work.reset()
                work.moveTo(52f, 70f)
                work.cubicTo(48f, 38f, 74f, 26f, 100f, 26f)
                work.cubicTo(126f, 26f, 152f, 38f, 148f, 70f)
                work.close()
                c.drawPath(work, hairGrad)
                c.drawPath(work, stroke(1.4f, hairLine))
                rect.set(50f, 56f, 150f, 72f)
                c.drawRoundRect(rect, 7f, 7f, f(lighten(hair, 0.25f)))
                c.drawRoundRect(rect, 7f, 7f, stroke(1.4f, hairLine))
                for (i in 0 until 8) {
                    val x = 58f + i * 12f
                    c.drawLine(x, 58f, x, 70f, stroke(1.2f, Color.argb(70, 0, 0, 0)))
                }
                c.drawCircle(100f, 22f, 9f, f(lighten(hair, 0.55f)))
                c.drawCircle(100f, 22f, 9f, stroke(1.4f, hairLine))
            }
            2 -> {
                work.reset()
                work.moveTo(54f, 90f)
                work.cubicTo(48f, 52f, 72f, 34f, 100f, 34f)
                work.cubicTo(128f, 34f, 152f, 52f, 146f, 90f)
                work.cubicTo(142f, 74f, 134f, 62f, 124f, 58f)
                work.cubicTo(108f, 72f, 82f, 70f, 66f, 62f)
                work.cubicTo(60f, 68f, 56f, 78f, 54f, 90f)
                work.close()
                c.drawPath(work, hairGrad)
                c.drawPath(work, stroke(1.4f, hairLine))
            }
            else -> {
                work.reset()
                work.moveTo(52f, 92f)
                work.cubicTo(46f, 50f, 72f, 32f, 100f, 32f)
                work.cubicTo(128f, 32f, 154f, 50f, 148f, 92f)
                work.cubicTo(146f, 76f, 140f, 66f, 132f, 62f)
                work.cubicTo(120f, 72f, 108f, 68f, 100f, 56f)
                work.cubicTo(92f, 68f, 80f, 72f, 68f, 62f)
                work.cubicTo(60f, 66f, 54f, 76f, 52f, 92f)
                work.close()
                c.drawPath(work, hairGrad)
                c.drawPath(work, stroke(1.4f, hairLine))
                c.drawCircle(130f, 50f, 4.2f, f(gold))
                c.drawCircle(130f, 50f, 4.2f, stroke(1f, hairLine))
            }
        }
    }

    // ---------- Lengan & tangan ----------

    private fun renderArm(
        c: Canvas, sx: Float, sy: Float,
        ex: Float, ey: Float, hx: Float, hy: Float, shape: HandShape
    ) {
        work.reset()
        work.moveTo(sx, sy)
        work.quadTo(ex, ey, hx, hy)
        c.drawPath(work, stroke(13.4f, coatLine))
        c.drawPath(work, stroke(10.6f, coat))
        c.drawPath(work, stroke(3f, Color.argb(60, 255, 255, 255)))
        renderHand(c, hx, hy, shape)
    }

    private fun renderHand(c: Canvas, x: Float, y: Float, shape: HandShape) {
        when (shape) {
            HandShape.THUMB_UP -> {
                oval(c, x - 2.8f, y - 13f, x + 2.8f, y - 3f, f(skin))
                c.drawOval(rect, stroke(1.1f, skinLine))
            }
            HandShape.PEACE -> {
                c.drawLine(x - 2.6f, y - 4f, x - 4.8f, y - 14f, stroke(4f, skinLine))
                c.drawLine(x + 2.6f, y - 4f, x + 4.8f, y - 14f, stroke(4f, skinLine))
                c.drawLine(x - 2.6f, y - 4f, x - 4.8f, y - 14f, stroke(2.6f, skin))
                c.drawLine(x + 2.6f, y - 4f, x + 4.8f, y - 14f, stroke(2.6f, skin))
            }
            HandShape.OPEN -> {
                c.drawCircle(x - 4.6f, y - 6.4f, 2.7f, f(skin))
                c.drawCircle(x, y - 8f, 2.7f, f(skin))
                c.drawCircle(x + 4.6f, y - 6.4f, 2.7f, f(skin))
            }
            else -> {}
        }
        c.drawCircle(x, y, 6.8f, f(skin))
        c.drawCircle(x, y, 6.8f, stroke(1.3f, skinLine))
        if (shape == HandShape.FIST) {
            c.drawLine(x - 3.2f, y - 1.5f, x + 3.2f, y - 1.5f, stroke(1.2f, skinLine))
            c.drawLine(x - 3.2f, y + 1.5f, x + 3.2f, y + 1.5f, stroke(1.2f, skinLine))
        }
    }

    // ---------- Efek ----------

    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        val p = stroke(1.8f, color)
        c.drawLine(x - r, y, x + r, y, p)
        c.drawLine(x, y - r, x, y + r, p)
    }

    private fun renderClapBurst(c: Canvas, sec: Float) {
        val k = abs(sin(sec * 13f))
        if (k > 0.35f) return
        val p = stroke(2.2f, gold)
        for (a in 0 until 5) {
            val ang = (-0.2f + a * 0.6f - 1.2f) * PI.toFloat() / 1.6f - PI.toFloat() / 2f
            val r1 = 11f
            val r2 = 18f
            c.drawLine(100f + cos(ang) * r1, 156f + sin(ang) * r1, 100f + cos(ang) * r2, 156f + sin(ang) * r2, p)
        }
    }

    private fun renderCelebration(c: Canvas, elapsed: Long) {
        val sec = elapsed / 1000f
        val fade = if (elapsed > HAPPY_MS - 400L) max(0f, (HAPPY_MS - elapsed) / 400f) else 1f
        val alpha = (255f * fade).toInt().coerceIn(0, 255)
        for (i in 0 until 16) {
            val x = 20f + ((i * 37) % 160).toFloat() + sin(sec * 3f + i) * 6f
            val y = -10f + ((sec * 70f + i * 29f) % 210f)
            val col = CONFETTI[i % CONFETTI.size]
            fill.shader = null
            fill.color = (col and 0x00FFFFFF) or (alpha shl 24)
            c.save()
            c.rotate(sec * 220f + i * 40f, x, y)
            rect.set(x - 2.6f, y - 1.6f, x + 2.6f, y + 1.6f)
            c.drawRect(rect, fill)
            c.restore()
        }
        val pulse = 0.6f + 0.4f * sin(sec * 10f)
        val sc = Color.argb(alpha, 253, 224, 71)
        sparkle(c, 40f, 52f, 5f * pulse, sc)
        sparkle(c, 162f, 60f, 6f * pulse, sc)
        sparkle(c, 150f, 30f, 4f * pulse, sc)
    }
}
