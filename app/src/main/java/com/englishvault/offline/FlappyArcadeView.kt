package com.englishvault.offline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.sin

class FlappyArcadeView(
    context: Context,
    private val pool: List<VocabEntry>,
    private val distractorsPool: List<String>,
    private val difficultyMode: Int,
    private val dark: Boolean,
    private val onSpeakWord: (String) -> Unit,
    private val onWordMastered: (Int) -> Unit,
    private val onGameOver: (Int) -> Unit
) : View(context) {

    private var score = 0
    private var lives = 3
    private var isRunning = true
    private var frameCount = 0

    private var birdY = 0f
    private var birdVy = 0f
    private val gravity = 0.44f
    private val flapImpulse = -10.2f

    private var gateX = 0f
    private var gateSpeed = 5.5f
    private var currentTarget: VocabEntry = pool.first()
    private var gateLabels = listOf("", "", "")
    private var correctGateIndex = 1
    private var gateScored = false
    private var flashFrames = 0
    private var flashPositive = true

    private val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(if (dark) "#2238BDF8" else "#66FFFFFF")
    }
    private val pipeBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pipeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#34D399")
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#065F46")
    }
    private val gateTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val hudBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC0F172A")
    }
    private val targetWordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FBBF24")
        typeface = Typeface.DEFAULT_BOLD
    }
    private val birdBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FBBF24")
    }
    private val birdWingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
    }
    private val birdBeakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EF4444")
    }
    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val eyePupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }

    init {
        gateSpeed = when (difficultyMode) {
            0 -> 2.1f
            1 -> 2.7f
            2 -> 3.4f
            3 -> 4.2f
            else -> 5.1f
        }
        spawnNextGate(initial = true)
    }

    private fun spawnNextGate(initial: Boolean = false) {
        currentTarget = pool.random()
        correctGateIndex = (0..2).random()
        val wrong = distractorsPool.filter { it != currentTarget.indonesian }.shuffled().take(2)
        var wIdx = 0
        gateLabels = (0..2).map { idx ->
            if (idx == correctGateIndex) {
                currentTarget.indonesian.substringBefore("/").substringBefore(";").trim()
            } else {
                wrong.getOrElse(wIdx++) { "salah" }.substringBefore("/").substringBefore(";").trim()
            }
        }
        gateScored = false
        if (!initial && width > 0) {
            gateX = width + 180f
        }
        onSpeakWord(currentTarget.english)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        birdY = h * 0.48f
        gateX = w + 140f
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            if (dark) intArrayOf(Color.parseColor("#060B19"), Color.parseColor("#0F2942"), Color.parseColor("#134E4A"))
            else intArrayOf(Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), Color.parseColor("#BAE6FD")),
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN && isRunning) {
            if (event.y < height * 0.16f) {
                onSpeakWord(currentTarget.english)
            } else {
                birdVy = flapImpulse
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        frameCount++

        canvas.drawRect(0f, 0f, w, h, skyPaint)
        for (c in 0..3) {
            val cx = ((w - ((frameCount * (1.2f + c * 0.4f) + c * 280f) % (w + 260f))) - 130f)
            val cy = h * (0.22f + c * 0.16f)
            canvas.drawRoundRect(RectF(cx, cy, cx + 190f, cy + 54f), 27f, 27f, cloudPaint)
        }

        val hudTopH = h * 0.16f
        val groundY = h - 36f
        if (isRunning) {
            birdVy += gravity
            birdY += birdVy
            if (birdY < hudTopH + 28f) {
                birdY = hudTopH + 28f
                birdVy = 0f
            }
            if (birdY > groundY - 28f) {
                birdY = groundY - 28f
                birdVy = flapImpulse * 0.75f
            }
            gateX -= gateSpeed
        }

        val gateW = w * 0.36f
        val playTop = hudTopH + 14f
        val playBottom = groundY - 14f
        val laneH = (playBottom - playTop) / 3f
        val birdX = w * 0.22f

        for (lane in 0..2) {
            val topY = playTop + lane * laneH + 6f
            val botY = topY + laneH - 12f
            val rect = RectF(gateX, topY, gateX + gateW, botY)

            pipeBodyPaint.shader = LinearGradient(
                gateX, topY, gateX + gateW, botY,
                intArrayOf(Color.parseColor("#0F766E"), Color.parseColor("#115E59")),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, 22f, 22f, pipeBodyPaint)
            canvas.drawRoundRect(rect, 22f, 22f, pipeBorderPaint)

            canvas.drawRect(gateX - 6f, topY, gateX + gateW + 6f, topY + 12f, dividerPaint)
            canvas.drawRect(gateX - 6f, botY - 12f, gateX + gateW + 6f, botY, dividerPaint)

            gateTextPaint.textSize = (w * 0.034f).coerceIn(24f, 38f)
            val label = gateLabels[lane].take(18)
            canvas.drawText(label, gateX + gateW / 2f, (topY + botY) / 2f + 10f, gateTextPaint)
        }

        if (isRunning && !gateScored && gateX + gateW * 0.45f <= birdX) {
            gateScored = true
            val selectedLane = (((birdY - playTop) / laneH).toInt()).coerceIn(0, 2)
            if (selectedLane == correctGateIndex) {
                score += 10
                flashPositive = true
                flashFrames = 14
                onWordMastered(currentTarget.id)
            } else {
                lives--
                flashPositive = false
                flashFrames = 18
                if (lives <= 0) {
                    isRunning = false
                    postDelayed({ onGameOver(score) }, 350L)
                }
            }
        }

        if (isRunning && gateX + gateW < 0f) {
            spawnNextGate(initial = false)
        }

        if (flashFrames > 0) {
            flashFrames--
            val flashPaint = Paint().apply {
                color = if (flashPositive) Color.parseColor("#3310B981") else Color.parseColor("#44EF4444")
            }
            canvas.drawRect(0f, 0f, w, h, flashPaint)
        }

        val birdR = 30f
        canvas.save()
        val tiltAngle = (birdVy * 2.2f).coerceIn(-28f, 38f)
        canvas.rotate(tiltAngle, birdX, birdY)
        canvas.drawCircle(birdX, birdY, birdR, birdBodyPaint)

        val wingOffset = sin(frameCount * 0.45f) * 10f
        val wingPath = Path().apply {
            moveTo(birdX - 8f, birdY)
            lineTo(birdX - 30f, birdY - 12f + wingOffset)
            lineTo(birdX - 18f, birdY + 14f)
            close()
        }
        canvas.drawPath(wingPath, birdWingPaint)

        val beakPath = Path().apply {
            moveTo(birdX + birdR - 4f, birdY - 6f)
            lineTo(birdX + birdR + 18f, birdY + 2f)
            lineTo(birdX + birdR - 4f, birdY + 10f)
            close()
        }
        canvas.drawPath(beakPath, birdBeakPaint)
        canvas.drawCircle(birdX + 12f, birdY - 9f, 8f, eyeWhitePaint)
        canvas.drawCircle(birdX + 15f, birdY - 9f, 4f, eyePupilPaint)
        canvas.restore()

        canvas.drawRect(0f, groundY, w, h, dividerPaint)
        canvas.drawRoundRect(RectF(20f, 18f, w - 20f, hudTopH), 24f, 24f, hudBgPaint)

        scorePaint.textSize = 32f
        val hearts = "❤️".repeat(lives.coerceAtLeast(0))
        canvas.drawText("Skor: $score   $hearts", 44f, 62f, scorePaint)

        targetWordPaint.textSize = (w * 0.056f).coerceIn(36f, 54f)
        canvas.drawText("🔊 ${currentTarget.english}", w / 2f, hudTopH - 22f, targetWordPaint)

        if (isRunning) {
            postInvalidateOnAnimation()
        }
    }

    fun stopGame() {
        isRunning = false
    }
}
