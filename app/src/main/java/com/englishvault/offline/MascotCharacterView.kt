package com.englishvault.offline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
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
    private val pose = floatArrayOf(54f, 167f, 55f, 188f, 146f, 167f, 145f, 188f)
    private val poseTarget = pose.copyOf()
    private var leftHand = HandShape.RELAXED
    private var rightHand = HandShape.RELAXED

    private val skin = Color.parseColor(persona.skinColor)
    private val coat = Color.parseColor(persona.coatColor)
    private val hair = Color.parseColor(persona.hairColor)

    private val skinShade = darken(skin, 0.84f)
    private val skinLine = darken(skin, 0.62f)
    private val coatShade = darken(coat, 0.74f)
    private val coatLine = darken(coat, 0.52f)
    private val coatLight = lighten(coat, 0.28f)
    private val hairShade = darken(hair, 0.76f)
    private val hairLine = darken(hair, 0.56f)
    private val ink = Color.parseColor("#1E1B2E")

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    // Gradasi dibuat sekali dalam koordinat desain, jadi tidak ada alokasi di onDraw.
    private val skinGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            88f, 68f, 68f,
            intArrayOf(lighten(skin, 0.24f), skin, darken(skin, 0.86f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val coatGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            58f, 0f, 142f, 0f,
            intArrayOf(darken(coat, 0.78f), lighten(coat, 0.14f), coat, darken(coat, 0.70f)),
            floatArrayOf(0f, 0.34f, 0.64f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val hairGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            72f, 20f, 128f, 150f,
            intArrayOf(lighten(hair, 0.30f), hair, darken(hair, 0.70f)),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
        )
    }
    private val blushGradLeft = blushPaint(76f, 97f)
    private val blushGradRight = blushPaint(124f, 97f)

    private val headPath = Path().apply {
        moveTo(100f, 40f)
        cubicTo(124f, 40f, 139f, 56f, 139f, 79f)
        cubicTo(139f, 104f, 121f, 123f, 100f, 123f)
        cubicTo(79f, 123f, 61f, 104f, 61f, 79f)
        cubicTo(61f, 56f, 76f, 40f, 100f, 40f)
        close()
    }
    private val torsoPath = Path().apply {
        moveTo(87f, 128f)
        cubicTo(73f, 130f, 62f, 137f, 60f, 151f)
        lineTo(65f, 187f)
        quadTo(66f, 197f, 76f, 197f)
        lineTo(124f, 197f)
        quadTo(134f, 197f, 135f, 187f)
        lineTo(140f, 151f)
        cubicTo(138f, 137f, 127f, 130f, 113f, 128f)
        close()
    }
    private val work = Path()

    companion object {
        val PERSONAS = listOf(
            MascotPersona(0, "Pak Budi", "Guru Klasik", "#D97706", "#E2E8F0", "#EDBB92", 0.85f, 0.90f),
            MascotPersona(1, "Bang Raka", "Bro Santai", "#7C3AED", "#0284C7", "#D9A074", 0.95f, 1.02f),
            MascotPersona(2, "Bu Sari", "Mentor Ramah", "#EAB308", "#94A3B8", "#F1C29C", 1.15f, 0.94f),
            MascotPersona(3, "Luna", "Gen-Z Slang", "#6D28D9", "#A855F7", "#F7CBAA", 1.28f, 1.05f)
        )

        private const val DESIGN_W = 200f
        private const val DESIGN_H = 246f
        private const val TOP_PAD = 10f
        private const val HAPPY_MS = 1900L
        private const val SAD_MS = 2100L
        private val CONFETTI = intArrayOf(
            0xFFF43F5E.toInt(), 0xFFF59E0B.toInt(), 0xFF22C55E.toInt(),
            0xFF38BDF8.toInt(), 0xFFA855F7.toInt()
        )
    }

    init {
        contentDescription = "${persona.name}, ${persona.role}"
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val now = SystemClock.uptimeMillis()
        if (mood == Mood.HAPPY && now - moodStartMs >= HAPPY_MS) mood = Mood.IDLE
        if (mood == Mood.SAD && now - moodStartMs >= SAD_MS) mood = Mood.IDLE

        val t = (now - bornMs) / 1000f
        val elapsed = max(0L, now - moodStartMs)
        val sec = elapsed / 1000f
        val dt = if (lastFrameMs == 0L) 16L else min(64L, max(0L, now - lastFrameMs))
        lastFrameMs = now

        val breath = sin(t * 2f * PI.toFloat() / 3.4f)
        val talking = mood == Mood.IDLE && now < talkEndMs
        val talkSec = (now - talkStartMs) / 1000f
        val mouthOpen = if (talking) {
            abs(sin(talkSec * 13f)) * (0.5f + 0.5f * abs(sin(talkSec * 4.3f)))
        } else 0f

        // Lompat: ancang-ancang, melayang, mendarat (squash & stretch)
        var lift = 0f
        var scaleX = 1f
        var scaleY = 1f
        if (mood == Mood.HAPPY && elapsed < 1300L) {
            val p = (elapsed % 650L) / 650f
            if (p < 0.16f || p > 0.84f) {
                val k = sin((if (p < 0.16f) p else p - 0.84f) / 0.16f * PI.toFloat())
                scaleY = 1f - 0.065f * k
                scaleX = 1f + 0.050f * k
            } else {
                val k = sin((p - 0.16f) / 0.68f * PI.toFloat())
                lift = 13f * k
                scaleY = 1f + 0.020f * k
                scaleX = 1f - 0.014f * k
            }
        }

        var headDx = 0f
        var faceDx = 0f
        var headDy = -1.2f * breath
        var tilt = sin(t * 0.9f) * 1.4f
        when (mood) {
            Mood.SAD -> {
                val decay = if (sec < 1.6f) 1f else max(0f, 1f - (sec - 1.6f) / 0.5f)
                val shake = sin(sec * 2f * PI.toFloat() * 2.1f) * decay
                headDx = shake * 3.6f
                faceDx = shake * 4.6f
                tilt = shake * 3.2f
                headDy += 3.5f * min(1f, sec / 0.25f)
            }
            Mood.HAPPY -> tilt = sin(sec * 9f) * 4.5f
            Mood.IDLE -> if (talking) headDy += sin(talkSec * 7f) * 1.1f
        }

        updatePose(t, sec, talking, talkSec)
        val ease = 1f - exp(-dt / 65f)
        for (i in pose.indices) pose[i] += (poseTarget[i] - pose[i]) * ease

        val unit = min(w / DESIGN_W, h / DESIGN_H)
        canvas.save()
        canvas.translate((w - DESIGN_W * unit) / 2f, (h - DESIGN_H * unit) / 2f)
        canvas.scale(unit, unit)
        canvas.translate(0f, TOP_PAD)

        val shadowHalf = 50f - lift * 1.1f
        oval(canvas, 100f - shadowHalf, 222f, 100f + shadowHalf, 233f, solid(0x38000000))

        canvas.save()
        canvas.translate(0f, -lift)
        canvas.scale(scaleX, scaleY, 100f, 227f)

        canvas.save()
        applyHeadTransform(canvas, headDx, headDy, tilt)
        renderBackHair(canvas)
        canvas.restore()

        renderLegs(canvas)

        canvas.save()
        canvas.scale(1f, 1f + 0.014f * breath, 100f, 197f)
        renderTorso(canvas)
        canvas.restore()

        canvas.save()
        applyHeadTransform(canvas, headDx, headDy, tilt)
        renderHead(canvas, faceDx, eyeOpenness(now), mouthOpen, talking, sec)
        if (mood == Mood.SAD) renderTear(canvas, faceDx, elapsed)
        canvas.restore()

        val shoulderY = 147f - 0.9f * breath + if (mood == Mood.SAD) 3f else 0f
        renderArm(canvas, -1f, 69f, shoulderY, pose[0], pose[1], pose[2], pose[3], leftHand)
        renderArm(canvas, 1f, 131f, shoulderY, pose[4], pose[5], pose[6], pose[7], rightHand)
        if (mood == Mood.HAPPY && persona.id == 2) renderClapBurst(canvas, sec)

        canvas.restore()
        if (mood == Mood.HAPPY) renderCelebration(canvas, elapsed)
        canvas.restore()

        postInvalidateOnAnimation()
    }

    private fun applyHeadTransform(canvas: Canvas, dx: Float, dy: Float, tilt: Float) {
        canvas.translate(dx, dy)
        canvas.rotate(tilt, 100f, 118f)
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
                setPose(54f, 167f, 55f - sway, 188f, 152f, 169f, 158f, 156f + g)
                rightHand = HandShape.OPEN
            } else {
                setPose(54f, 167f, 55f - sway, 188f, 146f, 167f, 145f + sway, 188f)
            }
            Mood.SAD -> setPose(62f, 171f, 90f, 189f, 138f, 171f, 110f, 189f)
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
                        setPose(54f, 174f, 93f - gap, 160f, 146f, 174f, 107f + gap, 160f)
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

    private fun renderBackHair(canvas: Canvas) {
        when (persona.id) {
            2 -> {
                circle(canvas, 100f, 33f, 17f, hairGrad)
                circle(canvas, 100f, 33f, 17f, stroke(hairLine, 1.6f))
                curve(canvas, 89f, 29f, 100f, 18f, 112f, 30f, stroke(hairShade, 2f))
                canvas.drawLine(80f, 19f, 119f, 36f, stroke(Color.parseColor("#7C2D12"), 3f))
                circle(canvas, 79f, 18.5f, 4f, solid(Color.parseColor("#FB7185")))
                oval(canvas, 57f, 38f, 143f, 112f, hairGrad)
                oval(canvas, 57f, 38f, 143f, 112f, stroke(hairLine, 1.5f))
            }
            3 -> {
                work.reset()
                work.moveTo(100f, 31f)
                work.cubicTo(62f, 31f, 50f, 60f, 52f, 90f)
                work.cubicTo(54f, 119f, 38f, 142f, 50f, 164f)
                work.cubicTo(58f, 174f, 74f, 167f, 79f, 153f)
                work.lineTo(121f, 153f)
                work.cubicTo(126f, 167f, 142f, 174f, 150f, 164f)
                work.cubicTo(162f, 142f, 146f, 119f, 148f, 90f)
                work.cubicTo(150f, 60f, 138f, 31f, 100f, 31f)
                work.close()
                shape(canvas, hairGrad, hairLine)
                curve(canvas, 60f, 108f, 60f, 136f, 55f, 157f, stroke(hairShade, 2.4f))
                curve(canvas, 140f, 108f, 140f, 136f, 145f, 157f, stroke(hairShade, 2.4f))
            }
        }
    }

    private fun renderLegs(canvas: Canvas) {
        val skirt = persona.id >= 2
        if (skirt) {
            val legColor = if (persona.id == 3) Color.parseColor("#4B5563") else skinShade
            round(canvas, 82f, 198f, 94f, 220f, 5f, solid(legColor))
            round(canvas, 106f, 198f, 118f, 220f, 5f, solid(legColor))
            val skirtColor = Color.parseColor(if (persona.id == 2) "#9A3412" else "#374151")
            work.reset()
            work.moveTo(68f, 186f)
            work.lineTo(132f, 186f)
            work.cubicTo(136f, 194f, 140f, 201f, 142f, 208f)
            work.quadTo(100f, 217f, 58f, 208f)
            work.cubicTo(60f, 201f, 64f, 194f, 68f, 186f)
            work.close()
            shape(canvas, solid(skirtColor), darken(skirtColor, 0.62f))
            for (x in intArrayOf(80, 93, 107, 120)) {
                val px = x.toFloat()
                canvas.drawLine(px, 197f, px + (px - 100f) * 0.18f, 210f, stroke(darken(skirtColor, 0.72f), 1.8f))
            }
        } else {
            val pants = Color.parseColor(if (persona.id == 0) "#57534E" else "#1E40AF")
            round(canvas, 74f, 184f, 126f, 202f, 7f, solid(pants))
            round(canvas, 76f, 192f, 98f, 219f, 7f, solid(pants))
            round(canvas, 102f, 192f, 124f, 219f, 7f, solid(pants))
            canvas.drawLine(100f, 198f, 100f, 206f, stroke(darken(pants, 0.65f), 2f))
        }
        val shoe = Color.parseColor(
            when (persona.id) {
                0 -> "#4A2C17"
                1 -> "#F1F5F9"
                2 -> "#7F1D3A"
                else -> "#F9A8D4"
            }
        )
        val sole = if (persona.id % 2 == 1) Color.parseColor("#FFFFFF") else darken(shoe, 0.6f)
        for (left in floatArrayOf(69f, 102f)) {
            round(canvas, left, 213f, left + 29f, 227f, 7f, solid(shoe))
            round(canvas, left, 222f, left + 29f, 227f, 2.5f, solid(sole))
            round(canvas, left, 213f, left + 29f, 227f, 7f, stroke(darken(shoe, 0.55f), 1.4f))
        }
    }

    private fun renderTorso(canvas: Canvas) {
        if (persona.id == 1) {
            oval(canvas, 66f, 111f, 134f, 150f, solid(coatShade))
            oval(canvas, 66f, 111f, 134f, 150f, stroke(coatLine, 1.6f))
        }
        work.reset()
        work.addPath(torsoPath)
        shape(canvas, coatGrad, coatLine)
        // lipatan ketiak agar lengan terpisah dari badan
        curve(canvas, 72f, 152f, 76f, 163f, 73f, 176f, stroke(coatShade, 2f))
        curve(canvas, 128f, 152f, 124f, 163f, 127f, 176f, stroke(coatShade, 2f))

        when (persona.id) {
            0 -> triangle(canvas, 86f, 129f, 114f, 129f, 100f, 168f, solid(Color.parseColor("#F8FAFC")))
            2 -> triangle(canvas, 86f, 129f, 114f, 129f, 100f, 171f, solid(Color.parseColor("#FFF7ED")))
            3 -> {
                work.reset()
                work.moveTo(86f, 129f)
                work.lineTo(114f, 129f)
                work.lineTo(112f, 197f)
                work.lineTo(88f, 197f)
                work.close()
                canvas.drawPath(work, solid(Color.parseColor("#F5F3FF")))
            }
        }
        renderNeck(canvas)
        when (persona.id) {
            0 -> renderBudiOutfit(canvas)
            1 -> renderRakaOutfit(canvas)
            2 -> renderSariOutfit(canvas)
            else -> renderLunaOutfit(canvas)
        }
    }

    private fun renderNeck(canvas: Canvas) {
        round(canvas, 90f, 110f, 110f, 137f, 9f, solid(skin))
        oval(canvas, 90f, 114f, 110f, 129f, solid(skinShade))
    }

    private fun renderBudiOutfit(canvas: Canvas) {
        for (s in floatArrayOf(-1f, 1f)) {
            work.reset()
            work.moveTo(100f + s * 13f, 129f)
            work.lineTo(100f, 169f)
            work.lineTo(100f + s * 16f, 158f)
            work.lineTo(100f + s * 12f, 151f)
            work.lineTo(100f + s * 24f, 146f)
            work.close()
            shape(canvas, solid(coatLight), coatLine)
            triangle(canvas, 100f + s * 11f, 127f, 100f, 136f, 100f + s * 13f, 141f, solid(Color.WHITE))
        }
        val tie = Color.parseColor("#7F1D1D")
        triangle(canvas, 100f, 138f, 87f, 131f, 87f, 146f, solid(tie))
        triangle(canvas, 100f, 138f, 113f, 131f, 113f, 146f, solid(tie))
        round(canvas, 96.5f, 134.5f, 103.5f, 142f, 2.5f, solid(lighten(tie, 0.18f)))
        canvas.drawLine(100f, 169f, 100f, 195f, stroke(coatLine, 1.6f))
        circle(canvas, 105f, 177f, 2.6f, solid(coatLine))
        circle(canvas, 105f, 188f, 2.6f, solid(coatLine))
        round(canvas, 119f, 155f, 123f, 170f, 2f, solid(Color.parseColor("#1D4ED8")))
        canvas.drawLine(112f, 168f, 129f, 168f, stroke(coatLine, 2.2f))
    }

    private fun renderRakaOutfit(canvas: Canvas) {
        curve(canvas, 85f, 129f, 100f, 148f, 115f, 129f, stroke(coatShade, 6f))
        val cord = Color.parseColor("#EDE9FE")
        canvas.drawLine(93f, 141f, 91f, 165f, stroke(cord, 2.2f))
        canvas.drawLine(107f, 141f, 109f, 165f, stroke(cord, 2.2f))
        round(canvas, 89f, 163f, 93f, 170f, 2f, solid(cord))
        round(canvas, 107f, 163f, 111f, 170f, 2f, solid(cord))
        work.reset()
        work.moveTo(83f, 173f)
        work.lineTo(117f, 173f)
        work.lineTo(126f, 192f)
        work.lineTo(74f, 192f)
        work.close()
        shape(canvas, solid(coatShade), coatLine)
        // headphone melingkar di leher
        val shell = Color.parseColor("#1E293B")
        curve(canvas, 80f, 135f, 100f, 163f, 120f, 135f, stroke(shell, 4.5f))
        for (left in floatArrayOf(69f, 116f)) {
            round(canvas, left, 127f, left + 15f, 148f, 7f, solid(shell))
            round(canvas, left + 4f, 131f, left + 11f, 144f, 3.5f, solid(Color.parseColor("#22D3EE")))
        }
    }

    private fun renderSariOutfit(canvas: Canvas) {
        for (s in floatArrayOf(-1f, 1f)) {
            canvas.drawLine(100f + s * 14f, 130f, 100f, 171f, stroke(coatShade, 4.5f))
            work.reset()
            work.moveTo(100f + s * 10f, 127f)
            work.lineTo(100f, 138f)
            work.lineTo(100f + s * 14f, 146f)
            work.quadTo(100f + s * 20f, 136f, 100f + s * 10f, 127f)
            work.close()
            shape(canvas, solid(Color.WHITE), Color.parseColor("#D6C7B5"))
        }
        canvas.drawLine(100f, 171f, 100f, 195f, stroke(coatShade, 3f))
        for (i in 0..8) {
            val p = i / 8f
            val x = bezier(91f, 100f, 109f, p)
            val y = bezier(137f, 167f, 137f, p)
            circle(canvas, x, y, 2.3f, solid(Color.WHITE))
            circle(canvas, x, y, 2.3f, stroke(Color.parseColor("#CBB9A8"), 0.7f))
        }
        circle(canvas, 105f, 178f, 2.6f, solid(Color.parseColor("#78350F")))
        circle(canvas, 105f, 188f, 2.6f, solid(Color.parseColor("#78350F")))
        for (i in 0 until 5) {
            val a = i * 2f * PI.toFloat() / 5f
            circle(canvas, 121f + cos(a) * 4f, 154f + sin(a) * 4f, 3.2f, solid(Color.parseColor("#FB7185")))
        }
        circle(canvas, 121f, 154f, 2.4f, solid(Color.parseColor("#FEF3C7")))
    }

    private fun renderLunaOutfit(canvas: Canvas) {
        val pink = Color.parseColor("#F472B6")
        for (s in floatArrayOf(-1f, 1f)) {
            canvas.drawLine(100f + s * 14f, 131f, 100f + s * 12f, 195f, stroke(coatLine, 2.6f))
            work.reset()
            work.moveTo(100f + s * 12f, 128f)
            work.lineTo(100f + s * 25f, 136f)
            work.lineTo(100f + s * 13f, 154f)
            work.close()
            shape(canvas, solid(coatLight), pink)
        }
        star(canvas, 100f, 169f, 9.5f, solid(pink))
        curve(canvas, 90f, 125f, 100f, 133f, 110f, 125f, stroke(ink, 3.6f))
        circle(canvas, 100f, 132.5f, 3f, solid(pink))
        circle(canvas, 74f, 178f, 3.4f, solid(Color.parseColor("#FDE047")))
    }

    // ---------- Kepala & wajah ----------

    private fun renderHead(
        canvas: Canvas, faceDx: Float, eyeOpen: Float,
        mouthOpen: Float, talking: Boolean, sec: Float
    ) {
        for (x in floatArrayOf(61f, 139f)) {
            circle(canvas, x, 87f, 8.5f, solid(skin))
            circle(canvas, x, 87f, 8.5f, stroke(skinLine, 1.4f))
            circle(canvas, x, 87f, 3.8f, solid(skinShade))
        }
        canvas.drawPath(headPath, skinGrad)
        canvas.drawPath(headPath, stroke(skinLine, 1.5f))

        if (persona.id == 1) renderBeard(canvas, faceDx)

        canvas.save()
        canvas.translate(faceDx, 0f)
        oval(canvas, 66f, 90f, 86f, 104f, blushGradLeft)
        oval(canvas, 114f, 90f, 134f, 104f, blushGradRight)
        renderEyes(canvas, eyeOpen)
        curve(canvas, 99f, 94f, 105f, 99f, 98f, 100f, stroke(skinLine, 1.8f))
        renderMouth(canvas, mouthOpen, talking, sec)
        if (persona.id == 0) renderMustache(canvas)
        canvas.restore()

        renderFrontHair(canvas)

        canvas.save()
        canvas.translate(faceDx, 0f)
        renderBrows(canvas)
        if (persona.id == 2) renderGlasses(canvas)
        canvas.restore()

        if (persona.id == 2) {
            for (x in floatArrayOf(60f, 140f)) {
                circle(canvas, x, 98f, 3.4f, solid(Color.WHITE))
                circle(canvas, x, 98f, 3.4f, stroke(Color.parseColor("#B8A593"), 0.9f))
            }
        } else if (persona.id == 3) {
            star(canvas, 60f, 101f, 5f, solid(Color.parseColor("#FDE047")))
            star(canvas, 140f, 101f, 5f, solid(Color.parseColor("#FDE047")))
        }
    }

    private fun renderEyes(canvas: Canvas, eyeOpen: Float) {
        val iris = Color.parseColor(
            when (persona.id) {
                0 -> "#6B4423"
                1 -> "#4A2C17"
                2 -> "#7C4A21"
                else -> "#7C3AED"
            }
        )
        for (s in floatArrayOf(-1f, 1f)) {
            val x = 100f + s * 15f
            val y = 85f
            if (mood == Mood.HAPPY) {
                curve(canvas, x - 8f, y + 3f, x, y - 10f, x + 8f, y + 3f, stroke(ink, 3.4f))
                continue
            }
            val open = if (mood == Mood.SAD) min(eyeOpen, 0.86f) else eyeOpen
            if (open < 0.18f) {
                curve(canvas, x - 8f, y, x, y + 6f, x + 8f, y, stroke(ink, 2.8f))
                continue
            }
            canvas.save()
            canvas.scale(1f, open, x, y)
            oval(canvas, x - 8f, y - 9.5f, x + 8f, y + 9.5f, solid(Color.WHITE))
            val lookY = if (mood == Mood.SAD) y + 2.5f else y + 1f
            circle(canvas, x, lookY, 5.8f, solid(iris))
            circle(canvas, x, lookY, 3.2f, solid(ink))
            circle(canvas, x + 2.2f, lookY - 2.6f, 2.1f, solid(Color.WHITE))
            circle(canvas, x - 2f, lookY + 2.4f, 1f, solid(Color.WHITE))
            oval(canvas, x - 8f, y - 9.5f, x + 8f, y + 9.5f, stroke(skinLine, 1f))
            curve(canvas, x - 8.5f, y - 3f, x, y - 15f, x + 8.5f, y - 3f, stroke(ink, 2.4f))
            if (persona.id >= 2) {
                canvas.drawLine(x + s * 7.5f, y - 5f, x + s * 11.5f, y - 8.5f, stroke(ink, 2f))
            }
            canvas.restore()
        }
    }

    private fun renderBrows(canvas: Canvas) {
        val color = Color.parseColor(
            when (persona.id) {
                0 -> "#94A3B8"
                1 -> "#2B1A10"
                2 -> "#64748B"
                else -> "#5B21B6"
            }
        )
        val width = when (persona.id) {
            0 -> 4.6f
            1 -> 3.8f
            else -> 2.5f
        }
        val innerY = when (mood) {
            Mood.IDLE -> 71.5f
            Mood.HAPPY -> 68f
            Mood.SAD -> 67f
        }
        val midY = when (mood) {
            Mood.IDLE -> 68f
            Mood.HAPPY -> 64f
            Mood.SAD -> 72f
        }
        val outerY = when (mood) {
            Mood.IDLE -> 72f
            Mood.HAPPY -> 69f
            Mood.SAD -> 75f
        }
        for (s in floatArrayOf(-1f, 1f)) {
            curve(canvas, 100f + s * 7f, innerY, 100f + s * 15f, midY, 100f + s * 23f, outerY, stroke(color, width))
        }
    }

    private fun renderMouth(canvas: Canvas, mouthOpen: Float, talking: Boolean, sec: Float) {
        val inside = Color.parseColor("#5B1A2B")
        val tongue = Color.parseColor("#FB7185")
        val lip = if (persona.id >= 2) Color.parseColor("#BE4B63") else Color.parseColor("#6B2E22")
        val dy = if (persona.id == 0) 2.5f else 0f
        canvas.save()
        canvas.translate(0f, dy)
        when {
            mood == Mood.HAPPY -> {
                work.reset()
                work.moveTo(88f, 104f)
                work.quadTo(100f, 107f, 112f, 104f)
                work.cubicTo(111f, 115f, 106f, 118.5f, 100f, 118.5f)
                work.cubicTo(94f, 118.5f, 89f, 115f, 88f, 104f)
                work.close()
                canvas.drawPath(work, solid(inside))
                oval(canvas, 93f, 111f, 107f, 117.5f, solid(tongue))
                round(canvas, 92f, 105.5f, 108f, 109.5f, 2f, solid(Color.WHITE))
                canvas.drawPath(work, stroke(lip, 2f))
            }
            mood == Mood.SAD -> {
                val quiver = sin(sec * 22f) * 0.7f
                curve(canvas, 91f, 113f, 100f, 103f + quiver, 109f, 113f, stroke(lip, 3f))
                curve(canvas, 96f, 116f, 100f, 114f, 104f, 116f, stroke(skinShade, 2f))
            }
            talking && mouthOpen > 0.12f -> {
                val ry = 1.5f + 5.2f * mouthOpen
                val rx = 8f - 1.5f * mouthOpen
                oval(canvas, 100f - rx, 109f - ry, 100f + rx, 109f + ry, solid(inside))
                oval(canvas, 100f - rx * 0.6f, 109f + ry * 0.2f, 100f + rx * 0.6f, 109f + ry * 0.9f, solid(tongue))
                oval(canvas, 100f - rx, 109f - ry, 100f + rx, 109f + ry, stroke(lip, 1.8f))
            }
            else -> curve(canvas, 91f, 106f, 100f, 115f, 109f, 106f, stroke(lip, 3f))
        }
        canvas.restore()
    }

    private fun renderBeard(canvas: Canvas, faceDx: Float) {
        val beard = Color.parseColor("#4A2E1F")
        work.reset()
        work.moveTo(62f, 86f)
        work.cubicTo(63f, 108f, 79f, 125f, 100f, 125f)
        work.cubicTo(121f, 125f, 137f, 108f, 138f, 86f)
        work.cubicTo(133f, 99f, 126f, 104f, 117f, 101f)
        work.quadTo(108f, 98f, 100f, 101f)
        work.quadTo(92f, 98f, 83f, 101f)
        work.cubicTo(74f, 104f, 67f, 99f, 62f, 86f)
        work.close()
        shape(canvas, solid(beard), darken(beard, 0.65f))
        oval(canvas, 85f + faceDx, 102f, 115f + faceDx, 120f, solid(darken(skin, 0.94f)))
    }

    private fun renderMustache(canvas: Canvas) {
        work.reset()
        work.moveTo(100f, 101f)
        work.cubicTo(106f, 97f, 117f, 99f, 121f, 108f)
        work.cubicTo(113f, 108f, 106f, 110f, 100f, 106f)
        work.cubicTo(94f, 110f, 87f, 108f, 79f, 108f)
        work.cubicTo(83f, 99f, 94f, 97f, 100f, 101f)
        work.close()
        shape(canvas, hairGrad, hairLine)
    }

    private fun renderGlasses(canvas: Canvas) {
        val frame = Color.parseColor("#9F1239")
        for (s in floatArrayOf(-1f, 1f)) {
            val x = 100f + s * 15.5f
            circle(canvas, x, 86f, 12.5f, solid(0x1AFFFFFF))
            circle(canvas, x, 86f, 12.5f, stroke(frame, 2.3f))
            canvas.drawLine(x - 8f, 82f, x - 4f, 77.5f, stroke(0x99FFFFFF.toInt(), 2f))
            canvas.drawLine(100f + s * 28f, 84f, 100f + s * 39f, 82f, stroke(frame, 2f))
        }
        curve(canvas, 97f, 84f, 100f, 81f, 103f, 84f, stroke(frame, 2.2f))
    }

    private fun renderFrontHair(canvas: Canvas) {
        when (persona.id) {
            0 -> {
                for (s in floatArrayOf(-1f, 1f)) {
                    work.reset()
                    work.moveTo(100f + s * 39f, 83f)
                    work.cubicTo(100f + s * 46f, 64f, 100f + s * 39f, 49f, 100f + s * 22f, 43f)
                    work.cubicTo(100f + s * 28f, 53f, 100f + s * 31f, 61f, 100f + s * 31f, 67f)
                    work.cubicTo(100f + s * 34f, 72f, 100f + s * 35f, 78f, 100f + s * 34f, 87f)
                    work.close()
                    shape(canvas, hairGrad, hairLine)
                }
                work.reset()
                work.moveTo(72f, 53f)
                work.cubicTo(72f, 34f, 104f, 27f, 123f, 39f)
                work.cubicTo(132f, 44f, 135f, 51f, 134f, 60f)
                work.cubicTo(124f, 51f, 114f, 50f, 105f, 52f)
                work.cubicTo(92f, 55f, 82f, 56f, 72f, 53f)
                work.close()
                shape(canvas, hairGrad, hairLine)
                curve(canvas, 80f, 46f, 98f, 36f, 124f, 46f, stroke(hairShade, 1.6f))
                curve(canvas, 87f, 60f, 100f, 57.5f, 113f, 60f, stroke(skinShade, 1.4f))
            }
            1 -> renderBeanie(canvas)
            2 -> {
                work.reset()
                work.moveTo(61f, 86f)
                work.cubicTo(55f, 52f, 76f, 36f, 100f, 36f)
                work.cubicTo(126f, 36f, 145f, 53f, 139f, 86f)
                work.cubicTo(137f, 72f, 131f, 63f, 123f, 57f)
                work.cubicTo(107f, 66f, 87f, 62f, 79f, 53f)
                work.cubicTo(72f, 62f, 64f, 72f, 61f, 86f)
                work.close()
                shape(canvas, hairGrad, hairLine)
                curve(canvas, 79f, 53f, 94f, 41f, 118f, 46f, stroke(lighten(hair, 0.45f), 2f))
            }
            else -> {
                work.reset()
                work.moveTo(60f, 93f)
                work.cubicTo(51f, 50f, 73f, 32f, 100f, 32f)
                work.cubicTo(128f, 32f, 149f, 51f, 140f, 93f)
                work.cubicTo(134f, 81f, 131f, 72f, 128f, 63f)
                work.quadTo(120f, 68f, 111f, 57f)
                work.quadTo(104f, 69f, 90f, 63f)
                work.quadTo(82f, 68f, 76f, 59f)
                work.cubicTo(70f, 70f, 63f, 80f, 60f, 93f)
                work.close()
                shape(canvas, hairGrad, hairLine)
                curve(canvas, 108f, 36f, 133f, 45f, 134f, 69f, stroke(Color.parseColor("#F472B6"), 4f))
                for (s in floatArrayOf(-1f, 1f)) {
                    work.reset()
                    work.moveTo(100f + s * 40f, 74f)
                    work.cubicTo(100f + s * 44f, 96f, 100f + s * 42f, 116f, 100f + s * 30f, 134f)
                    work.cubicTo(100f + s * 35f, 114f, 100f + s * 33f, 96f, 100f + s * 34f, 76f)
                    work.close()
                    shape(canvas, hairGrad, hairLine)
                }
                star(canvas, 74f, 52f, 7.5f, solid(Color.parseColor("#FDE047")))
                canvas.drawLine(79f, 45f, 91f, 41f, stroke(Color.parseColor("#22D3EE"), 3f))
            }
        }
    }

    private fun renderBeanie(canvas: Canvas) {
        val tuft = Color.parseColor("#2B1A10")
        triangle(canvas, 62f, 62f, 71f, 64f, 63f, 84f, solid(tuft))
        triangle(canvas, 138f, 62f, 129f, 64f, 137f, 84f, solid(tuft))
        work.reset()
        work.moveTo(60f, 66f)
        work.cubicTo(57f, 35f, 76f, 21f, 103f, 22f)
        work.cubicTo(128f, 23f, 143f, 39f, 140f, 66f)
        work.quadTo(100f, 48f, 60f, 66f)
        work.close()
        shape(canvas, hairGrad, hairLine)
        curve(canvas, 84f, 29f, 76f, 39f, 76f, 50f, stroke(hairShade, 2f))
        curve(canvas, 116f, 29f, 125f, 39f, 125f, 51f, stroke(hairShade, 2f))
        work.reset()
        work.moveTo(58f, 59f)
        work.quadTo(100f, 43f, 142f, 59f)
        work.lineTo(141f, 72f)
        work.quadTo(100f, 54f, 59f, 72f)
        work.close()
        shape(canvas, solid(hairShade), hairLine)
        for (i in 1..9) {
            val p = i / 10f
            val x = bezier(58f, 100f, 142f, p)
            val y = bezier(59f, 43f, 59f, p)
            canvas.drawLine(x, y + 2.5f, x, y + 9f, stroke(hairLine, 1.5f))
        }
        round(canvas, 116f, 55f, 129f, 63f, 2f, solid(Color.parseColor("#FACC15")))
    }

    // ---------- Lengan & tangan ----------

    private fun renderArm(
        canvas: Canvas, side: Float, sx: Float, sy: Float,
        ex: Float, ey: Float, hx: Float, hy: Float, hand: HandShape
    ) {
        val cx = 2f * ex - (sx + hx) / 2f
        val cy = 2f * ey - (sy + hy) / 2f
        val end = 0.88f
        work.reset()
        work.moveTo(sx, sy)
        work.quadTo(
            sx + (cx - sx) * end, sy + (cy - sy) * end,
            bezier(sx, cx, hx, end), bezier(sy, cy, hy, end)
        )
        canvas.drawPath(work, stroke(coatLine, 18f))
        canvas.drawPath(work, stroke(darken(coat, 0.92f), 15f))
        val shine = 0.55f
        curve(
            canvas, sx, sy - 3f,
            sx + (cx - sx) * shine, sy + (cy - sy) * shine - 3f,
            bezier(sx, cx, hx, shine), bezier(sy, cy, hy, shine) - 3f,
            stroke(lighten(coat, 0.16f), 2.6f)
        )

        val cuff = if (persona.id == 2) Color.parseColor("#FFF7ED") else coatShade
        line.strokeCap = Paint.Cap.BUTT
        canvas.drawLine(
            bezier(sx, cx, hx, 0.77f), bezier(sy, cy, hy, 0.77f),
            bezier(sx, cx, hx, 0.87f), bezier(sy, cy, hy, 0.87f),
            stroke(cuff, 16.5f)
        )
        line.strokeCap = Paint.Cap.ROUND
        renderHand(canvas, side, hx, hy, hand)
    }

    private fun renderHand(canvas: Canvas, side: Float, x: Float, y: Float, shape: HandShape) {
        when (shape) {
            HandShape.RELAXED -> {
                finger(canvas, x - side * 3f, y - 3f, x - side * 8.5f, y + 2f, 5.5f)
                palm(canvas, x, y, 7.8f)
            }
            HandShape.OPEN -> {
                finger(canvas, x - side * 4f, y + 1f, x - side * 13f, y - 6f, 5f)
                finger(canvas, x - 4f, y - 3f, x - 8f, y - 15f, 4.6f)
                finger(canvas, x - 1f, y - 4f, x - 2f, y - 18f, 4.6f)
                finger(canvas, x + 2f, y - 4f, x + 4f, y - 17f, 4.6f)
                finger(canvas, x + 4f, y - 2f, x + 10f, y - 12f, 4.4f)
                palm(canvas, x, y, 8f)
            }
            HandShape.FIST -> fist(canvas, x, y)
            HandShape.THUMB_UP -> {
                finger(canvas, x - 2f, y - 4f, x - 2f, y - 18f, 6.4f)
                fist(canvas, x, y)
            }
            HandShape.PEACE -> {
                finger(canvas, x - 3f, y - 3f, x - 9f, y - 20f, 5f)
                finger(canvas, x + 2f, y - 3f, x + 6f, y - 21f, 5f)
                fist(canvas, x, y)
            }
        }
    }

    private fun finger(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, size: Float) {
        canvas.drawLine(x1, y1, x2, y2, stroke(skinLine, size + 2f))
        canvas.drawLine(x1, y1, x2, y2, stroke(skin, size))
    }

    private fun palm(canvas: Canvas, x: Float, y: Float, radius: Float) {
        circle(canvas, x, y, radius, solid(skin))
        circle(canvas, x, y, radius, stroke(skinLine, 1.4f))
    }

    private fun fist(canvas: Canvas, x: Float, y: Float) {
        round(canvas, x - 8.5f, y - 7.5f, x + 8.5f, y + 8f, 6.5f, solid(skin))
        round(canvas, x - 8.5f, y - 7.5f, x + 8.5f, y + 8f, 6.5f, stroke(skinLine, 1.4f))
        canvas.drawLine(x - 4f, y - 1.5f, x + 5f, y - 1.5f, stroke(skinLine, 1.1f))
        canvas.drawLine(x - 4f, y + 2.8f, x + 5f, y + 2.8f, stroke(skinLine, 1.1f))
    }

    // ---------- Efek ----------

    private fun renderTear(canvas: Canvas, faceDx: Float, elapsed: Long) {
        if (elapsed < 350L) return
        val p = ((elapsed - 350L) % 900L) / 900f
        val x = 77f + faceDx
        val y = 98f + 20f * p * p
        work.reset()
        work.moveTo(x, y - 6f)
        work.cubicTo(x + 5f, y, x + 4f, y + 4.5f, x, y + 4.5f)
        work.cubicTo(x - 4f, y + 4.5f, x - 5f, y, x, y - 6f)
        work.close()
        val alpha = (235 * (1f - p * 0.7f)).toInt()
        canvas.drawPath(work, solid(Color.argb(alpha, 56, 189, 248)))
        circle(canvas, x - 1.3f, y + 0.8f, 1.1f, solid(Color.argb(alpha, 255, 255, 255)))
    }

    private fun renderClapBurst(canvas: Canvas, sec: Float) {
        if (abs(sin(sec * 13f)) > 0.35f) return
        val gold = Color.parseColor("#F59E0B")
        canvas.drawLine(100f, 146f, 100f, 138f, stroke(gold, 2.8f))
        canvas.drawLine(90f, 148f, 84f, 142f, stroke(gold, 2.8f))
        canvas.drawLine(110f, 148f, 116f, 142f, stroke(gold, 2.8f))
    }

    private fun renderCelebration(canvas: Canvas, elapsed: Long) {
        for (i in 0 until 18) {
            val age = elapsed - (i % 4) * 90L
            if (age < 0L || age > 1400L) continue
            val s = age / 1000f
            val angle = -PI.toFloat() * (0.04f + 0.92f * i / 17f)
            val dist = 50f + (28f + (i * 37) % 24) * s
            val x = 100f + cos(angle) * dist * 1.12f
            val y = 74f + sin(angle) * dist + 42f * s * s
            val base = CONFETTI[i % CONFETTI.size]
            val alpha = (255 * (1f - age / 1400f)).toInt().coerceIn(0, 255)
            val color = Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
            canvas.save()
            canvas.rotate(s * 260f + i * 31f, x, y)
            round(canvas, x - 3.5f, y - 2f, x + 3.5f, y + 2f, 1f, solid(color))
            canvas.restore()
        }
        val gold = Color.parseColor("#FBBF24")
        val pulse = abs(sin(elapsed / 170f))
        star(canvas, 24f, 52f, 4f + 6f * pulse, solid(gold))
        star(canvas, 177f, 44f, 4f + 6f * (1f - pulse), solid(gold))
        star(canvas, 17f, 150f, 3f + 4f * (1f - pulse), solid(gold))
        star(canvas, 183f, 150f, 3f + 4f * pulse, solid(gold))
    }

    // ---------- Alat gambar ----------

    private fun solid(color: Int): Paint {
        fill.color = color
        return fill
    }

    private fun stroke(color: Int, width: Float): Paint {
        line.color = color
        line.strokeWidth = width
        return line
    }

    /** Isi lalu beri garis tepi pada path kerja. */
    private fun shape(canvas: Canvas, paint: Paint, edge: Int) {
        canvas.drawPath(work, paint)
        canvas.drawPath(work, stroke(edge, 1.5f))
    }

    private fun circle(canvas: Canvas, x: Float, y: Float, r: Float, paint: Paint) {
        canvas.drawCircle(x, y, r, paint)
    }

    private fun oval(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, paint: Paint) {
        canvas.drawOval(l, t, r, b, paint)
    }

    private fun round(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, paint: Paint) {
        canvas.drawRoundRect(l, t, r, b, radius, radius, paint)
    }

    private fun curve(
        canvas: Canvas, x1: Float, y1: Float, cx: Float, cy: Float,
        x2: Float, y2: Float, paint: Paint
    ) {
        work.reset()
        work.moveTo(x1, y1)
        work.quadTo(cx, cy, x2, y2)
        canvas.drawPath(work, paint)
    }

    private fun triangle(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        x3: Float, y3: Float, paint: Paint
    ) {
        work.reset()
        work.moveTo(x1, y1)
        work.lineTo(x2, y2)
        work.lineTo(x3, y3)
        work.close()
        canvas.drawPath(work, paint)
    }

    private fun star(canvas: Canvas, x: Float, y: Float, r: Float, paint: Paint) {
        work.reset()
        for (i in 0 until 10) {
            val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
            val d = if (i % 2 == 0) r else r * 0.46f
            if (i == 0) work.moveTo(x + cos(a) * d, y + sin(a) * d)
            else work.lineTo(x + cos(a) * d, y + sin(a) * d)
        }
        work.close()
        canvas.drawPath(work, paint)
    }

    private fun bezier(a: Float, b: Float, c: Float, t: Float): Float {
        val u = 1f - t
        return u * u * a + 2f * u * t * b + t * t * c
    }

    private fun blushPaint(x: Float, y: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            x, y, 10f,
            intArrayOf(0x80FB7185.toInt(), 0x00FB7185),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
    }

    private fun darken(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt(),
        (Color.green(color) * factor).toInt(),
        (Color.blue(color) * factor).toInt()
    )

    private fun lighten(color: Int, amount: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * amount).toInt(),
        (Color.green(color) + (255 - Color.green(color)) * amount).toInt(),
        (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt()
    )
}
