package com.englishvault.offline

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

object LiquidGlassTheme {
    fun dp(ctx: Context, value: Int): Int = (value * ctx.resources.displayMetrics.density).toInt()

    fun auroraBackdrop(dark: Boolean): GradientDrawable {
        val colors = if (dark) {
            intArrayOf(
                Color.parseColor("#070B19"),
                Color.parseColor("#0E1A2F"),
                Color.parseColor("#0B2428"),
                Color.parseColor("#070B19")
            )
        } else {
            intArrayOf(
                Color.parseColor("#ECFDF5"),
                Color.parseColor("#F0F9FF"),
                Color.parseColor("#F5F3FF"),
                Color.parseColor("#F8FAFC")
            )
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
    }

    fun glassCard(ctx: Context, dark: Boolean, radiusDp: Float = 22f, tintHex: String? = null): GradientDrawable {
        val fill = if (tintHex != null) {
            Color.parseColor(tintHex)
        } else if (dark) {
            Color.parseColor("#99152036")
        } else {
            Color.parseColor("#E6FFFFFF")
        }
        val stroke = if (dark) Color.parseColor("#3394A3B8") else Color.parseColor("#80CBD5E1")
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setColor(fill)
            setStroke(dp(ctx, 1), stroke)
        }
    }

    fun heroGlassCard(ctx: Context, dark: Boolean, radiusDp: Float = 26f): GradientDrawable {
        val colors = if (dark) {
            intArrayOf(Color.parseColor("#CC112A3E"), Color.parseColor("#CC133B3A"))
        } else {
            intArrayOf(Color.parseColor("#E6D1FAE5"), Color.parseColor("#E6E0F2FE"))
        }
        val stroke = if (dark) Color.parseColor("#5534D399") else Color.parseColor("#8010B981")
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setStroke(dp(ctx, 1), stroke)
        }
    }

    fun glassPill(ctx: Context, fillHex: String, strokeHex: String, radiusDp: Float = 20f): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setColor(Color.parseColor(fillHex))
            setStroke(dp(ctx, 1), Color.parseColor(strokeHex))
        }
    }

    fun solidCircle(colorInt: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(colorInt)
        }
    }

    fun attachSpringTouch(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.965f).scaleY(0.965f).alpha(0.94f)
                    .setDuration(90).setInterpolator(DecelerateInterpolator()).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration(260).setInterpolator(OvershootInterpolator(2.2f)).start()
            }
            false
        }
    }

    // ---------- Identitas visual kategori ----------

    private class CategoryStyle(val keys: List<String>, val emoji: String, val accentIndex: Int)

    private val accents = intArrayOf(
        Color.parseColor("#10B981"),
        Color.parseColor("#0EA5E9"),
        Color.parseColor("#8B5CF6"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#EC4899"),
        Color.parseColor("#EF4444"),
        Color.parseColor("#14B8A6"),
        Color.parseColor("#6366F1")
    )

    private val categoryStyles = listOf(
        CategoryStyle(listOf("food", "makan", "kuliner", "drink", "minum", "kitchen", "dapur", "cook", "masak"), "🍜", 3),
        CategoryStyle(listOf("travel", "trip", "jalan", "transport", "airport", "bandara", "hotel", "wisata", "direction", "arah"), "✈️", 1),
        CategoryStyle(listOf("work", "kerja", "job", "business", "bisnis", "office", "kantor", "career", "karir", "money", "uang", "finance", "shop", "belanja"), "💼", 7),
        CategoryStyle(listOf("school", "sekolah", "study", "belajar", "education", "pendidikan", "academic", "akademik", "campus", "kampus"), "🎓", 2),
        CategoryStyle(listOf("health", "kesehatan", "body", "tubuh", "medical", "dokter", "sport", "olahraga"), "🩺", 6),
        CategoryStyle(listOf("family", "keluarga", "people", "orang", "friend", "teman", "social", "sosial", "emotion", "perasaan", "feeling", "love"), "💞", 4),
        CategoryStyle(listOf("nature", "alam", "animal", "hewan", "weather", "cuaca", "plant", "tumbuh", "color", "warna"), "🌿", 0),
        CategoryStyle(listOf("home", "rumah", "house", "furniture", "daily", "harian", "clothes", "pakaian", "technology", "teknologi"), "🏠", 5)
    )

    private fun styleFor(category: String): CategoryStyle? {
        val lower = category.lowercase()
        return categoryStyles.firstOrNull { st -> st.keys.any { lower.contains(it) } }
    }

    fun categoryAccent(category: String): Int {
        val style = styleFor(category)
        if (style != null) return accents[style.accentIndex]
        return accents[(category.lowercase().hashCode() and 0x7FFFFFFF) % accents.size]
    }

    fun categoryEmoji(category: String): String {
        val style = styleFor(category)
        if (style != null) return style.emoji
        val fallback = listOf("📘", "🧩", "🔤", "🗂️", "🌟", "🧠")
        return fallback[(category.lowercase().hashCode() and 0x7FFFFFFF) % fallback.size]
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun categoryCard(ctx: Context, dark: Boolean, accent: Int, radiusDp: Float = 20f): GradientDrawable {
        val base = if (dark) Color.parseColor("#99152036") else Color.parseColor("#E6FFFFFF")
        val top = withAlpha(accent, if (dark) 0x44 else 0x2A)
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, base)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setStroke(dp(ctx, 1), withAlpha(accent, 0x70))
        }
    }

    fun roundedColor(ctx: Context, colorInt: Int, radiusDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setColor(colorInt)
        }
    }

    fun progressTrack(ctx: Context, dark: Boolean): GradientDrawable =
        roundedColor(ctx, if (dark) Color.parseColor("#33FFFFFF") else Color.parseColor("#1A0F172A"), 3f)
}
