package com.englishvault.offline

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.englishvault.offline.ElephantMood.CONFUSED
import com.englishvault.offline.ElephantMood.NEUTRAL
import com.englishvault.offline.ElephantMood.THINKING
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/** Gelombang suara kecil untuk kotak PiP pengguna. */
class CallWaveView(ctx: Context) : View(ctx) {
    var active = false
    var level = 0.4f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#34D399") }
    private val rect = RectF()
    private var t = 0f

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        t += 0.14f
        level = max(0.4f, level * 0.96f)
        val n = 9
        val slot = width / n.toFloat()
        val bw = slot * 0.5f
        for (i in 0 until n) {
            val amp = if (active) 0.22f + 0.78f * abs(sin(t * 1.4f + i * 0.9f)) * level else 0.08f
            val h = max(height * 0.1f, height * amp)
            val cx = slot * (i + 0.5f)
            rect.set(cx - bw / 2f, (height - h) / 2f, cx + bw / 2f, (height + h) / 2f)
            p.color = if (active) Color.parseColor("#34D399") else Color.parseColor("#64748B")
            c.drawRoundRect(rect, bw / 2f, bw / 2f, p)
        }
        if (isAttachedToWindow) postInvalidateOnAnimation()
    }
}

/**
 * Layar Video Call penuh dengan Maskot Gajah. Suara (TTS + SpeechRecognizer) disambungkan lewat [Bridge]
 * ke engine yang sudah ada di MainActivity (speakEnglish / startVoiceSession) supaya tetap offline.
 */
class MascotVideoCallDialog(
    private val activity: Activity,
    private val db: EnglishLexiconDb,
    private val bridge: Bridge
) {
    interface Bridge {
        fun speak(text: String, slow: Boolean, onSpeechStart: () -> Unit, onSpeechDone: () -> Unit)
        fun stopSpeaking()
        fun listen(onTranscript: (String, Boolean) -> Unit)
        fun stopListening()
    }

    var onClosed: (() -> Unit)? = null

    companion object {
        @JvmStatic
        fun show(activity: Activity) {
            (activity as? MainActivity)?.openMascotVideoCall()
        }
    }

    private val dialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar)
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var root: FrameLayout
    private lateinit var elephant: ElephantVideoCallView
    private lateinit var wave: CallWaveView
    private lateinit var statusTv: TextView
    private lateinit var subtitleEn: TextView
    private lateinit var subtitleId: TextView
    private lateinit var hintTv: TextView
    private lateinit var timerTv: TextView
    private lateinit var topicTv: TextView
    private lateinit var pipText: TextView
    private lateinit var input: EditText
    private lateinit var micIcon: TextView
    private lateinit var translateLabel: TextView

    private var session: OfflineDialogueEngine.Session? = null
    private var startedAt = 0L
    private var token = 0
    private var playGen = 0
    private var listenId = 0
    private var autoRetry = 0
    private var srAlive = false
    private var muted = false
    private var showId = true
    private var acceptingAnswer = false
    private var finished = false
    private var closed = false
    private var currentHint = ""

    private fun dp(v: Int): Int = LiquidGlassTheme.dp(activity, v)

    // ------------------------------------------------------------------ UI

    private fun tv(text: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(activity)
        t.text = text
        t.textSize = sp
        t.setTextColor(Color.parseColor(color))
        if (bold) t.setTypeface(null, Typeface.BOLD)
        return t
    }

    private fun ctl(icon: String, label: String, bg: String, onClick: () -> Unit): LinearLayout {
        val col = LinearLayout(activity)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val ic = TextView(activity)
        ic.text = icon
        ic.textSize = 22f
        ic.gravity = Gravity.CENTER
        ic.layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
        ic.background = LiquidGlassTheme.solidCircle(Color.parseColor(bg))
        ic.setOnClickListener { onClick() }
        LiquidGlassTheme.attachSpringTouch(ic)
        col.addView(ic)
        val lb = tv(label, 10f, "#CBD5E1")
        lb.gravity = Gravity.CENTER
        lb.setPadding(0, dp(4), 0, 0)
        col.addView(lb)
        return col
    }

    private fun buildUi() {
        root = FrameLayout(activity)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#0F172A"), Color.parseColor("#134E4A"), Color.parseColor("#1E1B4B"))
        )

        val column = LinearLayout(activity)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(dp(12), dp(10), dp(12), dp(12))
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // ---- bar atas
        val top = LinearLayout(activity)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val titleCol = LinearLayout(activity)
        titleCol.orientation = LinearLayout.VERTICAL
        titleCol.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        titleCol.addView(tv("🐘 Maskot Gajah", 17f, "#F8FAFC", true))
        timerTv = tv("📞 Menghubungkan...", 12f, "#34D399", true)
        titleCol.addView(timerTv)
        top.addView(titleCol)
        topicTv = tv("💬 Topik acak", 12f, "#E2E8F0", true)
        topicTv.setPadding(dp(12), dp(6), dp(12), dp(6))
        topicTv.background = LiquidGlassTheme.glassPill(activity, "#33FFFFFF", "#55FFFFFF", 16f)
        top.addView(topicTv)
        column.addView(top)

        // ---- area video: gajah + PiP
        val stage = FrameLayout(activity)
        stage.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        elephant = ElephantVideoCallView(activity)
        stage.addView(elephant, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val pip = LinearLayout(activity)
        pip.orientation = LinearLayout.VERTICAL
        pip.setPadding(dp(8), dp(8), dp(8), dp(8))
        pip.background = LiquidGlassTheme.glassCard(activity, true, 16f, "#CC0B1220")
        pip.addView(tv("🎙️ Kamu", 11f, "#E2E8F0", true))
        wave = CallWaveView(activity)
        wave.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        pip.addView(wave)
        pipText = tv("Menunggu giliranmu...", 10f, "#94A3B8")
        pipText.maxLines = 3
        pipText.ellipsize = TextUtils.TruncateAt.END
        pip.addView(pipText)
        val pipLp = FrameLayout.LayoutParams(dp(112), dp(144), Gravity.TOP or Gravity.END)
        pipLp.setMargins(0, dp(8), dp(2), 0)
        stage.addView(pip, pipLp)
        column.addView(stage)

        // ---- subtitle
        val subCard = ScrollView(activity)
        subCard.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(140))
        subCard.background = LiquidGlassTheme.glassCard(activity, true, 20f)
        val subCol = LinearLayout(activity)
        subCol.orientation = LinearLayout.VERTICAL
        subCol.setPadding(dp(14), dp(10), dp(14), dp(10))
        statusTv = tv("", 11f, "#34D399", true)
        subtitleEn = tv("", 17f, "#F8FAFC", true)
        subtitleId = tv("", 13f, "#94A3B8")
        hintTv = tv("", 12f, "#FBBF24", true)
        hintTv.visibility = View.GONE
        hintTv.setPadding(0, dp(8), 0, 0)
        hintTv.setOnClickListener { speakHint() }
        subCol.addView(statusTv)
        subCol.addView(subtitleEn)
        subCol.addView(subtitleId)
        subCol.addView(hintTv)
        subCard.addView(subCol)
        column.addView(subCard)

        // ---- ketik cepat
        val row = LinearLayout(activity)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8), 0, dp(4))
        input = EditText(activity)
        input.hint = "⌨️ Ketik jawabanmu (jika mic tidak bisa)..."
        input.textSize = 14f
        input.setTextColor(Color.parseColor("#F8FAFC"))
        input.setHintTextColor(Color.parseColor("#94A3B8"))
        input.setPadding(dp(14), dp(10), dp(14), dp(10))
        input.background = LiquidGlassTheme.glassPill(activity, "#26FFFFFF", "#44FFFFFF", 22f)
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setSingleLine(true)
        input.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTyped()
                true
            } else {
                false
            }
        }
        row.addView(input)
        val send = tv("➤", 20f, "#FFFFFF", true)
        send.gravity = Gravity.CENTER
        send.layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(dp(8), 0, 0, 0) }
        send.background = LiquidGlassTheme.solidCircle(Color.parseColor("#0EA5E9"))
        send.setOnClickListener { sendTyped() }
        LiquidGlassTheme.attachSpringTouch(send)
        row.addView(send)
        column.addView(row)

        // ---- kontrol bawah
        val controls = LinearLayout(activity)
        controls.orientation = LinearLayout.HORIZONTAL
        controls.setPadding(0, dp(6), 0, 0)
        val micCol = ctl("🎙️", "Mic / Mute", "#10B981") { onMicTap() }
        micIcon = micCol.getChildAt(0) as TextView
        controls.addView(micCol)
        controls.addView(ctl("🔁", "Ulangi", "#6366F1") { onRepeat() })
        controls.addView(ctl("💡", "Hint", "#F59E0B") { onHint() })
        val trCol = ctl("🌐", "ID: ON", "#0EA5E9") { onToggleTranslate() }
        translateLabel = trCol.getChildAt(1) as TextView
        controls.addView(trCol)
        controls.addView(ctl("📵", "Akhiri", "#EF4444") { endCall() })
        column.addView(controls)

        dialog.setContentView(root)
        dialog.setCancelable(false)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        dialog.setOnKeyListener { _, keyCode, ev ->
            if (keyCode == KeyEvent.KEYCODE_BACK && ev.action == KeyEvent.ACTION_UP) {
                endCall()
                true
            } else {
                false
            }
        }
        dialog.setOnDismissListener { cleanup() }
    }

    // ------------------------------------------------------------------ siklus panggilan

    fun show() {
        buildUi()
        dialog.show()
        startCall()
    }

    fun dismiss() {
        if (dialog.isShowing) dialog.dismiss() else cleanup()
    }

    private fun cleanup() {
        if (closed) return
        closed = true
        token++
        playGen++
        listenId++
        ui.removeCallbacksAndMessages(null)
        try {
            bridge.stopSpeaking()
            bridge.stopListening()
        } catch (e: Exception) {
        }
        if (!finished) finishAndSave()
        onClosed?.invoke()
    }

    private fun setStatus(s: String) {
        statusTv.text = s
    }

    private fun showSubtitle(seg: CallSegment) {
        subtitleEn.text = seg.en
        subtitleId.text = seg.idn
        subtitleId.visibility = if (showId) View.VISIBLE else View.GONE
    }

    private fun tick() {
        if (closed || finished) return
        val sec = ((SystemClock.elapsedRealtime() - startedAt) / 1000L).toInt()
        timerTv.text = "🔴 LIVE  " + String.format("%02d:%02d", sec / 60, sec % 60)
        ui.postDelayed({ tick() }, 1000L)
    }

    private fun loadSeen(): List<String> =
        db.getStat("videocall_vocab_seen", "").split(',').filter { it.isNotBlank() }

    private fun startCall() {
        setStatus("📞 Memanggil gajah...")
        subtitleEn.text = "Tring... tring... 🐘"
        subtitleId.text = "Menghubungkan panggilan"
        startedAt = SystemClock.elapsedRealtime()
        val myToken = token
        Thread {
            val engine = OfflineDialogueEngine.get(activity)
            ui.post {
                if (myToken != token || closed) return@post
                if (!engine.isReady()) {
                    setStatus("⚠️ Data dialog tidak ditemukan")
                    subtitleEn.text = "Pastikan assets/videocall_dialogue_pack.tsv ada di aplikasi."
                    subtitleId.text = ""
                    return@post
                }
                val s = engine.newSession(loadSeen().toSet(), null)
                session = s
                updateTopicChip()
                tick()
                ui.postDelayed({
                    if (myToken == token && !closed) play(s.begin())
                }, 1300L)
            }
        }.start()
    }

    private fun updateTopicChip() {
        val s = session ?: return
        val ti = s.topicInfo()
        topicTv.text = ti.emoji + " " + ti.labelId
    }

    private fun play(turn: CallTurn) {
        if (closed) return
        playGen++
        acceptingAnswer = false
        listenId++
        elephant.listening = false
        wave.active = false
        hintTv.visibility = View.GONE
        currentHint = turn.hint
        autoRetry = 0
        updateTopicChip()
        playSegments(turn, 0, playGen)
    }

    private fun playSegments(turn: CallTurn, i: Int, gen: Int) {
        if (closed || gen != playGen) return
        if (i >= turn.segments.size) {
            afterTurn(turn)
            return
        }
        val seg = turn.segments[i]
        elephant.mood = seg.mood
        showSubtitle(seg)
        setStatus("🐘 Gajah sedang bicara...")
        var advanced = false
        val next: () -> Unit = {
            if (!advanced && gen == playGen && !closed) {
                advanced = true
                elephant.speaking = false
                ui.postDelayed({ playSegments(turn, i + 1, gen) }, 250L)
            }
        }
        bridge.stopListening()
        bridge.speak(
            seg.en,
            turn.slow,
            { if (gen == playGen && !closed) elephant.speaking = true },
            { next() }
        )
        ui.postDelayed({ next() }, 7000L + seg.en.length * 110L)
    }

    private fun afterTurn(turn: CallTurn) {
        elephant.speaking = false
        if (turn.ended) {
            endCall()
            return
        }
        elephant.mood = NEUTRAL
        beginListening()
    }

    // ------------------------------------------------------------------ mendengarkan jawaban

    private fun beginListening() {
        acceptingAnswer = true
        elephant.listening = true
        pipText.text = "Giliranmu bicara..."
        if (muted) {
            wave.active = false
            setStatus("🔇 Mic dimatikan. Ketik jawabanmu di bawah atau ketuk 🎙️.")
            return
        }
        startRecognizer()
    }

    private fun startRecognizer() {
        if (!acceptingAnswer || muted || closed) return
        val myId = ++listenId
        srAlive = false
        wave.active = true
        setStatus("🎙️ Mendengarkan... bicaralah sekarang")
        bridge.listen { text, isFinal -> ui.post { onTranscript(text, isFinal, myId) } }
        ui.postDelayed({
            if (myId == listenId && acceptingAnswer && !srAlive && !closed) {
                setStatus("🎙️ Mic belum merespons. Ketuk 🎙️ lagi atau ketik jawabanmu.")
            }
        }, 6000L)
    }

    private fun onTranscript(text: String, isFinal: Boolean, id: Int) {
        if (id != listenId || !acceptingAnswer || closed) return
        srAlive = true
        if (text.startsWith("🎙")) {
            wave.active = true
            setStatus("🎙️ Mendengarkan... bicaralah sekarang")
            return
        }
        if (text.startsWith("⚠")) {
            wave.active = false
            val code = Regex("""kode (\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: -1
            if ((code == 6 || code == 7) && autoRetry < 1) {
                autoRetry++
                setStatus("🎙️ Belum terdengar, mencoba lagi...")
                ui.postDelayed({ startRecognizer() }, 600L)
            } else {
                setStatus("⚠️ Suara tidak tertangkap. Ketuk 🎙️ untuk ulang atau ketik jawabanmu.")
            }
            return
        }
        pipText.text = text
        wave.level = 1f
        if (isFinal) submit(text)
    }

    private fun sendTyped() {
        val txt = input.text.toString().trim()
        if (txt.isEmpty()) return
        if (!acceptingAnswer) {
            setStatus("🐘 Tunggu gajah selesai bicara dulu ya...")
            return
        }
        input.setText("")
        submit(txt)
    }

    private fun submit(raw: String) {
        val s = session ?: return
        val text = raw.trim()
        if (text.isEmpty() || !acceptingAnswer || closed) return
        acceptingAnswer = false
        listenId++
        bridge.stopListening()
        wave.active = false
        elephant.listening = false
        elephant.mood = THINKING
        pipText.text = text
        setStatus("🤔 Gajah sedang berpikir...")
        val myToken = token
        ui.postDelayed({
            if (myToken == token && !closed) {
                val turn = try {
                    s.respond(text)
                } catch (e: Exception) {
                    CallTurn(
                        listOf(CallSegment(CONFUSED, "Oops, my trunk got tangled! Can you say that again?", "Ups, belalaiku kusut! Bisa ulangi?")),
                        s.currentHint(), null, false
                    )
                }
                play(turn)
            }
        }, 700L)
    }

    // ------------------------------------------------------------------ tombol kontrol

    private fun onMicTap() {
        muted = !muted
        micIcon.text = if (muted) "🔇" else "🎙️"
        if (muted) {
            listenId++
            bridge.stopListening()
            wave.active = false
            if (acceptingAnswer) setStatus("🔇 Mic dimatikan. Ketik jawabanmu di bawah atau ketuk 🎙️.")
        } else if (acceptingAnswer) {
            autoRetry = 0
            startRecognizer()
        }
    }

    private fun onRepeat() {
        val s = session ?: return
        if (closed || finished) return
        listenId++
        bridge.stopListening()
        play(CallTurn(listOf(s.currentQuestion()), s.currentHint(), null, false, true))
    }

    private fun onHint() {
        if (currentHint.isBlank()) return
        hintTv.text = "💡 Contoh jawaban: $currentHint  (ketuk untuk mendengar)"
        hintTv.visibility = View.VISIBLE
    }

    private fun speakHint() {
        if (currentHint.isBlank() || closed) return
        val wasListening = acceptingAnswer
        listenId++
        bridge.stopListening()
        bridge.speak(currentHint, true, {}, {
            if (wasListening && acceptingAnswer && !closed) startRecognizer()
        })
    }

    private fun onToggleTranslate() {
        showId = !showId
        translateLabel.text = if (showId) "ID: ON" else "ID: OFF"
        subtitleId.visibility = if (showId) View.VISIBLE else View.GONE
    }

    // ------------------------------------------------------------------ akhir panggilan

    private fun endCall() {
        if (closed) {
            dismiss()
            return
        }
        playGen++
        listenId++
        acceptingAnswer = false
        ui.removeCallbacksAndMessages(null)
        try {
            bridge.stopSpeaking()
            bridge.stopListening()
        } catch (e: Exception) {
        }
        elephant.speaking = false
        elephant.listening = false
        wave.active = false
        val sum = finishAndSave()
        if (sum == null) {
            dismiss()
            return
        }
        showSummary(sum)
    }

    private fun finishAndSave(): CallSummary? {
        if (finished) return null
        finished = true
        val s = session ?: return null
        val sum = s.finish()
        try {
            if (sum.xp > 0) db.addXpAndCheckStreak(sum.xp)
            if (sum.turns > 0) {
                val calls = (db.getStat("videocall_calls", "0").toIntOrNull() ?: 0) + 1
                db.setStat("videocall_calls", calls.toString())
                db.setStat("videocall_last_fluency", sum.fluency.toString())
                val best = db.getStat("videocall_best", "0").toIntOrNull() ?: 0
                if (sum.fluency > best) db.setStat("videocall_best", sum.fluency.toString())
                val all = ArrayList<String>(loadSeen())
                for (w in sum.newWords) if (w !in all) all.add(w)
                val kept = if (all.size > 500) all.subList(all.size - 500, all.size) else all
                db.setStat("videocall_vocab_seen", kept.joinToString(","))
                val total = (db.getStat("videocall_words_total", "0").toIntOrNull() ?: 0) + sum.newWords.size
                db.setStat("videocall_words_total", total.toString())
            }
        } catch (e: Exception) {
        }
        return sum
    }

    private fun showSummary(sum: CallSummary) {
        val scrim = FrameLayout(activity)
        scrim.setBackgroundColor(Color.parseColor("#E6020617"))
        scrim.isClickable = true

        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.setPadding(dp(22), dp(22), dp(22), dp(20))
        card.background = LiquidGlassTheme.glassCard(activity, true, 26f, "#F2152036")

        card.addView(tv("📞 Panggilan selesai!", 20f, "#F8FAFC", true))
        val topics = tv(sum.topicLabel, 12f, "#94A3B8")
        topics.setPadding(0, dp(4), 0, dp(10))
        card.addView(topics)

        val verdict = if (sum.turns == 0) "Belum sempat ngobrol" else if (sum.fluency >= 80) "Luar biasa! 🌟" else if (sum.fluency >= 60) "Bagus! 👏" else "Terus berlatih! 💪"
        val score = tv("${sum.fluency}/100", 40f, "#34D399", true)
        score.gravity = Gravity.CENTER
        card.addView(score)
        card.addView(tv("Skor kelancaran • $verdict", 12f, "#CBD5E1"))

        val stats = LinearLayout(activity)
        stats.orientation = LinearLayout.VERTICAL
        stats.setPadding(0, dp(14), 0, dp(6))
        stats.addView(tv("💬 Giliran menjawab: ${sum.turns}", 13f, "#E2E8F0"))
        stats.addView(tv("✏️ Koreksi grammar ringan: ${sum.grammarFixes}", 13f, "#E2E8F0"))
        val words = if (sum.newWords.isEmpty()) "-" else sum.newWords.take(8).joinToString(", ")
        stats.addView(tv("🆕 Kosakata baru (${sum.newWords.size}): $words", 13f, "#E2E8F0"))
        stats.addView(tv("⭐ XP didapat: +${sum.xp}", 14f, "#FBBF24", true))
        card.addView(stats)

        val close = tv("Tutup", 15f, "#FFFFFF", true)
        close.gravity = Gravity.CENTER
        close.setPadding(dp(30), dp(12), dp(30), dp(12))
        close.background = LiquidGlassTheme.glassPill(activity, "#16A34A", "#4ADE80", 20f)
        close.setOnClickListener {
            ui.removeCallbacksAndMessages(null)
            dismiss()
        }
        LiquidGlassTheme.attachSpringTouch(close)
        val closeLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        closeLp.topMargin = dp(10)
        card.addView(close, closeLp)

        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        lp.setMargins(dp(22), 0, dp(22), 0)
        scrim.addView(card, lp)
        root.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}
