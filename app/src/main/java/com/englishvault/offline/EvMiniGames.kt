package com.englishvault.offline

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

// ============================== DATA ==============================

data class EvWord(val en: String, val id: String, val cat: String)
data class EvGrammarQ(val sentence: String, val options: List<String>, val answer: Int)
data class EvSentenceQ(val en: String, val id: String)

object EvGameBank {
    val categories = listOf("Animals", "Food", "Home", "Travel")

    val words = listOf(
        EvWord("cat", "kucing", "Animals"), EvWord("dog", "anjing", "Animals"),
        EvWord("bird", "burung", "Animals"), EvWord("fish", "ikan", "Animals"),
        EvWord("horse", "kuda", "Animals"), EvWord("rabbit", "kelinci", "Animals"),
        EvWord("tiger", "harimau", "Animals"), EvWord("elephant", "gajah", "Animals"),
        EvWord("bread", "roti", "Food"), EvWord("rice", "nasi", "Food"),
        EvWord("apple", "apel", "Food"), EvWord("egg", "telur", "Food"),
        EvWord("milk", "susu", "Food"), EvWord("cheese", "keju", "Food"),
        EvWord("chicken", "ayam", "Food"), EvWord("soup", "sup", "Food"),
        EvWord("table", "meja", "Home"), EvWord("chair", "kursi", "Home"),
        EvWord("window", "jendela", "Home"), EvWord("door", "pintu", "Home"),
        EvWord("bed", "tempat tidur", "Home"), EvWord("kitchen", "dapur", "Home"),
        EvWord("lamp", "lampu", "Home"), EvWord("mirror", "cermin", "Home"),
        EvWord("ticket", "tiket", "Travel"), EvWord("airport", "bandara", "Travel"),
        EvWord("passport", "paspor", "Travel"), EvWord("journey", "perjalanan", "Travel"),
        EvWord("luggage", "bagasi", "Travel"), EvWord("station", "stasiun", "Travel"),
        EvWord("map", "peta", "Travel"), EvWord("beach", "pantai", "Travel")
    )

    val grammar = listOf(
        EvGrammarQ("She ___ to school every day.", listOf("goes", "go", "going", "gone"), 0),
        EvGrammarQ("They ___ playing football now.", listOf("is", "are", "am", "be"), 1),
        EvGrammarQ("I have ___ apple.", listOf("a", "an", "the", "many"), 1),
        EvGrammarQ("He ___ his homework yesterday.", listOf("do", "did", "does", "doing"), 1),
        EvGrammarQ("We ___ been here since morning.", listOf("has", "have", "is", "was"), 1),
        EvGrammarQ("There ___ two cats on the sofa.", listOf("is", "are", "am", "be"), 1),
        EvGrammarQ("This book is ___ than that one.", listOf("good", "better", "best", "more good"), 1),
        EvGrammarQ("I am interested ___ music.", listOf("in", "on", "at", "for"), 0),
        EvGrammarQ("If it rains, we ___ at home.", listOf("stay", "will stay", "stayed", "staying"), 1),
        EvGrammarQ("She can ___ the piano well.", listOf("plays", "play", "playing", "played"), 1),
        EvGrammarQ("My brother is ___ than me.", listOf("tall", "taller", "tallest", "more tall"), 1),
        EvGrammarQ("I did not ___ the news.", listOf("see", "saw", "seen", "seeing"), 0),
        EvGrammarQ("The meeting starts ___ 9 o'clock.", listOf("at", "in", "on", "by"), 0),
        EvGrammarQ("Look! The baby ___.", listOf("sleeps", "is sleeping", "slept", "sleep"), 1),
        EvGrammarQ("How ___ water do you drink?", listOf("many", "much", "few", "a lot"), 1),
        EvGrammarQ("He has lived here ___ 2015.", listOf("for", "since", "in", "during"), 1),
        EvGrammarQ("She is ___ honest girl.", listOf("a", "an", "the", "some"), 1),
        EvGrammarQ("Yesterday, I ___ to the market.", listOf("go", "went", "gone", "going"), 1)
    )

    val sentences = listOf(
        EvSentenceQ("I drink water every morning", "Saya minum air setiap pagi"),
        EvSentenceQ("She is reading a book", "Dia sedang membaca buku"),
        EvSentenceQ("We went to the market yesterday", "Kami pergi ke pasar kemarin"),
        EvSentenceQ("They are playing football in the park", "Mereka sedang bermain sepak bola di taman"),
        EvSentenceQ("He has a red car", "Dia punya mobil merah"),
        EvSentenceQ("My mother cooks dinner every evening", "Ibuku memasak makan malam setiap sore"),
        EvSentenceQ("Can you help me with this homework", "Bisakah kamu membantuku mengerjakan PR ini"),
        EvSentenceQ("The cat is sleeping on the sofa", "Kucing itu sedang tidur di sofa"),
        EvSentenceQ("I want to visit Bali next year", "Saya ingin mengunjungi Bali tahun depan"),
        EvSentenceQ("Do you like fried rice", "Apakah kamu suka nasi goreng"),
        EvSentenceQ("The train arrives at nine o'clock", "Kereta tiba pukul sembilan"),
        EvSentenceQ("We should study English every day", "Kita sebaiknya belajar bahasa Inggris setiap hari"),
        EvSentenceQ("She does not eat meat", "Dia tidak makan daging"),
        EvSentenceQ("Where is the nearest bus station", "Di mana terminal bus terdekat"),
        EvSentenceQ("I have been learning English for two years", "Saya sudah belajar bahasa Inggris selama dua tahun"),
        EvSentenceQ("Please open the window", "Tolong buka jendelanya")
    )
}

// ============================== HELPER ==============================

private class EvPal(dark: Boolean) {
    val bg = Color.parseColor(if (dark) "#0B1220" else "#EAF4FF")
    val panel = Color.parseColor(if (dark) "#1E2A44" else "#FFFFFF")
    val text = Color.parseColor(if (dark) "#F1F5F9" else "#0F172A")
    val sub = Color.parseColor(if (dark) "#94A3B8" else "#475569")
    val accent = Color.parseColor("#0EA5E9")
    val good = Color.parseColor("#10B981")
    val bad = Color.parseColor("#EF4444")
    val warn = Color.parseColor("#F59E0B")
}

private fun Context.evDp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

private fun evCatLabel(c: String): String = when (c) {
    "Animals" -> "🐾 Animals"
    "Food" -> "🍎 Food"
    "Home" -> "🏠 Home"
    else -> "✈️ Travel"
}

private fun evFit(p: Paint, text: String, maxW: Float, maxSize: Float) {
    var s = maxSize
    p.textSize = s
    while (p.measureText(text) > maxW && s > 9f) {
        s -= 1f
        p.textSize = s
    }
}

private fun evText(
    c: Canvas, p: Paint, t: String, x: Float, y: Float, color: Int,
    size: Float, bold: Boolean, align: Paint.Align, maxW: Float
) {
    p.style = Paint.Style.FILL
    p.color = color
    p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    p.textAlign = align
    evFit(p, t, maxW, size)
    c.drawText(t, x, y, p)
}

private fun evRect(c: Canvas, p: Paint, l: Float, t: Float, r: Float, b: Float, color: Int, rad: Float) {
    p.style = Paint.Style.FILL
    p.color = color
    c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
}

private fun evBlock(c: Canvas, p: Paint, r: RectF, fill: Int, text: String, fg: Int, maxSize: Float) {
    evRect(c, p, r.left, r.top, r.right, r.bottom, fill, 14f)
    p.style = Paint.Style.FILL
    p.color = fg
    p.typeface = Typeface.DEFAULT_BOLD
    p.textAlign = Paint.Align.CENTER
    evFit(p, text, r.width() - 16f, maxSize)
    c.drawText(text, r.centerX(), r.centerY() - (p.descent() + p.ascent()) / 2f, p)
}

private fun evBg(color: Int, radiusPx: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx
    }

private fun evButton(ctx: Context, text: String, bg: Int, fg: Int): TextView =
    TextView(ctx).apply {
        this.text = text
        textSize = 16f
        setTypeface(null, Typeface.BOLD)
        gravity = Gravity.CENTER
        setTextColor(fg)
        setPadding(ctx.evDp(12), ctx.evDp(14), ctx.evDp(12), ctx.evDp(14))
        background = evBg(bg, ctx.evDp(14).toFloat())
    }

interface EvStoppable {
    fun stopGame()
}

abstract class EvLoopView(context: Context) : View(context), EvStoppable {
    protected var running = true
    protected var stopped = false
    private var lastNs = 0L

    protected abstract fun update(dt: Float)
    protected abstract fun render(canvas: Canvas, w: Float, h: Float)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1_000_000_000f).coerceAtMost(0.05f)
        lastNs = now
        if (width <= 0 || height <= 0) return
        if (running) update(dt)
        render(canvas, width.toFloat(), height.toFloat())
        if (running) postInvalidateOnAnimation()
    }

    override fun stopGame() {
        stopped = true
        running = false
    }

    protected fun endGame(score: Int, cb: (Int) -> Unit) {
        if (!running) return
        running = false
        postDelayed({ if (!stopped) cb(score) }, 500L)
    }
}

// ============================== GAME 1: WORD TETRIS ==============================

class EvWordTetrisView(
    context: Context,
    dark: Boolean,
    private val onSpeak: (String) -> Unit,
    private val onFinish: (Int) -> Unit
) : EvLoopView(context) {
    private val pal = EvPal(dark)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cats = EvGameBank.categories
    private val maxRows = 6
    private val stacks = Array(4) { mutableListOf<String>() }
    private var cur = EvGameBank.words.random()
    private var curCol = 1
    private var curY = 0f
    private var score = 0
    private var cleared = 0
    private var toast = ""
    private var toastT = 0f

    init {
        onSpeak(cur.en)
    }

    private fun level() = 1 + cleared / 4
    private fun boardTop() = height * 0.19f
    private fun boardBottom() = height - 14f
    private fun cellH() = (boardBottom() - boardTop()) / (maxRows + 2)

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE) {
            if (running && width > 0) curCol = (e.x / (width / 4f)).toInt().coerceIn(0, 3)
            return true
        }
        return super.onTouchEvent(e)
    }

    override fun update(dt: Float) {
        if (toastT > 0f) toastT -= dt
        val ch = cellH()
        curY += ch * (1.3f + 0.3f * level()) * dt
        val rest = (maxRows + 2 - stacks[curCol].size - 1) * ch
        if (curY >= rest) {
            if (cur.cat == cats[curCol]) {
                score += 10
                cleared++
                if (stacks[curCol].isNotEmpty()) stacks[curCol].removeAt(stacks[curCol].size - 1)
                toast = "Benar! ${cur.en} = ${cur.id}"
            } else {
                stacks[curCol].add(cur.en)
                toast = "Salah: ${cur.en} termasuk ${cur.cat}"
            }
            toastT = 1.8f
            if (stacks[curCol].size >= maxRows) {
                endGame(score, onFinish)
                return
            }
            val last = cur.en
            cur = EvGameBank.words.filter { it.en != last }.random()
            curY = 0f
            onSpeak(cur.en)
        }
    }

    override fun render(canvas: Canvas, w: Float, h: Float) {
        val u = w / 360f
        p.style = Paint.Style.FILL
        p.color = pal.bg
        canvas.drawRect(0f, 0f, w, h, p)
        evText(canvas, p, "Skor $score  •  Level ${level()}", 16 * u, 30 * u, pal.text, 18 * u, true, Paint.Align.LEFT, w - 32 * u)
        val hint = if (toastT > 0f) toast else "Tap kolom kategori yang cocok sebelum blok menumpuk penuh"
        evText(canvas, p, hint, 16 * u, 54 * u, if (toastT > 0f) pal.warn else pal.sub, 12 * u, false, Paint.Align.LEFT, w - 32 * u)

        val top = boardTop()
        val bottom = boardBottom()
        val ch = cellH()
        val colW = w / 4f
        for (i in 0..3) {
            evRect(canvas, p, i * colW + 4f, top, (i + 1) * colW - 4f, bottom, pal.panel, 12f)
            evRect(canvas, p, i * colW + 4f, top - 34 * u, (i + 1) * colW - 4f, top - 4f, pal.accent, 12f)
            evText(canvas, p, evCatLabel(cats[i]), i * colW + colW / 2f, top - 14 * u, Color.WHITE, 13 * u, true, Paint.Align.CENTER, colW - 12f)
            for ((j, word) in stacks[i].withIndex()) {
                val r = RectF(i * colW + 8f, bottom - (j + 1) * ch + 3f, (i + 1) * colW - 8f, bottom - j * ch - 3f)
                evBlock(canvas, p, r, pal.bad, word, Color.WHITE, 15 * u)
            }
        }
        val fy = top + curY
        val fr = RectF(curCol * colW + 8f, fy + 3f, (curCol + 1) * colW - 8f, fy + ch - 3f)
        evBlock(canvas, p, fr, pal.good, cur.en, Color.WHITE, 17 * u)
    }
}

// ============================== GAME 2: BLOCK BLAST VOCAB ==============================

class EvBlockBlastView(
    context: Context,
    dark: Boolean,
    private val onSpeak: (String) -> Unit,
    private val onFinish: (Int) -> Unit
) : EvLoopView(context) {
    private val pal = EvPal(dark)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cats = EvGameBank.categories
    private val board = Array(4) { arrayOfNulls<String>(4) }
    private var tray = mutableListOf<EvWord>()
    private var sel = 0
    private var score = 0
    private var lives = 3
    private var rowsCleared = 0
    private var trayTime = 0f
    private var toast = ""
    private var toastT = 0f

    init {
        refill()
    }

    private fun level() = 1 + rowsCleared / 2
    private fun trayLimit() = (28f - level() * 2f).coerceAtLeast(12f)

    private fun emptyCount(row: Int) = board[row].count { it == null }

    private fun refill() {
        val onBoard = board.flatMap { it.filterNotNull() }.toSet()
        val used = IntArray(4)
        val picked = mutableListOf<EvWord>()
        for (w in EvGameBank.words.filter { it.en !in onBoard }.shuffled()) {
            val ci = cats.indexOf(w.cat)
            if (used[ci] < emptyCount(ci)) {
                used[ci]++
                picked.add(w)
                if (picked.size == 3) break
            }
        }
        tray = picked
        sel = 0
        trayTime = trayLimit()
        if (tray.isNotEmpty()) onSpeak(tray[0].en)
    }

    private fun mistake(msg: String) {
        lives--
        toast = msg
        toastT = 1.8f
        if (lives <= 0) endGame(score, onFinish)
    }

    override fun update(dt: Float) {
        if (toastT > 0f) toastT -= dt
        trayTime -= dt
        if (trayTime <= 0f) {
            mistake("Waktu habis! Blok baru.")
            if (running) refill()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_DOWN) return super.onTouchEvent(e)
        if (!running || width <= 0) return true
        val u = width / 360f
        val boardTop = 84 * u
        val cellH = 54 * u
        val boardLeft = 86 * u
        val cellW = (width - boardLeft - 12 * u) / 4f
        val trayTop = boardTop + 4 * cellH + 40 * u
        val slotW = (width - 24 * u) / 3f

        if (e.y >= trayTop - 6 * u) {
            val idx = ((e.x - 12 * u) / slotW).toInt()
            if (idx in tray.indices) {
                sel = idx
                onSpeak(tray[idx].en)
            }
            return true
        }
        if (e.x >= boardLeft && e.y >= boardTop && sel in tray.indices) {
            val row = ((e.y - boardTop) / cellH).toInt()
            val col = ((e.x - boardLeft) / cellW).toInt()
            if (row in 0..3 && col in 0..3 && board[row][col] == null) {
                val word = tray[sel]
                if (cats[row] == word.cat) {
                    board[row][col] = word.en
                    tray.removeAt(sel)
                    score += 10
                    toast = "${word.en} = ${word.id}"
                    toastT = 1.8f
                    if (board[row].all { it != null }) {
                        for (c in 0..3) board[row][c] = null
                        score += 30
                        rowsCleared++
                        toast = "Baris ${evCatLabel(cats[row])} lengkap! +30"
                    }
                    sel = 0
                    if (tray.isEmpty()) refill()
                } else {
                    mistake("Salah baris! ${word.en} termasuk ${word.cat}")
                }
            }
        }
        return true
    }

    override fun render(canvas: Canvas, w: Float, h: Float) {
        val u = w / 360f
        p.style = Paint.Style.FILL
        p.color = pal.bg
        canvas.drawRect(0f, 0f, w, h, p)
        val hearts = "❤".repeat(lives.coerceAtLeast(0))
        evText(canvas, p, "Skor $score  •  Level ${level()}  •  $hearts", 16 * u, 28 * u, pal.text, 17 * u, true, Paint.Align.LEFT, w - 32 * u)
        val hint = if (toastT > 0f) toast else "Pilih blok kata, lalu tap sel di baris kategori yang benar"
        evText(canvas, p, hint, 16 * u, 48 * u, if (toastT > 0f) pal.warn else pal.sub, 12 * u, false, Paint.Align.LEFT, w - 32 * u)
        val frac = (trayTime / trayLimit()).coerceIn(0f, 1f)
        evRect(canvas, p, 16 * u, 58 * u, w - 16 * u, 66 * u, pal.panel, 6f)
        evRect(canvas, p, 16 * u, 58 * u, 16 * u + (w - 32 * u) * frac, 66 * u, if (trayTime < 5f) pal.bad else pal.good, 6f)

        val boardTop = 84 * u
        val cellH = 54 * u
        val boardLeft = 86 * u
        val cellW = (w - boardLeft - 12 * u) / 4f
        for (r in 0..3) {
            val top = boardTop + r * cellH
            evRect(canvas, p, 12 * u, top + 3f, boardLeft - 6 * u, top + cellH - 3f, pal.accent, 12f)
            evText(canvas, p, evCatLabel(cats[r]), (12 * u + boardLeft - 6 * u) / 2f, top + cellH / 2f + 5 * u, Color.WHITE, 12 * u, true, Paint.Align.CENTER, boardLeft - 22 * u)
            for (c in 0..3) {
                val rect = RectF(boardLeft + c * cellW + 3f, top + 3f, boardLeft + (c + 1) * cellW - 3f, top + cellH - 3f)
                val word = board[r][c]
                if (word == null) {
                    evRect(canvas, p, rect.left, rect.top, rect.right, rect.bottom, pal.panel, 12f)
                } else {
                    evBlock(canvas, p, rect, pal.good, word, Color.WHITE, 14 * u)
                }
            }
        }
        val trayTop = boardTop + 4 * cellH + 40 * u
        evText(canvas, p, "Blok kata:", 16 * u, trayTop - 10 * u, pal.sub, 12 * u, true, Paint.Align.LEFT, w - 32 * u)
        val slotW = (w - 24 * u) / 3f
        for ((i, word) in tray.withIndex()) {
            val r = RectF(12 * u + i * slotW + 4f, trayTop, 12 * u + (i + 1) * slotW - 4f, trayTop + 64 * u)
            val picked = i == sel
            evBlock(canvas, p, r, if (picked) pal.accent else pal.panel, word.en, if (picked) Color.WHITE else pal.text, 18 * u)
        }
    }
}

// ============================== GAME 3: 3-LANE RUNNER ==============================

class EvLaneRunnerView(
    context: Context,
    private val dark: Boolean,
    private val onSpeak: (String) -> Unit,
    private val onFinish: (Int) -> Unit
) : EvLoopView(context) {
    private class Row(
        var t: Float, val gate: Boolean, val obsLane: Int, val prompt: String,
        val labels: List<String>, val correct: Int, val speakWord: String
    ) {
        var done = false
    }

    private val pal = EvPal(dark)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rows = mutableListOf<Row>()
    private var lane = 1
    private var animLane = 1f
    private var score = 0
    private var lives = 3
    private var passedGates = 0
    private var spawnT = 0.8f
    private var nextIsGate = false
    private var flashT = 0f
    private var flashGood = true

    private fun level() = 1 + passedGates / 4
    private fun speed() = 0.30f + 0.035f * level()
    private fun interval() = (1.5f - 0.05f * level()).coerceAtLeast(1.0f)

    private fun spawnRow() {
        if (nextIsGate) {
            val target = EvGameBank.words.random()
            val wrong = EvGameBank.words.filter { it.en != target.en }.shuffled().take(2).map { it.en }
            val correct = (0..2).random()
            val labels = MutableList(3) { "" }
            var wi = 0
            for (i in 0..2) labels[i] = if (i == correct) target.en else wrong[wi++]
            rows.add(Row(0f, true, -1, target.id, labels, correct, target.en))
        } else {
            rows.add(Row(0f, false, (0..2).random(), "", emptyList(), -1, ""))
        }
        nextIsGate = !nextIsGate
    }

    private fun hit() {
        lives--
        flashGood = false
        flashT = 0.35f
        if (lives <= 0) endGame(score, onFinish)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) {
            if (running && width > 0) {
                lane = if (e.x < width / 2f) (lane - 1).coerceAtLeast(0) else (lane + 1).coerceAtMost(2)
            }
            return true
        }
        return super.onTouchEvent(e)
    }

    override fun update(dt: Float) {
        animLane += (lane - animLane) * minOf(1f, dt * 12f)
        if (flashT > 0f) flashT -= dt
        spawnT -= dt
        if (spawnT <= 0f) {
            spawnRow()
            spawnT = interval()
        }
        val sp = speed()
        for (r in rows.toList()) {
            r.t += sp * dt
            if (!r.done && r.t >= 1f) {
                r.done = true
                if (r.gate) {
                    if (lane == r.correct) {
                        score += 10
                        passedGates++
                        flashGood = true
                        flashT = 0.25f
                        onSpeak(r.speakWord)
                    } else {
                        hit()
                    }
                } else if (lane == r.obsLane) {
                    hit()
                }
            }
        }
        rows.removeAll { it.t > 1.25f }
    }

    override fun render(canvas: Canvas, w: Float, h: Float) {
        val u = w / 360f
        val cx = w / 2f
        val ls = w * 0.30f
        val horizonY = h * 0.22f
        val playerY = h * 0.82f
        fun sc(y: Float) = 0.22f + 0.78f * ((y - horizonY) / (playerY - horizonY))

        p.style = Paint.Style.FILL
        p.color = pal.bg
        canvas.drawRect(0f, 0f, w, h, p)

        val road = Path().apply {
            moveTo(cx - 1.5f * ls * sc(horizonY), horizonY)
            lineTo(cx + 1.5f * ls * sc(horizonY), horizonY)
            lineTo(cx + 1.5f * ls * sc(h), h)
            lineTo(cx - 1.5f * ls * sc(h), h)
            close()
        }
        p.color = Color.parseColor(if (dark) "#334155" else "#94A3B8")
        canvas.drawPath(road, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f * u
        p.color = Color.parseColor("#AAFFFFFF")
        for (j in listOf(-0.5f, 0.5f)) {
            canvas.drawLine(cx + j * ls * sc(horizonY), horizonY, cx + j * ls * sc(h), h, p)
        }
        p.style = Paint.Style.FILL

        for (r in rows.asReversed()) {
            val y = horizonY + (playerY - horizonY) * r.t
            val s = 0.22f + 0.78f * r.t
            val bw = ls * 0.92f * s
            val bh = 64 * u * s
            if (r.gate) {
                for (i in 0..2) {
                    val bx = cx + (i - 1) * ls * s
                    val rect = RectF(bx - bw / 2f, y - bh / 2f, bx + bw / 2f, y + bh / 2f)
                    evBlock(canvas, p, rect, pal.accent, r.labels[i], Color.WHITE, 17 * u * s)
                }
            } else {
                val bx = cx + (r.obsLane - 1) * ls * s
                val rect = RectF(bx - bw / 2f, y - bh / 2f, bx + bw / 2f, y + bh / 2f)
                evBlock(canvas, p, rect, pal.bad, "STOP", Color.WHITE, 16 * u * s)
            }
        }

        val px = cx + (animLane - 1f) * ls
        p.color = pal.warn
        canvas.drawCircle(px, playerY, 20 * u, p)
        p.color = Color.WHITE
        canvas.drawCircle(px + 6 * u, playerY - 5 * u, 5 * u, p)
        p.color = Color.parseColor("#0F172A")
        canvas.drawCircle(px + 7 * u, playerY - 5 * u, 2.5f * u, p)

        evRect(canvas, p, 0f, 0f, w, h * 0.19f, pal.panel, 0f)
        val hearts = "❤".repeat(lives.coerceAtLeast(0))
        evText(canvas, p, "Skor $score  •  Level ${level()}  •  $hearts", 16 * u, 28 * u, pal.text, 17 * u, true, Paint.Align.LEFT, w - 32 * u)
        val nearest = rows.filter { it.gate && !it.done }.maxByOrNull { it.t }
        val q = if (nearest != null) "Arti: ${nearest.prompt}" else "Bersiap..."
        evText(canvas, p, q, cx, h * 0.19f - 18 * u, pal.accent, 24 * u, true, Paint.Align.CENTER, w - 32 * u)
        evText(canvas, p, "Tap kiri/kanan untuk pindah jalur", cx, 48 * u, pal.sub, 12 * u, false, Paint.Align.CENTER, w - 32 * u)

        if (flashT > 0f) {
            p.style = Paint.Style.FILL
            p.color = if (flashGood) Color.parseColor("#3310B981") else Color.parseColor("#55EF4444")
            canvas.drawRect(0f, 0f, w, h, p)
        }
    }
}

// ============================== GAME 4 & 5: QUIZ RUSH (Word Rush / Grammar Dash) ==============================

class EvRushQ(val prompt: String, val speak: String?, val options: List<String>, val answer: Int)

class EvQuizRushView(
    context: Context,
    dark: Boolean,
    private val totalSeconds: Float,
    private val onSpeak: (String) -> Unit,
    private val onFinish: (Int) -> Unit,
    private val nextQuestion: (Int) -> EvRushQ
) : LinearLayout(context), EvStoppable {
    private val pal = EvPal(dark)
    private val handler = Handler(Looper.getMainLooper())
    private var score = 0
    private var combo = 0
    private var correctCount = 0
    private var timeLeft = totalSeconds
    private var locked = false
    private var ended = false
    private var stopped = false
    private val hudTv = TextView(context)
    private val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
    private val promptTv = TextView(context)
    private val optionTvs = List(4) { TextView(context) }
    private var q = EvRushQ("", null, emptyList(), 0)

    private val tick = object : Runnable {
        override fun run() {
            if (stopped || ended) return
            timeLeft -= 0.1f
            if (timeLeft <= 0f) {
                timeLeft = 0f
                updateHud()
                if (!locked) finish()
            } else {
                updateHud()
                handler.postDelayed(this, 100L)
            }
        }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(pal.bg)
        setPadding(context.evDp(16), context.evDp(12), context.evDp(16), context.evDp(16))

        hudTv.textSize = 16f
        hudTv.setTypeface(null, Typeface.BOLD)
        hudTv.setTextColor(pal.text)
        addView(hudTv)

        bar.max = (totalSeconds * 10).toInt()
        bar.progressTintList = ColorStateList.valueOf(pal.good)
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, context.evDp(10)).apply {
            topMargin = context.evDp(8)
        })

        promptTv.textSize = 28f
        promptTv.setTypeface(null, Typeface.BOLD)
        promptTv.setTextColor(pal.accent)
        promptTv.gravity = Gravity.CENTER
        promptTv.setPadding(0, context.evDp(24), 0, context.evDp(24))
        promptTv.setOnClickListener { q.speak?.let(onSpeak) }
        addView(promptTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        for (i in 0..3) {
            val tv = optionTvs[i]
            tv.textSize = 18f
            tv.setTypeface(null, Typeface.BOLD)
            tv.gravity = Gravity.CENTER
            tv.setPadding(context.evDp(12), context.evDp(16), context.evDp(12), context.evDp(16))
            tv.setOnClickListener { choose(i) }
            addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.evDp(10)
            })
        }
        showQuestion()
        handler.postDelayed(tick, 100L)
    }

    private fun level() = 1 + correctCount / 5

    private fun style(tv: TextView, bg: Int, fg: Int) {
        tv.background = evBg(bg, context.evDp(14).toFloat())
        tv.setTextColor(fg)
    }

    private fun updateHud() {
        hudTv.text = "Skor $score  •  Level ${level()}  •  Kombo x$combo  •  ${"%.1f".format(timeLeft)}s"
        bar.progress = (timeLeft * 10).toInt().coerceIn(0, bar.max)
    }

    private fun showQuestion() {
        q = nextQuestion(level())
        promptTv.text = if (q.speak != null) "🔊 ${q.prompt}" else q.prompt
        q.speak?.let(onSpeak)
        for (i in 0..3) {
            val tv = optionTvs[i]
            if (i < q.options.size) {
                tv.visibility = View.VISIBLE
                tv.text = q.options[i]
                style(tv, pal.panel, pal.text)
            } else {
                tv.visibility = View.GONE
            }
        }
        locked = false
        updateHud()
    }

    private fun choose(i: Int) {
        if (locked || ended || stopped) return
        locked = true
        val ok = i == q.answer
        if (ok) {
            combo++
            correctCount++
            score += 10 + minOf(combo, 5) * 2
            val bonus = (2.5f - 0.2f * level()).coerceAtLeast(0.8f)
            timeLeft = minOf(totalSeconds, timeLeft + bonus)
            style(optionTvs[i], pal.good, Color.WHITE)
        } else {
            combo = 0
            timeLeft -= 3f
            style(optionTvs[i], pal.bad, Color.WHITE)
            style(optionTvs[q.answer], pal.good, Color.WHITE)
        }
        updateHud()
        handler.postDelayed({
            if (!stopped && !ended) {
                if (timeLeft <= 0f) finish() else showQuestion()
            }
        }, if (ok) 300L else 800L)
    }

    private fun finish() {
        if (ended) return
        ended = true
        handler.removeCallbacksAndMessages(null)
        onFinish(score)
    }

    override fun stopGame() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
    }
}

// ============================== GAME 6: SENTENCE BUILDER ==============================

class EvSentenceBuilderView(
    context: Context,
    dark: Boolean,
    private val onSpeak: (String) -> Unit,
    private val onFinish: (Int) -> Unit
) : LinearLayout(context), EvStoppable {
    private val pal = EvPal(dark)
    private val handler = Handler(Looper.getMainLooper())
    private val rounds = EvGameBank.sentences.shuffled().take(8).sortedBy { it.en.split(" ").size }
    private var idx = 0
    private var score = 0
    private var attempts = 0
    private var stopped = false
    private var locked = false
    private var words: List<String> = emptyList()
    private val chosen = mutableListOf<Int>()
    private val chips = mutableListOf<TextView>()
    private val hudTv = TextView(context)
    private val promptTv = TextView(context)
    private val builtTv = TextView(context)
    private val fbTv = TextView(context)
    private val grid = GridLayout(context)

    init {
        orientation = VERTICAL
        setBackgroundColor(pal.bg)
        setPadding(context.evDp(16), context.evDp(12), context.evDp(16), context.evDp(16))

        hudTv.textSize = 16f
        hudTv.setTypeface(null, Typeface.BOLD)
        hudTv.setTextColor(pal.text)
        addView(hudTv)

        promptTv.textSize = 20f
        promptTv.setTypeface(null, Typeface.BOLD)
        promptTv.setTextColor(pal.accent)
        promptTv.setPadding(0, context.evDp(16), 0, context.evDp(8))
        addView(promptTv)

        builtTv.textSize = 18f
        builtTv.setTextColor(pal.text)
        builtTv.minHeight = context.evDp(80)
        builtTv.gravity = Gravity.CENTER_VERTICAL
        builtTv.setPadding(context.evDp(14), context.evDp(10), context.evDp(14), context.evDp(10))
        builtTv.background = evBg(pal.panel, context.evDp(14).toFloat())
        addView(builtTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        fbTv.textSize = 14f
        fbTv.setTextColor(pal.warn)
        fbTv.setPadding(0, context.evDp(8), 0, context.evDp(8))
        addView(fbTv)

        grid.columnCount = 3
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val btnRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        val undo = evButton(context, "⌫ Hapus", pal.panel, pal.text)
        val check = evButton(context, "✓ Periksa", pal.good, Color.WHITE)
        undo.setOnClickListener { undoLast() }
        check.setOnClickListener { checkAnswer() }
        btnRow.addView(undo, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.evDp(8) })
        btnRow.addView(check, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(btnRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.evDp(16)
        })
        load()
    }

    private fun load() {
        val r = rounds[idx]
        words = r.en.split(" ").shuffled()
        chosen.clear()
        chips.clear()
        grid.removeAllViews()
        attempts = 0
        locked = false
        fbTv.text = ""
        promptTv.text = r.id
        val m = context.evDp(4)
        for ((i, wd) in words.withIndex()) {
            val chip = evButton(context, wd, pal.panel, pal.text)
            chip.textSize = 15f
            chip.setOnClickListener { pick(i) }
            chips.add(chip)
            val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                setMargins(m, m, m, m)
            }
            grid.addView(chip, lp)
        }
        refresh()
    }

    private fun refresh() {
        hudTv.text = "Ronde ${idx + 1}/${rounds.size}  •  Skor $score"
        builtTv.text = if (chosen.isEmpty()) "Ketuk kata untuk menyusun kalimat..." else chosen.joinToString(" ") { words[it] }
    }

    private fun pick(i: Int) {
        if (locked || stopped || i in chosen) return
        chosen.add(i)
        chips[i].alpha = 0.3f
        refresh()
    }

    private fun undoLast() {
        if (locked || stopped || chosen.isEmpty()) return
        val i = chosen.removeAt(chosen.size - 1)
        chips[i].alpha = 1f
        refresh()
    }

    private fun checkAnswer() {
        if (locked || stopped) return
        val target = rounds[idx].en
        if (chosen.size != words.size) {
            fbTv.setTextColor(pal.warn)
            fbTv.text = "Susun semua kata dulu."
            return
        }
        val built = chosen.joinToString(" ") { words[it] }
        attempts++
        if (built.equals(target, ignoreCase = true)) {
            locked = true
            score += if (attempts == 1) 10 + words.size * 2 else 5 + words.size
            fbTv.setTextColor(pal.good)
            fbTv.text = "Benar! 🎉"
            onSpeak(target)
            refresh()
            advance(900L)
        } else if (attempts >= 2) {
            locked = true
            fbTv.setTextColor(pal.bad)
            fbTv.text = "Jawaban benar: $target"
            advance(2200L)
        } else {
            fbTv.setTextColor(pal.bad)
            fbTv.text = "Belum tepat, coba lagi."
            chosen.clear()
            chips.forEach { it.alpha = 1f }
            refresh()
        }
    }

    private fun advance(delayMs: Long) {
        handler.postDelayed({
            if (stopped) return@postDelayed
            idx++
            if (idx >= rounds.size) onFinish(score) else load()
        }, delayMs)
    }

    override fun stopGame() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
    }
}

// ============================== LAUNCHER & KARTU DI TAB GAME ==============================

private class EvGameDef(
    val emoji: String,
    val title: String,
    val desc: String,
    val accent: String,
    val build: (Context, Boolean, (String) -> Unit, (Int) -> Unit) -> View
)

private fun evLaunch(
    context: Context,
    title: String,
    dark: Boolean,
    onXp: (Int) -> Unit,
    onResult: (Int) -> Unit,
    build: ((Int) -> Unit) -> View
) {
    val pal = EvPal(dark)
    val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(pal.bg)
    }
    var finished = false
    var gameView: View? = null

    val finish: (Int) -> Unit = { score ->
        if (!finished) {
            finished = true
            val xp = if (score <= 0) 0 else (score / 2).coerceIn(5, 100)
            if (xp > 0) onXp(xp)
            onResult(score)
            AlertDialog.Builder(context)
                .setTitle("$title selesai")
                .setMessage("Skor: $score\nXP didapat: +$xp")
                .setCancelable(false)
                .setPositiveButton("Main Lagi") { _, _ ->
                    dialog.dismiss()
                    evLaunch(context, title, dark, onXp, onResult, build)
                }
                .setNegativeButton("Tutup") { _, _ -> dialog.dismiss() }
                .show()
        }
    }

    val topBar = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.evDp(16), context.evDp(10), context.evDp(8), context.evDp(10))
    }
    topBar.addView(TextView(context).apply {
        text = title
        textSize = 18f
        setTypeface(null, Typeface.BOLD)
        setTextColor(pal.text)
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    topBar.addView(TextView(context).apply {
        text = "✕"
        textSize = 22f
        setTextColor(pal.text)
        setPadding(context.evDp(14), context.evDp(6), context.evDp(14), context.evDp(6))
        setOnClickListener { dialog.dismiss() }
    })
    root.addView(topBar)

    val gv = build(finish)
    gameView = gv
    root.addView(gv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

    dialog.setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    dialog.setOnDismissListener { (gameView as? EvStoppable)?.stopGame() }
    dialog.show()
}

fun evAddMiniGameCards(
    context: Context,
    container: ViewGroup,
    dark: Boolean,
    onSpeak: (String) -> Unit,
    onXp: (Int) -> Unit
) {
    val pal = EvPal(dark)
    val prefs = context.getSharedPreferences("ev_minigames", Context.MODE_PRIVATE)

    val defs = listOf(
        EvGameDef("🧱", "Word Tetris", "Blok kata jatuh. Arahkan ke kolom kategori yang benar sebelum menumpuk penuh. Level naik, blok makin cepat.", "#0EA5E9") { c, d, sp, fin ->
            EvWordTetrisView(c, d, sp, fin)
        },
        EvGameDef("🟦", "Block Blast Vocab", "Tempatkan blok kata ke baris kategori yang tepat. Lengkapi satu baris untuk bonus. Ada batas waktu tiap giliran.", "#8B5CF6") { c, d, sp, fin ->
            EvBlockBlastView(c, d, sp, fin)
        },
        EvGameDef("🏃", "3-Lane Runner", "Lari di 3 jalur, hindari STOP, dan pilih gerbang berisi kata Inggris yang cocok dengan arti Indonesia.", "#F59E0B") { c, d, sp, fin ->
            EvLaneRunnerView(c, d, sp, fin)
        },
        EvGameDef("⚡", "Word Rush", "Pilih arti kata secepat mungkin sebelum waktu habis. Kombo menambah skor, level tinggi memunculkan soal arah sebaliknya.", "#10B981") { c, d, sp, fin ->
            val bag = EvGameBank.words
            EvQuizRushView(c, d, 45f, sp, fin) { level ->
                val t = bag.random()
                val reverse = level >= 3 && (0..1).random() == 1
                if (!reverse) {
                    val opts = (bag.filter { it.id != t.id }.shuffled().take(3).map { it.id } + t.id).shuffled()
                    EvRushQ(t.en, t.en, opts, opts.indexOf(t.id))
                } else {
                    val opts = (bag.filter { it.en != t.en }.shuffled().take(3).map { it.en } + t.en).shuffled()
                    EvRushQ(t.id, null, opts, opts.indexOf(t.en))
                }
            }
        },
        EvGameDef("📝", "Grammar Dash", "Lengkapi kalimat dengan kata yang tepat. Waktu bertambah saat benar, berkurang saat salah.", "#EF4444") { c, d, sp, fin ->
            val bag = EvGameBank.grammar.shuffled().toMutableList()
            EvQuizRushView(c, d, 60f, sp, fin) { _ ->
                if (bag.isEmpty()) bag.addAll(EvGameBank.grammar.shuffled())
                val g = bag.removeAt(0)
                val opts = g.options.shuffled()
                EvRushQ(g.sentence, null, opts, opts.indexOf(g.options[g.answer]))
            }
        },
        EvGameDef("🧩", "Sentence Builder", "Susun kata acak menjadi kalimat Inggris yang benar sesuai arti Indonesia. 8 ronde, makin panjang makin sulit.", "#EC4899") { c, d, sp, fin ->
            EvSentenceBuilderView(c, d, sp, fin)
        }
    )

    container.addView(TextView(context).apply {
        text = "🎮 Mini Games Bahasa Inggris"
        textSize = 18f
        setTypeface(null, Typeface.BOLD)
        setTextColor(pal.text)
        setPadding(0, context.evDp(16), 0, context.evDp(4))
    })
    container.addView(TextView(context).apply {
        text = "Main langsung dan kumpulkan XP untuk streak harianmu."
        textSize = 12f
        setTextColor(pal.sub)
        setPadding(0, 0, 0, context.evDp(8))
    })

    for (def in defs) {
        val accent = Color.parseColor(def.accent)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.evDp(16), context.evDp(14), context.evDp(16), context.evDp(14))
            background = GradientDrawable().apply {
                setColor(pal.panel)
                cornerRadius = context.evDp(20).toFloat()
                setStroke(context.evDp(2), accent)
            }
        }
        card.addView(TextView(context).apply {
            text = "${def.emoji}  ${def.title}"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(pal.text)
        })
        card.addView(TextView(context).apply {
            text = def.desc
            textSize = 13f
            setTextColor(pal.sub)
            setPadding(0, context.evDp(6), 0, context.evDp(8))
        })
        val bestKey = "best_${def.title}"
        val bestTv = TextView(context).apply {
            text = "Rekor: ${prefs.getInt(bestKey, 0)}"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        }
        card.addView(bestTv)
        val play = evButton(context, "▶ Main", accent, Color.WHITE)
        play.setOnClickListener {
            evLaunch(context, def.title, dark, onXp, { score ->
                val best = prefs.getInt(bestKey, 0)
                if (score > best) {
                    prefs.edit().putInt(bestKey, score).apply()
                    bestTv.text = "Rekor: $score"
                }
            }) { fin -> def.build(context, dark, onSpeak, fin) }
        }
        card.addView(play, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.evDp(10)
        })
        container.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.evDp(10)
        })
    }
}
