package com.englishvault.offline

import android.Manifest
import android.widget.FrameLayout
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var db: EnglishLexiconDb
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var onImageCapturedCallback: ((Bitmap) -> Unit)? = null
    private var onVoiceTranscriptCallback: ((String, Boolean) -> Unit)? = null
    private var voiceLangCode = "en-US"
    private val transcriptHistory = mutableListOf<String>()

    private val cameraPreviewLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            onImageCapturedCallback?.invoke(bmp)
        } else {
            Toast.makeText(this, "Pengambilan foto dibatalkan.", Toast.LENGTH_SHORT).show()
        }
    }

    private val galleryPickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val bmp = VisionVoiceEngine.loadScaledBitmapFromUri(this, uri)
            if (bmp != null) {
                onImageCapturedCallback?.invoke(bmp)
            } else {
                Toast.makeText(this, "Gagal membaca gambar dari galeri.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        val camOk = perms[Manifest.permission.CAMERA] == true
        val micOk = perms[Manifest.permission.RECORD_AUDIO] == true
        if (camOk) {
            cameraPreviewLauncher.launch(null)
        } else if (micOk) {
            startVoiceListeningInternal()
        }
    }

    private var activeTab = 0 // 0=Belajar, 1=Slang, 2=Game, 3=Translate, 4=Tutor
    private var difficultyMode = 1 // 0=Bermain, 1=Pemula, 2=Menengah, 3=Mahir, 4=Expert
    private var slangRegionFilter = "US"
    private var slangSearchQuery = ""
    private var hideDailyMeaning = false

    // Wadah dinamis untuk merender ulang layar tanpa me-reload seluruh activity
    private lateinit var rootLayout: LinearLayout
    private lateinit var contentScroll: ScrollView
    private lateinit var pageContainer: LinearLayout
    private lateinit var bottomNavBar: LinearLayout

    private fun isDark(): Boolean = db.getStat("dark_theme", "0") == "1"
    private fun primaryText(): Int = if (isDark()) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
    private fun secondaryText(): Int = if (isDark()) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = EnglishLexiconDb(this)
        tts = TextToSpeech(this, this)

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        contentScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
        }

        pageContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(dp(18), dp(20), dp(18), dp(28))
        }
        contentScroll.addView(pageContainer)

        bottomNavBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }

        rootLayout.addView(contentScroll)
        rootLayout.addView(bottomNavBar)
        val mascotHost = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        mascotHost.addView(
            rootLayout,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        setContentView(mascotHost)
        NeuralVoiceEngine.initAsync(this)
        installElephantMascot(mascotHost)

        handleWidgetIntent(intent)
        renderScreen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
        renderScreen()
    }

    private fun handleWidgetIntent(incoming: Intent?) {
        val action = incoming?.getStringExtra(WidgetSyncHelper.EXTRA_WIDGET_ACTION) ?: return
        incoming.removeExtra(WidgetSyncHelper.EXTRA_WIDGET_ACTION)
        when (action) {
            WidgetSyncHelper.ACTION_SPEAK_WOTD -> {
                val wotd = db.getWordOfTheDay()
                activeTab = 0
                rootLayout.postDelayed({ speakEnglish(wotd.english) }, 450L)
            }
            WidgetSyncHelper.ACTION_QUICK_QUIZ -> {
                activeTab = 0
                rootLayout.postDelayed({ openQuickQuizDialog() }, 250L)
            }
            WidgetSyncHelper.ACTION_OPEN_TRANSLATE -> {
                activeTab = 3
            }
            WidgetSyncHelper.ACTION_OPEN_TUTOR -> {
                val wotd = db.getWordOfTheDay()
                db.setStat("pending_tutor_prompt", "Jelaskan arti kata '${wotd.english}' (${wotd.indonesian}) beserta contoh kalimatnya.")
                activeTab = 4
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale.US)
            ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun launchCameraScan(onResult: (Bitmap) -> Unit) {
        onImageCapturedCallback = onResult
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraPreviewLauncher.launch(null)
        } else {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
        }
    }

    private fun launchGalleryScan(onResult: (Bitmap) -> Unit) {
        onImageCapturedCallback = onResult
        galleryPickerLauncher.launch("image/*")
    }

    private fun startVoiceSession(langCode: String, onTranscript: (String, Boolean) -> Unit) {
        voiceLangCode = langCode
        onVoiceTranscriptCallback = onTranscript
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVoiceListeningInternal()
        } else {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
    }

    private var voicePreferOffline = true

    private fun startVoiceListeningInternal() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLangCode)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                if (voicePreferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onVoiceTranscriptCallback?.invoke("🎙️ Mendengarkan ($voiceLangCode)... silakan bicara sekarang!", false)
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    if (voicePreferOffline && error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        voicePreferOffline = false
                        startVoiceListeningInternal()
                        return
                    }
                    onVoiceTranscriptCallback?.invoke("⚠️ Suara tidak tertangkap (kode $error). Ketuk tombol Voice untuk ulang.", true)
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotEmpty()) {
                        onVoiceTranscriptCallback?.invoke(text, true)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (partial.isNotEmpty()) {
                        onVoiceTranscriptCallback?.invoke(partial, false)
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Layanan Voice belum tersedia di perangkat: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        videoCallDialog?.let {
            it.onClosed = null
            it.dismiss()
        }
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        NeuralVoiceEngine.stop()
        super.onDestroy()
        evTts?.shutdown()  // EV_TRANSLATE_PATCH
    }

    private fun speakEnglish(text: String, pitch: Float = 1.0f, rate: Float = 0.96f) {
        val persona = NeuralVoiceEngine.personaFromPitchRate(pitch, rate)
        val isChat = pitch != 1.0f || rate != 0.96f
        if (NeuralVoiceEngine.speak(this, text, persona = persona, conversational = isChat)) return
        if (ttsReady && tts != null) {
            tts?.setPitch(pitch)
            tts?.setSpeechRate(rate)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "EV_TTS")
        } else {
            Toast.makeText(this, "Audio: \"$text\"", Toast.LENGTH_SHORT).show()
        }
    }

    // ==================== VIDEO CALL MASKOT GAJAH (EV_VIDEOCALL_PATCH) ====================
    private val evVideoCallTab = 99
    private var evPrevTab = 0
    private var videoCallDialog: MascotVideoCallDialog? = null

    fun openMascotVideoCall() {
        if (isFinishing || isDestroyed) return
        if (isElephantMenuShowing()) dismissElephantMenu()
        videoCallDialog?.let {
            it.onClosed = null
            it.dismiss()
        }
        val bridge = object : MascotVideoCallDialog.Bridge {
            override fun speak(text: String, slow: Boolean, onSpeechStart: () -> Unit, onSpeechDone: () -> Unit) {
                vcSpeak(text, slow, onSpeechStart, onSpeechDone)
            }

            override fun stopSpeaking() {
                NeuralVoiceEngine.stop()
                try {
                    tts?.stop()
                    tts?.setPitch(1.0f)
                    tts?.setSpeechRate(1.0f)
                } catch (e: Exception) {
                }
            }

            override fun listen(onTranscript: (String, Boolean) -> Unit) {
                startVoiceSession("en-US", onTranscript)
            }

            override fun stopListening() {
                try {
                    speechRecognizer?.cancel()
                } catch (e: Exception) {
                }
                onVoiceTranscriptCallback = null
            }
        }
        val dlg = MascotVideoCallDialog(this, db, bridge)
        dlg.onClosed = {
            videoCallDialog = null
            if (!isFinishing && !isDestroyed) renderScreen()
        }
        videoCallDialog = dlg
        dlg.show()
    }

    private fun vcSpeak(text: String, slow: Boolean, onSpeechStart: () -> Unit, onSpeechDone: () -> Unit) {
        if (NeuralVoiceEngine.speak(this@MainActivity, text, persona = NeuralVoiceEngine.Persona.GAJAH, slow = slow, conversational = true, onStart = onSpeechStart, onDone = onSpeechDone)) return
        val engine = tts
        if (!ttsReady || engine == null) {
            runOnUiThread { onSpeechStart() }
            val ms = (text.length * 62L).coerceIn(900L, 9000L)
            rootLayout.postDelayed({ onSpeechDone() }, ms)
            return
        }
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val uid = "EV_VC_" + System.nanoTime()
        engine.setPitch(1.12f)
        engine.setSpeechRate(if (slow) 0.78f else 0.95f)
        engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == uid) main.post { onSpeechStart() }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == uid) main.post { onSpeechDone() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == uid) main.post { onSpeechDone() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == uid) main.post { onSpeechDone() }
            }
        })
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, uid)
    }

    private fun buildVideoCallCard(): View {
        val calls = db.getStat("videocall_calls", "0")
        val best = db.getStat("videocall_best", "0")
        val card = LinearLayout(this).apply {
            tag = "ev_elephant_call_card"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = LiquidGlassTheme.categoryCard(this@MainActivity, isDark(), Color.parseColor("#EF4444"), 20f)
            LiquidGlassTheme.attachSpringTouch(this)
            setOnClickListener { openMascotVideoCall() }
        }
        card.addView(TextView(this).apply {
            text = "🐘"
            textSize = 32f
            setPadding(0, 0, dp(12), 0)
        })
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(this).apply {
            text = "📞 Video Call dengan Maskot Gajah"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        col.addView(TextView(this).apply {
            text = "Gajah menelepon & bertanya, kamu jawab pakai suara. 100% offline • +XP\nPanggilan: $calls • Skor terbaik: $best"
            textSize = 11f
            setTextColor(secondaryText())
        })
        card.addView(col)
        card.addView(TextView(this).apply {
            text = "Angkat ▶"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setTextColor(Color.WHITE)
            background = LiquidGlassTheme.glassPill(this@MainActivity, "#EF4444", "#FCA5A5", 16f)
        })
        return card
    }
    private fun dp(v: Int): Int = LiquidGlassTheme.dp(this, v)
    private fun spaceH(v: Int): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(v)) }
    private fun spaceW(v: Int): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(v), 1) }

    // ==================== MASKOT GAJAH NGAMBANG (SHORTCUT) ====================
    private class ElephantShortcut(val tab: Int, val emoji: String, val label: String, val hex: String)

    private var elephantHost: FrameLayout? = null
    private var elephantMascot: FloatingElephantMascotView? = null

    private val elephantMenuBackCallback = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            dismissElephantMenu()
        }
    }

    private fun installElephantMascot(host: FrameLayout) {
        // Aman dipanggil berulang: tidak pernah menggandakan maskot.
        val existing = elephantMascot
        if (existing != null && existing.parent === host) return
        host.findViewWithTag<View>(FloatingElephantMascotView.VIEW_TAG)?.let { host.removeView(it) }

        elephantHost = host
        val mascot = FloatingElephantMascotView(this)
        mascot.layoutParams = FrameLayout.LayoutParams(
            dp(FloatingElephantMascotView.SIZE_DP),
            dp(FloatingElephantMascotView.SIZE_DP),
            Gravity.TOP or Gravity.START
        )
        mascot.setOnClickListener {
            if (isElephantMenuShowing()) dismissElephantMenu() else showElephantShortcutMenu()
        }
        host.addView(mascot)
        elephantMascot = mascot
        onBackPressedDispatcher.addCallback(this, elephantMenuBackCallback)
    }

    private fun isElephantMenuShowing(): Boolean {
        val host = elephantHost ?: return false
        return host.findViewWithTag<View>("ev_elephant_menu_panel") != null
    }

    private fun removeElephantMenuViews(host: FrameLayout) {
        var guard = 0
        while (guard < 8) {
            val v = host.findViewWithTag<View>("ev_elephant_menu_scrim")
                ?: host.findViewWithTag<View>("ev_elephant_menu_panel")
                ?: break
            host.removeView(v)
            guard++
        }
    }

    private fun dismissElephantMenu() {
        val host = elephantHost ?: return
        elephantMenuBackCallback.isEnabled = false
        val scrim = host.findViewWithTag<View>("ev_elephant_menu_scrim")
        val panel = host.findViewWithTag<View>("ev_elephant_menu_panel")
        panel?.let { p ->
            p.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(120L)
                .withEndAction { host.removeView(p) }.start()
        }
        scrim?.let { sc ->
            sc.animate().alpha(0f).setDuration(120L)
                .withEndAction { host.removeView(sc) }.start()
        }
    }

    private fun showElephantShortcutMenu() {
        val host = elephantHost ?: return
        val mascot = elephantMascot ?: return
        removeElephantMenuViews(host)

        val dark = isDark()
        val panelW = dp(240)
        val items = listOf(
            ElephantShortcut(0, "📚", "Belajar & Grammar", "#10B981"),
            ElephantShortcut(1, "💬", "Slang", "#EC4899"),
            ElephantShortcut(2, "🎮", "Game", "#F59E0B"),
            ElephantShortcut(3, "🌐", "Translate", "#0EA5E9"),
            ElephantShortcut(4, "🤖", "Tutor AI", "#8B5CF6"),
            ElephantShortcut(evVideoCallTab, "📞", "Video Call Maskot Gajah", "#EF4444")
        )

        val scrim = View(this)
        scrim.tag = "ev_elephant_menu_scrim"
        scrim.setBackgroundColor(if (dark) Color.parseColor("#80000000") else Color.parseColor("#55000000"))
        scrim.isClickable = true
        scrim.alpha = 0f
        scrim.setOnClickListener { dismissElephantMenu() }
        host.addView(
            scrim,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        val panel = LinearLayout(this)
        panel.tag = "ev_elephant_menu_panel"
        panel.orientation = LinearLayout.VERTICAL
        panel.background = LiquidGlassTheme.glassCard(
            this, dark, 24f, if (dark) "#F2152036" else "#F5FFFFFF"
        )
        panel.setPadding(dp(12), dp(12), dp(12), dp(10))
        panel.isClickable = true

        val title = TextView(this)
        title.text = "🐘 Pintasan cepat"
        title.textSize = 16f
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(primaryText())
        panel.addView(title)

        val subtitle = TextView(this)
        subtitle.text = "Ketuk untuk langsung pindah tab"
        subtitle.textSize = 12f
        subtitle.setTextColor(secondaryText())
        subtitle.setPadding(0, dp(2), 0, dp(4))
        panel.addView(subtitle)

        items.forEach { item ->
            val accent = Color.parseColor(item.hex)
            val selected = activeTab == item.tab

            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(10), dp(9), dp(12), dp(9))
            row.background = if (selected) {
                LiquidGlassTheme.categoryCard(this, dark, accent, 16f)
            } else {
                LiquidGlassTheme.glassPill(
                    this,
                    if (dark) "#22FFFFFF" else "#0F0F172A",
                    if (dark) "#22FFFFFF" else "#140F172A",
                    16f
                )
            }

            val badge = TextView(this)
            badge.text = item.emoji
            badge.textSize = 18f
            badge.gravity = Gravity.CENTER
            badge.background = LiquidGlassTheme.solidCircle(
                LiquidGlassTheme.withAlpha(accent, if (dark) 0x40 else 0x2A)
            )
            row.addView(badge, LinearLayout.LayoutParams(dp(38), dp(38)))

            val label = TextView(this)
            label.text = item.label
            label.textSize = 14.5f
            label.typeface = Typeface.DEFAULT_BOLD
            label.setTextColor(primaryText())
            val labelLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            labelLp.leftMargin = dp(12)
            row.addView(label, labelLp)

            val trailing = TextView(this)
            trailing.text = if (selected) "●" else "›"
            trailing.textSize = if (selected) 12f else 20f
            trailing.setTextColor(if (selected) accent else secondaryText())
            row.addView(trailing)

            row.setOnClickListener {
                dismissElephantMenu()
                if (activeTab != item.tab) {
                    activeTab = item.tab
                    renderScreen()
                } else {
                    contentScroll.smoothScrollTo(0, 0)
                }
            }
            LiquidGlassTheme.attachSpringTouch(row)

            val rowLp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            rowLp.topMargin = dp(6)
            panel.addView(row, rowLp)
        }

        panel.measure(
            View.MeasureSpec.makeMeasureSpec(panelW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val panelH = panel.measuredHeight
        val gap = dp(10)
        val hostW = host.width
        val hostH = host.height
        val mascotOnLeft = (mascot.x + mascot.width / 2f) < hostW / 2f
        var px = if (mascotOnLeft) (mascot.x + mascot.width + gap).toInt() else (mascot.x - panelW - gap).toInt()
        px = px.coerceIn(dp(8), maxOf(dp(8), hostW - panelW - dp(8)))
        var py = (mascot.y + mascot.height / 2f - panelH / 2f).toInt()
        py = py.coerceIn(dp(12), maxOf(dp(12), hostH - panelH - dp(12)))

        val lp = FrameLayout.LayoutParams(
            panelW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START
        )
        lp.leftMargin = px
        lp.topMargin = py
        host.addView(panel, lp)
        mascot.bringToFront()

        panel.pivotX = if (mascotOnLeft) 0f else panelW.toFloat()
        panel.pivotY = panelH / 2f
        panel.alpha = 0f
        panel.scaleX = 0.88f
        panel.scaleY = 0.88f
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220L)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.2f)).start()
        scrim.animate().alpha(1f).setDuration(180L).start()

        elephantMenuBackCallback.isEnabled = true
    }


    private fun renderScreen() {
        if (activeTab == evVideoCallTab) {
            activeTab = evPrevTab
            rootLayout.post { openMascotVideoCall() }
        } else {
            evPrevTab = activeTab
        }
        rootLayout.background = LiquidGlassTheme.auroraBackdrop(isDark())
        bottomNavBar.background = LiquidGlassTheme.glassCard(this, isDark(), 26f)
        pageContainer.removeAllViews()
        contentScroll.scrollTo(0, 0)

        when (activeTab) {
            0 -> renderBelajarTab()
            1 -> renderSlangTab()
            2 -> renderGameTab()
            3 -> renderTranslateTab()
            else -> renderTutorTab()
        }

        renderBottomNav()
        WidgetSyncHelper.updateAllWidgets(this)
    }

    // ==================== TAB 0: BELAJAR ====================
    private fun renderBelajarTab() {
        val xp = db.getStat("xp", "290").toIntOrNull() ?: 290
        val streak = db.getStat("streak", "1").toIntOrNull() ?: 1
        val level = (xp / 300) + 1
        val xpInLevel = xp % 300
        val mastered = db.getMasteredCount()
        val totalWords = db.getTotalVocabCount()

        // Top Bar: Judul + Tombol Ganti Tema Gelap/Terang
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBlock.addView(TextView(this).apply {
            text = "Ayo belajar!"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        titleBlock.addView(TextView(this).apply {
            text = "Inggris - Indonesia • $totalWords kata aktif"
            textSize = 13f
            setTextColor(secondaryText())
        })

        val themeBtn = TextView(this).apply {
            text = if (isDark()) "☀️ Terang" else "🌙 Gelap"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setTextColor(primaryText())
            background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 16f)
            LiquidGlassTheme.attachSpringTouch(this)
            setOnClickListener {
                db.setStat("dark_theme", if (isDark()) "0" else "1")
                renderScreen()
            }
        }
        topRow.addView(titleBlock)
        topRow.addView(themeBtn)
        pageContainer.addView(topRow)
        pageContainer.addView(spaceH(14))

        // Hero Gamification Glass Card (Streak, Level, Kata Hafal, XP Bar)
        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = LiquidGlassTheme.heroGlassCard(this@MainActivity, isDark(), 24f)
        }

        val badgesRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun makeBadge(label: String, tint: String): TextView = TextView(this).apply {
            text = label
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor(if (isDark()) "#F8FAFC" else "#0F172A"))
            background = LiquidGlassTheme.glassPill(this@MainActivity, tint, "#4094A3B8", 16f)
        }
        badgesRow.addView(makeBadge("🔥 $streak hari beruntun", if (isDark()) "#33F97316" else "#FFF7ED"))
        badgesRow.addView(spaceW(8))
        badgesRow.addView(makeBadge("★ Lv $level", if (isDark()) "#33FBBF24" else "#FEFCE8"))
        badgesRow.addView(spaceW(8))
        badgesRow.addView(makeBadge("✓ $mastered hafal", if (isDark()) "#3334D399" else "#ECFDF5"))

        heroCard.addView(badgesRow)
        heroCard.addView(spaceH(12))

        // XP Progress Bar
        val pctXp = ((xpInLevel * 100f) / 300f).toInt().coerceIn(4, 100)
        val track = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(if (isDark()) Color.parseColor("#33FFFFFF") else Color.parseColor("#330F172A"))
            }
        }
        val fill = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, pctXp.toFloat())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#3B82F6"), Color.parseColor("#8B5CF6"))
            ).apply { cornerRadius = dp(8).toFloat() }
        }
        val rem = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (100 - pctXp).toFloat())
        }
        track.addView(fill)
        track.addView(rem)
        heroCard.addView(track)
        heroCard.addView(spaceH(6))

        heroCard.addView(TextView(this).apply {
            text = "$xpInLevel / 300 XP menuju level berikutnya (Total XP: $xp)"
            textSize = 12f
            setTextColor(secondaryText())
        })
        pageContainer.addView(heroCard)
        pageContainer.addView(spaceH(12))

        val mascotLessonBtn = TextView(this).apply {
            text = "🎭 Mulai Sesi Latihan Karakter Interaktif"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(15), dp(16), dp(15))
            setTextColor(Color.WHITE)
            background = LiquidGlassTheme.glassPill(this@MainActivity, "#16A34A", "#4ADE80", 18f)
            LiquidGlassTheme.attachSpringTouch(this)
            setOnClickListener {
                InteractiveLessonEngine.startInteractiveSession(
                    this@MainActivity,
                    db,
                    difficultyMode,
                    isDark(),
                    speakWithPersona = { txt, p, r -> speakEnglish(txt, p, r) },
                    onSessionComplete = {
                        Toast.makeText(this@MainActivity, "🎉 Sesi Karakter Selesai! XP Bertambah!", Toast.LENGTH_LONG).show()
                        renderScreen()
                    }
                )
            }
        }
        pageContainer.addView(mascotLessonBtn)
        pageContainer.addView(spaceH(10))
        pageContainer.addView(buildVideoCallCard())
        pageContainer.addView(spaceH(18))

        // Mode Belajar (Horizontal Pills)
        pageContainer.addView(TextView(this).apply {
            text = "Mode belajar"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        pageContainer.addView(TextView(this).apply {
            text = "Ganti kapan saja. Berlaku untuk kuis dan game."
            textSize = 12f
            setTextColor(secondaryText())
        })
        pageContainer.addView(spaceH(10))

        val modes = listOf(
            "Bermain" to "Sederhana",
            "Pemula" to "Mudah",
            "Menengah" to "Menantang",
            "Mahir" to "Sulit",
            "Expert" to "Ekstrem"
        )
        val modeScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        modes.forEachIndexed { idx, (mTitle, mSub) ->
            val selected = idx == difficultyMode
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = if (selected) {
                    LiquidGlassTheme.glassPill(
                        this@MainActivity,
                        if (isDark()) "#3338BDF8" else "#E0F2FE",
                        "#0284C7",
                        18f
                    )
                } else {
                    LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 18f)
                }
                LiquidGlassTheme.attachSpringTouch(this)
                setOnClickListener {
                    difficultyMode = idx
                    Toast.makeText(this@MainActivity, "Mode aktif: $mTitle ($mSub)", Toast.LENGTH_SHORT).show()
                    renderScreen()
                }
            }
            chip.addView(TextView(this).apply {
                text = mTitle
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (selected) Color.parseColor(if (isDark()) "#7DD3FC" else "#0369A1") else primaryText())
            })
            chip.addView(TextView(this).apply {
                text = mSub
                textSize = 11f
                setTextColor(secondaryText())
            })
            modeRow.addView(chip)
            modeRow.addView(spaceW(10))
        }
        modeScroll.addView(modeRow)
        pageContainer.addView(modeScroll)
        pageContainer.addView(spaceH(16))

        // 2 Kartu Utama: Kuis Cepat & Kalimat Sehari-hari
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        val quizCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = LiquidGlassTheme.glassCard(
                this@MainActivity, isDark(), 22f,
                if (isDark()) "#99241B4B" else "#ECFDF5"
            )
            LiquidGlassTheme.attachSpringTouch(this)
            setOnClickListener { openQuickQuizDialog() }
        }
        quizCard.addView(TextView(this).apply {
            text = "💡 Kuis cepat"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        quizCard.addView(spaceH(4))
        quizCard.addView(TextView(this).apply {
            text = "10 soal mode ${modes[difficultyMode].first} + audio"
            textSize = 12f
            setTextColor(secondaryText())
        })

        val dailyCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = LiquidGlassTheme.glassCard(
                this@MainActivity, isDark(), 22f,
                if (isDark()) "#993B1F12" else "#FFF7ED"
            )
            LiquidGlassTheme.attachSpringTouch(this)
            setOnClickListener { openDailyPhrasesDialog() }
        }
        dailyCard.addView(TextView(this).apply {
            text = "💬 Kalimat sehari-hari"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        dailyCard.addView(spaceH(4))
        dailyCard.addView(TextView(this).apply {
            text = "${LearningContentBank.dailyPhrases.size} frasa situasi + mode tes"
            textSize = 12f
            setTextColor(secondaryText())
        })

        actionRow.addView(quizCard)
        actionRow.addView(spaceW(10))
        actionRow.addView(dailyCard)
        pageContainer.addView(actionRow)
        pageContainer.addView(spaceH(20))

        // Kategori Kosakata dari Database SQLite 3.000++ Kata
        pageContainer.addView(TextView(this).apply {
            text = "Kosakata"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        val catStats = db.getCategoryStats()
        pageContainer.addView(TextView(this).apply {
            text = "$totalWords kata dalam ${catStats.size} kategori (ketuk untuk latihan flashcard)"
            textSize = 12f
            setTextColor(secondaryText())
        })
        pageContainer.addView(spaceH(10))

        for (i in catStats.indices step 2) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val (cat1, cnt1, mast1) = catStats[i]
            row.addView(buildCategoryCard(cat1, cnt1, mast1))
            if (i + 1 < catStats.size) {
                val (cat2, cnt2, mast2) = catStats[i + 1]
                row.addView(spaceW(10))
                row.addView(buildCategoryCard(cat2, cnt2, mast2))
            }
            pageContainer.addView(row)
            pageContainer.addView(spaceH(10))
        }

        // Materi Tata Bahasa (Grammar)
        pageContainer.addView(spaceH(8))
        pageContainer.addView(TextView(this).apply {
            text = "Tata bahasa (Grammar)"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        pageContainer.addView(spaceH(10))

        renderGrammarCards(pageContainer)
    }

    private fun buildCategoryCard(category: String, total: Int, mastered: Int): View {
        val accent = LiquidGlassTheme.categoryAccent(category)
        val safeTotal = total.coerceAtLeast(1)
        val done = mastered.coerceIn(0, safeTotal)
        val pct = done * 100 / safeTotal
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            minimumHeight = dp(116)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = LiquidGlassTheme.categoryCard(this@MainActivity, isDark(), accent, 20f)
            LiquidGlassTheme.attachSpringTouch(this)
            setOnClickListener { openCategoryFlashcardsDialog(category) }

            val head = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(TextView(this@MainActivity).apply {
                text = LiquidGlassTheme.categoryEmoji(category)
                textSize = 18f
                gravity = Gravity.CENTER
                background = LiquidGlassTheme.solidCircle(LiquidGlassTheme.withAlpha(accent, 0x33))
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            })
            head.addView(View(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            })
            head.addView(TextView(this@MainActivity).apply {
                text = "$pct%"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(accent)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                background = LiquidGlassTheme.roundedColor(
                    this@MainActivity, LiquidGlassTheme.withAlpha(accent, 0x22), 10f
                )
            })
            addView(head)
            addView(spaceH(10))

            addView(TextView(this@MainActivity).apply {
                text = category
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(primaryText())
            })
            addView(spaceH(2))
            addView(TextView(this@MainActivity).apply {
                text = "$mastered / $total hafal"
                textSize = 12f
                setTextColor(secondaryText())
            })
            addView(spaceH(8))

            val track = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6))
                background = LiquidGlassTheme.progressTrack(this@MainActivity, isDark())
            }
            track.addView(View(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, done.toFloat())
                background = LiquidGlassTheme.roundedColor(this@MainActivity, accent, 3f)
            })
            track.addView(View(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (safeTotal - done).toFloat())
            })
            addView(track)
        }
    }

    private fun openQuickQuizDialog() {
        val pool = db.getVocabForDifficulty(difficultyMode, 16)
            .filter { LessonSanitizer.isUsable(it.english, it.indonesian) }
            .distinctBy { LessonSanitizer.stemKey(LessonSanitizer.cleanHeadword(it.english)) }
            .take(10)
        if (pool.size < 4) return
        val meaningPool = db.searchDictionary("", 120)
            .filter { LessonSanitizer.isUsable(it.english, it.indonesian) }
            .map { it.indonesian }
        var idx = 0
        var score = 0
        var closed = false
        val accentHex = "#0284C7"

        lateinit var showQuestion: () -> Unit
        showQuestion = showQuestion@{
            if (closed) return@showQuestion
            if (idx >= pool.size) {
                val xpEarned = score * 15
                db.addXpAndCheckStreak(xpEarned)
                val verdict = when {
                    score >= pool.size * 0.8 -> "Luar biasa!"
                    score >= pool.size * 0.5 -> "Bagus, terus latihan!"
                    else -> "Jangan menyerah, coba lagi!"
                }
                AlertDialog.Builder(this)
                    .setTitle("Kuis Selesai")
                    .setMessage("$verdict\n\nSkor: $score / ${pool.size}\n+$xpEarned XP ditambahkan ke profil.")
                    .setPositiveButton("Selesai") { _, _ -> renderScreen() }
                    .setCancelable(false)
                    .show()
                return@showQuestion
            }

            val target = pool[idx]
            val head = LessonSanitizer.cleanHeadword(target.english)
            val correct = LessonSanitizer.shortMeaning(target.indonesian)
            val choices = LessonSanitizer.meaningOptions(target.indonesian, meaningPool, 3)

            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(12), dp(20), dp(8))
            }
            box.addView(TextView(this).apply {
                text = "Soal ${idx + 1} dari ${pool.size}  •  Skor: $score"
                textSize = 12f
                setTextColor(secondaryText())
            })
            box.addView(spaceH(6))
            val track = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6))
                background = LiquidGlassTheme.progressTrack(this@MainActivity, isDark())
            }
            track.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (idx + 1).toFloat())
                background = LiquidGlassTheme.roundedColor(this@MainActivity, Color.parseColor(accentHex), 3f)
            })
            track.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (pool.size - idx - 1).toFloat())
            })
            box.addView(track)
            box.addView(spaceH(16))

            val wordCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(16), dp(14), dp(14))
                background = LiquidGlassTheme.heroGlassCard(this@MainActivity, isDark(), 18f)
            }
            wordCard.addView(TextView(this).apply {
                text = head
                textSize = 28f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(primaryText())
            })
            wordCard.addView(TextView(this).apply {
                text = "${target.pos} • ${target.level}"
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(secondaryText())
            })
            wordCard.addView(spaceH(10))
            wordCard.addView(TextView(this).apply {
                text = "🔊  Dengarkan"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = LiquidGlassTheme.glassPill(this@MainActivity, accentHex, "#38BDF8", 16f)
                LiquidGlassTheme.attachSpringTouch(this)
                setOnClickListener { speakEnglish(head) }
            })
            box.addView(wordCard)
            box.addView(spaceH(16))

            val feedback = TextView(this).apply {
                text = " "
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(secondaryText())
            }
            val optViews = mutableListOf<Pair<TextView, String>>()
            var answered = false
            val dlg = AlertDialog.Builder(this)
                .setTitle("Apa arti kata ini?")
                .setView(ScrollView(this).apply { addView(box) })
                .setNegativeButton("Keluar") { _, _ ->
                    closed = true
                    renderScreen()
                }
                .setCancelable(false)
                .create()

            for ((n, opt) in choices.withIndex()) {
                val optBtn = TextView(this).apply {
                    text = "${'A' + n}.   $opt"
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(dp(14), dp(13), dp(14), dp(13))
                    setTextColor(primaryText())
                    background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 14f)
                    LiquidGlassTheme.attachSpringTouch(this)
                    setOnClickListener { chosen ->
                        if (answered) return@setOnClickListener
                        answered = true
                        val ok = opt == correct
                        if (ok) {
                            score++
                            db.setMastered(target.id, true)
                        }
                        for ((v, o) in optViews) {
                            if (o == correct) {
                                v.background = LiquidGlassTheme.glassPill(this@MainActivity, "#3316A34A", "#22C55E", 14f)
                            } else if (v === chosen) {
                                v.background = LiquidGlassTheme.glassPill(this@MainActivity, "#33DC2626", "#EF4444", 14f)
                            }
                        }
                        feedback.text = if (ok) "✓ Benar!  ${head} = $correct" else "✗ Jawaban yang benar: $correct"
                        feedback.setTextColor(Color.parseColor(if (ok) "#16A34A" else "#DC2626"))
                        box.postDelayed({
                            if (!closed) {
                                dlg.dismiss()
                                idx++
                                showQuestion()
                            }
                        }, 900L)
                    }
                }
                optViews.add(optBtn to opt)
                box.addView(optBtn)
                box.addView(spaceH(8))
            }
            box.addView(spaceH(2))
            box.addView(feedback)
            dlg.show()
        }
        showQuestion()
    }

    private fun openDailyPhrasesDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        val toggleBtn = TextView(this).apply {
            text = if (hideDailyMeaning) "👁 Tampilkan arti (keluar mode tes)" else "🙈 Sembunyikan arti (mode tes)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setTextColor(Color.parseColor("#059669"))
            background = LiquidGlassTheme.glassPill(this@MainActivity, "#2210B981", "#4410B981", 14f)
        }
        box.addView(toggleBtn)
        box.addView(spaceH(10))

        val listHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun rebuildPhrases() {
            listHolder.removeAllViews()
            toggleBtn.text = if (hideDailyMeaning) "👁 Tampilkan arti (keluar mode tes)" else "🙈 Sembunyikan arti (mode tes)"
            for (p in LearningContentBank.dailyPhrases) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 14f)
                }
                card.addView(TextView(this).apply {
                    text = "🔊 ${p.english}"
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(primaryText())
                    setOnClickListener { speakEnglish(p.english) }
                })
                if (!hideDailyMeaning) {
                    card.addView(TextView(this).apply {
                        text = p.indonesian
                        textSize = 12f
                        setTextColor(secondaryText())
                    })
                }
                card.addView(TextView(this).apply {
                    text = "${p.situation} • ${p.level}"
                    textSize = 10f
                    setTextColor(Color.parseColor("#0284C7"))
                })
                listHolder.addView(card)
                listHolder.addView(spaceH(8))
            }
        }
        toggleBtn.setOnClickListener {
            hideDailyMeaning = !hideDailyMeaning
            rebuildPhrases()
        }
        rebuildPhrases()

        val sv = ScrollView(this).apply { addView(listHolder) }
        box.addView(sv)

        AlertDialog.Builder(this)
            .setTitle("Kalimat Sehari-hari")
            .setView(box)
            .setPositiveButton("Tutup") { _, _ ->
                db.addXpAndCheckStreak(10)
                renderScreen()
            }
            .show()
    }

    private fun openCategoryFlashcardsDialog(category: String) {
        val items = db.getVocabByCategory(category)
        if (items.isEmpty()) return
        var idx = 0
        var showMeaning = true

        lateinit var showCard: () -> Unit
        showCard = {
            val item = items[idx]
            val msg = buildString {
                append("Kategori: $category (${idx + 1}/${items.size}) • ${item.level} • ${item.pos}\n\n")
                append(if (showMeaning) "Arti: ${item.indonesian}\n\n" else "Arti disembunyikan (ketuk 'Balik Arti')\n\n")
                append("Contoh: \"${item.exampleEn}\"\n")
                append("(${item.exampleId})")
            }
            AlertDialog.Builder(this)
                .setTitle("🔊 ${item.english}")
                .setMessage(msg)
                .setPositiveButton(if (item.mastered) "✓ Sudah Hafal" else "Tandai Hafal (+10 XP)") { _, _ ->
                    db.setMastered(item.id, true)
                    db.addXpAndCheckStreak(10)
                    idx = (idx + 1) % items.size
                    showCard()
                }
                .setNeutralButton(if (showMeaning) "Sembunyikan Arti" else "Tampilkan Arti") { _, _ ->
                    showMeaning = !showMeaning
                    showCard()
                }
                .setNegativeButton("Berikutnya") { _, _ ->
                    speakEnglish(item.english)
                    idx = (idx + 1) % items.size
                    showCard()
                }
                .show()
        }
        speakEnglish(items[0].english)
        showCard()
    }

    // >>> GRAMMAR_UI_V2_BEGIN
    private var grammarLevelFilter: String = "Semua"
    private val GV_MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val GV_WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun gvBox(fill: Int, stroke: Int, radiusDp: Int, strokeDp: Int = 1): android.graphics.drawable.GradientDrawable {
        val g = android.graphics.drawable.GradientDrawable()
        g.shape = android.graphics.drawable.GradientDrawable.RECTANGLE
        g.cornerRadius = dp(radiusDp).toFloat()
        g.setColor(fill)
        if (strokeDp > 0) g.setStroke(dp(strokeDp), stroke)
        return g
    }

    private fun gvText(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = sizeSp
        tv.setTextColor(color)
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        tv.setLineSpacing(0f, 1.15f)
        return tv
    }

    private fun gvLp(w: Int, h: Int, top: Int = 0, bottom: Int = 0, left: Int = 0, right: Int = 0): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(w, h)
        lp.setMargins(dp(left), dp(top), dp(right), dp(bottom))
        return lp
    }

    private fun gvCircleLabel(text: String, bg: Int, fg: Int, sizeDp: Int, textSp: Float): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.gravity = Gravity.CENTER
        tv.textSize = textSp
        tv.maxLines = 1
        tv.includeFontPadding = false
        tv.setTypeface(null, Typeface.BOLD)
        tv.setTextColor(fg)
        tv.background = gvBox(bg, bg, sizeDp / 2, 0)
        return tv
    }

    private fun gvChipFlow(items: List<String>, p: GrammarPalette, maxWidthPx: Int): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        var row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        var used = 0
        val gap = dp(8)
        for (w in items) {
            val chip = gvText(w, 13f, p.accentText, true)
            chip.setPadding(dp(12), dp(6), dp(12), dp(6))
            chip.background = gvBox(p.accentSoft, p.cardStroke, 14)
            chip.measure(
                android.view.View.MeasureSpec.UNSPECIFIED,
                android.view.View.MeasureSpec.UNSPECIFIED
            )
            val cw = chip.measuredWidth + gap
            if (used > 0 && used + cw > maxWidthPx) {
                col.addView(row)
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                used = 0
            }
            row.addView(chip, gvLp(GV_WRAP, GV_WRAP, bottom = 8, right = 8))
            used += cw
        }
        col.addView(row)
        return col
    }

    private fun renderGrammarCards(container: ViewGroup) {
        val p = GrammarPalette.of(isDark())
        val topics = LearningContentBank.grammarTopics
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        container.addView(holder)

        fun build() {
            holder.removeAllViews()
            val levels = listOf("Semua") + topics.map { it.level }.distinct().sorted()
            if (!levels.contains(grammarLevelFilter)) grammarLevelFilter = "Semua"
            val shown = if (grammarLevelFilter == "Semua") topics else topics.filter { it.level == grammarLevelFilter }

            holder.addView(gvText("📚 Materi Grammar", 20f, primaryText(), true))
            holder.addView(gvText("${shown.size} topik • ketuk kartu untuk rumus, contoh & audio", 12.5f, secondaryText()))
            holder.addView(spaceH(10))

            val chipScroll = android.widget.HorizontalScrollView(this)
            chipScroll.isHorizontalScrollBarEnabled = false
            val chipRow = LinearLayout(this)
            chipRow.orientation = LinearLayout.HORIZONTAL
            for (lv in levels) {
                val sel = lv == grammarLevelFilter
                val chip = gvText(if (lv == "Semua") "Semua" else "Level " + lv, 12.5f, if (sel) p.onColor else p.textPrimary, true)
                chip.setPadding(dp(14), dp(7), dp(14), dp(7))
                chip.background = gvBox(if (sel) p.accent else p.card, if (sel) p.accent else p.cardStroke, 18)
                chip.setOnClickListener {
                    grammarLevelFilter = lv
                    build()
                }
                chipRow.addView(chip, gvLp(GV_WRAP, GV_WRAP, right = 8))
            }
            chipScroll.addView(chipRow)
            holder.addView(chipScroll)
            holder.addView(spaceH(12))

            for (topic in shown) {
                val number = topics.indexOf(topic) + 1
                val card = LinearLayout(this)
                card.orientation = LinearLayout.HORIZONTAL
                card.gravity = Gravity.CENTER_VERTICAL
                card.setPadding(dp(14), dp(13), dp(12), dp(13))
                card.background = gvBox(p.card, p.cardStroke, 18)

                card.addView(
                    gvCircleLabel(number.toString(), p.accentSoft, p.accentText, 40, 15f),
                    gvLp(dp(40), dp(40), right = 12)
                )

                val textCol = LinearLayout(this)
                textCol.orientation = LinearLayout.VERTICAL
                textCol.addView(gvText(topic.title, 16.5f, p.textPrimary, true))
                val f = gvText(topic.formula, 12.5f, p.textSecondary)
                f.maxLines = 2
                f.ellipsize = android.text.TextUtils.TruncateAt.END
                textCol.addView(f)
                card.addView(textCol, LinearLayout.LayoutParams(0, GV_WRAP, 1f))

                val side = LinearLayout(this)
                side.orientation = LinearLayout.VERTICAL
                side.gravity = Gravity.CENTER_HORIZONTAL
                val lvChip = gvText(topic.level, 11.5f, p.levelText(topic.level), true)
                lvChip.setPadding(dp(10), dp(3), dp(10), dp(3))
                lvChip.background = gvBox(p.levelFill(topic.level), p.levelFill(topic.level), 10, 0)
                side.addView(lvChip)
                side.addView(gvText("›", 22f, p.accentText, true))
                card.addView(side, gvLp(GV_WRAP, GV_WRAP, left = 8))

                LiquidGlassTheme.attachSpringTouch(card)
                card.setOnClickListener { openGrammarDetailDialog(topic) }
                holder.addView(card, gvLp(GV_MATCH, GV_WRAP, bottom = 10))
            }
        }
        build()
    }

    private fun openGrammarDetailDialog(topic: GrammarTopic) {
        val p = GrammarPalette.of(isDark())
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val patterns: List<GrammarPattern> =
            if (topic.patterns.isNotEmpty()) topic.patterns
            else listOf(GrammarPattern("•", topic.formula, topic.examples, "Contoh Kalimat"))

        val dlg = android.app.Dialog(this)
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)

        val topR = dp(26).toFloat()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val rootBg = android.graphics.drawable.GradientDrawable()
        rootBg.setColor(p.sheetBg)
        rootBg.setCornerRadii(floatArrayOf(topR, topR, topR, topR, 0f, 0f, 0f, 0f))
        root.background = rootBg

        // ---------- Header hijau lembut ----------
        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.setPadding(dp(20), dp(10), dp(14), dp(16))
        val headerBg = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(p.headerStart, p.headerEnd)
        )
        headerBg.setCornerRadii(floatArrayOf(topR, topR, topR, topR, 0f, 0f, 0f, 0f))
        header.background = headerBg

        val handle = android.view.View(this)
        handle.background = gvBox(p.headerText, p.headerText, 3, 0)
        handle.alpha = 0.35f
        val handleLp = LinearLayout.LayoutParams(dp(40), dp(4))
        handleLp.gravity = Gravity.CENTER_HORIZONTAL
        handleLp.bottomMargin = dp(10)
        header.addView(handle, handleLp)

        val topRow = LinearLayout(this)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL
        val titleBlock = LinearLayout(this)
        titleBlock.orientation = LinearLayout.VERTICAL
        val kicker = gvText("MATERI GRAMMAR", 11f, p.headerSub, true)
        kicker.letterSpacing = 0.1f
        titleBlock.addView(kicker)
        titleBlock.addView(gvText(topic.title, 24f, p.headerText, true))
        topRow.addView(titleBlock, LinearLayout.LayoutParams(0, GV_WRAP, 1f))

        val closeBtn = TextView(this)
        closeBtn.text = "✕"
        closeBtn.textSize = 16f
        closeBtn.gravity = Gravity.CENTER
        closeBtn.setTypeface(null, Typeface.BOLD)
        closeBtn.setTextColor(p.headerText)
        closeBtn.background = gvBox(p.card, p.cardStroke, 19)
        closeBtn.setOnClickListener { dlg.dismiss() }
        topRow.addView(closeBtn, gvLp(dp(38), dp(38), left = 10))
        header.addView(topRow)

        val metaRow = LinearLayout(this)
        metaRow.orientation = LinearLayout.HORIZONTAL
        metaRow.gravity = Gravity.CENTER_VERTICAL
        val lvChip = gvText("Level " + topic.level, 12f, p.levelText(topic.level), true)
        lvChip.setPadding(dp(12), dp(4), dp(12), dp(4))
        lvChip.background = gvBox(p.levelFill(topic.level), p.levelText(topic.level), 12, 1)
        metaRow.addView(lvChip)
        val exCount = patterns.flatMap { it.examples }.size
        metaRow.addView(gvText("📖 " + exCount + " contoh  •  🔊 audio tiap contoh", 12f, p.headerSub, true), gvLp(GV_WRAP, GV_WRAP, left = 10))
        header.addView(metaRow, gvLp(GV_MATCH, GV_WRAP, top = 10))

        // ---------- Body ----------
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(dp(16), dp(16), dp(16), dp(24))
        val scroll = android.widget.ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(body)

        fun addSimpleCard(titleText: String, fill: Int, stroke: Int, titleColor: Int): LinearLayout {
            val c = LinearLayout(this)
            c.orientation = LinearLayout.VERTICAL
            c.setPadding(dp(16), dp(14), dp(16), dp(14))
            c.background = gvBox(fill, stroke, 20)
            c.addView(gvText(titleText, 15f, titleColor, true))
            c.addView(spaceH(8))
            body.addView(c)
            body.addView(spaceH(12))
            return c
        }

        // Konsep singkat
        val concept = addSimpleCard("💡 Konsep singkat", p.card, p.cardStroke, p.accentText)
        concept.addView(gvText(topic.explanation, 15.5f, p.textPrimary))

        // Rumus inti
        val hero = LinearLayout(this)
        hero.orientation = LinearLayout.VERTICAL
        hero.setPadding(dp(16), dp(14), dp(16), dp(14))
        hero.background = gvBox(p.accentSoft, p.accent, 20, 2)
        hero.addView(gvText("🧩 Rumus inti", 13f, p.accentText, true))
        hero.addView(spaceH(6))
        hero.addView(gvText(topic.formula, 17f, p.textPrimary, true))
        body.addView(hero)
        body.addView(spaceH(18))

        body.addView(gvText("✍️ Pola kalimat & contoh", 17f, p.textPrimary, true))
        body.addView(spaceH(10))

        fun addPatternCard(pt: GrammarPattern) {
            val fill: Int
            val stroke: Int
            val labelColor: Int
            when (pt.sign) {
                "+" -> {
                    fill = p.posFill
                    stroke = p.posStroke
                    labelColor = p.posLabel
                }
                "-" -> {
                    fill = p.negFill
                    stroke = p.negStroke
                    labelColor = p.negLabel
                }
                "?" -> {
                    fill = p.askFill
                    stroke = p.askStroke
                    labelColor = p.askLabel
                }
                else -> {
                    fill = p.accentSoft
                    stroke = p.cardStroke
                    labelColor = p.accentText
                }
            }
            val title = if (pt.label.isNotEmpty()) pt.label else when (pt.sign) {
                "+" -> "Kalimat Positif (+)"
                "-" -> "Kalimat Negatif (-)"
                "?" -> "Kalimat Tanya (?)"
                else -> "Contoh Kalimat"
            }
            val badge = if (pt.sign == "-") "−" else pt.sign

            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(14), dp(14), dp(14), dp(14))
            card.background = gvBox(fill, stroke, 20)

            val head = LinearLayout(this)
            head.orientation = LinearLayout.HORIZONTAL
            head.gravity = Gravity.CENTER_VERTICAL
            head.addView(
                gvCircleLabel(badge, labelColor, p.onColor, 32, if (badge.length > 1) 11f else 17f),
                gvLp(dp(32), dp(32), right = 10)
            )
            head.addView(gvText(title, 15.5f, labelColor, true), LinearLayout.LayoutParams(0, GV_WRAP, 1f))
            card.addView(head)
            card.addView(spaceH(10))

            val formulaBox = LinearLayout(this)
            formulaBox.orientation = LinearLayout.VERTICAL
            formulaBox.setPadding(dp(12), dp(10), dp(12), dp(10))
            formulaBox.background = gvBox(p.card, stroke, 14)
            formulaBox.addView(gvText("RUMUS", 10.5f, labelColor, true))
            formulaBox.addView(gvText(pt.formula, 15.5f, p.textPrimary, true))
            card.addView(formulaBox)

            for ((en, idn) in pt.examples) {
                card.addView(spaceH(8))
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(dp(12), dp(10), dp(8), dp(10))
                row.background = gvBox(p.card, stroke, 14)

                val col = LinearLayout(this)
                col.orientation = LinearLayout.VERTICAL
                col.addView(gvText(en, 15.5f, p.textPrimary, true))
                col.addView(gvText(idn, 13.5f, p.textSecondary))
                row.addView(col, LinearLayout.LayoutParams(0, GV_WRAP, 1f))

                val audio = TextView(this)
                audio.text = "🔊"
                audio.textSize = 17f
                audio.gravity = Gravity.CENTER
                audio.background = gvBox(fill, labelColor, 20, 2)
                audio.setOnClickListener { speakEnglish(en) }
                row.addView(audio, gvLp(dp(40), dp(40), left = 8))
                card.addView(row)
            }
            body.addView(card)
            body.addView(spaceH(12))
        }
        for (pt in patterns) addPatternCard(pt)

        // Aturan penting
        if (topic.rules.isNotEmpty()) {
            val c = addSimpleCard("📌 Aturan penting", p.card, p.cardStroke, p.accentText)
            topic.rules.forEachIndexed { i, r ->
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.addView(
                    gvCircleLabel((i + 1).toString(), p.accent, p.onColor, 24, 12f),
                    gvLp(dp(24), dp(24), top = 1, right = 10)
                )
                row.addView(gvText(r, 14.5f, p.textPrimary), LinearLayout.LayoutParams(0, GV_WRAP, 1f))
                c.addView(row, gvLp(GV_MATCH, GV_WRAP, bottom = 10))
            }
        }

        // Kata penanda
        if (topic.markers.isNotEmpty()) {
            val c = addSimpleCard("🔑 Kata penanda", p.card, p.cardStroke, p.accentText)
            c.addView(gvChipFlow(topic.markers, p, screenW - dp(72)))
        }

        // Tips cepat
        if (topic.tips.isNotEmpty()) {
            val c = addSimpleCard("✨ Tips cepat", p.tipFill, p.tipStroke, p.tipLabel)
            for (t in topic.tips) {
                c.addView(gvText("•  " + t, 14.5f, p.textPrimary), gvLp(GV_MATCH, GV_WRAP, bottom = 8))
            }
        }

        // ---------- Footer ----------
        val allEn = patterns.flatMap { it.examples }.joinToString(". ") { it.first }.take(480)
        val footer = LinearLayout(this)
        footer.orientation = LinearLayout.HORIZONTAL
        footer.gravity = Gravity.CENTER_VERTICAL
        footer.setPadding(dp(16), dp(10), dp(16), dp(14))
        footer.setBackgroundColor(p.card)

        val listenAll = TextView(this)
        listenAll.text = "🔊 Dengar semua contoh"
        listenAll.textSize = 13.5f
        listenAll.gravity = Gravity.CENTER
        listenAll.setTypeface(null, Typeface.BOLD)
        listenAll.setPadding(dp(12), dp(12), dp(12), dp(12))
        listenAll.setTextColor(p.accentText)
        listenAll.background = gvBox(p.accentSoft, p.cardStroke, 16)
        listenAll.setOnClickListener { speakEnglish(allEn) }
        footer.addView(listenAll, LinearLayout.LayoutParams(0, GV_WRAP, 1f))

        val doneBtn = TextView(this)
        doneBtn.text = "Selesai"
        doneBtn.textSize = 14f
        doneBtn.gravity = Gravity.CENTER
        doneBtn.setTypeface(null, Typeface.BOLD)
        doneBtn.setPadding(dp(12), dp(12), dp(12), dp(12))
        doneBtn.setTextColor(p.onColor)
        doneBtn.background = gvBox(p.accent, p.accent, 16, 0)
        doneBtn.setOnClickListener { dlg.dismiss() }
        val doneLp = LinearLayout.LayoutParams(0, GV_WRAP, 1f)
        doneLp.leftMargin = dp(10)
        footer.addView(doneBtn, doneLp)

        val divider = android.view.View(this)
        divider.setBackgroundColor(p.cardStroke)

        root.addView(header)
        root.addView(scroll, LinearLayout.LayoutParams(GV_MATCH, 0, 1f))
        root.addView(divider, LinearLayout.LayoutParams(GV_MATCH, dp(1)))
        root.addView(footer)

        dlg.setContentView(root)
        dlg.setCanceledOnTouchOutside(true)
        val w = dlg.window
        if (w != null) {
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            w.setLayout(GV_MATCH, (screenH * 0.92f).toInt())
            w.setGravity(Gravity.BOTTOM)
            w.setDimAmount(0.55f)
        }
        dlg.show()
    }
    // <<< GRAMMAR_UI_V2_END

    // ==================== TAB 1: SLANG & BAHASA ASLI ====================
    private var selectedSlangTab = "Slang US"
    private var censorExplicit = true

    private fun renderSlangTab() {
        pageContainer.addView(TextView(this).apply {
            text = "Slang & Bahasa Asli"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        pageContainer.addView(TextView(this).apply {
            text = "Cara orang Inggris dan Amerika benar-benar bicara"
            textSize = 12f
            setTextColor(secondaryText())
        })
        pageContainer.addView(spaceH(12))

        val searchEt = EditText(this).apply {
            hint = "🔍 Cari istilah, singkatan, idiom, atau arti..."
            setPadding(dp(14), dp(11), dp(14), dp(11))
            setTextColor(primaryText())
            setHintTextColor(secondaryText())
            background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 16f)
        }
        pageContainer.addView(searchEt)
        pageContainer.addView(spaceH(10))

        val categories = listOf("Slang US", "Slang UK", "Bahasa Jalanan", "Idiom", "Singkatan", "Umpatan 18+")
        val catScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (cat in categories) {
            val active = (cat == selectedSlangTab)
            val chip = TextView(this).apply {
                text = cat
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setTextColor(if (active) Color.WHITE else primaryText())
                background = if (active) {
                    LiquidGlassTheme.glassPill(this@MainActivity, "#EA580C", "#FB923C", 20f)
                } else {
                    LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 20f)
                }
                setOnClickListener {
                    selectedSlangTab = cat
                    renderScreen()
                }
            }
            catRow.addView(chip)
            catRow.addView(spaceW(8))
        }
        catScroll.addView(catRow)
        pageContainer.addView(catScroll)
        pageContainer.addView(spaceH(12))

        if (selectedSlangTab == "Umpatan 18+") {
            val warnCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 18f, if (isDark()) "#993F1D2E" else "#FFF1F2")
            }
            warnCard.addView(TextView(this).apply {
                text = "🔞 Mode 18+ (${if (censorExplicit) "Sensor Aktif" else "Tanpa Sensor"})"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E11D48"))
            })
            warnCard.addView(spaceH(4))
            warnCard.addView(TextView(this).apply {
                text = "Bagian ini menjelaskan kata kasar sebagai pengetahuan bahasa agar kamu paham film, lagu, dan percakapan asli."
                textSize = 12f
                setTextColor(secondaryText())
            })
            warnCard.addView(spaceH(8))
            warnCard.addView(TextView(this).apply {
                text = if (censorExplicit) "👁️ Tampilkan Kata Asli" else "🙈 Sensor Lagi"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(primaryText())
                background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 12f)
                setOnClickListener {
                    censorExplicit = !censorExplicit
                    renderScreen()
                }
            })
            pageContainer.addView(warnCard)
            pageContainer.addView(spaceH(12))
        }

        val listHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageContainer.addView(listHolder)

        fun maskWord(raw: String): String {
            if (!censorExplicit || selectedSlangTab != "Umpatan 18+" || raw.length < 3) return raw
            return raw.first() + "*".repeat(raw.length - 1)
        }

        fun populateSlangCards(filter: String) {
            listHolder.removeAllViews()
            val q = filter.trim().lowercase()
            val dbMatches = db.getByCategory(selectedSlangTab, 100).filter {
                q.isEmpty() || it.english.lowercase().contains(q) || it.indonesian.lowercase().contains(q)
            }
            for (item in dbMatches) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 20f)
                }
                val topRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(TextView(this).apply {
                    text = maskWord(item.english)
                    textSize = 20f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(primaryText())
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                topRow.addView(TextView(this).apply {
                    text = "🔊"
                    textSize = 18f
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = LiquidGlassTheme.glassPill(this@MainActivity, "#22EA580C", "#44EA580C", 14f)
                    setOnClickListener { speakEnglish(item.english) }
                })
                card.addView(topRow)
                card.addView(spaceH(4))
                card.addView(TextView(this).apply {
                    text = "${item.category} • ${item.level}"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#EA580C"))
                })
                card.addView(spaceH(6))
                card.addView(TextView(this).apply {
                    text = item.indonesian
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(primaryText())
                })
                card.addView(spaceH(8))
                card.addView(TextView(this).apply {
                    text = "✨ Tanya Tutor AI"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(dp(12), dp(7), dp(12), dp(7))
                    setTextColor(primaryText())
                    background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 12f)
                    setOnClickListener {
                        db.setStat("pending_tutor_prompt", "Jelaskan arti, konteks, dan contoh kalimat dari slang/ungkapan '${item.english}' (${item.indonesian}).")
                        activeTab = 4
                        renderScreen()
                    }
                })
                listHolder.addView(card)
                listHolder.addView(spaceH(10))
            }
        }

        searchEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                populateSlangCards(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        populateSlangCards("")
    }

    // ==================== TAB 2: GAME SERU ====================
    private fun renderGameTab() {
        val modes = listOf("Bermain", "Pemula", "Menengah", "Mahir", "Expert")
        pageContainer.addView(TextView(this).apply {
            text = "Game seru"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        pageContainer.addView(TextView(this).apply {
            text = "Belajar sambil bermain, 100% tanpa internet • Mode: ${modes[difficultyMode]}"
            textSize = 12f
            setTextColor(secondaryText())
        })
        pageContainer.addView(spaceH(16))

        val flappyBest = db.getStat("flappy_best", "0")
        val tttWins = db.getStat("ttt_wins", "0")
        val chainBest = db.getStat("chain_best", "0")

        fun buildGameCard(icon: String, title: String, badge: String, desc: String, tintHex: String, onPlay: () -> Unit): View {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 22f, tintHex)
                LiquidGlassTheme.attachSpringTouch(this)
                setOnClickListener { onPlay() }

                val top = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                top.addView(TextView(this@MainActivity).apply {
                    text = "$icon  $title"
                    textSize = 18f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(primaryText())
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                top.addView(TextView(this@MainActivity).apply {
                    text = "▶ Main"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    setTextColor(Color.parseColor("#FFFFFF"))
                    background = LiquidGlassTheme.glassPill(this@MainActivity, "#0284C7", "#38BDF8", 14f)
                })
                addView(top)
                addView(spaceH(4))
                addView(TextView(this@MainActivity).apply {
                    text = badge
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#059669"))
                })
                addView(spaceH(6))
                addView(TextView(this@MainActivity).apply {
                    text = desc
                    textSize = 13f
                    setTextColor(secondaryText())
                })
            }
        }

        pageContainer.addView(buildGameCard(
            "🐤", "Flappy Word", "Rekor: $flappyBest",
            "Terbangkan burung melewati jalur terjemahan kata Inggris yang benar. Salah jalur atau menabrak, nyawa berkurang.",
            if (isDark()) "#99241B4B" else "#F3E8FF"
        ) {
            MiniGamesEngine.launchFlappyWord(this, db, difficultyMode, isDark(), { speakEnglish(it) }) { renderScreen() }
        })
        pageContainer.addView(spaceH(12))

        pageContainer.addView(buildGameCard(
            "❌⭕", "Vocab Tic-Tac-Toe", "$tttWins kali menang",
            "Jawab soal kosakata dulu, baru boleh menaruh tanda X. Salah jawab, giliranmu hangus dan lawan langsung jalan.",
            if (isDark()) "#993B1F12" else "#FFF7ED"
        ) {
            MiniGamesEngine.launchVocabTicTacToe(this, db, difficultyMode, isDark()) { renderScreen() }
        })
        pageContainer.addView(spaceH(12))

        pageContainer.addView(buildGameCard(
            "🔗", "Sambung Kata", "Skor terbaik: $chainBest",
            "Sambung kata Inggris dari huruf terakhir kata lawan. Setiap kata dicek langsung ke database ${db.getTotalVocabCount()} kata.",
            if (isDark()) "#9911302A" else "#ECFDF5"
        ) {
            MiniGamesEngine.launchWordChainGame(this, db, isDark(), { speakEnglish(it) }) { renderScreen() }
        })
        evAddMiniGameCards(this, pageContainer, isDark(), { w -> speakEnglish(w) }, { xp -> db.addXpAndCheckStreak(xp) })
    }

    // ==================== TAB 3: TRANSLATE & KAMUS 100.000++ KATA ====================
    // EV_TRANSLATE_PATCH: state + TTS arah-target + salin
    private var evTranslateMode: String = "AUTO"
    private var evLastResult: String = ""
    private var evLastLang: String = "id-ID"
    private var evTts: android.speech.tts.TextToSpeech? = null
    private var evTtsReady = false
    private var evTtsPending: (() -> Unit)? = null

    private fun evToast(msg: String) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun evCleanResult(s: String): String {
        val t = s.replace(Regex("\\s*\\([^()]*•[^()]*\\)\\s*$"), "").trim()
        return if (t.startsWith("Hasil terdekat") || t.startsWith("Kata belum ditemukan")) "" else t
    }

    private fun evSpeak(text: String, langTag: String) {
        if (text.isBlank()) {
            evToast("Belum ada hasil untuk dibacakan")
            return
        }
        val job: () -> Unit = {
            val t = evTts
            if (t != null) {
                val r = t.setLanguage(java.util.Locale.forLanguageTag(langTag))
                if (r == android.speech.tts.TextToSpeech.LANG_MISSING_DATA ||
                    r == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED) {
                    evToast("Suara $langTag belum tersedia di perangkat")
                } else {
                    t.stop()
                    t.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "ev_translate")
                }
            }
        }
        if (evTtsReady) {
            job()
            return
        }
        evTtsPending = job
        if (evTts == null) {
            evTts = android.speech.tts.TextToSpeech(applicationContext) { status ->
                evTtsReady = (status == android.speech.tts.TextToSpeech.SUCCESS)
                val p = evTtsPending
                evTtsPending = null
                if (evTtsReady) runOnUiThread { p?.invoke() } else evToast("Text-to-Speech tidak tersedia")
            }
        }
    }

    private fun evCopy(text: String) {
        if (text.isBlank()) {
            evToast("Belum ada hasil untuk disalin")
            return
        }
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("terjemahan", text))
        evToast("📋 Hasil disalin")
    }

    private fun renderTranslateTab() {
        pageContainer.addView(TextView(this).apply {
            text = "Kamus & Translate"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        pageContainer.addView(TextView(this).apply {
            text = "Pencarian instan dua arah Inggris ↔ Indonesia (${db.getTotalVocabCount()} kata offline)"
            textSize = 12f
            setTextColor(secondaryText())
        })
        pageContainer.addView(spaceH(12))

        val inputEt = EditText(this).apply {
            hint = "Ketik, scan foto, atau ucapkan kata/kalimat..."
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextColor(primaryText())
            setHintTextColor(secondaryText())
            background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 18f)
        }
        pageContainer.addView(inputEt)
        pageContainer.addView(spaceH(8))

        val mediaBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun makeActionChip(label: String, tintHex: String, textHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(dp(6), dp(9), dp(6), dp(9))
                setTextColor(Color.parseColor(textHex))
                background = LiquidGlassTheme.glassPill(this@MainActivity, tintHex, "#4438BDF8", 12f)
                setOnClickListener { onClick() }
            }
        }

        val handleBitmapForTranslate: (Bitmap) -> Unit = { bmp ->
            Toast.makeText(this, "🔍 Memindai teks dari gambar...", Toast.LENGTH_SHORT).show()
            VisionVoiceEngine.runOfflineOcr(
                bmp,
                onResult = { extracted ->
                    inputEt.setText(extracted)
                    Toast.makeText(this, "✅ Teks berhasil dipindai!", Toast.LENGTH_SHORT).show()
                },
                onError = { err ->
                    Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                }
            )
        }

        // EV_TRANSLATE_PATCH: status mic terpisah (tidak ikut diterjemahkan) + refresh saat arah diganti
        val evMicStatusTv = TextView(this).apply {
            textSize = 12f
            setTextColor(secondaryText())
            setPadding(dp(4), 0, 0, dp(6))
            visibility = View.GONE
        }
        var evRefresh: () -> Unit = {}
        mediaBar.addView(makeActionChip("📷 Kamera", "#220284C7", "#38BDF8") { launchCameraScan(handleBitmapForTranslate) })
        mediaBar.addView(spaceW(6))
        mediaBar.addView(makeActionChip("🖼️ Galeri", "#2210B981", "#34D399") { launchGalleryScan(handleBitmapForTranslate) })
        mediaBar.addView(spaceW(6))
        mediaBar.addView(makeActionChip("🎙️ Voice EN", "#228B5CF6", "#A78BFA") {
            startVoiceSession("en-US") { transcript, isFinal ->
                if (transcript.startsWith("🎙") || transcript.startsWith("⚠️")) {
                    evMicStatusTv.text = transcript
                    evMicStatusTv.visibility = View.VISIBLE
                } else {
                    evMicStatusTv.visibility = View.GONE
                    inputEt.setText(transcript)
                }
                if (isFinal && !transcript.startsWith("⚠️") && !transcript.startsWith("🎙")) {
                    transcriptHistory.add(0, "🇺🇸 [EN] $transcript")
                }
            }
        })
        mediaBar.addView(spaceW(6))
        mediaBar.addView(makeActionChip("🎙️ Voice ID", "#22F59E0B", "#FBBF24") {
            startVoiceSession("id-ID") { transcript, isFinal ->
                if (transcript.startsWith("🎙") || transcript.startsWith("⚠️")) {
                    evMicStatusTv.text = transcript
                    evMicStatusTv.visibility = View.VISIBLE
                } else {
                    evMicStatusTv.visibility = View.GONE
                    inputEt.setText(transcript)
                }
                if (isFinal && !transcript.startsWith("⚠️") && !transcript.startsWith("🎙")) {
                    transcriptHistory.add(0, "🇮🇩 [ID] $transcript")
                }
            }
        })
        pageContainer.addView(mediaBar)
        pageContainer.addView(spaceH(10))
        // EV_TRANSLATE_PATCH: label status mic + tombol arah terjemahan
        pageContainer.addView(evMicStatusTv)
        val evModeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val evModeBtns = ArrayList<Pair<String, TextView>>()
        fun evStyleModes() {
            evModeBtns.forEach { (k, v) ->
                val on = k == evTranslateMode
                v.setTextColor(if (on) primaryText() else secondaryText())
                v.background = LiquidGlassTheme.glassPill(
                    this@MainActivity,
                    if (on) "#554F46E5" else "#1A94A3B8",
                    if (on) "#AA4F46E5" else "#3394A3B8",
                    12f
                )
            }
        }
        listOf("AUTO" to "🌐 AUTO", "ID_TO_EN" to "ID → EN", "EN_TO_ID" to "EN → ID").forEachIndexed { idx, (key, label) ->
            val b = TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(12), dp(7), dp(12), dp(7))
            }
            b.setOnClickListener {
                evTranslateMode = key
                evStyleModes()
                evRefresh()
            }
            evModeBtns.add(key to b)
            if (idx > 0) evModeRow.addView(spaceW(6))
            evModeRow.addView(b)
        }
        evStyleModes()
        pageContainer.addView(evModeRow)
        pageContainer.addView(spaceH(10))

        val resultCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = LiquidGlassTheme.heroGlassCard(this@MainActivity, isDark(), 20f)
        }
        val resultTv = TextView(this).apply {
            text = "Ketik kata di atas untuk melihat terjemahan & contoh kalimat..."
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        }
        val speakResBtn = TextView(this).apply {
            text = "🔊 Dengarkan Hasil"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor("#0284C7"))
            background = LiquidGlassTheme.glassPill(this@MainActivity, "#220284C7", "#440284C7", 12f)
            visibility = View.GONE
        }
        resultCard.addView(resultTv)
        resultCard.addView(spaceH(8))
        val evCopyBtn = TextView(this).apply {
            text = "📋 Salin"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor("#0284C7"))
            background = LiquidGlassTheme.glassPill(this@MainActivity, "#220284C7", "#440284C7", 12f)
            visibility = View.GONE
            setOnClickListener { evCopy(evLastResult) }
        }
        val evActionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        evActionRow.addView(speakResBtn)
        evActionRow.addView(spaceW(8))
        evActionRow.addView(evCopyBtn)
        resultCard.addView(evActionRow)
        pageContainer.addView(resultCard)
        pageContainer.addView(spaceH(14))

        val matchesHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageContainer.addView(matchesHolder)

        fun updateSearch(q: String) {
            matchesHolder.removeAllViews()
            if (q.trim().isEmpty()) {
                resultTv.text = "Ketik kata di atas untuk melihat terjemahan & contoh kalimat..."
                speakResBtn.visibility = View.GONE; evCopyBtn.visibility = View.GONE
                val wotd = db.getWordOfTheDay()
                matchesHolder.addView(TextView(this@MainActivity).apply {
                    text = "Kata Hari Ini: ${wotd.english} = ${wotd.indonesian}"
                    textSize = 13f
                    setTextColor(secondaryText())
                })
                return
            }

            val (translated, list) = SmartTutorEngine.translateSentenceOffline(q, db, evTranslateMode)
            resultTv.text = translated
            evLastResult = evCleanResult(translated)
            evLastLang = if (SmartTutorEngine.lastDirection == "ID_TO_EN") "en-US" else "id-ID"
            speakResBtn.visibility = View.VISIBLE; evCopyBtn.visibility = View.VISIBLE
            speakResBtn.setOnClickListener { evSpeak(evLastResult, evLastLang) }

            for (v in list.take(25)) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 16f)
                }
                val head = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                head.addView(TextView(this).apply {
                    text = "${v.english}  →  ${v.indonesian}"
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(primaryText())
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                head.addView(TextView(this).apply {
                    text = "🔊"
                    textSize = 16f
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    setOnClickListener { speakEnglish(v.english) }
                })
                row.addView(head)
                row.addView(TextView(this).apply {
                    text = "${v.category} • ${v.pos} • ${v.level}  |  \"${v.exampleEn}\""
                    textSize = 11f
                    setTextColor(secondaryText())
                })
                matchesHolder.addView(row)
                matchesHolder.addView(spaceH(8))
            }
        }
        evRefresh = { updateSearch(inputEt.text.toString()) }

        inputEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateSearch(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        updateSearch("")
    }

    // ==================== TAB 4: SMART TUTOR (OFFLINE ENGINE + GEMINI CLOUD API) ====================
    private fun renderTutorTab() {
        val savedKey = db.getStat("gemini_api_key", "")
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "Smart Tutor"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryText())
        })
        titleCol.addView(TextView(this).apply {
            text = if (savedKey.isNotBlank()) "Mode: Gemini Cloud API + Offline Backup" else "Mode: Logika Offline (0 AI Lokal • Hemat Baterai)"
            textSize = 11f
            setTextColor(Color.parseColor("#059669"))
        })

        val apiBtn = TextView(this).apply {
            text = if (savedKey.isNotBlank()) "🔑 Gemini Aktif" else "🔑 Set Gemini API"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            setTextColor(primaryText())
            background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 14f)
            setOnClickListener { openGeminiApiKeyDialog() }
        }
        topRow.addView(titleCol)
        topRow.addView(apiBtn)
        pageContainer.addView(topRow)
        pageContainer.addView(spaceH(12))

        val pendingPrompt = db.getStat("pending_tutor_prompt", "")
        if (pendingPrompt.isNotEmpty()) {
            db.setStat("pending_tutor_prompt", "")
        }

        val promptEt = EditText(this).apply {
            hint = "Tanya AI, rekam suara, atau scan foto soal/buku..."
            setText(pendingPrompt)
            minLines = 2
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextColor(primaryText())
            setHintTextColor(secondaryText())
            background = LiquidGlassTheme.glassCard(this@MainActivity, isDark(), 18f)
        }
        pageContainer.addView(promptEt)
        pageContainer.addView(spaceH(8))

        val tutorToolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun makeTutorToolChip(label: String, tintHex: String, textHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(dp(6), dp(9), dp(6), dp(9))
                setTextColor(Color.parseColor(textHex))
                background = LiquidGlassTheme.glassPill(this@MainActivity, tintHex, "#4438BDF8", 12f)
                setOnClickListener { onClick() }
            }
        }

        val handleTutorImage: (Bitmap) -> Unit = { bmp ->
            Toast.makeText(this, "🔍 Memindai gambar & menganalisis...", Toast.LENGTH_SHORT).show()
            VisionVoiceEngine.runOfflineOcr(
                bmp,
                onResult = { extracted ->
                    promptEt.setText(extracted)
                    val apiKey = db.getStat("gemini_api_key", "")
                    if (apiKey.isNotBlank()) {
                        Thread {
                            val visionRes = VisionVoiceEngine.analyzeImageWithGemini(
                                bmp,
                                extracted,
                                "Transkripsikan, terjemahkan ke bahasa Indonesia, dan jelaskan isi gambar ini.",
                                apiKey
                            )
                            runOnUiThread {
                                if (visionRes != null) {
                                    transcriptHistory.add(0, "📷 [Scan Vision] $extracted")
                                    db.setStat("last_vision_reply", "${visionRes.first}|||${visionRes.second}")
                                    renderScreen()
                                }
                            }
                        }.start()
                    }
                },
                onError = { err -> Toast.makeText(this, err, Toast.LENGTH_LONG).show() }
            )
        }

        tutorToolsRow.addView(makeTutorToolChip("📷 Scan Kamera", "#220284C7", "#38BDF8") { launchCameraScan(handleTutorImage) })
        tutorToolsRow.addView(spaceW(6))
        tutorToolsRow.addView(makeTutorToolChip("🖼️ Scan Galeri", "#2210B981", "#34D399") { launchGalleryScan(handleTutorImage) })
        tutorToolsRow.addView(spaceW(6))
        tutorToolsRow.addView(makeTutorToolChip("🎙️ Voice Live", "#228B5CF6", "#A78BFA") {
            startVoiceSession("en-US") { transcript, isFinal ->
                promptEt.setText(transcript)
                if (isFinal && !transcript.startsWith("⚠️")) {
                    transcriptHistory.add(0, "🎙️ [Voice] $transcript")
                }
            }
        })
        tutorToolsRow.addView(spaceW(6))
        tutorToolsRow.addView(makeTutorToolChip("📜 Transkrip (${transcriptHistory.size})", "#22F59E0B", "#FBBF24") {
            val items = if (transcriptHistory.isEmpty()) arrayOf("Belum ada riwayat transkrip suara/scan sesi ini.") else transcriptHistory.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("📜 Riwayat Transkrip Voice & Scan")
                .setItems(items) { _, which ->
                    if (transcriptHistory.isNotEmpty()) {
                        val clean = transcriptHistory[which].substringAfter("] ").trim()
                        promptEt.setText(clean)
                        speakEnglish(clean)
                    }
                }
                .setPositiveButton("Tutup", null)
                .show()
        })
        pageContainer.addView(tutorToolsRow)
        pageContainer.addView(spaceH(10))

        val askBtn = TextView(this).apply {
            text = "✨ Analisis & Jawab Sekarang"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextColor(Color.parseColor("#FFFFFF"))
            background = LiquidGlassTheme.glassPill(this@MainActivity, "#059669", "#34D399", 16f)
        }
        pageContainer.addView(askBtn)
        pageContainer.addView(spaceH(14))

        val answerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = LiquidGlassTheme.heroGlassCard(this@MainActivity, isDark(), 22f)
        }
        val engineBadgeTv = TextView(this).apply {
            text = "Siap membantu belajarmu"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0284C7"))
        }
        val answerBodyTv = TextView(this).apply {
            text = "Contoh pertanyaan:\n• \"Apa beda Simple Past dan Present Perfect?\"\n• \"Cek kalimat: She don't go to campus yesterday.\"\n• \"Jelaskan arti kata resilient dan contohnya.\""
            textSize = 14f
            setTextColor(primaryText())
        }
        val speakTutorBtn = TextView(this).apply {
            text = "🔊 Dengarkan Penjelasan"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor("#38BDF8"))
            background = LiquidGlassTheme.glassPill(this@MainActivity, "#220284C7", "#440284C7", 12f)
            setOnClickListener { speakEnglish(answerBodyTv.text.toString().take(320)) }
        }

        val lastVision = db.getStat("last_vision_reply", "")
        if (lastVision.contains("|||")) {
            db.setStat("last_vision_reply", "")
            val parts = lastVision.split("|||", limit = 2)
            engineBadgeTv.text = "⚡ Dijawab oleh: ${parts[0]}"
            answerBodyTv.text = parts[1]
        }

        answerCard.addView(engineBadgeTv)
        answerCard.addView(spaceH(6))
        answerCard.addView(answerBodyTv)
        answerCard.addView(spaceH(10))
        answerCard.addView(speakTutorBtn)
        pageContainer.addView(answerCard)
        pageContainer.addView(spaceH(10))
        pageContainer.addView(buildVideoCallCard())

        fun executeQuery(qText: String) {
            if (qText.trim().isEmpty()) return
            engineBadgeTv.text = "⏳ Menganalisis..."
            answerBodyTv.text = "Memproses pertanyaan..."
            Thread {
                val (sourceName, reply) = SmartTutorEngine.askHybridTutor(qText, db, db.getStat("gemini_api_key", ""))
                runOnUiThread {
                    engineBadgeTv.text = "⚡ Dijawab oleh: $sourceName"
                    answerBodyTv.text = reply
                    db.addXpAndCheckStreak(10)
                }
            }.start()
        }

        askBtn.setOnClickListener { executeQuery(promptEt.text.toString()) }
        if (pendingPrompt.isNotEmpty()) {
            executeQuery(pendingPrompt)
        }
    }

    private fun openGeminiApiKeyDialog() {
        val et = EditText(this).apply {
            hint = "Tempel Google Gemini API Key (AQ. atau AIza...)"
            setText(db.getStat("gemini_api_key", ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Koneksi Opsional Google Gemini API")
            .setMessage("Kosongkan jika ingin memakai 100% Mesin Logika Offline (tanpa kuota & tanpa AI lokal berat). Jika diisi, Tutor tersambung ringan ke cloud Google Gemini.")
            .setView(et)
            .setPositiveButton("Simpan") { _, _ ->
                db.setStat("gemini_api_key", et.text.toString().trim())
                Toast.makeText(this, "Pengaturan Tutor disimpan!", Toast.LENGTH_SHORT).show()
                renderScreen()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun renderBottomNav() {
        bottomNavBar.removeAllViews()
        val tabs = listOf(
            "📖" to "Belajar",
            "💬" to "Slang",
            "🎮" to "Game",
            "文A" to "Translate",
            "✨" to "Tutor"
        )
        tabs.forEachIndexed { idx, (icon, label) ->
            val selected = idx == activeTab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(dp(4), dp(7), dp(4), dp(7))
                alpha = if (selected) 1f else 0.78f
                if (selected) {
                    background = LiquidGlassTheme.glassPill(
                        this@MainActivity,
                        if (isDark()) "#3334D399" else "#D1FAE5",
                        "#10B981",
                        16f
                    )
                }
                LiquidGlassTheme.attachSpringTouch(this)
                setOnClickListener {
                    activeTab = idx
                    renderScreen()
                }
            }
            item.addView(TextView(this).apply {
                text = icon
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(primaryText())
                if (selected) {
                    scaleX = 1.12f
                    scaleY = 1.12f
                }
            })
            item.addView(TextView(this).apply {
                text = label
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.parseColor(if (isDark()) "#6EE7B7" else "#047857") else secondaryText())
            })
            bottomNavBar.addView(item)
        }
    }
}
