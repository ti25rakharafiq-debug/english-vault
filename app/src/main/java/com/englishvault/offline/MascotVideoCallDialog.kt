package com.englishvault.offline

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

/**
 * Layar Video Call penuh dengan gajah. Offline-first: TTS en-US + SpeechRecognizer (prefer offline),
 * balasan dari OfflineDialogueEngine (via ElephantCallBrain) dengan fallback lokal.
 */
class MascotVideoCallDialog(private val activity: Activity) :
    Dialog(activity, android.R.style.Theme_Black_NoTitleBar) {

    companion object {
        private const val REQ_AUDIO = 7731
        private const val PREFS = "ev_elephant_call_prefs"
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private var current: MascotVideoCallDialog? = null

        @JvmStatic
        fun show(activity: Activity) {
            if (activity.isFinishing) return
            val c = current
            if (c != null && c.isShowing) return
            val d = MascotVideoCallDialog(activity)
            current = d
            d.show()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private lateinit var elephant: ElephantCallView
    private lateinit var pip: MicPipView
    private lateinit var statusText: TextView
    private lateinit var userLine: TextView
    private lateinit var engText: TextView
    private lateinit var qText: TextView
    private lateinit var idText: TextView
    private lateinit var fbText: TextView
    private lateinit var hintText: TextView
    private lateinit var xpChip: TextView
    private lateinit var timerText: TextView
    private lateinit var captionScroll: ScrollView
    private lateinit var typeRow: LinearLayout
    private lateinit var input: EditText
    private lateinit var micCircle: TextView
    private lateinit var micLabel: TextView
    private var micPulse: ObjectAnimator? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsFailed = false
    private var pendingSpeak: String? = null
    private var currentUtter = ""
    private var utterSeq = 0
    private var fakeRunnable: Runnable? = null

    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var cancelledByUs = false
    private var micFailures = 0
    private var preferOfflineStt = true

    @Volatile
    private var released = false
    private var speaking = false
    private var lastReply: CallReply? = null
    private var lastSpoken = ""
    private var sessionXp = 0
    private var turns = 0
    private var elapsed = 0

    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density + 0.5f).toInt()

    // -------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.let { w ->
            w.setLayout(MATCH, MATCH)
            w.setBackgroundDrawable(ColorDrawable(Color.parseColor("#0B1B3A")))
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            w.statusBarColor = Color.parseColor("#0B1B3A")
            w.navigationBarColor = Color.parseColor("#312E81")
        }
        setContentView(buildUi())
        setOnDismissListener {
            releaseAll()
            if (current === this) current = null
        }
        ElephantCallBrain.resetSession()
        initTts()
        handler.postDelayed(timerTick, 1000L)
        elephant.setMood(CallMood.HAPPY)
        setStatus("Menghubungkan ke gajah… 🐘")
        handler.postDelayed({ if (!released) deliver(ElephantCallBrain.opening()) }, 700L)
    }

    private val timerTick = object : Runnable {
        override fun run() {
            if (released) return
            elapsed++
            timerText.text = String.format(Locale.US, "%02d:%02d • Terhubung", elapsed / 60, elapsed % 60)
            handler.postDelayed(this, 1000L)
        }
    }

    private fun releaseAll() {
        if (released) return
        released = true
        handler.removeCallbacksAndMessages(null)
        try { recognizer?.cancel() } catch (_: Throwable) { }
        try { recognizer?.destroy() } catch (_: Throwable) { }
        recognizer = null
        try { tts?.stop() } catch (_: Throwable) { }
        try { tts?.shutdown() } catch (_: Throwable) { }
        tts = null
        micPulse?.cancel()
        prefs.edit()
            .putInt("total_xp", prefs.getInt("total_xp", 0) + sessionXp)
            .putInt("calls", prefs.getInt("calls", 0) + 1)
            .apply()
        try {
            Toast.makeText(
                activity,
                "Panggilan selesai • $turns giliran • +$sessionXp XP ⭐",
                Toast.LENGTH_LONG
            ).show()
        } catch (_: Throwable) { }
        ElephantCallLauncher.onCallFinished?.invoke(sessionXp, turns)
    }

    // --------------------------------------------------------------------- UI

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeColor != 0) setStroke(dp(1), strokeColor)
        }

    private fun tv(sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(activity).apply {
            textSize = sizeSp
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun ctrl(emoji: String, label: String, color: Int, sizeDp: Int, desc: String, onClick: () -> Unit): LinearLayout {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = desc
        }
        val circle = TextView(activity).apply {
            text = emoji
            textSize = if (sizeDp >= 64) 28f else 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
        }
        box.addView(circle, LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)))
        val lb = tv(11f, Color.argb(210, 255, 255, 255)).apply { text = label; gravity = Gravity.CENTER }
        box.addView(lb, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(4) })
        box.setOnClickListener { onClick() }
        box.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80L).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
            }
            false
        }
        return box
    }

    private fun buildUi(): View {
        val root = FrameLayout(activity)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#0B1B3A"), Color.parseColor("#1E1B4B"), Color.parseColor("#312E81"))
        )
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))

        // top bar
        val top = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }
        val titleBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(tv(17f, Color.WHITE, true).apply { text = "🐘 Gajah Pintar" })
        timerText = tv(12f, Color.parseColor("#A5B4FC")).apply { text = "00:00 • Menghubungkan" }
        titleBox.addView(timerText)
        top.addView(titleBox, LinearLayout.LayoutParams(0, WRAP, 1f))
        xpChip = tv(13f, Color.parseColor("#422006"), true).apply {
            text = "⭐ 0 XP"
            background = rounded(Color.parseColor("#FBBF24"), 16)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        top.addView(xpChip, LinearLayout.LayoutParams(WRAP, WRAP))
        col.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        // stage
        val stage = FrameLayout(activity)
        elephant = ElephantCallView(activity)
        stage.addView(elephant, FrameLayout.LayoutParams(MATCH, MATCH))
        pip = MicPipView(activity)
        pip.contentDescription = "Kotak kamu. Ketuk untuk mulai atau berhenti bicara."
        pip.setOnClickListener { toggleMic() }
        stage.addView(pip, FrameLayout.LayoutParams(dp(92), dp(124)).apply {
            gravity = Gravity.TOP or Gravity.END
            setMargins(0, dp(6), dp(14), 0)
        })
        statusText = tv(12.5f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.argb(110, 15, 23, 42), 16)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            text = ""
        }
        stage.addView(statusText, FrameLayout.LayoutParams(WRAP, WRAP).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(6)
        })
        col.addView(stage, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // caption card
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        userLine = tv(12f, Color.parseColor("#93C5FD")).apply { visibility = View.GONE }
        engText = tv(19f, Color.WHITE, true).apply { text = "…" }
        qText = tv(16f, Color.parseColor("#FDE68A"), true).apply {
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        idText = tv(13f, Color.parseColor("#CBD5E1")).apply {
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        fbText = tv(12.5f, Color.parseColor("#86EFAC")).apply {
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        hintText = tv(13f, Color.parseColor("#FDE68A")).apply {
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        card.addView(userLine)
        card.addView(engText)
        card.addView(qText)
        card.addView(idText)
        card.addView(fbText)
        card.addView(hintText)
        captionScroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            background = rounded(Color.argb(46, 255, 255, 255), 20, Color.argb(60, 255, 255, 255))
        }
        captionScroll.addView(card)
        col.addView(captionScroll, LinearLayout.LayoutParams(MATCH, dp(176)).apply {
            setMargins(dp(14), dp(4), dp(14), dp(8))
        })

        // ketik cepat
        typeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(14), 0, dp(14), dp(8))
        }
        input = EditText(activity).apply {
            hint = "Ketik jawabanmu (English)…"
            setHintTextColor(Color.argb(130, 255, 255, 255))
            setTextColor(Color.WHITE)
            textSize = 15f
            background = rounded(Color.argb(46, 255, 255, 255), 24, Color.argb(70, 255, 255, 255))
            setPadding(dp(16), dp(10), dp(16), dp(10))
            imeOptions = EditorInfo.IME_ACTION_SEND
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_SEND ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                ) {
                    sendTyped()
                    true
                } else {
                    false
                }
            }
        }
        typeRow.addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
        val sendBtn = TextView(activity).apply {
            text = "➤"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#6366F1")) }
            contentDescription = "Kirim"
            setOnClickListener { sendTyped() }
        }
        typeRow.addView(sendBtn, LinearLayout.LayoutParams(dp(46), dp(46)).apply { leftMargin = dp(8) })
        col.addView(typeRow, LinearLayout.LayoutParams(MATCH, WRAP))

        // kontrol
        val controls = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(16))
        }
        val hintBtn = ctrl("💡", "Hint", Color.parseColor("#F59E0B"), 52, "Tampilkan petunjuk jawaban") { showHint() }
        val repeatBtn = ctrl("🔁", "Ulangi Suara", Color.parseColor("#0EA5E9"), 52, "Ulangi suara gajah") { repeatVoice() }
        val micBtn = ctrl("🎙", "Mic / VN", Color.parseColor("#6366F1"), 72, "Mic. Ketuk untuk bicara") { toggleMic() }
        val kbBtn = ctrl("⌨", "Ketik", Color.parseColor("#14B8A6"), 52, "Ketik jawaban cepat") { toggleTyping() }
        val endBtn = ctrl("✖", "Akhiri", Color.parseColor("#EF4444"), 52, "Akhiri panggilan") { dismiss() }
        micCircle = micBtn.getChildAt(0) as TextView
        micLabel = micBtn.getChildAt(1) as TextView
        for (b in listOf(hintBtn, repeatBtn, micBtn, kbBtn, endBtn)) {
            controls.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        col.addView(controls, LinearLayout.LayoutParams(MATCH, WRAP))
        return root
    }

    private fun setStatus(s: String) {
        statusText.text = s
        statusText.visibility = if (s.isBlank()) View.GONE else View.VISIBLE
    }

    private fun updateMicUi() {
        if (listening) {
            micCircle.text = "⏹"
            (micCircle.background as? GradientDrawable)?.setColor(Color.parseColor("#EF4444"))
            micLabel.text = "Stop"
            if (micPulse == null) {
                micPulse = ObjectAnimator.ofPropertyValuesHolder(
                    micCircle,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.14f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.14f)
                ).apply {
                    duration = 520L
                    repeatCount = ObjectAnimator.INFINITE
                    repeatMode = ObjectAnimator.REVERSE
                }
            }
            micPulse?.start()
        } else {
            micPulse?.cancel()
            micCircle.scaleX = 1f
            micCircle.scaleY = 1f
            micCircle.text = "🎙"
            (micCircle.background as? GradientDrawable)?.setColor(Color.parseColor("#6366F1"))
            micLabel.text = "Mic / VN"
        }
    }

    // ------------------------------------------------------------- percakapan

    private fun deliver(r: CallReply) {
        if (released) return
        lastReply = r
        engText.text = r.english
        if (r.followUp.isBlank()) {
            qText.visibility = View.GONE
        } else {
            qText.text = r.followUp
            qText.visibility = View.VISIBLE
        }
        val id = listOf(r.indo, r.followUpIndo).filter { it.isNotBlank() }.joinToString("\n")
        if (id.isBlank()) {
            idText.visibility = View.GONE
        } else {
            idText.text = "Arti: $id"
            idText.visibility = View.VISIBLE
        }
        if (r.feedback.isBlank()) {
            fbText.visibility = View.GONE
        } else {
            fbText.text = "✏️ ${r.feedback}"
            fbText.visibility = View.VISIBLE
        }
        hintText.visibility = View.GONE
        if (r.xp > 0) {
            sessionXp += r.xp
            xpChip.text = "⭐ $sessionXp XP"
            xpChip.animate().scaleX(1.25f).scaleY(1.25f).setDuration(140L).withEndAction {
                xpChip.animate().scaleX(1f).scaleY(1f).setDuration(200L).start()
            }.start()
        }
        captionScroll.post { captionScroll.scrollTo(0, 0) }
        elephant.setMood(r.mood)
        speak(r.spokenText)
    }

    private fun submitUser(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || released) return
        stopListeningHard()
        currentUtter = ""
        try { tts?.stop() } catch (_: Throwable) { }
        cancelFake()
        setSpeaking(false)
        turns++
        userLine.text = "Kamu: $text"
        userLine.visibility = View.VISIBLE
        hintText.visibility = View.GONE
        elephant.setMood(CallMood.THINKING)
        setStatus("Gajah sedang berpikir…")
        val started = SystemClock.uptimeMillis()
        Thread {
            val reply = try {
                ElephantCallBrain.next(activity.applicationContext, text)
            } catch (_: Throwable) {
                ElephantCallBrain.safeFallback()
            }
            val wait = (480L - (SystemClock.uptimeMillis() - started)).coerceAtLeast(0L)
            handler.postDelayed({ if (!released) deliver(reply) }, wait)
        }.start()
    }

    private fun sendTyped() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        hideKeyboard()
        submitUser(t)
    }

    private fun showHint() {
        val h = lastReply?.hint.orEmpty().ifBlank { "Jawab 1 kalimat lengkap, misalnya: \"I like ... because ...\"" }
        hintText.text = "💡 Coba bilang: \"$h\""
        hintText.visibility = View.VISIBLE
        captionScroll.post { captionScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun repeatVoice() {
        if (lastSpoken.isBlank()) return
        stopListeningHard()
        lastReply?.let { elephant.setMood(it.mood) }
        speak(lastSpoken)
    }

    // -------------------------------------------------------------------- TTS

    private fun setSpeaking(b: Boolean) {
        speaking = b
        elephant.setSpeaking(b)
    }

    private fun initTts() {
        tts = TextToSpeech(activity.applicationContext) { status ->
            handler.post {
                if (released) return@post
                if (status == TextToSpeech.SUCCESS) {
                    val r = tts?.setLanguage(Locale.US)
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        ttsFailed = true
                        setStatus("Suara Inggris offline belum terpasang (Setelan → Text-to-speech). Teks tetap tampil.")
                    } else {
                        ttsReady = true
                        tts?.setSpeechRate(0.92f)
                        tts?.setOnUtteranceProgressListener(utteranceListener)
                    }
                } else {
                    ttsFailed = true
                    setStatus("Mesin suara tidak tersedia. Teks tetap tampil.")
                }
                pendingSpeak?.let {
                    pendingSpeak = null
                    speak(it)
                }
            }
        }
    }

    private val utteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            handler.post { if (!released && utteranceId == currentUtter) setSpeaking(true) }
        }

        override fun onDone(utteranceId: String?) {
            handler.post { if (!released && utteranceId == currentUtter) onSpeechFinished() }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            handler.post { if (!released && utteranceId == currentUtter) onSpeechFinished() }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            handler.post { if (!released && utteranceId == currentUtter) onSpeechFinished() }
        }
    }

    private fun speak(text: String) {
        lastSpoken = text
        if (text.isBlank()) return
        cancelFake()
        if (ttsFailed) {
            fakeSpeak(text)
            return
        }
        val engine = tts
        if (!ttsReady || engine == null) {
            pendingSpeak = text
            return
        }
        val id = "evcall_" + (++utterSeq)
        currentUtter = id
        try { engine.stop() } catch (_: Throwable) { }
        setSpeaking(true)
        setStatus("Gajah sedang bicara…")
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
        if (res != TextToSpeech.SUCCESS) {
            currentUtter = ""
            fakeSpeak(text)
        }
    }

    private fun fakeSpeak(text: String) {
        setSpeaking(true)
        setStatus("Gajah sedang bicara…")
        val r = Runnable { if (!released) onSpeechFinished() }
        fakeRunnable = r
        handler.postDelayed(r, (text.length * 55L).coerceIn(1200L, 6000L))
    }

    private fun cancelFake() {
        fakeRunnable?.let { handler.removeCallbacks(it) }
        fakeRunnable = null
    }

    private fun onSpeechFinished() {
        cancelFake()
        setSpeaking(false)
        setStatus("Giliranmu! Tekan Mic 🎙 atau ketik jawabanmu ⌨")
        handler.postDelayed({
            if (!released && !listening && !speaking) elephant.setMood(CallMood.IDLE)
        }, 900L)
    }

    // -------------------------------------------------------------------- STT

    private fun toggleMic() {
        if (listening) {
            setStatus("Memproses suaramu…")
            try { recognizer?.stopListening() } catch (_: Throwable) { }
            return
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO)
            setStatus("Izinkan mikrofon dulu, lalu tekan Mic lagi. Atau ketik jawabanmu ⌨")
            showTyping(true)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            setStatus("Pengenal suara tidak tersedia di HP ini. Ketik saja ya ⌨")
            showTyping(true)
            return
        }
        startListening()
    }

    private fun startListening() {
        currentUtter = ""
        try { tts?.stop() } catch (_: Throwable) { }
        cancelFake()
        setSpeaking(false)
        cancelledByUs = false
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(activity).also {
            it.setRecognitionListener(recListener)
            recognizer = it
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (preferOfflineStt) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, activity.packageName)
        }
        listening = true
        elephant.setMood(CallMood.LISTENING)
        pip.setActive(true)
        updateMicUi()
        setStatus("Gajah mendengarkan… ngomong sekarang 🎙")
        try {
            r.startListening(i)
        } catch (_: Throwable) {
            listening = false
            pip.setActive(false)
            updateMicUi()
            setStatus("Mic gagal dimulai. Ketik jawabanmu ⌨")
            showTyping(true)
        }
    }

    private fun stopListeningHard() {
        if (!listening) return
        cancelledByUs = true
        try { recognizer?.cancel() } catch (_: Throwable) { }
        listening = false
        pip.setActive(false)
        updateMicUi()
    }

    private fun settleIdleSoon() {
        handler.postDelayed({
            if (!released && !listening && !speaking) elephant.setMood(CallMood.IDLE)
        }, 1600L)
    }

    private val recListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { }
        override fun onBeginningOfSpeech() { }
        override fun onRmsChanged(rmsdB: Float) { pip.setLevel(rmsdB) }
        override fun onBufferReceived(buffer: ByteArray?) { }
        override fun onEndOfSpeech() {
            if (!released) setStatus("Memproses suaramu…")
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!p.isNullOrBlank() && !released) {
                userLine.text = "Kamu: $p…"
                userLine.visibility = View.VISIBLE
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) { }

        override fun onResults(results: Bundle?) {
            if (released) return
            listening = false
            pip.setActive(false)
            updateMicUi()
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (text.isNullOrBlank()) {
                noSpeech()
            } else {
                micFailures = 0
                submitUser(text)
            }
        }

        override fun onError(error: Int) {
            if (released) return
            if (cancelledByUs) {
                cancelledByUs = false
                return
            }
            listening = false
            pip.setActive(false)
            updateMicUi()
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> noSpeech()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    setStatus("Izin mikrofon belum diberikan. Ketik jawabanmu ⌨")
                    showTyping(true)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    try { recognizer?.destroy() } catch (_: Throwable) { }
                    recognizer = null
                    setStatus("Pengenal suara sibuk. Tekan Mic lagi.")
                }
                else -> {
                    if (preferOfflineStt) {
                        preferOfflineStt = false
                        setStatus("Mencoba mode suara standar… ngomong lagi 🎙")
                        handler.postDelayed({
                            if (!released) startListening()
                        }, 250L)
                    } else {
                        micFailures++
                        setStatus("Gangguan suara/mic (kode $error). Tekan Mic lagi atau ketik ⌨")
                        if (micFailures >= 2) showTyping(true)
                    }
                }
            }
        }
    }

    private fun noSpeech() {
        micFailures++
        elephant.setMood(CallMood.CONFUSED)
        setStatus("Gajah tidak dengar apa-apa 🙉 Coba lagi atau ketik ⌨")
        if (micFailures >= 2) showTyping(true)
        settleIdleSoon()
    }

    // ------------------------------------------------------------- ketik cepat

    private fun toggleTyping() {
        showTyping(typeRow.visibility != View.VISIBLE)
    }

    private fun showTyping(show: Boolean) {
        if (show) {
            typeRow.visibility = View.VISIBLE
            input.requestFocus()
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        } else {
            typeRow.visibility = View.GONE
            hideKeyboard()
        }
    }

    private fun hideKeyboard() {
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(input.windowToken, 0)
    }
}

/** Kotak PiP "kamu": avatar + bar suara yang bereaksi pada level mic. */
private class MicPipView(context: Context) : View(context) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(70, 255, 255, 255)
        strokeWidth = 2f
    }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }
    private val rect = RectF()
    private val bars = FloatArray(9)
    private var active = false
    private var level = 0f

    init {
        isClickable = true
    }

    fun setActive(a: Boolean) {
        active = a
        postInvalidateOnAnimation()
    }

    fun setLevel(rms: Float) {
        level = ((rms + 2f) / 12f).coerceIn(0f, 1f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bg.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            Color.parseColor("#334155"), Color.parseColor("#0F172A"), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 16f * resources.displayMetrics.density
        rect.set(1f, 1f, w - 1f, h - 1f)
        canvas.drawRoundRect(rect, r, r, bg)
        canvas.drawRoundRect(rect, r, r, border)

        txt.textSize = h * 0.26f
        canvas.drawText("🧑", w / 2f, h * 0.36f, txt)

        val now = SystemClock.uptimeMillis() * 0.012f
        val n = bars.size
        val gap = w * 0.04f
        val bw = (w * 0.76f - gap * (n - 1)) / n
        val x0 = w * 0.12f
        var moving = false
        for (i in 0 until n) {
            val target = if (active) level * (0.35f + 0.65f * abs(sin(now + i * 0.9f))) else 0.04f
            bars[i] += (target - bars[i]) * 0.3f
            if (bars[i] > 0.06f) moving = true
            val bh = bars[i] * h * 0.28f + h * 0.02f
            val cy = h * 0.62f
            bar.color = if (active) Color.parseColor("#34D399") else Color.argb(120, 148, 163, 184)
            rect.set(x0 + i * (bw + gap), cy - bh, x0 + i * (bw + gap) + bw, cy + bh)
            canvas.drawRoundRect(rect, bw / 2f, bw / 2f, bar)
        }

        txt.textSize = h * 0.1f
        txt.color = if (active) Color.parseColor("#FCA5A5") else Color.WHITE
        canvas.drawText(if (active) "● REC" else "Kamu", w / 2f, h * 0.86f, txt)
        txt.color = Color.WHITE
        if (active || moving) postInvalidateOnAnimation()
    }
}
