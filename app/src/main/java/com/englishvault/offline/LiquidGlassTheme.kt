package com.englishvault.offline

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View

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
            Color.parseColor("#CCFFFFFF")
        }
        val stroke = if (dark) Color.parseColor("#3394A3B8") else Color.parseColor("#66CBD5E1")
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
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }
}
