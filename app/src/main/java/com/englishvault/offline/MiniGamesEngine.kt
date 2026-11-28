package com.englishvault.offline

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

object MiniGamesEngine {

    // ==================== GAME 1: FLAPPY WORD ====================
    fun launchFlappyWord(
        ctx: Context,
        db: EnglishLexiconDb,
        difficultyMode: Int,
        dark: Boolean,
        speakFn: (String) -> Unit,
        onFinished: () -> Unit
    ) {
        val pool = db.getVocabForDifficulty(difficultyMode, 25)
        val distractorsPool = db.searchDictionary("", 90).map { it.indonesian }.distinct()
        if (pool.size < 5) return

        var score = 0
        var lives = 4
        var birdLane = 1 // 0=Atas, 1=Tengah, 2=Bawah
        var pipeStep = 5 // Posisi horizontal pipa (5 -> 0)
        var currentTarget = pool.random()
        var laneWords = listOf("", "", "")
        var correctLane = 1
        var running = true

        fun generateWave() {
            currentTarget = pool.random()
            correctLane = (0..2).random()
            val wrong = distractorsPool.filter { it != currentTarget.indonesian }.shuffled().take(2)
            var wIdx = 0
            laneWords = (0..2).map { lane ->
                if (lane == correctLane) currentTarget.indonesian else wrong[wIdx++]
            }
            pipeStep = 5
        }
        generateWave()

        val dp = { v: Int -> LiquidGlassTheme.dp(ctx, v) }
        val textCol = if (dark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }

        val statusTv = TextView(ctx).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textCol)
        }
        val promptTv = TextView(ctx).apply {
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setTextColor(Color.parseColor("#0284C7"))
            background = LiquidGlassTheme.glassPill(ctx, "#220284C7", "#440284C7", 14f)
            setOnClickListener { speakFn(currentTarget.english) }
        }
        val arenaBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = LiquidGlassTheme.heroGlassCard(ctx, dark, 18f)
        }

        val laneViews = (0..2).map { lane ->
            TextView(ctx).apply {
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setTextColor(textCol)
                setOnClickListener {
                    birdLane = lane
                }
            }
        }
        laneViews.forEachIndexed { i, tv ->
            arenaBox.addView(tv)
            if (i < 2) {
                arenaBox.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)) })
            }
        }

        val controlRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val upBtn = TextView(ctx).apply {
            text = "⬆️ Naik"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setTextColor(textCol)
            background = LiquidGlassTheme.glassCard(ctx, dark, 14f)
            setOnClickListener { if (birdLane > 0) birdLane-- }
        }
        val downBtn = TextView(ctx).apply {
            text = "⬇️ Turun"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setTextColor(textCol)
            background = LiquidGlassTheme.glassCard(ctx, dark, 14f)
            setOnClickListener { if (birdLane < 2) birdLane++ }
        }
        controlRow.addView(upBtn)
        controlRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) })
        controlRow.addView(downBtn)

        box.addView(statusTv)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(8)) })
        box.addView(promptTv)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        box.addView(arenaBox)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        box.addView(controlRow)

        val dlg = AlertDialog.Builder(ctx)
            .setTitle("🐤 Flappy Word")
            .setView(box)
            .setNegativeButton("Keluar") { _, _ -> running = false }
            .create()
        dlg.setOnDismissListener {
            running = false
            val best = db.getStat("flappy_best", "0").toIntOrNull() ?: 0
            if (score > best) db.setStat("flappy_best", score.toString())
            if (score > 0) db.addXpAndCheckStreak(score * 5)
            onFinished()
        }

        val handler = Handler(Looper.getMainLooper())
        val tickMs = when (difficultyMode) {
            0 -> 950L
            1 -> 800L
            2 -> 680L
            3 -> 560L
            else -> 460L
        }

        fun renderArena() {
            val hearts = "❤️".repeat(lives.coerceAtLeast(0))
            statusTv.text = "Skor: $score   •   Nyawa: $hearts"
            promptTv.text = "🔊 ${currentTarget.english}"
            val dots = "· ".repeat(pipeStep.coerceAtLeast(0))
            for (i in 0..2) {
                val birdIcon = if (i == birdLane) "🐤 " else "      "
                laneViews[i].text = "$birdIcon$dots[ ${laneWords[i]} ]"
                laneViews[i].background = if (i == birdLane) {
                    LiquidGlassTheme.glassPill(ctx, "#3334D399", "#10B981", 12f)
                } else {
                    LiquidGlassTheme.glassCard(ctx, dark, 12f)
                }
            }
        }

        val loop = object : Runnable {
            override fun run() {
                if (!running) return
                pipeStep--
                if (pipeStep < 0) {
                    if (birdLane == correctLane) {
                        score += 5
                        db.setMastered(currentTarget.id, true)
                    } else {
                        lives--
                        Toast.makeText(ctx, "Salah jalur! Arti '${currentTarget.english}' = ${currentTarget.indonesian}", Toast.LENGTH_SHORT).show()
                    }
                    if (lives <= 0) {
                        running = false
                        dlg.dismiss()
                        Toast.makeText(ctx, "Game Over! Skor Flappy Word: $score", Toast.LENGTH_LONG).show()
                        return
                    }
                    generateWave()
                }
                renderArena()
                handler.postDelayed(this, tickMs)
            }
        }

        renderArena()
        dlg.show()
        handler.postDelayed(loop, tickMs)
    }

    // ==================== GAME 2: VOCAB TIC-TAC-TOE ====================
    fun launchVocabTicTacToe(
        ctx: Context,
        db: EnglishLexiconDb,
        difficultyMode: Int,
        dark: Boolean,
        onFinished: () -> Unit
    ) {
        val board = Array(9) { "" } // "", "X", "O"
        val pool = db.getVocabForDifficulty(difficultyMode, 30)
        val distractorsPool = db.searchDictionary("", 80).map { it.indonesian }.distinct()
        val dp = { v: Int -> LiquidGlassTheme.dp(ctx, v) }
        val textCol = if (dark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val infoTv = TextView(ctx).apply {
            text = "Ketuk kotak kosong, jawab soal kosakata untuk menaruh tanda X!"
            textSize = 13f
            setTextColor(textCol)
        }
        box.addView(infoTv)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(12)) })

        val cells = ArrayList<TextView>()
        val dlg = AlertDialog.Builder(ctx)
            .setTitle("❌⭕ Vocab Tic-Tac-Toe")
            .setView(box)
            .setNegativeButton("Tutup") { _, _ -> onFinished() }
            .create()

        fun checkWinner(): String? {
            val lines = listOf(
                listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
                listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
                listOf(0, 4, 8), listOf(2, 4, 6)
            )
            for ((a, b, c) in lines) {
                if (board[a].isNotEmpty() && board[a] == board[b] && board[b] == board[c]) return board[a]
            }
            if (board.none { it.isEmpty() }) return "DRAW"
            return null
        }

        fun refreshBoardUi() {
            for (i in 0 until 9) {
                cells[i].text = if (board[i].isEmpty()) "+" else board[i]
                cells[i].setTextColor(
                    when (board[i]) {
                        "X" -> Color.parseColor("#0284C7")
                        "O" -> Color.parseColor("#E11D48")
                        else -> textCol
                    }
                )
            }
        }

        fun botMove() {
            val emptyIdx = board.indices.filter { board[it].isEmpty() }
            if (emptyIdx.isEmpty()) return
            val pick = emptyIdx.random()
            board[pick] = "O"
            refreshBoardUi()
            val w = checkWinner()
            if (w != null) {
                dlg.dismiss()
                if (w == "O") {
                    Toast.makeText(ctx, "Lawan menang kali ini! Coba lagi.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(ctx, "Hasil Seri!", Toast.LENGTH_LONG).show()
                }
                onFinished()
            }
        }

        for (r in 0 until 3) {
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until 3) {
                val cellIndex = r * 3 + c
                val cell = TextView(ctx).apply {
                    text = "+"
                    textSize = 26f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, dp(76), 1f)
                    background = LiquidGlassTheme.glassCard(ctx, dark, 16f)
                    setOnClickListener {
                        if (board[cellIndex].isNotEmpty()) return@setOnClickListener
                        val qWord = pool.random()
                        val opts = (distractorsPool.filter { it != qWord.indonesian }.shuffled().take(2) + qWord.indonesian).shuffled()
                        AlertDialog.Builder(ctx)
                            .setTitle("Jawab untuk taruh X: '${qWord.english}'")
                            .setItems(opts.toTypedArray()) { _, which ->
                                if (opts[which] == qWord.indonesian) {
                                    board[cellIndex] = "X"
                                    db.setMastered(qWord.id, true)
                                    refreshBoardUi()
                                    val w = checkWinner()
                                    if (w == "X") {
                                        val wins = (db.getStat("ttt_wins", "0").toIntOrNull() ?: 0) + 1
                                        db.setStat("ttt_wins", wins.toString())
                                        db.addXpAndCheckStreak(35)
                                        dlg.dismiss()
                                        Toast.makeText(ctx, "🎉 Kamu Menang! +35 XP", Toast.LENGTH_LONG).show()
                                        onFinished()
                                    } else if (w == "DRAW") {
                                        dlg.dismiss()
                                        Toast.makeText(ctx, "Permainan Seri!", Toast.LENGTH_LONG).show()
                                        onFinished()
                                    } else {
                                        botMove()
                                    }
                                } else {
                                    Toast.makeText(ctx, "Salah (${qWord.indonesian})! Giliran hangus.", Toast.LENGTH_SHORT).show()
                                    botMove()
                                }
                            }
                            .show()
                    }
                }
                cells.add(cell)
                row.addView(cell)
                if (c < 2) row.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
            }
            box.addView(row)
            if (r < 2) box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(8)) })
        }

        dlg.show()
    }

    // ==================== GAME 3: SAMBUNG KATA (3.000+ LEXICON VERIFIED) ====================
    fun launchWordChainGame(
        ctx: Context,
        db: EnglishLexiconDb,
        dark: Boolean,
        speakFn: (String) -> Unit,
        onFinished: () -> Unit
    ) {
        val usedWords = mutableSetOf<String>()
        var currentEntry = db.getWordOfTheDay()
        if (currentEntry.english.contains(" ")) {
            currentEntry = db.findWordStartingWith('f', usedWords) ?: currentEntry
        }
        usedWords.add(currentEntry.english.lowercase(Locale.US))
        var chainScore = 0
        var wordCount = 1

        val dp = { v: Int -> LiquidGlassTheme.dp(ctx, v) }
        val textCol = if (dark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val statsTv = TextView(ctx).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textCol)
        }
        val targetLetterTv = TextView(ctx).apply {
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setTextColor(Color.parseColor("#059669"))
            background = LiquidGlassTheme.heroGlassCard(ctx, dark, 20f)
        }
        val lastWordTv = TextView(ctx).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextColor(textCol)
            background = LiquidGlassTheme.glassCard(ctx, dark, 14f)
            setOnClickListener { speakFn(currentEntry.english) }
        }
        val inputEt = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(textCol)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = LiquidGlassTheme.glassCard(ctx, dark, 14f)
        }

        fun updateUi() {
            val reqChar = currentEntry.english.trim().last().uppercaseChar()
            statsTv.text = "Skor: $chainScore   •   Rantai: $wordCount kata"
            targetLetterTv.text = "Mulai dengan huruf: $reqChar"
            lastWordTv.text = "🔊 ${currentEntry.english}  (${currentEntry.indonesian})"
            inputEt.hint = "Ketik kata Inggris berawalan \"$reqChar\"..."
            inputEt.setText("")
        }
        updateUi()

        val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val hintBtn = TextView(ctx).apply {
            text = "💡 Petunjuk"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setTextColor(Color.parseColor("#D97706"))
            background = LiquidGlassTheme.glassPill(ctx, "#22F59E0B", "#44F59E0B", 14f)
            setOnClickListener {
                val reqChar = currentEntry.english.trim().last()
                val hintWord = db.findWordStartingWith(reqChar, usedWords)
                if (hintWord != null) {
                    Toast.makeText(ctx, "Petunjuk: ${hintWord.english} (${hintWord.indonesian})", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(ctx, "Tidak ada petunjuk tersisa untuk huruf $reqChar", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val sendBtn = TextView(ctx).apply {
            text = "➤ Sambung"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setTextColor(Color.parseColor("#059669"))
            background = LiquidGlassTheme.glassPill(ctx, "#2210B981", "#4410B981", 14f)
            setOnClickListener {
                val candidate = inputEt.text.toString().trim().lowercase(Locale.US)
                val reqChar = currentEntry.english.trim().last().lowercaseChar()
                if (candidate.isEmpty() || candidate.first() != reqChar) {
                    Toast.makeText(ctx, "Kata harus berawalan huruf '${reqChar.uppercaseChar()}'!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (candidate in usedWords) {
                    Toast.makeText(ctx, "Kata '$candidate' sudah dipakai!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val validEntry = db.isValidEnglishWord(candidate)
                if (validEntry == null) {
                    Toast.makeText(ctx, "'$candidate' tidak terdaftar di kamus 3.000+ kata!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                usedWords.add(candidate)
                chainScore += candidate.length * 2
                wordCount++
                speakFn(validEntry.english)

                // Giliran lawan mencari kata dari huruf terakhir jawabanmu
                val nextChar = candidate.last()
                val botReply = db.findWordStartingWith(nextChar, usedWords)
                if (botReply == null) {
                    Toast.makeText(ctx, "Lawan kehabisan kata untuk huruf '${nextChar.uppercaseChar()}'! Bonus +30!", Toast.LENGTH_LONG).show()
                    chainScore += 30
                } else {
                    usedWords.add(botReply.english.lowercase(Locale.US))
                    currentEntry = botReply
                    wordCount++
                }
                updateUi()
            }
        }
        btnRow.addView(hintBtn)
        btnRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
        btnRow.addView(sendBtn)

        box.addView(statsTv)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        box.addView(targetLetterTv)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        box.addView(lastWordTv)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        box.addView(inputEt)
        box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        box.addView(btnRow)

        AlertDialog.Builder(ctx)
            .setTitle("🔗 Sambung Kata Offline")
            .setView(box)
            .setNegativeButton("Selesai") { _, _ ->
                val best = db.getStat("chain_best", "0").toIntOrNull() ?: 0
                if (chainScore > best) db.setStat("chain_best", chainScore.toString())
                if (chainScore > 0) db.addXpAndCheckStreak(chainScore)
                onFinished()
            }
            .show()
    }
}
