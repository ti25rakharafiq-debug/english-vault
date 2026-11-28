package com.englishvault.offline

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

object InteractiveLessonEngine {

    private data class LessonStep(
        val type: Int,
        val instruction: String,
        val speechText: String,
        val speakAudioText: String,
        val correctAnswer: String,
        val explanationId: String,
        val options: List<String>,
        val vocabId: Int
    )

    fun startInteractiveSession(
        ctx: Context,
        db: EnglishLexiconDb,
        difficultyMode: Int,
        dark: Boolean,
        speakWithPersona: (String, Float, Float) -> Unit,
        onSessionComplete: () -> Unit
    ) {
        try {
            // EV_LESSON_BUILDER_V2: aturan pembuatan soal ada di LessonSanitizer.kt
            val rawPool = db.getVocabForDifficulty(difficultyMode, 30)
                .filter { LessonSanitizer.isUsable(it.english, it.indonesian) }
            val fallbackPool = db.searchDictionary("", 40)
                .filter { LessonSanitizer.isUsable(it.english, it.indonesian) }
            val pool = (rawPool.shuffled() + fallbackPool.shuffled())
                .distinctBy { LessonSanitizer.stemKey(LessonSanitizer.cleanHeadword(it.english)) }
                .take(40)

            val engDistractors = LessonSanitizer.cleanOptionWords(pool.map { it.english })
            if (pool.size < 4) {
                Toast.makeText(ctx, "Data kosakata sedang dimuat, coba sebentar lagi.", Toast.LENGTH_SHORT).show()
                return
            }

            val sources = pool.map {
                LessonSanitizer.Source(it.id, it.english, it.indonesian, it.exampleEn, it.exampleId)
            }
            val steps = LessonSanitizer.buildDrafts(sources, 8).map {
                LessonStep(
                    type = it.type,
                    instruction = it.instruction,
                    speechText = it.speechText,
                    speakAudioText = it.speakAudioText,
                    correctAnswer = it.correctAnswer,
                    explanationId = it.explanationId,
                    options = it.options,
                    vocabId = it.vocabId
                )
            }.toMutableList()

            val dlg = Dialog(ctx, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
            dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

            val dp = { v: Int -> LiquidGlassTheme.dp(ctx, v) }
            val bgCol = if (dark) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
            val textCol = if (dark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")

            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(bgCol)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setPadding(dp(18), dp(22), dp(18), dp(18))
            }

            // Top Bar: Tombol Tutup + Progress Bar
            val topBar = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val closeBtn = TextView(ctx).apply {
                text = "✕"
                textSize = 22f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(dp(8), dp(4), dp(16), dp(4))
                setOnClickListener { dlg.dismiss() }
            }
            val progressBar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = steps.size * 100
                progress = 100
                layoutParams = LinearLayout.LayoutParams(0, dp(14), 1f)
            }
            topBar.addView(closeBtn)
            topBar.addView(progressBar)
            root.addView(topBar)
            root.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(14)) })

            val scrollArea = ScrollView(ctx).apply {
                isFillViewport = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val stageHolder = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            scrollArea.addView(stageHolder)
            root.addView(scrollArea)

            val feedbackBanner = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                visibility = View.GONE
            }
            val feedbackTitle = TextView(ctx).apply {
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
            }
            val feedbackSub = TextView(ctx).apply {
                textSize = 13f
            }
            feedbackBanner.addView(feedbackTitle)
            feedbackBanner.addView(feedbackSub)
            root.addView(feedbackBanner)
            root.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })

            val actionBtn = TextView(ctx).apply {
                text = "PERIKSA"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(15), dp(16), dp(15))
                setTextColor(Color.WHITE)
                background = LiquidGlassTheme.glassPill(ctx, "#334155", "#475569", 18f)
            }
            root.addView(actionBtn)

            // WAJIB: pasang root view ke Dialog sebelum show()!
            dlg.setContentView(root)
            dlg.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            var stepIdx = 0
            var totalScore = 0
            var answeredState = false

            fun renderStep() {
                if (stepIdx >= steps.size) {
                    db.addXpAndCheckStreak(totalScore.coerceAtLeast(25))
                    dlg.dismiss()
                    onSessionComplete()
                    return
                }

                answeredState = false
                feedbackBanner.visibility = View.GONE
                progressBar.progress = (stepIdx + 1) * 100
                stageHolder.removeAllViews()
                stageHolder.alpha = 0f
                stageHolder.translationX = 60f
                stageHolder.animate().alpha(1f).translationX(0f).setDuration(240L)
                    .setInterpolator(DecelerateInterpolator()).start()

                val st = steps[stepIdx]
                val persona = MascotCharacterView.PERSONAS[stepIdx % MascotCharacterView.PERSONAS.size]

                stageHolder.addView(TextView(ctx).apply {
                    text = st.instruction
                    textSize = 22f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(textCol)
                })
                stageHolder.addView(TextView(ctx).apply {
                    text = "Karakter: ${persona.name} (${persona.role})"
                    textSize = 12f
                    setTextColor(Color.parseColor("#38BDF8"))
                })
                stageHolder.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(12)) })

                val mascotRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val mascotView = MascotCharacterView(ctx, persona).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(124), dp(160))
                    setOnClickListener {
                        mood = MascotCharacterView.Mood.HAPPY
                        speakWithPersona(st.speakAudioText, persona.ttsPitch, persona.ttsRate)
                    }
                }
                val bubble = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    background = LiquidGlassTheme.glassCard(ctx, dark, 18f)
                    setOnClickListener {
                        speakWithPersona(st.speakAudioText, persona.ttsPitch, persona.ttsRate)
                    }
                }
                bubble.addView(TextView(ctx).apply {
                    text = "🔊  ${st.speechText}"
                    textSize = 16f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(textCol)
                })
                mascotRow.addView(mascotView)
                mascotRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) })
                mascotRow.addView(bubble)
                stageHolder.addView(mascotRow)
                stageHolder.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(18)) })

                speakWithPersona(st.speakAudioText, persona.ttsPitch, persona.ttsRate)

                var selectedAnswer = ""
                val builtWords = mutableListOf<String>()

                fun updateCheckButton(ready: Boolean) {
                    actionBtn.text = if (answeredState) "LANJUTKAN" else "PERIKSA"
                    actionBtn.background = if (ready || answeredState) {
                        LiquidGlassTheme.glassPill(ctx, "#22C55E", "#4ADE80", 18f)
                    } else {
                        LiquidGlassTheme.glassPill(ctx, "#334155", "#475569", 18f)
                    }
                }
                updateCheckButton(false)

                if (st.type == 0 || st.type == 1) {
                    val cardViews = mutableListOf<TextView>()
                    for (opt in st.options) {
                        val card = TextView(ctx).apply {
                            text = opt
                            textSize = 17f
                            setTypeface(null, Typeface.BOLD)
                            gravity = Gravity.CENTER
                            setPadding(dp(16), dp(16), dp(16), dp(16))
                            setTextColor(textCol)
                            background = LiquidGlassTheme.glassCard(ctx, dark, 16f)
                            LiquidGlassTheme.attachSpringTouch(this)
                            setOnClickListener {
                                if (answeredState) return@setOnClickListener
                                selectedAnswer = opt
                                cardViews.forEach { cv ->
                                    cv.background = LiquidGlassTheme.glassCard(ctx, dark, 16f)
                                }
                                background = LiquidGlassTheme.glassPill(ctx, "#2238BDF8", "#38BDF8", 16f)
                                updateCheckButton(true)
                            }
                        }
                        cardViews.add(card)
                        stageHolder.addView(card)
                        stageHolder.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
                    }
                } else {
                    val answerBox = TextView(ctx).apply {
                        text = "Ketuk kata-kata di bawah untuk menyusun terjemahan..."
                        textSize = 16f
                        setTypeface(null, Typeface.BOLD)
                        minHeight = dp(74)
                        setPadding(dp(14), dp(14), dp(14), dp(14))
                        setTextColor(textCol)
                        background = LiquidGlassTheme.heroGlassCard(ctx, dark, 16f)
                        setOnClickListener {
                            if (!answeredState && builtWords.isNotEmpty()) {
                                builtWords.removeAt(builtWords.lastIndex)
                                selectedAnswer = builtWords.joinToString(" ")
                                text = if (selectedAnswer.isEmpty()) "Ketuk kata-kata di bawah..." else selectedAnswer
                                updateCheckButton(builtWords.isNotEmpty())
                            }
                        }
                    }
                    stageHolder.addView(answerBox)
                    stageHolder.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(16)) })

                    val bankRow1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                    val bankRow2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                    st.options.forEachIndexed { idx, w ->
                        val chip = TextView(ctx).apply {
                            text = w
                            textSize = 15f
                            setTypeface(null, Typeface.BOLD)
                            setPadding(dp(14), dp(10), dp(14), dp(10))
                            setTextColor(textCol)
                            background = LiquidGlassTheme.glassCard(ctx, dark, 14f)
                            LiquidGlassTheme.attachSpringTouch(this)
                            setOnClickListener {
                                if (answeredState) return@setOnClickListener
                                builtWords.add(w)
                                selectedAnswer = builtWords.joinToString(" ")
                                answerBox.text = selectedAnswer
                                updateCheckButton(true)
                            }
                        }
                        val targetRow = if (idx < 4) bankRow1 else bankRow2
                        targetRow.addView(chip)
                        targetRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
                    }
                    stageHolder.addView(bankRow1)
                    stageHolder.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(8)) })
                    stageHolder.addView(bankRow2)
                }

                actionBtn.setOnClickListener {
                    if (answeredState) {
                        stepIdx++
                        renderStep()
                        return@setOnClickListener
                    }
                    if (selectedAnswer.isBlank()) return@setOnClickListener

                    answeredState = true
                    val isCorrect = selectedAnswer.equals(st.correctAnswer, ignoreCase = true)
                    feedbackBanner.visibility = View.VISIBLE
                    if (isCorrect) {
                        totalScore += 15
                        db.setMastered(st.vocabId, true)
                        mascotView.mood = MascotCharacterView.Mood.HAPPY
                        feedbackBanner.background = LiquidGlassTheme.glassPill(ctx, "#2216A34A", "#22C55E", 16f)
                        feedbackTitle.text = listOf("✅ Bagus!", "✅ Hebat!", "✅ Mantap!").random()
                        feedbackTitle.setTextColor(Color.parseColor("#4ADE80"))
                        feedbackSub.text = "Arti: ${st.explanationId}"
                        feedbackSub.setTextColor(textCol)
                    } else {
                        mascotView.mood = MascotCharacterView.Mood.SAD
                        feedbackBanner.background = LiquidGlassTheme.glassPill(ctx, "#22DC2626", "#EF4444", 16f)
                        feedbackTitle.text = "❌ Kurang tepat"
                        feedbackTitle.setTextColor(Color.parseColor("#F87171"))
                        feedbackSub.text = "Jawaban benar: ${st.correctAnswer} (${st.explanationId})"
                        feedbackSub.setTextColor(textCol)
                    }
                    updateCheckButton(true)
                }
            }

            renderStep()
            dlg.show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Error Sesi Karakter: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
