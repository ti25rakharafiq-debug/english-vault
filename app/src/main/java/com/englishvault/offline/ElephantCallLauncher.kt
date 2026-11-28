package com.englishvault.offline

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Pintu masuk tunggal Video Call Gajah: dipakai menu maskot, kartu akses cepat, dan hook renderScreen().
 */
object ElephantCallLauncher {

    const val MENU_LABEL = "📞 Video Call Gajah"
    const val CARD_TAG = "ev_elephant_call_card"
    const val MANUAL_TAG = "ev_elephant_call_card_manual"

    /** Dipanggil saat panggilan selesai: (xpSesi, jumlahGiliran). */
    @JvmField
    var onCallFinished: ((Int, Int) -> Unit)? = null

    private val tabRegex = Regex("(?i)\\b(belajar|tutor|smart tutor)\\b")

    fun findActivity(ctx: Context): Activity? {
        var c: Context? = ctx
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    fun open(context: Context) {
        val a = findActivity(context) ?: return
        MascotVideoCallDialog.show(a)
    }

    /** Untuk menu maskot: kembalikan true bila label yang dipilih adalah Video Call. */
    fun handleMenuLabel(context: Context, label: String): Boolean {
        if (label != MENU_LABEL) return false
        open(context)
        return true
    }

    fun buildQuickCard(context: Context, tag: String = CARD_TAG): View {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d + 0.5f).toInt()
        val card = LinearLayout(context).apply {
            this.tag = tag
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#0EA5E9"), Color.parseColor("#6366F1"), Color.parseColor("#A855F7"))
            ).apply { cornerRadius = dp(22).toFloat() }
            isClickable = true
            isFocusable = true
            contentDescription = "Video Call Gajah. Ngobrol bahasa Inggris dengan gajah maskot."
            elevation = dp(4).toFloat()
            setOnClickListener { open(context) }
        }
        card.addView(TextView(context).apply {
            text = "🐘"
            textSize = 34f
            setPadding(0, 0, dp(12), 0)
        })
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(context).apply {
            text = MENU_LABEL
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        col.addView(TextView(context).apply {
            text = "Ngobrol Inggris lisan langsung dengan gajah — jalan offline."
            textSize = 12.5f
            setTextColor(Color.argb(225, 255, 255, 255))
        })
        card.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(TextView(context).apply {
            text = "Mulai ▶"
            textSize = 12.5f
            setTextColor(Color.parseColor("#4338CA"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.WHITE)
            }
        })
        card.layoutParams = ViewGroup.MarginLayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(4), 0, dp(12)) }
        return card
    }

    /** Pemasangan manual idempoten ke container mana pun (aman dipanggil berulang). */
    fun ensureQuickCard(container: ViewGroup, index: Int = 0) {
        for (i in container.childCount - 1 downTo 0) {
            if (container.getChildAt(i).tag == MANUAL_TAG) container.removeViewAt(i)
        }
        container.addView(
            buildQuickCard(container.context, MANUAL_TAG),
            index.coerceIn(0, container.childCount)
        )
    }

    // ------------------------------------------------ hook otomatis renderScreen()

    fun scheduleQuickCard(activity: Activity) {
        val decor = activity.window?.decorView ?: return
        decor.post { if (!activity.isFinishing) syncQuickCard(activity) }
    }

    fun syncQuickCard(activity: Activity) {
        try {
            val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
            while (true) {
                val old = content.findViewWithTag<View>(CARD_TAG) ?: break
                val p = old.parent as? ViewGroup ?: break
                p.removeView(old)
            }
            val scroll = bfsFind(content) { v ->
                (v is ScrollView || v.javaClass.name.endsWith("NestedScrollView")) &&
                    v.isShown && v is ViewGroup && v.childCount > 0
            } as? ViewGroup ?: return
            val inner = scroll.getChildAt(0) as? LinearLayout ?: return
            if (inner.orientation != LinearLayout.VERTICAL) return
            if (!looksLikeLearnOrTutor(inner)) return
            val idx = if (inner.childCount >= 2) 1 else 0
            inner.addView(buildQuickCard(activity), idx)
        } catch (_: Throwable) {
        }
    }

    private fun looksLikeLearnOrTutor(root: ViewGroup): Boolean {
        val q = java.util.ArrayDeque<View>()
        q.add(root)
        var seen = 0
        while (q.isNotEmpty() && seen < 14) {
            val v = q.poll() ?: break
            if (v is TextView) {
                seen++
                if (tabRegex.containsMatchIn(v.text?.toString().orEmpty())) return true
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) q.add(v.getChildAt(i))
        }
        return false
    }

    private fun bfsFind(root: View, pred: (View) -> Boolean): View? {
        val q = java.util.ArrayDeque<View>()
        q.add(root)
        while (q.isNotEmpty()) {
            val v = q.poll() ?: break
            if (v !== root && pred(v)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) q.add(v.getChildAt(i))
        }
        return null
    }
}
