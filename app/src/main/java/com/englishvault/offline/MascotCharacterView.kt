package com.englishvault.offline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.sin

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
            moodTimer = 45
            invalidate()
        }

    private var frame = 0
    private var moodTimer = 0

    private val skinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(persona.skinColor) }
    private val coatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(persona.coatColor) }
    private val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(persona.hairColor) }
    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#0F172A")
    }
    private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#55FB7185") }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#33000000") }

    companion object {
        val PERSONAS = listOf(
            MascotPersona(0, "Pak Budi", "Guru Klasik", "#D97706", "#E2E8F0", "#FDE68A", 0.85f, 0.90f),
            MascotPersona(1, "Bang Raka", "Bro Santai", "#7C3AED", "#0284C7", "#FCD34D", 0.95f, 1.02f),
            MascotPersona(2, "Bu Sari", "Mentor Ramah", "#EAB308", "#94A3B8", "#FDE68A", 1.15f, 0.94f),
            MascotPersona(3, "Luna", "Gen-Z Slang", "#6D28D9", "#A855F7", "#FDE68A", 1.28f, 1.05f)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        frame++
        if (moodTimer > 0) {
            moodTimer--
            if (moodTimer == 0) mood = Mood.IDLE
        }

        val cx = w / 2f
        val bobY = when (mood) {
            Mood.HAPPY -> -kotlin.math.abs(sin(frame * 0.35f)) * 16f
            Mood.SAD -> sin(frame * 0.25f) * 3f
            Mood.IDLE -> sin(frame * 0.12f) * 4f
        }
        val swayX = if (mood == Mood.SAD) sin(frame * 0.55f) * 8f else 0f

        // Bayangan lantai
        canvas.drawOval(RectF(cx - 34f, h - 18f, cx + 34f, h - 6f), shadowPaint)

        canvas.save()
        canvas.translate(swayX, bobY)

        // Badan / Jaket
        val bodyRect = RectF(cx - 34f, h * 0.44f, cx + 34f, h - 14f)
        canvas.drawRoundRect(bodyRect, 26f, 26f, coatPaint)

        // Tangan animasi saat senang (melambai/bertepuk)
        if (mood == Mood.HAPPY) {
            val wave = sin(frame * 0.4f) * 14f
            canvas.drawCircle(cx - 38f, h * 0.52f - wave, 11f, skinPaint)
            canvas.drawCircle(cx + 38f, h * 0.52f - wave, 11f, skinPaint)
        } else {
            canvas.drawCircle(cx - 32f, h * 0.62f, 10f, skinPaint)
            canvas.drawCircle(cx + 32f, h * 0.62f, 10f, skinPaint)
        }

        // Kepala
        val headY = h * 0.31f
        val headR = 30f
        canvas.drawCircle(cx, headY, headR, skinPaint)

        // Rambut / Topi / Jenggot khas tiap karakter
        when (persona.id) {
            0 -> {
                // Rambut samping putih & kumis
                canvas.drawArc(RectF(cx - 31f, headY - 30f, cx + 31f, headY + 12f), 180f, 180f, true, hairPaint)
                canvas.drawRoundRect(RectF(cx - 14f, headY + 9f, cx + 14f, headY + 15f), 4f, 4f, hairPaint)
            }
            1 -> {
                // Beanie biru & jenggot tebal
                canvas.drawArc(RectF(cx - 31f, headY - 34f, cx + 31f, headY + 4f), 180f, 180f, true, hairPaint)
                canvas.drawArc(RectF(cx - 28f, headY - 4f, cx + 28f, headY + 34f), 0f, 180f, true, pupilPaint)
            }
            2 -> {
                // Sanggul & kacamata bulat
                canvas.drawCircle(cx, headY - 32f, 14f, hairPaint)
                canvas.drawArc(RectF(cx - 30f, headY - 30f, cx + 30f, headY + 6f), 180f, 180f, true, hairPaint)
                canvas.drawCircle(cx - 11f, headY - 2f, 10f, strokePaint)
                canvas.drawCircle(cx + 11f, headY - 2f, 10f, strokePaint)
            }
            else -> {
                // Rambut ungu panjang
                canvas.drawRoundRect(RectF(cx - 34f, headY - 28f, cx + 34f, headY + 26f), 22f, 22f, hairPaint)
                canvas.drawCircle(cx, headY + 2f, 26f, skinPaint)
                canvas.drawArc(RectF(cx - 28f, headY - 28f, cx + 28f, headY + 4f), 180f, 180f, true, hairPaint)
            }
        }

        // Mata berkedip berkala
        val blinking = (frame % 95) in 0..4
        if (blinking) {
            canvas.drawLine(cx - 16f, headY - 2f, cx - 6f, headY - 2f, strokePaint)
            canvas.drawLine(cx + 6f, headY - 2f, cx + 16f, headY - 2f, strokePaint)
        } else {
            canvas.drawCircle(cx - 11f, headY - 2f, 6.5f, eyeWhitePaint)
            canvas.drawCircle(cx + 11f, headY - 2f, 6.5f, eyeWhitePaint)
            canvas.drawCircle(cx - 10f, headY - 2f, 3.2f, pupilPaint)
            canvas.drawCircle(cx + 12f, headY - 2f, 3.2f, pupilPaint)
        }

        // Pipi merona & Ekspresi Mulut
        canvas.drawCircle(cx - 18f, headY + 7f, 5f, blushPaint)
        canvas.drawCircle(cx + 18f, headY + 7f, 5f, blushPaint)

        val mouthPath = Path()
        when (mood) {
            Mood.HAPPY -> {
                mouthPath.addArc(RectF(cx - 11f, headY + 4f, cx + 11f, headY + 20f), 0f, 180f)
            }
            Mood.SAD -> {
                mouthPath.addArc(RectF(cx - 10f, headY + 12f, cx + 10f, headY + 24f), 180f, 180f)
            }
            Mood.IDLE -> {
                mouthPath.addArc(RectF(cx - 8f, headY + 6f, cx + 8f, headY + 16f), 10f, 160f)
            }
        }
        canvas.drawPath(mouthPath, strokePaint)
        canvas.restore()

        postInvalidateOnAnimation()
    }
}
